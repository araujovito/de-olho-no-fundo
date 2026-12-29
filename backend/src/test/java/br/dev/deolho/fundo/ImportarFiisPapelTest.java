package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class ImportarFiisPapelTest {
    private static final Instant AGORA = Instant.parse("2026-12-28T09:00:00Z");
    private static final Clock RELOGIO = Clock.fixed(AGORA, ZoneOffset.UTC);
    private static final List<String> PILOTOS = List.of("KNCR11", "KNSC11", "MXRF11");

    @Test
    void propriedadeDesligadaPorPadrao() {
        var runner = new ApplicationContextRunner()
                .withBean(InformeFiiCvm.class, InformeFiiCvm::new)
                .withBean(InformesFiiPapel.class, () -> mock(InformesFiiPapel.class))
                .withUserConfiguration(ImportarFiisPapel.class);
        runner.run(context -> assertThat(context).doesNotHaveBean(ImportarFiisPapel.class));
        runner.withPropertyValues("fundo.importar-fiis-papel=false")
                .run(context -> assertThat(context).doesNotHaveBean(ImportarFiisPapel.class));
        runner.withPropertyValues("fundo.importar-fiis-papel=true")
                .run(context -> assertThat(context).hasSingleBean(ImportarFiisPapel.class));
    }

    @Test
    void pedidoInvalidoNaoChamaFonteNemBanco() {
        var fonte = mock(ImportarFiisPapel.Fonte.class);
        var banco = mock(InformesFiiPapel.class);
        var runner = new ImportarFiisPapel(new InformeFiiCvm(), banco, fonte, RELOGIO);
        for (String[] args : List.of(
                new String[] {},
                new String[] {"--fiis-papel.competencia=2026-13", "--fiis-papel.ticker=KNCR11"},
                new String[] {
                    "--fiis-papel.competencia=2026-01",
                    "--fiis-papel.periodicidade=trimestral",
                    "--fiis-papel.ticker=KNCR11"
                },
                new String[] {"--fiis-papel.competencia=2026-03", "--fiis-papel.ano=2026", "--fiis-papel.ticker=KNCR11"
                },
                new String[] {"--fiis-papel.ano=2026"},
                new String[] {"--fiis-papel.ticker=KNCR11"},
                new String[] {"--fiis-papel.ano", "--fiis-papel.ticker=KNCR11"},
                new String[] {"--fiis-papel.ano=2026", "--fiis-papel.ticker="},
                new String[] {"--fiis-papel.ano=2026", "--fiis-papel.ticker=KNCR11,RURA11"},
                new String[] {"--fiis-papel.ano=2026", "--fiis-papel.ticker=KNSC11,,"},
                new String[] {"--fiis-papel.ano=2026", "--fiis-papel.ano=2027", "--fiis-papel.ticker=KNCR11"},
                new String[] {"--fiis-papel.ano=2015", "--fiis-papel.ticker=KNCR11"},
                new String[] {"--fiis-papel.ano=2026", "--fiis-papel.ticker=KNCR11", "--fiis-papel.anoo=2025"},
                new String[] {"--fiis-papel.ano=2026", "--fiis-papel.ticker=KNCR11", "--fiis-papel.dir"})) {
            assertThatThrownBy(() -> runner.run(new DefaultApplicationArguments(args)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        verifyNoInteractions(fonte, banco);
    }

    @Test
    void doisZipsPorAnoIndependentementeDoNumeroDeFundo() throws Exception {
        var chamadas = new ArrayList<URI>();
        var banco = mock(InformesFiiPapel.class);
        when(banco.gravarAno(anyString(), anyInt(), any(), any(), any()))
                .thenReturn(new InformesFiiPapel.CargaAno(1, 1));
        var runner = new ImportarFiisPapel(
                new InformeFiiCvm(),
                banco,
                (url, dir) -> {
                    assertThat(dir).isNull();
                    chamadas.add(url);
                    int ano = url.toString().contains("2025.zip") ? 2025 : 2026;
                    byte[] bytes = url.equals(InformeFiiCvm.fonteMensal(ano))
                            ? FiisPapelAmostra.mensal(ano, PILOTOS, false)
                            : FiisPapelAmostra.trimestral(ano, PILOTOS, false);
                    return new ImportarFiisPapel.Arquivo(bytes, AGORA);
                },
                RELOGIO);
        runner.run(new DefaultApplicationArguments(
                "--fiis-papel.ano=2026",
                "--fiis-papel.ano=2025",
                "--fiis-papel.ano=2026",
                "--fiis-papel.ticker=kncr11,KNSC11",
                "--fiis-papel.ticker=MXRF11,KNCR11"));

        assertThat(chamadas)
                .containsExactly(
                        InformeFiiCvm.fonteMensal(2025),
                        InformeFiiCvm.fonteTrimestral(2025),
                        InformeFiiCvm.fonteMensal(2026),
                        InformeFiiCvm.fonteTrimestral(2026));
        for (int ano : List.of(2025, 2026)) {
            for (String ticker : PILOTOS) {
                String cnpj = InformesFiiPapel.CLASSES.get(ticker);
                verify(banco)
                        .reutilizarColetaAnual(
                                argThat(m -> m.ano() == ano && m.ticker().equals(ticker)));
                verify(banco)
                        .gravarAno(
                                eq(ticker),
                                eq(ano),
                                argThat(m -> m.cnpjClasse().equals(cnpj)
                                        && m.coleta().equals(AGORA)
                                        && m.fonte().equals(InformeFiiCvm.fonteMensal(ano))),
                                argThat(t -> t.cnpjClasse().equals(cnpj)
                                        && t.coleta().equals(AGORA)
                                        && t.fonte().equals(InformeFiiCvm.fonteTrimestral(ano))),
                                any());
            }
        }
        verifyNoMoreInteractions(banco);
    }

    @Test
    void loteIncompletoDeUmaClasseNaoBloqueiaOutraMasComandoFalha() throws Exception {
        var banco = mock(InformesFiiPapel.class);
        when(banco.gravarAno(anyString(), anyInt(), any(), any(), any()))
                .thenReturn(new InformesFiiPapel.CargaAno(1, 1));
        var runner = new ImportarFiisPapel(
                new InformeFiiCvm(),
                banco,
                (url, dir) -> new ImportarFiisPapel.Arquivo(
                        url.equals(InformeFiiCvm.fonteMensal(2026))
                                ? FiisPapelAmostra.mensal(2026, PILOTOS, false)
                                : FiisPapelAmostra.trimestral(2026, List.of("KNSC11"), false),
                        AGORA),
                RELOGIO);
        assertThatThrownBy(() -> runner.run(
                        new DefaultApplicationArguments("--fiis-papel.ano=2026", "--fiis-papel.ticker=KNCR11,KNSC11")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("KNCR11 2026");
        verify(banco, times(2)).reutilizarColetaAnual(any());
        verify(banco).gravarAno(eq("KNSC11"), eq(2026), any(), any(), any());
        verify(banco).registrarColeta(any(), eq("PAR_INCOMPLETO"), anyString(), isNull());
        verifyNoMoreInteractions(banco);
    }

    @Test
    void zipMensalIlegivelDe2016NaoEquivaleAAusenciaDaClasse() throws Exception {
        var banco = mock(InformesFiiPapel.class);
        var runner = new ImportarFiisPapel(
                new InformeFiiCvm(),
                banco,
                (url, dir) -> new ImportarFiisPapel.Arquivo(
                        url.equals(InformeFiiCvm.fonteMensal(2016))
                                ? new byte[0]
                                : FiisPapelAmostra.trimestral(2016, List.of("KNCR11"), false),
                        AGORA),
                RELOGIO);
        assertThatThrownBy(() -> runner.run(
                        new DefaultApplicationArguments("--fiis-papel.ano=2016", "--fiis-papel.ticker=KNCR11")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("KNCR11 2016");
        verify(banco).reutilizarColetaAnual(any());
        verify(banco).registrarColeta(any(), eq("FALHA_LEITURA"), anyString(), isNull());
        verifyNoMoreInteractions(banco);
    }

    @Test
    void zipFalhoNaoImportaNenhumFundoDoAno() throws Exception {
        var banco = mock(InformesFiiPapel.class);
        var runner = new ImportarFiisPapel(
                new InformeFiiCvm(),
                banco,
                (url, dir) -> {
                    if (url.equals(InformeFiiCvm.fonteTrimestral(2026))) throw new IOException("indisponível");
                    return new ImportarFiisPapel.Arquivo(FiisPapelAmostra.mensal(2026, PILOTOS, false), AGORA);
                },
                RELOGIO);
        assertThatThrownBy(() -> runner.run(
                        new DefaultApplicationArguments("--fiis-papel.ano=2026", "--fiis-papel.ticker=KNCR11,KNSC11")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ZIPs 2026");
        verify(banco, times(2))
                .registrarColeta(
                        argThat(m -> m.coleta().mensal().sha256() != null
                                && m.coleta().trimestral().sha256() == null),
                        eq("FALHA_COLETA"),
                        eq("indisponível"),
                        isNull());
        verifyNoMoreInteractions(banco);
    }

    @Test
    void limiteLocalIncluiByteExcedente() throws IOException {
        assertThat(ImportarFiisPapel.lerLimitado(new ByteArrayInputStream(new byte[8]), 8))
                .hasSize(8);
        assertThatThrownBy(() -> ImportarFiisPapel.lerLimitado(new ByteArrayInputStream(new byte[9]), 8))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("limite");
    }

    @Test
    void downloadHttpLimitaCorpoMesmoSemContentLengthERecusaStatus() throws Exception {
        var servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/ok", e -> {
            try (e) {
                e.sendResponseHeaders(200, 0);
                e.getResponseBody().write(new byte[8]);
            }
        });
        servidor.createContext("/grande", e -> {
            try (e) {
                e.sendResponseHeaders(200, 0);
                e.getResponseBody().write(new byte[9]);
            }
        });
        servidor.createContext("/erro", e -> {
            try (e) {
                e.sendResponseHeaders(503, -1);
            }
        });
        servidor.start();
        try (var cliente = HttpClient.newHttpClient()) {
            URI base = URI.create("http://127.0.0.1:" + servidor.getAddress().getPort());
            assertThat(ImportarFiisPapel.baixar(cliente, base.resolve("/ok"), Duration.ofSeconds(5), 8))
                    .hasSize(8);
            assertThatThrownBy(
                            () -> ImportarFiisPapel.baixar(cliente, base.resolve("/grande"), Duration.ofSeconds(5), 8))
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining("limite");
            assertThatThrownBy(() -> ImportarFiisPapel.baixar(cliente, base.resolve("/erro"), Duration.ofSeconds(5), 8))
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining("503");
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void retentaFalhaTransitoriaERespeitaErrosDefinitivosELimite() throws Exception {
        var servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var transitorio = new AtomicInteger();
        var ausente = new AtomicInteger();
        var grande = new AtomicInteger();
        servidor.createContext("/transitorio", e -> {
            try (e) {
                int tentativa = transitorio.incrementAndGet();
                if (tentativa < 3) {
                    e.getResponseHeaders().add("Retry-After", "0");
                    e.sendResponseHeaders(tentativa == 1 ? 429 : 503, -1);
                } else {
                    e.sendResponseHeaders(200, 1);
                    e.getResponseBody().write(1);
                }
            }
        });
        servidor.createContext("/ausente", e -> {
            try (e) {
                ausente.incrementAndGet();
                e.sendResponseHeaders(404, -1);
            }
        });
        servidor.createContext("/grande", e -> {
            try (e) {
                grande.incrementAndGet();
                e.sendResponseHeaders(200, 0);
                e.getResponseBody().write(new byte[2]);
            }
        });
        servidor.start();
        try (var cliente = HttpClient.newHttpClient()) {
            URI base = URI.create("http://127.0.0.1:" + servidor.getAddress().getPort());
            assertThat(ImportarFiisPapel.baixarComRetentativas(
                            cliente, base.resolve("/transitorio"), Duration.ofSeconds(5), 1, Duration.ZERO))
                    .containsExactly((byte) 1);
            assertThat(transitorio.get()).isEqualTo(3);
            assertThatThrownBy(() -> ImportarFiisPapel.baixarComRetentativas(
                            cliente, base.resolve("/ausente"), Duration.ofSeconds(5), 1, Duration.ZERO))
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining("404");
            assertThat(ausente.get()).isEqualTo(1);
            assertThatThrownBy(() -> ImportarFiisPapel.baixarComRetentativas(
                            cliente, base.resolve("/grande"), Duration.ofSeconds(5), 1, Duration.ZERO))
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining("limite");
            assertThat(grande.get()).isEqualTo(1);
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void timeoutTambemValeDepoisDosCabecalhos() throws Exception {
        var servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var executor = Executors.newSingleThreadExecutor();
        var corpoIniciado = new CountDownLatch(1);
        servidor.setExecutor(executor);
        servidor.createContext("/lento", e -> {
            try (e) {
                e.sendResponseHeaders(200, 0);
                e.getResponseBody().write(1);
                e.getResponseBody().flush();
                corpoIniciado.countDown();
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException interrupcao) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        servidor.start();
        try (var cliente = HttpClient.newHttpClient()) {
            URI url = URI.create("http://127.0.0.1:" + servidor.getAddress().getPort() + "/lento");
            long inicio = System.nanoTime();
            assertThatThrownBy(() -> ImportarFiisPapel.baixar(cliente, url, Duration.ofMillis(1500), 8))
                    .isInstanceOf(IOException.class);
            assertThat(corpoIniciado.getCount()).isZero();
            assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofSeconds(4));
        } finally {
            servidor.stop(0);
            executor.shutdownNow();
        }
    }
}
