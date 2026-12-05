package br.dev.deolho.fundo.carteira.cda;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.Objects;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class LeitorCdaTest {
    private static final String FUNDO = "11111111000191";
    private final LeitorCda leitor = new LeitorCda();

    static byte[] amostra() {
        try (var in = LeitorCdaTest.class.getResourceAsStream("/cda/amostra.xml")) {
            return Objects.requireNonNull(in).readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static byte[] amostraCom(String de, String para) {
        var texto = new String(amostra(), java.nio.charset.Charset.forName("windows-1252"));
        if (!texto.contains(de)) throw new IllegalArgumentException("trecho ausente na amostra: " + de);
        return texto.replace(de, para).getBytes(java.nio.charset.Charset.forName("windows-1252"));
    }

    @Test
    void leCabecalhoEPosicoesNaOrdemDoDocumentoComCaminhoDeOrigem() {
        var cda = leitor.ler(amostra(), "amostra");
        assertThat(cda.cnpjFundo()).isEqualTo(FUNDO);
        assertThat(cda.competencia()).isEqualTo(YearMonth.of(2026, 9));
        assertThat(cda.geradoEm()).isEqualTo(LocalDate.of(2026, 10, 9));
        assertThat(cda.patrimonioLiquido()).isEqualByComparingTo("1000.00");
        assertThat(cda.posicoes()).extracting(PosicaoCda::caminho).containsExactly(
                "LISTA_ATIV/TIT_PUB[1]", "LISTA_ATIV/COTAS[1]", "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]",
                "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]", "LISTA_ATIV/DEMAIS_N_CODIF[1]", "LISTA_ATIV/DEMAIS_N_CODIF[2]",
                "LISTA_ATIV/DEMAIS_N_CODIF[3]");
        assertThat(cda.posicoes()).extracting(PosicaoCda::ordem).containsExactly(1, 2, 3, 4, 5, 6, 7);
    }

    @Test
    void creditoPrivadoTrazASecuritizadoraComoEmissorEARemuneracaoDoTitulo() {
        var cda = leitor.ler(amostra(), "amostra");
        var cra = (CreditoPrivado) cda.posicoes().get(2);
        assertThat(cra.emissor()).isEqualTo(new Parte("33333333000191", "SECURITIZADORA ALFA S.A."));
        assertThat(cra.vencimento()).isEqualTo(LocalDate.of(2027, 12, 29));
        assertThat(cra.remuneracao()).isEqualTo(new Remuneracao.PosFixada("DI1", new java.math.BigDecimal("100"),
                new java.math.BigDecimal("4.75")));
        assertThat(cra.registradoNaCetip()).isTrue();
        assertThat(cra.valor()).isEqualByComparingTo("450.00");
        assertThat(cra.aplicacao().quantidade()).isEqualByComparingTo("16800");

        var percentualDoDi = (CreditoPrivado) cda.posicoes().get(3);
        assertThat(percentualDoDi.remuneracao()).isEqualTo(new Remuneracao.PosFixada("OUT",
                new java.math.BigDecimal("104.5"), java.math.BigDecimal.ZERO));
    }

    @Test
    void cotaDeFundoSemCodigoDeAplicacaoEDemaisComNaturezaPropria() {
        var cda = leitor.ler(amostra(), "amostra");
        var cota = (CotaDeFundo) cda.posicoes().get(1);
        assertThat(cota.cnpjFundo()).isEqualTo("22222222000191");
        assertThat(cota.aplicacao().tipoAplicacao()).isNull();
        assertThat(cota.aplicacao().quantidade()).isEqualByComparingTo("149129.999941");

        assertThat(cda.posicoes().subList(4, 7)).map(p -> ((OutroAtivo) p).natureza())
                .containsExactly(Natureza.ATIVO, Natureza.DERIVATIVO, Natureza.PASSIVO);
        var aPagar = (OutroAtivo) cda.posicoes().get(6);
        assertThat(aPagar.emissor()).isEmpty();
        assertThat(aPagar.aplicacao().quantidade()).isNull();
    }

    @Test
    void saldoDescontaOQueEstaAPagarEIgnoraDerivativos() {
        var cda = leitor.ler(amostra(), "amostra");
        // 100 + 300 + 450 + 100 + 100 − 50; o futuro (−58,88) fica fora
        assertThat(cda.saldoSemDerivativos()).isEqualByComparingTo("1000.00");
        assertThat(cda.verificar(FUNDO)).allSatisfy(v -> assertThat(v.aprovada()).as(v.regra()).isTrue());
    }

    @Test
    void saldoQueNaoFechaViraDivergenciaInformativaSemRecusarODocumento() {
        var cda = leitor.ler(amostraCom("<VL_PL>1000,00</VL_PL>", "<VL_PL>1100,00</VL_PL>"), "amostra");
        var saldo = cda.verificar(FUNDO).stream().filter(v -> v.regra().equals("saldo-contra-pl")).findFirst().orElseThrow();
        assertThat(saldo.aprovada()).isFalse();
        assertThat(saldo.bloqueia()).isFalse();
        assertThat(saldo.detalhe()).contains("R$ -100.00");
        assertThatCode(() -> Verificacao.exigir("amostra", cda.verificar(FUNDO))).doesNotThrowAnyException();
    }

    @Test
    void documentoDeOutroFundoEhRecusado() {
        var cda = leitor.ler(amostra(), "amostra");
        assertThatThrownBy(() -> Verificacao.exigir("amostra", cda.verificar("99999999000191")))
                .isInstanceOf(DocumentoRecusado.class).hasMessageContaining("cnpj-do-fundo");
    }

    @Test
    void blocoDesconhecidoRecusaODocumentoInteiro() {
        var xml = amostraCom("<TIT_PUB>", "<OPER_COMPROMISSADA>").clone();
        var comFechamento = new String(xml, java.nio.charset.Charset.forName("windows-1252"))
                .replace("</TIT_PUB>", "</OPER_COMPROMISSADA>").getBytes(java.nio.charset.Charset.forName("windows-1252"));
        assertThatThrownBy(() -> leitor.ler(comFechamento, "amostra"))
                .isInstanceOf(DocumentoRecusado.class).hasMessageContaining("bloco desconhecido OPER_COMPROMISSADA");
    }

    @Test
    void numeroComPontoDeMilharOuCampoObrigatorioVazioSaoRecusados() {
        assertThatThrownBy(() -> leitor.ler(amostraCom("<MERC_POS_FIM>450,00", "<MERC_POS_FIM>1.450,00"), "a"))
                .isInstanceOf(DocumentoRecusado.class).hasMessageContaining("número fora do padrão");
        assertThatThrownBy(() -> leitor.ler(amostraCom("<VL_PL>1000,00</VL_PL>", "<VL_PL></VL_PL>"), "a"))
                .isInstanceOf(DocumentoRecusado.class).hasMessageContaining("VL_PL vazio");
    }

    @Test
    void entidadeExternaNaoEhResolvida() {
        var xxe = """
                <?xml version="1.0"?>
                <!DOCTYPE DOC_ARQ [<!ENTITY x SYSTEM "file:///etc/passwd">]>
                <DOC_ARQ xmlns="urn:cda"><CAB_INFORM>&x;</CAB_INFORM></DOC_ARQ>
                """.getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> leitor.ler(xxe, "xxe")).isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("XML ilegível");
    }

    /**
     * Confere as quatro CDAs oficiais do RURA11, se estiverem num diretório local ({@code FUNDO_FIXTURES},
     * arquivos {@code cda-AAAA-MM.xml}). Os documentos não ficam no repositório: são do administrador do fundo.
     */
    @Test
    @Tag("documentos-oficiais")
    void confereAsCdasOficiaisSeDisponiveis() throws IOException {
        var dir = System.getenv("FUNDO_FIXTURES");
        assumeTrue(dir != null && !dir.isBlank(), "CDAs oficiais locais são opcionais");
        var esperado = Map.of( // PL declarado e número de posições, contados à parte no XML
                "2025-12", new Object[]{"1649333681.27", 71},
                "2026-03", new Object[]{"1651445126.96", 71},
                "2026-06", new Object[]{"1650484962.11", 73},
                "2026-09", new Object[]{"1645126021.13", 73});
        for (var e : esperado.entrySet()) {
            var arquivo = Path.of(dir, "cda-" + e.getKey() + ".xml");
            var cda = leitor.ler(Files.readAllBytes(arquivo), arquivo.toString());
            assertThat(cda.competencia()).isEqualTo(YearMonth.parse(e.getKey()));
            assertThat(cda.patrimonioLiquido()).isEqualByComparingTo((String) e.getValue()[0]);
            assertThat(cda.posicoes()).as(e.getKey()).hasSize((Integer) e.getValue()[1]);
            Verificacao.exigir(arquivo.toString(), cda.verificar("42479593000160"));
        }
    }
}
