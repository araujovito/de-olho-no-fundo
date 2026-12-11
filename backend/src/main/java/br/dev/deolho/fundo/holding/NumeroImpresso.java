package br.dev.deolho.fundo.holding;

import java.math.BigDecimal;

/**
 * Um número como a Itaúsa imprime nas notas e no relatório: ponto de milhar, vírgula decimal, parênteses para
 * negativo, sinal de menos (inclusive o tipográfico) e o traço "-" das tabelas contábeis.
 *
 * <p>O traço é movimento nulo declarado pela companhia, não ausência: entra como zero nas somas da tabela e continua
 * marcado como traço. Célula vazia é ausência e não tem valor.
 */
public record NumeroImpresso(String impresso, BigDecimal valor, boolean traco) {

    public static NumeroImpresso ler(String texto) {
        var t = texto.strip();
        if (t.isEmpty()) return new NumeroImpresso(t, null, false);
        if (t.equals("-") || t.equals("–")) return new NumeroImpresso(t, BigDecimal.ZERO, true);
        var s = t.endsWith("%") ? t.substring(0, t.length() - 1).strip() : t;
        boolean negativo = false;
        if (s.startsWith("(") && s.endsWith(")")) {
            negativo = true;
            s = s.substring(1, s.length() - 1).strip();
        } else if (s.startsWith("-") || s.startsWith("−")) {
            negativo = true;
            s = s.substring(1).strip();
        }
        if (!s.matches("\\d{1,3}(\\.\\d{3})*(,\\d+)?"))
            throw new IllegalArgumentException("Número impresso fora do padrão: " + texto);
        var valor = new BigDecimal(s.replace(".", "").replace(',', '.'));
        return new NumeroImpresso(t, negativo ? valor.negate() : valor, false);
    }

    public boolean ausente() {
        return valor == null;
    }
}
