package br.dev.deolho.fundo;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Identidade confirmada separadamente do ISIN declarado pelo administrador. Triagem congelada em novembro/2026. */
final class IdentidadesFiiPapel {
    private static final LocalDate COMPETENCIA = LocalDate.of(2026, 11, 1);
    private static final String FONTE_TRIAGEM =
            "https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_2026.zip";

    public record AliasTicker(String ticker, LocalDate fimExclusivo, String fonteUrl) {}

    public record Identidade(
            String cnpjClasse,
            String fonteTicker,
            LocalDate competenciaTriagem,
            String publicoAlvoNaTriagem,
            String fonteTriagem,
            int ordemTriagem,
            List<AliasTicker> aliases,
            String isinNegociacaoConfirmado,
            String observacao) {}

    static final Map<String, Identidade> FUNDOS = Map.ofEntries(
            Map.entry(
                    "KNCR11",
                    comum(
                            "16706958000132",
                            1,
                            "https://www.kinea.com.br/fundos/fundo-imobiliario-kinea-rendimentos-kncr11/")),
            Map.entry("MXRF11", comum("97521225000125", 2, "https://www.xpasset.com.br/fundos/maxi-renda/")),
            Map.entry(
                    "PCIP11",
                    new Identidade(
                            "28729197000113",
                            "https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1390374",
                            COMPETENCIA,
                            "INVESTIDORES EM GERAL",
                            FONTE_TRIAGEM,
                            3,
                            List.of(new AliasTicker(
                                    "CVBI11",
                                    LocalDate.of(2025, 9, 24),
                                    "https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=993716")),
                            "BRPCIPCTF003",
                            "Mesmo CNPJ do antigo CVBI11. O ISIN declarado no informe pode diferir do ISIN de negociação; "
                                    + "não somamos carteiras de outras classes nem presumimos carteira trimestral atual.")),
            Map.entry(
                    "IRIM11",
                    comum(
                            "41076564000195",
                            4,
                            "https://iridiumgestao.com.br/wp-content/uploads/2026/12/Relatorio-Mensal-IRIM11-202611.pdf#page=2")),
            Map.entry(
                    "KNUQ11",
                    comum("42754362000118", 5, "https://www.kinea.com.br/fundos/fundo-imobiliario-kinea-unique/")),
            Map.entry("RECR11", comum("28152272000126", 6, "https://rec-gestao.com/fundo-rec/recr11/")),
            Map.entry(
                    "HCTR11",
                    comum(
                            "30248180000196",
                            7,
                            "https://www.b3.com.br/data/files/9E/D6/73/4F/34440710F4D5B107AC094EA8/Prospecto%20Definitivo_13.02.2020.pdf#page=1")),
            Map.entry(
                    "KNSC11",
                    comum(
                            "35864448000138",
                            8,
                            "https://www.kinea.com.br/fundos/fundo-imobiliario-kinea-securities-knsc11/")),
            Map.entry(
                    "MCCI11",
                    comum(
                            "23648935000184",
                            9,
                            "https://documentos-fundos.b3.com.br/documents/d/guest/ENDD_2022-01-10T19-45-33-297-pdf#page=3")));

    static final Map<String, String> CLASSES = FUNDOS.entrySet().stream()
            .collect(Collectors.toUnmodifiableMap(
                    Map.Entry::getKey, e -> e.getValue().cnpjClasse()));

    private static Identidade comum(String cnpj, int ordem, String fonteTicker) {
        return new Identidade(
                cnpj, fonteTicker, COMPETENCIA, "INVESTIDORES EM GERAL", FONTE_TRIAGEM, ordem, List.of(), null, null);
    }

    private IdentidadesFiiPapel() {}
}
