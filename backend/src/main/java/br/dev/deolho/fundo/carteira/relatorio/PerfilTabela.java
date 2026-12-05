package br.dev.deolho.fundo.carteira.relatorio;

import java.util.List;
import java.util.Set;

/**
 * Como a tabela de devedores de uma gestora aparece no PDF. Um layout novo é um perfil novo, não um desvio
 * dentro do extrator.
 *
 * @param inicioCabecalho  primeiras palavras da linha de cabeçalho, que marca o começo da tabela na página
 * @param colunasTexto     colunas de texto livre, da esquerda para a direita; as duas primeiras são
 *                         alinhadas à esquerda (vale a fronteira do cabeçalho), as demais são centralizadas
 * @param primeiraNumerica cabeçalho da primeira coluna do lado direito, a partir da qual o valor é
 *                         reconhecido pelo formato (tipo, indexador, taxa, R$, %PL), não pela posição
 * @param tipos            tipos de instrumento que a gestora usa na coluna de tipo
 * @param marcadorTotal    primeira palavra da linha de total
 */
public record PerfilTabela(String nome, List<String> inicioCabecalho, List<String> colunasTexto,
                           String primeiraNumerica, Set<String> tipos, String marcadorTotal) {

    /**
     * Relatório Gerencial do RURA11 (Itaú Asset), conferido de dez/2025 a out/2026. Em dez/2025 o cabeçalho
     * não traz a coluna "Taxa", e por isso as colunas da direita não dependem do cabeçalho.
     */
    public static final PerfilTabela ITAU_ASSET_RURAL = new PerfilTabela(
            "itau-asset-rural",
            List.of("Devedor", "Setor"),
            List.of("Devedor", "Setor", "Região", "Garantia"),
            "Tipo",
            Set.of("CRA", "CRI", "CPR", "FIAGRO"),
            "TOTAL");
}
