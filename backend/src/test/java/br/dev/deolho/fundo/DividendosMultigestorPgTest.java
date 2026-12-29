package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DividendosMultigestorPgTest {
    @Test
    void csvOficialNoveFundosEConsultaSuspendendoTrimestreContestado() throws Exception {
        String url = System.getenv("FUNDO_PG_TEST_URL");
        String pasta = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(url != null && pasta != null, "PG descartável e ZIP CVM opcional");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var admin = new JdbcTemplate(new DriverManagerDataSource(url, "testador", ""));
        String schema = "div_multi_" + Long.toUnsignedString(System.nanoTime());
        admin.execute("create schema " + schema);
        try {
            var ds = new DriverManagerDataSource(url + "?currentSchema=" + schema, "testador", "");
            Flyway.configure()
                    .dataSource(ds)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .load()
                    .migrate();
            var banco = new JdbcTemplate(ds);
            var informes = new InformesFiiPapel(banco);
            var trimestrais = new ResultadosTrimestraisFii(banco, informes);
            var parser = new InformeFiiCvm();
            var zip = Files.readAllBytes(Path.of(pasta, "inf_trimestral_fii_2026.zip"));
            var coleta = Instant.parse("2026-12-28T10:00:00Z");
            var classes = InformesFiiPapel.CLASSES;
            var lote = ResultadoFiiCvm.ler(zip, 2026, coleta, java.util.Set.copyOf(classes.values()));
            for (var e : classes.entrySet()) {
                trimestrais.gravar(e.getKey(), parser.lerTrimestralFundo(zip, 2026, coleta, e.getValue()), lote);
            }
            assertThat(banco.queryForObject("select count(*) from resultado_trimestral_fii", Integer.class))
                    .isEqualTo(27);
            var mapper =
                    new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
            var mvc = MockMvcBuilders.standaloneSetup(
                            new DividendosFiiPapelController(new DividendosFiiPapel(mapper), trimestrais))
                    .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                    .build();
            // O campo distribuído pode cobrir outro período; a API trimestral não calcula razão.
            var base = "/api/v1/fundos/papel/MXRF11/dividendos/trimestral";
            mvc.perform(get(base).param("de", "2026-06").param("ate", "2026-09"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.trimestres[0].valores.resultadoFinanceiroTrimestralReais")
                            .value(143357920.64))
                    .andExpect(jsonPath("$.trimestres[0].valores.rendimentosDeclaradosReais")
                            .value(273964792.86));
            banco.update(
                    """
                    insert into manifesto_coleta_fii(ticker,cnpj_classe,ano,iniciado_em,resultado,detalhe)
                    values ('MXRF11',?,2026,now(),'FALHA_GRAVACAO',?::jsonb)
                    """,
                    classes.get("MXRF11"),
                    "{\"conflitoTrimestral\":{\"dataReferencia\":\"2026-09-30\",\"versao\":1}}");
            mvc.perform(get(base).param("de", "2026-06").param("ate", "2026-09"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.trimestres[0].situacao").value("DECLARADO"))
                    .andExpect(jsonPath("$.trimestres[1].situacao").value("FONTE_TRIMESTRAL_CONTESTADA"))
                    .andExpect(jsonPath("$.trimestres[1].valores").isEmpty())
                    .andExpect(jsonPath("$.trimestres[1].fonte").isEmpty());
            // Manifesto não altera os dados históricos.
            assertThat(banco.queryForObject("select count(*) from resultado_trimestral_fii", Integer.class))
                    .isEqualTo(27);
            for (String ticker : List.of("PCIP11", "MCCI11", "IRIM11", "RECR11")) {
                mvc.perform(get("/api/v1/fundos/papel/" + ticker + "/dividendos")
                                .param("de", "2026-09")
                                .param("ate", "2026-09"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.meses[0].demonstrativoGestor.publicado.fonte")
                                .exists());
            }
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }
}
