package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.carteira.cda.LeitorCda;
import br.dev.deolho.fundo.carteira.cda.ProcessadorCda;
import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

class RestauracaoSigiloIT {
    @FunctionalInterface
    private interface CopiarBanco {
        void copiar(String esquema, String destino) throws Exception;
    }

    @Test
    void restauraV11EmOutroBancoEReprocessaSemLiberarVersaoAntiga() throws Exception {
        var local = System.getenv("TESTE_MIGRACAO_JDBC_URL");
        if (local == null) {
            try (var pg = new PostgreSQLContainer<>("postgres:16-alpine")) {
                pg.start();
                var arquivo = "/tmp/carteira-restore-teste.dump";
                verificar(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword(), (esquema, destino) -> {
                    var dump = pg.execInContainer(
                            "pg_dump",
                            "-U",
                            pg.getUsername(),
                            "-d",
                            pg.getDatabaseName(),
                            "-Fc",
                            "-n",
                            esquema,
                            "-f",
                            arquivo);
                    assertThat(dump.getExitCode()).as(dump.getStderr()).isZero();
                    var restore = pg.execInContainer(
                            "pg_restore", "-U", pg.getUsername(), "-d", destino, "--exit-on-error", arquivo);
                    assertThat(restore.getExitCode()).as(restore.getStderr()).isZero();
                });
            }
            return;
        }

        var uri = URI.create(local.substring("jdbc:".length()));
        assertThat(uri.getHost()).isEqualTo("127.0.0.1");
        assertThat(uri.getPath()).isEqualTo("/postgres");
        assertThat(uri.getQuery()).isNull();
        var usuario = System.getenv("TESTE_MIGRACAO_USUARIO");
        var senha = System.getenv("TESTE_MIGRACAO_SENHA");
        var bin = Path.of(System.getenv().getOrDefault("TESTE_POSTGRES_BIN", ""));
        var arquivo = Files.createTempFile("carteira-restore-teste", ".dump");
        try {
            verificar(local, usuario, senha, (esquema, destino) -> {
                rodar(
                        senha,
                        List.of(
                                bin.resolve("pg_dump").toString(),
                                "-h",
                                uri.getHost(),
                                "-p",
                                Integer.toString(uri.getPort()),
                                "-U",
                                usuario,
                                "-d",
                                "postgres",
                                "-Fc",
                                "-n",
                                esquema,
                                "-f",
                                arquivo.toString()));
                rodar(
                        senha,
                        List.of(
                                bin.resolve("pg_restore").toString(),
                                "-h",
                                uri.getHost(),
                                "-p",
                                Integer.toString(uri.getPort()),
                                "-U",
                                usuario,
                                "-d",
                                destino,
                                "--exit-on-error",
                                arquivo.toString()));
            });
        } finally {
            Files.deleteIfExists(arquivo);
        }
    }

    private static void rodar(String senha, List<String> args) throws Exception {
        var p = new ProcessBuilder(args).inheritIO();
        p.environment().put("PGPASSWORD", senha == null ? "" : senha);
        var processo = p.start();
        if (!processo.waitFor(30, TimeUnit.SECONDS)) {
            processo.destroyForcibly();
            throw new IllegalStateException("Comando do PostgreSQL excedeu o tempo de teste");
        }
        assertThat(processo.exitValue()).isZero();
    }

    private static void verificar(String url, String usuario, String senha, CopiarBanco copiar) throws Exception {
        var chave = "teste_sigilo_" + UUID.randomUUID().toString().replace("-", "");
        var restaurado = chave + "_restaurado";
        try (var origem = DriverManager.getConnection(url, usuario, senha);
                var sql = origem.createStatement()) {
            sql.execute("create database " + restaurado);
            try {
                Flyway.configure()
                        .dataSource(url, usuario, senha)
                        .schemas(chave)
                        .target("11")
                        .load()
                        .migrate();
                origem.setSchema(chave);
                prepararOrigem(origem);
                copiar.copiar(chave, restaurado);

                var destino = url.substring(0, url.lastIndexOf('/') + 1) + restaurado;
                Flyway.configure()
                        .dataSource(destino, usuario, senha)
                        .schemas(chave)
                        .load()
                        .migrate();
                try (var copia = DriverManager.getConnection(destino, usuario, senha)) {
                    copia.setSchema(chave);
                    conferirTotaisEReprocessar(copia);
                }
                assertThat(banco(origem)
                                .queryForObject(
                                        "select max(version) from flyway_schema_history "
                                                + "where version in ('11','12')",
                                        String.class))
                        .isEqualTo("11");
            } finally {
                sql.execute("drop database " + restaurado);
                sql.execute("drop schema if exists " + chave + " cascade");
            }
        }
    }

    private static JdbcTemplate banco(Connection c) {
        return new JdbcTemplate(new SingleConnectionDataSource(c, true));
    }

    private static void prepararOrigem(Connection c) throws Exception {
        var banco = banco(c);
        var arquivos = new ArquivosFundosNet(banco);
        var leitor = new LeitorCda();
        // Fixtures sintéticas já cobertas nos testes de API; sem coleta nem acesso externo.
        var fixture = new DevedoresApiIT();
        fixture.banco = banco;
        fixture.guardar(501, DevedoresApiIT.CDA, "XML", "2026-09", 1, "AC", DevedoresApiIT.cda());
        fixture.guardar(502, DevedoresApiIT.RG, "PDF", "2026-09", 1, "AC", DevedoresApiIT.relatorioSetembro());
        assertThat(new ProcessadorCda(leitor, banco)
                        .processar(arquivos.carregar(501))
                        .aceito())
                .isTrue();
        new RelatoriosGerenciaisImportados(banco, arquivos, new ExtratorRelatorioGerencial())
                .processar(502, DevedoresApiIT.AGORA);
        banco.update(
                """
            insert into conciliacao_versao(cnpj_fundo, competencia, versao, regra, tolerancia_so_valor_milhoes,
                tolerancia_cota_relativa, historico, documento_cda, documento_relatorio, patrimonio_liquido_cda,
                total_relatorio_milhoes, valor_conciliavel_milhoes, valor_conciliado_milhoes, fracao_conciliada,
                conteudo_sha256, importado_em)
            values (?, date '2026-09-01', 1, 'registro-sintetico-anterior', 0, 0, '[]', 501, 502, 100000000,
                100, 90, 90, 1, repeat('a',64), now())
            """,
                InformeCvm.CNPJ);
    }

    private static void conferirTotaisEReprocessar(Connection c) {
        var banco = banco(c);
        var arquivos = new ArquivosFundosNet(banco);
        var leitor = new LeitorCda();
        var relatorios = new RelatoriosGerenciaisImportados(banco, arquivos, new ExtratorRelatorioGerencial());
        var publica = new ConciliacaoServida(banco, new DocumentosDeOrigem(banco));
        var mes = YearMonth.of(2026, 9);
        assertThat(publica.conciliacao(InformeCvm.CNPJ, mes, 1)).isEmpty();
        var escritas = new ConciliacoesGravadas(banco, arquivos, leitor, relatorios)
                .conciliar(InformeCvm.CNPJ, DevedoresApiIT.AGORA);
        var nova = escritas.gravadas().getFirst();
        assertThat(nova.versao()).isEqualTo(2);
        assertThat(nova.plana().patrimonioLiquidoCda()).isEqualByComparingTo("100000000");
        assertThat(nova.plana().valorConciliadoMilhoes()).isEqualByComparingTo("90");
        assertThat(publica.conciliacao(InformeCvm.CNPJ, mes, 2)).isPresent();
        assertThat(publica.conciliacao(InformeCvm.CNPJ, mes, 1)).isEmpty();
    }
}
