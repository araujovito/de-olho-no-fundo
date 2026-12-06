package br.dev.deolho.fundo.companhia;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Os números de um ITR (companhia, data de referência e versão). {@code camada} tem os sete números da camada larga
 * com a mesma regra da DFP: o balanço na data de referência e a DRE dos três meses do trimestre. {@code acumulado}
 * tem os números da DRE (receita e lucro) do início do exercício até a data de referência.
 */
public record CamadaTrimestral(CamadaLarga camada, PeriodosItr periodos, Map<Indicador, Numero> acumulado) {

    public CamadaTrimestral {
        if (!acumulado.keySet().equals(Indicador.daDre()))
            throw new IllegalArgumentException("Acumulado sem os números da DRE");
        if (!periodos.dataReferencia().equals(camada.dataReferencia()))
            throw new IllegalArgumentException("Períodos de outra data de referência");
        acumulado = Collections.unmodifiableMap(new EnumMap<>(acumulado));
    }

    /**
     * O que decide se uma reimportação da mesma versão é igual ou conflitante: o conteúdo da camada (como na DFP), os
     * dois períodos e os números acumulados.
     */
    public String conteudo() {
        return camada.conteudo() + "\nPERIODOS|" + periodos.inicioTrimestre() + "|" + periodos.inicioAcumulado()
                + "\n"
                + acumulado.entrySet().stream()
                        .map(e -> "ACUMULADO|" + e.getKey() + "|" + CamadaLarga.resumo(e.getValue()))
                        .collect(Collectors.joining("\n"));
    }
}
