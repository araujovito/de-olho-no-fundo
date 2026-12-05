package br.dev.deolho.fundo.fundosnet;

import java.time.Duration;
import java.time.Instant;

/**
 * Relógio e espera do coletor. Existe para que os testes confiram o ritmo das chamadas (intervalo mínimo,
 * espera crescente) com um relógio falso, sem dormir de verdade.
 */
public interface Tempo {
    Instant agora();

    void esperar(Duration duracao) throws InterruptedException;

    Tempo SISTEMA = new Tempo() {
        @Override
        public Instant agora() {
            return Instant.now();
        }

        @Override
        public void esperar(Duration duracao) throws InterruptedException {
            if (duracao.isPositive()) Thread.sleep(duracao);
        }
    };
}
