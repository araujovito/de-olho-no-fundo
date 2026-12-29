package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class IngestaoHistoricaRegressaoTest {
    private static final String CNPJ = "16706958000132";
    private static final int ANO = 2018;
    private final InformeFiiCvm parser = new InformeFiiCvm();

    @Test
    void corpoDeErroGrandeNaoOcultaStatusNemRetryAfter() throws Exception {
        var servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var executor = Executors.newCachedThreadPool();
        servidor.setExecutor(executor);
        var pedido = new AtomicInteger();
        servidor.createContext("/transitorio", e -> {
            try (e) {
                if (pedido.incrementAndGet() == 1) {
                    e.getResponseHeaders().add("Retry-After", "0");
                    e.sendResponseHeaders(429, 0);
                    e.getResponseBody().write(new byte[32]);
                } else {
                    e.sendResponseHeaders(200, 1);
                    e.getResponseBody().write(7);
                }
            }
        });
        servidor.createContext("/esperaLonga", e -> {
            try (e) {
                e.getResponseHeaders().add("Retry-After", "31");
                e.sendResponseHeaders(503, 0);
                e.getResponseBody().write(new byte[32]);
            }
        });
        servidor.createContext("/definitivo", e -> {
            try (e) {
                e.sendResponseHeaders(404, 0);
                e.getResponseBody().write(new byte[32]);
            }
        });
        servidor.start();
        try (var cliente = HttpClient.newHttpClient()) {
            URI base = URI.create("http://127.0.0.1:" + servidor.getAddress().getPort());
            assertThat(ImportarFiisPapel.baixarComRetentativas(
                            cliente, base.resolve("/transitorio"), Duration.ofSeconds(3), 1, Duration.ZERO))
                    .containsExactly((byte) 7);
            assertThat(pedido.get()).isEqualTo(2);
            assertThatThrownBy(() -> ImportarFiisPapel.baixarComRetentativas(
                            cliente, base.resolve("/esperaLonga"), Duration.ofSeconds(3), 1, Duration.ZERO))
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining("503");
            assertThatThrownBy(() -> ImportarFiisPapel.baixarComRetentativas(
                            cliente, base.resolve("/definitivo"), Duration.ofSeconds(3), 1, Duration.ZERO))
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining("404");
        } finally {
            servidor.stop(0);
            executor.shutdownNow();
        }
    }

    @Test
    void versoesSaoNumericasMesmoComDuasCasasNoFormatoLegado() throws Exception {
        byte[] mensal = mensal(List.of("2", "10", "9"), "10");
        assertThat(parser.lerMensalFundo(mensal, ANO, Instant.EPOCH, CNPJ).meses())
                .extracting(InformeFiiCvm.MesFii::versao)
                .containsExactly(2, 9, 10);
        byte[] trimestre = trimestre(List.of("2", "10", "9"), "10", "200");
        assertThat(parser.lerTrimestralFundo(trimestre, ANO, Instant.EPOCH, CNPJ)
                        .trimestres())
                .extracting(InformeFiiCvm.TrimestreFii::versao)
                .containsExactly(2, 9, 10);
    }

    @Test
    void duplaGrafiaDaMesmaChaveNumericaNaoCriaDuasVersoes() throws Exception {
        assertThatThrownBy(() -> parser.lerMensalFundo(mensal(List.of("01", "1"), "10"), ANO, Instant.EPOCH, CNPJ))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("repetida");
        assertThatThrownBy(() ->
                        parser.lerTrimestralFundo(trimestre(List.of("01", "1"), "10", "200"), ANO, Instant.EPOCH, CNPJ))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("repetida");
    }

    @Test
    void precisaoSuperiorAoSchemaNaoPodeSerArredondadaSilenciosamente() throws Exception {
        assertThatThrownBy(() ->
                        parser.lerMensalFundo(mensal(List.of("1"), "10.12345678901234567"), ANO, Instant.EPOCH, CNPJ))
                .isInstanceOf(IOException.class);
        var ativo = parser.lerTrimestralFundo(
                        trimestre(List.of("1"), "10.123456789", "200.12345678901"), ANO, Instant.EPOCH, CNPJ)
                .trimestres()
                .getFirst()
                .ativos()
                .getFirst();
        assertThat(ativo.quantidade()).isEqualByComparingTo("10.123456789");
        assertThat(ativo.valor()).isEqualByComparingTo("200.12345678901");
    }

    @Test
    void zipOficialConservaAsDuasLinhasHistoricasDePrecisao() throws Exception {
        String pasta = System.getenv("FUNDO_FIXTURE_CVM_FII_DIR");
        org.junit.jupiter.api.Assumptions.assumeTrue(pasta != null && !pasta.isBlank());
        for (int ano : List.of(2021, 2022)) {
            var lote = parser.lerTrimestralFundo(
                    java.nio.file.Files.readAllBytes(
                            java.nio.file.Path.of(pasta, "inf_trimestral_fii_" + ano + ".zip")),
                    ano,
                    Instant.EPOCH,
                    "97521225000125");
            var data = java.time.LocalDate.of(ano, ano == 2021 ? 6 : 9, 30);
            var t = lote.trimestres().stream()
                    .filter(x -> x.dataReferencia().equals(data) && x.versao() == 1)
                    .findFirst()
                    .orElseThrow();
            if (ano == 2021)
                assertThat(t.ativos())
                        .filteredOn(a -> a.registroCsv() == 23011)
                        .singleElement()
                        .satisfies(a -> assertThat(a.valor()).isEqualByComparingTo("0.00000000000027"));
            else
                assertThat(t.ativos())
                        .filteredOn(a -> a.registroCsv() == 29866)
                        .singleElement()
                        .satisfies(a -> assertThat(a.quantidade()).isEqualByComparingTo("783955.003802895"));
        }
    }

    private static byte[] mensal(List<String> versoes, String cota) throws IOException {
        var geral = new StringBuilder("CNPJ_Fundo;Data_Referencia;Versao;Data_Entrega;Nome_Fundo;Codigo_ISIN\n");
        var compl = new StringBuilder("CNPJ_Fundo;Data_Referencia;Versao;Data_Informacao_Numero_Cotistas;"
                + "Total_Numero_Cotistas;Valor_Ativo;Patrimonio_Liquido;Cotas_Emitidas;Valor_Patrimonial_Cotas\n");
        for (String v : versoes) {
            String chave = CNPJ + ";2018-03-01;" + v + ";";
            geral.append(chave).append("2018-04-16;Nome fictício;\n");
            compl.append(chave)
                    .append("2018-03-31;10;1100;1000;100;")
                    .append(cota)
                    .append("\n");
        }
        return SerieFiiAmostra.zip(Map.of(
                "inf_mensal_fii_geral_2018.csv", bytes(geral), "inf_mensal_fii_complemento_2018.csv", bytes(compl)));
    }

    private static byte[] trimestre(List<String> versoes, String qtd, String valor) throws IOException {
        var geral = new StringBuilder("CNPJ_Fundo;Data_Referencia;Versao;Data_Entrega;Nome_Fundo\n");
        var ativo = new StringBuilder("CNPJ_Fundo;Data_Referencia;Versao;Tipo;Emissor;CNPJ_Emissor;Emissao;Serie;"
                + "Codigo_Acao;Nome_Ativo;Data_Vencimento;Quantidade;Valor\n");
        for (String v : versoes) {
            String chave = CNPJ + ";2018-03-29;" + v + ";";
            geral.append(chave).append("2018-04-30;Nome fictício\n");
            ativo.append(chave)
                    .append("CRI;Emissor fictício;;12;1;;;;")
                    .append(qtd)
                    .append(';')
                    .append(valor)
                    .append('\n');
        }
        return SerieFiiAmostra.zip(Map.of(
                "inf_trimestral_fii_geral_2018.csv", bytes(geral), "inf_trimestral_fii_ativo_2018.csv", bytes(ativo)));
    }

    private static byte[] bytes(StringBuilder texto) {
        return texto.toString().getBytes(StandardCharsets.UTF_8);
    }
}
