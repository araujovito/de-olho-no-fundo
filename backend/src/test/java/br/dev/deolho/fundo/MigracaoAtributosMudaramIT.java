package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * V17 numa base que já estava em V14 com conciliação gravada: o CHECK sem nome de V8 é achado no catálogo e trocado,
 * os pares existentes ficam com {@code motivo_historico} nulo e o novo estado só entra com motivo. A base vai de V14
 * direto para a última versão: V15 (demonstração financeira), V16 (alertas) e V17, nesta ordem. Uma base vazia aplica
 * todas na ordem.
 */
@Testcontainers
class MigracaoAtributosMudaramIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static Flyway flyway(String alvo) {
        return Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .target(alvo)
                .load();
    }

    private static final String PAR =
            """
            insert into conciliacao_par(versao_id,ordem,etapa,etapa_descricao,confianca,candidatos,
                concordancia_historico,regra,erro_normalizado,valor_relatorio_milhoes,valor_cda_milhoes,
                percentual_pl_relatorio,percentual_pl_cda,posicao)
            values (?,?,2,'só valor','ALTA',1,?,'regra',0.1,12.3,12.39,0.8,0.75,?)
            """;

    @Test
    void v17SobreBaseEmV14ComDados() {
        flyway("14").migrate();
        var banco = new JdbcTemplate(
                new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        long versao = banco.queryForObject(
                """
                insert into conciliacao_versao(cnpj_fundo,competencia,versao,regra,tolerancia_so_valor_milhoes,
                    tolerancia_cota_relativa,historico,documento_cda,documento_relatorio,patrimonio_liquido_cda,
                    total_relatorio_milhoes,valor_conciliavel_milhoes,valor_conciliado_milhoes,fracao_conciliada,
                    conteudo_sha256,importado_em)
                values ('42479593000160',date '2026-09-01',1,'regra',0.14,0.065,'["2026-06"]'::jsonb,1348746,1350030,
                    1645126021.13,1645.1,1324.9,1324.8,0.9999,repeat('a',64),now())
                returning id
                """,
                Long.class);
        banco.update(PAR, versao, 1, "CONFIRMA", 1);
        banco.update(PAR, versao, 2, "SEM_HISTORICO", 2);
        banco.update(PAR, versao, 3, "CONTRARIA", 3);
        assertThatThrownBy(() -> banco.update(PAR, versao, 4, "ATRIBUTOS_MUDARAM", 4))
                .hasMessageContaining("check");

        var resultado = flyway("latest").migrate();
        assertThat(resultado.success).isTrue();
        assertThat(banco.queryForObject(
                        "select max(version::int) from flyway_schema_history where success", Integer.class))
                .isGreaterThanOrEqualTo(17);
        assertThat(banco.queryForList(
                        "select version from flyway_schema_history where success and version::int > 14"
                                + " order by installed_rank",
                        String.class))
                .startsWith("15", "16", "17");

        assertThat(banco.queryForList(
                        "select concordancia_historico from conciliacao_par order by ordem", String.class))
                .containsExactly("CONFIRMA", "SEM_HISTORICO", "CONTRARIA");
        assertThat(banco.queryForObject(
                        "select count(*) from conciliacao_par where motivo_historico is not null", Long.class))
                .isZero();
        // o CHECK antigo saiu (um só CHECK na coluna, o novo, com nome dado)
        assertThat(banco.queryForList(
                        """
                        select c.conname::text from pg_constraint c
                        join pg_attribute a on a.attrelid = c.conrelid and a.attnum = any (c.conkey)
                        where c.conrelid = 'conciliacao_par'::regclass and c.contype = 'c'
                          and a.attname = 'concordancia_historico'
                        """,
                        String.class))
                .containsExactlyInAnyOrder(
                        "conciliacao_par_concordancia_historico_valida",
                        "conciliacao_par_motivo_historico_so_com_atributos");

        // o novo estado entra com motivo, e só com motivo; os outros não aceitam motivo
        banco.update(
                "insert into conciliacao_par(versao_id,ordem,etapa,etapa_descricao,confianca,candidatos,"
                        + "concordancia_historico,motivo_historico,regra,erro_normalizado,valor_relatorio_milhoes,"
                        + "valor_cda_milhoes,percentual_pl_relatorio,percentual_pl_cda,posicao)"
                        + " values (?,4,2,'só valor','MEDIA',1,'ATRIBUTOS_MUDARAM','quantidade 20.885 → 102.119',"
                        + "'regra',0.1,12.3,12.39,0.8,0.75,4)",
                versao);
        assertThatThrownBy(() -> banco.update(PAR, versao, 5, "ATRIBUTOS_MUDARAM", 5))
                .hasMessageContaining("conciliacao_par_motivo_historico_so_com_atributos");
        assertThatThrownBy(() -> banco.update(
                        "update conciliacao_par set motivo_historico='x' where versao_id=? and ordem=1", versao))
                .hasMessageContaining("conciliacao_par_motivo_historico_so_com_atributos");
        assertThatThrownBy(() -> banco.update(
                        "update conciliacao_par set motivo_historico=' ' where versao_id=? and ordem=4", versao))
                .hasMessageContaining("conciliacao_par_motivo_historico_so_com_atributos");
        assertThatThrownBy(() -> banco.update(PAR, versao, 6, "OUTRO", 6))
                .hasMessageContaining("conciliacao_par_concordancia_historico_valida");
    }

    @Test
    void baseVaziaAplicaTodasNaOrdem() {
        // banco próprio: o outro teste deixa o primeiro em V17, e a V17 procura o CHECK pelo catálogo
        try (var vazio = new PostgreSQLContainer<>("postgres:16-alpine")) {
            vazio.start();
            var resultado = Flyway.configure()
                    .dataSource(vazio.getJdbcUrl(), vazio.getUsername(), vazio.getPassword())
                    .locations("classpath:db/migration")
                    .load()
                    .migrate();
            assertThat(resultado.success).isTrue();
            var banco = new JdbcTemplate(
                    new DriverManagerDataSource(vazio.getJdbcUrl(), vazio.getUsername(), vazio.getPassword()));
            var versoes = banco.queryForList(
                    "select version::int from flyway_schema_history where success and version is not null"
                            + " order by installed_rank",
                    Integer.class);
            assertThat(versoes.subList(0, 16))
                    .containsExactly(1, 2, 3, 4, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17); // não há V5
            assertThat(banco.queryForObject(
                            "select count(*) from information_schema.tables where table_name in"
                                    + " ('demonstracao_financeira','alerta_documento','conciliacao_par')",
                            Long.class))
                    .isEqualTo(3);
        }
    }
}
