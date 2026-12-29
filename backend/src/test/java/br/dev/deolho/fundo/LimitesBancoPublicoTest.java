package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.SQLTransientConnectionException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;

class LimitesBancoPublicoTest {
    @Test
    void defaultsDoPerfilVinculamAsPropriedadesDeHikariEJdbc() throws Exception {
        var ambiente = ambientePublico();
        var binder = Binder.get(ambiente);
        var config = configurarPool(binder);
        assertThat(config.getMaximumPoolSize()).isEqualTo(10);
        assertThat(config.getMinimumIdle()).isEqualTo(2);
        assertThat(config.getConnectionTimeout()).isEqualTo(3000);
        assertThat(config.getValidationTimeout()).isEqualTo(1000);
        assertThat(config.isReadOnly()).isTrue();
        assertThat(config.getDataSourceProperties())
                .containsEntry("options", "-c statement_timeout=5000")
                .containsEntry("connectTimeout", "3")
                .containsEntry("socketTimeout", "10")
                .containsEntry("cancelSignalTimeout", "2");
        assertThat(binder.bind("spring.jdbc.template.query-timeout", Duration.class)
                        .get())
                .isEqualTo(Duration.ofSeconds(5));
        assertThat(binder.bind("spring.transaction.default-timeout", Duration.class)
                        .get())
                .isEqualTo(Duration.ofSeconds(10));
    }

    @Test
    void pgDescartavelCancelaComandoEsgotaPoolERecupera() throws Exception {
        String url = System.getenv("FUNDO_PG_TEST_URL");
        assumeTrue(
                url != null && url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste"),
                "Use exclusivamente o banco carteira_teste descartável via FUNDO_PG_TEST_URL");

        var config = configurarPool(Binder.get(ambientePublico()
                .withProperty("PUBLICO_POOL_MAX", "1")
                .withProperty("PUBLICO_POOL_MIN", "0")
                .withProperty("PUBLICO_POOL_ESPERA_MS", "500")
                .withProperty("PUBLICO_POOL_VALIDACAO_MS", "250")
                .withProperty("PUBLICO_PG_STATEMENT_MS", "100")));
        config.setJdbcUrl(url);
        config.setUsername("testador");
        config.setPassword("");
        try (var pool = new HikariDataSource(config)) {
            var jdbc = new JdbcTemplate(pool);
            assertThat(jdbc.queryForObject("show statement_timeout", String.class))
                    .isEqualTo("100ms");
            assertThatThrownBy(() -> jdbc.queryForList("select pg_sleep(1)")).isInstanceOf(QueryTimeoutException.class);
            assertThat(jdbc.queryForObject("select 42", Integer.class)).isEqualTo(42);
            try (var ocupada = pool.getConnection()) {
                assertThatThrownBy(pool::getConnection).isInstanceOf(SQLTransientConnectionException.class);
            }
            assertThat(jdbc.queryForObject("select 43", Integer.class)).isEqualTo(43);
        }
    }

    private static MockEnvironment ambientePublico() throws Exception {
        var ambiente = new MockEnvironment();
        for (var source : new YamlPropertySourceLoader()
                .load("perfil-publico", new ClassPathResource("application-publico.yml"))) {
            ambiente.getPropertySources().addLast(source);
        }
        return ambiente;
    }

    private static HikariConfig configurarPool(Binder binder) {
        var config = new HikariConfig();
        binder.bind("spring.datasource.hikari", Bindable.ofInstance(config));
        return config;
    }
}
