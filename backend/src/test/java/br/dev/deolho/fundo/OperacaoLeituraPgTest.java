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
                    .andExpect(jsonPath("$.coberturaIntegralNaoVerificada").value(true));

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
                }
            }
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }
}
