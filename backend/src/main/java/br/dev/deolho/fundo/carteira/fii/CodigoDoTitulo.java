package br.dev.deolho.fundo.carteira.fii;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Código de registro do título (CRI ou CRA), a chave que o informe trimestral de FII da CVM e o relatório gerencial
 * têm em comum.
 *
 * <p>CRI: dois dígitos do ano, a letra do mês (A = janeiro … L = dezembro) e sete dígitos ("22G0282284"). CRA:
 * "CRA" seguido de oito letras ou dígitos ("CRA02200AB1"). No informe trimestral o código vem dentro do texto do
 * emissor ("OPEA SECURITIZADORA S.A. - CRI - 22G0282284"); no relatório, numa coluna própria.
 */
public final class CodigoDoTitulo {
    private CodigoDoTitulo() {}

    private static final Pattern CODIGO = Pattern.compile("\\d{2}[A-L]\\d{7}|CRA[0-9A-Z]{8}");
    private static final Pattern NO_TEXTO = Pattern.compile("(?<![0-9A-Z])(" + CODIGO.pattern() + ")(?![0-9A-Z])");

    /** Se o texto inteiro é um código de CRI ou de CRA. */
    public static boolean valido(String codigo) {
        return codigo != null && CODIGO.matcher(codigo).matches();
    }

    /**
     * O código dentro de um texto, como o campo Emissor do informe trimestral. Vazio se não houver nenhum ou se houver
     * mais de um: com dois, não há como saber qual é o do título.
     */
    public static Optional<String> extrair(String texto) {
        if (texto == null) return Optional.empty();
        var m = NO_TEXTO.matcher(texto);
        if (!m.find()) return Optional.empty();
        var codigo = m.group(1);
        return m.find() ? Optional.empty() : Optional.of(codigo);
    }
}
