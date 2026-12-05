package br.dev.deolho.fundo.carteira.conciliacao;

import java.util.Arrays;

/**
 * Atribuição ótima entre linhas e colunas de uma matriz de custo (algoritmo húngaro, O(n³)).
 *
 * <p>É genérico: não conhece relatório nem CDA. Recebe uma matriz retangular em que {@code custo[i][j] >= 0} é o
 * custo de ligar a linha {@code i} à coluna {@code j}, e {@link Double#POSITIVE_INFINITY} proíbe o par. Nem toda
 * linha precisa ser ligada. Entre todas as atribuições possíveis, devolve a que:
 * <ol>
 *   <li>liga o <b>maior número</b> de pares (emparelhamento máximo); e,</li>
 *   <li>entre essas, tem o <b>menor custo total</b>.</li>
 * </ol>
 *
 * <p>Por que essa ordem: na conciliação, todo par permitido já passou na tolerância da etapa, então deixar uma
 * linha sem par só para baixar o custo de outra jogaria fora informação. Um casamento guloso (o menor erro
 * primeiro) não garante nenhuma das duas coisas: pode tomar a única coluna que servia a outra linha.
 *
 * <p>Como: a matriz é completada até ficar quadrada ({@code n + m}) com uma "não atribuição" por linha e por
 * coluna, ao custo {@code P}. Com {@code 2P} maior que o custo real de qualquer emparelhamento possível, ligar mais
 * um par sempre compensa, e o mínimo da matriz completa é o mínimo lexicográfico (quantidade, custo). Os pares
 * proibidos ficam infinitos e nunca entram no caminho de aumento; a completa sempre tem solução finita.
 *
 * <p>Empates são resolvidos pela ordem das linhas e colunas recebidas; quem chama ordena por uma chave estável se
 * quiser o mesmo resultado para qualquer ordem de entrada.
 */
public final class AlgoritmoHungaro {
    static final double PROIBIDO = Double.POSITIVE_INFINITY;

    private AlgoritmoHungaro() {}

    /**
     * @return para cada linha, o índice da coluna atribuída, ou {@code -1} se a linha ficou sem par
     */
    public static int[] resolver(double[][] custo) {
        int n = custo.length;
        if (n == 0) return new int[0];
        int m = custo[0].length;
        double maior = 0;
        for (var linha : custo) {
            if (linha.length != m) throw new IllegalArgumentException("matriz não retangular");
            for (double c : linha) {
                if (Double.isNaN(c) || c < 0 || c == Double.NEGATIVE_INFINITY)
                    throw new IllegalArgumentException("custo inválido: " + c);
                if (c != PROIBIDO) maior = Math.max(maior, c);
            }
        }
        var resultado = new int[n];
        Arrays.fill(resultado, -1);
        if (m == 0) return resultado;

        // custo de deixar uma linha ou coluna sem par: 2P > (min(n, m) + 1) × maior custo real
        double p = (Math.min(n, m) + 1) * Math.max(maior, 1.0);
        int tamanho = n + m;
        var a = new double[tamanho][tamanho];
        for (var linha : a) Arrays.fill(linha, PROIBIDO);
        for (int i = 0; i < n; i++) {
            System.arraycopy(custo[i], 0, a[i], 0, m);
            a[i][m + i] = p; // linha i sem par
        }
        for (int j = 0; j < m; j++) {
            a[n + j][j] = p; // coluna j sem par
            for (int k = 0; k < n; k++) a[n + j][m + k] = 0; // "sem par" com "sem par" não custa nada
        }

        int[] colunaDaLinha = minimizar(a);
        for (int i = 0; i < n; i++) if (colunaDaLinha[i] < m) resultado[i] = colunaDaLinha[i];
        return resultado;
    }

    /**
     * Húngaro com potenciais (formulação de caminhos mínimos) numa matriz quadrada que tem atribuição completa de
     * custo finito. Índices internos começam em 1; a coluna 0 é a raiz de cada busca.
     */
    private static int[] minimizar(double[][] a) {
        int n = a.length;
        var u = new double[n + 1];
        var v = new double[n + 1];
        var linhaDaColuna = new int[n + 1];
        var caminho = new int[n + 1];
        var minimo = new double[n + 1];
        var usada = new boolean[n + 1];
        for (int i = 1; i <= n; i++) {
            linhaDaColuna[0] = i;
            int j0 = 0;
            Arrays.fill(minimo, PROIBIDO);
            Arrays.fill(usada, false);
            do {
                usada[j0] = true;
                int i0 = linhaDaColuna[j0], j1 = -1;
                double delta = PROIBIDO;
                for (int j = 1; j <= n; j++) {
                    if (usada[j]) continue;
                    double atual = a[i0 - 1][j - 1] - u[i0] - v[j];
                    if (atual < minimo[j]) {
                        minimo[j] = atual;
                        caminho[j] = j0;
                    }
                    if (minimo[j] < delta) {
                        delta = minimo[j];
                        j1 = j;
                    }
                }
                if (j1 < 0) throw new IllegalStateException("sem atribuição finita");
                for (int j = 0; j <= n; j++) {
                    if (usada[j]) {
                        u[linhaDaColuna[j]] += delta;
                        v[j] -= delta;
                    } else {
                        minimo[j] -= delta;
                    }
                }
                j0 = j1;
            } while (linhaDaColuna[j0] != 0);
            do {
                int j1 = caminho[j0];
                linhaDaColuna[j0] = linhaDaColuna[j1];
                j0 = j1;
            } while (j0 != 0);
        }
        var colunaDaLinha = new int[n];
        for (int j = 1; j <= n; j++) colunaDaLinha[linhaDaColuna[j] - 1] = j - 1;
        return colunaDaLinha;
    }
}
