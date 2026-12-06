package br.dev.deolho.fundo.companhia;

import java.math.BigDecimal;

/**
 * Um número calculado a partir dos informados, rotulado como cálculo: não está em nenhuma linha da DFP.
 * {@code valor} só existe quando {@code situacao} é {@code CALCULADO}.
 */
public record Calculo(Situacao situacao, BigDecimal valor, String formula, String motivo) {
    public enum Situacao {
        CALCULADO,
        NAO_SE_APLICA,
        INCOMPLETO
    }
}
