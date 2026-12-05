package br.dev.deolho.fundo.carteira.conciliacao;

import java.math.BigDecimal;

/**
 * Os dois parâmetros livres da conciliação. Todo o resto sai do próprio documento: o arredondamento de um valor
 * do relatório é meia unidade da última casa que ele imprimiu (R$ 62,3 mi → ± R$ 0,05 mi), e o de um %PL
 * também (1,7% → ± 0,05 ponto).
 *
 * <ul>
 *   <li>{@code soValorMilhoes} (etapa 2): diferença máxima, em R$ milhões, para casar um título de crédito só
 *       pelo valor, quando a taxa falta na CDA ou difere entre as fontes;</li>
 *   <li>{@code cotaRelativa} (etapas 3 e 4 em cotas): diferença relativa máxima entre o valor que o relatório dá a
 *       uma cota de Fiagro e o que a CDA dá. As fontes avaliam a cota por critérios diferentes.</li>
 * </ul>
 *
 * <p>Como foram escolhidos e o resultado fora da amostra estão em {@code docs/conciliacao.md}; o teste
 * {@code CalibracaoTest} refaz a escolha e falha se estes números não forem os que o protocolo produz.
 */
public record Tolerancias(BigDecimal soValorMilhoes, BigDecimal cotaRelativa) {

    /** Escolhidas em set/2026 e aplicadas sem reajuste a dez/2025, mar/2026 e jun/2026. */
    public static final Tolerancias CALIBRADAS = new Tolerancias(new BigDecimal("0.14"), new BigDecimal("0.065"));

    public Tolerancias {
        if (soValorMilhoes.signum() < 0 || cotaRelativa.signum() < 0)
            throw new IllegalArgumentException("tolerância negativa");
    }
}
