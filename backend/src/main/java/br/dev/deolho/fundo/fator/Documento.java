package br.dev.deolho.fundo.fator;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

/**
 * O arquivo de onde os pontos saíram: URL oficial, SHA-256 e tamanho dos bytes lidos, data da coleta e licença
 * declarada pela fonte. Lido de um diretório local, a URL continua sendo a oficial e a coleta é a data do arquivo.
 */
public record Documento(String url, String sha256, int tamanho, Instant coletadoEm, String licenca) {
    public Documento {
        if (!url.matches("^https?://.+")) throw new IllegalArgumentException("URL inválida: " + url);
        if (!sha256.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("SHA-256 inválido");
        if (tamanho < 1) throw new IllegalArgumentException("Arquivo vazio: " + url);
    }

    public static Documento de(String url, byte[] bytes, Instant coletadoEm, String licenca) {
        return new Documento(url, sha256(bytes), bytes.length, coletadoEm, licenca);
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
