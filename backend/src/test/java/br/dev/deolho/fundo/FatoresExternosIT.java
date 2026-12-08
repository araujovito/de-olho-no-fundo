package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.fator.Documento;
import br.dev.deolho.fundo.fator.Lote;
import br.dev.deolho.fundo.fator.Recortes;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Gravação idempotente, revisão de valor e a API de fatores externos, a partir dos recortes oficiais. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class FatoresExternosIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Instant COLETA = Instant.parse("2026-12-07T21:00:00Z");

    @Autowired
    FatoresExternos fatores;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    MockMvc mvc;

    private static Documento documento(String url, byte[] bytes, String licenca) {
        return Documento.de(url, bytes, COLETA, licenca);
    }

    private void importarTudo() {
        var oni = Recortes.bytes("oni.ascii.txt");
        fatores.gravar(Lote.enso(
                documento(ImportarFatores.ONI.toString(), oni, "domínio público"),
                "enso-oni",
                new String(oni, StandardCharsets.UTF_8)));
        var prob = Recortes.bytes("enso-probabilidades.html");
        fatores.gravar(Lote.probabilidades(
                documento(ImportarFatores.PROBABILIDADES.toString(), prob, "domínio público"),
                new String(prob, StandardCharsets.UTF_8)));
        var xlsx = Recortes.bytes("CMO-Historical-Data-Monthly.xlsx");
        fatores.gravar(Lote.pinkSheet(documento("https://thedocs.worldbank.org/x.xlsx", xlsx, "CC BY 4.0"), xlsx));
        var anp = Recortes.bytes("anp-diesel-2026-11.csv");
        fatores.gravar(Lote.dieselAnp(
                documento("https://www.gov.br/anp/x/11-diesel-gnv.csv", anp, "dados abertos"), CsvCvm.texto(anp)));
        var conab = Recortes.bytes("LevantamentoGraos.txt");
        fatores.gravar(
                Lote.conab(documento(ImportarFatores.CONAB.toString(), conab, "CC BY-ND 3.0"), CsvCvm.texto(conab)));
    }

    private int pontos() {
        return banco.queryForObject("select count(*) from fator_ponto", Integer.class);
    }

    @Test
    void reimportarOsMesmosArquivosNaoDuplicaNada() {
        importarTudo();
        int pontos = pontos();
        int documentos = banco.queryForObject("select count(*) from fator_documento", Integer.class);
        // ONI 22 + probabilidades 3 x 9 + Pink Sheet 8 x 12 + diesel 3 + Conab 8 + 8 + 8
        assertThat(pontos).isEqualTo(22 + 27 + 96 + 3 + 24);
        assertThat(documentos).isEqualTo(5);

        var oni = Recortes.bytes("oni.ascii.txt");
        var r = fatores.gravar(Lote.enso(
                documento(ImportarFatores.ONI.toString(), oni, "domínio público"),
                "enso-oni",
                new String(oni, StandardCharsets.UTF_8)));
        assertThat(r).isEqualTo(new FatoresExternos.Resultado(0, 0, 22));
        importarTudo();
        assertThat(pontos()).isEqualTo(pontos);
        assertThat(banco.queryForObject("select count(*) from fator_documento", Integer.class))
                .isEqualTo(documentos);
        // as 17 do catálogo menos o RONI, que este teste não importa
        assertThat(banco.queryForObject("select count(*) from fator_serie", Integer.class))
                .isEqualTo(16);
    }

    @Test
    void valorRevisadoViraVersaoNovaComODocumentoNovo() throws Exception {
        importarTudo();
        var revisado = new String(Recortes.bytes("oni.ascii.txt"), StandardCharsets.UTF_8)
                        .replace("SON 2026  29.44   2.73", "SON 2026  29.40   2.69")
                + "  OND 2026  29.50   2.80\n";
        var bytes = revisado.getBytes(StandardCharsets.UTF_8);
        var r = fatores.gravar(
                Lote.enso(documento(ImportarFatores.ONI.toString(), bytes, "domínio público"), "enso-oni", revisado));
        assertThat(r).isEqualTo(new FatoresExternos.Resultado(1, 1, 21));
        assertThat(banco.queryForObject(
                        "select count(*) from fator_documento where fonte_url=?",
                        Integer.class,
                        ImportarFatores.ONI.toString()))
                .isEqualTo(2);

        mvc.perform(get("/api/fatores/enso-oni").param("desde", "2026-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pontos", hasSize(2)))
                .andExpect(jsonPath("$.pontos[0].periodo").value("SON 2026"))
                .andExpect(jsonPath("$.pontos[0].valor").value(2.69))
                .andExpect(jsonPath("$.pontos[0].versao").value(2))
                .andExpect(jsonPath("$.pontos[0].documento.sha256")
                        .value(Documento.de("https://x", bytes, COLETA, "x").sha256()))
                .andExpect(jsonPath("$.pontos[1].periodo").value("OND 2026"))
                .andExpect(jsonPath("$.pontos[1].versao").value(1))
                .andExpect(jsonPath("$.serie.ultimoPeriodo").value("OND 2026"))
                .andExpect(jsonPath("$.serie.pontos").value(23));
        // a versão anterior continua guardada
        assertThat(banco.queryForObject(
                        "select valor from fator_ponto where serie='enso-oni' and periodo='SON 2026' and versao=1",
                        java.math.BigDecimal.class))
                .isEqualByComparingTo("2.73");
    }

    @Test
    void catalogoListaTodasAsSeriesComFonteLicencaEUltimaData() throws Exception {
        importarTudo();
        mvc.perform(get("/api/fatores"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aviso", startsWith("Séries que descrevem o ambiente")))
                .andExpect(jsonPath("$.series", hasSize(17)))
                .andExpect(jsonPath("$.series[0].codigo").value("enso-oni"))
                .andExpect(jsonPath("$.series[0].ultimaReferencia").value("2026-10-01"))
                .andExpect(jsonPath("$.series[0].ultimoPeriodo").value("SON 2026"))
                .andExpect(jsonPath("$.series[0].pontos").value(22))
                .andExpect(jsonPath("$.series[0].licenca.url").value("https://www.weather.gov/disclaimer"))
                .andExpect(jsonPath("$.series[0].ultimaColeta").value("2026-12-07T21:00:00Z"))
                // RONI não foi importado neste teste: aparece no catálogo, sem pontos
                .andExpect(jsonPath("$.series[1].codigo").value("enso-roni"))
                .andExpect(jsonPath("$.series[1].pontos").value(0))
                .andExpect(jsonPath("$.series[1].ultimaReferencia", nullValue()))
                .andExpect(jsonPath("$.series[1].unidade").value("°C"))
                .andExpect(jsonPath("$.series[5].codigo").value("pink-ureia"))
                .andExpect(jsonPath("$.series[5].unidade").value("$/mt"))
                .andExpect(jsonPath("$.series[5].especificacao", startsWith("Urea, (Ukraine)")))
                .andExpect(jsonPath("$.series[5].licenca.nome").value("Creative Commons Atribuição 4.0 (CC BY 4.0)"))
                .andExpect(jsonPath("$.series[5].ultimoPeriodo").value("2026M11"))
                .andExpect(jsonPath("$.series[13].codigo").value("anp-diesel-s10"))
                .andExpect(jsonPath("$.series[13].recortes").value(3))
                .andExpect(jsonPath("$.lacunas", hasSize(5)))
                .andExpect(jsonPath("$.lacunas[0].fonte").value("INMET"));
    }

    @Test
    void pontosFiltradosPorDataERecorteComODocumentoDeOrigem() throws Exception {
        importarTudo();
        mvc.perform(get("/api/fatores/anp-diesel-s10").param("recorte", "AC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recorte").value("AC"))
                .andExpect(jsonPath("$.pontos", hasSize(1)))
                .andExpect(jsonPath("$.pontos[0].valor").value(8.201))
                .andExpect(jsonPath("$.pontos[0].observacoes").value(39))
                .andExpect(jsonPath("$.pontos[0].documento.url").value("https://www.gov.br/anp/x/11-diesel-gnv.csv"))
                .andExpect(jsonPath("$.pontos[0].documento.licenca").value("dados abertos"))
                .andExpect(jsonPath("$.pontos[0].documento.coletadoEm").value("2026-12-07T21:00:00Z"));
        mvc.perform(get("/api/fatores/pink-brent").param("desde", "2026-10-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.desde").value("2026-10-01"))
                .andExpect(jsonPath("$.pontos[*].valor", contains(125, 95.3)));
        mvc.perform(get("/api/fatores/enso-prob-la-nina").param("desde", "2027-07"))
                .andExpect(jsonPath("$.pontos", hasSize(1)))
                .andExpect(jsonPath("$.pontos[0].recorte").value("emitida em 2026-11"))
                .andExpect(jsonPath("$.pontos[0].valor").value(33));
        mvc.perform(get("/api/fatores/conab-producao").param("recorte", "MT · SOJA · UNICA"))
                .andExpect(jsonPath("$.pontos[0].periodo").value("2025/26 · 12º LEV"))
                .andExpect(jsonPath("$.pontos[0].valor").value(51621.6));
        mvc.perform(get("/api/fatores/enso-roni"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pontos", hasSize(0)));
    }

    @Test
    void valorRedondoSaiSemNotacaoCientifica() throws Exception {
        importarTudo();
        // MAM 2027: 80% de El Niño; gravado como 80.000000, sem os zeros viraria 8E+1 no JSON
        var corpo = mvc.perform(get("/api/fatores/enso-prob-el-nino").param("desde", "2027-04"))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(corpo).contains("\"periodo\":\"MAM 2027\"").contains("\"valor\":80,");
        assertThat(FatoresExternos.valor(new java.math.BigDecimal("1269.000000"))
                        .toPlainString())
                .isEqualTo("1269");
        assertThat(FatoresExternos.valor(new java.math.BigDecimal("8.201000")).toPlainString())
                .isEqualTo("8.201");
    }

    @Test
    void serieForaDoCatalogoEDataInvalida() throws Exception {
        mvc.perform(get("/api/fatores/cepea-soja")).andExpect(status().isNotFound());
        mvc.perform(get("/api/fatores/enso-oni").param("desde", "11/2026")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/fatores/enso-oni").param("desde", "2026-13")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/fatores/enso-oni").param("desde", "")).andExpect(status().isOk());
    }
}
