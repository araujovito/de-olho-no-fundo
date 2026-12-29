package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.EnumSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class LimiteLeiturasPublicasTest {
    @Test
    void recuperaPermissaoMesmoSeCadeiaLancarExcecao() throws Exception {
        var limite = new LimiteLeiturasPublicas(1);
        assertThatThrownBy(() -> limite.doFilter(
                        new MockHttpServletRequest("GET", "/api/fundos/papel"),
                        new MockHttpServletResponse(),
                        (req, res) -> {
                            throw new ServletException("falha simulada");
                        }))
                .isInstanceOf(ServletException.class);
        var response = new MockHttpServletResponse();
        limite.doFilter(
                new MockHttpServletRequest("GET", "/api/fundos/papel"),
                response,
                (req, res) -> ((HttpServletResponse) res).setStatus(204));
        assertThat(response.getStatus()).isEqualTo(204);
        assertThatThrownBy(() -> new LimiteLeiturasPublicas(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void marcaSobrecargaInternamenteSemConfiarEmCabecalho() throws Exception {
        var limite = new LimiteLeiturasPublicas(1);
        var admitida = new MockHttpServletRequest("GET", "/api/fundos/papel");
        admitida.addHeader("carteira.sobrecarga", "true");
        limite.doFilter(admitida, new MockHttpServletResponse(), (req, res) -> {
            assertThat(req.getAttribute("carteira.sobrecarga")).isNull();
            var concorrente = new MockHttpServletRequest("GET", "/api/fundos/papel");
            concorrente.addHeader("carteira.sobrecarga", "false");
            var rejeitada = new MockHttpServletResponse();
            limite.doFilter(concorrente, rejeitada, (r, s) -> {
                throw new AssertionError("requisição não deveria chegar ao handler");
            });
            assertThat(concorrente.getAttribute("carteira.sobrecarga")).isEqualTo(Boolean.TRUE);
            assertThat(rejeitada.getStatus()).isEqualTo(503);
        });
    }

    @Test
    void httpRealSaturaSemFilaMantemSondasERecuperaAposResposta() throws Exception {
        var iniciou = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        var factory = new TomcatServletWebServerFactory(0);
        factory.setAddress(InetAddress.getByName("127.0.0.1"));
        var server = factory.getWebServer(context -> {
            context.addFilter("limite", new LimiteLeiturasPublicas(1))
                    .addMappingForUrlPatterns(EnumSet.of(DispatcherType.REQUEST), false, "/*");
            context.addServlet("teste", new HttpServlet() {
                        @Override
                        protected void doGet(HttpServletRequest request, HttpServletResponse response)
                                throws ServletException {
                            if (request.getRequestURI().equals("/api/v1/fundos/papel/comparacao-carteira")) {
                                iniciou.countDown();
                                try {
                                    if (!liberar.await(10, TimeUnit.SECONDS)) {
                                        throw new ServletException("tempo do ensaio esgotado");
                                    }
                                } catch (InterruptedException e) {
                                    Thread.currentThread().interrupt();
                                    throw new ServletException(e);
                                }
                            }
                            response.setStatus(204);
                        }
                    })
                    .addMapping("/");
        });
        try (var client =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()) {
            server.start();
            String base = "http://127.0.0.1:" + server.getPort();
            var emCurso = client.sendAsync(
                    request(base, "/api/v1/fundos/papel/comparacao-carteira")
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            try {
                assertThat(iniciou.await(4, TimeUnit.SECONDS)).isTrue();
                var recusado = client.send(
                        request(base, "/api/fundos/papel/kncr11/radar-credito")
                                .header("X-Forwarded-For", "192.0.2.1")
                                .GET()
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(recusado.statusCode()).isEqualTo(503);
                assertThat(recusado.body()).isEqualTo("{\"estado\":\"SOBRECARGA_TEMPORARIA\"}");
                assertThat(recusado.headers().firstValue("Retry-After")).contains("1");
                assertThat(recusado.headers().firstValue("Cache-Control")).contains("no-store");
                var head = client.send(
                        request(base, "/api/fundos/papel")
                                .header("X-Forwarded-For", "192.0.2.2")
                                .method("HEAD", HttpRequest.BodyPublishers.noBody())
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(head.statusCode()).isEqualTo(503);
                assertThat(head.body()).isEmpty();
                for (String sonda :
                        new String[] {"/api/v1/operacao/vivo", "/api/v1/operacao/prontidao", "/actuator/health"}) {
                    assertThat(client.send(request(base, sonda).GET().build(), HttpResponse.BodyHandlers.ofString())
                                    .statusCode())
                            .isEqualTo(204);
                }
            } finally {
                liberar.countDown();
            }
            assertThat(emCurso.get(4, TimeUnit.SECONDS).statusCode()).isEqualTo(204);
            assertThat(client.send(
                                    request(base, "/api/fundos/papel").GET().build(),
                                    HttpResponse.BodyHandlers.ofString())
                            .statusCode())
                    .isEqualTo(204);
        } finally {
            liberar.countDown();
            server.stop();
        }
    }

    private static HttpRequest.Builder request(String base, String path) {
        return HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(3));
    }
}
