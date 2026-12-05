package br.dev.deolho.fundo.fundosnet;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Relógio que só anda quando o cliente espera; guarda cada espera para o teste conferir o ritmo. */
final class TempoFalso implements Tempo {
    private Instant agora = Instant.parse("2026-12-04T12:00:00Z");
    final List<Duration> esperas = new ArrayList<>();

    @Override
    public synchronized Instant agora() {
        return agora;
    }

    @Override
    public synchronized void esperar(Duration duracao) {
        esperas.add(duracao);
        agora = agora.plus(duracao);
    }
}
