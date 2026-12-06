package br.dev.deolho.fundo.companhia;

import java.math.BigDecimal;

/**
 * Dívida bruta e dívida líquida, calculadas a partir dos números informados. Um número ausente nunca vira zero: o
 * cálculo fica incompleto. Onde o plano de contas não tem empréstimos e financiamentos (bancos e seguradoras), os
 * dois cálculos não se aplicam.
 */
public final class Calculos {
    public static final String FORMULA_DIVIDA_BRUTA =
            "Empréstimos e financiamentos circulante (2.01.04) + não circulante (2.02.01)";
    public static final String FORMULA_DIVIDA_LIQUIDA = "Dívida bruta − caixa e equivalentes de caixa";

    private Calculos() {}

    public static Calculo dividaBruta(Plano plano, BigDecimal circulante, BigDecimal naoCirculante) {
        if (naoSeAplica(plano)) return naoSeAplica(FORMULA_DIVIDA_BRUTA, plano);
        if (circulante == null || naoCirculante == null)
            return new Calculo(
                    Calculo.Situacao.INCOMPLETO,
                    null,
                    FORMULA_DIVIDA_BRUTA,
                    "Empréstimos e financiamentos " + (circulante == null ? "circulante" : "não circulante")
                            + " não informado.");
        return new Calculo(Calculo.Situacao.CALCULADO, circulante.add(naoCirculante), FORMULA_DIVIDA_BRUTA, null);
    }

    public static Calculo dividaLiquida(
            Plano plano, BigDecimal circulante, BigDecimal naoCirculante, BigDecimal caixa) {
        if (naoSeAplica(plano)) return naoSeAplica(FORMULA_DIVIDA_LIQUIDA, plano);
        var bruta = dividaBruta(plano, circulante, naoCirculante);
        if (bruta.situacao() != Calculo.Situacao.CALCULADO)
            return new Calculo(Calculo.Situacao.INCOMPLETO, null, FORMULA_DIVIDA_LIQUIDA, bruta.motivo());
        if (caixa == null)
            return new Calculo(
                    Calculo.Situacao.INCOMPLETO,
                    null,
                    FORMULA_DIVIDA_LIQUIDA,
                    "Caixa e equivalentes de caixa não informado.");
        return new Calculo(Calculo.Situacao.CALCULADO, bruta.valor().subtract(caixa), FORMULA_DIVIDA_LIQUIDA, null);
    }

    private static boolean naoSeAplica(Plano plano) {
        return plano.identificado() && !Indicador.EMPRESTIMOS_CIRCULANTE.aplicaSe(plano);
    }

    private static Calculo naoSeAplica(String formula, Plano plano) {
        return new Calculo(
                Calculo.Situacao.NAO_SE_APLICA,
                null,
                formula,
                "O plano de contas de " + plano.nome() + " não tem empréstimos e financiamentos.");
    }
}
