package br.dev.deolho.fundo.carteira.relatorio;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import br.dev.deolho.fundo.carteira.Verificacao;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class KineaCriTest {
    private static RelatorioGerencial.Linha linha(int ordem, String codigo) {
        return new RelatorioGerencial.Linha(
                ordem,
                Optional.of("Devedor fictício"),
                "",
                "",
                "",
                Optional.of("CRI"),
                "CRI",
                "CDI+",
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.valueOf(50),
                new PalavraPdf.Retangulo(1, 10, 20, 100, 30),
                codigo);
    }

    private static RelatorioGerencial tabela(RelatorioGerencial.Linha... linhas) {
        return new RelatorioGerencial(
                PerfilTabela.KINEA_CRI.nome(),
                List.of(linhas),
                BigDecimal.valueOf(linhas.length),
                linhas[0].origem(),
                List.of());
    }

    @Test
    void ordemImpressaDetectaLinhaPerdidaMesmoComSomaCompativel() {
        var r = tabela(linha(1, "26A1234567"), linha(3, "26B1234567"));
        assertThat(r.verificar(Optional.empty()).stream()
                        .filter(Verificacao::bloqueia)
                        .map(Verificacao::regra))
                .contains("ordem-continua");
    }

    @Test
    void agrupamentoDeclaradoNaoViraCodigoFicticioMasCodigoIlegivelBloqueia() {
        var agrupado = tabela(linha(1, "Múltiplos³"));
        assertThat(agrupado.linhas().getFirst().codigoTitulo()).isEmpty();
        assertThat(agrupado.verificar(Optional.empty())).anySatisfy(v -> {
            assertThat(v.regra()).isEqualTo("codigo-agrupado");
            assertThat(v.bloqueia()).isFalse();
        });
        var semCodigo = tabela(linha(1, "26A12"));
        assertThat(semCodigo.verificar(Optional.empty()).stream()
                        .filter(Verificacao::bloqueia)
                        .map(Verificacao::regra))
                .contains("codigo-nas-linhas-de-titulo");
    }

    @Test
    void knuqSeparaCodigoNaColunaImpressaSemAproveitarCodigoNoDevedor() {
        var extrator = new ExtratorRelatorioGerencial();
        var comCodigo = extrator.extrair(
                pdfKnuq("26A1234567", "Fundo fictício de nome longo"), "KNUQ fictício", PerfilTabela.KINEA_UNIQUE_CRI);
        assertThat(comCodigo.linhas()).singleElement().satisfies(linha -> {
            assertThat(linha.codigoTitulo()).contains("26A1234567");
            assertThat(linha.devedor()).contains("Fundo fictício de nome longo");
        });
        assertThat(comCodigo.verificar(Optional.empty())).noneMatch(Verificacao::bloqueia);

        var semCodigo = extrator.extrair(
                pdfKnuq("-", "Fundo fictício 26A1234567"), "KNUQ fictício sem código", PerfilTabela.KINEA_UNIQUE_CRI);
        assertThat(semCodigo.linhas()).singleElement().satisfies(linha -> assertThat(linha.codigoTitulo())
                .isEmpty());
        assertThat(semCodigo.verificar(Optional.empty()).stream()
                        .filter(Verificacao::bloqueia)
                        .map(Verificacao::regra))
                .contains("codigo-nas-linhas-de-titulo");
    }

    private static byte[] pdfKnuq(String codigo, String devedor) {
        return new PdfDeTeste()
                .linha(150, 6, 84, "CÓDIGO DO", 456, "SALDO MTM")
                .linha(
                        154,
                        6,
                        54,
                        "ATIVO",
                        152,
                        "DEVEDOR IMOBILIÁRIO",
                        247,
                        "EMISSOR",
                        302,
                        "INDEX.",
                        335,
                        "TAXA",
                        376,
                        "TAXA",
                        406,
                        "SALDO",
                        521,
                        "% DA")
                .linha(158, 6, 92, "ATIVO", 525, "CARTEIRA")
                .linha(
                        180, 6, 41, "1", 58, "CRI", 82, codigo, 123, devedor, 250, "OPEA", 302, "CDI +", 335, "4,00%",
                        376, "4,07%", 406, "1,0", 456, "1,0", 525, "100,0%")
                .linha(195, 6, 54, "Total", 406, "1,0", 456, "1,0", 525, "100,0%")
                .bytes();
    }

    @Test
    void extraiTresRelatoriosOficiaisComOrdemEValores() throws Exception {
        String dir = System.getenv("FUNDO_FIXTURE_KINEA_DIR");
        assumeTrue(dir != null, "PDFs oficiais opcionais");
        record Caso(String id, int linhas, String soma, String total, int agrupados) {}
        for (var c : List.of(
                new Caso("1157297", 91, "10962.2", "10962.0", 0),
                new Caso("1242367", 94, "10974.3", "10974.6", 0),
                new Caso("1345792", 114, "10978.4", "10979.5", 2))) {
            var r = new ExtratorRelatorioGerencial()
                    .extrair(Files.readAllBytes(Path.of(dir, c.id() + ".pdf")), c.id(), PerfilTabela.KINEA_CRI);
            var v = r.verificar(Optional.empty());
            assertThat(v.stream().filter(Verificacao::bloqueia).toList())
                    .as(c.id())
                    .isEmpty();
            assertThat(r.linhas()).hasSize(c.linhas());
            assertThat(r.somaDasLinhas()).isEqualByComparingTo(c.soma());
            assertThat(r.totalMilhoes()).isEqualByComparingTo(c.total());
            assertThat(r.linhas().stream()
                            .filter(RelatorioGerencial.Linha::codigoAgrupado)
                            .count())
                    .isEqualTo(c.agrupados());
        }
    }
}
