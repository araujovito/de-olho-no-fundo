package br.dev.deolho.fundo.fator;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Um valor de uma série de fator externo, como saiu da fonte.
 *
 * @param periodo     o período como a fonte escreve ({@code SON 2026}, {@code 2026M11}, {@code 2025/26 · 12º LEV})
 * @param referencia  data usada para ordenar e filtrar; a regra de cada série está em docs/fatores-externos.md
 * @param recorte     o que separa valores da mesma série no mesmo período (UF, UF · produto · safra, emissão); vazio
 *                    quando não há
 * @param rotulo      classificação objetiva, quando a série tem (a fase do ENSO pelo limiar oficial); senão nulo
 * @param observacoes quantas observações da fonte entram no valor, quando ele é uma média calculada aqui; senão nulo
 */
public record Ponto(
        String periodo, LocalDate referencia, String recorte, BigDecimal valor, String rotulo, Integer observacoes) {
    public Ponto {
        Objects.requireNonNull(periodo);
        Objects.requireNonNull(referencia);
        Objects.requireNonNull(recorte);
        Objects.requireNonNull(valor);
        if (periodo.isBlank()) throw new IllegalArgumentException("Período vazio");
        if (!recorte.equals(recorte.strip())) throw new IllegalArgumentException("Recorte com espaço nas pontas");
        if (observacoes != null && observacoes < 1) throw new IllegalArgumentException("Observações < 1");
    }

    static Ponto publicado(String periodo, LocalDate referencia, String recorte, BigDecimal valor, String rotulo) {
        return new Ponto(periodo, referencia, recorte, valor, rotulo, null);
    }
}
