package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Ensaio isolado do caminho de atualização da instalação AWS documentada (V20 a V36). */
@Testcontainers
class UpgradeAwsV20IT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("origem");

    @Test
    void dumpDaV20RestauraEAtualizaSemPerderDadosAntigos() throws Exception {
        var origem = banco(POSTGRES.getJdbcUrl());
        flyway(POSTGRES.getJdbcUrl(), "20").migrate();
        origem.execute(
                """
                insert into fundo (cnpj,nome,categoria,ticker,fonte_url,data_referencia)
                values ('42479593000160','Fundo sintético','FII','RURA11','https://example.invalid/fundo','2025-03-31');
                insert into informe_mensal_fii
                    (cnpj_classe,competencia,versao,data_entrega,nome_informado,patrimonio_liquido,
                    valor_patrimonial_cota,numero_cotistas,cotas_emitidas,fonte_url,arquivos_csv,arquivo_sha256,coletado_em)
                values ('42479593000160','2025-03-01',1,'2025-04-10','Fundo sintético',10000,10,10,1000,
                    'https://example.invalid/mensal','mensal.csv',repeat('a',64),'2025-04-11T00:00:00Z');
                insert into informe_trimestral_fii
                    (cnpj_classe,data_referencia,versao,data_entrega,nome_informado,posicoes,valor_total,
                    conteudo_sha256,fonte_url,arquivos_csv,arquivo_sha256,coletado_em)
                values ('42479593000160','2025-03-31',1,'2025-04-10','Fundo sintético',1,61161.420000003,
                    repeat('b',64),'https://example.invalid/trimestral','trimestral.csv',repeat('c',64),'2025-04-11T00:00:00Z');
                insert into ativo_trimestral_fii
                    (cnpj_classe,data_referencia,versao,ordem,tipo,quantidade,valor)
                values ('42479593000160','2025-03-31',1,1,'CRA',123.12345678,61161.420000003);
                insert into documento_fundosnet
                    (id,cnpj_fundo,categoria,tipo,competencia,data_entrega,versao,status,fonte_url,arquivo_sha256,
                    tamanho_bytes,formato,coletado_em,arquivo)
                values (1,'42479593000160','Sintético','Relatório Gerencial','2025-03-01','2025-04-10T00:00:00Z',1,
                    'AC','https://example.invalid/documento',
                    'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad',3,'PDF','2025-04-11T00:00:00Z',
                    decode('616263','hex'));
                insert into devedor_importacao (arquivo,arquivo_sha256,importado_em)
                values ('sintetico.json',repeat('d',64),'2025-04-11T00:00:00Z');
                insert into devedor (chave,nome,tipo,competencia,busca_fundosnet,importacao_id,atualizado_em)
                values ('sintetico','Devedor sintético','PJ','2025-03-01','não pesquisado',1,'2025-04-11T00:00:00Z');
                """);
        var antes = capturar(origem);
        var usuario = POSTGRES.getUsername();
        comando("pg_dump", "-U", usuario, "-Fc", "-f", "/tmp/pre-v21.dump", "origem");
        comando("createdb", "-U", usuario, "restaurado");
        comando("pg_restore", "-U", usuario, "--exit-on-error", "-d", "restaurado", "/tmp/pre-v21.dump");

        String urlRestaurado = POSTGRES.getJdbcUrl().replace("/origem", "/restaurado");
        var restaurado = banco(urlRestaurado);
        assertThat(versao(restaurado)).isEqualTo(20);
        assertThat(capturar(restaurado)).isEqualTo(antes);

        var atualizacao = flyway(urlRestaurado, "36");
        assertThat(atualizacao.migrate().migrationsExecuted).isEqualTo(16);
        atualizacao.validate();
        assertThat(versao(restaurado)).isEqualTo(36);
        assertThat(capturar(restaurado)).isEqualTo(antes);
        assertThat(restaurado.queryForObject(
                        "select count(*) from ativo_trimestral_fii where codigo_titulo is not null or registro_csv is not null",
                        Long.class))
                .isZero();
        assertThat(restaurado.queryForObject("select count(*) from reparo_precisao_fii", Long.class))
                .isZero();
        assertThat(restaurado.queryForObject("select count(*) from radar_fonte_observacao", Long.class))
                .isZero();
        assertThat(atualizacao.migrate().migrationsExecuted).isZero();

        // A origem e o backup anterior à migração continuam utilizáveis.
        assertThat(versao(origem)).isEqualTo(20);
        assertThat(capturar(origem)).isEqualTo(antes);
        comando("createdb", "-U", usuario, "rollback");
        comando("pg_restore", "-U", usuario, "--exit-on-error", "-d", "rollback", "/tmp/pre-v21.dump");
        var rollback = banco(POSTGRES.getJdbcUrl().replace("/origem", "/rollback"));
        assertThat(versao(rollback)).isEqualTo(20);
        assertThat(capturar(rollback)).isEqualTo(antes);
    }

    private static void comando(String... argumentos) throws Exception {
        var resultado = POSTGRES.execInContainer(argumentos);
        assertThat(resultado.getExitCode()).as("%s", resultado.getStderr()).isZero();
    }

    private static JdbcTemplate banco(String url) {
        return new JdbcTemplate(new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    private static Flyway flyway(String url, String alvo) {
        return Flyway.configure()
                .dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword())
                .target(alvo)
                .load();
    }

    private static Integer versao(JdbcTemplate banco) {
        return banco.queryForObject("select max(version::int) from flyway_schema_history where success", Integer.class);
    }

    private static Map<String, List<String>> capturar(JdbcTemplate banco) {
        var linhas = new TreeMap<String, List<String>>();
        for (var tabela : List.of(
                "fundo",
                "informe_mensal_fii",
                "informe_trimestral_fii",
                "ativo_trimestral_fii",
                "documento_fundosnet",
                "devedor_importacao",
                "devedor")) {
            // V21 adiciona dois campos de origem: não fazem parte do contrato antigo.
            var projecao = tabela.equals("ativo_trimestral_fii")
                    ? "to_jsonb(t) - 'codigo_titulo' - 'registro_csv'"
                    : "to_jsonb(t)";
            linhas.put(
                    tabela,
                    banco.queryForList(
                            "select (" + projecao + ")::text from " + tabela + " t order by 1", String.class));
        }
        return linhas;
    }
}
