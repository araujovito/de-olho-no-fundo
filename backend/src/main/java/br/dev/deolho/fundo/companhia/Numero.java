package br.dev.deolho.fundo.companhia;

import java.math.BigDecimal;
import java.util.List;

/** Um número da camada larga: informado pela companhia, sem conta no plano usado, ou não localizado. */
public sealed interface Numero {
    Situacao situacao();

    enum Situacao {
        INFORMADO,
        NAO_SE_APLICA,
        NAO_LOCALIZADO
    }

    /**
     * A conta como veio, com a linha de origem. {@code linhasRepetidas} lista outras linhas do mesmo arquivo com a
     * mesma conta e o mesmo valor (a DFP 2023 repete o bloco inteiro de algumas companhias).
     */
    record Informado(LinhaDfp origem, List<Integer> linhasRepetidas) implements Numero {
        public Informado {
            linhasRepetidas = List.copyOf(linhasRepetidas);
        }

        public BigDecimal valorEmReais() {
            return origem.valorEmReais();
        }

        @Override
        public Situacao situacao() {
            return Situacao.INFORMADO;
        }
    }

    record NaoSeAplica(String motivo) implements Numero {
        @Override
        public Situacao situacao() {
            return Situacao.NAO_SE_APLICA;
        }
    }

    record NaoLocalizado(String motivo) implements Numero {
        @Override
        public Situacao situacao() {
            return Situacao.NAO_LOCALIZADO;
        }
    }
}
