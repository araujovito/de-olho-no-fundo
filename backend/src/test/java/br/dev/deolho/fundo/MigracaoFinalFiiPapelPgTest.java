package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/** Regressão de upgrade: uma base V33 já populada com os nove FIIs e RURA não é um banco vazio. */
class MigracaoFinalFiiPapelPgTest {
    @Test
    void migraHistoricoOcupadoPreservaLinhasEReimportaSemDuplicar() throws Exception {
        var url = System.getenv("FUNDO_PG_TEST_URL");
        var cvm = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(url != null && cvm != null, "PostgreSQL local descartável e ZIPs oficiais opcionais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var m = Files.readAllBytes(Path.of(cvm, "inf_mensal_fii_2026.zip"));
        var t = Files.readAllBytes(Path.of(cvm, "inf_trimestral_fii_2026.zip"));
        var admin = new JdbcTemplate(new DriverManagerDataSource(url, "testador", ""));
        var schema = "qa_upgrade_" + Long.toUnsignedString(System.nanoTime());
        admin.execute("create schema " + schema);
        try {
            var ds = new DriverManagerDataSource(url + "?currentSchema=" + schema, "testador", "");
            var banco = new JdbcTemplate(ds);
            var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
            Flyway.configure()
                    .dataSource(ds)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .target("33")
                    .load()
                    .migrate();

            var parser = new InformeFiiCvm();
            var informes = new InformesFiiPapel(banco);
            var resultados = new ResultadosTrimestraisFii(banco, informes);
            var rura = new SerieLonga(banco, null);
            var rm = parser.lerMensal(SerieFiiAmostra.mensal(), 2025, Instant.EPOCH);
            var rt = parser.lerTrimestral(SerieFiiAmostra.trimestral(), 2025, Instant.EPOCH);
            tx.executeWithoutResult(s -> {
                assertThat(rura.gravarMensal(rm)).isPositive();
                assertThat(rura.gravarTrimestral(rt)).isPositive();
            });
            var declarado = ResultadoFiiCvm.ler(t, 2026, Instant.EPOCH, Set.copyOf(InformesFiiPapel.CLASSES.values()));
            for (var f : InformesFiiPapel.CLASSES.entrySet()) {
                var mensal = parser.lerMensalFundo(m, 2026, Instant.EPOCH, f.getValue());
                var trimestral = parser.lerTrimestralFundo(t, 2026, Instant.EPOCH, f.getValue());
                tx.executeWithoutResult(s -> {
                    assertThat(informes.gravarMensal(f.getKey(), mensal))
                            .isEqualTo(mensal.meses().size());
                    assertThat(resultados.gravar(f.getKey(), trimestral, declarado))
                            .isPositive();
                });
            }
            var hctr = InformesFiiPapel.CLASSES.get("HCTR11");
            assertThat(banco.queryForObject(
                            "select cotas_emitidas from informe_mensal_fii where cnpj_classe=? order by competencia"
                                    + " desc,versao desc limit 1",
                            BigDecimal.class,
                            hctr))
                    .isEqualByComparingTo("22084202.904");
            assertThat(IdentidadesFiiPapel.FUNDOS.get("PCIP11").aliases())
                    .anyMatch(a -> a.ticker().equals("CVBI11"));
            assertThat(InformesFiiPapel.CLASSES).doesNotContainKeys("KNIP11", "KNHY11", "CVBI11", "RURA11");

            // Dados de upgrade legados de CRI e CRA deliberadamente sintéticos e distintos.
            // O mesmo certificado nos universos distintos não autoriza cruzamento nem prova vínculo.
            for (String tipo : List.of("cri", "cra")) {
                var fonte = "https://dados.cvm.gov.br/exemplo-sintetico-" + tipo;
                var sha = tipo.equals("cri") ? "a".repeat(64) : "b".repeat(64);
                banco.update(
                        "insert into radar_" + tipo
                                + "_lote(competencia,fonte_url,arquivo_sha256,coletado_em,emissoes,classes) "
                                + "values ('2026-09-01',?,?,'2026-10-01T00:00:00Z',1,1)",
                        fonte,
                        sha);
                banco.update(
                        "insert into radar_" + tipo
                                + "_emissao(competencia,cnpj_emissora,certificado,versao,data_entrega,emissao,registro_geral,creditos)"
                                + " values ('2026-09-01','12345678000199','SINTETICO',1,'2026-10-01','1',2,?)",
                        tipo.equals("cri") ? 100 : 200);
                banco.update("insert into radar_" + tipo
                        + "_classe(competencia,cnpj_emissora,certificado,registro_classe,codigo_cetip,serie,situacao) "
                        + "values ('2026-09-01','12345678000199','SINTETICO',2,'25A1234567','1','SINTETICO')");
            }

            var antes = capturar(banco);
            var flyway = Flyway.configure()
                    .dataSource(ds)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .load();
            assertThat(flyway.migrate().migrationsExecuted).isPositive();
            flyway.validate();
            assertThat(capturar(banco)).isEqualTo(antes);
            assertThat(banco.queryForObject("select sha_recorte from radar_cri_lote", String.class))
                    .isNull();
            assertThat(banco.queryForObject("select sha_recorte from radar_cra_lote", String.class))
                    .isNull();
            assertThat(banco.queryForObject("select count(*) from radar_fonte_observacao", Integer.class))
                    .isZero();
            assertThat(banco.queryForObject("select count(*) from fundo where ticker='RURA11'", Integer.class))
                    .isEqualTo(1);

            // Replay com a mesma evidência: nada muda nas tabelas financeiras (inclusive metadados de origem).
            for (var f : InformesFiiPapel.CLASSES.entrySet()) {
                var mensal = parser.lerMensalFundo(m, 2026, Instant.EPOCH.plusSeconds(60), f.getValue());
                var trimestral = parser.lerTrimestralFundo(t, 2026, Instant.EPOCH.plusSeconds(60), f.getValue());
                tx.executeWithoutResult(s -> {
                    assertThat(informes.gravarMensal(f.getKey(), mensal)).isZero();
                    assertThat(resultados.gravar(f.getKey(), trimestral, declarado))
                            .isZero();
                });
            }
            assertThat(flyway.migrate().migrationsExecuted).isZero();
            assertThat(capturar(banco)).isEqualTo(antes);
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    private static Map<String, List<String>> capturar(JdbcTemplate banco) {
        var resultado = new TreeMap<String, List<String>>();
        for (String tabela : List.of(
                "fundo",
                "informe_mensal_fii",
                "informe_trimestral_fii",
                "ativo_trimestral_fii",
                "resultado_trimestral_fii")) {
            resultado.put(
                    tabela,
                    banco.queryForList(
                            "select to_jsonb(t)::text as linha from " + tabela + " t order by linha", String.class));
        }
        // A coluna nova de hash ainda não existia. Projetar o contrato V33, cuja prova precisa ser preservada.
        for (String tipo : List.of("cri", "cra")) {
            String tabela = "radar_" + tipo + "_lote";
            resultado.put(
                    tabela,
                    banco.queryForList(
                            "select"
                                    + " jsonb_build_array(competencia,fonte_url,arquivo_sha256,coletado_em,emissoes,classes)::text"
                                    + " as linha from "
                                    + tabela + " order by linha",
                            String.class));
            for (String sufixo : List.of("_emissao", "_classe")) {
                tabela = "radar_" + tipo + sufixo;
                resultado.put(
                        tabela,
                        banco.queryForList(
                                "select to_jsonb(t)::text as linha from " + tabela + " t order by linha",
                                String.class));
            }
        }
        return resultado;
    }
}
