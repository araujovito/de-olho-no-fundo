package br.dev.deolho.fundo.companhia;

/**
 * CNPJ como 14 dígitos. Os arquivos da CVM trazem o CNPJ formatado ({@code 33.000.167/0001-01}), mas em outros
 * conjuntos já perderam o zero à esquerda (docs/fontes.md); aqui o zero é recomposto só quando os dígitos
 * verificadores conferem, e nada além disso é corrigido.
 */
public final class Cnpj {
    private Cnpj() {}

    /** 14 dígitos com os verificadores conferidos, ou {@code null} se o texto não for um CNPJ válido. */
    public static String normalizar(String informado) {
        if (informado == null) return null;
        var d = informado.strip().replaceAll("[./-]", "");
        if (!d.matches("[0-9]{1,14}")) return null;
        d = "0".repeat(14 - d.length()) + d;
        if (d.chars().distinct().count() == 1) return null;
        return d.substring(12).equals(verificadores(d.substring(0, 12))) ? d : null;
    }

    static String verificadores(String base) {
        var s = new StringBuilder(base);
        for (int rodada = 0; rodada < 2; rodada++) {
            int soma = 0;
            for (int i = 0; i < s.length(); i++) {
                int peso = (s.length() + 1 - i) > 9 ? (s.length() + 1 - i) - 8 : (s.length() + 1 - i);
                soma += (s.charAt(i) - '0') * peso;
            }
            int resto = soma % 11;
            s.append(resto < 2 ? 0 : 11 - resto);
        }
        return s.substring(12);
    }
}
