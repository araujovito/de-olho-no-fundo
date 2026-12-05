package br.dev.deolho.fundo.fundosnet;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Formato do arquivo baixado, reconhecido pelo conteúdo. O cabeçalho HTTP não serve de prova: uma página de
 * erro ou de manutenção também pode chegar com status 200.
 */
public enum Formato {
    PDF, XML;

    private static final Pattern ELEMENTO = Pattern.compile("^<[a-z_][^>]*>.*", Pattern.DOTALL);

    public static Formato detectar(byte[] conteudo) throws FormatoInesperado {
        if (new String(conteudo, 0, Math.min(5, conteudo.length), StandardCharsets.US_ASCII).equals("%PDF-"))
            return PDF;
        int i = 0;
        // BOM de UTF-8 e espaços antes do prólogo são permitidos pelo XML
        if (conteudo.length >= 3 && (conteudo[0] & 0xFF) == 0xEF && (conteudo[1] & 0xFF) == 0xBB
                && (conteudo[2] & 0xFF) == 0xBF) i = 3;
        while (i < conteudo.length && Character.isWhitespace(conteudo[i])) i++;
        var inicio = new String(conteudo, i, Math.min(256, conteudo.length - i), StandardCharsets.ISO_8859_1)
                .toLowerCase(Locale.ROOT);
        // HTML começa com "<" como o XML; é a forma típica de uma página de erro e precisa ser recusada
        if (inicio.startsWith("<!doctype html") || inicio.startsWith("<html"))
            throw new FormatoInesperado("o Fundos.NET devolveu uma página HTML, não o documento");
        if (inicio.startsWith("<?xml") || ELEMENTO.matcher(inicio).matches()) return XML;
        throw new FormatoInesperado("conteúdo não é PDF nem XML (" + conteudo.length + " bytes)");
    }
}
