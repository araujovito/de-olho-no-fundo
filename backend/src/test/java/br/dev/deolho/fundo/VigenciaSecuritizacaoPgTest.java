package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

class VigenciaSecuritizacaoPgTest {
    private static final LocalDate JUN = LocalDate.of(2026, 6, 1), SET = LocalDate.of(2026, 9, 1);
    private static final InformeCriCvm.Tipo CRI = InformeCriCvm.Tipo.CRI, CRA = InformeCriCvm.Tipo.CRA;

    @Test
    void cliRegistraRecorteIgualConflitoPendenteEIsolaMesETipo(@TempDir Path dir) throws Exception {
        var url = System.getenv("FUNDO_PG_TEST_URL");
        var fontes = System.getenv("FUNDO_FIXTURE_SECURIT_DIR");
        assumeTrue(url != null && fontes != null, "PG local e fontes oficiais opcionais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var admin = new JdbcTemplate(new DriverManagerDataSource(url, "testador", ""));
        var schema = "securit_vigencia_" + Long.toUnsignedString(System.nanoTime());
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
            var tm = new DataSourceTransactionManager(ds);
            var pf = new ProxyFactory(new InformesCriGuardados(banco));
            pf.setProxyTargetClass(true);
            pf.addAdvice(new TransactionInterceptor(tm, new AnnotationTransactionAttributeSource()));
            var gravador = (InformesCriGuardados) pf.getProxy();
            var cliCri = new ImportarRadarCri(gravador);
            var cliCra = new ImportarRadarCra(gravador);
            var zipCri = Files.readAllBytes(Path.of(fontes, "inf_mensal_cri_2026.zip"));
            var zipCra = Files.readAllBytes(Path.of(fontes, "inf_mensal_cra_2026.zip"));
            var localCri = dir.resolve("inf_mensal_cri_2026.zip");
            var localCra = dir.resolve("inf_mensal_cra_2026.zip");
            Files.write(localCri, zipCri);
            Files.write(localCra, zipCra);
            cliCri.run(args(CRI, SET, dir));
            cliCri.run(args(CRI, JUN, dir));
            cliCra.run(args(CRA, SET, dir));
            cliCri.run(args(CRI, SET, dir));
            assertThat(banco.queryForObject("select count(*) from radar_fonte_observacao", Integer.class))
                    .isZero();
            assertEstado(banco, CRI, SET, "VIGENTE");
            assertEstado(banco, CRA, SET, "VIGENTE");
            // Alteração sintética do outro mês + recompressão não é alteração de setembro.
            Files.write(localCri, alterar(zipCri, CRI, JUN));
            assertThatThrownBy(() -> cliCri.run(args(CRI, SET, dir))).hasMessageContaining("outro ZIP");
            assertEstado(banco, CRI, SET, "VIGENTE");
            assertThat(banco.queryForObject("select estado from radar_fonte_observacao where tipo='CRI'", String.class))
                    .isEqualTo("RECORTE_IDENTICO");
            // Diferença do mesmo mês, dentro de transação externa que sofre rollback.
            byte[] diferente = alterar(zipCri, CRI, SET);
            Files.write(localCri, diferente);
            var lote = new InformeCriCvm().ler(CRI, diferente, SET, Instant.now());
            var tx = new TransactionTemplate(tm);
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> gravador.gravar(lote)))
                    .hasMessageContaining("outro ZIP");
            assertEstado(banco, CRI, SET, "FONTE_DIVERGENTE");
            assertEstado(banco, CRI, JUN, "VIGENTE");
            assertEstado(banco, CRA, SET, "VIGENTE");
            Files.write(localCri, zipCri);
            cliCri.run(args(CRI, SET, dir));
            assertEstado(banco, CRI, SET, "FONTE_DIVERGENTE");
            assertThat(banco.queryForObject(
                            "select arquivo_sha256 from radar_cri_lote where competencia=?", String.class, SET))
                    .isEqualTo(CsvCvm.sha256(zipCri));
            // ZIP efetivamente lido e inválido: pendente apenas para CRA/mês aceito, sem inventar retificação.
            Files.write(localCra, new byte[] {1, 2, 3});
            assertThatThrownBy(() -> cliCra.run(args(CRA, SET, dir))).isInstanceOf(IOException.class);
            assertEstado(banco, CRA, SET, "FONTE_PENDENTE");
            assertEstado(banco, CRI, SET, "FONTE_DIVERGENTE");
            Files.write(localCra, zipCra);
            cliCra.run(args(CRA, SET, dir));
            assertEstado(banco, CRA, SET, "FONTE_PENDENTE");
            // Corrida em novo mês: um dos dois ZIPs ganha, o outro observa a diferença sem reescrever.
            var ago = LocalDate.of(2026, 8, 1);
            var candidatos = List.of(
                    new InformeCriCvm().ler(CRI, zipCri, ago, Instant.now()),
                    new InformeCriCvm().ler(CRI, alterar(zipCri, CRI, JUN), ago, Instant.now()));
            var executor = Executors.newFixedThreadPool(2);
            var partida = new CountDownLatch(1);
            try {
                var futuros = candidatos.stream()
                        .map(l -> executor.submit(() -> {
                            partida.await();
                            try {
                                return gravador.gravar(l) ? "NOVA" : "REPLAY";
                            } catch (IllegalStateException e) {
                                if (!e.getMessage().contains("outro ZIP")) throw e;
                                return "RECUSADA";
                            }
                        }))
                        .toList();
                partida.countDown();
                assertThat(List.of(
                                futuros.get(0).get(40, TimeUnit.SECONDS),
                                futuros.get(1).get(40, TimeUnit.SECONDS)))
                        .containsExactlyInAnyOrder("NOVA", "RECUSADA");
            } finally {
                executor.shutdownNow();
            }
            assertEstado(banco, CRI, ago, "VIGENTE");
            assertThat(banco.queryForObject(
                            "select estado from radar_fonte_observacao where tipo='CRI' and competencia=?",
                            String.class,
                            ago))
                    .isEqualTo("RECORTE_IDENTICO");
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    @Test
    void revisaoExplicitaArquivaSubstituiRecusaReplayPreservaObservacoesNovas(@TempDir Path dir) throws Exception {
        var url = System.getenv("FUNDO_PG_TEST_URL");
        var fontes = System.getenv("FUNDO_FIXTURE_SECURIT_DIR");
        assumeTrue(url != null && fontes != null, "PG local e fontes oficiais opcionais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var admin = new JdbcTemplate(new DriverManagerDataSource(url, "testador", ""));
        var schema = "radar_revisao_" + Long.toUnsignedString(System.nanoTime());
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
            var tm = new DataSourceTransactionManager(ds);
            var gravador = proxy(new InformesCriGuardados(banco), tm, InformesCriGuardados.class);
            var revisao = proxy(new RevisaoFonteSecuritizacao(banco, gravador), tm, RevisaoFonteSecuritizacao.class);
            var antigo = Files.readAllBytes(Path.of(fontes, "inf_mensal_cri_2026.zip"));
            var novo = alterar(antigo, CRI, SET);
            var shaAntigo = CsvCvm.sha256(antigo);
            var shaNovo = CsvCvm.sha256(novo);
            var arquivo = dir.resolve("inf_mensal_cri_2026.zip");
            Files.write(arquivo, antigo);
            var importar = new ImportarRadarCri(gravador);
            importar.run(args(CRI, SET, dir));
            importar.run(args(CRI, JUN, dir));
            var cra = Files.readAllBytes(Path.of(fontes, "inf_mensal_cra_2026.zip"));
            Files.write(dir.resolve("inf_mensal_cra_2026.zip"), cra);
            new ImportarRadarCra(gravador).run(args(CRA, SET, dir));
            var recorteAntigo = banco.queryForObject(
                    "select sha_recorte from radar_cri_lote where competencia=?", String.class, SET);
            var classesAntigas =
                    banco.queryForObject("select classes from radar_cri_lote where competencia=?", Integer.class, SET);
            var emissoesAntigas =
                    banco.queryForObject("select emissoes from radar_cri_lote where competencia=?", Integer.class, SET);
            Files.write(arquivo, novo);
            assertThatThrownBy(() -> importar.run(args(CRI, SET, dir))).hasMessageContaining("outro ZIP");
            long obs = revisao.ultima(CRI, SET).id();
            assertEstado(banco, CRI, SET, "FONTE_DIVERGENTE");
            var fonte = new java.util.concurrent.atomic.AtomicReference<>(novo);
            var downloads = new java.util.concurrent.atomic.AtomicInteger();
            var cli = new OperarRevisaoSecuritizacao(revisao, origem -> {
                assertThat(origem).isEqualTo(CRI.fonte(2026));
                downloads.incrementAndGet();
                return fonte.get();
            });
            cli.run(new DefaultApplicationArguments(
                    "--radar-revisao.acao=situacao",
                    "--radar-revisao.tipo=CRI",
                    "--radar-revisao.competencia=2026-09"));
            assertThat(downloads.get()).isZero();
            assertThatThrownBy(() -> cli.run(revisaoArgs("substituir", obs + 1, shaAntigo, shaNovo)))
                    .hasMessageContaining("Observação mudou");
            fonte.set(antigo);
            assertThatThrownBy(() -> cli.run(revisaoArgs("substituir", obs, shaAntigo, shaNovo)))
                    .hasMessageContaining("Bytes oficiais diferem");
            assertThat(banco.queryForObject("select count(*) from radar_fonte_revisao", Integer.class))
                    .isZero();
            fonte.set(novo);
            var tx = new TransactionTemplate(tm);
            assertThatThrownBy(() -> tx.executeWithoutResult(st -> {
                        try {
                            cli.run(revisaoArgs("substituir", obs, shaAntigo, shaNovo));
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                        throw new IllegalStateException("rollback proposital após substituição");
                    }))
                    .hasMessage("rollback proposital após substituição");
            assertEstado(banco, CRI, SET, "FONTE_DIVERGENTE");
            assertThat(banco.queryForObject("select count(*) from radar_fonte_revisao", Integer.class))
                    .isZero();
            assertThat(banco.queryForObject("select count(*) from radar_fonte_zip_revisado", Integer.class))
                    .isZero();
            assertThat(banco.queryForObject(
                            "select arquivo_sha256 from radar_cri_lote where competencia=?", String.class, SET))
                    .isEqualTo(shaAntigo);
            cli.run(revisaoArgs("substituir", obs, shaAntigo, shaNovo));
            assertEstado(banco, CRI, SET, "VIGENTE");
            assertEstado(banco, CRI, JUN, "VIGENTE");
            assertEstado(banco, CRA, SET, "VIGENTE");
            assertThat(banco.queryForObject(
                            "select arquivo_sha256 from radar_cri_lote where competencia=?", String.class, SET))
                    .isEqualTo(shaNovo);
            assertThat(banco.queryForObject(
                            "select sha_recorte from radar_cri_lote where competencia=?", String.class, SET))
                    .isEqualTo(RecorteSecuritizacao.hash(new InformeCriCvm().ler(CRI, novo, SET, Instant.now())));
            assertThat(banco.queryForObject(
                            "select lote_anterior->'lote'->>'arquivo_sha256' from radar_fonte_revisao", String.class))
                    .isEqualTo(shaAntigo);
            assertThat(banco.queryForObject("select recorte_anterior from radar_fonte_revisao", String.class))
                    .isEqualTo(recorteAntigo);
            assertThat(banco.queryForObject(
                            "select jsonb_array_length(lote_anterior->'classes') from radar_fonte_revisao",
                            Integer.class))
                    .isEqualTo(classesAntigas);
            assertThat(banco.queryForObject(
                            "select jsonb_array_length(lote_anterior->'emissoes') from radar_fonte_revisao",
                            Integer.class))
                    .isEqualTo(emissoesAntigas);
            assertThat(banco.queryForObject(
                            "select arquivo from radar_fonte_zip_revisado where sha256=?", byte[].class, shaNovo))
                    .isEqualTo(novo);
            assertThatThrownBy(() -> banco.update("delete from radar_fonte_revisao"))
                    .hasMessageContaining("imutável");
            importar.run(args(CRI, SET, dir));
            assertEstado(banco, CRI, SET, "VIGENTE");
            // Replay histórico não pode restaurar uma versão anterior nem suas provas.
            Files.write(arquivo, antigo);
            assertThatThrownBy(() -> importar.run(args(CRI, SET, dir))).hasMessageContaining("outro ZIP");
            assertEstado(banco, CRI, SET, "FONTE_DIVERGENTE");
            long obsReplay = revisao.ultima(CRI, SET).id();
            fonte.set(antigo);
            assertThatThrownBy(() -> cli.run(revisaoArgs("substituir", obsReplay, shaNovo, shaAntigo)))
                    .hasMessageContaining("SHA já substituído");
            fonte.set(novo);
            Files.write(arquivo, novo);
            importar.run(args(CRI, SET, dir));
            assertEstado(banco, CRI, SET, "FONTE_DIVERGENTE");
            // Trocar apenas ordinal deixa o hash semântico igual mas invalida a prova.
            var reg = banco.queryForObject(
                    "select min(registro_classe) from radar_cri_classe where competencia=?", Integer.class, SET);
            var alterado = banco.queryForObject(
                    "select max(registro_classe)+1 from radar_cri_classe where competencia=?", Integer.class, SET);
            banco.update(
                    "update radar_cri_classe set registro_classe=? where competencia=? and registro_classe=?",
                    alterado,
                    SET,
                    reg);
            assertThatThrownBy(() -> cli.run(revisaoArgs("revalidar", obsReplay, shaNovo, shaNovo)))
                    .hasMessageContaining("ordinais");
            banco.update(
                    "update radar_cri_classe set registro_classe=? where competencia=? and registro_classe=?",
                    reg,
                    SET,
                    alterado);
            cli.run(revisaoArgs("revalidar", obsReplay, shaNovo, shaNovo));
            assertEstado(banco, CRI, SET, "VIGENTE");
            assertThat(banco.queryForObject("select count(*) from radar_fonte_observacao", Integer.class))
                    .isEqualTo(2);
            assertThat(banco.queryForObject("select count(*) from radar_fonte_revisao", Integer.class))
                    .isEqualTo(2);
            assertThat(banco.queryForObject("select count(*) from radar_fonte_zip_revisado", Integer.class))
                    .isOne();
            // Uma observação posterior à revisão volta a suspender, inclusive com mesmo arquivo antigo.
            VigenciaSecuritizacao.observarFalha(banco, CRI, SET, CRI.fonte(2026), "aa".repeat(32), Instant.now());
            assertEstado(banco, CRI, SET, "FONTE_PENDENTE");
            assertThatThrownBy(() -> cli.run(revisaoArgs("revalidar", obsReplay, shaNovo, shaNovo)))
                    .hasMessageContaining("Observação mudou");
            assertEstado(banco, CRI, SET, "FONTE_PENDENTE");
            assertThat(banco.queryForObject("select count(*) from radar_fonte_revisao", Integer.class))
                    .isEqualTo(2);
            long obsPendente = revisao.ultima(CRI, SET).id();
            // Um observador que chega com revisão em andamento só lê o lote após commit,
            // e sua observação recebe ID posterior ao limite da revisão.
            var executor = Executors.newSingleThreadExecutor();
            var futuro = new java.util.concurrent.atomic.AtomicReference<Future<?>>();
            try {
                tx.executeWithoutResult(st -> {
                    try {
                        cli.run(revisaoArgs("revalidar", obsPendente, shaNovo, shaNovo));
                        var iniciado = new CountDownLatch(1);
                        futuro.set(executor.submit(() -> {
                            iniciado.countDown();
                            VigenciaSecuritizacao.observarFalha(
                                    banco, CRI, SET, CRI.fonte(2026), "bb".repeat(32), Instant.now());
                        }));
                        assertThat(iniciado.await(10, TimeUnit.SECONDS)).isTrue();
                        assertThatThrownBy(() -> futuro.get().get(250, TimeUnit.MILLISECONDS))
                                .isInstanceOf(TimeoutException.class);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                });
                futuro.get().get(15, TimeUnit.SECONDS);
            } finally {
                executor.shutdownNow();
            }
            assertEstado(banco, CRI, SET, "FONTE_PENDENTE");
            assertThat(revisao.ultima(CRI, SET).id()).isGreaterThan(obsPendente);
            assertThat(revisao.ultima(CRI, SET).anterior()).isEqualTo(shaNovo);
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    private static DefaultApplicationArguments revisaoArgs(String acao, long id, String anterior, String novo) {
        return new DefaultApplicationArguments(
                "--radar-revisao.acao=" + acao,
                "--radar-revisao.tipo=CRI",
                "--radar-revisao.competencia=2026-09",
                "--radar-revisao.observacao-id=" + id,
                "--radar-revisao.sha256-anterior=" + anterior,
                "--radar-revisao.sha256-novo=" + novo,
                "--radar-revisao.parecer=Revisão de fixture isolada; sem alcance público.");
    }

    static <T> T proxy(T alvo, DataSourceTransactionManager tm, Class<T> tipo) {
        var pf = new ProxyFactory(alvo);
        pf.setProxyTargetClass(true);
        pf.addAdvice(new TransactionInterceptor(tm, new AnnotationTransactionAttributeSource()));
        return tipo.cast(pf.getProxy());
    }

    private static void assertEstado(JdbcTemplate banco, InformeCriCvm.Tipo tipo, LocalDate mes, String esperado) {
        assertThat(VigenciaSecuritizacao.situacao(banco, tipo, mes).name()).isEqualTo(esperado);
    }

    private static DefaultApplicationArguments args(InformeCriCvm.Tipo tipo, LocalDate mes, Path dir) {
        return new DefaultApplicationArguments(
                "--radar-" + tipo.sigla + ".competencia=" + YearMonth.from(mes),
                "--radar-" + tipo.sigla + ".dir=" + dir);
    }

    static byte[] alterar(byte[] zip, InformeCriCvm.Tipo tipo, LocalDate mes) throws IOException {
        var out = new ByteArrayOutputStream();
        int modificadas = 0;
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip));
                var novo = new ZipOutputStream(out)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] dados = in.readAllBytes();
                if (e.getName().equals(tipo.arquivo("classe", mes.getYear()))) {
                    var linhas = new String(dados, StandardCharsets.ISO_8859_1).split("\\r?\\n", -1);
                    var h = List.of(linhas[0].split(";", -1));
                    int data = h.indexOf("Data_Referencia"), situacao = h.indexOf("Situacao");
                    for (int i = 1; i < linhas.length; i++) {
                        var c = linhas[i].split(";", -1);
                        if (c.length == h.size() && c[data].equals(mes.toString())) {
                            c[situacao] = "SINTETICO_TESTE";
                            linhas[i] = String.join(";", c);
                            modificadas++;
                        }
                    }
                    dados = String.join("\n", linhas).getBytes(StandardCharsets.ISO_8859_1);
                }
                novo.putNextEntry(new ZipEntry(e.getName()));
                novo.write(dados);
                novo.closeEntry();
            }
        }
        if (modificadas == 0) throw new IllegalStateException("Nenhuma linha sintética");
        return out.toByteArray();
    }
}
