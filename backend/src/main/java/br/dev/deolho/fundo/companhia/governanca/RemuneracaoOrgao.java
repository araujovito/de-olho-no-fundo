package br.dev.deolho.fundo.companhia.governanca;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Remuneração total de um órgão num exercício (FRE, item 8.2), em reais, como declarada. O FRE traz três exercícios:
 * os dois encerrados e o corrente, que é previsão da companhia. {@code totalCompanhia} é o total de todos os órgãos que
 * a companhia escreveu na mesma linha (repetido em cada órgão).
 *
 * <p>Os componentes são as colunas do formulário; vazio fica nulo (ausente nunca vira zero). Os números de membros
 * são médias anuais e podem ter casas decimais (8,67 membros).
 */
public record RemuneracaoOrgao(
        Chave chave,
        LocalDate inicioExercicio,
        LocalDate fimExercicio,
        String orgao,
        BigDecimal numeroMembros,
        BigDecimal numeroMembrosRemunerados,
        BigDecimal totalOrgao,
        BigDecimal totalCompanhia,
        BigDecimal salario,
        BigDecimal beneficios,
        BigDecimal participacaoComites,
        BigDecimal outrosFixos,
        BigDecimal bonus,
        BigDecimal participacaoResultados,
        BigDecimal participacaoReunioes,
        BigDecimal comissoes,
        BigDecimal outrosVariaveis,
        BigDecimal posEmprego,
        BigDecimal cessacaoCargo,
        BigDecimal baseadaEmAcoes,
        String observacao,
        String arquivo,
        int linha) {

    public String conteudo() {
        return Stream.of(
                        inicioExercicio,
                        fimExercicio,
                        orgao,
                        numeroMembros,
                        numeroMembrosRemunerados,
                        totalOrgao,
                        totalCompanhia,
                        salario,
                        beneficios,
                        participacaoComites,
                        outrosFixos,
                        bonus,
                        participacaoResultados,
                        participacaoReunioes,
                        comissoes,
                        outrosVariaveis,
                        posEmprego,
                        cessacaoCargo,
                        baseadaEmAcoes,
                        observacao)
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }
}
