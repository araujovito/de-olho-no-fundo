package br.dev.deolho.fundo.companhia.governanca;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Um programa de recompra de ações como a CVM o lista em {@code cia_aberta_recompra_acoes.csv}, com as quantidades por
 * espécie e classe de {@code cia_aberta_recompra_acoes_quantidades.csv}.
 *
 * <p>O conjunto não tem versão nem link de documento: é um retrato do dia em que a CVM gerou o arquivo, e a situação
 * muda ("Em Andamento" vira "Encerrado"). Quantidades vazias ficam nulas: no programa 1680 da Itaúsa a quantidade de
 * ordinárias vem vazia e a de preferenciais é 10.000.000, o que não diz que a de ordinárias é zero.
 */
public record ProgramaRecompra(
        int idPrograma,
        String cnpj,
        LocalDate dataDeliberacao,
        LocalDate dataFinalPrazo,
        String situacao,
        String tipoOperacao,
        String motivo,
        String finalidade,
        BigDecimal quantidadeOrdinarias,
        BigDecimal quantidadePreferenciais,
        List<Quantidade> quantidades,
        String arquivo,
        int linha) {

    /** Uma linha do arquivo de quantidades: ações em circulação e quantidade do programa, por espécie e classe. */
    public record Quantidade(
            String especie, String classe, BigDecimal emCirculacao, BigDecimal programa, String arquivo, int linha) {}

    public String conteudo() {
        return Stream.of(
                        idPrograma,
                        cnpj,
                        dataDeliberacao,
                        dataFinalPrazo,
                        situacao,
                        tipoOperacao,
                        motivo,
                        finalidade,
                        quantidadeOrdinarias,
                        quantidadePreferenciais,
                        quantidades.stream()
                                .map(q -> q.especie() + "/" + q.classe() + "/" + q.emCirculacao() + "/" + q.programa())
                                .toList())
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }
}
