package br.dev.deolho.fundo;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ResultadoFiiCvm {
    record Chave(String cnpj, LocalDate dataReferencia, int versao) {}

    record Valores(
            BigDecimal resultadoContabilTrimestralReais,
            BigDecimal resultadoFinanceiroTrimestralReais,
            BigDecimal resultadoFinanceiroAcumuladoReais,
            BigDecimal parcelaRendimentoRetidoReais,
            BigDecimal rendimentosDeclaradosReais,
            BigDecimal rendimentosPagosAntecipadamenteReais,
            BigDecimal rendimentoLiquidoAPagarReais) {
        Valores {
            resultadoContabilTrimestralReais = decimal(resultadoContabilTrimestralReais);
            resultadoFinanceiroTrimestralReais = decimal(resultadoFinanceiroTrimestralReais);
            resultadoFinanceiroAcumuladoReais = decimal(resultadoFinanceiroAcumuladoReais);
            parcelaRendimentoRetidoReais = decimal(parcelaRendimentoRetidoReais);
            rendimentosDeclaradosReais = decimal(rendimentosDeclaradosReais);
            rendimentosPagosAntecipadamenteReais = decimal(rendimentosPagosAntecipadamenteReais);
            rendimentoLiquidoAPagarReais = decimal(rendimentoLiquidoAPagarReais);
        }
    }

    record Linha(Chave chave, Valores valores, int registro) {}

    record Lote(URI url, String nomeCsv, String sha256, Instant coleta, Map<String, List<Linha>> classes) {}

    private static final List<String> CAMPOS = List.of(
            "CNPJ_Fundo_Classe",
            "Data_Referencia",
            "Versao",
            "Resultado_Trimestral_Liquido_Contabil",
            "Resultado_Trimestral_Liquido_Financeiro",
            "Resultado_Financeiro_Liquido_Acumulado",
            "Parcela_Rendimento_Retido",
            "Rendimentos_Declarados",
            "Rendimentos_Pagos_Antecipadamente",
            "Rendimento_Liquido_Pagar");

    private ResultadoFiiCvm() {}

    static Lote ler(byte[] zip, int ano, Instant coleta, Set<String> cnpjs) throws IOException {
        if (zip.length > InformeFiiCvm.LIMITE_ZIP) throw new IOException("ZIP acima do limite");
        var nome = "inf_trimestral_fii_resultado_contabil_financeiro_" + ano + ".csv";
        var bytes = CsvCvm.entradas(zip, Set.of(nome), InformeFiiCvm.LIMITE_EXPANDIDO)
                .get(nome);
        if (bytes == null) throw new IOException("CSV de resultados ausente: " + nome);
        var csv = CsvCvm.separar(CsvCvm.texto(bytes));
        if (csv.isEmpty()) throw new IOException("CSV de resultados vazio");
        var cabecalho = csv.getFirst().stream()
                .map(campo -> "CNPJ_Fundo".equals(campo) ? "CNPJ_Fundo_Classe" : campo)
                .toList();
        if (Set.copyOf(cabecalho).size() != cabecalho.size() || !cabecalho.containsAll(CAMPOS))
            throw new IOException("Cabeçalho de resultados divergente");
        var indices = CAMPOS.stream().mapToInt(cabecalho::indexOf).toArray();
        var chaves = new HashSet<Chave>();
        var classes = new LinkedHashMap<String, List<Linha>>();
        for (int i = 1; i < csv.size(); i++) {
            var linha = csv.get(i);
            int registro = i + 1;
            if (linha.size() != cabecalho.size()) throw new IOException("Largura divergente no registro " + registro);
            var cnpj = CsvCvm.digitos(linha.get(indices[0]));
            if (!cnpjs.contains(cnpj)) continue;
            try {
                var data = LocalDate.parse(linha.get(indices[1]).strip());
                int versao = Integer.parseInt(linha.get(indices[2]).strip());
                if (data.getYear() != ano
                        || data.getMonthValue() % 3 != 0
                        || data.getDayOfMonth() != data.lengthOfMonth()
                        || versao < 1) throw new IllegalArgumentException("Competência ou versão inválida");
                var chave = new Chave(cnpj, data, versao);
                if (!chaves.add(chave)) throw new IllegalArgumentException("Chave repetida");
                var valores = new Valores(
                        valor(linha.get(indices[3])),
                        valor(linha.get(indices[4])),
                        valor(linha.get(indices[5])),
                        valor(linha.get(indices[6])),
                        valor(linha.get(indices[7])),
                        valor(linha.get(indices[8])),
                        valor(linha.get(indices[9])));
                classes.computeIfAbsent(cnpj, k -> new ArrayList<>()).add(new Linha(chave, valores, registro));
            } catch (RuntimeException e) {
                throw new IOException(
                        "Resultado trimestral inválido no registro " + registro + ": " + e.getMessage(), e);
            }
        }
        classes.replaceAll((cnpj, linhas) -> List.copyOf(linhas));
        return new Lote(InformeFiiCvm.fonteTrimestral(ano), nome, CsvCvm.sha256(zip), coleta, Map.copyOf(classes));
    }

    private static BigDecimal valor(String entrada) {
        return entrada.isBlank() ? null : new BigDecimal(entrada.strip());
    }

    private static BigDecimal decimal(BigDecimal valor) {
        if (valor == null) return null;
        var normalizado = valor.stripTrailingZeros();
        return normalizado.scale() < 0 ? normalizado.setScale(0) : normalizado;
    }
}
