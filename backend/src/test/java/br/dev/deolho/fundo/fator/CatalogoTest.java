package br.dev.deolho.fundo.fator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CatalogoTest {
    private static final Documento DOC =
            Documento.de("https://exemplo.gov/a.txt", "a".getBytes(StandardCharsets.UTF_8), Instant.EPOCH, "CC BY 4.0");

    @Test
    void cadaSerieTemCodigoUnicoFonteELicenca() {
        var porCodigo = Catalogo.porCodigo();
        assertThat(porCodigo).hasSize(Catalogo.SERIES.size()).hasSize(17);
        assertThat(porCodigo.keySet().iterator().next()).isEqualTo("enso-oni");
        for (var d : Catalogo.SERIES) {
            assertThat(d.codigo()).matches("[a-z0-9]+(-[a-z0-9]+)*");
            assertThat(d.grupo()).isIn("clima", "insumos", "produtos", "energia", "safra");
            assertThat(d.frequencia()).isIn("trimestral móvel", "mensal", "por levantamento");
            assertThat(d.fonte().pagina()).startsWith("https://");
            assertThat(d.fonte().licencaUrl()).startsWith("https://");
            assertThat(d.fonte().licenca()).isNotBlank();
            assertThat(d.metodo()).isNotBlank();
        }
        for (var p : PinkSheet.PRODUTOS) assertThat(porCodigo).containsKey(p.serie());
        assertThat(porCodigo.get("pink-ureia").fonte()).isEqualTo(Catalogo.BANCO_MUNDIAL);
        assertThat(porCodigo.get("pink-ureia").nome()).isEqualTo("Ureia (Pink Sheet)");
        assertThat(porCodigo.get("pink-brent").grupo()).isEqualTo("energia");
        assertThat(porCodigo.get("enso-prob-la-nina").nome()).contains("La Niña");
        assertThat(porCodigo.get("enso-prob-la-nina").fonte().licenca()).isEqualTo(Catalogo.CPC.licenca());
        assertThat(porCodigo.get("anp-diesel-s10").metodo()).contains("S500");
        assertThat(porCodigo.get(LevantamentoConab.PRODUCAO).unidade()).isEqualTo("mil t");
        assertThat(porCodigo.get(LevantamentoConab.PRODUCAO).fonte()).isEqualTo(Catalogo.CONAB);
    }

    @Test
    void lacunasTemMotivoEData() {
        assertThat(Catalogo.LACUNAS).hasSize(5);
        assertThat(Catalogo.LACUNAS).allSatisfy(l -> {
            assertThat(l.motivo()).isNotBlank();
            assertThat(l.conferidoEm()).isEqualTo("2026-12-07");
        });
        assertThat(Catalogo.LACUNAS).extracting(Catalogo.Lacuna::fonte).contains("INMET", "Conab");
    }

    @Test
    void lotesDeCadaFonte() {
        var oni = Lote.enso(DOC, "enso-oni", Recortes.texto("oni.ascii.txt"));
        assertThat(oni.documento()).isEqualTo(DOC);
        assertThat(oni.series()).singleElement().satisfies(s -> {
            assertThat(s.codigo()).isEqualTo("enso-oni");
            assertThat(s.unidade()).isNull();
            assertThat(s.especificacao()).isNull();
            assertThat(s.pontos()).hasSize(22);
        });
        var prob = Lote.probabilidades(DOC, Recortes.texto("enso-probabilidades.html"));
        assertThat(prob.series())
                .extracting(Lote.SerieLida::codigo)
                .containsExactly("enso-prob-el-nino", "enso-prob-neutro", "enso-prob-la-nina");
        assertThat(prob.series().get(2).pontos().getLast().valor()).isEqualByComparingTo("33");
        assertThat(prob.series().get(1).pontos().getLast().valor()).isEqualByComparingTo("61");
        assertThat(prob.series().get(0).pontos().getLast().valor()).isEqualByComparingTo("6");
        var pink = Lote.pinkSheet(DOC, Recortes.bytes("CMO-Historical-Data-Monthly.xlsx"));
        assertThat(pink.series()).hasSize(8);
        assertThat(pink.series().getFirst().unidade()).isEqualTo("$/mt");
        assertThat(pink.series().getFirst().especificacao()).startsWith("Urea,");
        assertThat(pink.series().getFirst().pontos()).hasSize(12);
        var anp = Lote.dieselAnp(DOC, Recortes.texto("anp-diesel-2026-11.csv"));
        assertThat(anp.series()).singleElement().satisfies(s -> {
            assertThat(s.codigo()).isEqualTo("anp-diesel-s10");
            assertThat(s.pontos()).hasSize(3);
        });
        var conab = Lote.conab(DOC, Recortes.latin1("LevantamentoGraos.txt"));
        assertThat(conab.series())
                .extracting(Lote.SerieLida::codigo)
                .containsExactly("conab-area", "conab-producao", "conab-produtividade");
        assertThat(conab.series().get(1).pontos()).hasSize(8);
    }

    @Test
    void serieLidaRecusaCodigoForaDoCatalogoEPontoRepetido() {
        var ponto = Ponto.publicado("2026M11", LocalDate.of(2026, 11, 1), "", BigDecimal.ONE, null);
        assertThatThrownBy(() -> Lote.SerieLida.doCatalogo("pink-cafe", List.of(ponto)))
                .hasMessageContaining("fora do catálogo: pink-cafe");
        assertThatThrownBy(() -> Lote.SerieLida.doCatalogo("pink-ureia", List.of(ponto, ponto)))
                .hasMessageContaining("Ponto repetido em pink-ureia: 2026M11");
        var outroRecorte = new Ponto("2026M11", LocalDate.of(2026, 11, 1), "SP", BigDecimal.ONE, null, 2);
        assertThat(Lote.SerieLida.doCatalogo("anp-diesel-s10", List.of(ponto, outroRecorte))
                        .pontos())
                .hasSize(2);
    }

    @Test
    void documentoCalculaOSha256EValida() {
        assertThat(DOC.sha256()).isEqualTo("ca978112ca1bbdcafac231b39a23dc4da786eff8147c4e72b9807785afee48bb");
        assertThat(DOC.tamanho()).isEqualTo(1);
        assertThat(DOC.licenca()).isEqualTo("CC BY 4.0");
        assertThat(DOC.coletadoEm()).isEqualTo(Instant.EPOCH);
        assertThatThrownBy(() -> Documento.de("ftp://x", new byte[] {1}, Instant.EPOCH, "x"))
                .hasMessageContaining("URL inválida");
        assertThatThrownBy(() -> Documento.de("https://x", new byte[0], Instant.EPOCH, "x"))
                .hasMessageContaining("Arquivo vazio");
        assertThatThrownBy(() -> new Documento("https://x", "abc", 1, Instant.EPOCH, "x"))
                .hasMessageContaining("SHA-256 inválido");
        assertThat(new Documento("http://x", "0".repeat(64), 1, Instant.EPOCH, "x").url())
                .isEqualTo("http://x");
    }

    @Test
    void pontoValida() {
        var data = LocalDate.of(2026, 1, 1);
        assertThatThrownBy(() -> new Ponto(" ", data, "", BigDecimal.ONE, null, null))
                .hasMessageContaining("Período vazio");
        assertThatThrownBy(() -> new Ponto("p", data, " SP", BigDecimal.ONE, null, null))
                .hasMessageContaining("espaço nas pontas");
        assertThatThrownBy(() -> new Ponto("p", data, "", BigDecimal.ONE, null, 0))
                .hasMessageContaining("Observações < 1");
        assertThat(new Ponto("p", data, "", BigDecimal.ONE, null, 1).observacoes())
                .isEqualTo(1);
        assertThatThrownBy(() -> new Ponto(null, data, "", BigDecimal.ONE, null, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Ponto("p", null, "", BigDecimal.ONE, null, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Ponto("p", data, null, BigDecimal.ONE, null, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Ponto("p", data, "", null, null, null)).isInstanceOf(NullPointerException.class);
    }
}
