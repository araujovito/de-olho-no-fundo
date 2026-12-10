package br.dev.deolho.fundo.companhia.governanca;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Leitura de números dos CSVs de governança. Há dois tipos de coluna:
 *
 * <ul>
 *   <li><b>Numérica</b> (montante envolvido, remuneração, quantidade): ponto decimal, como a CVM gera
 *       ({@code 4799169.26}). Vazio é ausente, nunca zero; outra coisa recusa o arquivo.
 *   <li><b>Texto livre</b> (saldo existente, montante de interesse da parte relacionada): a companhia escreve o que
 *       quiser ({@code 4.799.169,26}, {@code 0,00}, {@code Não há}, {@code (488.634,91)}, {@code R$ 52.522.198,45}).
 *       O texto é guardado como veio; o valor só é lido quando o formato é inequívoco: milhar com ponto e duas casas
 *       com vírgula, ou só vírgula decimal, ou um inteiro sem separador. Parênteses, moeda, ponto sem vírgula
 *       ({@code 1.234} pode ser mil e duzentos ou um inteiro e uma fração) e palavras ficam sem valor.
 * </ul>
 */
public final class Valores {
    private static final Pattern NUMERICO = Pattern.compile("-?\\d+(\\.\\d+)?");
    private static final Pattern BR_MILHAR = Pattern.compile("\\d{1,3}(\\.\\d{3})+,\\d{1,2}");
    private static final Pattern BR_SIMPLES = Pattern.compile("\\d+,\\d{1,2}");
    private static final Pattern INTEIRO = Pattern.compile("\\d+");

    private Valores() {}

    /** Coluna numérica: {@code null} quando vazia. */
    public static BigDecimal numerico(String campo) {
        if (campo == null || campo.isBlank()) return null;
        var s = campo.strip();
        if (!NUMERICO.matcher(s).matches()) throw new IllegalArgumentException("número inválido: " + campo);
        return new BigDecimal(s);
    }

    /** Texto livre: o valor quando o formato é inequívoco; senão {@code null} (o texto fica guardado ao lado). */
    public static BigDecimal deTexto(String campo) {
        if (campo == null) return null;
        var s = campo.strip();
        if (BR_MILHAR.matcher(s).matches() || BR_SIMPLES.matcher(s).matches())
            return new BigDecimal(s.replace(".", "").replace(',', '.'));
        if (INTEIRO.matcher(s).matches()) return new BigDecimal(s);
        return null;
    }
}
