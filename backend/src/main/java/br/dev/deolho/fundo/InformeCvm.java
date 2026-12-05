package br.dev.deolho.fundo;

import org.springframework.stereotype.Component;

import java.io.*;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.security.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.zip.*;

@Component
class InformeCvm {
    static final String CNPJ = "42479593000160";
    static final int LIMITE = 5 * 1024 * 1024;
    static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("uuuuMM", Locale.ROOT);
    private static final List<String> CAMPOS = List.of("CNPJ_Classe", "Nome_Classe", "Data_Referencia",
            "Data_Entrega", "Versao", "Codigo_ISIN", "Patrimonio_Liquido", "Valor_Patrimonial_Cotas",
            "Numero_Cotistas", "Cotas_Emitidas");

    record Linha(String nome, LocalDate competencia, LocalDate entrega, int versao, String isin,
                 BigDecimal pl, BigDecimal vpc, int cotistas, long cotas) {}
    record Lote(List<Linha> linhas, URI fonte, String sha256, Instant coleta) {}

    static URI fonte(YearMonth mes) {
        return URI.create("https://dados.cvm.gov.br/dados/FIAGRO/DOC/INF_MENSAL/DADOS/inf_mensal_fiagro_"
                + MES.format(mes) + ".zip");
    }

    Lote ler(byte[] bytes, YearMonth mes, Instant coleta) throws IOException {
        if (bytes.length > LIMITE) throw new IOException("ZIP acima do limite");
        String arquivo = "inf_mensal_fiagro_" + MES.format(mes) + ".csv";
        byte[] csv = null;
        int total = 0;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                byte[] entrada = zip.readNBytes(LIMITE - total + 1);
                total += entrada.length;
                if (total > LIMITE) throw new IOException("ZIP expandido acima do limite");
                if (!e.isDirectory() && e.getName().equals(arquivo)) {
                    if (csv != null) throw new IOException("CSV mensal duplicado no ZIP");
                    csv = entrada;
                }
                zip.closeEntry();
            }
        }
        if (csv == null) throw new IOException("CSV de classe não localizado: " + arquivo);
        String texto;
        try {
            texto = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(csv)).toString();
        } catch (CharacterCodingException e) {
            texto = new String(csv, Charset.forName("windows-1252"));
        }
        if (texto.startsWith("\uFEFF")) texto = texto.substring(1);
        var registros = separar(texto);
        if (registros.isEmpty()) throw new IOException("CSV vazio");
        var header = registros.getFirst();
        if (!header.containsAll(CAMPOS) || new HashSet<>(header).size() != header.size())
            throw new IOException("Cabeçalho do informe incompatível");

        var linhas = new TreeMap<Integer, Linha>();
        for (var registro : registros.subList(1, registros.size())) {
            if (registro.size() != header.size()) throw new IOException("Linha com número inesperado de colunas");
            if (!CNPJ.equals(registro.get(header.indexOf("CNPJ_Classe")).replaceAll("[./-]", ""))) continue;
            var m = new HashMap<String, String>();
            for (var campo : CAMPOS) m.put(campo, registro.get(header.indexOf(campo)).strip());
            try {
                var ref = LocalDate.parse(m.get("Data_Referencia"));
                var entrega = LocalDate.parse(m.get("Data_Entrega"));
                var versao = Integer.parseInt(m.get("Versao"));
                var cotistas = Integer.parseInt(m.get("Numero_Cotistas"));
                var pl = new BigDecimal(m.get("Patrimonio_Liquido")).setScale(2);
                var vpc = new BigDecimal(m.get("Valor_Patrimonial_Cotas")).setScale(10);
                var cotas = Long.parseLong(m.get("Cotas_Emitidas"));
                if (!ref.equals(mes.atDay(1)) || entrega.isBefore(ref) || versao < 1 || cotistas < 0
                        || vpc.signum() < 0 || cotas < 0 || m.get("Nome_Classe").isBlank()
                        || pl.precision() > 24 || vpc.precision() > 24)
                    throw new IllegalArgumentException("Campos fora do recorte ou inválidos");
                var isin = m.get("Codigo_ISIN");
                var linha = new Linha(m.get("Nome_Classe"), ref, entrega, versao, isin.isEmpty() ? null : isin,
                        pl, vpc, cotistas, cotas);
                var anterior = linhas.putIfAbsent(versao, linha);
                if (anterior != null && !anterior.equals(linha)) throw new IOException("Versão conflitante no CSV");
            } catch (RuntimeException e) {
                throw new IOException("Informe RURA11 inválido em " + mes, e);
            }
        }
        if (linhas.isEmpty()) throw new IOException("RURA11 não consta no arquivo de " + mes);
        try {
            return new Lote(List.copyOf(linhas.values()), fonte(mes),
                    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)), coleta);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<List<String>> separar(String t) throws IOException {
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
