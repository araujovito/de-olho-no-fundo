package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.management.ManagementFactory;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import javax.management.ObjectName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Import;

class MetricasExposicaoTest {
    @Test
    void semPerfilNaoExpoeMetricasNemMesmoPorJmx() throws Exception {
        try (var contexto = iniciar("default")) {
            int porta = contexto.getWebServer().getPort();
            assertThat(get(porta, "/actuator/health").statusCode()).isEqualTo(200);
            assertThat(get(porta, "/actuator/metricasoperacionais").statusCode())
                    .isEqualTo(404);
            assertThat(get(porta, "/actuator/metrics").statusCode()).isEqualTo(404);
            assertThat(contexto.getBeansOfType(MetricasOperacionais.class)).isEmpty();
        }
    }

    @Test
    void perfilLocalExpoeApenasJmxEMantemHealthHttp() throws Exception {
        try (var contexto = iniciar("metricas-locais")) {
            int porta = contexto.getWebServer().getPort();
            assertThat(get(porta, "/api/v1/fundos/papel/qualquer").statusCode()).isEqualTo(404);
            assertThat(get(porta, "/actuator/health").statusCode()).isEqualTo(200);
            assertThat(get(porta, "/actuator/metricasoperacionais").statusCode())
                    .isEqualTo(404);
            assertThat(get(porta, "/actuator/metrics").statusCode()).isEqualTo(404);

            var servidor = ManagementFactory.getPlatformMBeanServer();
            var nomes = servidor.queryNames(new ObjectName("org.springframework.boot:type=Endpoint,*"), null);
            assertThat(nomes).singleElement().satisfies(nome -> {
                assertThat(nome.getKeyProperty("name")).isEqualTo("Metricasoperacionais");
                Object resultado = servidor.invoke(nome, "ler", new Object[0], new String[0]);
                assertThat(resultado.toString()).contains("fundos-papel", "4xx").doesNotContain("qualquer");
            });
        }
    }

    private static ServletWebServerApplicationContext iniciar(String perfil) {
        return (ServletWebServerApplicationContext) new SpringApplicationBuilder(Config.class)
                .web(WebApplicationType.SERVLET)
                .profiles(perfil)
                .run("--server.address=127.0.0.1", "--server.port=0", "--spring.main.banner-mode=off");
    }

    private static HttpResponse<String> get(int porta, String caminho) throws Exception {
        return HttpClient.newHttpClient()
                .send(
                        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                                .GET()
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class, FlywayAutoConfiguration.class})
    @Import({MetricasHttp.class, MetricasOperacionais.class})
    static class Config {}
}
