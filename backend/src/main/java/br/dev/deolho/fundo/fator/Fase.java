package br.dev.deolho.fundo.fator;

import java.math.BigDecimal;

/**
 * Condição do ENSO num trimestre móvel pelo limiar oficial do CPC/NOAA: anomalia de +0,5 °C ou mais é El Niño,
 * de -0,5 °C ou menos é La Niña, entre os dois é Neutro.
 *
 * <p>É a condição de um trimestre, não um episódio: a tabela histórica do CPC só chama de episódio cinco trimestres
 * móveis seguidos acima (ou abaixo) do limiar. O site mostra a condição e diz isso; não calcula episódio.
 */
public enum Fase {
    EL_NINO("El Niño"),
    LA_NINA("La Niña"),
    NEUTRO("Neutro");

    public static final BigDecimal LIMIAR = new BigDecimal("0.5");

    private final String nome;

    Fase(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }

    public static Fase de(BigDecimal anomalia) {
        if (anomalia.compareTo(LIMIAR) >= 0) return EL_NINO;
        if (anomalia.compareTo(LIMIAR.negate()) <= 0) return LA_NINA;
        return NEUTRO;
    }
}
