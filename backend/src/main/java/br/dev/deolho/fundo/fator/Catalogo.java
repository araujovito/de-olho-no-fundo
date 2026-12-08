package br.dev.deolho.fundo.fator;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * As séries de fatores externos que o projeto importa, com a fonte, a licença declarada por ela e o método, e as
 * lacunas: o que foi procurado e não entrou, com o motivo. Licenças conferidas em 07/12/2026 (docs/fontes.md).
 *
 * <p>Nada aqui diz o efeito de um fator sobre um devedor. A série descreve o ambiente; a ligação com a carteira, quando
 * houver, precisa de evidência própria (docs/painel-credito.md).
 */
public final class Catalogo {
    private Catalogo() {}

    public record Fonte(String nome, String pagina, String licenca, String licencaUrl) {}

    /**
     * Uma série. Unidade e especificação são as do catálogo; a Pink Sheet as substitui pelo texto impresso na
     * planilha a cada importação.
     */
    public record Definicao(
            String codigo,
            String nome,
            String grupo,
            Fonte fonte,
            String frequencia,
            String unidade,
            String especificacao,
            String metodo) {}

    public record Lacuna(String assunto, String fonte, String motivo, String conferidoEm) {}

    public static final Fonte CPC = new Fonte(
            "NOAA Climate Prediction Center (CPC)",
            "https://www.cpc.ncep.noaa.gov/products/analysis_monitoring/enso/roni/",
            "Domínio público (informação do National Weather Service/NOAA, governo dos EUA); citar a fonte e não"
                    + " apresentar conteúdo modificado como oficial",
            "https://www.weather.gov/disclaimer");
    public static final Fonte BANCO_MUNDIAL = new Fonte(
            "Banco Mundial, Commodity Markets (Pink Sheet), CMO-Historical-Data-Monthly.xlsx",
            "https://www.worldbank.org/en/research/commodity-markets",
            "Creative Commons Atribuição 4.0 (CC BY 4.0)",
            "https://creativecommons.org/licenses/by/4.0/");
    public static final Fonte ANP = new Fonte(
            "ANP, Série Histórica de Preços de Combustíveis (dados abertos)",
            "https://www.gov.br/anp/pt-br/centrais-de-conteudo/dados-abertos/serie-historica-de-precos-de-combustiveis",
            "Dados abertos do Poder Executivo federal (Decreto nº 8.777/2016, art. 2º, III): livre utilização,"
                    + " creditando a fonte",
            "https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2016/decreto/d8777.htm");
    public static final Fonte CONAB = new Fonte(
            "Conab, Portal de Informações Agropecuárias, LevantamentoGraos.txt",
            "https://portaldeinformacoes.conab.gov.br/download-arquivos.html",
            "Creative Commons Atribuição-SemDerivações 3.0 (CC BY-ND 3.0), a licença declarada no site da Conab; a"
                    + " Conab informa não estar no escopo do Decreto nº 8.777/2016. Valores servidos como impressos,"
                    + " sem conta",
            "https://creativecommons.org/licenses/by-nd/3.0/deed.pt_BR");

    private static final String METODO_INDICE = "Anomalia (ANOM, °C) do trimestre móvel como o CPC publica. Rótulo:"
            + " El Niño se ≥ +0,5 °C, La Niña se ≤ -0,5 °C, Neutro entre os dois (limiar oficial). É a condição do"
            + " trimestre, não um episódio: o CPC só chama de episódio cinco trimestres seguidos além do limiar.";
    private static final String METODO_PROBABILIDADE = "Chance (%) publicada pelo CPC para o trimestre móvel, na"
            + " previsão oficial de probabilidades do ENSO (verificada pelo RONI, limiar ±0,5 °C). O recorte é o mês"
            + " de emissão. Previsão não é observação.";
    private static final String METODO_PINK = "Preço mensal em dólares correntes como a planilha publica; mês sem"
            + " preço (reticências) fica de fora. Sem conversão de moeda nem de unidade.";
    private static final String METODO_CONAB = "Do arquivo da Conab, para cada ano agrícola, só o levantamento mais"
            + " recente; valores como impressos. Linha com área e produção zeradas fica de fora. Recorte: UF · produto ·"
            + " safra.";

    public static final List<Definicao> SERIES = List.of(
            new Definicao(
                    "enso-oni",
                    "ENSO: Oceanic Niño Index (ONI)",
                    "clima",
                    new Fonte(
                            "NOAA Climate Prediction Center (CPC), oni.ascii.txt",
                            "https://www.cpc.ncep.noaa.gov/data/indices/oni.ascii.txt",
                            CPC.licenca(),
                            CPC.licencaUrl()),
                    "trimestral móvel",
                    "°C",
                    "Média móvel de 3 meses da anomalia da temperatura da superfície do mar na região Niño 3.4 (5°N–5°S,"
                            + " 120°–170°W), períodos-base de 30 anos atualizados a cada 5 anos. Desde 2026 o CPC usa"
                            + " o RONI para o monitoramento oficial; o ONI segue publicado e os valores recentes podem"
                            + " mudar por até dois meses",
                    METODO_INDICE),
            new Definicao(
                    "enso-roni",
                    "ENSO: Relative Oceanic Niño Index (RONI)",
                    "clima",
                    new Fonte(
                            "NOAA Climate Prediction Center (CPC), RONI.ascii.txt",
                            "https://www.cpc.ncep.noaa.gov/data/indices/RONI.ascii.txt",
                            CPC.licenca(),
                            CPC.licencaUrl()),
                    "trimestral móvel",
                    "°C",
                    "Média móvel de 3 meses da anomalia na região Niño 3.4 menos a anomalia média dos trópicos (20°N–20°S),"
                            + " ajustada à variância do Niño 3.4; ERSST.v6, base 1991–2020. É o índice que o CPC usa"
                            + " para monitorar e verificar a previsão do ENSO",
                    METODO_INDICE),
            probabilidade("enso-prob-el-nino", "El Niño"),
            probabilidade("enso-prob-neutro", "Neutro"),
            probabilidade("enso-prob-la-nina", "La Niña"),
            pink("pink-ureia", "Ureia", "insumos"),
            pink("pink-dap", "DAP (fosfato diamônico)", "insumos"),
            pink("pink-cloreto-potassio", "Cloreto de potássio", "insumos"),
            pink("pink-brent", "Petróleo Brent", "energia"),
            pink("pink-soja", "Soja", "produtos"),
            pink("pink-milho", "Milho", "produtos"),
            pink("pink-algodao", "Algodão", "produtos"),
            pink("pink-acucar", "Açúcar", "produtos"),
            new Definicao(
                    "anp-diesel-s10",
                    "Diesel S10: preço médio de venda ao consumidor por UF",
                    "energia",
                    ANP,
                    "mensal",
                    "R$/litro",
                    "Óleo diesel B S10, preço de venda ao consumidor em postos revendedores pesquisados pela ANP"
                            + " (Levantamento de Preços de Combustíveis)",
                    "Média aritmética simples dos preços de venda de DIESEL S10 coletados no mês na UF (3 casas),"
                            + " com o número de coletas; sem ponderação por volume ou posto. O diesel S500 (produto"
                            + " DIESEL) não entra. Calculada aqui; não é a média publicada pela ANP."),
            conab(LevantamentoConab.AREA, "Conab: área plantada por UF e cultura", "mil ha", "Área plantada"),
            conab(LevantamentoConab.PRODUCAO, "Conab: produção por UF e cultura", "mil t", "Produção"),
            conab(
                    LevantamentoConab.PRODUTIVIDADE,
                    "Conab: produtividade por UF e cultura",
                    "t/ha",
                    "Produtividade (coluna produtividade_mil_ha_mil_t do arquivo, produção sobre área)"));

    public static final List<Lacuna> LACUNAS = List.of(
            new Lacuna(
                    "ENSO pelo INMET (segunda fonte)",
                    "INMET",
                    "O INMET publica o ENSO em notícias e boletins (texto e PDF), sem série ou arquivo legível por"
                            + " máquina; o portal recusou a conexão automatizada em 07/12/2026. Os boletins do INMET"
                            + " citam o monitoramento do NOAA/CPC, que é a fonte primária usada aqui.",
                    "2026-12-07"),
            new Lacuna(
                    "Previsão de probabilidades do ENSO em arquivo de dados",
                    "NOAA CPC / IRI",
                    "O CPC publica a tabela de probabilidades só em HTML (com arquivo mensal desde abril de 2026); não"
                            + " há CSV, JSON ou texto. A tabela é lida com regras estritas (enso-prob-*); a do IRI não"
                            + " é usada.",
                    "2026-12-07"),
            new Lacuna(
                    "Calendário de plantio e colheita por UF e cultura",
                    "Conab",
                    "O calendário só existe em PDF (publicação \"Calendário de Plantio e Colheita de Grãos no Brasil\""
                            + " e tabelas dentro dos boletins de safra); o Portal de Informações não traz arquivo de"
                            + " dados com ele. Transcrever o PDF seria uma derivação, e a licença declarada pela Conab"
                            + " (CC BY-ND 3.0) não permite derivações.",
                    "2026-12-07"),
            new Lacuna(
                    "Safra 2026/27 (levantamentos em curso)",
                    "Conab",
                    "O LevantamentoGraos.txt do Portal de Informações (modificado em 06/12/2026) termina no 12º"
                            + " levantamento da safra 2025/26; os levantamentos de 2026/27 só estão nos boletins em"
                            + " PDF. Entram quando o arquivo de dados os trouxer.",
                    "2026-12-07"),
            new Lacuna(
                    "Preços agrícolas no Brasil (Cepea) e cotações da B3",
                    "Cepea / B3",
                    "Fora por decisão do projeto: a B3 veda a redistribuição de preços (docs/fontes.md); o Cepea"
                            + " ficou de fora pelo mesmo critério, sem conferência própria da licença.",
                    "2026-12-07"));

    public static Map<String, Definicao> porCodigo() {
        var mapa = new LinkedHashMap<String, Definicao>();
        for (var d : SERIES) mapa.put(d.codigo(), d);
        return mapa;
    }

    private static Definicao probabilidade(String codigo, String fase) {
        return new Definicao(
                codigo,
                "ENSO: probabilidade de " + fase + " (previsão oficial do CPC)",
                "clima",
                new Fonte(
                        "NOAA Climate Prediction Center (CPC), Official NOAA CPC ENSO Probabilities",
                        "https://www.cpc.ncep.noaa.gov/products/analysis_monitoring/enso/roni/probabilities/",
                        CPC.licenca(),
                        CPC.licencaUrl()),
                "trimestral móvel",
                "%",
                "Chance de " + fase + " no trimestre móvel, por consenso da equipe do CPC com vários modelos",
                METODO_PROBABILIDADE);
    }

    private static Definicao pink(String codigo, String nome, String grupo) {
        return new Definicao(
                codigo,
                nome + " (Pink Sheet)",
                grupo,
                BANCO_MUNDIAL,
                "mensal",
                "a da planilha",
                "a da planilha",
                METODO_PINK);
    }

    private static Definicao conab(String codigo, String nome, String unidade, String especificacao) {
        return new Definicao(codigo, nome, "safra", CONAB, "por levantamento", unidade, especificacao, METODO_CONAB);
    }
}
