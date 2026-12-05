package br.dev.deolho.fundo.carteira.lookthrough;

import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.lookthrough.Item.Classe;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

class LeitorCarteiraInvestidaTest {
    private final LeitorCarteiraInvestida leitor = new LeitorCarteiraInvestida();

    static String cda(String cnpj, String pl, String ativos) {
        return """
                <?xml version="1.0" encoding="windows-1252"?>
                <DOC_ARQ xmlns="urn:cda">
                <CAB_INFORM><COD_DOC>3</COD_DOC><VERSAO>3.0</VERSAO><DT_COMPT>09/2026</DT_COMPT><DT_GERAC_ARQ>11/11/2026</DT_GERAC_ARQ></CAB_INFORM>
                <LISTA_INFORM><INFORM><CNPJ_FDO>%s</CNPJ_FDO><VL_PL>%s</VL_PL><LISTA_ATIV>%s</LISTA_ATIV></INFORM></LISTA_INFORM>
                </DOC_ARQ>
                """
                .formatted(cnpj, pl, ativos);
    }

    static String aplic(String codigo, String quantidade, String valor) {
        return "<APLIC>" + (codigo == null ? "" : "<COD_TP_APLIC>" + codigo + "</COD_TP_APLIC>")
                + "<POS_FIM>" + (quantidade == null ? "" : "<QTDE_POS_FIM>" + quantidade + "</QTDE_POS_FIM>")
                + "<MERC_POS_FIM>" + valor + "</MERC_POS_FIM></POS_FIM></APLIC>";
    }

    static String demais(String codigo, String desc, String emis, String valor) {
        return "<DEMAIS_N_CODIF><COD_TP_ATIV>999</COD_TP_ATIV><DESC>" + desc + "</DESC>" + emis
                + aplic(codigo, null, valor) + "</DEMAIS_N_CODIF>";
    }

    static String emis(String tipo, String numero, String nome) {
        return "<EMIS>" + (tipo == null ? "" : "<TP_PF_PJ_EMIS>" + tipo + "</TP_PF_PJ_EMIS>") + "<NR_PF_PJ_EMIS>"
                + numero + "</NR_PF_PJ_EMIS><NM_EMIS>" + nome + "</NM_EMIS></EMIS>";
    }

    private Carteira ler(String xml) {
        return leitor.ler(xml.getBytes(StandardCharsets.UTF_8), "teste");
    }

    @Test
    void lePrazoESuprimeDetalhesMesmoQuandoEstaoNoXml() {
        var aplicacao = aplic("195", "10", "300").replace("<APLIC>", "<APLIC><QTDE_DIAS_CONFID>30</QTDE_DIAS_CONFID>");
        var ativo = "<TIT_AGRO_CRED_PRIV><DESC>segredo</DESC>" + emis("PJ", "02773542000122", "SIGILO")
                + "<DT_VENC>31/03/2032</DT_VENC>" + aplicacao + "</TIT_AGRO_CRED_PRIV>";
        var c = ler(cda("66331205000168", "300", ativo));
        assertThat(c.itens()).singleElement().satisfies(item -> {
            assertThat(item.restrito()).isTrue();
            assertThat(item.diasConfidencialidade()).isEqualTo(30);
            assertThat(item.emissor()).isNull();
            assertThat(item.quantidade()).isNull();
            assertThat(item.descricao()).isNull();
            assertThat(item.vencimento()).isNull();
            assertThat(item.codigo()).isNull();
        });
        assertThat(c.saldo()).isEqualByComparingTo("300");
        assertThatThrownBy(() -> ler(cda("66331205000168", "300", ativo.replace(">30<", ">-1<"))))
                .isInstanceOf(DocumentoRecusado.class);
        assertThatThrownBy(() -> ler(cda("66331205000168", "300", ativo.replace(">30<", "> <"))))
                .isInstanceOf(DocumentoRecusado.class);
        assertThatThrownBy(() -> ler(cda("66331205000168", "300", ativo.replace(">30<", ">x<"))))
                .isInstanceOf(DocumentoRecusado.class);
    }

    @Test
    void classificaCadaBlocoECodigo() {
        var xml = cda(
                "66331205000168",
                "1000,50",
                String.join(
                        "",
                        "<COTAS><CNPJ_FDO>50094963000170</CNPJ_FDO>" + aplic(null, "893967,249476", "100,00")
                                + "</COTAS>",
                        "<SWAP><COD_SWAP>SWPOutros</COD_SWAP>" + aplic("183", null, "10") + "</SWAP>",
                        "<TIT_PUB><COD_SELIC>760199</COD_SELIC><DT_VENC>01/01/2030</DT_VENC>" + aplic("75", "1", "20")
                                + "</TIT_PUB>",
                        "<TIT_AGRO_CRED_PRIV><COD_TP_ATIV>36</COD_TP_ATIV>" + emis("PJ", "02773542000122", "OPEA")
                                + "<DT_VENC>31/03/2032</DT_VENC>" + aplic("195", "10", "300") + "</TIT_AGRO_CRED_PRIV>",
                        "<DEP_PRAZO_TIT_IF><COD_TP_ATIV>51</COD_TP_ATIV><EMIS><CNPJ_EMIS>60872504000123</CNPJ_EMIS><NM_EMIS>BANCO</NM_EMIS></EMIS>"
                                + "<DT_VENC>06/05/2030</DT_VENC>" + aplic(null, null, "400") + "</DEP_PRAZO_TIT_IF>",
                        demais("48", "CRA PRE", "", "50"),
                        demais("152", "CRI", "", "5"),
                        demais("94", "Disponibilidades", "", "1"),
                        demais("97", "A receber", "", "2"),
                        demais("96", "A pagar", "", "3"),
                        demais("102", "FUT WDO", "", "4"),
                        demais("103", "FUT DDI", "", "4"),
                        demais("200", "COTA CDI", "", "6"),
                        demais("37", "FCS", "", "7"),
                        "<OUTRO_BLOCO>" + aplic("1", null, "8") + "</OUTRO_BLOCO>"));

        var c = ler(xml);

        assertThat(c.cnpj()).isEqualTo("66331205000168");
        assertThat(c.competencia()).isEqualTo(YearMonth.of(2026, 9));
        assertThat(c.geradoEm()).isEqualTo(LocalDate.of(2026, 11, 11));
        assertThat(c.patrimonioLiquido()).isEqualByComparingTo("1000.50");
        assertThat(c.documento()).isEqualTo("teste");
        assertThat(c.itens())
                .extracting(Item::classe)
                .containsExactly(
                        Classe.COTA_DE_FUNDO,
                        Classe.NAO_CLASSIFICADO,
                        Classe.TITULO_PUBLICO,
                        Classe.CREDITO_PRIVADO,
                        Classe.DEPOSITO_E_TITULO_DE_IF,
                        Classe.ATIVO_COM_DESCRICAO_LIVRE,
                        Classe.ATIVO_COM_DESCRICAO_LIVRE,
                        Classe.DISPONIBILIDADES,
                        Classe.VALOR_A_RECEBER,
                        Classe.VALOR_A_PAGAR,
                        Classe.DERIVATIVO,
                        Classe.DERIVATIVO,
                        Classe.NAO_CLASSIFICADO,
                        Classe.NAO_CLASSIFICADO,
                        Classe.NAO_CLASSIFICADO);
        assertThat(c.itens()).extracting(Item::ordem).startsWith(1, 2, 3);
        assertThat(c.itens())
                .extracting(Item::caminho)
                .startsWith("LISTA_ATIV/COTAS[1]", "LISTA_ATIV/SWAP[1]")
                .contains("LISTA_ATIV/DEMAIS_N_CODIF[1]", "LISTA_ATIV/DEMAIS_N_CODIF[9]", "LISTA_ATIV/OUTRO_BLOCO[1]");
        assertThat(c.itens())
                .extracting(Item::codigo)
                .startsWith("COTAS", "SWAP/183", "TIT_PUB/75")
                .contains("DEMAIS_N_CODIF/200");

        var cota = c.itens().getFirst();
        assertThat(cota.cnpjFundoInvestido()).isEqualTo("50094963000170");
        assertThat(cota.quantidade()).isEqualByComparingTo("893967.249476");
        assertThat(cota.valorDeclarado()).isEqualByComparingTo("100");
        assertThat(cota.emissor()).isNull();

        var cra = c.itens().get(3);
        assertThat(cra.emissor()).isEqualTo(new Item.Emissor("02773542000122", "OPEA", false));
        assertThat(cra.vencimento()).isEqualTo(LocalDate.of(2032, 3, 31));

        var deposito = c.itens().get(4);
        assertThat(deposito.emissor()).isEqualTo(new Item.Emissor("60872504000123", "BANCO", false));
        assertThat(c.itens().get(5).descricao()).isEqualTo("CRA PRE");

        // 100 + 10 + 20 + 300 + 400 + 50 + 5 + 1 + 2 − 3 + 0 + 0 + 6 + 7 + 8
        assertThat(c.saldo()).isEqualByComparingTo("906");
        assertThat(c.avisos()).isEmpty();
    }

    @Test
    void cnpjCom13DigitosGanhaOZeroSoComDigitoVerificadorValido() {
        var xml = cda(
                "6175696000173",
                "10",
                String.join(
                        "",
                        "<COTAS><CNPJ_FDO>6175696000173</CNPJ_FDO>" + aplic(null, null, "1") + "</COTAS>",
                        "<COTAS><CNPJ_FDO>6175696000174</CNPJ_FDO>" + aplic(null, null, "2") + "</COTAS>",
                        "<TIT_AGRO_CRED_PRIV><COD_TP_ATIV>36</COD_TP_ATIV>" + emis("PJ", "2773542000122", "OPEA")
                                + "<DT_VENC>31/03/2032</DT_VENC>" + aplic("195", null, "3") + "</TIT_AGRO_CRED_PRIV>"));

        var c = ler(xml);

        assertThat(c.cnpj()).isEqualTo("06175696000173");
        assertThat(c.itens().get(0).cnpjFundoInvestido()).isEqualTo("06175696000173");
        assertThat(c.itens().get(1).classe()).isEqualTo(Classe.NAO_CLASSIFICADO);
        assertThat(c.itens().get(1).cnpjFundoInvestido()).isNull();
        assertThat(c.itens().get(2).emissor().cnpj()).isEqualTo("02773542000122");
        assertThat(c.avisos())
                .containsExactly(
                        "CNPJ_FDO: CNPJ com 13 dígitos (6175696000173) completado com zero à esquerda",
                        "LISTA_ATIV/COTAS[1]: CNPJ com 13 dígitos (6175696000173) completado com zero à esquerda",
                        "LISTA_ATIV/COTAS[2]: CNPJ do fundo investido fora do padrão; a posição fica não classificada",
                        "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1] (emissor): CNPJ com 13 dígitos (2773542000122) completado com zero à esquerda");
    }

    @Test
    void emissorPessoaFisicaNaoGuardaDocumentoNemNome() {
        var xml = cda(
                "66331205000168",
                "10",
                String.join(
                        "",
                        "<TIT_AGRO_CRED_PRIV><COD_TP_ATIV>31</COD_TP_ATIV>" + emis("PF", "52998224725", "FULANO")
                                + "<DT_VENC>31/03/2032</DT_VENC>" + aplic("195", null, "1") + "</TIT_AGRO_CRED_PRIV>",
                        "<TIT_AGRO_CRED_PRIV><COD_TP_ATIV>31</COD_TP_ATIV>" + emis("PJ", "52998224725", "BELTRANO")
                                + "<DT_VENC>31/03/2032</DT_VENC>" + aplic("195", null, "1") + "</TIT_AGRO_CRED_PRIV>",
                        "<TIT_AGRO_CRED_PRIV><COD_TP_ATIV>31</COD_TP_ATIV>" + emis("PJ", "12345678901", "X")
                                + "<DT_VENC>31/03/2032</DT_VENC>" + aplic("195", null, "1") + "</TIT_AGRO_CRED_PRIV>",
                        "<TIT_AGRO_CRED_PRIV><COD_TP_ATIV>31</COD_TP_ATIV>" + emis("PJ", "00000000000000", "DEFINIR")
                                + "<DT_VENC>31/03/2032</DT_VENC>" + aplic("195", null, "1") + "</TIT_AGRO_CRED_PRIV>",
                        "<TIT_AGRO_CRED_PRIV><COD_TP_ATIV>31</COD_TP_ATIV>" + emis(null, "02773542000122", "SEM TIPO")
                                + "<DT_VENC>31/03/2032</DT_VENC>" + aplic("195", null, "1") + "</TIT_AGRO_CRED_PRIV>",
                        "<TIT_AGRO_CRED_PRIV><COD_TP_ATIV>31</COD_TP_ATIV><EMIS><TP_PF_PJ_EMIS>PJ</TP_PF_PJ_EMIS></EMIS>"
                                + "<DT_VENC>31/03/2032</DT_VENC>" + aplic("195", null, "1") + "</TIT_AGRO_CRED_PRIV>",
                        "<TIT_AGRO_CRED_PRIV><COD_TP_ATIV>31</COD_TP_ATIV>" + "<DT_VENC>31/03/2032</DT_VENC>"
                                + aplic("195", null, "1") + "</TIT_AGRO_CRED_PRIV>"));

        var c = ler(xml);

        assertThat(c.itens().get(0).emissor()).isEqualTo(Item.Emissor.pessoaFisicaOmitida());
        assertThat(c.itens().get(1).emissor()).isEqualTo(Item.Emissor.pessoaFisicaOmitida());
        assertThat(c.itens().get(2).emissor()).isNull();
        assertThat(c.itens().get(3).emissor()).isNull();
        assertThat(c.itens().get(4).emissor()).isEqualTo(new Item.Emissor("02773542000122", "SEM TIPO", false));
        assertThat(c.itens().get(5).emissor()).isNull();
        assertThat(c.itens().get(6).emissor()).isNull();
        assertThat(String.join("\n", c.avisos())).doesNotContain("52998224725", "FULANO", "BELTRANO");
        assertThat(c.avisos())
                .containsExactly(
                        "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]: emissor pessoa física; documento e nome omitidos",
                        "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]: emissor declarado PJ com número de 11 dígitos que é CPF válido; "
                                + "tratado como pessoa física, documento e nome omitidos",
                        "LISTA_ATIV/TIT_AGRO_CRED_PRIV[3]: documento do emissor fora do padrão; emissor omitido");
    }

    @Test
    void vencimentoIlegivelFicaAusenteERegistrado() {
        var xml = cda(
                "66331205000168",
                "10",
                "<TIT_PUB><COD_SELIC>1</COD_SELIC><DT_VENC>31/02/2030x</DT_VENC>" + aplic("75", null, "10")
                        + "</TIT_PUB>");

        var c = ler(xml);

        assertThat(c.itens().getFirst().vencimento()).isNull();
        assertThat(c.avisos()).containsExactly("LISTA_ATIV/TIT_PUB[1]: vencimento ilegível (31/02/2030x)");
    }

    @Test
    void recusaOQueImpedeALeituraDaCarteira() {
        var ativo = "<TIT_PUB><COD_SELIC>1</COD_SELIC>" + aplic("75", null, "10") + "</TIT_PUB>";
        assertThatThrownBy(() -> ler("nao e xml"))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("XML ilegível");
        assertThatThrownBy(() -> ler(cda("66331205000168", "10", ativo).replace("urn:cda", "urn:outro")))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("raiz não é DOC_ARQ");
        assertThatThrownBy(() -> ler(cda("66331205000168", "10", ativo).replace("DOC_ARQ", "OUTRA")))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("raiz não é DOC_ARQ");
        assertThatThrownBy(() -> ler(cda("66331205000168", "1.000", ativo)))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("número fora do padrão: 1.000");
        assertThatThrownBy(() -> ler(cda("123", "10", ativo)))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("CNPJ do fundo fora do padrão");
        assertThatThrownBy(
                        () -> ler(cda("66331205000168", "10", "<TIT_PUB><APLIC><POS_FIM></POS_FIM></APLIC></TIT_PUB>")))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("MERC_POS_FIM vazio em POS_FIM");
        var dois = cda("66331205000168", "10", ativo)
                .replace("</LISTA_INFORM>", "<INFORM><CNPJ_FDO>1</CNPJ_FDO></INFORM></LISTA_INFORM>");
        assertThatThrownBy(() -> ler(dois))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("2 blocos INFORM");
        var repetido = cda("66331205000168", "10", ativo).replace("<VL_PL>", "<VL_PL>1</VL_PL><VL_PL>");
        assertThatThrownBy(() -> ler(repetido))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("VL_PL repetido");
        var semCabecalho = cda("66331205000168", "10", ativo).replaceAll("<CAB_INFORM>.*</CAB_INFORM>", "");
        assertThatThrownBy(() -> ler(semCabecalho))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("CAB_INFORM ausente em DOC_ARQ");
        assertThatThrownBy(() -> ler(cda("66331205000168", "10", ativo).replace("09/2026", "13/2026")))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("CDA fora do formato conhecido");
        var doctype = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e \"y\">]><DOC_ARQ xmlns=\"urn:cda\"/>";
        assertThatThrownBy(() -> ler(doctype))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("XML ilegível");
    }

    @Test
    void recusaArquivoAcimaDoLimiteSemLer() {
        var grande = new byte[LeitorCarteiraInvestida.LIMITE_BYTES + 1];
        assertThatThrownBy(() -> leitor.ler(grande, "x"))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("XML acima do limite");
        var noLimite = cda("66331205000168", "10", "").getBytes(StandardCharsets.UTF_8);
        assertThat(leitor.ler(noLimite, "x").itens()).isEmpty();
    }

    @Test
    void digitosVerificadores() {
        assertThat(LeitorCarteiraInvestida.cnpjValido("06175696000173")).isTrue();
        assertThat(LeitorCarteiraInvestida.cnpjValido("02773542000122")).isTrue();
        assertThat(LeitorCarteiraInvestida.cnpjValido("42479593000160")).isTrue();
        assertThat(LeitorCarteiraInvestida.cnpjValido("11222333000181")).isTrue();
        assertThat(LeitorCarteiraInvestida.cnpjValido("06175696000172")).isFalse();
        assertThat(LeitorCarteiraInvestida.cnpjValido("06175696000183")).isFalse();
        assertThat(LeitorCarteiraInvestida.cnpjValido("0617569600017")).isFalse();
        assertThat(LeitorCarteiraInvestida.cnpjValido("0617569600017A")).isFalse();
        // resto 0 e 1 dão dígito 0
        assertThat(LeitorCarteiraInvestida.cnpjValido("11444777000161")).isTrue();
        // resto 2 dá dígito 9 (11 − 2), não 0
        assertThat(LeitorCarteiraInvestida.cnpjValido("99962283038869")).isTrue();
        assertThat(LeitorCarteiraInvestida.cnpjValido("99962283038860")).isFalse();
        // os 14 primeiros formam um CNPJ válido, mas são 15 dígitos
        assertThat(LeitorCarteiraInvestida.cnpjValido("424795930001600")).isFalse();
        // ';' é '0' + 11: com os mesmos dígitos verificadores, só a regra "só dígitos" recusa
        assertThat(LeitorCarteiraInvestida.cnpjValido("06175696;00173")).isFalse();
        assertThat(LeitorCarteiraInvestida.cpfValido("52998224725")).isTrue();
        assertThat(LeitorCarteiraInvestida.cpfValido("11144477735")).isTrue();
        assertThat(LeitorCarteiraInvestida.cpfValido("52998224724")).isFalse();
        assertThat(LeitorCarteiraInvestida.cpfValido("52998224715")).isFalse();
        assertThat(LeitorCarteiraInvestida.cpfValido("11111111111")).isFalse();
        assertThat(LeitorCarteiraInvestida.cpfValido("5299822472")).isFalse();
        assertThat(LeitorCarteiraInvestida.cpfValido("5299822472A")).isFalse();
        var avisos = new ArrayList<String>();
        assertThat(LeitorCarteiraInvestida.cnpj("ABCDEFGHIJKL12", "x", avisos)).contains("ABCDEFGHIJKL12");
        assertThat(LeitorCarteiraInvestida.cnpj("617569600017A", "x", avisos)).isEmpty();
        assertThat(avisos).isEmpty();
    }

    @Test
    void decimalComVirgula() {
        assertThat(LeitorCarteiraInvestida.decimal("-1234,56")).isEqualByComparingTo("-1234.56");
        assertThat(LeitorCarteiraInvestida.decimal("7")).isEqualByComparingTo("7");
        assertThatIllegalArgumentException().isThrownBy(() -> LeitorCarteiraInvestida.decimal("1,2,3"));
    }

    @Test
    void codigoAusenteEmDemaisNaoClassificaEEmissorVazioNaoGeraAviso() {
        assertThat(LeitorCarteiraInvestida.classe("DEMAIS_N_CODIF", null)).isEqualTo(Classe.NAO_CLASSIFICADO);
        var c = ler(cda("66331205000168", "10", demais("48", "CRA", emis("", "", ""), "10")));
        assertThat(c.itens().getFirst().emissor()).isNull();
        assertThat(c.avisos()).isEmpty();
    }

    @Test
    void limiteDeTamanhoIncluiOProprioLimite() {
        var noLimite = new byte[LeitorCarteiraInvestida.LIMITE_BYTES];
        assertThatThrownBy(() -> leitor.ler(noLimite, "teste"))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageNotContaining("limite");
        var acima = new byte[LeitorCarteiraInvestida.LIMITE_BYTES + 1];
        assertThatThrownBy(() -> leitor.ler(acima, "teste"))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("acima do limite");
    }
}
