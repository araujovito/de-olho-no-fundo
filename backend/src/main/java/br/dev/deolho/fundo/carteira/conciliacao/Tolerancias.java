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

    /**
     * Até onde um título de crédito pode mudar entre dois trimestres e o histórico ainda confirmar que é a mesma
     * posição ({@link HistoricoDePares}). O {@link IdentificadorEstavel} do crédito (emissor, vencimento, indexador) é
     * inferência, não identidade: a CDA não traz o código do ativo. Quantidade e taxa são o que a CDA declara do
     * título além disso, e servem de conferência.
     *
     * <ul>
     *   <li>{@code quantidadeRelativa}: |quantidade atual − anterior| ÷ anterior. Medido nas 4 CDAs do RURA11
     *       (dez/2025 a set/2026, 113 pares de crédito de identificador único entre trimestres consecutivos): a
     *       quantidade mudou em 2. A ECO (vencimento 2029-12-17) subiu 71,3% de mar para jun com a mesma taxa e o
     *       mesmo preço unitário (+4,7%): compra de mais unidades da mesma série. A Copagri (OPEA, 2026-11-18) subiu
     *       389% de jun para set, com o spread de 6,5 para 13 e o preço unitário caindo 79%. Limite: o maior caso
     *       legítimo × 1,5, arredondado para cima em 10 pontos (o mesmo protocolo das outras tolerâncias):
     *       <b>110%</b>. Amortização não mexe na quantidade (reduz o preço unitário: até −39% num trimestre com a
     *       quantidade constante), e queda nunca passa de 100%: venda parcial continua sendo a mesma posição.</li>
     *   <li>{@code taxaAbsoluta}: diferença do spread (pós-fixado) ou da taxa (pré-fixado), em pontos percentuais.
     *       Nos mesmos 113 pares, só a Copagri mudou. A taxa é contratual; o limite é meia unidade da última casa que
     *       a CDA imprime (0,01, como em "100% + 5,01"): <b>0,005 ponto</b>. Não é parâmetro livre.</li>
     * </ul>
     *
     * <p>Cotas de fundo ficam fora: o CNPJ do fundo investido é identidade, e a quantidade de cotas muda por
     * subscrição e resgate (8 de 39 pares, de −55% a +395%, todos o mesmo devedor). Medição e hipóteses descartadas
     * em {@code docs/conciliacao.md}.
     */
    public record Continuidade(BigDecimal quantidadeRelativa, BigDecimal taxaAbsoluta) {
        public static final Continuidade CALIBRADA = new Continuidade(new BigDecimal("1.10"), new BigDecimal("0.005"));

        public Continuidade {
            if (quantidadeRelativa.signum() < 0 || taxaAbsoluta.signum() < 0)
                throw new IllegalArgumentException("tolerância negativa");
        }
    }
}
