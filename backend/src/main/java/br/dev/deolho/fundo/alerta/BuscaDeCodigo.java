package br.dev.deolho.fundo.alerta;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Procura um código de ativo num texto e devolve um trecho curto em volta da primeira ocorrência.
 *
 * <p>O código precisa aparecer inteiro: {@code CRA022007KK} não casa com {@code CRA022007KK2} nem com
 * {@code XCRA022007KK}. Maiúsculas e minúsculas não importam. Um código partido em duas linhas pelo PDF, ou com hífen
 * no meio, não é encontrado; essa limitação está em {@code docs/alertas.md}.
 */
public final class BuscaDeCodigo {
    /** Caracteres de cada lado da ocorrência, antes de ajustar para não cortar palavra. */
    static final int CONTEXTO = 140;

    private BuscaDeCodigo() {}

    /**
     * @param trecho      o texto em volta da primeira ocorrência, com reticências onde foi cortado
     * @param ocorrencias quantas vezes o código aparece no documento
     */
    public record Ocorrencia(String trecho, int ocorrencias) {}

    public static Optional<Ocorrencia> procurar(String texto, String codigo) {
        var padrao = Pattern.compile(
                "(?<![A-Za-z0-9])" + Pattern.quote(codigo.toUpperCase(Locale.ROOT)) + "(?![A-Za-z0-9])",
                Pattern.CASE_INSENSITIVE);
        var m = padrao.matcher(texto);
        if (!m.find()) return Optional.empty();
        int inicio = m.start(), fim = m.end(), ocorrencias = 1;
        while (m.find()) ocorrencias++;
        return Optional.of(new Ocorrencia(trecho(texto, inicio, fim), ocorrencias));
    }

    /** Até {@link #CONTEXTO} caracteres de cada lado, recuando até um espaço para não começar nem terminar no meio de palavra. */
    static String trecho(String texto, int inicio, int fim) {
        int de = Math.max(0, inicio - CONTEXTO);
        if (de > 0) {
            int espaco = texto.indexOf(' ', de);
            if (espaco >= 0 && espaco < inicio) de = espaco + 1;
        }
        int ate = Math.min(texto.length(), fim + CONTEXTO);
        if (ate < texto.length()) {
            int espaco = texto.lastIndexOf(' ', ate);
            if (espaco >= fim) ate = espaco;
        }
        return (de > 0 ? "…" : "") + texto.substring(de, ate).strip() + (ate < texto.length() ? "…" : "");
    }
}
