package br.dev.deolho.fundo.fundosnet;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

class ClienteFundosNetTest {
    private static final String FUNDO = "42479593000160";
    private final TempoFalso tempo = new TempoFalso();

    /** Item da listagem com os campos que o cliente usa, no formato observado em 04/12/2026. */
    static String item(long id, String categoria, String tipo, String referencia, String entrega) {
        return """
                {"id": %d, "categoriaDocumento": "%s", "tipoDocumento": "%s", "dataReferencia": %s,
                 "dataEntrega": "%s", "versao": 1, "status": "AC", "descricaoFundo": "FUNDO DE TESTE",
                 "cnpjFundo": null, "formatoDataReferencia": "2"}
                """
                .formatted(id, categoria, tipo, referencia == null ? "null" : "\"" + referencia + "\"", entrega);
    }

    static String pagina(int total, List<String> itens) {
        return "{\"draw\": 0, \"recordsFiltered\": " + total + ", \"recordsTotal\": " + total + ", \"data\": ["
                + String.join(",", itens) + "]}";
    }

    /** Listagem paginada de {@code total} documentos, como o servidor real a fatia por {@code s} e {@code l}. */
    static Function<ServidorFalso.Pedido, ServidorFalso.Resposta> listagem(List<String> todos) {
        return p -> {
            int inicio = Integer.parseInt(p.parametro("s"));
            int tamanho = Integer.parseInt(p.parametro("l"));
            return ServidorFalso.Resposta.ok(pagina(
                    todos.size(),
                    todos.subList(Math.min(inicio, todos.size()), Math.min(inicio + tamanho, todos.size()))));
        };
    }

    private ClienteFundosNet cliente(URI base) {
        return cliente(base, Duration.ofSeconds(5));
    }

    private ClienteFundosNet cliente(URI base, Duration timeout) {
        var config = new PropriedadesFundosNet(
                base, Duration.ofMillis(1500), 3, Duration.ofSeconds(2), 2, timeout, DataSize.ofKilobytes(64));
        return new ClienteFundosNet(config, HttpClient.newHttpClient(), tempo);
    }

    // ------------------------------------------------------------------ listagem

    @Test
    void percorreAsPaginasNormalizandoOTipoERespeitandoOIntervalo() throws Exception {
        var itens = List.of(
                item(5, "Informes Periódicos", "Composição da Carteira (CDA)", "09/2026", "14/10/2026 12:37"),
                item(4, "Relatórios", "Relatório Gerencial", "30/09/2026", "14/10/2026 19:14"),
                item(3, "Informes Periódicos", "Informe Mensal Estruturado ", "01/09/2026", "10/10/2026 10:00"),
                item(2, "Assembleia", "AGE", "27/11/2026 09:00", "03/12/2026 12:46"),
                item(1, "Fato Relevante", "", null, "01/01/2026 08:00"));
        try (var servidor = new ServidorFalso(listagem(itens))) {
            var documentos = cliente(servidor.base()).listar(FUNDO);

            assertThat(documentos).extracting(DocumentoListado::id).containsExactly(5L, 4L, 3L, 2L, 1L);
            assertThat(documentos)
                    .extracting(DocumentoListado::tipo)
                    .containsExactly(
                            "Composição da Carteira (CDA)",
                            "Relatório Gerencial",
                            "Informe Mensal Estruturado",
                            "AGE",
                            "");
            assertThat(documentos)
                    .extracting(DocumentoListado::competencia)
                    .containsExactly(YearMonth.of(2026, 9), YearMonth.of(2026, 9), YearMonth.of(2026, 9), null, null);
            assertThat(documentos.getFirst().dataEntrega()).isEqualTo(OffsetDateTime.parse("2026-10-14T12:37-03:00"));
            assertThat(documentos.getFirst().dataReferenciaTexto()).isEqualTo("09/2026");

            assertThat(servidor.pedidos).extracting(p -> p.parametro("s")).containsExactly("0", "2", "4");
            assertThat(servidor.pedidos).allSatisfy(p -> {
                assertThat(p.parametro("cnpjFundo")).isEqualTo(FUNDO);
                assertThat(p.cabecalho("X-Requested-With")).isEqualTo("XMLHttpRequest");
                assertThat(p.cabecalho("User-Agent")).isEqualTo(ClienteFundosNet.USER_AGENT);
            });
            // Três chamadas, duas esperas de intervalo mínimo entre elas e nenhuma antes da primeira
            assertThat(tempo.esperas).containsExactly(Duration.ofMillis(1500), Duration.ofMillis(1500));
        }
    }

    @Test
    void competenciaSoQuandoADataIndicaUmPeriodo() {
        assertThat(ClienteFundosNet.competencia("12/2025")).isEqualTo(YearMonth.of(2025, 12));
        assertThat(ClienteFundosNet.competencia("31/12/2025")).isEqualTo(YearMonth.of(2025, 12));
        assertThat(ClienteFundosNet.competencia("27/11/2026 09:00")).isNull();
        assertThat(ClienteFundosNet.competencia("31/02/2026")).isNull();
        assertThat(ClienteFundosNet.competencia("13/2026")).isNull();
        assertThat(ClienteFundosNet.competencia(null)).isNull();
    }

    @Test
    void respostaSemListaOuVaziaFalhaAltoEmVezDeVirarListaVazia() throws Exception {
        for (var corpo : List.of(
                "{\"recordsTotal\": 3}",
                "",
                "[]",
                "<html>manutenção</html>",
                "{\"recordsTotal\": \"3\", \"data\": []}")) {
            try (var servidor = new ServidorFalso(p -> ServidorFalso.Resposta.ok(corpo))) {
                assertThatThrownBy(() -> cliente(servidor.base()).listar(FUNDO))
                        .as(corpo)
                        .isInstanceOf(FormatoInesperado.class);
            }
        }
    }

    @Test
    void campoObrigatorioAusenteOuForaDoFormatoFalhaAlto() throws Exception {
        var semId = item(1, "Relatórios", "Relatório Gerencial", "30/09/2026", "14/10/2026 19:14")
                .replace("\"id\": 1,", "");
        var semTipo = item(1, "Relatórios", "Relatório Gerencial", "30/09/2026", "14/10/2026 19:14")
                .replace("\"tipoDocumento\": \"Relatório Gerencial\",", "");
        var entregaSemHora = item(1, "Relatórios", "Relatório Gerencial", "30/09/2026", "14/10/2026");
        var versaoTexto = item(1, "Relatórios", "Relatório Gerencial", "30/09/2026", "14/10/2026 19:14")
                .replace("\"versao\": 1", "\"versao\": \"1\"");
        for (var item : List.of(semId, semTipo, entregaSemHora, versaoTexto)) {
            try (var servidor = new ServidorFalso(p -> ServidorFalso.Resposta.ok(pagina(1, List.of(item))))) {
                assertThatThrownBy(() -> cliente(servidor.base()).listar(FUNDO))
                        .as(item)
                        .isInstanceOf(FormatoInesperado.class);
            }
        }
    }

    @Test
    void paginaVaziaAntesDoTotalFalhaAlto() throws Exception {
        try (var servidor = new ServidorFalso(p -> ServidorFalso.Resposta.ok(pagina(10, List.of())))) {
            assertThatThrownBy(() -> cliente(servidor.base()).listar(FUNDO))
                    .isInstanceOf(FormatoInesperado.class)
                    .hasMessageContaining("página vazia");
        }
    }

    @Test
    void listagemQueMudaDuranteAPaginacaoInterrompeAColeta() throws Exception {
        var chamadas = new AtomicInteger();
        var a = item(2, "Relatórios", "Relatório Gerencial", "30/09/2026", "14/10/2026 19:14");
        var b = item(1, "Relatórios", "Relatório Gerencial", "31/08/2026", "11/09/2026 20:15");
        try (var servidor = new ServidorFalso(p -> chamadas.getAndIncrement() == 0
                ? ServidorFalso.Resposta.ok(pagina(3, List.of(a, b)))
                : ServidorFalso.Resposta.ok(pagina(4, List.of(b))))) {
            assertThatThrownBy(() -> cliente(servidor.base()).listar(FUNDO))
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining("mudou durante a paginação");
        }
        // Um documento novo no topo empurra o último da página anterior para a seguinte: id repetido
        try (var servidor = new ServidorFalso(p -> ServidorFalso.Resposta.ok(pagina(3, List.of(a, b))))) {
            assertThatThrownBy(() -> cliente(servidor.base()).listar(FUNDO))
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining("repetido");
        }
    }

    // ------------------------------------------------------------------ transporte

    @Test
    void repeteErroDoServidorComEsperaQueDobra() throws Exception {
        var chamadas = new AtomicInteger();
        try (var servidor = new ServidorFalso(p -> chamadas.getAndIncrement() < 2
                ? ServidorFalso.Resposta.status(503)
                : ServidorFalso.Resposta.ok("%PDF-1.7 teste"))) {
            var arquivo = cliente(servidor.base()).baixar(7);
            assertThat(arquivo.formato()).isEqualTo(Formato.PDF);
            assertThat(servidor.pedidos).hasSize(3);
            // 2 s e 4 s; o intervalo mínimo (1,5 s) já está cumprido pela própria espera
            assertThat(tempo.esperas).containsExactly(Duration.ofSeconds(2), Duration.ofSeconds(4));
        }
    }

    @Test
    void desisteDepoisDoLimiteDeTentativas() throws Exception {
        try (var servidor = new ServidorFalso(p -> ServidorFalso.Resposta.status(500))) {
            assertThatThrownBy(() -> cliente(servidor.base()).baixar(7))
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining("3 tentativa(s)")
                    .hasMessageContaining("HTTP 500");
            assertThat(servidor.pedidos).hasSize(3);
        }
    }

    @Test
    void erroDoClienteNaoEhRepetido() throws Exception {
        try (var servidor = new ServidorFalso(p -> ServidorFalso.Resposta.status(404))) {
            assertThatThrownBy(() -> cliente(servidor.base()).baixar(7)).hasMessageContaining("HTTP 404");
            assertThat(servidor.pedidos).hasSize(1);
            assertThat(tempo.esperas).isEmpty();
        }
    }

    @Test
    void tempoEsgotadoEhRepetido() throws Exception {
        var chamadas = new AtomicInteger();
        try (var servidor = new ServidorFalso(p -> chamadas.getAndIncrement() == 0
                ? new ServidorFalso.Resposta(200, "%PDF-lento".getBytes(StandardCharsets.US_ASCII), 3_000)
                : ServidorFalso.Resposta.ok("%PDF-1.7 teste"))) {
            var arquivo = cliente(servidor.base(), Duration.ofMillis(300)).baixar(7);
            assertThat(new String(arquivo.conteudo(), StandardCharsets.US_ASCII))
                    .isEqualTo("%PDF-1.7 teste");
            assertThat(servidor.pedidos).hasSize(2);
        }
    }

    @Test
    void respostaAcimaDoLimiteEhCortadaENaoRepetida() throws Exception {
        var grande = ("%PDF-" + "x".repeat(100 * 1024)).getBytes(StandardCharsets.US_ASCII);
        try (var servidor = new ServidorFalso(p -> ServidorFalso.Resposta.ok(grande))) {
            assertThatThrownBy(() -> cliente(servidor.base()).baixar(7))
                    .isInstanceOf(ClienteFundosNet.RespostaAcimaDoLimite.class);
            assertThat(servidor.pedidos).hasSize(1);
        }
    }

    @Test
    void chamadasSeguidasRespeitamOIntervaloMinimo() throws Exception {
        try (var servidor = new ServidorFalso(p -> ServidorFalso.Resposta.ok("%PDF-1.7"))) {
            var cliente = cliente(servidor.base());
            for (long id = 1; id <= 3; id++) cliente.baixar(id);
            assertThat(tempo.esperas).containsExactly(Duration.ofMillis(1500), Duration.ofMillis(1500));
            assertThat(servidor.pedidos).extracting(p -> p.parametro("id")).containsExactly("1", "2", "3");
            assertThat(servidor.pedidos)
                    .allSatisfy(p -> assertThat(p.cabecalho("X-Requested-With")).isNull());
        }
    }

    // ------------------------------------------------------------------ download

    @Test
    void downloadReconheceOFormatoPeloConteudoECalculaOHash() throws Exception {
        var xml = "<?xml version=\"1.0\" encoding=\"Windows-1252\"?>\r\n<DOC_ARQ xmlns=\"urn:cda\"/>"
                .getBytes(StandardCharsets.US_ASCII);
        try (var servidor = new ServidorFalso(p -> ServidorFalso.Resposta.ok(xml))) {
            var arquivo = cliente(servidor.base()).baixar(1348746);
            assertThat(arquivo.formato()).isEqualTo(Formato.XML);
            assertThat(arquivo.sha256())
                    .isEqualTo(HexFormat.of()
                            .formatHex(MessageDigest.getInstance("SHA-256").digest(xml)));
            assertThat(arquivo.fonte().toString()).endsWith("/fnet/publico/downloadDocumento?id=1348746");
            assertThat(arquivo.coletadoEm()).isEqualTo(tempo.agora());
        }
    }

    @Test
    void paginaDeErroComStatus200NaoPassaPorDocumento() throws Exception {
        for (var corpo :
                List.of("<!DOCTYPE html><html><body>Erro</body></html>", "  <HTML>", "Documento indisponível", "")) {
            try (var servidor = new ServidorFalso(p -> ServidorFalso.Resposta.ok(corpo))) {
                assertThatThrownBy(() -> cliente(servidor.base()).baixar(1))
                        .as(corpo)
                        .isInstanceOf(FormatoInesperado.class);
            }
        }
    }

    @Test
    void formatoAceitaBomEEspacosAntesDoXml() throws Exception {
        var comBom = new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, '\n', '<', 'D', 'O', 'C', '/', '>'};
        assertThat(Formato.detectar(comBom)).isEqualTo(Formato.XML);
        assertThat(Formato.detectar("%PDF-1.4".getBytes(StandardCharsets.US_ASCII)))
                .isEqualTo(Formato.PDF);
    }

    @Test
    void listagemComMuitosDocumentosTemLimiteDePaginas() throws Exception {
        // Um servidor que anuncia um total enorme não prende o coletor para sempre
        var contador = new AtomicInteger(1000);
        try (var servidor = new ServidorFalso(p -> ServidorFalso.Resposta.ok(pagina(
                1_000_000,
                List.of(item(
                        contador.getAndIncrement(),
                        "Relatórios",
                        "Relatório Gerencial",
                        "30/09/2026",
                        "14/10/2026 19:14")))))) {
            assertThatThrownBy(() -> cliente(servidor.base()).listar(FUNDO))
                    .isInstanceOf(FormatoInesperado.class)
                    .hasMessageContaining("páginas");
            assertThat(servidor.pedidos).hasSize(ClienteFundosNet.LIMITE_PAGINAS);
        }
    }

    @Test
    void securitizadoraECertificadoListamPelaPaginaDeCertificados() throws Exception {
        var itens = List.of(item(7, "Fato Relevante", "", "16/10/2026", "16/10/2026 18:47"));
        try (var servidor = new ServidorFalso(listagem(itens))) {
            var cliente = cliente(servidor.base());
            assertThat(cliente.listar(new OrigemFundosNet(OrigemFundosNet.Tipo.EMISSORA, "02773542000122")))
                    .extracting(DocumentoListado::id)
                    .containsExactly(7L);
            assertThat(cliente.listar(new OrigemFundosNet(OrigemFundosNet.Tipo.CERTIFICADO, "9082")))
                    .hasSize(1);

            var emissora = servidor.pedidos.get(0);
            assertThat(emissora.parametro("cnpjFundo")).isEqualTo("02773542000122");
            assertThat(emissora.parametro("paginaCertificados")).isEqualTo("true");
            assertThat(emissora.parametro("idFundo")).isNull();
            var certificado = servidor.pedidos.get(1);
            assertThat(certificado.parametro("idFundo")).isEqualTo("9082");
            assertThat(certificado.parametro("paginaCertificados")).isEqualTo("true");
            assertThat(certificado.parametro("cnpjFundo")).isNull();
        }
    }

    @Test
    void origemConfereOIdentificadorPeloTipo() {
        assertThat(OrigemFundosNet.fundo(FUNDO).chave()).isEqualTo("fundo:42479593000160");
        assertThat(new OrigemFundosNet(OrigemFundosNet.Tipo.CERTIFICADO, "9082").chave())
                .isEqualTo("certificado:9082");
        assertThat(OrigemFundosNet.fundo(FUNDO).parametros()).isEqualTo("cnpjFundo=" + FUNDO);
        assertThatThrownBy(() -> new OrigemFundosNet(OrigemFundosNet.Tipo.CERTIFICADO, FUNDO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new OrigemFundosNet(OrigemFundosNet.Tipo.EMISSORA, "9082"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new OrigemFundosNet(OrigemFundosNet.Tipo.CERTIFICADO, "0"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new OrigemFundosNet(null, FUNDO)).isInstanceOf(IllegalArgumentException.class);
    }
}
