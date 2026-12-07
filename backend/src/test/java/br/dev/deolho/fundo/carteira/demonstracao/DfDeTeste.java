package br.dev.deolho.fundo.carteira.demonstracao;

import br.dev.deolho.fundo.carteira.relatorio.PdfDeTeste;
import java.util.HashSet;
import java.util.Set;

/**
 * Uma Demonstração Financeira de mentira com as armadilhas da real (DF do RURA11 de 30/06/2026): cabeçalho repetido em
 * cada página, célula de emissor em duas linhas e de devedor em quatro, centradas na linha do código; traço na coluna
 * de um ano; nota de cada título pelo número, com as quatro formas de falar de garantia; linha quebrada no hífen
 * ("pré-" / "fixada"); provisões com montante agregado, códigos citados, subitem com percentual e assinatura no fim.
 *
 * <p>Totais da tabela: 2026 = 72.218 + 10.072 + 12.305 − 48.160 = 46.435; 2025 = 60.033 + 20.072 + 12.305 + 884 −
 * 42.741 = 50.553.
 */
public final class DfDeTeste {
    private static final float F = 8;
    private String dataImpressa = "Em 30 de junho de 2026 e 2025.";
    private String total2026 = "46.435";
    private String codigoDaLinha3 = "CRA022007KK";
    private final Set<Integer> semNota = new HashSet<>();
    private boolean comTabela = true;

    public DfDeTeste dataImpressa(String texto) {
        dataImpressa = texto;
        return this;
    }

    public DfDeTeste total2026(String texto) {
        total2026 = texto;
        return this;
    }

    public DfDeTeste codigoDaLinha3(String codigo) {
        codigoDaLinha3 = codigo;
        return this;
    }

    public DfDeTeste semNota(int numero) {
        semNota.add(numero);
        return this;
    }

    public DfDeTeste semTabela() {
        comTabela = false;
        return this;
    }

    private void cabecalho(PdfDeTeste pdf) {
        pdf.em(40, 40, F, "ITAÚ ASSET RURAL FIAGRO RESPONSABILIDADE LIMITADA")
                .em(40, 52, F, "(CNPJ: 42.479.593/0001-60)")
                .em(40, 64, F, "Notas explicativas da administradora e da gestora às demonstrações financeiras")
                .em(40, 76, F, dataImpressa)
                .em(40, 88, F, "(Em milhares de reais, exceto valor unitário das cotas)");
    }

    public byte[] bytes() {
        var pdf = new PdfDeTeste();
        pdf.novaPagina();
        cabecalho(pdf);
        pdf.em(40, 110, F, "5. Aplicações financeiras de natureza ligadas ao Agronegócio")
                .em(40, 122, F, "(d) Certificados de Recebíveis do Agronegócio – CRA:");
        if (comTabela) tabela(pdf);
        pdf.novaPagina();
        cabecalho(pdf);
        float y = 110;
        if (!semNota.contains(1))
            y = paragrafo(
                    pdf,
                    y,
                    "1. O CRA é lastreado em direitos creditórios do agronegócio. A operação conta com as",
                    "seguintes garantias: (i) Aval; e (ii) Alienação Fiduciária. O CRA foi emitido em 12/03/2024,",
                    "sendo adquirido pelo Fundo com a taxa CDI + 4,80%.");
        if (!semNota.contains(2))
            y = paragrafo(
                    pdf,
                    y,
                    "2. O CRA é lastreado em direitos creditórios do agronegócio. A operação conta com garantias.",
                    "O CRA foi emitido em 22/08/2022, sendo adquirido pelo Fundo com a taxa pré-",
                    "fixada 14,08%");
        if (!semNota.contains(3))
            y = paragrafo(
                    pdf,
                    y,
                    "3. O CRA é lastreado em direitos creditórios do agronegócio. A operação conta com a",
                    "seguinte garantia: Cessão Fiduciária. O CRA foi emitido em 07/11/2022, sendo adquirido pelo",
                    "Fundo com a taxa CDI + 5,50%.");
        if (!semNota.contains(4))
            y = paragrafo(
                    pdf,
                    y,
                    "4. O CRA é lastreado em direitos creditórios do agronegócio. A operação não conta com",
                    "garantias. O CRA foi emitido em 15/03/2026, sendo adquirido pelo Fundo com a taxa de",
                    "106,50% do CDI.");
        y = paragrafo(pdf, y, "5. O CRA é lastreado em direitos creditórios do agronegócio. A operação tem fiança.");
        paragrafo(pdf, y, "6. Riscos associados ao Fundo", "Os ativos estão sujeitos a riscos.");
        pdf.novaPagina();
        cabecalho(pdf);
        paragrafo(
                pdf,
                110,
                "21. Informações adicionais",
                "a) Em 30/06/2026 está registrado no Balanço Patrimonial provisão para perdas de Cotas no",
                "montante de R$ (15.285), visto que, o ativo 4JATOMZ4 substituiu o CRA Portal Agro (CRA02300GTM).",
                "Foi adotada provisão equivalente a aproximadamente 95,24% do valor do ativo.",
                "b) Em 30/06/2026 está registrado no Balanço Patrimonial provisão para perdas de",
                "Certificados de Recebíveis do Agronegócio - CRA no montante de R$ (48.160),",
                "decorrente dos CRAs:",
                "b.1) CRA024002S4 - O produtor rural solicitou recuperação judicial. O comitê adotou",
                "provisão de 20%, baseada na cobertura das garantias existentes.",
                "b. 2) CRA022007KK - O ativo encontra-se inadimplente e o devedor ingressou com",
                "pedido de recuperação judicial.",
                "c) Em 30/06/2026, está registrado no Balanço Patrimonial disponibilidades no montante de",
                "R$ (8.424), visto que o caixa negativo foi regularizado.",
                "CONTADOR RESPONSAVEL",
                "d) Em 30/06/2026 provisão para perdas sem montante impresso.");
        return pdf.bytes();
    }

    private static float paragrafo(PdfDeTeste pdf, float y, String... linhas) {
        for (var l : linhas) {
            pdf.em(40, y, F, l);
            y += 12;
        }
        return y + 6;
    }

    private void tabela(PdfDeTeste pdf) {
        pdf.linha(
                150,
                F,
                60,
                "Título",
                110,
                "Emissor",
                200,
                "Rating",
                250,
                "Devedor",
                330,
                "Código",
                362,
                "Ativo",
                400,
                "Vencimento",
                465,
                "2026",
                515,
                "2025");
        // 1: tudo numa linha
        pdf.linha(
                170,
                F,
                40,
                "1",
                62,
                "CRA",
                100,
                "Opea Securitizadora S.A.",
                205,
                "*",
                240,
                "Pessoa Física",
                330,
                "CRA024002S4",
                400,
                "06/05/2030",
                462,
                "72.218",
                512,
                "60.033");
        // 2: emissor em duas linhas e devedor em quatro, centrados na linha do código (195)
        pdf.em(100, 190, F, "Virgo Companhia de").em(100, 200, F, "Securitização.");
        pdf.em(240, 180, F, "Tecnomyl Brasil")
                .em(240, 190, F, "Distribuidora de")
                .em(240, 200, F, "Produtos Agrícolas")
                .em(240, 210, F, "Ltda.");
        pdf.linha(
                195,
                F,
                40,
                "2",
                62,
                "CRA",
                205,
                "*",
                330,
                "CRA022008HL",
                400,
                "24/08/2026",
                462,
                "10.072",
                512,
                "20.072");
        // 3: devedor em duas linhas logo abaixo da célula de quatro
        pdf.em(240, 220, F, "Copagri Comercial").em(240, 230, F, "Paranaesnse Agrícola");
        pdf.linha(
                225,
                F,
                40,
                "3",
                62,
                "CRA",
                100,
                "Opea Securitizadora S.A.",
                205,
                "*",
                330,
                codigoDaLinha3,
                400,
                "18/11/2026",
                462,
                "12.305",
                512,
                "12.305");
        // 4: traço em 2026
        pdf.linha(
                250,
                F,
                40,
                "4",
                62,
                "CRA",
                100,
                "Eco Securitizadora S.A.",
                205,
                "**",
                240,
                "Usina Coruripe",
                330,
                "CRA0190020E",
                400,
                "15/12/2025",
                470,
                "-",
                520,
                "884");
        pdf.linha(
                270,
                F,
                100,
                "Provisão para perdas (***)",
                205,
                "-",
                330,
                "-",
                400,
                "-",
                458,
                "(48.160)",
                508,
                "(42.741)");
        pdf.linha(282, F, 100, "Total", 462, total2026, 512, "50.553");
        pdf.em(40, 296, F, "(*) Os CRA objeto desta emissão não foram objeto de análise de classificação de risco.");
    }
}
