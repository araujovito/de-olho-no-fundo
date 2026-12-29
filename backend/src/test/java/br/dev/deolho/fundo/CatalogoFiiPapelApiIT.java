package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import br.dev.deolho.fundo.fundosnet.ClienteFundosNet;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import br.dev.deolho.fundo.fundosnet.Formato;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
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
class CatalogoFiiPapelApiIT {
    private static PostgreSQLContainer<?> postgres;
    private static final String API = "/api/fundos/papel";
    private static final String KNCR = "16706958000132";
    private static final String KNSC = "35864448000138";
    private static final String MXRF = "97521225000125";
    private static final String SEM_MENSAL = "SEM_INFORME_MENSAL_IMPORTADO";
    private static final String SEM_TRIMESTRAL = "SEM_INFORME_TRIMESTRAL_IMPORTADO";
    private static final String HASH = "ab".repeat(32);
    private static final Instant COLETA = Instant.parse("2026-12-27T12:30:00Z");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        // CI: Testcontainers. Para a máquina sem Docker, só aceita um banco descartável local com nome exclusivo.
        String local = System.getenv("FUNDO_PG_TEST_API_URL");
        if (local != null) {
            if (!local.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_api_teste")) {
                throw new IllegalArgumentException("FUNDO_PG_TEST_API_URL deve apontar para carteira_api_teste local");
            }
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
    SerieLonga rura;

    @Autowired
    InformeFiiCvm parser;

    @Autowired
    ConciliacaoMxrf11 mxrf;

    @Autowired
    ArquivosFundosNet arquivosFundosNet;

    @Autowired
    InformesCriGuardados informesCri;

    @Test
    void fonteMensalContestadaPreservaDeclaracaoSemContaminarOutroFundo() throws Exception {
        gravarMensal("KNCR11", KNCR, mes("2026-11-01", 1, "Fundo fictício", "500", "5", 20, 100));
        gravarMensal("KNSC11", KNSC, mes("2026-11-01", 1, "Outro fundo", "300", "3", 20, 100));
        banco.update(
                "insert into manifesto_coleta_fii(ticker,cnpj_classe,ano,iniciado_em,resultado,detalhe) values"
                        + " ('KNCR11',?,2026,now(),'FALHA_GRAVACAO',?::jsonb)",
                KNCR,
                "{\"conflitosMensais\":[{\"competencia\":\"2026-11-01\",\"versao\":1}]}");
        mvc.perform(get(API + "/KNCR11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensal.patrimonioLiquido").value(500))
                .andExpect(jsonPath("$.lacunas", org.hamcrest.Matchers.hasItem("FONTE_MENSAL_CONTESTADA")));
        mvc.perform(get(API + "/KNSC11"))
                .andExpect(jsonPath(
                        "$.lacunas",
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("FONTE_MENSAL_CONTESTADA"))));
        gravarMensal("KNCR11", KNCR, mes("2026-11-01", 2, "Fundo fictício", "600", "6", 20, 100));
        mvc.perform(get(API + "/KNCR11"))
                .andExpect(jsonPath("$.mensal.patrimonioLiquido").value(600))
                .andExpect(jsonPath(
                        "$.lacunas",
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("FONTE_MENSAL_CONTESTADA"))));
    }

    @Test
    void catalogoUltimoMensalSinalizaCompetenciaPosteriorObservadaSemInvalidarHistoricoExato() throws Exception {
        gravarMensal("KNCR11", KNCR, mes("2026-11-01", 1, "Fundo fictício", "500", "5", 20, 100));
        banco.update(
                "insert into manifesto_coleta_fii(ticker,cnpj_classe,ano,iniciado_em,resultado,detalhe) values"
                        + " ('KNCR11',?,2026,now(),'FALHA_GRAVACAO',?::jsonb)",
                KNCR,
                "{\"coberturaMensal\":{\"informes\":[{\"competencia\":\"2026-12-01\",\"versao\":1}]}}");
        assertThat(VigenciaInformeFii.evidenciaMensalDivergente(banco, KNCR, LocalDate.parse("2026-11-01")))
                .isFalse();
        mvc.perform(get(API + "/KNCR11"))
                .andExpect(jsonPath("$.mensal.competencia").value("2026-11-01"))
                .andExpect(jsonPath("$.lacunas", org.hamcrest.Matchers.hasItem("FONTE_MENSAL_CONTESTADA")));
        gravarMensal("KNCR11", KNCR, mes("2026-12-01", 1, "Fundo fictício", "600", "6", 20, 100));
        mvc.perform(get(API + "/KNCR11"))
                .andExpect(jsonPath("$.mensal.competencia").value("2026-12-01"))
                .andExpect(jsonPath(
                        "$.lacunas",
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("FONTE_MENSAL_CONTESTADA"))));
    }

    @Test
    void rotaMxrfPorCompetenciaSemAmostraImportada() throws Exception {
        mvc.perform(get(API + "/MXRF11/conciliacao/2026-06"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("SEM_CONCILIACAO"))
                .andExpect(jsonPath("$.resumo").isEmpty());
        mvc.perform(get(API + "/mxrf11/conciliacao/2026-03")).andExpect(status().isNotFound());
        mvc.perform(get(API + "/mxrf11/conciliacao/2026-06-30")).andExpect(status().isBadRequest());
        mvc.perform(get(API + "/kncr11/conciliacao/2026-06")).andExpect(status().isNotFound());
    }

    @Test
    void comparacaoMxrfValidaCompetenciasESemRevisaoNaoApresentaDados() throws Exception {
        var rota = API + "/MXRF11/carteira/comparacao";
        mvc.perform(get(rota).param("de", "2026-06").param("ate", "2026-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.de.situacao").value("SEM_CONCILIACAO"))
                .andExpect(jsonPath("$.comparacao").isEmpty());
        mvc.perform(get(rota).param("de", "2026-09").param("ate", "2026-06")).andExpect(status().isBadRequest());
        mvc.perform(get(rota).param("de", "2026-06-30").param("ate", "2026-09")).andExpect(status().isBadRequest());
        mvc.perform(get(rota).param("de", "2026-03").param("ate", "2026-09")).andExpect(status().isNotFound());
    }

    @Test
    void conciliaFontesOficiaisMxrfEPublicaSomenteACompetenciaRevisada() throws Exception {
        String caminho = System.getenv("FUNDO_FIXTURE_MXRF_CONCILIACAO_DIR");
        assumeTrue(caminho != null && !caminho.isBlank(), "Fontes oficiais para conciliação MXRF11 opcionais");
        var dir = Path.of(caminho);
        byte[] fii = Files.readAllBytes(dir.resolve("inf_trimestral_fii_2026.zip"));
        byte[] cri = Files.readAllBytes(dir.resolve("inf_mensal_cri_2026.zip"));
        gravador.gravarTrimestral("MXRF11", parser.lerTrimestralFundo(fii, 2026, COLETA, MXRF));
        var net = mock(ClienteFundosNet.class);
        var comando = new OperarConciliacaoMxrf11(mxrf, net, arquivosFundosNet);
        var junho = ConciliacaoMxrfAmostra.exigir(YearMonth.of(2026, 6));
        var setembro = ConciliacaoMxrfAmostra.exigir(YearMonth.of(2026, 9));
        var docs = List.of(
                relatorioMxrf(junho, "2026-08-05T19:57:00-03:00"),
                relatorioMxrf(setembro, "2026-11-03T18:04:00-03:00"));
        when(net.listar(MXRF)).thenReturn(docs);
        for (var amostra : List.of(junho, setembro)) {
            byte[] pdf = Files.readAllBytes(dir.resolve(amostra.idRelatorio() + ".pdf"));
            when(net.baixar(amostra.idRelatorio()))
                    .thenReturn(new ArquivoBaixado(
                            amostra.idRelatorio(),
                            URI.create(amostra.fonteRelatorio()),
                            pdf,
                            Formato.PDF,
                            CsvCvm.sha256(pdf),
                            COLETA));
            informesCri.gravar(
                    new InformeCriCvm().ler(cri, amostra.competencia().atDay(1), COLETA));
            var args = new DefaultApplicationArguments(
                    "--mxrf.acao=importar",
                    "--mxrf.competencia=" + amostra.competencia(),
                    "--mxrf.resultado=" + dir.resolve(amostra.competencia() + ".json"));
            comando.run(args);
            comando.run(args);
            mvc.perform(get(rotaMxrf(amostra)))
                    .andExpect(jsonPath("$.situacao").value("PENDENTE_REVISAO"))
                    .andExpect(jsonPath("$.resumo").isEmpty());
        }
        assertThat(banco.queryForObject("select count(*) from conciliacao_mxrf_snapshot", Integer.class))
                .isEqualTo(2);
        var radarJunho = get(API + "/MXRF11/radar-credito").param("dataReferencia", "2026-06-30");
        mvc.perform(radarJunho)
                .andExpect(jsonPath("$.cobertura.posicoesLigadas").value(0));
        comando.run(new DefaultApplicationArguments(
                "--mxrf.acao=aprovar",
                "--mxrf.competencia=2026-06",
                "--mxrf.sha256-snapshot=" + junho.shaSnapshot(),
                "--mxrf.sha256-informe=" + ConciliacaoMxrfAmostra.SHA_FII,
                "--mxrf.sha256-cri=" + ConciliacaoMxrfAmostra.SHA_CRI,
                "--mxrf.sha256-relatorio=" + junho.shaRelatorio(),
                "--mxrf.parecer=Parecer sintético de teste da revisão"));
        mvc.perform(get(rotaMxrf(junho)))
                .andExpect(jsonPath("$.situacao").value("REVISADO"))
                .andExpect(jsonPath("$.resumo.lotesLigados").value(47))
                .andExpect(jsonPath("$.resumo.lotesSemVinculo").value(35))
                .andExpect(jsonPath("$.resumo.lotesPorEstado.colisao_registro").value(9))
                .andExpect(jsonPath("$.resumo.cadastroCri.competencia").value("2026-06-01"))
                .andExpect(jsonPath("$.resumo.posicoes").doesNotExist())
                .andExpect(jsonPath("$.resumo.parecer").doesNotExist());
        mvc.perform(radarJunho)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cobertura.posicoesCriCra").value(82))
                .andExpect(jsonPath("$.cobertura.posicoesLigadas").value(47))
                .andExpect(
                        jsonPath("$.posicoes[?(@.codigo == '24I1345178')].conciliacaoRevisada.pagina", contains(11)));
        mvc.perform(get(rotaMxrf(setembro)))
                .andExpect(jsonPath("$.situacao").value("PENDENTE_REVISAO"))
                .andExpect(jsonPath("$.resumo").isEmpty());
        var historico =
                get(API + "/MXRF11/carteira/comparacao").param("de", "2026-06").param("ate", "2026-09");
        mvc.perform(historico)
                .andExpect(jsonPath("$.de.situacao").value("REVISADO"))
                .andExpect(jsonPath("$.ate.situacao").value("PENDENTE_REVISAO"))
                .andExpect(jsonPath("$.comparacao").isEmpty());

        mxrf.revisar(
                setembro,
                setembro.shaSnapshot(),
                ConciliacaoMxrfAmostra.SHA_FII,
                setembro.shaRelatorio(),
                ConciliacaoMxrfAmostra.SHA_CRI,
                "Parecer sintético de teste da revisão",
                COLETA);
        mvc.perform(get(rotaMxrf(setembro)))
                .andExpect(jsonPath("$.resumo.lotesLigados").value(46));
        mvc.perform(historico)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.de.resumo.lotesSemVinculo").value(35))
                .andExpect(jsonPath("$.ate.resumo.lotesSemVinculo").value(52))
                .andExpect(jsonPath("$.de.resumo.relatorio.documentoId").value(1277999))
                .andExpect(jsonPath("$.ate.resumo.relatorio.documentoId").value(1367646))
                .andExpect(jsonPath("$.comparacao.linhas", hasSize(50)))
                .andExpect(jsonPath("$.comparacao.codigosComparaveis").value(43))
                .andExpect(jsonPath("$.comparacao.variacaoComparavelReais").value(204736359.02))
                .andExpect(jsonPath("$.comparacao.variacaoTotalCriCraReais").value(810276647.59))
                .andExpect(jsonPath("$.comparacao.contagem.AUMENTO").value(25))
                .andExpect(jsonPath("$.comparacao.contagem.REDUCAO").value(15))
                .andExpect(jsonPath("$.comparacao.contagem.SEM_VARIACAO").value(3))
                .andExpect(jsonPath("$.comparacao.contagem.ENTRADA_NO_CONJUNTO_IDENTIFICADO")
                        .value(3))
                .andExpect(jsonPath("$.comparacao.contagem.SAIDA_NO_CONJUNTO_IDENTIFICADO")
                        .value(0))
                .andExpect(jsonPath("$.comparacao.contagem.LACUNA_DE_IDENTIFICACAO")
                        .value(4))
                .andExpect(jsonPath(
                        "$.comparacao.linhas[?(@.codigo == '11F0042226')].estado", contains("LACUNA_DE_IDENTIFICACAO")))
                .andExpect(jsonPath(
                        "$.comparacao.linhas[?(@.codigo =="
                                + " '11F0042226')].indiciosAte.registrosInforme[*].registroInforme",
                        contains(38578)))
                .andExpect(jsonPath(
                        "$.comparacao.linhas[?(@.codigo == '23C2830001')].indiciosAte.mencoesRelatorio[*].pagina",
                        hasSize(1)))
                .andExpect(jsonPath(
                        "$.comparacao.linhas[?(@.codigo == '22J1202552')].variacaoSaldoReais", contains(nullValue())));
        comando.run(new DefaultApplicationArguments(
                "--mxrf.acao=revogar", "--mxrf.competencia=2026-06", "--mxrf.sha256-snapshot=" + junho.shaSnapshot()));
        mvc.perform(get(rotaMxrf(junho))).andExpect(jsonPath("$.situacao").value("REVOGADO"));
        mvc.perform(radarJunho)
                .andExpect(jsonPath("$.cobertura.posicoesLigadas").value(0));

        mvc.perform(historico)
                .andExpect(jsonPath("$.de.situacao").value("REVOGADO"))
                .andExpect(jsonPath("$.comparacao").isEmpty());
        when(net.listar(MXRF)).thenReturn(List.of(docs.getFirst()));
        assertThatThrownBy(() -> comando.run(
                        new DefaultApplicationArguments("--mxrf.acao=verificar-fontes", "--mxrf.competencia=2026-09")))
                .isInstanceOf(IllegalStateException.class);
        mvc.perform(get(rotaMxrf(setembro)))
                .andExpect(jsonPath("$.situacao").value("FONTES_DIVERGENTES_OU_DESATUALIZADAS"))
                .andExpect(jsonPath("$.resumo").isEmpty());
        assertThatThrownBy(() -> mxrf.revisar(
                        junho,
                        junho.shaSnapshot(),
                        ConciliacaoMxrfAmostra.SHA_FII,
                        junho.shaRelatorio(),
                        "0".repeat(64),
                        "Parecer sintético de teste da revisão",
                        COLETA))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static DocumentoListado relatorioMxrf(ConciliacaoMxrfAmostra a, String entrega) {
        return new DocumentoListado(
                a.idRelatorio(),
                "Relatórios",
                ConciliacaoMxrfAmostra.TIPO_RELATORIO,
                a.referencia().format(DateTimeFormatter.ofPattern("dd/MM/uuuu")),
                a.competencia(),
                OffsetDateTime.parse(entrega),
                1,
                "AC",
                "MAXI RENDA");
    }

    private static String rotaMxrf(ConciliacaoMxrfAmostra a) {
        return API + "/MXRF11/conciliacao/" + a.competencia();
    }

    @Autowired
    ResultadosTrimestraisFii resultadosTrimestrais;

    @Test
    void resultadosTrimestraisOficiaisPreservamRegimeVersaoENulidade() throws Exception {
        String caminho = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(caminho != null && !caminho.isBlank(), "ZIP oficial de 2026 opcional");
        var args = new DefaultApplicationArguments(
                "--fiis-papel.ano=2026",
                "--fiis-papel.ticker=HCTR11,IRIM11,KNCR11,KNSC11,KNUQ11,MCCI11,MXRF11,PCIP11,RECR11",
                "--fiis-papel.dir=" + caminho);
        var comando = new ImportarResultadosFii(parser, resultadosTrimestrais);
        comando.run(args);
        var gravados = banco.queryForList(
                "select * from resultado_trimestral_fii order by cnpj_classe,data_referencia,versao");
        assertThat(gravados).hasSize(27);
        comando.run(args);
        assertThat(banco.queryForList(
                        "select * from resultado_trimestral_fii order by cnpj_classe,data_referencia,versao"))
                .isEqualTo(gravados);

        var rota = "/api/v1/fundos/papel/MXRF11/dividendos/trimestral";
        mvc.perform(get(rota).param("de", "2026-06").param("ate", "2026-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trimestres[0].valores.resultadoContabilTrimestralReais")
                        .value(73305464.52))
                .andExpect(jsonPath("$.trimestres[0].valores.resultadoFinanceiroTrimestralReais")
                        .value(143357920.64))
                .andExpect(jsonPath("$.trimestres[0].valores.rendimentosDeclaradosReais")
                        .value(273964792.86))
                .andExpect(jsonPath("$.trimestres[0].valores.rendimentosPagosAntecipadamenteReais")
                        .value(-227936232.16))
                .andExpect(jsonPath("$.trimestres[0].valores.parcelaRendimentoRetidoReais")
                        .isEmpty())
                .andExpect(jsonPath("$.trimestres[0].fonte.arquivo")
                        .value("inf_trimestral_fii_resultado_contabil_financeiro_2026.csv"))
                .andExpect(jsonPath("$.trimestres[2].situacao").value("SEM_INFORME"));

        banco.update(
                """
                insert into informe_trimestral_fii(cnpj_classe,data_referencia,versao,data_entrega,nome_informado,
                    posicoes,valor_total,conteudo_sha256,fonte_url,arquivos_csv,arquivo_sha256,coletado_em)
                select cnpj_classe,data_referencia,2,data_entrega,nome_informado,
                    posicoes,valor_total,conteudo_sha256,fonte_url,arquivos_csv,arquivo_sha256,coletado_em
                from informe_trimestral_fii where cnpj_classe=? and data_referencia=date '2026-06-30'
                """,
                MXRF);
        mvc.perform(get(rota).param("de", "2026-06").param("ate", "2026-06"))
                .andExpect(jsonPath("$.trimestres[0].versao").value(2))
                .andExpect(jsonPath("$.trimestres[0].situacao").value("SEM_RESULTADO_NA_VERSAO_VIGENTE"))
                .andExpect(jsonPath("$.trimestres[0].valores").isEmpty());
        assertThat(banco.queryForObject("select count(*) from resultado_trimestral_fii", Integer.class))
                .isEqualTo(27);
    }

    @Test
    void resultadosOficiaisAnterioresAoRegimeDeClassesTambemPreservamVersoes() throws Exception {
        String caminho = System.getenv("FUNDO_FIXTURE_CVM_FII_2016_2020_DIR");
        assumeTrue(caminho != null && !caminho.isBlank(), "Arquivo histórico de 2016 opcional");
        var comando = new ImportarResultadosFii(parser, resultadosTrimestrais);
        comando.run(new DefaultApplicationArguments(
                "--fiis-papel.ano=2016", "--fiis-papel.ticker=KNCR11,MXRF11", "--fiis-papel.dir=" + caminho));
        mvc.perform(get("/api/v1/fundos/papel/MXRF11/dividendos/trimestral")
                        .param("de", "2016-09")
                        .param("ate", "2016-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trimestres[0].situacao").value("SEM_INFORME"))
                .andExpect(jsonPath("$.trimestres[1].versao").value(2))
                .andExpect(jsonPath("$.trimestres[1].fonte.arquivo")
                        .value("inf_trimestral_fii_resultado_contabil_financeiro_2016.csv"));
    }

    @Test
    void dividendosMxrfDistingueResultadoPagamentoELacunasDocumentais() throws Exception {
        var rota = "/api/v1/fundos/papel/mxrf11/dividendos";
        mvc.perform(get(rota).param("de", "2026-05").param("ate", "2026-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competenciasSemDados", contains("2026-05", "2026-10")))
                .andExpect(jsonPath("$.meses", hasSize(4)))
                .andExpect(jsonPath("$.meses[0].declaradoNoRelatorio.resultadoFinanceiroReais")
                        .value(50484717))
                .andExpect(jsonPath("$.meses[0].declaradoNoRelatorio.dataPagamentoReportado")
                        .value("2026-07-14"))
                .andExpect(jsonPath("$.meses[0].diferencaFinanceiraReais").value(4457764))
                .andExpect(jsonPath("$.meses[1].declaradoNoRelatorio.fonteRelatorio.versao")
                        .value(2))
                .andExpect(jsonPath("$.meses[1].lacunas", hasItem("BASE_DISTRIBUICAO_DIVERGENTE")))
                .andExpect(jsonPath("$.meses[1].coberturaFinanceira").isEmpty())
                .andExpect(jsonPath("$.meses[1].diferencaFinanceiraReais").isEmpty())
                .andExpect(jsonPath("$.meses[3].declaradoNoRelatorio.fonteRelatorio.documentoId")
                        .value(1367646));
        mvc.perform(get(rota).param("de", "2026-06")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/fundos/papel/HCTR11/dividendos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meses").isEmpty());
        mvc.perform(get("/api/v1/fundos/papel/RURA11/dividendos")).andExpect(status().isNotFound());
    }

    @Test
    void dividendosKineaPreservamResultadoPorCotaReservaENotaDaEmissao() throws Exception {
        mvc.perform(get("/api/v1/fundos/papel/kncr11/dividendos")
                        .param("de", "2025-09")
                        .param("ate", "2026-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseResultado").value("RESULTADO_GERENCIAL_KINEA_POR_COTA"))
                .andExpect(jsonPath("$.competenciasSemDados", contains("2025-09")))
                .andExpect(jsonPath("$.meses", hasSize(12)))
                .andExpect(jsonPath("$.meses[11].porCotaKinea.publicado.resultadoPublicadoPorCota")
                        .value(1.12))
                .andExpect(jsonPath("$.meses[11].porCotaKinea.publicado.reservaAcumuladaPublicadaPorCota")
                        .value(0.37))
                .andExpect(jsonPath("$.meses[11].porCotaKinea.diferencaPorCotaPublicada")
                        .value(-0.01));
        mvc.perform(get("/api/v1/fundos/papel/knsc11/dividendos")
                        .param("de", "2026-09")
                        .param("ate", "2026-09"))
                .andExpect(jsonPath("$.meses[0].porCotaKinea.publicado.distribuicaoPublicadaPorCota")
                        .value(0.08))
                .andExpect(jsonPath("$.meses[0].porCotaKinea.coberturaPorCotaPublicada")
                        .isEmpty())
                .andExpect(jsonPath("$.meses[0].lacunas", hasItem("DISTRIBUICAO_COM_GRUPO_DE_COTISTAS_ESPECIFICO")));
        mvc.perform(get("/api/v1/fundos/papel/knuq11/dividendos")
                        .param("de", "2026-09")
                        .param("ate", "2026-09"))
                .andExpect(jsonPath("$.meses[0].porCotaKinea.publicado.distribuicaoPublicadaPorCota")
                        .value(1.15))
                .andExpect(jsonPath("$.meses[0].porCotaKinea.publicado.reservaAcumuladaPublicadaPorCota")
                        .value(0.25))
                .andExpect(jsonPath("$.meses[0].porCotaKinea.coberturaPorCotaPublicada")
                        .isEmpty());
    }

    @Test
    void comparacaoDividendosExigeMesBaseEPublicoCompativeis() throws Exception {
        var rota = "/api/v1/fundos/papel/comparacao-dividendos";
        mvc.perform(get(rota).param("competencia", "2026-08").param("tickers", "KNCR11,KNSC11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("COMPARAVEL"))
                .andExpect(jsonPath("$.fundos[0].mes.competencia").value("2026-08"))
                .andExpect(jsonPath("$.fundos[1].mes.competencia").value("2026-08"));
        mvc.perform(get(rota).param("competencia", "2026-08").param("tickers", "KNCR11,MXRF11"))
                .andExpect(jsonPath("$.situacao").value("BASES_INCOMPATIVEIS"))
                .andExpect(jsonPath("$.baseComum").isEmpty());
        mvc.perform(get(rota).param("competencia", "2026-09").param("tickers", "KNCR11,KNSC11"))
                .andExpect(jsonPath("$.situacao").value("DADOS_INSUFICIENTES"));
        mvc.perform(get(rota).param("competencia", "2026-08").param("tickers", "KNCR11,HCTR11"))
                .andExpect(jsonPath("$.situacao").value("DADOS_INSUFICIENTES"))
                .andExpect(jsonPath("$.fundos[1].mes").isEmpty());
        mvc.perform(get(rota).param("competencia", "2026-08").param("tickers", "KNCR11,KNCR11"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void catalogoIncluiOsNoveFundosMesmoSemImportacao() throws Exception {
        mvc.perform(get(API))
                .andExpect(status().isOk())
                .andExpect(jsonPath(
                        "$[*].ticker",
                        contains(
                                "HCTR11", "IRIM11", "KNCR11", "KNSC11", "KNUQ11", "MCCI11", "MXRF11", "PCIP11",
                                "RECR11")))
                .andExpect(jsonPath(
                        "$[*].cnpjClasse",
                        contains(
                                "30248180000196",
                                "41076564000195",
                                KNCR,
                                KNSC,
                                "42754362000118",
                                "23648935000184",
                                MXRF,
                                "28729197000113",
                                "28152272000126")))
                .andExpect(jsonPath("$[0].mensal").value(nullValue()))
                .andExpect(jsonPath("$[0].trimestral").value(nullValue()))
                .andExpect(jsonPath("$[0].nome").value(nullValue()))
                .andExpect(jsonPath("$[0].lacunas", contains(SEM_MENSAL, SEM_TRIMESTRAL)))
                .andExpect(jsonPath("$[7].identidade.aliases[0].ticker").value("CVBI11"))
                .andExpect(jsonPath("$[7].identidade.aliases[0].fimExclusivo").value("2025-09-24"))
                .andExpect(jsonPath("$[7].identidade.isinNegociacaoConfirmado").value("BRPCIPCTF003"))
                .andExpect(jsonPath("$[7].identidade.ordemTriagem").value(3))
                .andExpect(jsonPath("$[7].identidade.publicoAlvoNaTriagem").value("INVESTIDORES EM GERAL"));
        mvc.perform(get(API + "/kncr11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticker").value("KNCR11"))
                .andExpect(jsonPath("$.ativos", hasSize(0)))
                .andExpect(jsonPath("$.lacunas", contains(SEM_MENSAL, SEM_TRIMESTRAL)));
        assertThat(banco.queryForObject("select count(*) from fundo", Integer.class))
                .isZero();
    }

    @Test
    void whitelistNaoAceitaRuraNemCnpjENaoExponhaEscrita() throws Exception {
        for (String ticker :
                List.of("RURA11", "BBDC4", KNCR, "KNCR110", "KNIP11", "KNHY11", "CVBI11", "IRDM11", "VCJR11")) {
            mvc.perform(get(API + "/" + ticker)).andExpect(status().isNotFound());
        }
        mvc.perform(post(API + "/KNCR11")).andExpect(status().isMethodNotAllowed());
        mvc.perform(put(API + "/KNCR11")).andExpect(status().isMethodNotAllowed());
        mvc.perform(delete(API + "/KNCR11")).andExpect(status().isMethodNotAllowed());
        assertThat(banco.queryForObject("select count(*) from fundo", Integer.class))
                .isZero();
    }

    @Test
    void escolheDataEVersaoSeparadamenteEFiltraAChaveCompletaDaCarteira() throws Exception {
        gravarMensal(
                "KNCR11",
                KNCR,
                mes("2026-10-01", 99, "Nome antigo", "1000.00", "10", 99, 100),
                mes("2026-11-01", 1, "Nome primeira versão", "2000.00", "20", 100, 100),
                mes("2026-11-01", 2, "Nome vigente mensal", "3000.00", "30", 101, 100));
        gravarTrimestral(
                "KNCR11",
                KNCR,
                trimestre("2026-06-30", 9, "Nome trimestre antigo", ativo(1, "CRI", "TXN", "99", 2)),
                trimestre("2026-09-30", 1, "Nome primeira versão", ativo(1, "CRI", "RN", "88", 4)),
                trimestre(
                        "2026-09-30",
                        2,
                        "Nome vigente trimestral",
                        ativo(1, "CRI", "Securitizadora teste 26K1000123", "50", 41),
                        ativo(2, "Título Público", null, "17.5", 42)));
        gravarMensal("KNSC11", KNSC, mes("2026-11-01", 2, "Outro fundo", "9000.00", "9", 1000, 1000));
        gravarTrimestral(
                "MXRF11",
                MXRF,
                trimestre("2026-09-30", 2, "Outro trimestre", ativo(1, "CRI", "Outro emissor", "999", 99)));
        // O acervo histórico do Fiagro não entra nem no catálogo nem nas fichas, mesmo se já estiver importado.
        rura.gravarMensal(parser.lerMensal(SerieFiiAmostra.mensal(), 2025, COLETA));
        rura.gravarTrimestral(parser.lerTrimestral(SerieFiiAmostra.trimestral(), 2025, COLETA));

        mvc.perform(get(API))
                .andExpect(status().isOk())
                .andExpect(jsonPath(
                        "$[*].ticker",
                        contains(
                                "HCTR11", "IRIM11", "KNCR11", "KNSC11", "KNUQ11", "MCCI11", "MXRF11", "PCIP11",
                                "RECR11")))
                .andExpect(jsonPath("$[2].nome").value("Nome vigente mensal"))
                .andExpect(jsonPath("$[2].mensal.competencia").value("2026-11-01"))
                .andExpect(jsonPath("$[2].mensal.versao").value(2))
                .andExpect(jsonPath("$[2].mensal.patrimonioLiquido").value(3000.0))
                .andExpect(jsonPath("$[2].trimestral.dataReferencia").value("2026-09-30"))
                .andExpect(jsonPath("$[2].trimestral.versao").value(2))
                .andExpect(jsonPath("$[2].lacunas", hasSize(0)))
                .andExpect(jsonPath("$[2].ativos").doesNotHaveJsonPath())
                .andExpect(jsonPath("$[3].mensal.patrimonioLiquido").value(9000.0))
                .andExpect(jsonPath("$[3].trimestral").value(nullValue()))
                .andExpect(jsonPath("$[3].lacunas", contains(SEM_TRIMESTRAL)))
                .andExpect(jsonPath("$[6].mensal").value(nullValue()))
                .andExpect(jsonPath("$[6].trimestral.valorTotal").value(999.0))
                .andExpect(jsonPath("$[6].lacunas", contains(SEM_MENSAL)));

        mvc.perform(get(API + "/KNCR11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensal.competencia").value("2026-11-01"))
                .andExpect(jsonPath("$.mensal.versao").value(2))
                .andExpect(jsonPath("$.mensal.dataEntrega").value("2026-11-11"))
                .andExpect(jsonPath("$.mensal.nomeInformado").value("Nome vigente mensal"))
                .andExpect(jsonPath("$.mensal.numeroCotistas").value(101))
                .andExpect(jsonPath("$.mensal.isinInformado").value(nullValue()))
                .andExpect(jsonPath("$.mensal.valorAtivo").value(nullValue()))
                .andExpect(jsonPath("$.mensal.dataInformacaoCotistas").value(nullValue()))
                .andExpect(jsonPath("$.mensal.cotaCoerente").value(true))
                .andExpect(jsonPath("$.mensal.fonteUrl")
                        .value(InformeFiiCvm.fonteMensal(2026).toString()))
                .andExpect(jsonPath("$.mensal.arquivosCsv").value("geral.csv + complemento.csv"))
                .andExpect(jsonPath("$.mensal.arquivoSha256").value(HASH))
                .andExpect(jsonPath("$.mensal.coletadoEm", startsWith("2026-12-27T12:30")))
                .andExpect(jsonPath("$.trimestral.dataReferencia").value("2026-09-30"))
                .andExpect(jsonPath("$.trimestral.dataEntrega").value("2026-10-10"))
                .andExpect(jsonPath("$.trimestral.versao").value(2))
                .andExpect(jsonPath("$.trimestral.nomeInformado").value("Nome vigente trimestral"))
                .andExpect(jsonPath("$.trimestral.posicoes").value(2))
                .andExpect(jsonPath("$.trimestral.valorTotal").value(67.5))
                .andExpect(jsonPath("$.trimestral.fonteUrl")
                        .value(InformeFiiCvm.fonteTrimestral(2026).toString()))
                .andExpect(jsonPath("$.trimestral.arquivosCsv").value("geral.csv + ativo.csv"))
                .andExpect(jsonPath("$.trimestral.arquivoSha256").value(HASH))
                .andExpect(jsonPath("$.trimestral.conteudoSha256", matchesPattern("[a-f0-9]{64}")))
                .andExpect(jsonPath("$.ativos[*].ordem", contains(1, 2)))
                .andExpect(jsonPath("$.ativos[0].valor").value(50.0))
                .andExpect(jsonPath("$.ativos[0].codigoTitulo").value("26K1000123"))
                .andExpect(jsonPath("$.ativos[0].registroCsv").value(41))
                .andExpect(jsonPath("$.ativos[1].valor").value(17.5))
                .andExpect(jsonPath("$.ativos[1].codigoTitulo").value(nullValue()))
                .andExpect(jsonPath("$.ativos[1].registroCsv").value(42))
                .andExpect(jsonPath("$.ativos[1].emissor").value(nullValue()))
                .andExpect(jsonPath("$.ativos[1].quantidade").value(nullValue()));
        mvc.perform(get(API + "/KNSC11")).andExpect(status().isOk()).andExpect(jsonPath("$.ativos", hasSize(0)));
        mvc.perform(get(API + "/MXRF11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Outro trimestre"))
                .andExpect(jsonPath("$.ativos", hasSize(1)))
                .andExpect(jsonPath("$.ativos[0].emissor").value("Outro emissor"));
    }

    @Test
    void trimestreEntregueSemLinhasNaoSignificaCarteiraVazia() throws Exception {
        gravarTrimestral("KNSC11", KNSC, trimestre("2026-09-30", 1, "Teste sem posições"));
        mvc.perform(get(API + "/KNSC11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trimestral.dataReferencia").value("2026-09-30"))
                .andExpect(jsonPath("$.trimestral.posicoes").value(0))
                .andExpect(jsonPath("$.lacunas", contains(SEM_MENSAL, "INFORME_TRIMESTRAL_SEM_POSICOES")))
                .andExpect(jsonPath("$.ativos", hasSize(0)));
    }

    @Test
    void preservaCotasFracionariasExatasERejeitaConflitoDaMesmaVersao() throws Exception {
        String cnpj = "30248180000196";
        var ref = LocalDate.of(2026, 11, 1);
        var cotas = new BigDecimal("22084202.904");
        var mes = new InformeFiiCvm.MesFii(
                ref,
                1,
                ref.plusDays(10),
                "HCTR teste",
                null,
                new BigDecimal("2266079549.43"),
                new BigDecimal("102.610885"),
                113336,
                cotas,
                null,
                null);
        gravarMensal("HCTR11", cnpj, mes);
        gravarMensal("HCTR11", cnpj, mes);
        var ficha = mvc.perform(get(API + "/HCTR11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensal.cotasEmitidas").value(22084202.904))
                .andExpect(jsonPath("$.mensal.cotasEmitidasTexto").value("22084202.904"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(ficha).contains("22084202.904");
        assertThat(banco.queryForObject(
                        "select cotas_emitidas from informe_mensal_fii where cnpj_classe=?", BigDecimal.class, cnpj))
                .isEqualByComparingTo(cotas);
        var alterado = new InformeFiiCvm.MesFii(
                ref,
                1,
                ref.plusDays(10),
                "HCTR teste",
                null,
                mes.pl(),
                mes.vpc(),
                mes.cotistas(),
                cotas.add(new BigDecimal("0.001")),
                null,
                null);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> gravarMensal("HCTR11", cnpj, alterado))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void zipOficialDosNoveFundosSeDisponivel() throws Exception {
        String caminho = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(caminho != null && !caminho.isBlank(), "ZIPs oficiais locais opcionais");
        byte[] mensal = Files.readAllBytes(Path.of(caminho, "inf_mensal_fii_2026.zip"));
        byte[] trimestral = Files.readAllBytes(Path.of(caminho, "inf_trimestral_fii_2026.zip"));
        for (var piloto : InformesFiiPapel.CLASSES.entrySet()) {
            var ticker = piloto.getKey();
            var cnpj = piloto.getValue();
            var lm = parser.lerMensalFundo(mensal, 2026, COLETA, cnpj);
            var lt = parser.lerTrimestralFundo(trimestral, 2026, COLETA, cnpj);
            gravador.gravarMensal(ticker, lm);
            gravador.gravarTrimestral(ticker, lt);
            var mes = lm.meses().stream()
                    .max(java.util.Comparator.comparing(InformeFiiCvm.MesFii::competencia)
                            .thenComparingInt(InformeFiiCvm.MesFii::versao))
                    .orElseThrow();
            var trimestre = lt.trimestres().stream()
                    .max(java.util.Comparator.comparing(InformeFiiCvm.TrimestreFii::dataReferencia)
                            .thenComparingInt(InformeFiiCvm.TrimestreFii::versao))
                    .orElseThrow();
            mvc.perform(get(API + "/" + ticker))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cnpjClasse").value(cnpj))
                    .andExpect(jsonPath("$.mensal.competencia")
                            .value(mes.competencia().toString()))
                    .andExpect(jsonPath("$.mensal.versao").value(mes.versao()))
                    .andExpect(jsonPath("$.mensal.numeroCotistas").value(mes.cotistas()))
                    .andExpect(jsonPath("$.mensal.arquivoSha256").value(lm.sha256()))
                    .andExpect(jsonPath("$.trimestral.dataReferencia")
                            .value(trimestre.dataReferencia().toString()))
                    .andExpect(jsonPath("$.trimestral.versao").value(trimestre.versao()))
                    .andExpect(jsonPath("$.trimestral.arquivoSha256").value(lt.sha256()))
                    .andExpect(jsonPath("$.ativos", hasSize(trimestre.ativos().size())))
                    .andExpect(jsonPath("$.ativos[0].registroCsv")
                            .value(trimestre.ativos().getFirst().registroCsv()));
        }
    }

    private void gravarMensal(String ticker, String cnpj, InformeFiiCvm.MesFii... meses) {
        gravador.gravarMensal(
                ticker,
                new InformeFiiCvm.LoteMensal(
                        cnpj,
                        List.of(meses),
                        InformeFiiCvm.fonteMensal(2026),
                        List.of("geral.csv", "complemento.csv"),
                        HASH,
                        COLETA));
    }

    private void gravarTrimestral(String ticker, String cnpj, InformeFiiCvm.TrimestreFii... trimestres) {
        gravador.gravarTrimestral(
                ticker,
                new InformeFiiCvm.LoteTrimestral(
                        cnpj,
                        List.of(trimestres),
                        InformeFiiCvm.fonteTrimestral(2026),
                        List.of("geral.csv", "ativo.csv"),
                        HASH,
                        COLETA));
    }

    private static InformeFiiCvm.MesFii mes(
            String referencia, int versao, String nome, String pl, String cota, int cotistas, long cotas) {
        LocalDate data = LocalDate.parse(referencia);
        return new InformeFiiCvm.MesFii(
                data,
                versao,
                data.plusDays(10),
                nome,
                null,
                new BigDecimal(pl),
                new BigDecimal(cota),
                cotistas,
                cotas,
                null,
                null);
    }

    private static InformeFiiCvm.TrimestreFii trimestre(
            String referencia, int versao, String nome, InformeFiiCvm.AtivoFii... ativos) {
        LocalDate data = LocalDate.parse(referencia);
        return new InformeFiiCvm.TrimestreFii(data, versao, data.plusDays(10), nome, List.of(ativos));
    }

    private static InformeFiiCvm.AtivoFii ativo(int ordem, String tipo, String emissor, String valor, int registroCsv) {
        return new InformeFiiCvm.AtivoFii(
                ordem,
                tipo,
                emissor,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                new BigDecimal(valor),
                registroCsv);
    }
}
