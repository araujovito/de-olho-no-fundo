package br.dev.deolho.fundo.carteira.lookthrough;

import br.dev.deolho.fundo.carteira.lookthrough.Sucessao.CraOriginal;
import br.dev.deolho.fundo.carteira.lookthrough.Sucessao.Evidencia;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

/**
 * Os casos de recuperação do RURA11 registrados com evidência (conferidos em 05/12/2026; ver
 * {@code docs/lookthrough.md}). Um caso novo entra aqui só com o id e a página do documento que o afirma.
 */
public final class Sucessoes {
    private Sucessoes() {}

    public static final Sucessao PORTAL_AGRO = new Sucessao(
            "Portal Agro",
            new CraOriginal(
                    "41534746000162",
                    LocalDate.of(2050, 12, 30),
                    new BigDecimal("6"),
                    YearMonth.of(2025, 12),
                    "conciliação de dez/2025: linha \"Portal Agro, CRA, CDI+ 6,00%, R$ 16,2 mi\" (relatório id 1082759, "
                            + "p. 11) ↔ TIT_AGRO_CRED_PRIV[30], R$ 16,22 mi, CDI + 6"),
            "63884798000100",
            "JATOBÁ FIAGRO DIREITOS CREDITÓRIOS NÃO PADRONIZADO",
            YearMonth.of(2025, 12),
            List.of(
                    new Evidencia(
                            "Relatório Gerencial out/2026",
                            1385016,
                            4,
                            "Em Portal Agro, tivemos a conclusão do leilão das UPIs, e a estratégia da reestruturação do "
                                    + "caso teve êxito, com o Fiagro Jatobá - veículo que consolidou os CRAs - sendo o "
                                    + "ganhador do leilão",
                            true),
                    new Evidencia(
                            "Demonstrações Financeiras jun/2026, nota 21 (via docs/auditoria-df-2026-06.md)",
                            1329258,
                            null,
                            "provisão da cota Jatobá, que substituiu o CRA Portal Agro",
                            true),
                    new Evidencia(
                            "cadastro do Fundos.NET (listagem por CNPJ)",
                            0,
                            null,
                            "63884798000100: JATOBÁ FIAGRO DIREITOS CREDITÓRIOS NÃO PADRONIZADO",
                            true)),
            List.of(
                    "a página da nota 21 da DF não está registrada na auditoria; o arquivo da DF não foi baixado de novo",
                    "o relatório chama a cota de \"Portal Agro\" (tipo FIAGRO) e não de Jatobá: o nome Jatobá vem do "
                            + "texto do relatório de out/2026 e do cadastro; a cota é ligada à linha pela conciliação"));

    public static final Sucessao CONSENTINI = new Sucessao(
            "Consentini",
            new CraOriginal(
                    "41811375000119",
                    LocalDate.of(2030, 5, 6),
                    new BigDecimal("4.8"),
                    YearMonth.of(2026, 6),
                    "conciliação de dez/2025 e mar/2026, etapa 1, confiança alta (R$ 66,1 e 69,1 mi no relatório; "
                            + "R$ 66,07 e 69,11 mi na CDA); a DF de jun/2026 traz o CRA CRA024002S4 com devedor "
                            + "\"Pessoa Física\" e taxa CDI + 4,80%, coerente com a Consentini"),
            "61080311000100",
            "TPUO FUNDO DE INVESTIMENTO NAS CADEIAS PRODUTIVAS DO AGRONEGÓCIO FIAGRO - " + "RESPONSABILIDADE LIMITADA",
            YearMonth.of(2026, 9),
            List.of(
                    new Evidencia(
                            "Relatório Gerencial out/2026",
                            1385016,
                            4,
                            "atualizando sobre a resolução do caso de Consentini, neste mês de outubro concluímos o rito "
                                    + "dos leilões e, conforme o esperado, não tivemos compradores e seguimos com a "
                                    + "adjudicação dessa metade da fazenda em nome do Fiagro TPUO",
                            true),
                    new Evidencia(
                            "Relatório Gerencial set/2026",
                            1350030,
                            4,
                            "recebendo via dação em pagamento a metade da fazenda que era de titularidade do avalista e "
                                    + "sócio do devedor, bem como a posse do imóvel todo",
                            false),
                    new Evidencia(
                            "Relatório Gerencial set/2026",
                            1350030,
                            11,
                            "Fiagro Consentini | Fiagro Terras | GO - TO | Terras | FIAGRO | CDI+ 0,00% 54,5 e "
                                    + "CDI+ 4,80% 11,6",
                            false),
                    new Evidencia(
                            "cadastro do Fundos.NET (listagem por CNPJ)",
                            0,
                            null,
                            "61080311000100: TPUO FUNDO DE INVESTIMENTO NAS CADEIAS PRODUTIVAS DO AGRONEGÓCIO FIAGRO",
                            true)),
            List.of(
                    "nenhum documento traz o nome Consentini ao lado do código ou do emissor do CRA: a DF dá o devedor "
                            + "como \"Pessoa Física\"; a ligação CRA → Consentini é a da conciliação",
                    "o relatório chama a cota de \"Fiagro Consentini\"; o texto chama o veículo de \"Fiagro TPUO\"; as "
                            + "duas linhas de cota (R$ 54,5 e 11,6 mi) batem com as duas posições do fundo "
                            + "61080311000100 na CDA (R$ 54,49 e 11,55 mi) pela conciliação, não por um documento"));

    public static final List<Sucessao> REGISTRADAS = List.of(PORTAL_AGRO, CONSENTINI);

    /** A sucessão cujo veículo é o fundo, se houver. */
    public static Optional<Sucessao> doVeiculo(String cnpj) {
        return REGISTRADAS.stream().filter(s -> s.veiculo().equals(cnpj)).findFirst();
    }
}
