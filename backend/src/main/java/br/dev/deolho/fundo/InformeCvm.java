package br.dev.deolho.fundo;

import org.springframework.stereotype.Component;

import java.io.*;
import java.math.BigDecimal;
import java.net.URI;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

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
        byte[] csv = CsvCvm.entradas(bytes, Set.of(arquivo), LIMITE).get(arquivo);
        if (csv == null) throw new IOException("CSV de classe não localizado: " + arquivo);
        var registros = CsvCvm.separar(CsvCvm.texto(csv));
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
        return new Lote(List.copyOf(linhas.values()), fonte(mes), CsvCvm.sha256(bytes), coleta);
    }
}
