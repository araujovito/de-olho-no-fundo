package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.Par;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Trava a auditoria de jun/2026 contra a Demonstração Financeira (docs/auditoria-df-2026-06.md).
 *
 * <p>A DF de 30/06/2026 é a terceira fonte: traz, para cada CRA, devedor, código e vencimento, e para cada cota o
 * nome do fundo, que nem a CDA nem o relatório trazem juntos. Cada par marcado como <b>confirmado</b> na auditoria
 * está listado abaixo com a posição da CDA que o motor escolheu e o trecho da DF que o confirma. O teste falha se o
 * motor deixar de produzir um desses pares (mudança de regra ou de tolerância que desfaz um par conferido) ou se o
 * arquivo da DF não for o auditado.
 *
 * <p>Roda só se {@code FUNDO_FIXTURES} tiver {@code cda-2026-06.xml}, {@code relatorio-2026-06.pdf} e
 * {@code df-2026-06.pdf} (Fundos.NET, id 1329258). Os documentos oficiais não ficam no repositório.
 */
class AuditoriaDemonstracaoFinanceiraTest {
    /**
     * Um par confirmado: devedor e valores das linhas do relatório, caminho da posição na CDA e o padrão que acha a
     * evidência no texto da DF (código + vencimento + valor em R$ mil no CRA; nome do fundo seguido do valor nas
     * cotas).
     */
    record Confirmado(String devedor, List<String> valores, String caminho, List<String> evidenciaDf) {}

    private static Confirmado cra(String devedor, String valor, String caminho, String codigo, String vencimento,
                                  String valorMil) {
        // célula com várias linhas (nome do devedor ou da securitizadora) pode cair entre as colunas no texto extraído
        return new Confirmado(devedor, List.of(valor), caminho, List.of(Pattern.quote(codigo) + PERTO
                + Pattern.quote(vencimento) + PERTO + Pattern.quote(valorMil)));
    }

    /** Pares nome do fundo / valor em R$ mil: uma posição da CDA pode ser duas classes de cota na DF. */
    private static Confirmado cota(String devedor, List<String> valores, String caminho, String... nomeEValor) {
        var evidencias = new ArrayList<String>();
        for (int i = 0; i < nomeEValor.length; i += 2)
            evidencias.add(Pattern.quote(nomeEValor[i]) + "[\\s\\S]{0,300}?" + Pattern.quote(nomeEValor[i + 1]));
        return new Confirmado(devedor, valores, caminho, evidencias);
    }

    private static final String PERTO = "\\s+";

    private static final String T = "LISTA_ATIV/TIT_AGRO_CRED_PRIV";
    private static final String C = "LISTA_ATIV/COTAS";

    static final List<Confirmado> CONFIRMADOS = List.of(
            // etapa 1
            cra("Hohl", "66.1", T + "[5]", "CRA02300LWZ", "18/10/2029", "66.117"),
            cra("Morro Verde", "52.8", T + "[26]", "CRA02300A6P", "19/11/2030", "52.811"),
            cra("Avivar Alimentos", "37.9", T + "[47]", "CRA024006HE", "19/06/2030", "37.856"),
            cra("Agronorte", "36.9", T + "[11]", "CRA0230060P", "24/01/2029", "36.854"),
            cra("LAR Cooperativa", "35.6", T + "[24]", "CRA026001JL", "17/03/2031", "35.640"),
            cra("Agro Ávila", "35.4", T + "[46]", "CRA026002MI", "12/05/2033", "35.434"),
            cra("Agrosepac", "34.2", T + "[45]", "CRA02300F4I", "20/06/2029", "34.241"),
            cra("Tecoha - Melcher", "33.6", T + "[40]", "CRA0240086N", "15/08/2029", "33.578"),
            cra("Comber", "33.2", T + "[1]", "CRA02500BKP", "18/12/2030", "33.193"),
            cra("Impacto Bioenergia", "32.1", T + "[32]", "CRA025000GQ", "07/12/2029", "32.064"),
            cra("Coplana", "29.8", T + "[13]", "CRA0240040H", "30/04/2032", "29.766"),
            cra("Coop. Integrada", "23.6", T + "[41]", "CRA025000MJ", "15/05/2029", "23.628"),
            cra("Leal", "23.0", T + "[29]", "CRA02300ID5", "29/09/2031", "23.023"),
            cra("Vilas Boas", "20.4", T + "[25]", "26F00006801", "20/11/2030", "20.437"),
            cra("Solinftec", "19.3", T + "[38]", "CRA02500A1B", "18/11/2030", "19.281"),
            cra("Nativa MT", "17.1", T + "[27]", "CRA02300VMY", "29/12/2027", "17.071"),
            cra("Santa Colomba", "15.5", T + "[37]", "CRA025001JM", "31/03/2032", "15.474"),
            cra("Terra Forte (CMAA)", "14.7", T + "[36]", "CRA024003EA", "21/03/2034", "14.691"),
            cra("Agrivale", "13.7", T + "[6]", "CRA02200BKP", "29/06/2027", "13.720"),
            cra("Fertz", "13.2", T + "[15]", "CRA02300Q8H", "05/11/2027", "13.243"),
            cra("Capal", "12.9", T + "[20]", "CRA02300Q8I", "17/05/2029", "12.901"),
            cra("Dacalda", "10.7", T + "[7]", "CRA02200AYH", "19/10/2028", "10.659"),
            cra("Tecnomyl", "10.1", T + "[31]", "CRA022008HL", "24/08/2026", "10.072"),
            cra("Nativa", "9.8", T + "[30]", "CRA022008C4", "30/12/2026", "9.826"),
            cra("Solubio", "9.2", T + "[2]", "CRA024008C2", "22/02/2034", "9.249"),
            cra("FS Bio", "9.0", T + "[33]", "CRA02300CCH", "17/12/2029", "8.953"),
            cra("Itaueira", "8.5", T + "[9]", "CRA02200CCH", "10/11/2027", "8.466"),
            cra("Usina São José", "5.9", T + "[44]", "CRA0220086H", "19/09/2028", "5.899"),
            cra("Frialto", "5.1", T + "[10]", "CRA02400CYS", "10/12/2029", "5.093"),
            cra("Paranatex", "2.9", T + "[21]", "CRA022008T1", "26/08/2027", "2.921"),
            cra("Santa Helena", "2.5", T + "[3]", "CRA02200CT5", "15/12/2027", "2.452"),
            cra("Minerva", "2.4", T + "[19]", "CRA02500B9L", "23/12/2032", "2.372"),
            cra("UISA", "2.2", T + "[23]", "CRA021005QP", "28/12/2027", "2.239"),
            cra("Cocari", "1.9", T + "[22]", "CRA021005L2", "17/12/2026", "1.947"),
            cra("FS Bio", "1.1", T + "[43]", "CRA02300795", "15/10/2029", "1.111"),
            // etapa 2
            cra("UISA", "17.6", T + "[18]", "CRA0230099D", "15/03/2028", "17.593"),
            cra("Agrológica", "13.1", T + "[28]", "CRA02200ENW", "30/12/2050", "13.116"),
            cra("Copagri", "12.3", T + "[39]", "CRA022007KK", "18/11/2026", "12.305"),
            cra("Cibra", "10.7", "LISTA_ATIV/DEMAIS_N_CODIF[2]", "22K1802248", "01/09/2028", "10.691"),
            cra("Alibem", "9.8", "LISTA_ATIV/DEMAIS_N_CODIF[3]", "CRA02500C1D", "18/12/2030", "9.808"),
            cra("UISA", "2.4", T + "[17]", "CRA021005QS", "28/12/2027", "2.424"),
            // etapa 3
            cota("Fiagro Quatro Gerações", List.of("78.7"), C + "[4]", "Quatro Gerações Fundo", "76.073"),
            cota("Fiagro FII Capsicum", List.of("59.3"), C + "[13]", "Capsicum Fundo", "57.283"),
            cota("TerraMagna", List.of("32.0"), C + "[1]", "Insumos Milenio Terramagna", "32.003"),
            cota("FIAGRO Ponto Rural", List.of("15.2"), C + "[11]", "Ponto Rural Fundo", "15.170"),
            cota("FIAGRO Nagro", List.of("10.1"), C + "[6]", "Nagro Oikos", "10.107"),
            cota("FIAGRO DC Mav", List.of("5.7"), C + "[5]", "Mav FI em Cadeias", "5.686"),
            cota("Fiagro BBM", List.of("3.8"), C + "[3]", "Bocom BBM FIAGRO III B", "3.814"),
            cota("FIAGRO Lavoro", List.of("2.3"), C + "[9]", "Lavoro Agro II", "2.306"),
            // etapa 4: linhas do relatório somadas numa posição; a DF abre a mesma posição em classes de cota
            cota("Fiagro Sete Aguas - NH Agro", List.of("39.4", "17.1"), C + "[12]", "Sete Águas Fundo", "38.967",
                    "Sete Águas Fundo", "16.925"),
            cota("Portal Agro", List.of("15.5", "5.6"), C + "[14]", "Jatobá Fundo", "20.939"),
            cota("Fiagro Goplan", List.of("14.0", "10.8"), C + "[15]", "Goplan FIAGRO (Cota Sênior 4)", "14.000",
                    "Goplan FIAGRO (Cota Sênior 3)", "10.792"),
            cota("FIAGRO DC Mav", List.of("8.9", "1.1"), C + "[2]", "Mav II FI em", "8.900",
                    "Mav II FI Em", "1.100"));

    private static Optional<Path> dir = Optional.empty();
    private static ResultadoConciliacao resultado;
    private static String textoDf;

    @BeforeAll
    static void ler() throws IOException {
        dir = DocumentosOficiais.diretorio().filter(d -> Files.exists(d.resolve("df-2026-06.pdf"))
                && Files.exists(d.resolve("cda-2026-06.xml")) && Files.exists(d.resolve("relatorio-2026-06.pdf")));
        if (dir.isEmpty()) return;
        var t = DocumentosOficiais.ler(dir.get(), "2026-06");
        resultado = new MotorConciliacao().conciliar(t.cda(), t.relatorio());
        try (var pdf = Loader.loadPDF(Files.readAllBytes(dir.get().resolve("df-2026-06.pdf")))) {
            var stripper = new PDFTextStripper();
            // Na ordem do conteúdo cada linha da tabela de CRAs chega inteira. Ordenando por posição, células de
            // várias linhas intercalam com o código do ativo (o "CR" de CRA02300795 some e o vencimento é cortado).
            stripper.setSortByPosition(false);
            textoDf = stripper.getText(pdf);
        }
    }

    @Test
    void cadaParConfirmadoContinuaNoMotor() {
        assumeTrue(dir.isPresent(), "DF, CDA e relatório de jun/2026 são opcionais");
        var faltando = new ArrayList<String>();
        for (var c : CONFIRMADOS) {
            var par = resultado.pares().stream().filter(p -> p.posicao().caminho().equals(c.caminho())).findFirst();
            if (par.isEmpty() || !mesmasLinhas(par.get(), c))
                faltando.add(c.devedor() + " " + c.valores() + " ↔ " + c.caminho() + ": o motor agora dá "
                        + par.map(p -> p.linhas().stream().map(l -> l.devedor().orElse("?") + " " + l.valorMilhoes())
                        .toList().toString()).orElse("sobra"));
        }
        assertThat(faltando).as("pares confirmados pela DF de jun/2026 que o motor deixou de produzir").isEmpty();
    }

    @Test
    void aDfAindaTrazAEvidenciaDeCadaPar() {
        assumeTrue(dir.isPresent(), "DF, CDA e relatório de jun/2026 são opcionais");
        var semEvidencia = CONFIRMADOS.stream()
                .filter(c -> c.evidenciaDf().stream().anyMatch(e -> !Pattern.compile(e).matcher(textoDf).find()))
                .map(c -> c.devedor() + " (" + c.evidenciaDf() + ")").toList();
        assertThat(semEvidencia).as("trechos da DF auditada que não aparecem no arquivo lido").isEmpty();
    }

    private static boolean mesmasLinhas(Par par, Confirmado c) {
        if (par.linhas().size() != c.valores().size()) return false;
        for (int i = 0; i < c.valores().size(); i++) {
            var l = par.linhas().get(i);
            if (!l.devedor().orElse("").equals(c.devedor())) return false;
            if (l.valorMilhoes().compareTo(new BigDecimal(c.valores().get(i))) != 0) return false;
        }
        return true;
    }
}
