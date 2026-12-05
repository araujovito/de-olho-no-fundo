package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.PosicaoCda.CotaDeFundo;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Par trocado em set/2026, achado pela auditoria contra a DF (docs/auditoria-df-2026-06.md, achado 1) e corrigido
 * pela ligação entre trimestres (docs/conciliacao.md).
 *
 * <p>A DF de 30/06/2026 lista o fundo "Ponto Rural" com R$ 15.170 mil. Na CDA de jun/2026 a única cota com esse
 * valor (ao R$ mil) é a do fundo CNPJ 57131490000182, que o motor liga à linha "FIAGRO Ponto Rural" em dez, mar e
 * jun. O CNPJ de um fundo não muda entre trimestres; em set/2026, porém, o motor liga "FIAGRO Ponto Rural" à cota do
 * fundo 52908543000105 (e "Fiagro Biotrop" à do 57131490000182), porque os valores dos dois são quase iguais e o
 * erro total das duas atribuições empata. Um trimestre isolado não decide; a DF, junto com o CNPJ, decide.
 *
 * <p>O CNPJ esperado não é fixado à mão: sai da DF e da CDA de jun/2026. O motor é usado como em produção, com os
 * trimestres encadeados (dez → mar → jun → set), e o teste confere que o histórico decide o empate na direção que a
 * DF, uma fonte que o motor não lê, aponta. Roda só com DF, CDA e relatórios em {@code FUNDO_FIXTURES}.
 */
class ParTrocadoSet2026Test {
    private static final Pattern PONTO_RURAL_NA_DF =
            Pattern.compile("Ponto Rural Fundo[\\s\\S]{0,300}?Agronegócio\\s+[\\d.]+\\s+([\\d.]+)");

    @Test
    void pontoRuralFicaComOMesmoFundoDaDfDeJunho() throws IOException {
        var dir = DocumentosOficiais.diretorio().filter(d -> Files.exists(d.resolve("df-2026-06.pdf")));
        assumeTrue(dir.isPresent(), "DF de jun/2026 é opcional");

        String texto;
        try (var pdf = Loader.loadPDF(Files.readAllBytes(dir.get().resolve("df-2026-06.pdf")))) {
            var stripper = new PDFTextStripper();
            stripper.setSortByPosition(false);
            texto = stripper.getText(pdf);
        }
        var m = PONTO_RURAL_NA_DF.matcher(texto);
        assertThat(m.find()).as("linha do Ponto Rural na nota de cotas de FIDC da DF").isTrue();
        var valorDfMil = new BigDecimal(m.group(1).replace(".", ""));

        var jun = DocumentosOficiais.ler(dir.get(), "2026-06");
        var cotasComOValorDaDf = jun.cda().posicoes().stream()
                .filter(p -> p instanceof CotaDeFundo)
                .map(p -> (CotaDeFundo) p)
                .filter(c -> c.valor().movePointLeft(3).setScale(0, RoundingMode.HALF_UP).compareTo(valorDfMil) == 0)
                .toList();
        assertThat(cotasComOValorDaDf).as("cotas da CDA de jun/2026 com o valor que a DF dá ao Ponto Rural").hasSize(1);
        var cnpjPontoRural = cotasComOValorDaDf.get(0).cnpjFundo();

        var motor = new MotorConciliacao();
        var historico = HistoricoDePares.vazio();
        for (var mes : new String[]{"2025-12", "2026-03", "2026-06"}) {
            var t = DocumentosOficiais.ler(dir.get(), mes);
            historico = historico.com(motor.conciliar(t.cda(), t.relatorio(), historico));
        }
        var set = DocumentosOficiais.ler(dir.get(), "2026-09");
        var r = motor.conciliar(set.cda(), set.relatorio(), historico);
        var par = r.pares().stream()
                .filter(p -> p.linhas().stream().anyMatch(l -> l.devedor().orElse("").equals("FIAGRO Ponto Rural")))
                .findFirst().orElseThrow();
        assertThat(((CotaDeFundo) par.posicao()).cnpjFundo())
                .as("fundo ligado a FIAGRO Ponto Rural em set/2026 (%s)", par.posicao().caminho())
                .isEqualTo(cnpjPontoRural);
    }
}
