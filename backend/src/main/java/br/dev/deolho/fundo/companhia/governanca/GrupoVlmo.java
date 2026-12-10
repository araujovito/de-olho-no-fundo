package br.dev.deolho.fundo.companhia.governanca;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A posição de um mês do VLMO para um tipo de cargo, uma empresa e um valor mobiliário (tipo de ativo e
 * característica, que é a classe: ON, PN, PNA): saldo inicial declarado, movimentos somados por tipo e o saldo final
 * calculado.
 *
 * <p>{@code saldoInicial} é nulo quando o mês não tem a linha "Saldo Inicial" para o grupo; nesse caso o saldo final
 * também fica nulo (ausente nunca vira zero). O saldo final não é declarado no VLMO consolidado: é cálculo
 * ({@code saldo inicial + créditos − débitos}), marcado como tal.
 */
public record GrupoVlmo(
        Chave chave,
        Posicao posicao,
        BigDecimal saldoInicial,
        List<Integer> linhasSaldoInicial,
        List<Movimento> movimentos,
        BigDecimal creditos,
        BigDecimal debitos,
        BigDecimal saldoFinalCalculado,
        String arquivo) {

    /** O que identifica o grupo de um mês para o outro. */
    public record Posicao(
            String tipoEmpresa, String empresa, String tipoCargo, String tipoAtivo, String caracteristica) {}

    /**
     * Soma de um tipo de movimentação no mês. {@code volume} é nulo se alguma linha veio sem volume; nesse caso
     * {@code linhasSemVolume} diz quantas.
     */
    public record Movimento(
            String tipoMovimentacao,
            MovimentoVlmo.Operacao operacao,
            BigDecimal quantidade,
            BigDecimal volume,
            int linhasSemVolume,
            List<Integer> linhas) {}

    public String conteudo() {
        return Stream.of(
                        posicao,
                        saldoInicial,
                        movimentos.stream()
                                .map(m -> m.tipoMovimentacao() + "/" + m.operacao() + "/"
                                        + m.quantidade().stripTrailingZeros().toPlainString() + "/"
                                        + (m.volume() == null
                                                ? "null"
                                                : m.volume()
                                                        .stripTrailingZeros()
                                                        .toPlainString()))
                                .toList())
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }
}
