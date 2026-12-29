package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.micrometer.core.instrument.MockClock;
import io.micrometer.core.instrument.simple.SimpleConfig;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.servlet.ServletException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class MetricasHttpTest {
    @Test
    void agregaPorFamiliaSemIdentificadoresEIncluiErrosERejeicoes() throws Exception {
        var relogio = new MockClock();
        var registro = new SimpleMeterRegistry(SimpleConfig.DEFAULT, relogio);
        try {
            var mvc = MockMvcBuilders.standaloneSetup(new Api(relogio))
                    .addFilters(new MetricasHttp(registro), (pedido, resposta, cadeia) -> {
                        if ("sim".equals(pedido.getParameter("rejeitar"))) {
                            ((jakarta.servlet.http.HttpServletResponse) resposta).setStatus(429);
                            return;
                        }
                        if ("sim".equals(pedido.getParameter("saturar"))) {
                            pedido.setAttribute("carteira.sobrecarga", Boolean.TRUE);
                            ((jakarta.servlet.http.HttpServletResponse) resposta).setStatus(503);
                            return;
                        }
                        cadeia.doFilter(pedido, resposta);
                    })
                    .build();
            for (String ticker : new String[] {"ABC", "DEF", "A123456"}) {
                mvc.perform(get("/api/v1/fundos/papel/" + ticker + "/carteira?documento=123456789"))
                        .andExpect(status().isOk());
            }
            mvc.perform(get("/api/v1/fundos/papel/ABC/carteira?rejeitar=sim")).andExpect(status().isTooManyRequests());
            mvc.perform(get("/api/v1/fundos/papel/ABC/carteira?saturar=sim"))
                    .andExpect(status().isServiceUnavailable());
            mvc.perform(get("/api/credito/indisponivel").header("carteira.sobrecarga", "true"))
                    .andExpect(status().isServiceUnavailable());
            mvc.perform(get("/api/credito/identificador-malicioso")).andExpect(status().isInternalServerError());
            mvc.perform(get("/api/xyz-identificador")).andExpect(status().isNotFound());
            mvc.perform(get("/actuator/health")).andExpect(status().isNotFound());

            var sucesso = registro.find(MetricasHttp.NOME)
                    .tags("familia", "fundos-papel", "resultado", "2xx")
                    .timer();
            assertThat(sucesso.count()).isEqualTo(3);
            assertThat(sucesso.totalTime(TimeUnit.MILLISECONDS)).isEqualTo(30);
            assertThat(new MetricasOperacionais(registro).ler())
                    .hasSize(6)
                    .anyMatch(t -> t.familia().equals("fundos-papel")
                            && t.resultado().equals("sobrecarga")
                            && t.contagem() == 1)
                    .anyMatch(
                            t -> t.familia().equals("credito") && t.resultado().equals("503") && t.contagem() == 1)
                    .anyMatch(t ->
                            t.familia().equals("fundos-papel") && t.resultado().equals("429") && t.contagem() == 1)
                    .anyMatch(
                            t -> t.familia().equals("credito") && t.resultado().equals("5xx") && t.contagem() == 1)
                    .anyMatch(t -> t.familia().equals("outras") && t.resultado().equals("4xx") && t.contagem() == 1);
            assertThat(registro.getMeters().stream().map(m -> m.getId().toString()))
                    .noneMatch(id -> id.contains("ABC") || id.contains("DEF") || id.contains("123456"));
        } finally {
            registro.close();
        }
    }

    @Test
    void excecaoNaoTratadaContaComoErroMesmoAntesDeResposta500() throws Exception {
        var registro = new SimpleMeterRegistry();
        try {
            var pedido = new MockHttpServletRequest("GET", "/api/credito/segredo");
            var resposta = new MockHttpServletResponse();
            assertThatThrownBy(() -> new MetricasHttp(registro).doFilter(pedido, resposta, (req, res) -> {
                        throw new ServletException("falha");
                    }))
                    .isInstanceOf(ServletException.class);
            assertThat(registro.find(MetricasHttp.NOME)
                            .tags("familia", "credito", "resultado", "5xx")
                            .timer()
                            .count())
                    .isEqualTo(1);
        } finally {
            registro.close();
        }
    }

    @RestController
    static class Api {
        private final MockClock relogio;

        Api(MockClock relogio) {
            this.relogio = relogio;
        }

        @GetMapping("/api/v1/fundos/papel/{ticker}/carteira")
        String carteira() {
            relogio.add(Duration.ofMillis(10));
            return "ok";
        }

        @GetMapping("/api/credito/indisponivel")
        ResponseEntity<Void> indisponivel() {
            return ResponseEntity.status(503).build();
        }

        @GetMapping("/api/credito/{codigo}")
        ResponseEntity<Void> erro() {
            return ResponseEntity.internalServerError().build();
        }
    }
}
