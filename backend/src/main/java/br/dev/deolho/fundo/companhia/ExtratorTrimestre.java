package br.dev.deolho.fundo.companhia;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;

/**
 * Tira os números da camada larga das demonstrações de um ITR, com as regras da DFP ({@link ExtratorCamadaLarga}):
 * mesma escolha de base, mesmo plano de contas, mesmas contas, mesma regra para conta repetida ou conflitante.
 *
 * <p>O que muda é a DRE: o ITR traz cada conta duas vezes no exercício {@code ÚLTIMO}, uma para os três meses do
 * trimestre e outra acumulada desde o início do exercício ({@link PeriodosItr}). Cada período é lido separado; sem
 * essa separação, as duas linhas da mesma conta, com valores diferentes, ficariam "não localizado" por conflito.
 */
public final class ExtratorTrimestre {
    private ExtratorTrimestre() {}

    public static CamadaTrimestral extrair(
            String cnpj, LocalDate dataReferencia, int versao, List<LinhaDfp> consolidado, List<LinhaDfp> individual) {
        var motivoBase = ExtratorCamadaLarga.motivoParaIndividual(Formulario.ITR, consolidado);
        var base = motivoBase == null ? Base.CONSOLIDADO : Base.INDIVIDUAL;
        var linhas = base == Base.CONSOLIDADO ? consolidado : individual;
        var plano = Plano.identificar(linhas);
        var periodos = PeriodosItr.identificar(dataReferencia, linhas);
        var doTrimestre = linhas.stream().filter(periodos::doTrimestre).toList();
        var doAcumulado = linhas.stream().filter(periodos::doAcumulado).toList();

        var numeros = new EnumMap<Indicador, Numero>(Indicador.class);
        var acumulado = new EnumMap<Indicador, Numero>(Indicador.class);
        for (var indicador : Indicador.values()) {
            var dre = indicador.demonstracao() == Demonstracao.DRE;
            numeros.put(
                    indicador,
                    dre && periodos.inicioTrimestre() == null
                            ? semTrimestre(indicador, plano, dataReferencia)
                            : ExtratorCamadaLarga.localizar(indicador, plano, doTrimestre));
            if (dre) acumulado.put(indicador, ExtratorCamadaLarga.localizar(indicador, plano, doAcumulado));
        }
        return new CamadaTrimestral(
                new CamadaLarga(cnpj, dataReferencia, versao, base, motivoBase, plano, numeros), periodos, acumulado);
    }

    /**
     * DRE sem os três meses do trimestre: "não se aplica" e plano não identificado valem antes da falta do período,
     * como na DFP.
     */
    private static Numero semTrimestre(Indicador indicador, Plano plano, LocalDate dataReferencia) {
        if (!plano.identificado() || !indicador.aplicaSe(plano))
            return ExtratorCamadaLarga.localizar(indicador, plano, List.of());
        return new Numero.NaoLocalizado(
                "O ITR não tem a Demonstração do Resultado dos três meses terminados em " + dataReferencia + ".");
    }
}
