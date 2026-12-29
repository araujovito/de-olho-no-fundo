package br.dev.deolho.fundo;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Mede apenas famílias fixas da API, inclusive rejeições anteriores ao controller. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
class MetricasHttp extends OncePerRequestFilter {
    static final String NOME = "carteira.api.requisicoes";
    private final MeterRegistry registro;

    MetricasHttp(MeterRegistry registro) {
        this.registro = registro;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        String familia =
                familia(pedido.getRequestURI().substring(pedido.getContextPath().length()));
        if (familia == null) {
            cadeia.doFilter(pedido, resposta);
            return;
        }

        Timer.Sample amostra = Timer.start(registro);
        boolean falhou = true;
        try {
            cadeia.doFilter(pedido, resposta);
            falhou = false;
        } finally {
            amostra.stop(registro.timer(
                    NOME, "familia", familia, "resultado", falhou ? "5xx" : resultado(pedido, resposta.getStatus())));
        }
    }

    // A URI serve só para a classificação, nunca como etiqueta nem como mensagem de log.
    static String familia(String caminho) {
        if (!pertence(caminho, "/api")) return null;
        if (pertence(caminho, "/api/v1/fundos/papel") || pertence(caminho, "/api/fundos/papel")) return "fundos-papel";
        if (pertence(caminho, "/api/fundos/rura11")) return "fundos-rura";
        if (pertence(caminho, "/api/credito")) return "credito";
        if (pertence(caminho, "/api/devedores")) return "devedores";
        if (pertence(caminho, "/api/companhias")) return "companhias";
        if (pertence(caminho, "/api/fatores")) return "fatores";
        if (pertence(caminho, "/api/comparador")) return "comparador";
        if (pertence(caminho, "/api/alertas")) return "alertas";
        if (pertence(caminho, "/api/v1/operacao")) return "operacao";
        return "outras";
    }

    private static boolean pertence(String caminho, String base) {
        return caminho.equals(base) || caminho.startsWith(base + "/");
    }

    private static String resultado(HttpServletRequest pedido, int status) {
        if (status == 503) {
            return Boolean.TRUE.equals(pedido.getAttribute("carteira.sobrecarga")) ? "sobrecarga" : "503";
        }
        if (status == 429) return "429";
        return switch (status / 100) {
            case 2 -> "2xx";
            case 3 -> "3xx";
            case 4 -> "4xx";
            case 5 -> "5xx";
            default -> "outro";
        };
    }
}
