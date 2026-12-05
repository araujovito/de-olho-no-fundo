package br.dev.deolho.fundo.carteira.conciliacao;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.*;

class AlgoritmoHungaroTest {
    private static final double X = Double.POSITIVE_INFINITY;

    @Test
    void casoClassicoTresPorTres() {
        // ótimo conhecido: (0→1) + (1→0) + (2→2) = 1 + 2 + 2 = 5
        double[][] c = {{4, 1, 3}, {2, 0, 5}, {3, 2, 2}};
        assertThat(AlgoritmoHungaro.resolver(c)).containsExactly(1, 0, 2);
    }

    @Test
    void naoEhGuloso() {
        // o guloso pega o menor custo (0→0 = 0) e deixa a linha 1 sem par; o ótimo liga as duas
        double[][] c = {{0, 1}, {1, X}};
        assertThat(AlgoritmoHungaro.resolver(c)).containsExactly(1, 0);
    }

    @Test
    void maisParesVemAntesDeMenorCusto() {
        // ligar as duas linhas custa 20; ligar só a linha 0 custaria 0. Vale o emparelhamento maior.
        double[][] c = {{0, 10}, {10, X}};
        assertThat(AlgoritmoHungaro.resolver(c)).containsExactly(1, 0);
    }

    @Test
    void parProibidoNuncaEhUsado() {
        double[][] c = {{X, X}, {5, X}};
        assertThat(AlgoritmoHungaro.resolver(c)).containsExactly(-1, 0);
    }

    @Test
    void matrizRetangularNosDoisSentidos() {
        assertThat(AlgoritmoHungaro.resolver(new double[][]{{3, 1, 2}})).containsExactly(1);
        assertThat(AlgoritmoHungaro.resolver(new double[][]{{3}, {1}, {2}})).containsExactly(-1, 0, -1);
    }

    @Test
    void matrizesVazias() {
        assertThat(AlgoritmoHungaro.resolver(new double[0][])).isEmpty();
        assertThat(AlgoritmoHungaro.resolver(new double[][]{{}, {}})).containsExactly(-1, -1);
    }

    @Test
    void recusaCustoInvalido() {
        assertThatThrownBy(() -> AlgoritmoHungaro.resolver(new double[][]{{-1}})).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AlgoritmoHungaro.resolver(new double[][]{{Double.NaN}})).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AlgoritmoHungaro.resolver(new double[][]{{1, 2}, {1}})).isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * Compara com a força bruta em 3.000 matrizes aleatórias de até 5 × 6, com pares proibidos e custos
     * repetidos (empates). A atribuição pode diferir num empate; a quantidade de pares e o custo total, não.
     */
    @Test
    void igualAForcaBrutaEmMatrizesAleatorias() {
        var aleatorio = new Random(20261204L);
        for (int caso = 0; caso < 3000; caso++) {
            int n = aleatorio.nextInt(6), m = aleatorio.nextInt(7);
            var c = new double[n][m];
            double proibidos = aleatorio.nextDouble();
            for (int i = 0; i < n; i++)
                for (int j = 0; j < m; j++)
                    c[i][j] = aleatorio.nextDouble() < proibidos ? X
                            : aleatorio.nextBoolean() ? aleatorio.nextInt(4) : aleatorio.nextDouble() * 10;
            int[] r = AlgoritmoHungaro.resolver(c);
            var esperado = forcaBruta(c);
            var obtido = avaliar(c, r);
            assertThat(obtido[0]).as("pares no caso %d", caso).isEqualTo(esperado[0]);
            assertThat(obtido[1]).as("custo no caso %d", caso).isCloseTo(esperado[1], within(1e-9));
        }
    }

    /** Quantidade de pares e custo; falha se a atribuição usar coluna repetida ou par proibido. */
    private static double[] avaliar(double[][] c, int[] r) {
        assertThat(r).hasSize(c.length);
        var usada = new boolean[c.length == 0 ? 0 : c[0].length];
        int pares = 0;
        double custo = 0;
        for (int i = 0; i < r.length; i++) {
            if (r[i] < 0) continue;
            assertThat(usada[r[i]]).as("coluna usada duas vezes").isFalse();
            usada[r[i]] = true;
            assertThat(c[i][r[i]]).as("par proibido").isFinite();
            pares++;
            custo += c[i][r[i]];
        }
        return new double[]{pares, custo};
    }

    /** Enumera toda atribuição parcial; fica com a de mais pares e, entre elas, a de menor custo. */
    private static double[] forcaBruta(double[][] c) {
        var melhor = new double[]{0, 0};
        buscar(c, 0, new boolean[c.length == 0 ? 0 : c[0].length], 0, 0, melhor);
        return melhor;
    }

    private static void buscar(double[][] c, int i, boolean[] usada, int pares, double custo, double[] melhor) {
        if (i == c.length) {
            if (pares > melhor[0] || (pares == melhor[0] && custo < melhor[1] - 1e-12)) {
                melhor[0] = pares;
                melhor[1] = custo;
            }
            return;
        }
        buscar(c, i + 1, usada, pares, custo, melhor);
        for (int j = 0; j < usada.length; j++) {
            if (usada[j] || c[i][j] == X) continue;
            usada[j] = true;
            buscar(c, i + 1, usada, pares + 1, custo + c[i][j], melhor);
            usada[j] = false;
        }
    }
}
