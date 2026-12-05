package br.dev.deolho.fundo.carteira.cda;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static br.dev.deolho.fundo.carteira.cda.LeitorCdaTest.amostraCom;
import static org.assertj.core.api.Assertions.*;

/**
 * Casos em que o leitor aceita em silêncio algo fora do formato conhecido, contrariando a regra da própria classe
 * ("qualquer coisa fora do formato conhecido recusa o documento inteiro").
 */
class LeitorCdaDefeitosTest {
    private final LeitorCda leitor = new LeitorCda();

    /**
     * Um COD_TP_APLIC nunca visto em DEMAIS_N_CODIF vira ATIVO por padrão. Se for um passivo (swap diferencial a
     * pagar, opção lançada, outro código de "a pagar"), ele é somado em vez de subtraído, e a única regra que
     * perceberia (saldo contra PL) é informativa: o documento é aceito.
     */
    @Test
    void codigoDeAplicacaoDesconhecidoEmDemaisNaoViraAtivoEmSilencio() {
        var xml = amostraCom("<COD_TP_APLIC>96</COD_TP_APLIC>", "<COD_TP_APLIC>95</COD_TP_APLIC>");
        CarteiraCda cda;
        try {
            cda = leitor.ler(xml, "amostra");
        } catch (DocumentoRecusado esperado) {
            return;
        }
        var aPagar = (OutroAtivo) cda.posicoes().get(6);
        assertThat(aPagar.descricao()).isEqualTo("VALORES A PAGAR");
        // hoje: natureza ATIVO, saldo 1100 contra PL 1000, e Verificacao.exigir não reclama
        assertThat(aPagar.natureza()).as("código 95 nunca observado classificado sem aviso").isNotEqualTo(Natureza.ATIVO);
        assertThatThrownBy(() -> Verificacao.exigir("amostra", cda.verificar("11111111000191")))
                .isInstanceOf(DocumentoRecusado.class);
    }

    /**
     * Flag S/N fora do domínio: qualquer valor diferente de "S" vale como "N". Com ST_TIT_POS_FIX ilegível, o CRA
     * perde a remuneração (vira NaoInformada) mesmo com TIT_POS_FIX_INDEX preenchido, sem recusa.
     */
    @Test
    void flagPosFixadoForaDeSNaoEhAceita() {
        var xml = amostraCom("<ST_TIT_POS_FIX>S</ST_TIT_POS_FIX>\n\t\t<TIT_POS_FIX_INDEX><TIT_POS_FIX_COD_INDEX>DI1",
                "<ST_TIT_POS_FIX>X</ST_TIT_POS_FIX>\n\t\t<TIT_POS_FIX_INDEX><TIT_POS_FIX_COD_INDEX>DI1");
        assertThatThrownBy(() -> leitor.ler(xml, "amostra")).isInstanceOf(DocumentoRecusado.class);
    }

    /**
     * TIT_POS_FIX_INDEX preenchido com ST_TIT_POS_FIX = N: o índice é descartado e o título sai sem remuneração.
     * Documento contraditório deveria ser recusado, como já acontece com "pré e pós ao mesmo tempo".
     */
    @Test
    void indicePosFixadoPreenchidoComFlagNNaoEhDescartado() {
        var xml = amostraCom("<ST_TIT_POS_FIX>S</ST_TIT_POS_FIX>\n\t\t<TIT_POS_FIX_INDEX><TIT_POS_FIX_COD_INDEX>DI1",
                "<ST_TIT_POS_FIX>N</ST_TIT_POS_FIX>\n\t\t<TIT_POS_FIX_INDEX><TIT_POS_FIX_COD_INDEX>DI1");
        CarteiraCda cda;
        try {
            cda = leitor.ler(xml, "amostra");
        } catch (DocumentoRecusado esperado) {
            return;
        }
        assertThat(((CreditoPrivado) cda.posicoes().get(2)).remuneracao())
                .as("índice DI1 + 4,75 presente no XML").isNotInstanceOf(Remuneracao.NaoInformada.class);
    }

    /**
     * Cupom ausente vira spread 0. Zero é valor real na CDA (106,5% do DI vem com cupom "0" explícito), então o
     * leitor inventa um dado que o documento não trouxe; docs/fontes.md manda conservar o campo ausente.
     */
    @Test
    void cupomAusenteNaoViraSpreadZero() {
        var xml = amostraCom("<TIT_POS_FIX_CUPOM>4,75</TIT_POS_FIX_CUPOM>", "<TIT_POS_FIX_CUPOM/>");
        CarteiraCda cda;
        try {
            cda = leitor.ler(xml, "amostra");
        } catch (DocumentoRecusado esperado) {
            return;
        }
        var rem = (Remuneracao.PosFixada) ((CreditoPrivado) cda.posicoes().get(2)).remuneracao();
        assertThat(rem.spread()).as("cupom ausente no XML").isNotEqualByComparingTo(BigDecimal.ZERO);
    }
}
