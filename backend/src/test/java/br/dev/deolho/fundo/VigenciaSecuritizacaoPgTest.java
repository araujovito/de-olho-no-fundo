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

    private static void assertEstado(JdbcTemplate banco, InformeCriCvm.Tipo tipo, LocalDate mes, String esperado) {
        assertThat(VigenciaSecuritizacao.situacao(banco, tipo, mes).name()).isEqualTo(esperado);
    }

    private static DefaultApplicationArguments args(InformeCriCvm.Tipo tipo, LocalDate mes, Path dir) {
        return new DefaultApplicationArguments(
                "--radar-" + tipo.sigla + ".competencia=" + YearMonth.from(mes),
                "--radar-" + tipo.sigla + ".dir=" + dir);
    }

    private static byte[] alterar(byte[] zip, InformeCriCvm.Tipo tipo, LocalDate mes) throws IOException {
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
