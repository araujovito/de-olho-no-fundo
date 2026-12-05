package br.dev.deolho.fundo.carteira.conciliacao;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.YearMonth;
import java.util.Locale;

/** Números na redação das evidências e divergências, como um leitor brasileiro os escreve. */
final class Formato {
    private static final DecimalFormatSymbols BR = DecimalFormatSymbols.getInstance(Locale.of("pt", "BR"));

    private static final String[] MESES = {
        "jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"
    };

    private Formato() {}

    /** Competência como se lê no texto: "set/2026". */
    static String competencia(YearMonth competencia) {
        return MESES[competencia.getMonthValue() - 1] + "/" + competencia.getYear();
    }

    /** Valor do relatório com as casas que ele imprimiu: "R$ 19,4 mi". */
    static String milhoes(BigDecimal milhoes) {
        return "R$ " + numero(milhoes, Math.max(1, milhoes.scale())) + " mi";
    }

    /** Valor da CDA (em reais) em milhões com duas casas: "R$ 27,77 mi". */
    static String reaisEmMilhoes(BigDecimal reais) {
        return "R$ " + numero(reais.movePointLeft(6), 2) + " mi";
    }

    static String percentual(BigDecimal valor) {
        return numero(valor, Math.max(0, valor.scale())) + "%";
    }

    static String percentual(BigDecimal valor, int casas) {
        return numero(valor, casas) + "%";
    }

    static String numero(BigDecimal valor, int casas) {
        var padrao = new StringBuilder("#,##0");
        if (casas > 0) padrao.append('.').append("0".repeat(casas));
        return new DecimalFormat(padrao.toString(), BR).format(valor.setScale(casas, RoundingMode.HALF_UP));
    }
}
