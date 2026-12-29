package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.fii.CodigoDoTitulo;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import org.springframework.stereotype.Component;

/**
 * Lê os arquivos anuais de FII da CVM, isolando a classe por CNPJ. A chamada histórica continua restrita ao RURA11.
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

    private static final int ULTIMO_ANO_CABECALHO_LEGADO = 2020;

    record MesFii(
            LocalDate competencia,
            int versao,
            LocalDate entrega,
            String nome,
            String isin,
            BigDecimal pl,
            BigDecimal vpc,
            int cotistas,
            BigDecimal cotasDeclaradas,
            BigDecimal valorAtivo,
            LocalDate dataInformacaoCotistas) {
        MesFii(
                LocalDate competencia,
                int versao,
                LocalDate entrega,
                String nome,
                String isin,
                BigDecimal pl,
                BigDecimal vpc,
                int cotistas,
                long cotas,
                BigDecimal valorAtivo,
                LocalDate dataInformacaoCotistas) {
            this(
                    competencia,
                    versao,
                    entrega,
                    nome,
                    isin,
                    pl,
                    vpc,
                    cotistas,
                    BigDecimal.valueOf(cotas),
                    valorAtivo,
                    dataInformacaoCotistas);
        }

        /** Para consumidores históricos do RURA11; nunca arredonda cotas fracionárias. */
        long cotas() {
            return cotasDeclaradas.longValueExact();
        }
    }

    record LoteMensal(
            String cnpjClasse, List<MesFii> meses, URI fonte, List<String> arquivos, String sha256, Instant coleta) {}

    /**
     * {@code cnpjEmissorInformado} é o texto como veio. A CVM perde o zero à esquerda em parte das linhas
     * (Virgo 08.769.451/0001-08 aparece como 8769451000108); {@code cnpjEmissor} recompõe os 14 dígitos só quando
     * os dígitos verificadores conferem, e fica nulo caso contrário.
     */
    record AtivoFii(
            int ordem,
            String tipo,
            String emissor,
            String cnpjEmissorInformado,
            String cnpjEmissor,
            String emissao,
            String serie,
            String codigoAcao,
            String nomeAtivo,
            LocalDate vencimento,
            BigDecimal quantidade,
            BigDecimal valor,
            int registroCsv) {
        /** Código de CRI/CRA apenas quando o emissor contém exatamente um código reconhecido. */
        Optional<String> codigoTitulo() {
            return Set.of("CRI", "CRA", "CRI/CRA").contains(tipo.toUpperCase(Locale.ROOT))
                    ? CodigoDoTitulo.extrair(emissor)
                    : Optional.empty();
        }
    }

    record TrimestreFii(LocalDate dataReferencia, int versao, LocalDate entrega, String nome, List<AtivoFii> ativos) {
        BigDecimal valorTotal() {
            return ativos.stream().map(AtivoFii::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    record LoteTrimestral(
            String cnpjClasse,
            List<TrimestreFii> trimestres,
            URI fonte,
            List<String> arquivos,
            String sha256,
            Instant coleta) {}

    static final class ClasseAusente extends IOException {
        ClasseAusente(String mensagem) {
            super(mensagem);
        }
    }

    static URI fonteMensal(int ano) {
        return URI.create("https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_" + ano + ".zip");
    }

    static URI fonteTrimestral(int ano) {
        return URI.create(
                "https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_" + ano + ".zip");
    }

    LoteMensal lerMensal(byte[] zip, int ano, Instant coleta) throws IOException {
        return lerMensalFundo(zip, ano, coleta, CNPJ);
    }

    LoteMensal lerMensalFundo(byte[] zip, int ano, Instant coleta, String cnpjInformado) throws IOException {
        return lerMensalFundo(zip, ano, coleta, cnpjInformado, List.of());
    }

    LoteMensal lerMensalFundo(byte[] zip, int ano, Instant coleta, String cnpjInformado, List<YearMonth> competencias)
            throws IOException {
        String cnpj = validarClasse(cnpjInformado);
        var geralNome = "inf_mensal_fii_geral_" + ano + ".csv";
        var complNome = "inf_mensal_fii_complemento_" + ano + ".csv";
        var csv = abrir(zip, geralNome, complNome);
        var geral = Tabela.ler(
                csv.get(geralNome),
                geralNome,
                ano,
                cnpj,
                competencias,
                List.of(
                        "CNPJ_Fundo_Classe",
                        "Data_Referencia",
                        "Versao",
                        "Data_Entrega",
                        "Nome_Fundo_Classe",
                        "Codigo_ISIN"));
        var compl = Tabela.ler(
                csv.get(complNome),
                complNome,
                ano,
                cnpj,
                competencias,
                List.of(
                        "CNPJ_Fundo_Classe",
                        "Data_Referencia",
                        "Versao",
                        "Data_Informacao_Numero_Cotistas",
                        "Total_Numero_Cotistas",
                        "Valor_Ativo",
                        "Patrimonio_Liquido",
                        "Cotas_Emitidas",
                        "Valor_Patrimonial_Cotas"));
        var complementos = compl.porChave();
        var meses = new TreeMap<Chave, MesFii>();
        for (var g : geral.porChave().entrySet()) {
            var c = complementos.remove(g.getKey());
            if (c == null) throw new IOException("Competência sem linha no complemento: " + g.getKey());
            var r = g.getValue();
            try {
                var ref = LocalDate.parse(r.get("Data_Referencia"));
                var entrega = LocalDate.parse(r.get("Data_Entrega"));
                var versao = Integer.parseInt(r.get("Versao"));
                var mes = new MesFii(
                        ref,
                        versao,
                        entrega,
                        r.get("Nome_Fundo_Classe"),
                        vazioNulo(r.get("Codigo_ISIN")),
                        new BigDecimal(c.get("Patrimonio_Liquido")).setScale(2),
                        decimalExato(c.get("Valor_Patrimonial_Cotas"), 16),
                        Integer.parseInt(c.get("Total_Numero_Cotistas")),
                        new BigDecimal(c.get("Cotas_Emitidas")),
                        c.get("Valor_Ativo").isEmpty() ? null : new BigDecimal(c.get("Valor_Ativo")).setScale(2),
                        c.get("Data_Informacao_Numero_Cotistas").isEmpty()
                                ? null
                                : LocalDate.parse(c.get("Data_Informacao_Numero_Cotistas")));
                if (ref.getDayOfMonth() != 1
                        || ref.getYear() != ano
                        || entrega.isBefore(ref)
                        || versao < 1
                        || mes.cotistas() < 0
                        || mes.cotasDeclaradas().signum() < 0
                        || mes.vpc().signum() < 0
                        || mes.nome().isBlank())
                    throw new IllegalArgumentException("Campos fora do recorte ou inválidos");
                if (CNPJ.equals(cnpj)) mes.cotas(); // O contrato histórico RURA11 permanece inteiro.
                meses.put(g.getKey(), mes);
            } catch (RuntimeException e) {
                throw new IOException("Informe mensal FII de " + cnpj + " inválido em " + g.getKey(), e);
            }
        }
        if (!complementos.isEmpty()) throw new IOException("Complemento sem linha no geral: " + complementos.keySet());
        if (meses.isEmpty()) throw new ClasseAusente(cnpj + " não consta no informe mensal FII de " + ano);
        return new LoteMensal(
                cnpj,
                List.copyOf(meses.values()),
                fonteMensal(ano),
                List.of(geralNome, complNome),
                CsvCvm.sha256(zip),
                coleta);
    }

    LoteTrimestral lerTrimestral(byte[] zip, int ano, Instant coleta) throws IOException {
        return lerTrimestralFundo(zip, ano, coleta, CNPJ);
    }

    LoteTrimestral lerTrimestralFundo(byte[] zip, int ano, Instant coleta, String cnpjInformado) throws IOException {
        return lerTrimestralFundo(zip, ano, coleta, cnpjInformado, List.of());
    }

    LoteTrimestral lerTrimestralFundo(
            byte[] zip, int ano, Instant coleta, String cnpjInformado, List<YearMonth> competencias)
            throws IOException {
        String cnpj = validarClasse(cnpjInformado);
        var geralNome = "inf_trimestral_fii_geral_" + ano + ".csv";
        var ativoNome = "inf_trimestral_fii_ativo_" + ano + ".csv";
        var csv = abrir(zip, geralNome, ativoNome);
        var geral = Tabela.ler(
                csv.get(geralNome),
                geralNome,
                ano,
                cnpj,
                competencias,
                List.of("CNPJ_Fundo_Classe", "Data_Referencia", "Versao", "Data_Entrega", "Nome_Fundo_Classe"));
        var ativo = Tabela.ler(
                csv.get(ativoNome),
                ativoNome,
                ano,
                cnpj,
                competencias,
                List.of(
                        "CNPJ_Fundo_Classe",
                        "Data_Referencia",
                        "Versao",
                        "Tipo",
                        "Emissor",
                        "CNPJ_Emissor",
                        "Emissao",
                        "Serie",
                        "Codigo_Acao",
                        "Nome_Ativo",
                        "Data_Vencimento",
                        "Quantidade",
                        "Valor"));
        var ativos = new HashMap<Chave, List<AtivoFii>>();
        for (var r : ativo.linhas()) {
            var chave = Chave.de(r, ativo.nome());
            var lista = ativos.computeIfAbsent(chave, k -> new ArrayList<>());
            try {
                var informado = vazioNulo(r.get("CNPJ_Emissor"));
                if (r.get("Tipo").isBlank()) throw new IllegalArgumentException("Ativo sem tipo");
                lista.add(new AtivoFii(
                        lista.size() + 1,
                        r.get("Tipo"),
                        vazioNulo(r.get("Emissor")),
                        informado,
                        cnpjCompleto(informado),
                        vazioNulo(r.get("Emissao")),
                        vazioNulo(r.get("Serie")),
                        vazioNulo(r.get("Codigo_Acao")),
                        vazioNulo(r.get("Nome_Ativo")),
                        r.get("Data_Vencimento").isEmpty() ? null : LocalDate.parse(r.get("Data_Vencimento")),
                        r.get("Quantidade").isEmpty() ? null : new BigDecimal(r.get("Quantidade")),
                        new BigDecimal(r.get("Valor")),
                        Integer.parseInt(r.get("__registroCsv"))));
            } catch (RuntimeException e) {
                throw new IOException(
                        "Ativo do informe trimestral FII inválido em " + chave + ", linha " + (lista.size() + 1), e);
            }
        }
        var trimestres = new TreeMap<Chave, TrimestreFii>();
        for (var g : geral.porChave().entrySet()) {
            var r = g.getValue();
            try {
                var ref = LocalDate.parse(r.get("Data_Referencia"));
                var entrega = LocalDate.parse(r.get("Data_Entrega"));
                var versao = Integer.parseInt(r.get("Versao"));
                if (ref.getYear() != ano
                        || entrega.isBefore(ref)
                        || versao < 1
                        || r.get("Nome_Fundo_Classe").isBlank())
                    throw new IllegalArgumentException("Campos fora do recorte ou inválidos");
                var lista = ativos.remove(g.getKey());
                trimestres.put(
                        g.getKey(),
                        new TrimestreFii(
                                ref,
                                versao,
                                entrega,
                                r.get("Nome_Fundo_Classe"),
                                lista == null ? List.of() : List.copyOf(lista)));
            } catch (RuntimeException e) {
                throw new IOException("Informe trimestral FII de " + cnpj + " inválido em " + g.getKey(), e);
            }
        }
        if (!ativos.isEmpty()) throw new IOException("Ativos sem informe geral correspondente: " + ativos.keySet());
        if (trimestres.isEmpty()) throw new ClasseAusente(cnpj + " não consta no informe trimestral FII de " + ano);
        return new LoteTrimestral(
                cnpj,
                List.copyOf(trimestres.values()),
                fonteTrimestral(ano),
                List.of(geralNome, ativoNome),
                CsvCvm.sha256(zip),
                coleta);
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

    private static BigDecimal decimalExato(String texto, int escala) {
        var valor = new BigDecimal(texto);
        valor.setScale(escala, java.math.RoundingMode.UNNECESSARY);
        return valor;
    }

    private static String vazioNulo(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    /** Exige uma identidade de classe completa, não o prefixo do ticker nem o CNPJ da gestora. */
    private static String validarClasse(String informado) {
        if (informado == null) throw new IllegalArgumentException("CNPJ da classe obrigatório");
        String digitos = CsvCvm.digitos(informado);
        if (!digitos.matches("[0-9]{14}") || !digitos.equals(cnpjCompleto(informado)))
            throw new IllegalArgumentException("CNPJ da classe inválido");
        return digitos;
    }

    /** A identidade entregue é data + versão numérica, não sua grafia no CSV. */
    private record Chave(LocalDate referencia, int versao) implements Comparable<Chave> {
        static Chave de(Map<String, String> linha, String arquivo) throws IOException {
            try {
                var versao = Integer.parseInt(linha.get("Versao"));
                if (versao < 1) throw new IllegalArgumentException("Versão inválida");
                return new Chave(LocalDate.parse(linha.get("Data_Referencia")), versao);
            } catch (RuntimeException e) {
                throw new IOException(
                        "Data/versão inválida em " + arquivo + ", registro " + linha.get("__registroCsv"), e);
            }
        }

        @Override
        public int compareTo(Chave outra) {
            int data = referencia.compareTo(outra.referencia);
            return data == 0 ? Integer.compare(versao, outra.versao) : data;
        }

        @Override
        public String toString() {
            return referencia + " v" + versao;
        }
    }

    /** CSV filtrado para uma única classe. O registro é a posição lógica no CSV completo (cabeçalho = 1). */
    private record Tabela(String nome, List<Map<String, String>> linhas) {
        static Tabela ler(
                byte[] bytes, String nome, int ano, String cnpj, List<YearMonth> competencias, List<String> campos)
                throws IOException {
            var registros = CsvCvm.separar(CsvCvm.texto(bytes));
            if (registros.isEmpty() || (registros.size() == 1 && nome.contains("_geral_")))
                throw new IOException("CSV sem registros: " + nome);
            var posicoesColunas = new HashMap<String, Integer>();
            var header = registros.getFirst();
            for (int i = 0; i < header.size(); i++) {
                var coluna = normalizarColuna(header.get(i), ano);
                if (posicoesColunas.putIfAbsent(coluna, i) != null)
                    throw new IOException("Coluna repetida ou ambígua no cabeçalho: " + nome + " / " + coluna);
            }
            if (!posicoesColunas.keySet().containsAll(campos)) throw new IOException("Cabeçalho incompatível: " + nome);
            int iCnpj = posicoesColunas.get("CNPJ_Fundo_Classe");
            int iData = posicoesColunas.get("Data_Referencia");
            var meses = competencias.stream().map(YearMonth::toString).collect(java.util.stream.Collectors.toSet());
            var linhas = new ArrayList<Map<String, String>>();
            for (int i = 1; i < registros.size(); i++) {
                var registro = registros.get(i);
                if (registro.size() != header.size())
                    throw new IOException("Linha com número inesperado de colunas em " + nome);
                if (!cnpj.equals(CsvCvm.digitos(registro.get(iCnpj)))) continue;
                String ref = registro.get(iData).strip();
                if (!meses.isEmpty() && ref.length() >= 7 && !meses.contains(ref.substring(0, 7))) continue;
                var m = new HashMap<String, String>();
                for (var campo : campos)
                    m.put(campo, registro.get(posicoesColunas.get(campo)).strip());
                m.put("__registroCsv", Integer.toString(i + 1));
                linhas.add(m);
            }
            return new Tabela(nome, linhas);
        }

        private static String normalizarColuna(String coluna, int ano) {
            if (ano > ULTIMO_ANO_CABECALHO_LEGADO) return coluna;
            return switch (coluna) {
                case "CNPJ_Fundo" -> "CNPJ_Fundo_Classe";
                case "Nome_Fundo" -> "Nome_Fundo_Classe";
                default -> coluna;
            };
        }

        /** Chave "data vN"; duas linhas com a mesma chave recusam o arquivo, mesmo que iguais. */
        Map<Chave, Map<String, String>> porChave() throws IOException {
            var mapa = new TreeMap<Chave, Map<String, String>>();
            for (var l : linhas) {
                var chave = Chave.de(l, nome);
                if (mapa.put(chave, l) != null) throw new IOException("Linha repetida em " + nome + ": " + chave);
            }
            return mapa;
        }
    }
}
