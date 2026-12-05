package br.dev.deolho.fundo.carteira.lookthrough;

import java.time.YearMonth;
import java.util.*;

/** As carteiras disponíveis para abrir os fundos investidos, e o motivo quando uma falta. */
public interface Carteiras {

    /** Todas as carteiras guardadas do fundo, em qualquer competência; vazia quando não há nenhuma. */
    List<Carteira> doFundo(String cnpj);

    /**
     * Por que não há carteira do fundo na competência: o fundo não entregou CDA dela, o fundo não foi coletado,
     * a CDA existe mas não pôde ser lida. O motivo é sempre um dos de {@link ResultadoLookThrough.Motivo} que
     * dizem respeito à disponibilidade.
     */
    Falta motivoDaFalta(String cnpj, YearMonth competencia);

    record Falta(ResultadoLookThrough.Motivo motivo, String detalhe) {
        public Falta {
            if (!motivo.disponibilidade)
                throw new IllegalArgumentException(motivo + " não é motivo de falta de carteira");
        }
    }

    /** Carteiras em memória; a falta é sempre "carteira não divulgada". */
    static Carteiras emMemoria(Collection<Carteira> carteiras) {
        var porFundo = new HashMap<String, List<Carteira>>();
        for (var c : carteiras)
            porFundo.computeIfAbsent(c.cnpj(), k -> new ArrayList<>()).add(c);
        return new Carteiras() {
            @Override
            public List<Carteira> doFundo(String cnpj) {
                return porFundo.getOrDefault(cnpj, List.of());
            }

            @Override
            public Falta motivoDaFalta(String cnpj, YearMonth competencia) {
                return new Falta(
                        ResultadoLookThrough.Motivo.CARTEIRA_NAO_DIVULGADA,
                        "nenhuma CDA de " + cnpj + " em " + competencia);
            }
        };
    }
}
