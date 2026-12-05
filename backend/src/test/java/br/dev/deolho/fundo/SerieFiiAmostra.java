package br.dev.deolho.fundo;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/**
 * ZIPs montados a partir de recortes dos CSVs oficiais de 2025 (src/test/resources/cvm-fii): cabeçalho real,
 * uma linha real de outro fundo e as linhas reais do RURA11 (mensal: abr e mai/2025; trimestral: 31/03/2025,
 * só os cinco primeiros ativos). Os arquivos completos ficam fora do Git.
 */
final class SerieFiiAmostra {
    static final String MENSAL_GERAL = "inf_mensal_fii_geral_2025.csv";
    static final String MENSAL_COMPLEMENTO = "inf_mensal_fii_complemento_2025.csv";
    static final String TRIMESTRAL_GERAL = "inf_trimestral_fii_geral_2025.csv";
    static final String TRIMESTRAL_ATIVO = "inf_trimestral_fii_ativo_2025.csv";

    static byte[] recorte(String nome) throws IOException {
        try (var in = SerieFiiAmostra.class.getResourceAsStream("/cvm-fii/" + nome)) {
            return Objects.requireNonNull(in, nome).readAllBytes();
        }
    }

    static byte[] mensal() throws IOException { return zip(MENSAL_GERAL, MENSAL_COMPLEMENTO); }

    static byte[] trimestral() throws IOException { return zip(TRIMESTRAL_GERAL, TRIMESTRAL_ATIVO); }

    static byte[] zip(String... nomes) throws IOException {
        var arquivos = new LinkedHashMap<String, byte[]>();
        for (var nome : nomes) arquivos.put(nome, recorte(nome));
        return zip(arquivos);
    }

    static byte[] zip(Map<String, byte[]> arquivos) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (var a : arquivos.entrySet()) {
                zip.putNextEntry(new ZipEntry(a.getKey()));
                zip.write(a.getValue());
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    /** O recorte com as linhas que contêm {@code trecho} removidas. */
    static byte[] semLinha(String nome, String trecho) throws IOException {
        var texto = new String(recorte(nome), "windows-1252");
        var linhas = texto.split("\r\n");
        var sb = new StringBuilder();
        for (var l : linhas) if (!l.contains(trecho)) sb.append(l).append("\r\n");
        return sb.toString().getBytes("windows-1252");
    }
}
