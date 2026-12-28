package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

class InformesFiiPapelTest {
    private final InformeFiiCvm parser = new InformeFiiCvm();

    @Test
    void rejeitaClasseErradaAntesDeAcessarBanco() throws Exception {
        var servico = new InformesFiiPapel(null);
        var mensal = parser.lerMensal(SerieFiiAmostra.mensal(), 2025, Instant.EPOCH);
        var trimestre = parser.lerTrimestral(SerieFiiAmostra.trimestral(), 2025, Instant.EPOCH);
        assertThatThrownBy(() -> servico.gravarMensal("KNCR11", mensal)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servico.gravarTrimestral("RURA11", trimestre))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void importaNoveFundosSemContaminarRuraEmPostgresLocal() throws Exception {
        // Banco descartável criado exclusivamente para testes; nunca aceita host remoto.
        String url = System.getenv("FUNDO_PG_TEST_URL");
        String dir = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(url != null && dir != null, "PostgreSQL e ZIPs oficiais opcionais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        String schema = "fii_teste_" + Long.toUnsignedString(System.nanoTime());
        var ds = new DriverManagerDataSource(url, "testador", "");
        var admin = new JdbcTemplate(ds);
        admin.execute("create schema " + schema);
        try {
            Flyway.configure()
                    .dataSource(ds)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .target("22")
                    .load()
                    .migrate();
            var local = new DriverManagerDataSource(url + "?currentSchema=" + schema, "testador", "");
            var banco = new JdbcTemplate(local);
            var tx = new TransactionTemplate(new DataSourceTransactionManager(local));
            var servico = new InformesFiiPapel(banco);
            var rura = new SerieLonga(banco, null);
            var rm = parser.lerMensal(SerieFiiAmostra.mensal(), 2025, Instant.EPOCH);
            var rt = parser.lerTrimestral(SerieFiiAmostra.trimestral(), 2025, Instant.EPOCH);
            tx.executeWithoutResult(s -> {
                assertThat(rura.gravarMensal(rm)).isEqualTo(2);
                assertThat(rura.gravarTrimestral(rt)).isPositive();
            });
            var ruraMensalAntes = banco.queryForList(
                    "select competencia, versao, cotas_emitidas::text as cotas, patrimonio_liquido, fonte_url, "
                            + "arquivo_sha256, coletado_em from informe_mensal_fii where cnpj_classe=? order by competencia,versao",
                    rm.cnpjClasse());
            // Exercita a migração com registros históricos existentes (não apenas um banco vazio).
            Flyway.configure()
                    .dataSource(ds)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .load()
                    .migrate();
            assertThat(banco.queryForList(
                            "select competencia, versao, cotas_emitidas::text as cotas, patrimonio_liquido, fonte_url, "
                                    + "arquivo_sha256, coletado_em from informe_mensal_fii where cnpj_classe=? order by competencia,versao",
                            rm.cnpjClasse()))
                    .isEqualTo(ruraMensalAntes);
            tx.executeWithoutResult(s -> assertThat(rura.gravarMensal(rm)).isZero());
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> banco.update(
                            "update informe_mensal_fii set cotas_emitidas=cotas_emitidas+0.001 where cnpj_classe=?",
                            rm.cnpjClasse())))
                    .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
            var ruraAntes = banco.queryForList(
                    "select * from ativo_trimestral_fii where cnpj_classe=? order by data_referencia,versao,ordem",
                    rm.cnpjClasse());
            byte[] m = Files.readAllBytes(Path.of(dir, "inf_mensal_fii_2026.zip"));
            byte[] t = Files.readAllBytes(Path.of(dir, "inf_trimestral_fii_2026.zip"));
            for (var entry : InformesFiiPapel.CLASSES.entrySet()) {
                String ticker = entry.getKey();
                String cnpj = entry.getValue();
                var mensal = parser.lerMensalFundo(m, 2026, Instant.EPOCH, cnpj);
                var trimestre = parser.lerTrimestralFundo(t, 2026, Instant.EPOCH, cnpj);
                tx.executeWithoutResult(s -> {
                    assertThat(servico.gravarMensal(ticker, mensal))
                            .isEqualTo(mensal.meses().size());
                    assertThat(servico.gravarTrimestral(ticker, trimestre))
                            .isEqualTo(trimestre.trimestres().size());
                    assertThat(servico.gravarMensal(ticker, mensal)).isZero();
                    assertThat(servico.gravarTrimestral(ticker, trimestre)).isZero();
                });
                assertThat(banco.queryForObject(
                                "select count(*) from informe_mensal_fii where cnpj_classe=?", Integer.class, cnpj))
                        .isEqualTo(mensal.meses().size());
                var ativos = trimestre.trimestres().getLast().ativos();
                var qtd = banco.queryForObject(
                        "select count(*) from ativo_trimestral_fii where cnpj_classe=? and data_referencia=? and versao=? and registro_csv is not null",
                        Integer.class,
                        cnpj,
                        trimestre.trimestres().getLast().dataReferencia(),
                        trimestre.trimestres().getLast().versao());
                assertThat(qtd).isEqualTo(ativos.size());
                assertThat(banco.queryForObject(
                                "select count(*) from ativo_trimestral_fii where cnpj_classe=? and data_referencia=? and versao=? and codigo_titulo is not null",
                                Long.class,
                                cnpj,
                                trimestre.trimestres().getLast().dataReferencia(),
                                trimestre.trimestres().getLast().versao()))
                        .isEqualTo(ativos.stream()
                                .filter(a -> a.codigoTitulo().isPresent())
                                .count());
            }
            var kncr = parser.lerMensalFundo(m, 2026, Instant.EPOCH, "16706958000132");
            var ultimo = kncr.meses().getLast();
            var revisao = new InformeFiiCvm.MesFii(
                    ultimo.competencia(),
                    ultimo.versao() + 1,
                    ultimo.entrega().plusDays(1),
                    ultimo.nome(),
                    ultimo.isin(),
                    ultimo.pl(),
                    ultimo.vpc(),
                    ultimo.cotistas() + 1,
                    ultimo.cotas(),
                    ultimo.valorAtivo(),
                    ultimo.dataInformacaoCotistas());
            var conflito = new InformeFiiCvm.MesFii(
                    ultimo.competencia(),
                    ultimo.versao(),
                    ultimo.entrega(),
                    ultimo.nome(),
                    ultimo.isin(),
                    ultimo.pl().add(BigDecimal.ONE),
                    ultimo.vpc(),
                    ultimo.cotistas(),
                    ultimo.cotas(),
                    ultimo.valorAtivo(),
                    ultimo.dataInformacaoCotistas());
            var loteConflitante = new InformeFiiCvm.LoteMensal(
                    kncr.cnpjClasse(),
                    List.of(revisao, conflito),
                    kncr.fonte(),
                    kncr.arquivos(),
                    kncr.sha256(),
                    kncr.coleta());
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> servico.gravarMensal("KNCR11", loteConflitante)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Versão existente");
            assertThat(banco.queryForObject(
                            "select count(*) from informe_mensal_fii where cnpj_classe=?",
                            Integer.class,
                            kncr.cnpjClasse()))
                    .isEqualTo(kncr.meses().size());
            var loteRevisao = new InformeFiiCvm.LoteMensal(
                    kncr.cnpjClasse(), List.of(revisao), kncr.fonte(), kncr.arquivos(), kncr.sha256(), kncr.coleta());
            tx.executeWithoutResult(s -> {
                assertThat(servico.gravarMensal("KNCR11", loteRevisao)).isEqualTo(1);
                assertThat(servico.gravarMensal("KNCR11", loteRevisao)).isZero();
            });
            assertThat(banco.queryForList(
                            "select * from ativo_trimestral_fii where cnpj_classe=? order by data_referencia,versao,ordem",
                            rm.cnpjClasse()))
                    .isEqualTo(ruraAntes);
            assertThat(banco.queryForObject("select count(*) from fundo", Integer.class))
                    .isEqualTo(10);
            assertThatThrownBy(() -> servico.gravarMensal("KNCR11", rm)).isInstanceOf(IllegalArgumentException.class);
        } finally {
            // Apenas o esquema exclusivo criado pelo próprio teste.
            admin.execute("drop schema " + schema + " cascade");
        }
    }
}
