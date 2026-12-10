package br.dev.deolho.fundo.holding;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lê, dos CSVs da CVM já decodificados, só o que o motor da holding usa: o índice do ITR e do FRE (versão, ID,
 * entrega e link), as contas de DRE e DFC de um período e as participações declaradas no FRE.
 *
 * <p>Mesma regra de {@code companhia.LinhasCsv}: os arquivos não seguem o padrão de aspas, então cada linha física é
 * um registro e o separador é só o ponto e vírgula; uma linha com outro número de colunas recusa o arquivo. Fica aqui
 * uma cópia pequena da leitura, e não uma dependência, porque a camada larga lê só até o nível 3 e só BPA, BPP e DRE,
 * e o motor precisa também da DFC.
 */
public final class LeitorCvm {
    private LeitorCvm() {}

    /** Uma entrega do índice ({@code itr_cia_aberta_AAAA.csv}, {@code fre_cia_aberta_AAAA.csv}). */
    public record Entrega(
            String cnpj,
            LocalDate referencia,
            int versao,
            String denominacao,
            String documento,
            LocalDate entregaEm,
            String url,
            String arquivo,
            int linha) {}

    /** Uma conta do exercício {@code ÚLTIMO}, com o período ({@code DT_INI_EXERC}, nulo no balanço). */
    public record Conta(
            String cnpj,
            LocalDate referencia,
            int versao,
            String codigo,
            String descricao,
            BigDecimal valor,
            String escala,
            LocalDate inicio,
            String arquivo,
            int linha) {

        /** Em R$ milhões, sem arredondar (a CVM informa em reais ou em milhares). */
        public BigDecimal emMilhoes() {
            var reais = escala.equals("MIL") ? valor.multiply(BigDecimal.valueOf(1000)) : valor;
            return reais.divide(BigDecimal.valueOf(1_000_000), 6, RoundingMode.UNNECESSARY)
                    .stripTrailingZeros();
        }
    }

    /** Uma linha de {@code fre_cia_aberta_participacao_sociedade}: sociedade e percentual declarado. */
    public record ParticipacaoFre(
            String cnpjCompanhia,
            int versao,
            String documento,
            String razaoSocial,
            String cnpjSociedade,
            BigDecimal percentual,
            String arquivo,
            int linha) {}

    interface Visitante {
        void linha(int numero, Map<String, String> campos);
    }

    static void percorrer(String texto, String arquivo, List<String> obrigatorias, Visitante visitante) {
        var linhas = texto.split("\r?\n", -1);
        if (linhas.length == 0 || linhas[0].isBlank()) throw new IllegalArgumentException("CSV vazio: " + arquivo);
        var cabecalho = linhas[0].split(";", -1);
        for (var c : obrigatorias)
            if (!List.of(cabecalho).contains(c))
                throw new IllegalArgumentException("Cabeçalho de " + arquivo + " sem a coluna " + c);
        for (int i = 1; i < linhas.length; i++) {
            if (linhas[i].isEmpty()) continue;
            var valores = linhas[i].split(";", -1);
            if (valores.length != cabecalho.length)
                throw new IllegalArgumentException("Linha " + (i + 1) + " de " + arquivo + " tem " + valores.length
                        + " colunas; o cabeçalho tem " + cabecalho.length);
            var campos = new HashMap<String, String>();
            for (int c = 0; c < cabecalho.length; c++) campos.put(cabecalho[c].strip(), valores[c].strip());
            visitante.linha(i + 1, campos);
        }
    }

    static String digitos(String cnpj) {
        var d = cnpj.replaceAll("[^0-9]", "");
        return d.length() == 14 ? d : null;
    }

    public static List<Entrega> indice(String texto, String arquivo, Set<String> cnpjs) {
        var lidas = new ArrayList<Entrega>();
        percorrer(
                texto,
                arquivo,
                List.of("CNPJ_CIA", "DT_REFER", "VERSAO", "DENOM_CIA", "ID_DOC", "DT_RECEB", "LINK_DOC"),
                (n, c) -> {
                    var cnpj = digitos(c.get("CNPJ_CIA"));
                    if (cnpj == null || !cnpjs.contains(cnpj)) return;
                    lidas.add(new Entrega(
                            cnpj,
                            LocalDate.parse(c.get("DT_REFER")),
                            Integer.parseInt(c.get("VERSAO")),
                            c.get("DENOM_CIA"),
                            c.get("ID_DOC"),
                            LocalDate.parse(c.get("DT_RECEB")),
                            c.get("LINK_DOC"),
                            arquivo,
                            n));
                });
        return List.copyOf(lidas);
    }

    /** Contas do exercício {@code ÚLTIMO} com data de referência {@code referencia}, das companhias pedidas. */
    public static List<Conta> contas(String texto, String arquivo, Set<String> cnpjs, LocalDate referencia) {
        var lidas = new ArrayList<Conta>();
        percorrer(
                texto,
                arquivo,
                List.of(
                        "CNPJ_CIA",
                        "DT_REFER",
                        "VERSAO",
                        "ESCALA_MOEDA",
                        "ORDEM_EXERC",
                        "CD_CONTA",
                        "DS_CONTA",
                        "VL_CONTA"),
                (n, c) -> {
                    var ordem = c.get("ORDEM_EXERC");
                    if (!ordem.equals("ÚLTIMO") && !ordem.equals("PENÚLTIMO"))
                        throw new IllegalArgumentException("ORDEM_EXERC desconhecida na linha " + n + " de " + arquivo);
                    var cnpj = digitos(c.get("CNPJ_CIA"));
                    if (cnpj == null || !cnpjs.contains(cnpj) || !ordem.equals("ÚLTIMO")) return;
                    var ref = LocalDate.parse(c.get("DT_REFER"));
                    if (!ref.equals(referencia)) return;
                    var escala = c.get("ESCALA_MOEDA");
                    if (!escala.equals("MIL") && !escala.equals("UNIDADE"))
                        throw new IllegalArgumentException("Escala desconhecida na linha " + n + " de " + arquivo);
                    var inicio = c.get("DT_INI_EXERC");
                    lidas.add(new Conta(
                            cnpj,
                            ref,
                            Integer.parseInt(c.get("VERSAO")),
                            c.get("CD_CONTA"),
                            c.get("DS_CONTA"),
                            new BigDecimal(c.get("VL_CONTA")),
                            escala,
                            inicio == null || inicio.isEmpty() ? null : LocalDate.parse(inicio),
                            arquivo,
                            n));
                });
        return List.copyOf(lidas);
    }

    public static List<ParticipacaoFre> participacoesFre(String texto, String arquivo, String cnpjCompanhia) {
        var lidas = new ArrayList<ParticipacaoFre>();
        percorrer(
                texto,
                arquivo,
                List.of("CNPJ_Companhia", "Versao", "ID_Documento", "Razao_Social", "CNPJ", "Participacao_Emissor"),
                (n, c) -> {
                    if (!cnpjCompanhia.equals(digitos(c.get("CNPJ_Companhia")))) return;
                    var pct = c.get("Participacao_Emissor");
                    lidas.add(new ParticipacaoFre(
                            cnpjCompanhia,
                            Integer.parseInt(c.get("Versao")),
                            c.get("ID_Documento"),
                            c.get("Razao_Social"),
                            c.get("CNPJ"),
                            pct.isEmpty() ? null : new BigDecimal(pct),
                            arquivo,
                            n));
                });
        return List.copyOf(lidas);
    }
}
