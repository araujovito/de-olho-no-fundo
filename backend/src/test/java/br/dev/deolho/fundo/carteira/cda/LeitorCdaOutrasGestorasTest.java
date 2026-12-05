package br.dev.deolho.fundo.carteira.cda;

import static br.dev.deolho.fundo.carteira.cda.LeitorCdaTest.amostraCom;
import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Blocos que só apareceram nas CDAs do KNCA11 e do XPAG11 (dez/2025 a set/2026), com a forma em que vieram. Antes
 * deles o leitor recusava o documento inteiro, como deve fazer com qualquer bloco nunca visto.
 */
class LeitorCdaOutrasGestorasTest {
    private final LeitorCda leitor = new LeitorCda();

    /** Depósito a prazo (LCI da Kinea): emissor em CNPJ_EMIS, sem código de aplicação. */
    static final String DEPOSITO =
            """
            <DEP_PRAZO_TIT_IF>
            	<COD_TP_ATIV>50</COD_TP_ATIV>
            	<EMIS><CNPJ_EMIS>00360305000104</CNPJ_EMIS><NM_EMIS>CAIXA ECONOMICA FEDERAL - CEF</NM_EMIS></EMIS>
            	<DT_VENC>20/08/2026</DT_VENC>
            	<ST_TIT_POS_FIX>S</ST_TIT_POS_FIX>
            	<TIT_POS_FIX_INDEX><TIT_POS_FIX_COD_INDEX>DI1</TIT_POS_FIX_COD_INDEX><TIT_POS_FIX_PR_INDEX>97,5</TIT_POS_FIX_PR_INDEX><TIT_POS_FIX_CUPOM>0</TIT_POS_FIX_CUPOM></TIT_POS_FIX_INDEX>
            	<TIT_PRE_FIX_TAXA_CONTR />
            	<APLIC><EMPR_LIGADA>N</EMPR_LIGADA><QTDE_DIAS_CONFID>0</QTDE_DIAS_CONFID>
            		<POS_FIM><QTDE_POS_FIM>4</QTDE_POS_FIM><MERC_POS_FIM>47,00</MERC_POS_FIM></POS_FIM></APLIC>
            </DEP_PRAZO_TIT_IF>
            """;

    /** CRI só com o código (XP). */
    static final String CODIFICADO =
            """
            <DEMAIS_CODIF>
            	<COD_ATIV>22E1056953</COD_ATIV>
            	<COD_TP_ATIV>18</COD_TP_ATIV>
            	<DT_INI_VIGEN>13/05/2022</DT_INI_VIGEN>
            	<APLIC><COD_TP_APLIC>152</COD_TP_APLIC><EMPR_LIGADA>N</EMPR_LIGADA><QTDE_DIAS_CONFID>0</QTDE_DIAS_CONFID>
            		<POS_FIM><QTDE_POS_FIM>14087,000000</QTDE_POS_FIM><MERC_POS_FIM>9,50</MERC_POS_FIM></POS_FIM></APLIC>
            </DEMAIS_CODIF>
            """;

    /** Operação compromissada com lastro em CRA (Kinea). */
    static final String COMPROMISSADA =
            """
            <DEMAIS_N_CODIF>
            	<COD_TP_ATIV>999</COD_TP_ATIV>
            	<DESC>CRA COMP POS REVERSE - XP INVESTIMENTOS CCTVM S.A. - 9 - CRA:XP:280526</DESC>
            	<EMIS><TP_PF_PJ_EMIS>PJ</TP_PF_PJ_EMIS><NR_PF_PJ_EMIS>02332886000104</NR_PF_PJ_EMIS><NM_EMIS>XP INVESTIMENTOS CCTVM S.A. - 9</NM_EMIS></EMIS>
            	<APLIC><COD_TP_APLIC>147</COD_TP_APLIC><EMPR_LIGADA>N</EMPR_LIGADA><QTDE_DIAS_CONFID>0</QTDE_DIAS_CONFID>
            		<POS_FIM><QTDE_POS_FIM>349621</QTDE_POS_FIM><MERC_POS_FIM>93,00</MERC_POS_FIM></POS_FIM></APLIC>
            </DEMAIS_N_CODIF>
            """;

    private CarteiraCda comBlocos(String blocos) {
        return leitor.ler(amostraCom("</LISTA_ATIV>", blocos + "</LISTA_ATIV>"), "amostra");
    }

    @Test
    void depositoAPrazoEhAtivoComOBancoComoEmissor() {
        var cda = comBlocos(DEPOSITO);
        var deposito = (OutroAtivo) cda.posicoes().getLast();
        assertThat(deposito.caminho()).isEqualTo("LISTA_ATIV/DEP_PRAZO_TIT_IF[1]");
        assertThat(deposito.tipoAtivo()).isEqualTo(50);
        assertThat(deposito.natureza()).isEqualTo(Natureza.ATIVO);
        assertThat(deposito.emissor()).contains(new Parte("00360305000104", "CAIXA ECONOMICA FEDERAL - CEF"));
        assertThat(deposito.descricao()).contains("vencimento 20/08/2026");
        assertThat(deposito.valor()).isEqualByComparingTo("47.00");
        assertThat(deposito.aplicacao().tipoAplicacao()).isNull();
        assertThat(deposito.aplicacao().quantidade()).isEqualByComparingTo("4");
    }

    @Test
    void depositoSemEmissorOuSemCnpjFicaSemEmissor() {
        var semEmis = DEPOSITO.replaceAll("<EMIS>.*</EMIS>", "");
        assertThat(((OutroAtivo) comBlocos(semEmis).posicoes().getLast()).emissor())
                .isEmpty();
        var soNome = DEPOSITO.replace("<CNPJ_EMIS>00360305000104</CNPJ_EMIS>", "");
        assertThat(((OutroAtivo) comBlocos(soNome).posicoes().getLast()).emissor())
                .isEmpty();
        var semNome = DEPOSITO.replace("<NM_EMIS>CAIXA ECONOMICA FEDERAL - CEF</NM_EMIS>", "");
        assertThat(((OutroAtivo) comBlocos(semNome).posicoes().getLast()).emissor())
                .contains(new Parte("00360305000104", null));
    }

    @Test
    void depositoComCnpjInvalidoRecusaODocumento() {
        assertThatThrownBy(() -> comBlocos(DEPOSITO.replace("00360305000104", "360305000104")))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("CNPJ fora do padrão");
    }

    @Test
    void tituloSoComCodigoGuardaOCodigoESemEmissor() {
        var cri = (OutroAtivo) comBlocos(CODIFICADO).posicoes().getLast();
        assertThat(cri.caminho()).isEqualTo("LISTA_ATIV/DEMAIS_CODIF[1]");
        assertThat(cri.tipoAtivo()).isEqualTo(18);
        assertThat(cri.descricao()).isEqualTo("código 22E1056953");
        assertThat(cri.emissor()).isEqualTo(Optional.empty());
        assertThat(cri.natureza()).isEqualTo(Natureza.ATIVO);
        assertThat(cri.aplicacao().tipoAplicacao()).isEqualTo(152);
        assertThat(cri.valor()).isEqualByComparingTo("9.50");
    }

    @Test
    void tituloSoComCodigoDeAplicacaoNuncaVistoRecusa() {
        assertThatThrownBy(() -> comBlocos(CODIFICADO.replace("<COD_TP_APLIC>152", "<COD_TP_APLIC>95")))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("COD_TP_APLIC 95 nunca observado");
    }

    @Test
    void compromissadaEhAtivo() {
        var comp = (OutroAtivo) comBlocos(COMPROMISSADA).posicoes().getLast();
        assertThat(comp.natureza()).isEqualTo(Natureza.ATIVO);
        assertThat(comp.aplicacao().tipoAplicacao()).isEqualTo(147);
        assertThat(comp.emissor()).isPresent();
    }

    @Test
    void osTresJuntosEntramNaOrdemComContagemPorBloco() {
        var cda = comBlocos(DEPOSITO + DEPOSITO + CODIFICADO + COMPROMISSADA);
        assertThat(cda.posicoes().subList(7, 11))
                .extracting(PosicaoCda::caminho)
                .containsExactly(
                        "LISTA_ATIV/DEP_PRAZO_TIT_IF[1]",
                        "LISTA_ATIV/DEP_PRAZO_TIT_IF[2]",
                        "LISTA_ATIV/DEMAIS_CODIF[1]",
                        "LISTA_ATIV/DEMAIS_N_CODIF[4]");
    }
}
