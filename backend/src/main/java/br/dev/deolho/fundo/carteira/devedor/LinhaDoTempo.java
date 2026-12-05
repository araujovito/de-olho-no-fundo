package br.dev.deolho.fundo.carteira.devedor;

import java.time.YearMonth;
import java.util.*;

/**
 * Em que meses um devedor aparece na tabela do Relatório Gerencial, quando entrou e quando saiu.
 *
 * <p>Só decide com relatório lido: um mês sem relatório aceito é {@link Situacao#SEM_RELATORIO}, não ausência. Por isso
 * a entrada e a saída vêm com o mês anterior em que se viu o contrário ({@link Periodo#ausenteAntesEm} e
 * {@link Periodo#saida}): entre os dois pode haver meses sem relatório, e o que aconteceu neles não se sabe. Se o
 * devedor já está no primeiro relatório da série, a entrada não foi observada.
 *
 * @param pontos   um por mês, do primeiro ao último relatório da série, sem pular mês
 * @param periodos cada trecho contínuo de presença (meses sem relatório no meio não interrompem)
 */
public record LinhaDoTempo<T>(List<Ponto<T>> pontos, List<Periodo> periodos) {

    public LinhaDoTempo {
        pontos = List.copyOf(pontos);
        periodos = List.copyOf(periodos);
    }

    public enum Situacao {
        PRESENTE,
        AUSENTE,
        SEM_RELATORIO
    }

    /** @param dado o que o relatório do mês traz do devedor; nulo quando ausente ou sem relatório */
    public record Ponto<T>(YearMonth competencia, Situacao situacao, T dado) {}

    /**
     * @param entrada        primeiro mês presente
     * @param ausenteAntesEm último mês com relatório antes da entrada, em que o devedor não estava; nulo se a série
     *                       começa com ele presente (entrada não observada)
     * @param ultimaPresenca último mês presente
     * @param saida          primeiro mês com relatório depois da última presença em que ele não está; nulo se continua
     *                       no último relatório
     */
    public record Periodo(YearMonth entrada, YearMonth ausenteAntesEm, YearMonth ultimaPresenca, YearMonth saida) {
        public boolean entradaObservada() {
            return ausenteAntesEm != null;
        }
    }

    /**
     * @param relatorios cada mês com relatório lido: o dado do devedor, ou vazio se ele não está na tabela
     */
    public static <T> LinhaDoTempo<T> de(SortedMap<YearMonth, Optional<T>> relatorios) {
        if (relatorios.isEmpty()) return new LinhaDoTempo<>(List.of(), List.of());
        var pontos = new ArrayList<Ponto<T>>();
        for (var mes = relatorios.firstKey(); !mes.isAfter(relatorios.lastKey()); mes = mes.plusMonths(1)) {
            var dado = relatorios.get(mes);
            if (dado == null) pontos.add(new Ponto<>(mes, Situacao.SEM_RELATORIO, null));
            else if (dado.isPresent()) pontos.add(new Ponto<>(mes, Situacao.PRESENTE, dado.get()));
            else pontos.add(new Ponto<>(mes, Situacao.AUSENTE, null));
        }
        var periodos = new ArrayList<Periodo>();
        YearMonth ultimoAusente = null, entrada = null, ausenteAntes = null, ultimaPresenca = null;
        for (var p : pontos) {
            switch (p.situacao()) {
                case PRESENTE -> {
                    if (entrada == null) {
                        entrada = p.competencia();
                        ausenteAntes = ultimoAusente;
                    }
                    ultimaPresenca = p.competencia();
                }
                case AUSENTE -> {
                    if (entrada != null) {
                        periodos.add(new Periodo(entrada, ausenteAntes, ultimaPresenca, p.competencia()));
                        entrada = null;
                    }
                    ultimoAusente = p.competencia();
                }
                case SEM_RELATORIO -> {}
            }
        }
        if (entrada != null) periodos.add(new Periodo(entrada, ausenteAntes, ultimaPresenca, null));
        return new LinhaDoTempo<>(pontos, periodos);
    }
}
