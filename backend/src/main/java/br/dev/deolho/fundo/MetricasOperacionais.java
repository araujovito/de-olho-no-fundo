package br.dev.deolho.fundo;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.boot.actuate.endpoint.jmx.annotation.JmxEndpoint;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** JMX somente: mesmo uma configuração ampla de exposição HTTP não publica este endpoint. */
@Component
@Profile("metricas-locais")
@JmxEndpoint(id = "metricasoperacionais")
class MetricasOperacionais {
    private final MeterRegistry registro;

    MetricasOperacionais(MeterRegistry registro) {
        this.registro = registro;
    }

    @ReadOperation
    public List<Serie> ler() {
        return registro.find(MetricasHttp.NOME).timers().stream()
                .map(timer -> new Serie(
                        timer.getId().getTag("familia"),
                        timer.getId().getTag("resultado"),
                        timer.count(),
                        timer.totalTime(TimeUnit.MILLISECONDS),
                        timer.max(TimeUnit.MILLISECONDS)))
                .sorted(Comparator.comparing(Serie::familia).thenComparing(Serie::resultado))
                .toList();
    }

    public record Serie(String familia, String resultado, long contagem, double totalMs, double maxMs) {}
}
