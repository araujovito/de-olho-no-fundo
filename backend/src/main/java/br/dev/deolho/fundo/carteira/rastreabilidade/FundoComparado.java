package br.dev.deolho.fundo.carteira.rastreabilidade;

import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela;
import java.util.List;

/**
 * Um fundo do comparador de rastreabilidade, com o perfil de leitura do relatório da gestora.
 *
 * <p>Regra de escolha (fixada antes de baixar qualquer relatório; ver {@code docs/comparador.md}): no Informe
 * Mensal Fiagro da CVM de 10/2026, entre os 37 fundos abertos a investidores em geral e negociados em bolsa, os
 * de maior PL com CRA ≥ 50% do PL, que tenham CDA em XML e Relatório Gerencial no Fundos.NET nos mesmos trimestres
 * do RURA11 (dez/2025 a set/2026). O maior, Itaúba (PL R$ 4,57 bi), não tem Relatório Gerencial e ficou fora pela
 * regra; vieram Kinea Crédito Agro (R$ 2,15 bi) e XP Crédito Agro (R$ 1,46 bi).
 */
public record FundoComparado(String ticker, String cnpj, String nome, String gestora, PerfilTabela perfil) {

    public static final FundoComparado RURA11 = new FundoComparado(
            "RURA11", "42479593000160", "Itaú Asset Rural Fiagro", "Itaú Asset", PerfilTabela.ITAU_ASSET_RURAL);
    public static final FundoComparado KNCA11 = new FundoComparado(
            "KNCA11", "41745701000137", "Kinea Crédito Agro Fiagro", "Kinea", PerfilTabela.KINEA_CREDITO_AGRO);
    public static final FundoComparado XPAG11 = new FundoComparado(
            "XPAG11", "43741189000186", "XP Crédito Agro Fiagro", "XP Asset", PerfilTabela.XP_CREDITO_AGRO);

    /** O RURA11 primeiro (o fundo do projeto), depois os escolhidos pela regra, em ordem de PL. */
    public static final List<FundoComparado> TODOS = List.of(RURA11, KNCA11, XPAG11);

    public FundoComparado {
        if (!cnpj.matches("\\d{14}")) throw new IllegalArgumentException("CNPJ fora do padrão: " + cnpj);
    }
}
