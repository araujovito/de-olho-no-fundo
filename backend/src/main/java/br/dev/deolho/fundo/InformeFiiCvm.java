package br.dev.deolho.fundo;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Lê os arquivos anuais da CVM do período em que o RURA11 reportava como FII (fev/2022 a mai/2025).
 *
 * <p>O informe mensal vem em dois CSVs do mesmo ZIP: {@code geral} (versão, data de entrega, nome, ISIN) e
 * {@code complemento} (PL, cota patrimonial, cotistas). Uma observação só existe quando as duas linhas da
 * mesma competência e versão estão presentes; uma sem a outra recusa o arquivo, para nunca formar um mês
 * com metade dos campos. O informe trimestral junta {@code geral} (entrega) e {@code ativo} (carteira ativo a
 * ativo, na ordem do arquivo). Um trimestre entregue sem ativo listado fica com zero posições, e a leitura não
 * conclui que a carteira era vazia.
 */
@Component
class InformeFiiCvm {
    static final String CNPJ = InformeCvm.CNPJ;
    /** ZIP anual: em dez/2026 o maior tinha 2,6 MB comprimido e 19 MB expandido. */
    static final int LIMITE_ZIP = 16 * 1024 * 1024;
    static final int LIMITE_EXPANDIDO = 96 * 1024 * 1024;

    record MesFii(LocalDate competencia, int versao, LocalDate entrega, String nome, String isin,
                  BigDecimal pl, BigDecimal vpc, int cotistas, long cotas, BigDecimal valorAtivo,
                  LocalDate dataInformacaoCotistas) {}
    record LoteMensal(List<MesFii> meses, URI fonte, List<String> arquivos, String sha256, Instant coleta) {}

    /**
     * {@code cnpjEmissorInformado} é o texto como veio. A CVM perde o zero à esquerda em parte das linhas
     * (Virgo 08.769.451/0001-08 aparece como 8769451000108); {@code cnpjEmissor} recompõe os 14 dígitos só quando
     * os dígitos verificadores conferem, e fica nulo caso contrário.
     */
    record AtivoFii(int ordem, String tipo, String emissor, String cnpjEmissorInformado, String cnpjEmissor,
                    String emissao, String serie,
                    String codigoAcao, String nomeAtivo, LocalDate vencimento, BigDecimal quantidade,
                    BigDecimal valor) {}
    record TrimestreFii(LocalDate dataReferencia, int versao, LocalDate entrega, String nome, List<AtivoFii> ativos) {
        BigDecimal valorTotal() {
            return ativos.stream().map(AtivoFii::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }
    record LoteTrimestral(List<TrimestreFii> trimestres, URI fonte, List<String> arquivos, String sha256,
                          Instant coleta) {}

    static URI fonteMensal(int ano) {
        return URI.create("https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_" + ano + ".zip");
    }

    static URI fonteTrimestral(int ano) {
        return URI.create("https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_"
                + ano + ".zip");
    }

    LoteMensal lerMensal(byte[] zip, int ano, Instant coleta) throws IOException {
        var geralNome = "inf_mensal_fii_geral_" + ano + ".csv";
        var complNome = "inf_mensal_fii_complemento_" + ano + ".csv";
        var csv = abrir(zip, geralNome, complNome);
        var geral = Tabela.ler(csv.get(geralNome), geralNome, List.of("CNPJ_Fundo_Classe", "Data_Referencia",
                "Versao", "Data_Entrega", "Nome_Fundo_Classe", "Codigo_ISIN"));
        var compl = Tabela.ler(csv.get(complNome), complNome, List.of("CNPJ_Fundo_Classe", "Data_Referencia",
                "Versao", "Data_Informacao_Numero_Cotistas", "Total_Numero_Cotistas", "Valor_Ativo",
                "Patrimonio_Liquido", "Cotas_Emitidas", "Valor_Patrimonial_Cotas"));
        var complementos = compl.porChave();
        var meses = new TreeMap<String, MesFii>();
        for (var g : geral.porChave().entrySet()) {
            var c = complementos.remove(g.getKey());
            if (c == null) throw new IOException("Competência sem linha no complemento: " + g.getKey());
            var r = g.getValue();
            try {
                var ref = LocalDate.parse(r.get("Data_Referencia"));
                var entrega = LocalDate.parse(r.get("Data_Entrega"));
                var versao = Integer.parseInt(r.get("Versao"));
                var mes = new MesFii(ref, versao, entrega, r.get("Nome_Fundo_Classe"), vazioNulo(r.get("Codigo_ISIN")),
                        new BigDecimal(c.get("Patrimonio_Liquido")).setScale(2),
                        new BigDecimal(c.get("Valor_Patrimonial_Cotas")),
                        Integer.parseInt(c.get("Total_Numero_Cotistas")),
                        Long.parseLong(c.get("Cotas_Emitidas")),
                        c.get("Valor_Ativo").isEmpty() ? null : new BigDecimal(c.get("Valor_Ativo")).setScale(2),
                        c.get("Data_Informacao_Numero_Cotistas").isEmpty() ? null
                                : LocalDate.parse(c.get("Data_Informacao_Numero_Cotistas")));
                if (ref.getDayOfMonth() != 1 || ref.getYear() != ano || entrega.isBefore(ref) || versao < 1
                        || mes.cotistas() < 0 || mes.cotas() < 0 || mes.vpc().signum() < 0 || mes.nome().isBlank())
                    throw new IllegalArgumentException("Campos fora do recorte ou inválidos");
                meses.put(g.getKey(), mes);
            } catch (RuntimeException e) {
                throw new IOException("Informe mensal FII do RURA11 inválido em " + g.getKey(), e);
            }
        }
        if (!complementos.isEmpty())
            throw new IOException("Complemento sem linha no geral: " + complementos.keySet());
        if (meses.isEmpty()) throw new IOException("RURA11 não consta no informe mensal FII de " + ano);
        return new LoteMensal(List.copyOf(meses.values()), fonteMensal(ano), List.of(geralNome, complNome),
                CsvCvm.sha256(zip), coleta);
    }

    LoteTrimestral lerTrimestral(byte[] zip, int ano, Instant coleta) throws IOException {
        var geralNome = "inf_trimestral_fii_geral_" + ano + ".csv";
        var ativoNome = "inf_trimestral_fii_ativo_" + ano + ".csv";
        var csv = abrir(zip, geralNome, ativoNome);
        var geral = Tabela.ler(csv.get(geralNome), geralNome, List.of("CNPJ_Fundo_Classe", "Data_Referencia",
                "Versao", "Data_Entrega", "Nome_Fundo_Classe"));
        var ativo = Tabela.ler(csv.get(ativoNome), ativoNome, List.of("CNPJ_Fundo_Classe", "Data_Referencia",
                "Versao", "Tipo", "Emissor", "CNPJ_Emissor", "Emissao", "Serie", "Codigo_Acao", "Nome_Ativo",
                "Data_Vencimento", "Quantidade", "Valor"));
        var ativos = new HashMap<String, List<AtivoFii>>();
        for (var r : ativo.doRura11()) {
            var chave = r.get("Data_Referencia") + " v" + r.get("Versao");
            var lista = ativos.computeIfAbsent(chave, k -> new ArrayList<>());
            try {
                var informado = vazioNulo(r.get("CNPJ_Emissor"));
                if (r.get("Tipo").isBlank()) throw new IllegalArgumentException("Ativo sem tipo");
                lista.add(new AtivoFii(lista.size() + 1, r.get("Tipo"), vazioNulo(r.get("Emissor")), informado,
                        cnpjCompleto(informado),
                        vazioNulo(r.get("Emissao")), vazioNulo(r.get("Serie")), vazioNulo(r.get("Codigo_Acao")),
                        vazioNulo(r.get("Nome_Ativo")),
                        r.get("Data_Vencimento").isEmpty() ? null : LocalDate.parse(r.get("Data_Vencimento")),
                        r.get("Quantidade").isEmpty() ? null : new BigDecimal(r.get("Quantidade")),
                        new BigDecimal(r.get("Valor"))));
            } catch (RuntimeException e) {
                throw new IOException("Ativo do informe trimestral FII inválido em " + chave + ", linha "
                        + (lista.size() + 1), e);
            }
        }
        var trimestres = new TreeMap<String, TrimestreFii>();
        for (var g : geral.porChave().entrySet()) {
            var r = g.getValue();
            try {
                var ref = LocalDate.parse(r.get("Data_Referencia"));
                var entrega = LocalDate.parse(r.get("Data_Entrega"));
                var versao = Integer.parseInt(r.get("Versao"));
                if (ref.getYear() != ano || entrega.isBefore(ref) || versao < 1 || r.get("Nome_Fundo_Classe").isBlank())
                    throw new IllegalArgumentException("Campos fora do recorte ou inválidos");
                var lista = ativos.remove(g.getKey());
                trimestres.put(g.getKey(), new TrimestreFii(ref, versao, entrega, r.get("Nome_Fundo_Classe"),
                        lista == null ? List.of() : List.copyOf(lista)));
            } catch (RuntimeException e) {
                throw new IOException("Informe trimestral FII do RURA11 inválido em " + g.getKey(), e);
            }
        }
        if (!ativos.isEmpty()) throw new IOException("Ativos sem informe geral correspondente: " + ativos.keySet());
        if (trimestres.isEmpty()) throw new IOException("RURA11 não consta no informe trimestral FII de " + ano);
        return new LoteTrimestral(List.copyOf(trimestres.values()), fonteTrimestral(ano), List.of(geralNome, ativoNome),
                CsvCvm.sha256(zip), coleta);
    }

    private static Map<String, byte[]> abrir(byte[] zip, String... nomes) throws IOException {
        if (zip.length > LIMITE_ZIP) throw new IOException("ZIP acima do limite");
        var csv = CsvCvm.entradas(zip, Set.of(nomes), LIMITE_EXPANDIDO);
        for (var nome : nomes) if (!csv.containsKey(nome)) throw new IOException("CSV não localizado: " + nome);
        return csv;
    }

    /** 14 dígitos com os verificadores conferidos; aceita a perda de zeros à esquerda, nada além disso. */
    static String cnpjCompleto(String informado) {
        if (informado == null) return null;
        var d = CsvCvm.digitos(informado);
        if (!d.matches("[0-9]{1,14}")) return null;
        d = "0".repeat(14 - d.length()) + d;
        return d.chars().distinct().count() > 1 && d.substring(12).equals(verificadores(d.substring(0, 12))) ? d : null;
    }

    private static String verificadores(String base) {
        var s = base;
        for (int rodada = 0; rodada < 2; rodada++) {
            int soma = 0;
            for (int i = 0; i < s.length(); i++) {
                int peso = (s.length() + 1 - i) > 9 ? (s.length() + 1 - i) - 8 : (s.length() + 1 - i);
                soma += (s.charAt(i) - '0') * peso;
            }
            int resto = soma % 11;
            s += resto < 2 ? 0 : 11 - resto;
        }
        return s.substring(12);
    }

    private static String vazioNulo(String s) { return s == null || s.isBlank() ? null : s; }

    /** Um CSV da CVM com as colunas pedidas, já filtrado para o RURA11. Colunas extras são ignoradas. */
    private record Tabela(String nome, List<Map<String, String>> linhas) {
        static Tabela ler(byte[] bytes, String nome, List<String> campos) throws IOException {
            var registros = CsvCvm.separar(CsvCvm.texto(bytes));
            if (registros.isEmpty()) throw new IOException("CSV vazio: " + nome);
            var header = registros.getFirst();
            if (!header.containsAll(campos) || new HashSet<>(header).size() != header.size())
                throw new IOException("Cabeçalho incompatível: " + nome);
            int iCnpj = header.indexOf("CNPJ_Fundo_Classe");
            var linhas = new ArrayList<Map<String, String>>();
            for (var registro : registros.subList(1, registros.size())) {
                if (registro.size() != header.size())
                    throw new IOException("Linha com número inesperado de colunas em " + nome);
                if (!CNPJ.equals(CsvCvm.digitos(registro.get(iCnpj)))) continue;
                var m = new HashMap<String, String>();
                for (var campo : campos) m.put(campo, registro.get(header.indexOf(campo)).strip());
                linhas.add(m);
            }
            return new Tabela(nome, linhas);
        }

        List<Map<String, String>> doRura11() { return linhas; }

        /** Chave "data vN"; duas linhas com a mesma chave recusam o arquivo, mesmo que iguais. */
        Map<String, Map<String, String>> porChave() throws IOException {
            var mapa = new TreeMap<String, Map<String, String>>();
            for (var l : linhas) {
                var chave = l.get("Data_Referencia") + " v" + l.get("Versao");
                if (mapa.put(chave, l) != null) throw new IOException("Linha repetida em " + nome + ": " + chave);
            }
            return mapa;
        }
    }
}
