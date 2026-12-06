package br.dev.deolho.fundo.companhia;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CalculosTest {
    private static final BigDecimal CIRC = new BigDecimal("67253000000");
    private static final BigDecimal NAO_CIRC = new BigDecimal("316772000000");
    private static final BigDecimal CAIXA = new BigDecimal("35608000000");

    @Test
    void dividaBrutaELiquidaDaPetrobras2025() {
        assertThat(Calculos.dividaBruta(Plano.EMPRESAS, CIRC, NAO_CIRC))
                .isEqualTo(new Calculo(
                        Calculo.Situacao.CALCULADO,
                        new BigDecimal("384025000000"),
                        Calculos.FORMULA_DIVIDA_BRUTA,
                        null));
        assertThat(Calculos.dividaLiquida(Plano.EMPRESAS, CIRC, NAO_CIRC, CAIXA))
                .isEqualTo(new Calculo(
                        Calculo.Situacao.CALCULADO,
                        new BigDecimal("348417000000"),
                        Calculos.FORMULA_DIVIDA_LIQUIDA,
                        null));
    }

    @Test
    void caixaMaiorQueADividaDaLiquidaNegativa() {
        assertThat(Calculos.dividaLiquida(Plano.EMPRESAS, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.TEN)
                        .valor())
                .isEqualByComparingTo("-8");
    }

    @Test
    void ausenteNuncaViraZero() {
        assertThat(Calculos.dividaBruta(Plano.EMPRESAS, null, NAO_CIRC))
                .isEqualTo(new Calculo(
                        Calculo.Situacao.INCOMPLETO,
                        null,
                        Calculos.FORMULA_DIVIDA_BRUTA,
                        "Empréstimos e financiamentos circulante não informado."));
        assertThat(Calculos.dividaBruta(Plano.EMPRESAS, CIRC, null).motivo())
                .isEqualTo("Empréstimos e financiamentos não circulante não informado.");
        assertThat(Calculos.dividaLiquida(Plano.EMPRESAS, CIRC, null, CAIXA))
                .isEqualTo(new Calculo(
                        Calculo.Situacao.INCOMPLETO,
                        null,
                        Calculos.FORMULA_DIVIDA_LIQUIDA,
                        "Empréstimos e financiamentos não circulante não informado."));
        assertThat(Calculos.dividaLiquida(Plano.EMPRESAS, CIRC, NAO_CIRC, null))
                .isEqualTo(new Calculo(
                        Calculo.Situacao.INCOMPLETO,
                        null,
                        Calculos.FORMULA_DIVIDA_LIQUIDA,
                        "Caixa e equivalentes de caixa não informado."));
    }

    @Test
    void bancoESeguradoraNaoSeAplica() {
        for (var plano : new Plano[] {Plano.INSTITUICAO_FINANCEIRA, Plano.SEGURADORA}) {
            assertThat(Calculos.dividaBruta(plano, null, null).situacao()).isEqualTo(Calculo.Situacao.NAO_SE_APLICA);
            assertThat(Calculos.dividaLiquida(plano, CIRC, NAO_CIRC, CAIXA))
                    .isEqualTo(new Calculo(
                            Calculo.Situacao.NAO_SE_APLICA,
                            null,
                            Calculos.FORMULA_DIVIDA_LIQUIDA,
                            "O plano de contas de " + plano.nome() + " não tem empréstimos e financiamentos."));
        }
        assertThat(Calculos.dividaBruta(Plano.SEGURADORA, null, null).motivo())
                .isEqualTo("O plano de contas de seguradora não tem empréstimos e financiamentos.");
    }

    @Test
    void planoNaoIdentificadoFicaIncompleto() {
        assertThat(Calculos.dividaBruta(Plano.NAO_IDENTIFICADO, null, null).situacao())
                .isEqualTo(Calculo.Situacao.INCOMPLETO);
        assertThat(Calculos.dividaLiquida(Plano.NAO_IDENTIFICADO, null, null, null)
                        .situacao())
                .isEqualTo(Calculo.Situacao.INCOMPLETO);
    }

    @Test
    void escalas() {
        assertThat(Escala.de("MIL").emReais(new BigDecimal("1.5"))).isEqualByComparingTo("1500");
        assertThat(Escala.de("UNIDADE").emReais(new BigDecimal("1.5"))).isEqualByComparingTo("1.5");
        assertThat(Plano.EMPRESAS.identificado()).isTrue();
        assertThat(Plano.NAO_IDENTIFICADO.identificado()).isFalse();
        assertThat(Base.CONSOLIDADO.sufixo()).isEqualTo("con");
        assertThat(Indicador.RECEITA.rotulo()).isEqualTo("Receita de venda de bens e/ou serviços");
        assertThat(Indicador.PATRIMONIO_LIQUIDO.codigos()).isEqualTo("2.xx (nível 2)");
    }
}
