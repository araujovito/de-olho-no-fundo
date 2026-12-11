package br.dev.deolho.fundo.companhia;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Percorre um CSV de companhias abertas da CVM linha a linha, com o número da linha física (o cabeçalho é a 1).
 *
 * <p>Esses arquivos não seguem o padrão de aspas do CSV: há aspas soltas dentro do campo, sem campo entre aspas
 * (DFP 2025, BRF, conta 1.01.02.01.03: {@code Títulos - valor justo ... ("VJORA")}; cadastro: {@code sala "I"}).
 * Por isso o separador é só o ponto e vírgula e cada linha física é um registro; uma linha com outro número de
 * colunas recusa o arquivo, em vez de deslocar campos.
 *
 * <p>Público para os leitores dos subpacotes (o FRE, em {@code companhia.societario}).
 */
public final class LinhasCsv {
    private LinhasCsv() {}

    /** Campos de um registro, lidos pelo nome da coluna. */
    public static final class Campos {
        private final Map<String, Integer> indice;
        private String[] valores;

        private Campos(Map<String, Integer> indice) {
            this.indice = indice;
        }

        public String get(String coluna) {
            return valores[indice.get(coluna)].strip();
        }
    }

    public interface Visitante {
        void linha(int numero, Campos campos);
    }

    public static void percorrer(String texto, String arquivo, List<String> obrigatorias, Visitante visitante) {
        var linhas = texto.split("\r?\n", -1);
        if (linhas.length == 0 || linhas[0].isBlank()) throw new IllegalArgumentException("CSV vazio: " + arquivo);
        var cabecalho = linhas[0].split(";", -1);
        var indice = new HashMap<String, Integer>();
        for (int i = 0; i < cabecalho.length; i++) {
            if (indice.put(cabecalho[i].strip(), i) != null)
                throw new IllegalArgumentException("Coluna repetida em " + arquivo + ": " + cabecalho[i]);
        }
        for (var coluna : obrigatorias)
            if (!indice.containsKey(coluna))
                throw new IllegalArgumentException("Cabeçalho de " + arquivo + " sem a coluna " + coluna);
        var campos = new Campos(indice);
        for (int i = 1; i < linhas.length; i++) {
            if (linhas[i].isEmpty()) continue;
            var valores = linhas[i].split(";", -1);
            if (valores.length != cabecalho.length)
                throw new IllegalArgumentException("Linha " + (i + 1) + " de " + arquivo + " tem " + valores.length
                        + " colunas; o cabeçalho tem " + cabecalho.length);
            campos.valores = valores;
            visitante.linha(i + 1, campos);
        }
    }
}
