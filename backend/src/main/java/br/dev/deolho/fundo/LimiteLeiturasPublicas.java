package br.dev.deolho.fundo;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.Semaphore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Capacidade por processo público, não uma cota por pessoa/IP. Rotas síncronas. */
@Component
@Profile("publico")
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
class LimiteLeiturasPublicas extends OncePerRequestFilter {
    private final Semaphore permissoes;

    LimiteLeiturasPublicas(@Value("${carteira.publico.max-leituras-simultaneas:8}") int maxLeituras) {
        if (maxLeituras < 1) {
            throw new IllegalArgumentException("max-leituras-simultaneas deve ser maior que zero");
        }
        permissoes = new Semaphore(maxLeituras);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Todas as leituras (inclusive caminhos codificados); apenas as sondas conhecidas ficam fora.
        if (!"GET".equals(request.getMethod()) && !"HEAD".equals(request.getMethod())) {
            return true;
        }
        String caminho =
                request.getRequestURI().substring(request.getContextPath().length());
        return caminho.equals("/api/v1/operacao/vivo")
                || caminho.equals("/api/v1/operacao/prontidao")
                || caminho.equals("/actuator/health")
                || caminho.equals("/actuator/health/liveness")
                || caminho.equals("/actuator/health/readiness");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!permissoes.tryAcquire()) {
            // Atributo interno para métricas, nunca derivado de cabeçalhos da requisição.
            request.setAttribute("carteira.sobrecarga", Boolean.TRUE);
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.setHeader(HttpHeaders.RETRY_AFTER, "1");
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            if (!"HEAD".equals(request.getMethod())) {
                response.getWriter().write("{\"estado\":\"SOBRECARGA_TEMPORARIA\"}");
            }
            return;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            permissoes.release();
        }
    }
}
