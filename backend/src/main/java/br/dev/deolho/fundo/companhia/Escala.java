package br.dev.deolho.fundo.companhia;

import java.math.BigDecimal;

/** {@code ESCALA_MOEDA} da DFP: o valor da conta vem em reais ou em milhares de reais. */
public enum Escala {
    UNIDADE(BigDecimal.ONE),
    MIL(BigDecimal.valueOf(1000));

    private final BigDecimal fator;

    Escala(BigDecimal fator) {
        this.fator = fator;
    }

    /** O valor como veio, convertido em reais; nada é arredondado. */
    public BigDecimal emReais(BigDecimal valorInformado) {
        return valorInformado.multiply(fator);
    }

    public static Escala de(String informado) {
        return switch (informado) {
            case "MIL" -> MIL;
            case "UNIDADE" -> UNIDADE;
            default -> throw new IllegalArgumentException("Escala desconhecida: " + informado);
        };
    }
}
