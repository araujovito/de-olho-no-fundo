package br.dev.deolho.fundo.carteira.cda;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.LocalDate;
import java.util.List;

import static br.dev.deolho.fundo.carteira.cda.LeitorCdaTest.amostra;
import static br.dev.deolho.fundo.carteira.cda.LeitorCdaTest.amostraCom;
import static org.assertj.core.api.Assertions.*;

/**
 * O que o leitor lê campo a campo e o que ele recusa. Nasceu da revisão da QA: 13 de 14 mutações manuais no leitor
 * sobreviviam aos testes anteriores; cada teste aqui derruba pelo menos uma delas.
 */
class LeitorCdaRecusasTest {
    private final LeitorCda leitor = new LeitorCda();

    @Test
    void tituloPublicoDerivativoEDescricaoSaoLidosComoEstaoNoDocumento() {
        var cda = leitor.ler(amostra(), "amostra");
        var tit = (TituloPublico) cda.posicoes().getFirst();
        assertThat(tit.codigoSelic()).isEqualTo("210100");
        assertThat(tit.vencimento()).isEqualTo(LocalDate.of(2027, 9, 1));
        assertThat(tit.aplicacao().tipoAplicacao()).isEqualTo(75);

        var futuro = (OutroAtivo) cda.posicoes().get(5);
        assertThat(futuro.valor()).isEqualByComparingTo("-58.88"); // o sinal do documento é preservado
        assertThat(futuro.descricao()).isEqualTo("Futuro / DI1 X Dólar - FUT DDI");

        var cra = (OutroAtivo) cda.posicoes().get(4);
        assertThat(cra.descricao()).startsWith("CRA PRÉ C/ FLUXO");
        assertThat(cra.emissor()).map(Parte::cnpj).contains("33333333000191");
    }

    @Test
    void taxaPreFixadaRegistroEConfidencialidadeSaoLidos() {
        var pre = amostraCom("<ST_TIT_POS_FIX>S</ST_TIT_POS_FIX>\n\t\t<TIT_POS_FIX_INDEX><TIT_POS_FIX_COD_INDEX>DI1</TIT_POS_FIX_COD_INDEX><TIT_POS_FIX_PR_INDEX>100</TIT_POS_FIX_PR_INDEX><TIT_POS_FIX_CUPOM>4,75</TIT_POS_FIX_CUPOM></TIT_POS_FIX_INDEX>\n\t\t<TIT_PRE_FIX_TAXA_CONTR/>\n\t\t<ST_TIT_REG_CETIP>S</ST_TIT_REG_CETIP>",
                "<ST_TIT_POS_FIX>N</ST_TIT_POS_FIX>\n\t\t<TIT_PRE_FIX_TAXA_CONTR>14,8</TIT_PRE_FIX_TAXA_CONTR>\n\t\t<ST_TIT_REG_CETIP>N</ST_TIT_REG_CETIP>");
        var cra = (CreditoPrivado) leitor.ler(pre, "a").posicoes().get(2);
        assertThat(cra.remuneracao()).isEqualTo(new Remuneracao.PreFixada(new java.math.BigDecimal("14.8")));
        assertThat(cra.registradoNaCetip()).isFalse();

        var confid = leitor.ler(amostraCom("<QTDE_DIAS_CONFID>0</QTDE_DIAS_CONFID>\n\t\t\t<NEGOC><TP_NEGOC>1</TP_NEGOC><QTDE",
                "<QTDE_DIAS_CONFID>90</QTDE_DIAS_CONFID>\n\t\t\t<NEGOC><TP_NEGOC>1</TP_NEGOC><QTDE"), "a");
        assertThat(confid.posicoes().getFirst().aplicacao().diasConfidencialidade()).isEqualTo(90);
        assertThat(confid.verificar("11111111000191")).anySatisfy(v -> {
            assertThat(v.regra()).isEqualTo("sem-posicao-confidencial");
            assertThat(v.aprovada()).isFalse();
            assertThat(v.bloqueia()).isFalse();
        });
    }

    @Test
    void cupomExplicitoZeroEhZeroECupomAusenteFicaAusente() {
        var cda = leitor.ler(amostraCom("<TIT_POS_FIX_CUPOM>4,75</TIT_POS_FIX_CUPOM>", "<TIT_POS_FIX_CUPOM/>"), "a");
        assertThat(((Remuneracao.PosFixada) ((CreditoPrivado) cda.posicoes().get(2)).remuneracao()).spread()).isNull();
        assertThat(((Remuneracao.PosFixada) ((CreditoPrivado) cda.posicoes().get(3)).remuneracao()).spread())
                .isEqualByComparingTo("0");
    }

    @Test
    void cnpjAlfanumericoEhAceito() {
        var cda = leitor.ler(amostraCom("<CNPJ_FDO>22222222000191</CNPJ_FDO>", "<CNPJ_FDO>12ABC34501DE35</CNPJ_FDO>"), "a");
        assertThat(((CotaDeFundo) cda.posicoes().get(1)).cnpjFundo()).isEqualTo("12ABC34501DE35");
    }

    record Recusa(String caso, String de, String para, String motivo) {
        @Override public String toString() { return caso; }
    }

    static List<Recusa> recusas() {
        return List.of(
                new Recusa("namespace errado", "<DOC_ARQ xmlns=\"urn:cda\">", "<DOC_ARQ xmlns=\"urn:outro\">",
                        "raiz não é DOC_ARQ"),
                new Recusa("dois informes", "</INFORM>", "</INFORM><INFORM/>", "2 blocos INFORM"),
                new Recusa("campo novo no informe", "<VL_PL>1000,00</VL_PL>", "<VL_PL>1000,00</VL_PL><LISTA_PASSIVO/>",
                        "campo desconhecido LISTA_PASSIVO"),
                new Recusa("emissor pessoa física", "<TIT_AGRO_CRED_PRIV>\n\t\t<COD_TP_ATIV>36</COD_TP_ATIV>\n\t\t<EMIS><TP_PF_PJ_EMIS>PJ",
                        "<TIT_AGRO_CRED_PRIV>\n\t\t<COD_TP_ATIV>36</COD_TP_ATIV>\n\t\t<EMIS><TP_PF_PJ_EMIS>PF", "pessoa física"),
                new Recusa("registro fora de S/N", "<ST_TIT_REG_CETIP>S</ST_TIT_REG_CETIP>\n\t\t<APLIC>\n\t\t\t<COD_TP_APLIC>195</COD_TP_APLIC>\n\t\t\t<EMPR_LIGADA>",
                        "<ST_TIT_REG_CETIP>?</ST_TIT_REG_CETIP>\n\t\t<APLIC>\n\t\t\t<COD_TP_APLIC>195</COD_TP_APLIC>\n\t\t\t<EMPR_LIGADA>",
                        "fora de S/N"),
                new Recusa("código de aplicação nunca visto", "<COD_TP_APLIC>96</COD_TP_APLIC>",
                        "<COD_TP_APLIC>95</COD_TP_APLIC>", "nunca observado"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("recusas")
    void recusaODocumentoInteiro(Recusa r) {
        var xml = amostraCom(r.de(), r.para());
        assertThatThrownBy(() -> leitor.ler(xml, r.caso())).isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining(r.motivo());
    }

    @Test
    void arquivoAcimaDoLimiteNemEhLido() {
        assertThatThrownBy(() -> leitor.ler(new byte[LeitorCda.LIMITE_BYTES + 1], "grande"))
                .isInstanceOf(DocumentoRecusado.class).hasMessageContaining("acima do limite");
    }
}
