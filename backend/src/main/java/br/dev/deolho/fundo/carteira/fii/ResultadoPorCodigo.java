package br.dev.deolho.fundo.carteira.fii;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Resultado da conciliação por código entre o relatório gerencial e o informe trimestral de FII. Imutável.
 *
 * <p>Cada código do relatório vira um {@link Grupo}: as linhas do relatório com aquele código (uma, ou várias
 * tranches) e os lotes do informe com o mesmo código, repartidos entre elas. Os lotes cujo código não está no
 * relatório ficam em {@link #lotesSemLinha()}, com o motivo. Nenhum lote aparece duas vezes.
 */
public record ResultadoPorCodigo(
        List<Grupo> grupos, List<LoteSemLinha> lotesSemLinha, Optional<Deslocamento> deslocamento) {

    public ResultadoPorCodigo {
        grupos = List.copyOf(grupos);
        lotesSemLinha = List.copyOf(lotesSemLinha);
        Objects.requireNonNull(deslocamento, "deslocamento");
    }

    /** Como a diferença de valor de uma tranche foi lida. */
    public enum Classe {
        /** Dentro do arredondamento do relatório. */
        IGUAL("dentro do arredondamento do relatório"),
        /**
         * Fora do arredondamento, mas na mesma proporção de muitas outras posições do documento: diferença de data de
         * cálculo entre as fontes, não de posição. Os dois valores continuam visíveis.
         */
        DESLOCAMENTO_COMUM("acompanha o deslocamento comum do documento"),
        /** O código sozinho diverge, mas a soma dos códigos do mesmo devedor bate: valor repartido de outro jeito. */
        REPARTICAO_ENTRE_CODIGOS("a soma dos códigos do mesmo devedor bate"),
        /** Nenhuma das explicações acima cabe: o relatório e o informe dizem valores diferentes. */
        DIVERGE("o relatório e o informe trazem valores diferentes"),
        /** Nenhum lote do informe foi para esta tranche. */
        SEM_LOTE_NO_INFORME("sem lote no informe"),
        /** Combinações demais para repartir os lotes; o grupo só é comparado pela soma. */
        NAO_REPARTIDA("lotes não repartidos entre as tranches (teto de combinações)");

        public final String descricao;

        Classe(String descricao) {
            this.descricao = descricao;
        }
    }

    /** Como os lotes de um código chegaram às linhas do relatório. */
    public enum Reparticao {
        /** Uma linha e um lote. */
        UM_LOTE,
        /** Uma linha e vários lotes, somados. */
        LOTES_SOMADOS,
        /** Várias linhas com o mesmo código: os lotes foram repartidos entre elas. */
        TRANCHES,
        /** Várias linhas e combinações demais: só a soma do grupo é comparada. */
        POR_SOMA,
        /** O código está no relatório e não no informe. */
        SEM_LOTE
    }

    /**
     * Uma linha do relatório e os lotes do informe que foram para ela.
     *
     * @param lotes lotes atribuídos; vazio em {@link Classe#SEM_LOTE_NO_INFORME} e {@link Classe#NAO_REPARTIDA}
     */
    public record Tranche(LinhaRelatorio linha, List<LoteInforme> lotes, Classe classe) {
        public Tranche {
            Objects.requireNonNull(linha, "linha");
            lotes = List.copyOf(lotes);
            Objects.requireNonNull(classe, "classe");
        }

        public BigDecimal somaInformeMilhoes() {
            return soma(lotes);
        }

        /** Relatório − informe, em R$ milhões; vazio quando nenhum lote foi para a tranche. */
        public Optional<BigDecimal> diferencaMilhoes() {
            return lotes.isEmpty()
                    ? Optional.empty()
                    : Optional.of(linha.valorMilhoes().subtract(somaInformeMilhoes()));
        }
    }

    /**
     * As linhas de um código e os lotes do informe com o mesmo código.
     *
     * @param lotes todos os lotes do código, inclusive os que não foram repartidos ({@link Reparticao#POR_SOMA})
     */
    public record Grupo(String codigo, Reparticao reparticao, List<Tranche> tranches, List<LoteInforme> lotes) {
        public Grupo {
            Objects.requireNonNull(codigo, "codigo");
            Objects.requireNonNull(reparticao, "reparticao");
            tranches = List.copyOf(tranches);
            lotes = List.copyOf(lotes);
            if (tranches.isEmpty()) throw new IllegalArgumentException("grupo sem linha do relatório: " + codigo);
        }

        public BigDecimal somaRelatorioMilhoes() {
            return tranches.stream().map(t -> t.linha().valorMilhoes()).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public BigDecimal somaInformeMilhoes() {
            return soma(lotes);
        }
    }

    /** Por que um lote do informe ficou sem linha do relatório. */
    public enum MotivoLoteSemLinha {
        /** Compromissada lastreada no título: o relatório a trata como caixa. */
        COMPROMISSADA,
        /** O código não aparece no relatório. */
        CODIGO_FORA_DO_RELATORIO
    }

    public record LoteSemLinha(LoteInforme lote, MotivoLoteSemLinha motivo) {
        public LoteSemLinha {
            Objects.requireNonNull(lote, "lote");
            Objects.requireNonNull(motivo, "motivo");
        }
    }

    /**
     * Diferença proporcional que muitas posições do documento têm em comum.
     *
     * @param razaoMediana   mediana de relatório ÷ informe nas posições usadas para medir
     * @param posicoesMedida quantas posições entraram na mediana
     * @param faixa          quanto uma posição pode se afastar da mediana (fração do valor do informe)
     */
    public record Deslocamento(BigDecimal razaoMediana, int posicoesMedida, BigDecimal faixa) {}

    /** Todas as tranches, na ordem dos grupos. */
    public Stream<Tranche> tranches() {
        return grupos.stream().flatMap(g -> g.tranches().stream());
    }

    /** Valor do informe cujo código está no relatório, sobre o valor total do informe. Zero sem informe. */
    public BigDecimal fracaoDoInformeLigada() {
        var ligado = grupos.stream().map(Grupo::somaInformeMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add);
        var total =
                ligado.add(soma(lotesSemLinha.stream().map(LoteSemLinha::lote).toList()));
        return total.signum() == 0 ? BigDecimal.ZERO : ligado.divide(total, MathContext.DECIMAL64);
    }

    static BigDecimal soma(List<LoteInforme> lotes) {
        return lotes.stream().map(LoteInforme::valorMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
