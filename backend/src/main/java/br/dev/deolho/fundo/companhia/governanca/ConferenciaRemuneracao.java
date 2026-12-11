package br.dev.deolho.fundo.companhia.governanca;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Autoverificação da remuneração de um FRE: por exercício, a soma da remuneração total dos órgãos é comparada com o
 * total que a companhia escreveu (a coluna {@code Total_Remuneracao}, repetida em cada órgão). A diferença é mostrada,
 * não corrigida.
 */
public final class ConferenciaRemuneracao {
    private ConferenciaRemuneracao() {}

    public enum Estado {
        /** A soma dos órgãos é igual ao total declarado. */
        CONFERE,
        /** A soma é diferente do total, ou os órgãos declaram totais diferentes entre si. */
        DIVERGE,
        /** Falta o total de algum órgão ou o total da companhia: não há o que comparar. */
        INCOMPLETO
    }

    public record Exercicio(
            LocalDate inicio,
            LocalDate fim,
            boolean previsao,
            List<RemuneracaoOrgao> orgaos,
            BigDecimal somaOrgaos,
            BigDecimal totalDeclarado,
            Estado estado,
            String motivo) {}

    /**
     * Agrupa por exercício, na ordem do fim do exercício. {@code entrega} é a data de entrega do FRE: o exercício que
     * termina depois dela é a previsão da companhia para o exercício corrente.
     */
    public static List<Exercicio> conferir(List<RemuneracaoOrgao> linhas, LocalDate entrega) {
        var porExercicio = new LinkedHashMap<List<LocalDate>, List<RemuneracaoOrgao>>();
        linhas.stream()
                .sorted((a, b) -> a.fimExercicio().compareTo(b.fimExercicio()))
                .forEach(l -> porExercicio
                        .computeIfAbsent(List.of(l.inicioExercicio(), l.fimExercicio()), k -> new ArrayList<>())
                        .add(l));
        var exercicios = new ArrayList<Exercicio>();
        for (var e : porExercicio.entrySet()) {
            var orgaos = List.copyOf(e.getValue());
            var inicio = e.getKey().get(0);
            var fim = e.getKey().get(1);
            var previsao = fim.isAfter(entrega);
            var totais = orgaos.stream()
                    .map(RemuneracaoOrgao::totalCompanhia)
                    .filter(t -> t != null)
                    .map(BigDecimal::stripTrailingZeros)
                    .distinct()
                    .toList();
            BigDecimal soma = BigDecimal.ZERO;
            boolean faltaOrgao = false;
            for (var o : orgaos) {
                if (o.totalOrgao() == null) faltaOrgao = true;
                else soma = soma.add(o.totalOrgao());
            }
            boolean faltaTotal = orgaos.stream().anyMatch(o -> o.totalCompanhia() == null);
            if (faltaOrgao || faltaTotal) {
                exercicios.add(new Exercicio(
                        inicio,
                        fim,
                        previsao,
                        orgaos,
                        faltaOrgao ? null : soma,
                        totais.size() == 1 && !faltaTotal ? totais.getFirst() : null,
                        Estado.INCOMPLETO,
                        faltaOrgao
                                ? "Um órgão veio sem a remuneração total."
                                : "Um órgão veio sem o total da companhia."));
            } else if (totais.size() > 1) {
                exercicios.add(new Exercicio(
                        inicio,
                        fim,
                        previsao,
                        orgaos,
                        soma,
                        null,
                        Estado.DIVERGE,
                        "Os órgãos declaram totais da companhia diferentes: " + totais + "."));
            } else {
                var total = totais.getFirst();
                var confere = soma.compareTo(total) == 0;
                exercicios.add(new Exercicio(
                        inicio,
                        fim,
                        previsao,
                        orgaos,
                        soma,
                        total,
                        confere ? Estado.CONFERE : Estado.DIVERGE,
                        confere
                                ? null
                                : "A soma dos órgãos difere do total declarado em "
                                        + total.subtract(soma).toPlainString() + "."));
            }
        }
        return List.copyOf(exercicios);
    }
}
