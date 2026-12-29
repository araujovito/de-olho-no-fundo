package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo;
import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

class ConciliarKnscTest {
    private static final String CNPJ_KNSC = "35864448000138";
    private static final LocalDate DATA = LocalDate.of(2026, 9, 30);
    private static final ConciliarFiiPapel.FonteRelatorio FONTE =
            new ConciliarFiiPapel.FonteRelatorio(1345803, DATA, 1);
    private final ConciliarFiiPapel conciliador = new ConciliarFiiPapel(new ExtratorRelatorioGerencial());

    @Test
    void exigeClasseKnscAntesDeLerPdf() throws Exception {
        var lote = new InformeFiiCvm().lerTrimestral(SerieFiiAmostra.trimestral(), 2025, Instant.EPOCH);
        assertThatThrownBy(() -> conciliador.conciliarKnsc(lote, FONTE, new byte[0]))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("classe KNSC11");
    }

    @Test
    void bloqueiaCapaDeOutroFundoOuOutraData() throws Exception {
        var exemplo = new InformeFiiCvm().lerTrimestral(SerieFiiAmostra.trimestral(), 2025, Instant.EPOCH);
        var t = exemplo.trimestres().getFirst();
        var trimestre = new InformeFiiCvm.TrimestreFii(DATA, t.versao(), t.entrega(), t.nome(), List.of());
        var lote = new InformeFiiCvm.LoteTrimestral(
                CNPJ_KNSC, List.of(trimestre), exemplo.fonte(), exemplo.arquivos(), exemplo.sha256(), exemplo.coleta());
        byte[] capaKncr = capa("KNCR11 CNPJ 16.706.958/0001-32 COTA PATRIMONIAL EM 30/09/26");
        byte[] capaDataErrada = capa("KNSC11 CNPJ 35.864.448/0001-38 COTA PATRIMONIAL EM 31/08/26");
        assertThatThrownBy(() -> conciliador.conciliarKnsc(lote, FONTE, capaKncr))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("Capa");
        assertThatThrownBy(() -> conciliador.conciliarKnsc(lote, FONTE, capaDataErrada))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("Capa");
        assertThatThrownBy(() -> conciliador.conciliarKnsc(
                        lote, new ConciliarFiiPapel.FonteRelatorio(1345803, LocalDate.of(2026, 6, 30), 1), capaKncr))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("data exata");
    }

    private static byte[] capa(String texto) throws Exception {
        try (var doc = new PDDocument();
                var out = new ByteArrayOutputStream()) {
            var pagina = new PDPage();
            doc.addPage(pagina);
            try (var fluxo = new PDPageContentStream(doc, pagina)) {
                fluxo.beginText();
                fluxo.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 8);
                fluxo.newLineAtOffset(20, 700);
                fluxo.showText(texto);
                fluxo.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void documentosOficiaisDeMarcoEJunho() throws Exception {
        String pdfDir = System.getenv("FUNDO_FIXTURE_KNSC_DIR");
        String cvmDir = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(
                pdfDir != null
                        && cvmDir != null
                        && Files.isRegularFile(Path.of(pdfDir, "1157302.pdf"))
                        && Files.isRegularFile(Path.of(pdfDir, "1242374.pdf")),
                "PDFs trimestrais oficiais opcionais");
        var lote = new InformeFiiCvm()
                .lerTrimestralFundo(
                        Files.readAllBytes(Path.of(cvmDir, "inf_trimestral_fii_2026.zip")),
                        2026,
                        Instant.EPOCH,
                        CNPJ_KNSC);
        record Caso(
                long id,
                LocalDate data,
                String sha,
                int linhas,
                String soma,
                String total,
                int lotes,
                int tranchesIguais,
                String valorCredito,
                String valorRelatorio,
                String ligado,
                String fracao) {}
        for (var c : List.of(
                new Caso(
                        1157302L,
                        LocalDate.of(2026, 3, 31),
                        "eee9ae40668909f863c7285947920144fd9b49bd84dbfcdf00cb9315bcbacf97",
                        92,
                        "1965.8",
                        "1964.7",
                        130,
                        87,
                        "1736640006.02",
                        "1768.1",
                        "1736636706.02",
                        "0.9999980997788899"),
                new Caso(
                        1242374L,
                        LocalDate.of(2026, 6, 30),
                        "f3b442712f15f0efc5b9186236e91805eff8ec94dfa0a3984a43b63c18378378",
                        95,
                        "1938.4",
                        "1939.1",
                        144,
                        91,
                        "1775262838.57",
                        "1804.5",
                        "1775259538.57",
                        "0.9999981411203297"))) {
            var pdf = Files.readAllBytes(Path.of(pdfDir, c.id() + ".pdf"));
            var fonte = new ConciliarFiiPapel.FonteRelatorio(c.id(), c.data(), 1);
            var r = new ExtratorRelatorioGerencial().extrair(pdf, fonte.url(), PerfilTabela.KINEA_CRI);
            assertThat(r.verificar(Optional.empty())).noneMatch(Verificacao::bloqueia);
            assertThat(r.linhas()).hasSize(c.linhas());
            assertThat(r.somaDasLinhas()).isEqualByComparingTo(c.soma());
            assertThat(r.totalMilhoes()).isEqualByComparingTo(c.total());
            var resultado = conciliador.conciliarKnsc(lote, fonte, pdf);
            assertThat(resultado.sha256Relatorio()).isEqualTo(c.sha());
            assertThat(resultado.totalCriInformeReais()).isEqualByComparingTo(c.valorCredito());
            assertThat(resultado.totalCriRelatorioMilhoes()).isEqualByComparingTo(c.valorRelatorio());
            assertThat(resultado.valorInformeLigadoReais()).isEqualByComparingTo(c.ligado());
            assertThat(resultado.fracaoInformeLigada())
                    .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo(c.fracao()));
            assertThat(resultado.linhasAgrupadas()).isEmpty();
            assertThat(resultado.lotesSemChave()).isEmpty();
            assertThat(resultado.conciliacao().lotesSemLinha()).hasSize(1);
            assertThat(resultado.conciliacao().grupos().stream()
                            .mapToInt(g -> g.lotes().size())
                            .sum())
                    .isEqualTo(c.lotes() - 1);
            assertThat(resultado
                            .conciliacao()
                            .tranches()
                            .collect(Collectors.groupingBy(t -> t.classe(), Collectors.counting())))
                    .isEqualTo(Map.of(
                            ResultadoPorCodigo.Classe.IGUAL,
                            (long) c.tranchesIguais(),
                            ResultadoPorCodigo.Classe.DIVERGE,
                            2L));
        }
    }

    @Test
    void documentoOficialDeSetembro() throws Exception {
        String pdfDir = System.getenv("FUNDO_FIXTURE_KNSC_DIR");
        String cvmDir = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(pdfDir != null && cvmDir != null, "Fontes oficiais opcionais");
        byte[] pdf = Files.readAllBytes(Path.of(pdfDir, "1345803.pdf"));
        var lote = new InformeFiiCvm()
                .lerTrimestralFundo(
                        Files.readAllBytes(Path.of(cvmDir, "inf_trimestral_fii_2026.zip")),
                        2026,
                        Instant.EPOCH,
                        CNPJ_KNSC);
        // Perfil confirmado sobre os dois cabeçalhos reais, não sobre um PDF do KNCR11.
        var r = new ExtratorRelatorioGerencial().extrair(pdf, FONTE.url(), PerfilTabela.KINEA_CRI);
        assertThat(r.verificar(Optional.empty())).noneMatch(Verificacao::bloqueia);
        assertThat(r.linhas()).hasSize(86);
        assertThat(r.somaDasLinhas()).isEqualByComparingTo("2086.4");
        assertThat(r.totalMilhoes()).isEqualByComparingTo("2086.4");
        var quebrada = r.linhas().get(45);
        assertThat(quebrada.ordem()).isEqualTo(46);
        assertThat(quebrada.devedor()).contains("Estoque Residencial Jardins, Vila Madalena e Klabin");
        assertThat(quebrada.codigoTitulo()).contains("23G1987539");
        assertThat(quebrada.valorMilhoes()).isEqualByComparingTo("2.5");
        var resultado = conciliador.conciliarKnsc(lote, FONTE, pdf);
        assertThat(resultado.cnpj()).isEqualTo(CNPJ_KNSC);
        assertThat(resultado.dataReferencia()).isEqualTo(DATA);
        assertThat(resultado.versaoInforme()).isEqualTo(1);
        assertThat(resultado.sha256Relatorio())
                .isEqualTo("615a64551991cf578726f0bec3cde5cb4bac3f14fee56a91516c6996fd062158");
        assertThat(resultado.totalCriRelatorioMilhoes()).isEqualByComparingTo("1870.0");
        assertThat(resultado.totalCriInformeReais()).isEqualByComparingTo("2021670501.09");
        assertThat(resultado.valorInformeLigadoReais()).isEqualByComparingTo("1570957856.33");
        assertThat(resultado.fracaoInformeLigada())
                .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("0.7770592960044702"));
        assertThat(resultado.linhasAgrupadas()).hasSize(9);
        assertThat(resultado.linhasAgrupadas().stream()
                        .map(x -> x.valorMilhoes())
                        .reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("271.2");
        assertThat(resultado.lotesSemChave()).isEmpty();
        var c = resultado.conciliacao();
        assertThat(c.grupos().stream().mapToInt(g -> g.lotes().size()).sum()).isEqualTo(104);
        assertThat(c.lotesSemLinha()).hasSize(45);
        assertThat(c.tranches().count()).isEqualTo(75);
        assertThat(c.tranches().collect(Collectors.groupingBy(t -> t.classe().name(), Collectors.counting())))
                .isEqualTo(Map.of("IGUAL", 73L, "DIVERGE", 2L));
        assertThat(c.tranches()
                        .filter(t -> t.classe() == ResultadoPorCodigo.Classe.DIVERGE)
                        .map(t -> t.linha().codigo()))
                .containsExactlyInAnyOrder("20J0812343", "24E1318751");
        // Posição sem chave conserva o valor no denominador e não ganha vínculo inventado.
        var original = lote.trimestres().stream()
                .filter(x -> x.dataReferencia().equals(DATA))
                .max(java.util.Comparator.comparingInt(InformeFiiCvm.TrimestreFii::versao))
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
                lote.cnpjClasse(), List.of(alterado), lote.fonte(), lote.arquivos(), lote.sha256(), lote.coleta());
        var parcial = conciliador.conciliarKnsc(incompleto, FONTE, pdf);
        assertThat(parcial.lotesSemChave()).hasSize(1);
        assertThat(parcial.valorInformeLigadoReais()).isEqualByComparingTo(resultado.valorInformeLigadoReais());
        assertThat(parcial.totalCriInformeReais()).isEqualByComparingTo("2121670501.09");
        assertThat(parcial.fracaoInformeLigada().orElseThrow())
                .isLessThan(resultado.fracaoInformeLigada().orElseThrow());
    }
}
