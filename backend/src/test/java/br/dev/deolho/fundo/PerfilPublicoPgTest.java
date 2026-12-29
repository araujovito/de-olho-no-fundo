package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Verifica privilégios efetivos em PostgreSQL descartável, sem credenciais de produção. */
class PerfilPublicoPgTest {
    @Test
    void roleDeLeituraNaoViraPapelDeMigracaoOuImportacao() {
        String url = System.getenv("FUNDO_PG_TEST_URL");
        assumeTrue(
                url != null && url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste"),
                "Use exclusivamente o banco carteira_teste descartável via FUNDO_PG_TEST_URL");
        var admin = new JdbcTemplate(new DriverManagerDataSource(url, "testador", ""));
        String id = UUID.randomUUID().toString().replace("-", "");
        String papel = "leitor_" + id;
        String grupo = "grupo_" + id;
        String schema = "teste_" + id;
        var leitor = new JdbcTemplate(new DriverManagerDataSource(url, papel, ""));

        admin.execute("create role " + papel + " login noinherit");
        try {
            admin.execute("create role " + grupo + " nologin");
            admin.execute("create schema " + schema);
            admin.execute("create table " + schema + ".dados (id integer, valor numeric)");
            admin.execute("create sequence " + schema + ".seq");
            admin.execute("insert into " + schema + ".dados values (1, 42.50)");
            admin.execute("grant usage on schema " + schema + " to " + papel);
            admin.execute("grant select on " + schema + ".dados to " + papel);
            PerfilPublico.conferirPapel(leitor);
            assertThat(leitor.queryForObject("select id from " + schema + ".dados", Integer.class))
                    .isEqualTo(1);
            assertThatThrownBy(() -> leitor.update("update " + schema + ".dados set valor=0"))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> leitor.update("insert into " + schema + ".dados values (2, 0)"))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> leitor.update("delete from " + schema + ".dados"))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> leitor.execute("create table " + schema + ".invasao(id integer)"))
                    .isInstanceOf(DataAccessException.class);

            // Grants de coluna (mesmo sem UPDATE na tabela inteira), sequência e SET ROLE também são recusados.
            admin.execute("grant update(valor) on " + schema + ".dados to " + papel);
            recusa(leitor);
            admin.execute("revoke update(valor) on " + schema + ".dados from " + papel);
            admin.execute("grant usage on sequence " + schema + ".seq to " + papel);
            recusa(leitor);
            admin.execute("revoke usage on sequence " + schema + ".seq from " + papel);
            admin.execute("grant " + grupo + " to " + papel);
            recusa(leitor);
            admin.execute("revoke " + grupo + " from " + papel);
            admin.execute("grant create on schema " + schema + " to " + papel);
            recusa(leitor);
            admin.execute("revoke create on schema " + schema + " from " + papel);
            PerfilPublico.conferirPapel(leitor);
            recusa(admin);
        } finally {
            // Identificadores aleatórios e banco descartável explicitamente limitado acima.
            admin.execute("drop schema if exists " + schema + " cascade");
            admin.execute("drop owned by " + papel);
            admin.execute("drop role if exists " + papel);
            admin.execute("drop role if exists " + grupo);
        }
    }

    private static void recusa(JdbcTemplate jdbc) {
        assertThatThrownBy(() -> PerfilPublico.conferirPapel(jdbc))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("papel dedicado");
    }
}
