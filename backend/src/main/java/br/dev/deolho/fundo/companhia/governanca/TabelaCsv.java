package br.dev.deolho.fundo.companhia.governanca;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Percorre um CSV de companhias abertas da CVM (FRE, FCA, CGVN, VLMO e recompras) linha a linha, com o número da linha
 * física (o cabeçalho é a 1). Mesma regra do leitor da DFP ({@code companhia.LinhasCsv}): o separador é só o ponto e
 * vírgula, cada linha física é um registro e uma linha com outro número de colunas recusa o arquivo, em vez de
 * deslocar campos. Os textos livres desses conjuntos (explicação do CGVN, objeto do contrato) não trazem ponto e
 * vírgula nem quebra de linha nos arquivos de 2023 a 2026; a quebra vem escrita como {@code \n} ou {@code # #}.
 */
final class TabelaCsv {
    private TabelaCsv() {}

    /** Campos de um registro, lidos pelo nome da coluna, sem os espaços das pontas. */
    static final class Campos {
        private final Map<String, Integer> indice;
        private String[] valores;

        private Campos(Map<String, Integer> indice) {
            this.indice = indice;
        }

        String get(String coluna) {
            var i = indice.get(coluna);
            if (i == null) throw new IllegalArgumentException("coluna inexistente: " + coluna);
            return valores[i].strip();
        }

        /** O campo, ou {@code null} quando veio vazio. */
        String ouNulo(String coluna) {
            var v = get(coluna);
            return v.isEmpty() ? null : v;
        }
    }

    interface Visitante {
        void linha(int numero, Campos campos);
    }

    static void percorrer(String texto, String arquivo, List<String> obrigatorias, Visitante visitante) {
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
            try {
                visitante.linha(i + 1, campos);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Linha " + (i + 1) + " de " + arquivo + ": " + e.getMessage(), e);
            }
        }
    }
}
