package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.SerializationFeature;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;

class OperacaoLeituraPgTest {
    @Test
    void prontidaoTecnicaECoberturaFinanceiraSaoDistintasComDadosOficiais() throws Exception {
        var url = System.getenv("FUNDO_PG_TEST_URL");
        var dados = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(url != null && dados != null, "PG descartável e ZIPs oficiais opcionais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var admin = new JdbcTemplate(new DriverManagerDataSource(url, "testador", ""));
        var schema = "operacao_teste_" + Long.toUnsignedString(System.nanoTime());
        admin.execute("create schema " + schema);
        try {
            var ds = new DriverManagerDataSource(url + "?currentSchema=" + schema, "testador", "");
            var banco = new JdbcTemplate(ds);
            var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
            var hoje = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
            var leitura = new OperacaoLeitura(banco, new CatalogoFiiPapel(banco), hoje, 2, 2);
            var mvc = MockMvcBuilders.standaloneSetup(new OperacaoLeituraController(leitura))
                    .setMessageConverters(new MappingJackson2HttpMessageConverter(Jackson2ObjectMapperBuilder.json()
                            .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                            .build()))
                    .build();
            // V33 não tem tabelas da revisão V36. A sonda deve falhar primeiro, sem revelar o schema.
            Flyway.configure()
                    .dataSource(ds)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .target("33")
                    .load()
                    .migrate();
            mvc.perform(get("/api/v1/operacao/vivo")).andExpect(status().isOk());
            mvc.perform(get("/api/v1/operacao/prontidao"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(content()
                            .json("{\"estado\":\"INDISPONIVEL\",\"leituraDisponivel\":false}", JsonCompareMode.STRICT));
            Flyway.configure()
                    .dataSource(ds)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .load()
                    .migrate();
            mvc.perform(get("/api/v1/operacao/prontidao"))
                    .andExpect(status().isOk())
                    .andExpect(content()
                            .json("{\"estado\":\"PRONTO\",\"leituraDisponivel\":true}", JsonCompareMode.STRICT));
            mvc.perform(get("/api/v1/operacao/qualidade"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.situacao").value("SEM_DADOS"))
                    .andExpect(jsonPath("$.fundos", hasSize(9)))
                    .andExpect(jsonPath("$.coberturaIntegralNaoVerificada").value(true))
                    .andExpect(jsonPath("$.evidenciasLocais.coberturaExternaNaoVerificada")
                            .value(true))
                    .andExpect(jsonPath("$.evidenciasLocais.falhasAntesDeRegistroNaoMedidas")
                            .value(true))
                    .andExpect(jsonPath("$.evidenciasLocais.cri.estado").value("SEM_REGISTRO_LOCAL"))
                    .andExpect(jsonPath("$.evidenciasLocais.eventos.estado").value("SEM_REGISTRO_LOCAL"))
                    .andExpect(jsonPath("$.evidenciasLocais.eventos.eventosRegistrados")
                            .value(0))
                    .andExpect(jsonPath("$.evidenciasLocais.pdfsAlertas.estado").value("SEM_REGISTRO_LOCAL"));

            var mensal = Files.readAllBytes(Path.of(dados, "inf_mensal_fii_2026.zip"));
            var trimestral = Files.readAllBytes(Path.of(dados, "inf_trimestral_fii_2026.zip"));
            var parser = new InformeFiiCvm();
            var informes = new InformesFiiPapel(banco);
            var resultados = new ResultadosTrimestraisFii(banco, informes);
            var classes = InformesFiiPapel.CLASSES;
            var loteResultado = ResultadoFiiCvm.ler(trimestral, 2026, hoje.instant(), Set.copyOf(classes.values()));
            for (var f : classes.entrySet()) {
                var m = parser.lerMensalFundo(mensal, 2026, hoje.instant(), f.getValue());
                var t = parser.lerTrimestralFundo(trimestral, 2026, hoje.instant(), f.getValue());
                tx.executeWithoutResult(s -> {
                    informes.gravarMensal(f.getKey(), m);
                    resultados.gravar(f.getKey(), t, loteResultado);
                });
            }
            // Radar não carregado: qualidade incompleta ainda é 200, com lacuna, sem travar API.
            mvc.perform(get("/api/v1/operacao/qualidade"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.situacao").value("ATENCAO"))
                    .andExpect(jsonPath("$.fundos[?(@.ticker == 'KNCR11')].mensal.estado", contains("NA_META")))
                    .andExpect(jsonPath(
                            "$.fundos[?(@.ticker == 'KNCR11')].trimestral.dataReferencia", contains("2026-09-30")))
                    .andExpect(jsonPath(
                            "$.fundos[?(@.ticker == 'KNCR11')].resultadoTrimestral.estado", contains("NA_META")))
                    .andExpect(jsonPath("$.cri.estado").value("SEM_DADOS"))
                    .andExpect(jsonPath("$.cra.estado").value("SEM_DADOS"))
                    .andExpect(jsonPath("$.coberturaEventos").value("NAO_MEDIDA"));
            var consulta = leitura.qualidade();
            assertThat(consulta.fundos()).hasSize(9).allSatisfy(f -> {
                assertThat(f.mensal().dataReferencia()).isNotNull();
                assertThat(f.trimestral().dataReferencia()).isNotNull();
            });

            // Cache sintético de PDFs de alertas: documento ativo ilegível, vazio,
            // lido e verificado sem ocorrência e inativo. Nenhum significa janela completa.
            for (int id = 1; id <= 4; id++) {
                banco.update(
                        """
                        insert into alerta_documento(documento_id,origem,cnpj,categoria,tipo,data_entrega,
                            versao,status,status_conferido_em,fonte_url,formato,arquivo_sha256,tamanho_bytes,
                            texto,baixado_em,falha_na_leitura)
                        values (?, 'fundo:123','00000000000000','categoria','tipo',now(),1,?,now(),
                            'https://example.invalid', 'PDF', repeat('a',64),1,?, now(),?)
                        """,
                        id,
                        id == 4 ? "IC" : "AC",
                        id == 1 ? null : id == 2 ? "" : "TEXTO-PRIVADO-FIXTURE",
                        id == 1 ? "FALHA-PRIVADA-FIXTURE" : null);
            }
            banco.update("insert into alerta_verificacao(documento_id,codigo,ocorrencias,verificado_em) "
                    + "values (3,'CRA01234567',0,now())");
            mvc.perform(get("/api/v1/operacao/qualidade"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.evidenciasLocais.pdfsAlertas.estado").value("EVIDENCIA_LOCAL_PARCIAL"))
                    .andExpect(jsonPath("$.evidenciasLocais.pdfsAlertas.pdfsAtivosGuardados")
                            .value(3))
                    .andExpect(jsonPath("$.evidenciasLocais.pdfsAlertas.pdfsAtivosIlegiveis")
                            .value(1))
                    .andExpect(jsonPath("$.evidenciasLocais.pdfsAlertas.pdfsAtivosSemTextoExtraido")
                            .value(1))
                    .andExpect(jsonPath("$.evidenciasLocais.pdfsAlertas.pdfsAtivosSemNenhumaVerificacao")
                            .value(2))
                    .andExpect(content().string(not(containsString("PRIVADO-FIXTURE"))))
                    .andExpect(content().string(not(containsString("PRIVADA-FIXTURE"))));

            // Manifesto sintético de conflito somente financeiro. A carteira ainda está na meta.
            banco.update(
                    """
                    insert into manifesto_coleta_fii (ticker,cnpj_classe,ano,iniciado_em,resultado,detalhe)
                    values ('KNCR11',?,2026,now(),'FALHA_GRAVACAO',
                      '{"conflitosResultados":[{"dataReferencia":"2026-09-30","versao":1}]}'::jsonb)
                    """,
                    classes.get("KNCR11"));
            mvc.perform(get("/api/v1/operacao/qualidade"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath(
                            "$.fundos[?(@.ticker == 'KNCR11')].resultadoTrimestral.estado",
                            contains("FONTE_CONTESTADA")))
                    .andExpect(jsonPath("$.fundos[?(@.ticker == 'KNCR11')].trimestral.estado", contains("NA_META")))
                    .andExpect(jsonPath(
                            "$.fundos[?(@.ticker == 'KNSC11')].resultadoTrimestral.estado", contains("NA_META")));
            mvc.perform(get("/api/v1/operacao/prontidao")).andExpect(status().isOk());

            // Lotes oficiais de CRI e CRA, se o fixture comum contém os ZIPs. O teste não precisa baixar nada.
            for (var tipo : InformeCriCvm.Tipo.values()) {
                var caminho = Path.of(
                        dados, tipo.arquivo("geral", 2026).replace("_geral", "").replace(".csv", ".zip"));
                assertThat(caminho).isRegularFile();
                {
                    var lote = new InformeCriCvm()
                            .ler(tipo, Files.readAllBytes(caminho), LocalDate.of(2026, 9, 1), hoje.instant());
                    tx.executeWithoutResult(s -> new InformesCriGuardados(banco).gravar(lote));
                    var qualidade = leitura.qualidade();
                    var indicador = tipo == InformeCriCvm.Tipo.CRI ? qualidade.cri() : qualidade.cra();
                    assertThat(indicador.estado()).isEqualTo(OperacaoLeitura.Estado.DEFASADO);
                    assertThat(indicador.dataReferencia()).isEqualTo(LocalDate.parse("2026-09-01"));
                    var evidencias = tipo == InformeCriCvm.Tipo.CRI
                            ? qualidade.evidenciasLocais().cri()
                            : qualidade.evidenciasLocais().cra();
                    assertThat(evidencias.estado())
                            .isEqualTo(EvidenciasOperacionaisLocais.Estado.EVIDENCIA_LOCAL_PARCIAL);
                    assertThat(evidencias.vigenciaFonte()).isEqualTo(VigenciaSecuritizacao.Situacao.VIGENTE);
                    assertThat(evidencias.emissoesDeclaradasNoLote()).isEqualTo(evidencias.emissoesPersistidas());
                    assertThat(evidencias.classesDeclaradasNoLote()).isEqualTo(evidencias.classesPersistidas());
                    assertThat(evidencias.emissoesPersistidas()).isPositive();
                    assertThat(evidencias.classesPersistidas()).isPositive();
                }
            }
            banco.update(
                    """
                insert into radar_fonte_observacao (tipo,competencia,sha_aceito,sha_observado,coletado_em,
                    fonte_url,estado,sha_recorte_aceito)
                select 'CRA', competencia, arquivo_sha256, repeat('f',64), now(), fonte_url,
                    'PENDENTE_LEITURA', sha_recorte from radar_cra_lote
                """);
            mvc.perform(get("/api/v1/operacao/qualidade"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cra.estado").value("FONTE_CONTESTADA"))
                    .andExpect(jsonPath("$.evidenciasLocais.cra.estado").value("FONTE_CONTESTADA"))
                    .andExpect(jsonPath("$.evidenciasLocais.cra.vigenciaFonte").value("FONTE_PENDENTE"))
                    .andExpect(jsonPath("$.evidenciasLocais.cri.vigenciaFonte").value("VIGENTE"));

            // Degradação local sintética: o contador declarado não é prova do persistido.
            banco.update("delete from radar_cri_classe where registro_classe = (select min(registro_classe) from"
                    + " radar_cri_classe)");
            mvc.perform(get("/api/v1/operacao/qualidade"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.evidenciasLocais.cri.estado").value("INCONSISTENTE_LOCAL"))
                    .andExpect(jsonPath("$.evidenciasLocais.coberturaExternaNaoVerificada")
                            .value(true));
            // Mesmo conjunto de privilégios de leitura dedicado usado no ensaio do perfil público.
            String papel = "leitor_" + Long.toUnsignedString(System.nanoTime());
            admin.execute("create role " + papel + " login noinherit");
            try {
                admin.execute("grant usage on schema " + schema + " to " + papel);
                admin.execute("grant select on all tables in schema " + schema + " to " + papel);
                var bancoLeitor =
                        new JdbcTemplate(new DriverManagerDataSource(url + "?currentSchema=" + schema, papel, ""));
                PerfilPublico.conferirPapel(bancoLeitor);
                var leituraLeitor = new OperacaoLeitura(bancoLeitor, new CatalogoFiiPapel(bancoLeitor), hoje, 2, 2);
                leituraLeitor.verificarProntidao();
                assertThat(leituraLeitor.qualidade().evidenciasLocais())
                        .isEqualTo(leitura.qualidade().evidenciasLocais());
            } finally {
                admin.execute("drop owned by " + papel);
                admin.execute("drop role " + papel);
            }
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }
}
