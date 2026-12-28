package br.dev.deolho.fundo.carteira.fii;

import java.util.Optional;

/** API histórica; o formato do código é compartilhado pela leitura e pela conciliação. */
public final class CodigoDoTitulo {
    private CodigoDoTitulo() {}

    public static boolean valido(String codigo) {
        return br.dev.deolho.fundo.carteira.CodigoDoTitulo.valido(codigo);
    }

    public static Optional<String> extrair(String texto) {
        return br.dev.deolho.fundo.carteira.CodigoDoTitulo.extrair(texto);
    }
}
