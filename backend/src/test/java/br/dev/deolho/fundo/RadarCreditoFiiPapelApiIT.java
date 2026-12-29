package br.dev.deolho.fundo;

import static br.dev.deolho.fundo.RadarCreditoFiiPapelTest.*;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.dev.deolho.fundo.InformeCriCvm.Tipo;
import java.math.BigDecimal;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RadarCreditoFiiPapelApiIT {
    private static PostgreSQLContainer<?> postgres;
    private static final String API = "/api/fundos/papel/";

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry p) {
        String local = System.getenv("FUNDO_PG_TEST_RADAR_URL");
        if (local != null) {
            if (!local.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_radar_teste"))
                throw new IllegalArgumentException("Banco descartável obrigatório");
            p.add("spring.datasource.url", () -> local);
            p.add("spring.datasource.username", () -> "testador");
            p.add("spring.datasource.password", () -> "");
        } else {
            postgres = new PostgreSQLContainer<>("postgres:16-alpine");
            postgres.start();
            p.add("spring.datasource.url", postgres::getJdbcUrl);
            p.add("spring.datasource.username", postgres::getUsername);
            p.add("spring.datasource.password", postgres::getPassword);
        }
    }

    @AfterAll
    static void parar() {
        if (postgres != null) postgres.stop();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    InformesCriGuardados cri;

    @Autowired
    InformesFiiPapel fii;

    @Autowired
    InformeFiiCvm parser;

    @Autowired
    RadarCreditoFiiPapel radar;

    @Autowired
    JdbcTemplate banco;

    @Test
    void semImportacaoNaoConcluiRiscoNemAceitaEscrita() throws Exception {
        mvc.perform(get(API + "kncr11/radar-credito"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacaoFundo").value("NAO_VERIFICADO"))
                .andExpect(jsonPath("$.cobertura").value(nullValue()))
                .andExpect(jsonPath("$.lacunas[0]").value("SEM_INFORME_TRIMESTRAL_NA_REFERENCIA"));
        mvc.perform(get(API + "RURA11/radar-credito")).andExpect(status().isNotFound());
        mvc.perform(post(API + "KNCR11/radar-credito")).andExpect(status().isMethodNotAllowed());
        mvc.perform(get(API + "KNCR11/radar-credito?dataReferencia=ontem")).andExpect(status().isBadRequest());
        mvc.perform(get(API + "KNCR11/radar-credito?pagina=1&tamanhoPagina=20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paginacao.totalPosicoes").value(0))
                .andExpect(jsonPath("$.paginacao.coberturaFiltrada").value(nullValue()));
        for (String consulta : List.of("pagina=0", "tamanhoPagina=101", "codigo=inválido", "vinculo=IGNORADO")) {
            mvc.perform(get(API + "KNCR11/radar-credito?" + consulta)).andExpect(status().isBadRequest());
        }
        assertThat(banco.queryForObject("select count(*) from radar_cri_lote", Integer.class))
                .isZero();
    }

    @Test
    void ligaSomenteMesCodigoEChaveExatosComProva() throws Exception {
        var lote = new InformeCriCvm().ler(zip(false, false), MES, COLETA);
        assertThat(cri.gravar(lote)).isTrue();
        assertThat(cri.gravar(lote)).isFalse();
        String cnpj = InformesFiiPapel.CLASSES.get("KNCR11");
        var data = MES.plusDays(29);
        var ativos = List.of(
                new InformeFiiCvm.AtivoFii(
                        1,
                        "CRI",
                        "Teste " + CODIGO,
                        CNPJ,
                        CNPJ,
                        "2",
                        "1",
                        null,
                        null,
                        null,
                        null,
                        new BigDecimal("60"),
                        2),
                new InformeFiiCvm.AtivoFii(
                        2,
                        "CRI",
                        "Teste " + CODIGO,
                        CNPJ,
                        CNPJ,
                        "2",
                        "0",
                        null,
                        null,
                        null,
                        null,
                        new BigDecimal("40"),
                        3));
        fii.gravarTrimestral(
                "KNCR11",
                new InformeFiiCvm.LoteTrimestral(
                        cnpj,
                        List.of(
                                new InformeFiiCvm.TrimestreFii(data, 1, data.plusDays(5), "FII fictício", ativos),
                                new InformeFiiCvm.TrimestreFii(
                                        data.plusMonths(3),
                                        1,
                                        data.plusMonths(3).plusDays(5),
                                        "FII fictício",
                                        ativos)),
                        InformeFiiCvm.fonteTrimestral(2026),
                        List.of("teste.csv"),
                        "ab".repeat(32),
                        COLETA));
        mvc.perform(get(API + "KNCR11/radar-credito?dataReferencia=" + data))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fonteCri.competencia").value(MES.toString()))
                .andExpect(jsonPath("$.fonteCri.arquivoSha256").value(lote.sha256()))
                .andExpect(jsonPath("$.cobertura.fracaoValorLigado").value(0.6))
                .andExpect(jsonPath("$.posicoes[0].vinculo").value("CONFIRMADO_CODIGO_CHAVE"))
                .andExpect(jsonPath("$.posicoes[0].evidencia.classe.estado").value("EM_ATRASO_DECLARADO"))
                .andExpect(jsonPath("$.posicoes[0].evidencia.lastro.estado").value("SINAL_DECLARADO"))
                .andExpect(jsonPath("$.posicoes[0].evidencia.registroGeral").value(3))
                .andExpect(
                        jsonPath("$.posicoes[0].evidencia.classe.registroCsv").value(3))
                .andExpect(jsonPath("$.posicoes[1].vinculo").value("IDENTIDADE_DIVERGENTE"))
                .andExpect(jsonPath("$.posicoes[1].evidencia").value(nullValue()))
                .andExpect(jsonPath("$.situacaoFundo").value("NAO_VERIFICADO"));
        var uri = API + "KNCR11/radar-credito?dataReferencia=" + data;
        mvc.perform(get(uri + "&codigo=" + CODIGO + "&pagina=2&tamanhoPagina=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posicoes", hasSize(1)))
                .andExpect(jsonPath("$.posicoes[0].ordem").value(2))
                .andExpect(jsonPath("$.paginacao.totalPosicoes").value(2))
                .andExpect(jsonPath("$.paginacao.totalPaginas").value(2))
                .andExpect(jsonPath("$.paginacao.coberturaFiltrada.valorCriCra").value(100))
                .andExpect(jsonPath("$.cobertura.fracaoValorLigado").value(0.6))
                .andExpect(jsonPath("$.lacunas", hasItem("POSICOES_SEM_VINCULO_CONFIRMADO")));
        mvc.perform(get(uri + "&estadoClasse=EM_ATRASO_DECLARADO&estadoLastro=SINAL_DECLARADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posicoes", hasSize(1)))
                .andExpect(jsonPath("$.posicoes[0].ordem").value(1))
                .andExpect(jsonPath("$.paginacao.tamanhoPagina").value(50))
                .andExpect(jsonPath("$.paginacao.coberturaFiltrada.valorCriCra").value(60))
                .andExpect(jsonPath("$.cobertura.valorCriCra").value(100));
        mvc.perform(get(uri + "&vinculo=IDENTIDADE_DIVERGENTE&estadoClasse=EM_ATRASO_DECLARADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posicoes", hasSize(0)))
                .andExpect(jsonPath("$.paginacao.totalPaginas").value(0))
                .andExpect(jsonPath("$.paginacao.coberturaFiltrada.fracaoValorLigado")
                        .value(nullValue()));
        mvc.perform(get(uri + "&pagina=2147483647&tamanhoPagina=100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posicoes", hasSize(0)))
                .andExpect(jsonPath("$.paginacao.totalPosicoes").value(2));
        mvc.perform(get(API + "KNCR11/radar-credito"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fonteCri").value(nullValue()))
                .andExpect(jsonPath("$.posicoes[0].vinculo").value("SEM_LOTE_CRI"));
    }

    @Test
    void cargaCraIndependenteEApiPreservaEscopos(@TempDir Path dir) throws Exception {
        gravarPosicaoSinteticaCra();
        var uri = API + "KNCR11/radar-credito?dataReferencia=2026-09-30";
        mvc.perform(get(uri))
                .andExpect(jsonPath("$.fonteCra").value(nullValue()))
                .andExpect(jsonPath("$.posicoes[0].vinculo").value("SEM_LOTE_CRA"));
        var zip = zipCra();
        Files.write(dir.resolve("inf_mensal_cra_2026.zip"), zip);
        var args = new DefaultApplicationArguments("--radar-cra.competencia=2026-09", "--radar-cra.dir=" + dir);
        new ImportarRadarCra(cri).run(args);
        new ImportarRadarCra(cri).run(args);

        assertThat(banco.queryForObject("select count(*) from radar_cra_lote", Integer.class))
                .isEqualTo(1);
        assertThat(banco.queryForObject("select count(*) from radar_cri_lote", Integer.class))
                .isZero();
        mvc.perform(get(uri))
                .andExpect(jsonPath("$.fonteCri").value(nullValue()))
                .andExpect(jsonPath("$.fonteCra.arquivoSha256").value(CsvCvm.sha256(zip)))
                .andExpect(jsonPath("$.fonteCra.arquivosCsv", hasItem("inf_mensal_cra_direitos_creditorios_2026.csv")))
                .andExpect(jsonPath("$.posicoes[0].vinculo").value("CONFIRMADO_CODIGO_CHAVE"))
                .andExpect(jsonPath("$.posicoes[0].tipoInforme").value("CRA"))
                .andExpect(jsonPath("$.posicoes[0].valorFii").value(60))
                .andExpect(jsonPath("$.posicoes[0].evidencia.lastro.creditos").value(100))
                .andExpect(jsonPath("$.posicoes[0].evidencia.classe.estado").value("EM_ATRASO_DECLARADO"))
                .andExpect(jsonPath("$.situacaoFundo").value("NAO_VERIFICADO"));
    }

    @Test
    void importaCraOficialVinculaPosicaoSinteticaESemInventarCodigoNoFiiOficial() throws Exception {
        String c = System.getenv("FUNDO_FIXTURE_CVM_CRA_DIR"), f = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(c != null && f != null, "ZIPs oficiais opcionais");
        var lote = new InformeCriCvm()
                .ler(Tipo.CRA, Files.readAllBytes(Path.of(c, "inf_mensal_cra_2026.zip")), MES, COLETA);
        assertThat(lote.sha256()).isEqualTo("f298d747f265f87db6dcd5f9aaf5e5063ca20fc266d8729ce06dd61b3fe0a96b");
        assertThat(lote.emissoes()).hasSize(656);
        assertThat(lote.classes()).hasSize(1194);
        assertThat(cri.gravar(lote)).isTrue();

        gravarPosicaoSinteticaCra();
        mvc.perform(get(API + "KNCR11/radar-credito?dataReferencia=2026-09-30"))
                .andExpect(jsonPath("$.fonteCra.classes").value(1194))
                .andExpect(jsonPath("$.posicoes[0].tipoInforme").value("CRA"))
                .andExpect(jsonPath("$.posicoes[0].evidencia.certificado").value("BRAPCSCRA0T1"))
                .andExpect(jsonPath("$.posicoes[0].evidencia.classe.estado").value("EM_ATRASO_DECLARADO"))
                .andExpect(jsonPath("$.situacaoFundo").value("NAO_VERIFICADO"));

        byte[] fiiZip = Files.readAllBytes(Path.of(f, "inf_trimestral_fii_2026.zip"));
        assertThat(CsvCvm.sha256(fiiZip)).isEqualTo("7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe");
        fii.gravarTrimestral(
                "MXRF11", parser.lerTrimestralFundo(fiiZip, 2026, COLETA, InformesFiiPapel.CLASSES.get("MXRF11")));
        mvc.perform(get(API + "MXRF11/radar-credito?dataReferencia=2026-09-30"))
                .andExpect(jsonPath("$.fonteCra.classes").value(1194))
                .andExpect(jsonPath("$.cobertura.posicoesCriCra").value(98))
                .andExpect(jsonPath("$.cobertura.posicoesLigadas").value(0));
    }

    private void gravarPosicaoSinteticaCra() {
        var data = MES.plusDays(29);
        var ativos = List.of(new InformeFiiCvm.AtivoFii(
                1,
                "CRI/CRA",
                "Posição sintética " + CRA,
                CNPJ,
                CNPJ,
                "10",
                "1",
                null,
                null,
                null,
                null,
                new BigDecimal("60"),
                2));
        fii.gravarTrimestral(
                "KNCR11",
                new InformeFiiCvm.LoteTrimestral(
                        InformesFiiPapel.CLASSES.get("KNCR11"),
                        List.of(new InformeFiiCvm.TrimestreFii(data, 1, data.plusDays(5), "FII fictício", ativos)),
                        InformeFiiCvm.fonteTrimestral(2026),
                        List.of("teste.csv"),
                        "cd".repeat(32),
                        COLETA));
    }

    @Test
    void recorteRealComFontesOficiais() throws Exception {
        String c = System.getenv("FUNDO_FIXTURE_MXRF_DIR"), f = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(c != null && f != null, "ZIPs oficiais opcionais");
        var lote = new InformeCriCvm().ler(Files.readAllBytes(Path.of(c, "inf_mensal_cri_2026.zip")), MES, COLETA);
        assumeTrue(
                lote.sha256().equals("46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a"),
                "recorte documental fixo");
        assertThat(lote.emissoes()).hasSize(2490);
        assertThat(lote.classes()).hasSize(5036);
        cri.gravar(lote);
        byte[] zip = Files.readAllBytes(Path.of(f, "inf_trimestral_fii_2026.zip"));
        assumeTrue(CsvCvm.sha256(zip).equals("7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe"));
        for (var ticker : List.of("KNCR11", "KNSC11", "MXRF11")) {
            fii.gravarTrimestral(
                    ticker, parser.lerTrimestralFundo(zip, 2026, COLETA, InformesFiiPapel.CLASSES.get(ticker)));
            var r = radar.consultar(ticker, MES.plusDays(29)).orElseThrow();
            System.out.println(ticker + " " + r.cobertura() + " "
                    + r.posicoes().stream()
                            .collect(java.util.stream.Collectors.groupingBy(
                                    RadarCreditoFiiPapel.Posicao::vinculo, java.util.stream.Collectors.counting())));
            mvc.perform(get(API + ticker + "/radar-credito?dataReferencia=2026-09-30"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.situacaoFundo").value("NAO_VERIFICADO"));
            if (ticker.equals("MXRF11"))
                assertThat(r.cobertura().posicoesLigadas()).isZero();
            else {
                assertThat(r.cobertura().posicoesLigadas()).isEqualTo(ticker.equals("KNCR11") ? 115 : 119);
                assertThat(r.cobertura().fracaoValorLigado())
                        .isEqualByComparingTo(ticker.equals("KNCR11") ? "0.74540443" : "0.67102521");
                assertThat(r.posicoes())
                        .anyMatch(p -> p.evidencia() != null
                                && p.evidencia().classe().estado()
                                        == RadarCreditoFiiPapel.EstadoClasse.EM_ATRASO_DECLARADO);
                assertThat(r.posicoes())
                        .anyMatch(p -> p.evidencia() != null
                                && p.evidencia().lastro().estado()
                                        == RadarCreditoFiiPapel.EstadoLastro.SINAL_DECLARADO);
                if (ticker.equals("KNCR11")) {
                    mvc.perform(get(API + ticker + "/radar-credito?dataReferencia=2026-09-30"
                                    + "&vinculo=CONFIRMADO_CODIGO_CHAVE&pagina=2&tamanhoPagina=10"))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.cobertura.posicoesCriCra").value(153))
                            .andExpect(jsonPath("$.paginacao.totalPosicoes").value(115))
                            .andExpect(jsonPath("$.paginacao.totalPaginas").value(12))
                            .andExpect(jsonPath("$.posicoes", hasSize(10)));
                    assertThat(r.posicoes())
                            .anyMatch(p -> "24K1883748".equals(p.codigo())
                                    && p.evidencia() != null
                                    && p.evidencia().classe().estado()
                                            == RadarCreditoFiiPapel.EstadoClasse.ADIMPLENTE_DECLARADO
                                    && p.evidencia().lastro().estado()
                                            == RadarCreditoFiiPapel.EstadoLastro.SINAL_DECLARADO);
                    assertThat(r.posicoes())
                            .anyMatch(p -> "24C1475908".equals(p.codigo())
                                    && p.evidencia() != null
                                    && p.evidencia().classe().estado()
                                            == RadarCreditoFiiPapel.EstadoClasse.EM_ATRASO_DECLARADO
                                    && p.evidencia().lastro().estado()
                                            == RadarCreditoFiiPapel.EstadoLastro.NAO_VERIFICADO);
                    assertThat(r.posicoes())
                            .anyMatch(p -> "25B3552755".equals(p.codigo())
                                    && p.evidencia() != null
                                    && p.evidencia().classe().estado()
                                            == RadarCreditoFiiPapel.EstadoClasse.ADIMPLENTE_DECLARADO
                                    && p.evidencia().lastro().estado()
                                            == RadarCreditoFiiPapel.EstadoLastro.SEM_SINAL_NOS_CAMPOS);
                }
            }
        }
    }
}
