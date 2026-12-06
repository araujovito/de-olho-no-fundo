package br.dev.deolho.fundo.companhia;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Os dois períodos da DRE de um ITR, pelo início ({@code DT_INI_EXERC}); os dois terminam na data de referência.
 *
 * <ul>
 *   <li><b>Trimestre:</b> os três meses que terminam na data de referência (de 01/04 a 30/06 no ITR de 30/06). Nulo
 *       quando o documento não tem esse período.
 *   <li><b>Acumulado:</b> o período que começa mais cedo, do início do exercício até a data de referência (de 01/01
 *       a 30/06). No primeiro trimestre do exercício é o mesmo do trimestre. Nulo quando a DRE não tem linhas.
 * </ul>
 *
 * <p>Nos ITR de 2023 a 2026 das companhias do universo, todo documento tem um período de três meses e, no 2º e 3º
 * trimestres, outro de seis ou nove meses, sempre terminando na data de referência (docs/companhias.md).
 */
public record PeriodosItr(LocalDate dataReferencia, LocalDate inicioTrimestre, LocalDate inicioAcumulado) {

    public PeriodosItr {
        Objects.requireNonNull(dataReferencia);
    }

    public static PeriodosItr identificar(LocalDate dataReferencia, List<LinhaDfp> linhas) {
        var inicios = linhas.stream()
                .filter(l -> l.demonstracao() == Demonstracao.DRE && l.inicioPeriodo() != null)
                .map(LinhaDfp::inicioPeriodo)
                .distinct()
                .toList();
        var tresMeses = inicioDoTrimestre(dataReferencia);
        return new PeriodosItr(
                dataReferencia,
                inicios.contains(tresMeses) ? tresMeses : null,
                inicios.stream().min(LocalDate::compareTo).orElse(null));
    }

    /** O dia seguinte à data de referência, três meses antes: 30/06 dá 01/04; 31/03 dá 01/01. */
    static LocalDate inicioDoTrimestre(LocalDate dataReferencia) {
        return dataReferencia.plusDays(1).minusMonths(3);
    }

    /** A linha é do período do trimestre: balanço (sem período) ou DRE com o início do trimestre. */
    boolean doTrimestre(LinhaDfp linha) {
        return linha.demonstracao() != Demonstracao.DRE
                || (inicioTrimestre != null && inicioTrimestre.equals(linha.inicioPeriodo()));
    }

    /** A linha é da DRE acumulada do exercício. */
    boolean doAcumulado(LinhaDfp linha) {
        return linha.demonstracao() == Demonstracao.DRE
                && inicioAcumulado != null
                && inicioAcumulado.equals(linha.inicioPeriodo());
    }
}
