package br.dev.deolho.fundo.carteira.cda;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;

import static br.dev.deolho.fundo.carteira.cda.LeitorCdaTest.amostraCom;
import static org.assertj.core.api.Assertions.*;

/**
 * Fronteiras e recusas que o teste de mutação (PITest) mostrou sem teste: cada caso aqui derruba ao menos um mutante
 * que sobrevivia. Ver docs/qualidade.md.
 */
class LeitorCdaLimitesTest {
    private static final String FUNDO = "11111111000191";
    private static final String INDICE_DO_PRIMEIRO_CRA = "<ST_TIT_POS_FIX>S</ST_TIT_POS_FIX>\n\t\t<TIT_POS_FIX_INDEX><TIT_POS_FIX_COD_INDEX>DI1</TIT_POS_FIX_COD_INDEX><TIT_POS_FIX_PR_INDEX>100</TIT_POS_FIX_PR_INDEX><TIT_POS_FIX_CUPOM>4,75</TIT_POS_FIX_CUPOM></TIT_POS_FIX_INDEX>\n\t\t<TIT_PRE_FIX_TAXA_CONTR/>";
    private final LeitorCda leitor = new LeitorCda();

    @Test
    void arquivoNoLimiteExatoAindaEhLido() {
        // 10 MiB de zeros: passa do limite de tamanho e para na leitura do XML, não antes
        assertThatThrownBy(() -> leitor.ler(new byte[LeitorCda.LIMITE_BYTES], "no limite"))
                .isInstanceOf(DocumentoRecusado.class).hasMessageContaining("XML ilegível");
    }

    record Recusa(String caso, String de, String para, String motivo) {
        @Override public String toString() { return caso; }
    }

    static List<Recusa> recusas() {
        return List.of(
                new Recusa("crédito privado sem emissor",
                        "<EMIS><TP_PF_PJ_EMIS>PJ</TP_PF_PJ_EMIS><NR_PF_PJ_EMIS>33333333000191</NR_PF_PJ_EMIS><NM_EMIS>SECURITIZADORA ALFA S.A.</NM_EMIS></EMIS>\n\t\t<DT_VENC>29/12/2027",
                        "<DT_VENC>29/12/2027", "TIT_AGRO_CRED_PRIV[1] sem emissor"),
                new Recusa("pré e pós-fixado ao mesmo tempo", "<TIT_PRE_FIX_TAXA_CONTR/>\n\t\t<ST_TIT_REG_CETIP>S",
                        "<TIT_PRE_FIX_TAXA_CONTR>12,5</TIT_PRE_FIX_TAXA_CONTR>\n\t\t<ST_TIT_REG_CETIP>S",
                        "pré e pós-fixado ao mesmo tempo"),
                new Recusa("pós-fixado sem índice", INDICE_DO_PRIMEIRO_CRA,
                        "<ST_TIT_POS_FIX>S</ST_TIT_POS_FIX>\n\t\t<TIT_PRE_FIX_TAXA_CONTR/>", "sem TIT_POS_FIX_INDEX"),
                new Recusa("bloco obrigatório repetido", "<VL_PL>1000,00</VL_PL>", "<VL_PL>1000,00</VL_PL><VL_PL>1,00</VL_PL>",
                        "VL_PL repetido em INFORM"),
                new Recusa("bloco obrigatório ausente",
                        "<POS_FIM><QTDE_POS_FIM>7</QTDE_POS_FIM><MERC_POS_FIM>100,00</MERC_POS_FIM></POS_FIM>", "",
                        "POS_FIM ausente em APLIC"),
                new Recusa("CNPJ fora do padrão", "<CNPJ_FDO>11111111000191</CNPJ_FDO>", "<CNPJ_FDO>11.111.111/0001-91</CNPJ_FDO>",
                        "CNPJ fora do padrão"),
                new Recusa("demais sem código de aplicação", "<COD_TP_APLIC>96</COD_TP_APLIC>", "",
                        "DEMAIS_N_CODIF sem COD_TP_APLIC"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("recusas")
    void recusaODocumentoInteiro(Recusa r) {
        var xml = amostraCom(r.de(), r.para());
        assertThatThrownBy(() -> leitor.ler(xml, r.caso())).isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining(r.motivo());
    }

    @Test
    void raizComOutroNomeNoNamespaceCertoEhRecusada() {
        var texto = new String(amostraCom("<DOC_ARQ xmlns=\"urn:cda\">", "<OUTRO_DOC xmlns=\"urn:cda\">"),
                java.nio.charset.Charset.forName("windows-1252")).replace("</DOC_ARQ>", "</OUTRO_DOC>");
        assertThatThrownBy(() -> leitor.ler(texto.getBytes(java.nio.charset.Charset.forName("windows-1252")), "a"))
                .isInstanceOf(DocumentoRecusado.class).hasMessageContaining("raiz não é DOC_ARQ");
    }

    @Test
    void tituloSemPreNemPosFicaSemRemuneracaoInformada() {
        var xml = amostraCom(INDICE_DO_PRIMEIRO_CRA, "<ST_TIT_POS_FIX>N</ST_TIT_POS_FIX>\n\t\t<TIT_PRE_FIX_TAXA_CONTR/>");
        var cra = (CreditoPrivado) leitor.ler(xml, "a").posicoes().get(2);
        assertThat(cra.remuneracao()).isEqualTo(new Remuneracao.NaoInformada());
    }

    @Test
    void patrimonioZeroBloqueiaSemDividirPorZero() {
        var cda = leitor.ler(amostraCom("<VL_PL>1000,00</VL_PL>", "<VL_PL>0,00</VL_PL>"), "a");
        var verificacoes = cda.verificar(FUNDO);
        assertThat(verificacoes).filteredOn(v -> v.regra().equals("patrimonio-positivo"))
                .singleElement().satisfies(v -> assertThat(v.bloqueia()).isTrue());
        assertThat(verificacoes).noneMatch(v -> v.regra().equals("saldo-contra-pl"));
    }

    @Test
    void saldoExatamenteNoLimiteDeUmMilesimoDoPlEhAprovado() {
        // título público de 100 para 101: saldo 1001 contra PL 1000, diferença de exatamente 0,1%
        var cda = leitor.ler(amostraCom("<MERC_POS_FIM>100,00</MERC_POS_FIM></POS_FIM>\n\t\t</APLIC>\n\t</TIT_PUB>",
                "<MERC_POS_FIM>101,00</MERC_POS_FIM></POS_FIM>\n\t\t</APLIC>\n\t</TIT_PUB>"), "a");
        assertThat(cda.verificar(FUNDO)).filteredOn(v -> v.regra().equals("saldo-contra-pl"))
                .singleElement().extracting(Verificacao::aprovada).isEqualTo(true);
    }
}
