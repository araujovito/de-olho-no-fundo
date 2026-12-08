package br.dev.deolho.fundo.dossie;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * A leitura de cada trecho, feita à mão: que tipo de evento o trecho sustenta (ou nenhum, "-"), a data do fato quando
 * o trecho a diz, a data-base quando o documento não tem data de entrega, o recorte literal do trecho que sustenta o
 * evento e uma observação. Arquivo {@code classificacao-trechos.csv}, separado por ponto e vírgula:
 *
 * <pre>chave;documento;ordem;tipo;data_fato;data_base;recorte;observacao</pre>
 *
 * {@code ordem} é a posição do trecho entre os trechos do mesmo documento para o mesmo devedor (1 para o primeiro).
 * Um trecho pode sustentar mais de um evento (uma linha por tipo). Linha que começa com {@code #} é comentário.
 */
public record Classificacao(
        String chave,
        long documentoId,
        int ordem,
        TipoEvento tipo,
        LocalDate dataFato,
        LocalDate dataBase,
        String recorte,
        String observacao) {

    static final String CABECALHO = "chave;documento;ordem;tipo;data_fato;data_base;recorte;observacao";

    public Classificacao {
        if (ordem < 1) throw new IllegalArgumentException("Ordem começa em 1: " + chave + " " + documentoId);
        if (tipo == null && (observacao == null || observacao.isBlank()))
            throw new IllegalArgumentException(
                    "Trecho sem evento precisa do motivo na observação: " + chave + " " + documentoId);
    }

    /** Sem tipo: o trecho foi lido e não sustenta evento de crédito. */
    public boolean semEvento() {
        return tipo == null;
    }

    public static List<Classificacao> ler(String csv) {
        var linhas = csv.replace("\r", "").split("\n");
        if (linhas.length == 0 || !linhas[0].equals(CABECALHO))
            throw new IllegalArgumentException("Cabeçalho esperado: " + CABECALHO);
        var lista = new ArrayList<Classificacao>();
        for (int i = 1; i < linhas.length; i++) {
            var l = linhas[i];
            if (l.isBlank() || l.startsWith("#")) continue;
            var c = l.split(";", -1);
            if (c.length != 8)
                throw new IllegalArgumentException("Linha " + (i + 1) + " com " + c.length + " colunas (esperadas 8)");
            lista.add(new Classificacao(
                    c[0].strip(),
                    Long.parseLong(c[1].strip()),
                    Integer.parseInt(c[2].strip()),
                    c[3].strip().equals("-") ? null : TipoEvento.de(c[3].strip()),
                    data(c[4]),
                    data(c[5]),
                    vazio(c[6]),
                    vazio(c[7])));
        }
        return lista;
    }

    private static LocalDate data(String v) {
        return v.isBlank() ? null : LocalDate.parse(v.strip());
    }

    private static String vazio(String v) {
        return v.isBlank() ? null : v.strip();
    }
}
