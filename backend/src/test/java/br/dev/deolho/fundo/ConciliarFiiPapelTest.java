package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ConciliarFiiPapelTest {
    private final ConciliarFiiPapel conciliador = new ConciliarFiiPapel(new ExtratorRelatorioGerencial());

    @Test
    void bloqueiaOutroFundoAntesDeLerPdf() throws Exception {
        var lote = new InformeFiiCvm().lerTrimestral(SerieFiiAmostra.trimestral(), 2025, Instant.EPOCH);
        var fonte = new ConciliarFiiPapel.FonteRelatorio(1345792, LocalDate.of(2026, 9, 30), 1);
        assertThatThrownBy(() -> conciliador.conciliarKncr(lote, fonte, new byte[0]))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("classe KNCR11");
    }

    @Test
    void conciliaRelatoriosEInformesOficiaisSemOcultarAgrupamentos() throws Exception {
        String pdfDir = System.getenv("FUNDO_FIXTURE_KINEA_DIR");
        String cvmDir = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(pdfDir != null && cvmDir != null, "Fontes oficiais opcionais");
        var lote = new InformeFiiCvm()
                .lerTrimestralFundo(
                        Files.readAllBytes(Path.of(cvmDir, "inf_trimestral_fii_2026.zip")),
                        2026,
                        Instant.EPOCH,
                        "16706958000132");
        record Caso(
                long id,
                LocalDate data,
                int lotes,
                int linhas,
                int agrupadas,
                String cobertura,
                Map<String, Long> classes) {}
        for (var c : List.of(
                new Caso(
                        1157297,
                        LocalDate.of(2026, 3, 31),
                        140,
                        88,
                        0,
                        "0.9483873864018350",
                        Map.of("IGUAL", 82L, "REPARTICAO_ENTRE_CODIGOS", 2L, "DIVERGE", 4L)),
                new Caso(
                        1242367,
                        LocalDate.of(2026, 6, 30),
                        147,
                        91,
                        0,
                        "0.9465537720333870",
                        Map.of("IGUAL", 87L, "DIVERGE", 4L)),
                new Caso(
                        1345792,
                        LocalDate.of(2026, 9, 30),
                        153,
                        107,
                        2,
                        "0.9671010816025099",
                        Map.of("IGUAL", 21L, "DIVERGE", 12L, "DESLOCAMENTO_COMUM", 60L, "SEM_LOTE_NO_INFORME", 14L)))) {
            byte[] pdf = Files.readAllBytes(Path.of(pdfDir, c.id() + ".pdf"));
            var fonte = new ConciliarFiiPapel.FonteRelatorio(c.id(), c.data(), 1);
            var r = conciliador.conciliarKncr(lote, fonte, pdf);
            var resultado = r.conciliacao();
            assertThat(r.lotesSemChave()).isEmpty();
            assertThat(resultado.grupos().stream()
                                    .mapToInt(g -> g.lotes().size())
                                    .sum()
                            + resultado.lotesSemLinha().size())
                    .isEqualTo(c.lotes());
            assertThat(resultado.tranches().count()).isEqualTo(c.linhas());
            assertThat(r.linhasAgrupadas()).hasSize(c.agrupadas());
            assertThat(r.fracaoInformeLigada())
                    .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo(c.cobertura()));
            assertThat(resultado
                            .tranches()
                            .collect(Collectors.groupingBy(t -> t.classe().name(), Collectors.counting())))
                    .isEqualTo(c.classes());
            if (c.agrupadas() > 0) {
                assertThat(r.linhasAgrupadas().stream()
                                .map(x -> x.valorMilhoes())
                                .reduce(BigDecimal.ZERO, BigDecimal::add))
                        .isEqualByComparingTo("89.0");
                var original = lote.trimestres().stream()
                        .filter(x -> x.dataReferencia().equals(c.data()))
                        .findFirst()
                        .orElseThrow();
                var ativos = new ArrayList<>(original.ativos());
                ativos.add(new InformeFiiCvm.AtivoFii(
                        9001,
                        "CRI/CRA",
                        "Emissor fictício",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        BigDecimal.ONE,
                        new BigDecimal("100000000"),
                        9001));
                var alterado = new InformeFiiCvm.TrimestreFii(
                        original.dataReferencia(), original.versao(), original.entrega(), original.nome(), ativos);
                var incompleto = new InformeFiiCvm.LoteTrimestral(
                        lote.cnpjClasse(),
                        List.of(alterado),
                        lote.fonte(),
                        lote.arquivos(),
                        lote.sha256(),
                        lote.coleta());
                var parcial = conciliador.conciliarKncr(incompleto, fonte, pdf);
                assertThat(parcial.lotesSemChave()).hasSize(1);
                assertThat(parcial.valorInformeLigadoReais()).isEqualByComparingTo(r.valorInformeLigadoReais());
                assertThat(parcial.totalCriInformeReais())
                        .isEqualByComparingTo(r.totalCriInformeReais().add(new BigDecimal("100000000")));
                assertThat(parcial.fracaoInformeLigada().orElseThrow())
                        .isLessThan(r.fracaoInformeLigada().orElseThrow());
            }
        }
        byte[] setembro = Files.readAllBytes(Path.of(pdfDir, "1345792.pdf"));
        assertThatThrownBy(() -> conciliador.conciliarKncr(
                        lote, new ConciliarFiiPapel.FonteRelatorio(1345792, LocalDate.of(2026, 6, 30), 1), setembro))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("Capa");
        assertThatThrownBy(() -> conciliador.conciliarKncr(
                        lote, new ConciliarFiiPapel.FonteRelatorio(1345792, LocalDate.of(2026, 10, 31), 1), setembro))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("data exata");
    }
}
