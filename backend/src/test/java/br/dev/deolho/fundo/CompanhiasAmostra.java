package br.dev.deolho.fundo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * ZIPs da DFP montados com os recortes reais de src/test/resources/cvm-cia (ver o README de lá), com os nomes que os
 * CSVs têm no ZIP da CVM.
 */
final class CompanhiasAmostra {
    static final String PETROBRAS = "33000167000101";
    static final String BRADESCO = "60746948000112";
    static final String TIM = "02421421000111";
    static final String AERIS = "12528708000107";
    /** Data da coleta do recorte, gravada sem fuso: o ZIP sai igual em qualquer máquina. */
    private static final java.time.LocalDateTime DATA_FIXA = java.time.LocalDateTime.of(2026, 12, 6, 12, 0);

    private CompanhiasAmostra() {}

    static byte[] recorte(String nome) throws IOException {
        try (var in = CompanhiasAmostra.class.getResourceAsStream("/cvm-cia/" + nome)) {
            return Objects.requireNonNull(in, nome).readAllBytes();
        }
    }

    static byte[] cadastro() throws IOException {
        return recorte("cad_cia_aberta.csv");
    }

    static Map<String, byte[]> arquivosDfp(int ano) throws IOException {
        var arquivos = new LinkedHashMap<String, byte[]>();
        arquivos.put("dfp_cia_aberta_" + ano + ".csv", recorte("dfp_cia_aberta_" + ano + ".csv"));
        for (var d : new String[] {"BPA", "BPP", "DRE"})
            for (var b : new String[] {"con", "ind"}) {
                var nome = "dfp_cia_aberta_" + d + "_" + b + "_" + ano + ".csv";
                arquivos.put(nome, recorte(nome));
            }
        // um CSV que a camada larga não usa, como os da DFC e da DVA no ZIP real
        arquivos.put("dfp_cia_aberta_DVA_con_" + ano + ".csv", "CNPJ_CIA;X\r\n".getBytes());
        return arquivos;
    }

    static byte[] dfp(int ano) throws IOException {
        return zip(arquivosDfp(ano));
    }

    static Map<String, byte[]> arquivosItr(int ano) throws IOException {
        var arquivos = new LinkedHashMap<String, byte[]>();
        arquivos.put("itr_cia_aberta_" + ano + ".csv", recorte("itr_cia_aberta_" + ano + ".csv"));
        for (var d : new String[] {"BPA", "BPP", "DRE"})
            for (var b : new String[] {"con", "ind"}) {
                var nome = "itr_cia_aberta_" + d + "_" + b + "_" + ano + ".csv";
                arquivos.put(nome, recorte(nome));
            }
        // CSVs que a camada larga não usa, como no ZIP real
        arquivos.put("itr_cia_aberta_DVA_con_" + ano + ".csv", "CNPJ_CIA;X\r\n".getBytes());
        arquivos.put("itr_cia_aberta_parecer_" + ano + ".csv", "CNPJ_CIA;X\r\n".getBytes());
        return arquivos;
    }

    static byte[] itr(int ano) throws IOException {
        return zip(arquivosItr(ano));
    }

    static byte[] ipe(int ano) throws IOException {
        return zip(Map.of("ipe_cia_aberta_" + ano + ".csv", recorte("ipe_cia_aberta_" + ano + ".csv")));
    }

    static byte[] zip(Map<String, byte[]> arquivos) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (var a : arquivos.entrySet()) {
                // data fixa: o mesmo recorte dá sempre o mesmo SHA-256 (as amostras do frontend o citam)
                var entrada = new ZipEntry(a.getKey());
                entrada.setTimeLocal(DATA_FIXA);
                zip.putNextEntry(entrada);
                zip.write(a.getValue());
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
}
