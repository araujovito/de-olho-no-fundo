package br.dev.deolho.fundo.fator;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Trimestres móveis do CPC (DJF, JFM, ..., NDJ). Cada um é identificado pelo mês do meio: DJF é janeiro, NDJ é
 * dezembro. No arquivo do CPC o ano que acompanha o trimestre é o do mês do meio ({@code DJF 1950} = dez/1949 a
 * fev/1950; {@code NDJ 2026} = nov/2026 a jan/2027), e a referência gravada é o primeiro dia do mês do meio.
 */
final class Estacao {
    static final List<String> CODIGOS =
            List.of("DJF", "JFM", "FMA", "MAM", "AMJ", "MJJ", "JJA", "JAS", "ASO", "SON", "OND", "NDJ");

    private Estacao() {}

    /** Mês do meio (1 a 12) do trimestre; código desconhecido recusa. */
    static int mesDoMeio(String codigo) {
        int i = CODIGOS.indexOf(codigo);
        if (i < 0) throw new IllegalArgumentException("Trimestre móvel desconhecido: " + codigo);
        return i + 1;
    }

    static YearMonth centro(String codigo, int ano) {
        return YearMonth.of(ano, mesDoMeio(codigo));
    }

    static LocalDate referencia(String codigo, int ano) {
        return centro(codigo, ano).atDay(1);
    }

    static String codigo(YearMonth centro) {
        return CODIGOS.get(centro.getMonthValue() - 1);
    }
}
