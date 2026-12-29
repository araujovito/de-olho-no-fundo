package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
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

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HistoricoCarteiraFiiPapelApiIT {
    private static final String BASE = "/api/v1/fundos/papel/";
    private static final String KNCR = "16706958000132";
    private static final String HASH = "ab".repeat(32);
    private static final Instant COLETA = Instant.parse("2026-12-27T12:30:00Z");
    private static PostgreSQLContainer<?> postgres;

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        String local = System.getenv("FUNDO_PG_TEST_API_URL");
        if (local != null) {
            if (!local.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_api_teste"))
                throw new IllegalArgumentException("FUNDO_PG_TEST_API_URL deve apontar para carteira_api_teste local");
            propriedades.add("spring.datasource.url", () -> local);
            propriedades.add("spring.datasource.username", () -> "testador");
            propriedades.add("spring.datasource.password", () -> "");
        } else {
            postgres = new PostgreSQLContainer<>("postgres:16-alpine");
            postgres.start();
            propriedades.add("spring.datasource.url", postgres::getJdbcUrl);
            propriedades.add("spring.datasource.username", postgres::getUsername);
            propriedades.add("spring.datasource.password", postgres::getPassword);
        }
    }

    @AfterAll
    static void pararBanco() {
        if (postgres != null) postgres.stop();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    InformesFiiPapel gravador;

    @Autowired
    InformeFiiCvm parser;

    @Test
    void selecionaClasseEDataExatasComVersaoPaginacaoETotaisIndependentes() throws Exception {
        gravar(
                "KNCR11",
                trimestre("2026-06-30", 1, ativo(1, "CRI", "Outro", "7", 2)),
                trimestre(
                        "2026-06-30",
                        2,
                        ativo(1, "CRI", "CRI XP 24A1234567", "11.05", 3),
                        ativo(2, "Cotas FII", "Fundo exemplo", "20", 4),
                        ativo(3, "CRI", "Emissor sem código", "30.05", 5),
                        ativo(4, "CRA", "CRA 25A7654321", "40", 6)),
                trimestre("2026-09-30", 1, ativo(1, "CRI", "Outro trimestre", "300", 10)));
        gravar("KNSC11", trimestre("2026-06-30", 3, ativo(1, "CRI", "Outro fundo", "600", 12)));
        banco.update(
                "update ativo_trimestral_fii set registro_csv=null"
                        + " where cnpj_classe=? and data_referencia=? and versao=2 and ordem=3",
                KNCR,
                LocalDate.parse("2026-06-30"));

        mvc.perform(get(BASE + "kncr11/carteira/competencias").param("tamanho", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cnpjClasse").value(KNCR))
                .andExpect(jsonPath("$.informes.totalItens").value(3))
                .andExpect(jsonPath("$.informes.temProxima").value(true))
                .andExpect(jsonPath("$.informes.itens[*].dataReferencia", contains("2026-09-30", "2026-06-30")))
                .andExpect(jsonPath("$.informes.itens[*].versao", contains(1, 2)));
        mvc.perform(get(BASE + "KNCR11/carteira/competencias")
                        .param("tamanho", "2")
                        .param("pagina", "1"))
                .andExpect(jsonPath("$.informes.itens[*].versao", contains(1)))
                .andExpect(jsonPath("$.informes.temProxima").value(false));

        var rota = BASE + "KNCR11/carteira";
        mvc.perform(get(rota)
                        .param("dataReferencia", "2026-06-30")
                        .param("tamanho", "1")
                        .param("tipo", "CRI"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trimestral").doesNotExist())
                .andExpect(jsonPath("$.mensal").doesNotExist())
                .andExpect(jsonPath("$.informe.versao").value(2))
                .andExpect(jsonPath("$.informe.arquivoSha256").value(HASH))
                .andExpect(jsonPath("$.informe.posicoes").value(4))
                .andExpect(jsonPath("$.totaisPorTipo[*].tipo", contains("CRA", "CRI", "Cotas FII")))
                .andExpect(jsonPath("$.totaisPorTipo[1].valorReais").value(41.1))
                .andExpect(jsonPath("$.coberturaCriCra.posicoes").value(3))
                .andExpect(jsonPath("$.coberturaCriCra.posicoesComCodigo").value(2))
                .andExpect(jsonPath("$.coberturaCriCra.posicoesSemCodigo").value(1))
                .andExpect(jsonPath("$.coberturaCriCra.valorComCodigoReais").value(51.05))
                .andExpect(jsonPath("$.coberturaCriCra.valorSemCodigoReais").value(30.05))
                .andExpect(jsonPath("$.ativos.totalItens").value(2))
                .andExpect(jsonPath("$.ativos.temProxima").value(true))
                .andExpect(jsonPath("$.ativos.itens[*].ordem", contains(1)))
                .andExpect(jsonPath("$.ativos.itens[0].registroCsv").value(3))
                .andExpect(jsonPath(
                        "$.lacunas", contains("CRI_CRA_SEM_CODIGO_IDENTIFICADO", "POSICOES_SEM_REGISTRO_CSV")));
        mvc.perform(get(rota)
                        .param("dataReferencia", "2026-06-30")
                        .param("tamanho", "1")
                        .param("tipo", "CRI")
                        .param("pagina", "1"))
                .andExpect(jsonPath("$.ativos.itens[*].ordem", contains(3)))
                .andExpect(jsonPath("$.ativos.temProxima").value(false));
        mvc.perform(get(rota)
                        .param("dataReferencia", "2026-06-30")
                        .param("tamanho", "1")
                        .param("tipo", "CRI")
                        .param("pagina", "2"))
                .andExpect(jsonPath("$.ativos.itens", hasSize(0)))
                .andExpect(jsonPath("$.ativos.totalItens").value(2));
        mvc.perform(get(rota).param("dataReferencia", "2026-06-30").param("versao", "1"))
                .andExpect(jsonPath("$.informe.versao").value(1))
                .andExpect(jsonPath("$.ativos.itens[0].valor").value(7));
    }

    @Test
    void distingueDataAusenteVersaoAusenteEInformeEntregueSemPosicoes() throws Exception {
        gravar("KNSC11", trimestre("2026-09-30", 1));
        var rota = BASE + "KNSC11/carteira";
        mvc.perform(get(rota).param("dataReferencia", "2026-08-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.informe").isEmpty())
                .andExpect(jsonPath("$.coberturaCriCra").isEmpty())
                .andExpect(jsonPath("$.lacunas", contains("SEM_INFORME_TRIMESTRAL_NO_RECORTE")));
        mvc.perform(get(rota).param("dataReferencia", "2026-09-30").param("versao", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.informe").isEmpty())
                .andExpect(jsonPath("$.versaoSolicitada").value(2));
        mvc.perform(get(rota).param("dataReferencia", "2026-09-30"))
                .andExpect(jsonPath("$.informe.versao").value(1))
                .andExpect(jsonPath("$.ativos.totalItens").value(0))
                .andExpect(jsonPath("$.lacunas", contains("INFORME_TRIMESTRAL_SEM_POSICOES")));
        mvc.perform(get(BASE + "MXRF11/carteira/competencias"))
                .andExpect(jsonPath("$.lacunas", contains("SEM_INFORMES_TRIMESTRAIS")));
    }

    @Test
    void validaPaginacaoTipoVersaoDataECatalogo() throws Exception {
        var rota = BASE + "KNCR11/carteira";
        mvc.perform(get(rota)).andExpect(status().isBadRequest());
        mvc.perform(get(rota).param("dataReferencia", "2026-02-30")).andExpect(status().isBadRequest());
        mvc.perform(get(rota).param("dataReferencia", "2026-09-30").param("versao", "0"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(rota).param("dataReferencia", "2026-09-30").param("pagina", "-1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(rota).param("dataReferencia", "2026-09-30").param("tipo", " "))
                .andExpect(status().isBadRequest());
        mvc.perform(get(rota + "/competencias").param("tamanho", "201")).andExpect(status().isBadRequest());
        for (var ticker : List.of("RURA11", "CVBI11", "KNIP11", "KNHY11", "desconhecido")) {
            mvc.perform(get(BASE + ticker + "/carteira/competencias")).andExpect(status().isNotFound());
            mvc.perform(get(BASE + ticker + "/carteira").param("dataReferencia", "2026-09-30"))
                    .andExpect(status().isNotFound());
        }
    }

    @Test
    void comparadorUsaDataComumEMantemFundosSemMetricasComparaveis() throws Exception {
        gravar(
                "KNCR11",
                trimestre("2026-06-30", 1, ativo(1, "CRI", "Outra versão", "5", 2)),
                trimestre("2026-06-30", 2, ativo(1, "CRI", "CRI XP 24A1234567", "100", 3)),
                trimestre("2026-09-30", 1, ativo(1, "CRI", "Outro trimestre", "400", 4)));
        gravar("KNSC11", trimestre("2026-06-30", 1, ativo(1, "CRI", "Sem código", "200", 5)));
        gravar("HCTR11", trimestre("2026-09-30", 1, ativo(1, "CRI", "Outra data", "900", 6)));
        gravar("MXRF11", trimestre("2026-06-30", 1));
        gravar("MCCI11", trimestre("2026-06-30", 1, ativo(1, "CRI", "Exemplo", "3", 7)));
        banco.update(
                "update informe_trimestral_fii set valor_total=11 where cnpj_classe=?",
                InformesFiiPapel.CLASSES.get("MCCI11"));

        var rota = BASE + "comparacao-carteira";
        mvc.perform(get(rota)
                        .param("tickers", " mxrf11, KNSC11,hctr11,KNCR11,MCCI11 ")
                        .param("dataReferencia", "2026-06-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataReferencia").value("2026-06-30"))
                .andExpect(jsonPath("$.moeda").value("BRL"))
                .andExpect(jsonPath("$.comparacaoDisponivel").value(true))
                .andExpect(jsonPath("$.fundosComparaveis").value(2))
                .andExpect(jsonPath("$.fundos[*].ticker", contains("HCTR11", "KNCR11", "KNSC11", "MCCI11", "MXRF11")))
                .andExpect(jsonPath("$.fundos[0].informe").isEmpty())
                .andExpect(jsonPath("$.fundos[0].metricas").isEmpty())
                .andExpect(jsonPath("$.fundos[0].lacunas", contains("SEM_INFORME_TRIMESTRAL_NO_RECORTE")))
                .andExpect(jsonPath("$.fundos[1].informe.dataReferencia").value("2026-06-30"))
                .andExpect(jsonPath("$.fundos[1].informe.versao").value(2))
                .andExpect(jsonPath("$.fundos[1].metricas.valorDeclaradoReais").value(100))
                .andExpect(jsonPath("$.fundos[1].metricas.coberturaCriCra.valorComCodigoReais")
                        .value(100))
                .andExpect(jsonPath("$.fundos[2].informe.dataReferencia").value("2026-06-30"))
                .andExpect(jsonPath("$.fundos[2].metricas.valorDeclaradoReais").value(200))
                .andExpect(jsonPath("$.fundos[2].metricas.coberturaCriCra.valorSemCodigoReais")
                        .value(200))
                .andExpect(jsonPath("$.fundos[2].lacunas", contains("CRI_CRA_SEM_CODIGO_IDENTIFICADO")))
                .andExpect(jsonPath("$.fundos[3].informe.valorTotal").value(11))
                .andExpect(jsonPath("$.fundos[3].metricas").isEmpty())
                .andExpect(jsonPath(
                        "$.fundos[3].lacunas",
                        contains("POSICOES_DIVERGENTES_DO_INFORME", "CRI_CRA_SEM_CODIGO_IDENTIFICADO")))
                .andExpect(jsonPath("$.fundos[4].informe.posicoes").value(0))
                .andExpect(jsonPath("$.fundos[4].metricas").isEmpty());

        mvc.perform(get(rota).param("tickers", "KNCR11,KNSC11").param("dataReferencia", "2026-09-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comparacaoDisponivel").value(false))
                .andExpect(jsonPath("$.fundosComparaveis").value(1))
                .andExpect(jsonPath("$.fundos[1].informe").isEmpty());
    }

    @Test
    void fontesContestadasPreservamHistoricoSemCompararEIsolamCompetenciaClasse() throws Exception {
        gravar(
                "KNCR11",
                trimestre("2026-06-30", 1, ativo(1, "CRI", "CRI 24A1234567", "50", 2)),
                trimestre("2026-09-30", 1, ativo(1, "CRI", "CRI 24A1234567", "100", 3)));
        gravar(
                "KNSC11",
                trimestre("2026-06-30", 1, ativo(1, "CRI", "CRI 24A1234567", "200", 4)),
                trimestre("2026-09-30", 1, ativo(1, "CRI", "CRI 24A1234567", "300", 5)));
        observar("{\"conflitosTrimestrais\":[{\"dataReferencia\":\"2026-09-30\",\"versao\":1}]}");
        var rota = BASE + "KNCR11/carteira";
        mvc.perform(get(rota)
                        .param("dataReferencia", "2026-09-30")
                        .param("tipo", "CRI")
                        .param("tamanho", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.informe.fonteContestada").value(true))
                .andExpect(jsonPath("$.informe.valorTotal").value(100))
                .andExpect(jsonPath("$.informe.arquivoSha256").value(HASH))
                .andExpect(jsonPath("$.ativos.itens[0].valor").value(100))
                .andExpect(jsonPath("$.lacunas", org.hamcrest.Matchers.hasItem("FONTE_TRIMESTRAL_CONTESTADA")));
        mvc.perform(get(rota + "/competencias").param("tamanho", "1"))
                .andExpect(jsonPath("$.informes.itens[0].fonteContestada").value(true))
                .andExpect(jsonPath("$.informes.temProxima").value(true));
        mvc.perform(get(rota + "/competencias").param("tamanho", "1").param("pagina", "1"))
                .andExpect(jsonPath("$.informes.itens[0].fonteContestada").value(false));
        mvc.perform(get("/api/fundos/papel/KNCR11"))
                .andExpect(jsonPath("$.trimestral.fonteContestada").value(true))
                .andExpect(jsonPath("$.ativos[0].valor").value(100))
                .andExpect(jsonPath("$.lacunas", org.hamcrest.Matchers.hasItem("FONTE_TRIMESTRAL_CONTESTADA")));
        var comp = BASE + "comparacao-carteira";
        mvc.perform(get(comp).param("tickers", "KNCR11,KNSC11").param("dataReferencia", "2026-09-30"))
                .andExpect(jsonPath("$.comparacaoDisponivel").value(false))
                .andExpect(jsonPath("$.fundosComparaveis").value(1))
                .andExpect(jsonPath("$.fundos[0].metricas").isEmpty())
                .andExpect(jsonPath("$.fundos[0].informe.valorTotal").value(100))
                .andExpect(jsonPath("$.fundos[1].metricas.valorDeclaradoReais").value(300));
        mvc.perform(get(comp).param("tickers", "KNCR11,KNSC11").param("dataReferencia", "2026-06-30"))
                .andExpect(jsonPath("$.fundosComparaveis").value(2));
        // A nova versão do mesmo trimestre supera a observação da versão inferior.
        gravar("KNCR11", trimestre("2026-09-30", 2, ativo(1, "CRI", "CRI 24A1234567", "150", 6)));
        mvc.perform(get(comp).param("tickers", "KNCR11,KNSC11").param("dataReferencia", "2026-09-30"))
                .andExpect(jsonPath("$.fundosComparaveis").value(2));
        observar("{\"coberturaTrimestral\":{\"informes\":[{\"competencia\":\"2026-09-30\",\"versao\":3}]}}");
        mvc.perform(get(comp).param("tickers", "KNCR11,KNSC11").param("dataReferencia", "2026-09-30"))
                .andExpect(jsonPath("$.fundosComparaveis").value(1))
                .andExpect(jsonPath("$.fundos[0].informe.versao").value(2))
                .andExpect(jsonPath("$.fundos[0].metricas").isEmpty());
        // Versão posterior e competência posterior não são inventadas na leitura.
        observar("{\"coberturaTrimestral\":{\"informes\":[{\"competencia\":\"2026-12-31\",\"versao\":1}]}}");
        mvc.perform(get(rota).param("dataReferencia", "2026-12-31"))
                .andExpect(jsonPath("$.informe").isEmpty());
        mvc.perform(get(comp).param("tickers", "KNCR11,KNSC11").param("dataReferencia", "2026-06-30"))
                .andExpect(jsonPath("$.fundosComparaveis").value(2));
    }

    private void observar(String detalhe) {
        banco.update(
                "insert into manifesto_coleta_fii(ticker,cnpj_classe,ano,iniciado_em,resultado,detalhe) values"
                        + " ('KNCR11',?,2026,now(),'FALHA_GRAVACAO',?::jsonb)",
                KNCR,
                detalhe);
    }

    @Test
    void comparadorExigeSelecaoDistintaNoCatalogoEDataExata() throws Exception {
        var rota = BASE + "comparacao-carteira";
        for (String selecao : List.of("KNCR11", "KNCR11,kncr11", "KNCR11,KNIP11", "KNCR11,KNSC11,")) {
            mvc.perform(get(rota).param("tickers", selecao).param("dataReferencia", "2026-06-30"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get(rota).param("tickers", "KNCR11,KNSC11")).andExpect(status().isBadRequest());
        mvc.perform(get(rota).param("tickers", "KNCR11,KNSC11").param("dataReferencia", "2026-06"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void carteiraOficialDeJunhoESetembroDosNoveFundosSeDisponivel() throws Exception {
        String caminho = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(caminho != null && !caminho.isBlank(), "ZIP trimestral oficial local opcional");
        byte[] zip = Files.readAllBytes(Path.of(caminho, "inf_trimestral_fii_2026.zip"));
        var json = new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        for (var entrada : InformesFiiPapel.CLASSES.entrySet()) {
            var lote = parser.lerTrimestralFundo(zip, 2026, COLETA, entrada.getValue());
            gravador.gravarTrimestral(entrada.getKey(), lote);
            for (var referencia : List.of(LocalDate.parse("2026-06-30"), LocalDate.parse("2026-09-30"))) {
                var esperado = lote.trimestres().stream()
                        .filter(t -> t.dataReferencia().equals(referencia))
                        .max(java.util.Comparator.comparingInt(InformeFiiCvm.TrimestreFii::versao))
                        .orElseThrow();
                var resposta = mvc.perform(get(BASE + entrada.getKey() + "/carteira")
                                .param("dataReferencia", referencia.toString())
                                .param("tamanho", "1"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.informe.arquivoSha256").value(lote.sha256()))
                        .andExpect(jsonPath("$.informe.versao").value(esperado.versao()))
                        .andExpect(jsonPath("$.ativos.totalItens")
                                .value(esperado.ativos().size()))
                        .andExpect(jsonPath("$.ativos.itens", hasSize(1)))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
                var arvore = json.readTree(resposta);
                assertThat(arvore.at("/informe/valorTotal").decimalValue()).isEqualByComparingTo(esperado.valorTotal());
                var totalAgregado = BigDecimal.ZERO;
                for (var grupo : arvore.path("totaisPorTipo"))
                    totalAgregado = totalAgregado.add(grupo.path("valorReais").decimalValue());
                assertThat(totalAgregado).isEqualByComparingTo(esperado.valorTotal());
                var credito = esperado.ativos().stream()
                        .filter(a -> Set.of("CRI", "CRA", "CRI/CRA")
                                .contains(a.tipo().toUpperCase(Locale.ROOT)))
                        .toList();
                assertThat(arvore.at("/coberturaCriCra/posicoesComCodigo").asLong())
                        .isEqualTo(credito.stream()
                                .filter(a -> a.codigoTitulo().isPresent())
                                .count());
                assertThat(arvore.at("/ativos/itens/0/registroCsv").asInt())
                        .isEqualTo(esperado.ativos().getFirst().registroCsv());
            }
        }
        String tickers = String.join(",", InformesFiiPapel.CLASSES.keySet());
        for (String referencia : List.of("2026-06-30", "2026-09-30")) {
            mvc.perform(get(BASE + "comparacao-carteira")
                            .param("tickers", tickers)
                            .param("dataReferencia", referencia))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.fundosComparaveis").value(9))
                    .andExpect(jsonPath(
                            "$.fundos[*].informe.dataReferencia",
                            contains(
                                    java.util.Collections.nCopies(9, referencia).toArray(String[]::new))));
        }
    }

    private void gravar(String ticker, InformeFiiCvm.TrimestreFii... informes) {
        gravador.gravarTrimestral(
                ticker,
                new InformeFiiCvm.LoteTrimestral(
                        InformesFiiPapel.CLASSES.get(ticker),
                        List.of(informes),
                        InformeFiiCvm.fonteTrimestral(2026),
                        List.of("geral.csv", "ativo.csv"),
                        HASH,
                        COLETA));
    }

    private static InformeFiiCvm.TrimestreFii trimestre(String data, int versao, InformeFiiCvm.AtivoFii... ativos) {
        var referencia = LocalDate.parse(data);
        return new InformeFiiCvm.TrimestreFii(
                referencia, versao, referencia.plusDays(3), "Fundo fictício", List.of(ativos));
    }

    private static InformeFiiCvm.AtivoFii ativo(int ordem, String tipo, String emissor, String valor, int registro) {
        return new InformeFiiCvm.AtivoFii(
                ordem, tipo, emissor, null, null, null, null, null, null, null, null, new BigDecimal(valor), registro);
    }
}
