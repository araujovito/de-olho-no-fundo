package br.dev.deolho.fundo;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/**
 * Leitura comum aos arquivos abertos da CVM: ZIP com CSVs separados por ponto e vírgula, ora em UTF-8,
 * ora em latin-1. Os limites barram arquivo inesperado antes de ele ocupar a memória toda.
 */
final class CsvCvm {
    private CsvCvm() {}

    /** Devolve só as entradas pedidas; outra entrada é lida e descartada, mas conta para o limite total. */
    static Map<String, byte[]> entradas(byte[] zip, Set<String> nomes, int limiteTotal) throws IOException {
        var encontradas = new HashMap<String, byte[]>();
        long total = 0;
        try (var entrada = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry e;
            while ((e = entrada.getNextEntry()) != null) {
                byte[] bytes = entrada.readNBytes((int) Math.min(Integer.MAX_VALUE - 8L, limiteTotal - total + 1));
                total += bytes.length;
                if (total > limiteTotal) throw new IOException("ZIP expandido acima do limite");
                if (!e.isDirectory() && nomes.contains(e.getName())) {
                    if (encontradas.putIfAbsent(e.getName(), bytes) != null)
                        throw new IOException("CSV duplicado no ZIP: " + e.getName());
                }
                entrada.closeEntry();
            }
        }
        return encontradas;
    }

    static String texto(byte[] csv) {
        String texto;
        try {
            texto = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(csv)).toString();
        } catch (CharacterCodingException e) {
            texto = new String(csv, Charset.forName("windows-1252"));
        }
        return texto.startsWith("﻿") ? texto.substring(1) : texto;
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String digitos(String cnpj) { return cnpj.replaceAll("[./-]", "").strip(); }

    static List<List<String>> separar(String t) throws IOException {
        List<List<String>> linhas = new ArrayList<>();
        List<String> linha = new ArrayList<>();
        var campo = new StringBuilder();
        boolean aspas = false, fechou = false;
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            if (aspas) {
                if (ch != '"') campo.append(ch);
                else if (i + 1 < t.length() && t.charAt(i + 1) == '"') { campo.append('"'); i++; }
                else { aspas = false; fechou = true; }
            } else if (ch == ';' || ch == '\r' || ch == '\n') {
                linha.add(campo.toString()); campo.setLength(0); fechou = false;
                if (ch != ';') {
                    if (ch == '\r' && i + 1 < t.length() && t.charAt(i + 1) == '\n') i++;
                    if (linha.size() > 1 || !linha.getFirst().isBlank()) linhas.add(linha);
                    linha = new ArrayList<>();
                }
            } else if (ch == '"' && campo.isEmpty() && !fechou) {
                aspas = true;
            } else {
                if (fechou || ch == '"') throw new IOException("Aspas fora do padrão CSV");
                campo.append(ch);
            }
        }
        if (aspas) throw new IOException("Campo CSV sem fechamento");
        if (!linha.isEmpty() || !campo.isEmpty() || fechou) {
            linha.add(campo.toString());
            linhas.add(linha);
        }
        return linhas;
    }
}
