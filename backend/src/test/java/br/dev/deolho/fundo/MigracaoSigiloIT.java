package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;

class MigracaoSigiloIT {
    @Test
    void bancoNovoEAtualizacaoDaV11PreservamCompanhiasEBloqueiamDerivadosAntigos() throws SQLException {
        // Aceita PostgreSQL descartável local quando Docker não estiver disponível.
        var url = System.getenv("TESTE_MIGRACAO_JDBC_URL");
        if (url != null) {
            conferir(url, System.getenv("TESTE_MIGRACAO_USUARIO"), System.getenv("TESTE_MIGRACAO_SENHA"));
        } else {
            try (var postgres = new PostgreSQLContainer<>("postgres:16-alpine")) {
                postgres.start();
                conferir(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
            }
        }
    }

    private static void conferir(String url, String usuario, String senha) throws SQLException {
        var prefixo = "teste_sigilo_" + UUID.randomUUID().toString().replace("-", "");
        var novo = prefixo + "_novo";
        var existente = prefixo + "_v11";
        try (var conexao = DriverManager.getConnection(url, usuario, senha);
                var sql = conexao.createStatement()) {
            Flyway.configure()
                    .dataSource(url, usuario, senha)
                    .schemas(novo)
                    .load()
                    .migrate();
            Flyway.configure()
                    .dataSource(url, usuario, senha)
                    .schemas(existente)
                    .target("11")
                    .load()
                    .migrate();
            sql.execute("set search_path to " + existente);
            sql.execute(
                    """
                insert into companhia (cnpj, codigo_cvm, denominacao_social, situacao, categoria_registro,
                    tipo_mercado, no_universo, fonte_url, arquivo_csv, numero_linha, arquivo_sha256, coletado_em)
                values ('11111111000111', '1', 'Companhia teste', 'ATIVO', 'Categoria A', 'BOLSA', true,
                    'https://example.invalid/cadastro', 'cad.csv', 2, repeat('a', 64), now())
                """);
            sql.execute(
                    """
                insert into rastreabilidade_trimestral (cnpj_fundo, competencia, situacao, pl_cda,
                    valor_conciliado, valor_credito, valor_cotas, pares, linhas_relatorio, perfil, calculado_em)
                values ('11111111000111', '2026-09-01', 'MEDIDA', 100, 0, 0, 0, 0, 0, 'teste', now())
                """);
            Flyway.configure()
                    .dataSource(url, usuario, senha)
                    .schemas(existente)
                    .load()
                    .migrate();
            for (var esquema : new String[] {novo, existente}) {
                sql.execute("set search_path to " + esquema);
                try (var m = sql.executeQuery(
                        """
                    select version, script from flyway_schema_history
                    where version in ('11', '12') and success order by installed_rank
                    """)) {
                    assertThat(m.next()).isTrue();
                    assertThat(m.getString("script")).isEqualTo("V11__companhias_camada_larga.sql");
                    assertThat(m.next()).isTrue();
                    assertThat(m.getString("script")).isEqualTo("V12__publicacao_segura_conciliacao.sql");
                    assertThat(m.next()).isFalse();
                }
                for (var tabela :
                        new String[] {"conciliacao_versao", "rastreabilidade_trimestral", "lookthrough_devedor_versao"
                        }) {
                    sql.executeQuery("select apto_publicacao from " + tabela).close();
                }
                sql.executeQuery("select cnpj from dfp_numero").close();
            }
            try (var r = sql.executeQuery("select denominacao_social from companhia")) {
                assertThat(r.next()).isTrue();
                assertThat(r.getString(1)).isEqualTo("Companhia teste");
            }
            try (var r = sql.executeQuery("select apto_publicacao from rastreabilidade_trimestral")) {
                assertThat(r.next()).isTrue();
                assertThat(r.getBoolean(1)).isFalse();
            }
            sql.execute("drop schema " + novo + " cascade");
            sql.execute("drop schema " + existente + " cascade");
        }
    }
}
