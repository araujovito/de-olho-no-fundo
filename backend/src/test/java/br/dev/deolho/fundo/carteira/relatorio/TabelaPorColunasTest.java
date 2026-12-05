package br.dev.deolho.fundo.carteira.relatorio;

import static br.dev.deolho.fundo.carteira.relatorio.PerfilTabela.KINEA_CREDITO_AGRO;
import static br.dev.deolho.fundo.carteira.relatorio.PerfilTabela.XP_CREDITO_AGRO;
import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela.Campo;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela.Coluna;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela.PorColunas;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Leitura por colunas ({@link PerfilTabela.PorColunas}) em PDFs montados com as armadilhas dos relatórios reais da
 * Kinea e da XP: cabeçalho em três linhas com palavras repetidas, código alinhado à esquerda colado no devedor, nome
 * quebrado acima e abaixo da linha dos valores, rodapé por cima da tabela, texto invisível fora da página, total sem
 * rótulo e colunas que mudam de lugar entre páginas.
 */
class TabelaPorColunasTest {
    private final ExtratorRelatorioGerencial extrator = new ExtratorRelatorioGerencial();

    // ------------------------------------------------------------------ Kinea

    /** Cabeçalho da Kinea de set/2026: "SALDO", "TAXA", "MTM", "ATIVO" e "AQUISIÇÃO" aparecem duas vezes. */
    private static PdfDeTeste cabecalhoKinea(PdfDeTeste pdf) {
        return pdf.em(383, 157, 6, "SALDO")
                .linha(161, 6, 90, "CÓDIGO", 116, "DO", 303, "TAXA", 420, "SALDO", 445, "MTM")
                .linha(
                        164,
                        6,
                        39,
                        "#",
                        58,
                        "ATIVO",
                        162,
                        "DEVEDOR",
                        221,
                        "EMISSOR",
                        254,
                        "INDEXADOR",
                        335,
                        "TAXA",
                        353,
                        "MTM",
                        376,
                        "AQUISIÇÃO",
                        463,
                        "%",
                        471,
                        "da",
                        480,
                        "CARTEIRA")
                .linha(168, 6, 98, "ATIVO", 294, "AQUISIÇÃO")
                .linha(172, 6, 375, "(R$", 386, "milhões)");
    }

    private static Object[] kinea(
            String n,
            String tipo,
            String codigo,
            String devedor,
            String indexador,
            String taxaAquisicao,
            String taxaMtm,
            String saldoAquisicao,
            String saldoMtm,
            String pct) {
        return new Object[] {
            41,
            n,
            60,
            tipo,
            88,
            codigo,
            162,
            devedor,
            232,
            "-",
            262,
            indexador,
            302,
            taxaAquisicao,
            342,
            taxaMtm,
            385,
            saldoAquisicao,
            430,
            saldoMtm,
            478,
            pct
        };
    }

    @Test
    void kineaLeOSaldoMtmEATaxaDeAquisicaoESeparaOCaixa() {
        var pdf = cabecalhoKinea(new PdfDeTeste())
                .linha(
                        184,
                        6,
                        kinea(
                                "1",
                                "FIDC",
                                "5638424SN2",
                                "Citrosuco",
                                "IPCA +",
                                "8,00%",
                                "8,00%",
                                "200,7",
                                "200,7",
                                "9,3%"))
                .linha(
                        196,
                        6,
                        kinea(
                                "2",
                                "CRA",
                                "CRA02500A15",
                                "Zilor 2",
                                "Prefixado",
                                "17,39%",
                                "16,39%",
                                "58,2",
                                "54,5",
                                "2,5%"))
                .linha(208, 6, kinea("3", "LCI", "-", "LCI", "%CDI", "-", "90,00%", "201,1", "201,1", "9,3%"))
                .linha(
                        220,
                        6,
                        41,
                        "4",
                        63,
                        "Cx.",
                        106,
                        "-",
                        142,
                        "Títulos Públicos Federais",
                        232,
                        "-",
                        270,
                        "-",
                        309,
                        "-",
                        350,
                        "-",
                        385,
                        "102,3",
                        430,
                        "102,3",
                        478,
                        "4,7%")
                .linha(240, 6, 60, "Total", 383, "2.241,6", 428, "2.164,5", 475, "100,0%");
        var rel = extrator.extrair(pdf.bytes(), "kinea", KINEA_CREDITO_AGRO);

        assertThat(rel.perfil()).isEqualTo("kinea-credito-agro");
        assertThat(rel.totalMilhoes()).isEqualByComparingTo("2164.5");
        assertThat(rel.linhasIncompletas()).isEmpty();
        assertThat(rel.linhas()).extracting(Linha::ordem).containsExactly(1, 2, 3, 4);
        var citrosuco = rel.linhas().get(0);
        assertThat(citrosuco.devedor()).contains("Citrosuco");
        assertThat(citrosuco.tipo()).contains("FIDC");
        assertThat(citrosuco.indexador()).isEqualTo("IPCA+");
        assertThat(citrosuco.taxa()).isEqualByComparingTo("8.00");
        assertThat(citrosuco.valorMilhoes()).isEqualByComparingTo("200.7");
        assertThat(citrosuco.percentualPl()).isEqualByComparingTo("9.3");
        assertThat(citrosuco.setor()).isEmpty();
        var zilor = rel.linhas().get(1);
        assertThat(zilor.devedor()).contains("Zilor 2");
        assertThat(zilor.indexador())
                .as("Prefixado vira Pré, como a conciliação lê")
                .isEqualTo("Pré");
        assertThat(zilor.taxa()).as("taxa de aquisição, não a MTM").isEqualByComparingTo("17.39");
        assertThat(zilor.valorMilhoes()).as("saldo MTM, não o de aquisição").isEqualByComparingTo("54.5");
        var lci = rel.linhas().get(2);
        assertThat(lci.devedor()).as("LCI é caixa").isEmpty();
        assertThat(lci.tipo()).isEmpty();
        assertThat(lci.tipoInformado()).isEqualTo("LCI");
        assertThat(lci.taxa()).as("\"-\" na taxa é ausência").isNull();
        var titulos = rel.linhas().get(3);
        assertThat(titulos.devedor())
                .as("Cx. é caixa, mesmo com texto na coluna de devedor")
                .isEmpty();
        assertThat(titulos.indexador()).isEmpty();
        assertThat(titulos.origem().pagina()).isEqualTo(1);
        assertThat(titulos.origem().y0()).isLessThan(titulos.origem().y1());
    }

    /**
     * Kinea de dez/2025: código e devedor alinhados à esquerda, a 9 pt um do outro em fonte de 7 pt. Com o vão de uma
     * fonte e meia do outro perfil, viravam uma célula só e o devedor sumia; e o "-" do código, colado no início da
     * coluna, ficava mais perto do centro da coluna de tipo.
     */
    @Test
    void kineaComCodigoAlinhadoAEsquerdaNaoEngoleODevedor() {
        var pdf = new PdfDeTeste()
                .em(386, 151, 6, "SALDO")
                .linha(155, 6, 86, "CÓDIGO", 113, "DO", 304, "TAXA", 423, "SALDO", 448, "MTM")
                .linha(
                        159,
                        6,
                        34,
                        "#",
                        53,
                        "ATIVO",
                        134,
                        "DEVEDOR",
                        217,
                        "EMISSOR",
                        253,
                        "INDEXADOR",
                        337,
                        "TAXA",
                        354,
                        "MTM",
                        379,
                        "AQUISIÇÃO",
                        468,
                        "%",
                        476,
                        "da",
                        485,
                        "CARTEIRA")
                .linha(163, 6, 94, "ATIVO", 295, "AQUISIÇÃO")
                .linha(
                        179,
                        7,
                        34,
                        "1",
                        56,
                        "CRA",
                        79,
                        "CRA02300MOQ",
                        139,
                        "Minerva 2",
                        226,
                        "VIRG",
                        262,
                        "IPCA +",
                        303,
                        "7,14%",
                        345,
                        "8,76%",
                        389,
                        "14,7",
                        435,
                        "14,1",
                        484,
                        "0,6%")
                .linha(
                        192, 7, 34, "2", 57, "LCI", 79, "-", 139, "LCI", 265, "%CDI", 310, "-", 343, "96,37%", 387,
                        "157,3", 434, "157,3", 484, "6,6%")
                .linha(205, 7, 54, "Total", 384, "171,9", 431, "171,4", 480, "100,0%");
        var rel = extrator.extrair(pdf.bytes(), "kinea-dez", KINEA_CREDITO_AGRO);
        assertThat(rel.linhas())
                .extracting(l -> l.devedor().orElse("(caixa)"), Linha::tipoInformado)
                .containsExactly(tuple("Minerva 2", "CRA"), tuple("(caixa)", "LCI"));
    }

    @Test
    void totalSemValorRecusa() {
        var pdf = cabecalhoKinea(new PdfDeTeste())
                .linha(
                        184,
                        6,
                        kinea(
                                "1",
                                "CRA",
                                "CRA022007KI",
                                "Cocal",
                                "IPCA +",
                                "8,09%",
                                "10,65%",
                                "121,4",
                                "110,2",
                                "5,1%"))
                .linha(200, 6, 60, "Total", 478, "100,0%");
        assertThatThrownBy(() -> extrator.extrair(pdf.bytes(), "kinea", KINEA_CREDITO_AGRO))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("linha de total sem valor: Total 100,0%");
    }

    @Test
    void linhaSemPercentualFicaIncompletaENaoEntra() {
        var pdf = cabecalhoKinea(new PdfDeTeste())
                .linha(
                        184,
                        6,
                        kinea("1", "CRA", "CRA022007KI", "Cocal", "IPCA +", "8,09%", "10,65%", "121,4", "110,2", "-"))
                .linha(
                        196,
                        6,
                        kinea("2", "CRA", "CRA022007EP", "Klabin", "IPCA +", "7,65%", "7,76%", "76,2", "72,2", "3,3%"))
                .linha(212, 6, 60, "Total", 383, "197,6", 428, "182,4", 475, "100,0%");
        var rel = extrator.extrair(pdf.bytes(), "kinea", KINEA_CREDITO_AGRO);
        assertThat(rel.linhas()).extracting(l -> l.devedor().orElseThrow()).containsExactly("Klabin");
        assertThat(rel.linhas().getFirst().ordem()).isEqualTo(1);
        assertThat(rel.linhasIncompletas()).singleElement().asString().startsWith("p.1: 1 CRA CRA022007KI Cocal");
    }

    @Test
    void semTotalRecusaComONomeDoPerfil() {
        var pdf = cabecalhoKinea(new PdfDeTeste())
                .linha(
                        184,
                        6,
                        kinea(
                                "1",
                                "CRA",
                                "CRA022007KI",
                                "Cocal",
                                "IPCA +",
                                "8,09%",
                                "10,65%",
                                "121,4",
                                "110,2",
                                "5,1%"));
        assertThatThrownBy(() -> extrator.extrair(pdf.bytes(), "kinea", KINEA_CREDITO_AGRO))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("linha de total não encontrada (perfil kinea-credito-agro)");
    }

    @Test
    void cabecalhoSemUmaColunaRecusa() {
        var pdf = new PdfDeTeste()
                .em(383, 157, 6, "SALDO")
                .linha(161, 6, 90, "CÓDIGO", 116, "DO", 303, "TAXA", 445, "MTM") // falta o segundo SALDO
                .linha(
                        164,
                        6,
                        39,
                        "#",
                        58,
                        "ATIVO",
                        162,
                        "DEVEDOR",
                        221,
                        "EMISSOR",
                        254,
                        "INDEXADOR",
                        335,
                        "TAXA",
                        353,
                        "MTM",
                        463,
                        "%",
                        471,
                        "da",
                        480,
                        "CARTEIRA")
                .linha(200, 6, 60, "Total", 428, "1,0", 475, "100,0%");
        assertThatThrownBy(() -> extrator.extrair(pdf.bytes(), "kinea", KINEA_CREDITO_AGRO))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("cabeçalho sem a coluna SALDO MTM (perfil kinea-credito-agro)");
    }

    @Test
    void tituloDeVariasPalavrasSemAsSeguintesRecusa() {
        var pdf = new PdfDeTeste()
                .em(383, 157, 6, "SALDO")
                .linha(161, 6, 90, "CÓDIGO", 303, "TAXA", 420, "SALDO", 445, "MTM") // "DO" ausente
                .linha(
                        164,
                        6,
                        39,
                        "#",
                        58,
                        "ATIVO",
                        162,
                        "DEVEDOR",
                        221,
                        "EMISSOR",
                        254,
                        "INDEXADOR",
                        335,
                        "TAXA",
                        353,
                        "MTM",
                        463,
                        "%",
                        471,
                        "da",
                        480,
                        "CARTEIRA")
                .linha(200, 6, 60, "Total", 428, "1,0", 475, "100,0%");
        assertThatThrownBy(() -> extrator.extrair(pdf.bytes(), "kinea", KINEA_CREDITO_AGRO))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("cabeçalho sem a coluna CÓDIGO DO");
    }

    // ------------------------------------------------------------------ XP

    /** Cabeçalho do Book de Crédito da XP, deslocado {@code dx} pontos (a segunda página vem 20 pt à esquerda). */
    private static PdfDeTeste cabecalhoXp(PdfDeTeste pdf, float dx) {
        return pdf.linha(112, 6, 199 + dx, "Emissão", 273 + dx, "Vol.", 287 + dx, "(BRL", 511 + dx, "Taxa")
                .linha(
                        116,
                        6,
                        35 + dx,
                        "Código",
                        82 + dx,
                        "Securitizadora",
                        150 + dx,
                        "Devedor",
                        243 + dx,
                        "Qnt",
                        311 + dx,
                        "Duration",
                        342 + dx,
                        "(anos)",
                        371 + dx,
                        "%",
                        379 + dx,
                        "PL",
                        396 + dx,
                        "Data",
                        413 + dx,
                        "Aquis.",
                        446 + dx,
                        "Vcto.",
                        477 + dx,
                        "Index.",
                        536 + dx,
                        "Periodicidade")
                .linha(120, 6, 202 + dx, "/", 206 + dx, "Série", 281 + dx, "MM)", 504 + dx, "Emissão");
    }

    private static Object[] xp(
            float dx,
            String codigo,
            String securitizadora,
            String devedor,
            String vol,
            String pct,
            String indexador,
            String taxa) {
        return new Object[] {
            27 + dx,
            codigo,
            92 + dx,
            securitizadora,
            154 + dx,
            devedor,
            205 + dx,
            "1/1",
            239 + dx,
            "10.000",
            281 + dx,
            vol,
            331 + dx,
            "1,00",
            372 + dx,
            pct,
            406 + dx,
            "set/25",
            446 + dx,
            "set/30",
            480 + dx,
            indexador,
            510 + dx,
            taxa,
            549 + dx,
            "Mensal"
        };
    }

    @Test
    void xpTipoPeloCodigoNomeQuebradoRodapeTextoInvisivelETotalSemRotulo() {
        var pdf = cabecalhoXp(new PdfDeTeste(), 0)
                .em(-57, 116, 9, "767171") // fora da página, antes de "Código"
                .linha(
                        133,
                        6,
                        21,
                        "Figtree OPP2 FIDC",
                        105,
                        "-",
                        138,
                        "Figtree OPP2 FIDC",
                        212,
                        "-",
                        238,
                        "107.538",
                        279,
                        "110,41",
                        331,
                        "0,83",
                        372,
                        "7,5%",
                        407,
                        "jul/26",
                        454,
                        "-",
                        480,
                        "CDI +",
                        518,
                        "-",
                        558,
                        "-")
                .linha(150, 6, xp(0, "CRA02500810", "Opea Sec.", "ACP IV", "67,88", "4,6%", "CDI +", "4,50%"))
                .em(60, 153, 6, "XPAG.xpasset.com.br | Canal do Investidor: ri@xpasset.com.br")
                .linha(167, 6, xp(0, "22E1056953", "Opea Sec.", "Maqcampo", "9,50", "0,6%", "IPCA +", "8,67%"))
                .novaPagina();
        cabecalhoXp(pdf, -20)
                .em(119, 131, 6, "Agroforte FIAGRO")
                .linha(
                        134,
                        6,
                        -3,
                        "Agroforte FIAGRO SR4",
                        86,
                        "-",
                        189,
                        "-",
                        210,
                        "4.223",
                        241,
                        "4,52",
                        290,
                        "-",
                        351,
                        "0,3%",
                        375,
                        "ago/25",
                        433,
                        "-",
                        460,
                        "CDI +",
                        490,
                        "4,00%",
                        538,
                        "-")
                .em(138, 138, 6, "SR4")
                .linha(151, 6, xp(-20, "ABC", "Riza Sec", "Sem tipo", "1,00", "0,1%", "Selic", "1,00%"))
                .linha(170, 6, 240, "126,81", 290, "1,87");
        var rel = extrator.extrair(pdf.bytes(), "xp", XP_CREDITO_AGRO);

        assertThat(rel.totalMilhoes()).as("total sem rótulo, só com o volume").isEqualByComparingTo("126.81");
        assertThat(rel.linhasIncompletas()).isEmpty();
        assertThat(rel.linhas())
                .extracting(l -> l.devedor().orElseThrow(), l -> l.tipo().orElse("-"), Linha::tipoInformado)
                .containsExactly(
                        tuple("Figtree OPP2 FIDC", "FIDC", "FIDC"),
                        tuple("ACP IV", "CRA", "CRA"),
                        tuple("Maqcampo", "CRI", "CRI"),
                        tuple("Agroforte FIAGRO SR4", "FIAGRO", "FIAGRO"),
                        tuple("Sem tipo", "-", "ABC"));
        assertThat(rel.linhas())
                .extracting(Linha::valorMilhoes)
                .map(Object::toString)
                .containsExactly("110.41", "67.88", "9.50", "4.52", "1.00");
        assertThat(rel.linhas()).extracting(Linha::indexador).containsExactly("CDI+", "CDI+", "IPCA+", "CDI+", "Selic");
        assertThat(rel.linhas().get(0).taxa()).isNull();
        assertThat(rel.linhas().get(1).taxa()).isEqualByComparingTo("4.50");
        assertThat(rel.linhas().get(1).percentualPl()).isEqualByComparingTo("4.6");
        var agroforte = rel.linhas().get(3);
        assertThat(agroforte.origem().pagina()).isEqualTo(2);
        assertThat(agroforte.origem().y1())
                .as("a origem cobre as linhas de continuação")
                .isGreaterThanOrEqualTo(138);
    }

    @Test
    void continuacaoLongeDemaisEhDescartada() {
        var pdf = cabecalhoXp(new PdfDeTeste(), 0)
                .linha(150, 6, xp(0, "CRA02500810", "Opea Sec.", "ACP IV", "67,88", "4,6%", "CDI +", "4,50%"))
                .em(154, 160.5f, 6, "longe") // 10,5 pt abaixo: mais que uma fonte e meia (9 pt)
                .em(154, 156, 6, "perto") // 6 pt abaixo
                .linha(180, 6, 281, "67,88");
        var rel = extrator.extrair(pdf.bytes(), "xp", XP_CREDITO_AGRO);
        assertThat(rel.linhas()).singleElement().satisfies(l -> assertThat(l.devedor())
                .contains("ACP IV perto"));
    }

    @Test
    void tituloGrandeEncerraATabelaDaPagina() {
        var pdf = cabecalhoXp(new PdfDeTeste(), 0)
                .linha(150, 6, xp(0, "CRA02500810", "Opea Sec.", "ACP IV", "67,88", "4,6%", "CDI +", "4,50%"))
                .em(40, 170, 12, "Seção seguinte")
                .linha(190, 6, xp(0, "CRA0220079D", "Vert", "BRF", "58,96", "4,0%", "IPCA +", "6,48%"))
                .novaPagina();
        cabecalhoXp(pdf, 0).linha(150, 6, 281, "67,88");
        var rel = extrator.extrair(pdf.bytes(), "xp", XP_CREDITO_AGRO);
        assertThat(rel.linhas()).extracting(l -> l.devedor().orElseThrow()).containsExactly("ACP IV");
        assertThat(rel.origemTotal().pagina()).isEqualTo(2);
    }

    @Test
    void paginaSemCabecalhoEhIgnoradaEASeguinteLida() {
        var pdf = new PdfDeTeste()
                .em(40, 60, 12, "Carta do gestor")
                .linha(100, 6, 281, "1,00")
                .novaPagina();
        cabecalhoXp(pdf, 0)
                .linha(150, 6, xp(0, "CRA02500810", "Opea Sec.", "ACP IV", "67,88", "4,6%", "CDI +", "4,50%"))
                .linha(170, 6, 281, "67,88");
        var rel = extrator.extrair(pdf.bytes(), "xp", XP_CREDITO_AGRO);
        assertThat(rel.linhas()).hasSize(1);
        assertThat(rel.totalMilhoes()).isEqualByComparingTo("67.88");
    }

    @Test
    void colunasDoPerfilForaDaOrdemDaPaginaRecusam() {
        var invertido = new PorColunas(
                "invertido",
                List.of("Código", "Securitizadora"),
                8f,
                List.of(
                        new Coluna(Campo.CODIGO, 1, "Código"), new Coluna(Campo.VALOR_MILHOES, 1, "Vol."),
                        new Coluna(Campo.DEVEDOR, 1, "Devedor"), new Coluna(Campo.PERCENTUAL_PL, 1, "%", "PL")),
                Optional.empty(),
                Map.of(),
                List.of(),
                Set.of(),
                Map.of(),
                List.of());
        var pdf = cabecalhoXp(new PdfDeTeste(), 0).linha(170, 6, 281, "67,88");
        assertThatThrownBy(() -> extrator.extrair(pdf.bytes(), "xp", invertido))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("colunas fora de ordem no cabeçalho: Devedor");
    }

    // ------------------------------------------------------------------ perfil

    @Test
    void perfilPrecisaDeUmaColunaDeDevedorValorEPercentual() {
        var semDevedor = List.of(new Coluna(Campo.VALOR_MILHOES, 1, "Vol."), new Coluna(Campo.PERCENTUAL_PL, 1, "%"));
        assertThatThrownBy(() -> new PorColunas(
                        "x",
                        List.of("a"),
                        8f,
                        semDevedor,
                        Optional.empty(),
                        Map.of(),
                        List.of(),
                        Set.of(),
                        Map.of(),
                        List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("perfil x precisa de exatamente uma coluna DEVEDOR");
        var doisValores = List.of(
                new Coluna(Campo.DEVEDOR, 1, "D"),
                new Coluna(Campo.VALOR_MILHOES, 1, "V"),
                new Coluna(Campo.VALOR_MILHOES, 2, "V"),
                new Coluna(Campo.PERCENTUAL_PL, 1, "%"));
        assertThatThrownBy(() -> new PorColunas(
                        "x",
                        List.of("a"),
                        8f,
                        doisValores,
                        Optional.empty(),
                        Map.of(),
                        List.of(),
                        Set.of(),
                        Map.of(),
                        List.of()))
                .hasMessage("perfil x precisa de exatamente uma coluna VALOR_MILHOES");
        var semPercentual = List.of(new Coluna(Campo.DEVEDOR, 1, "D"), new Coluna(Campo.VALOR_MILHOES, 1, "V"));
        assertThatThrownBy(() -> new PorColunas(
                        "x",
                        List.of("a"),
                        8f,
                        semPercentual,
                        Optional.empty(),
                        Map.of(),
                        List.of(),
                        Set.of(),
                        Map.of(),
                        List.of()))
                .hasMessage("perfil x precisa de exatamente uma coluna PERCENTUAL_PL");
    }

    @Test
    void colunaPrecisaDeTituloEOcorrenciaPositiva() {
        assertThatThrownBy(() -> new Coluna(Campo.OUTRA, 0, "A")).hasMessage("ocorrência começa em 1");
        assertThatThrownBy(() -> new Coluna(Campo.OUTRA, 1)).hasMessage("coluna sem título");
        assertThat(new Coluna(Campo.OUTRA, 1, "A").ocorrencia()).isEqualTo(1);
    }
}
