package br.dev.deolho.fundo.companhia.societario;

import java.math.BigDecimal;

/** Números como a CVM os escreve nos CSVs do FRE: ponto decimal, sem separador de milhar; vazio é ausente. */
final class Numeros {
    private Numeros() {}

    /** O número do campo, ou nulo se o campo veio vazio. Ausente nunca vira zero. */
    static BigDecimal ler(String campo) {
        if (campo == null || campo.isBlank()) return null;
        if (!campo.strip().matches("-?[0-9]+(\\.[0-9]+)?"))
            // o valor não vai na mensagem: na posição acionária, uma coluna deslocada poderia trazer um CPF ao log
            throw new IllegalArgumentException("número inválido");
        return new BigDecimal(campo.strip());
    }

    /** Texto canônico para o resumo do conteúdo: 12.50 e 12.5 são o mesmo número. */
    static String texto(BigDecimal v) {
        return v == null ? "null" : v.stripTrailingZeros().toPlainString();
    }

    static Long inteiro(String campo) {
        if (campo == null || campo.isBlank()) return null;
        return Long.parseLong(campo.strip());
    }
}
