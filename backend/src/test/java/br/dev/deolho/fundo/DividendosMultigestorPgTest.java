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
                            new DividendosFiiPapelController(new DividendosFiiPapel(mapper, banco), trimestrais))
                    .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                    .build();
            var mensal = "/api/v1/fundos/papel/MXRF11/dividendos";
            var mxrf = classes.get("MXRF11");
            // Sem lote aplicado, a prova editorial permanece histórica e os cálculos ainda estão disponíveis.
            mvc.perform(get(mensal).param("de", "2026-06").param("ate", "2026-06"))
                    .andExpect(jsonPath("$.meses[0].coberturaFinanceira").isNumber());
            // Uma tentativa observada pode contradizer a prova antes mesmo de a carga ser aplicada.
            banco.update(
                    """
                    insert into manifesto_coleta_fii(ticker,cnpj_classe,ano,iniciado_em,resultado,detalhe)
                    values ('MXRF11',?,2026,now(),'FALHA_GRAVACAO',?::jsonb)
                    """,
                    mxrf,
                    "{\"conflitosMensais\":[{\"competencia\":\"2026-06-01\",\"versao\":2}]}");
            mvc.perform(get(mensal).param("de", "2026-06").param("ate", "2026-06"))
                    .andExpect(jsonPath("$.meses[0].coberturaFinanceira").isEmpty())
                    .andExpect(jsonPath("$.meses[0].diferencaFinanceiraReais").isEmpty())
                    .andExpect(jsonPath("$.meses[0].resultadoFinanceiroPorCotaEncerramento")
                            .isEmpty())
                    .andExpect(jsonPath("$.meses[0].declaradoNoRelatorio.resultadoFinanceiroReais")
                            .value(50484717))
                    .andExpect(jsonPath("$.meses[0].declaradoNoRelatorio.fonteCotasCvm.versao")
                            .value(2))
                    .andExpect(jsonPath("$.meses[0].lacunas")
                            .value(org.hamcrest.Matchers.hasItem("FONTE_COTAS_CVM_CONTESTADA")));
            var zipMensal = Files.readAllBytes(Path.of(pasta, "inf_mensal_fii_2026.zip"));
            var loteMensal = parser.lerMensalFundo(zipMensal, 2026, coleta, mxrf);
            informes.gravarMensal("MXRF11", loteMensal);
            // Replay da mesma versão não apaga a observação; outras competências continuam independentes.
            informes.gravarMensal("MXRF11", loteMensal);
            mvc.perform(get(mensal).param("de", "2026-06").param("ate", "2026-06"))
                    .andExpect(jsonPath("$.meses[0].coberturaFinanceira").isEmpty());
            mvc.perform(get(mensal).param("de", "2026-08").param("ate", "2026-09"))
                    .andExpect(jsonPath("$.meses[0].coberturaFinanceira").isNumber())
                    .andExpect(jsonPath("$.meses[1].coberturaFinanceira").isNumber());
            // Uma sucessora aplicada, ainda sem revisão editorial, não torna o relatório antigo atual novamente.
            banco.update(
                    """
                    insert into informe_mensal_fii(cnpj_classe,competencia,versao,data_entrega,nome_informado,isin_informado,
                       patrimonio_liquido,valor_patrimonial_cota,numero_cotistas,cotas_emitidas,valor_ativo,data_informacao_cotistas,
                       fonte_url,arquivos_csv,arquivo_sha256,coletado_em)
                    select cnpj_classe,competencia,versao+1,data_entrega,nome_informado,isin_informado,
                       patrimonio_liquido,valor_patrimonial_cota,numero_cotistas,cotas_emitidas,valor_ativo,data_informacao_cotistas,
                       fonte_url,arquivos_csv,arquivo_sha256,coletado_em
                    from informe_mensal_fii where cnpj_classe=? and competencia=date '2026-09-01' and versao=1
                    """,
                    mxrf);
            mvc.perform(get(mensal).param("de", "2026-08").param("ate", "2026-09"))
                    .andExpect(jsonPath("$.meses[0].coberturaFinanceira").isNumber())
                    .andExpect(jsonPath("$.meses[1].coberturaFinanceira").isEmpty())
                    .andExpect(jsonPath("$.meses[1].declaradoNoRelatorio.distribuicaoTabelaReais")
                            .value(56720627));
            // Manifesto já viu uma versão superior de agosto que ainda não foi aplicada.
            banco.update(
                    """
                    insert into manifesto_coleta_fii(ticker,cnpj_classe,ano,iniciado_em,resultado,detalhe)
                    values ('MXRF11',?,2026,now(),'PAR_INCOMPLETO',?::jsonb)
                    """,
                    mxrf,
                    "{\"coberturaMensal\":{\"informes\":[{\"competencia\":\"2026-08-01\",\"versao\":2}]}}");
            mvc.perform(get(mensal).param("de", "2026-08").param("ate", "2026-08"))
                    .andExpect(jsonPath("$.meses[0].coberturaFinanceira").isEmpty())
                    .andExpect(jsonPath("$.meses[0].lacunas")
                            .value(org.hamcrest.Matchers.hasItem("FONTE_COTAS_CVM_CONTESTADA")));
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
