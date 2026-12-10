package br.dev.deolho.fundo.companhia.governanca;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Soma o VLMO consolidado por mês (documento), tipo de cargo, empresa e valor mobiliário, e confere a continuidade
 * entre um mês e o seguinte.
 */
public final class AgregadorVlmo {
    private AgregadorVlmo() {}

    /** Um grupo por documento e posição, na ordem de documento e de primeira linha. */
    public static List<GrupoVlmo> agrupar(List<MovimentoVlmo> movimentos) {
        var porGrupo = new LinkedHashMap<Map.Entry<Chave, GrupoVlmo.Posicao>, List<MovimentoVlmo>>();
        for (var m : movimentos)
            porGrupo.computeIfAbsent(
                            Map.entry(
                                    m.chave(),
                                    new GrupoVlmo.Posicao(
                                            m.tipoEmpresa(),
                                            m.empresa(),
                                            m.tipoCargo(),
                                            m.tipoAtivo(),
                                            m.caracteristica())),
                            k -> new ArrayList<>())
                    .add(m);
        var grupos = new ArrayList<GrupoVlmo>();
        for (var e : porGrupo.entrySet())
            grupos.add(somar(e.getKey().getKey(), e.getKey().getValue(), e.getValue()));
        grupos.sort(Comparator.comparing((GrupoVlmo g) -> g.chave().cnpj())
                .thenComparing(g -> g.chave().dataReferencia())
                .thenComparingInt(g -> g.chave().versao()));
        return List.copyOf(grupos);
    }

    static GrupoVlmo somar(Chave chave, GrupoVlmo.Posicao posicao, List<MovimentoVlmo> linhas) {
        BigDecimal saldoInicial = null;
        var linhasSaldo = new ArrayList<Integer>();
        var porTipo = new LinkedHashMap<Map.Entry<String, MovimentoVlmo.Operacao>, List<MovimentoVlmo>>();
        for (var l : linhas) {
            if (l.saldoInicial()) {
                saldoInicial = saldoInicial == null ? l.quantidade() : saldoInicial.add(l.quantidade());
                linhasSaldo.add(l.linha());
            } else
                porTipo.computeIfAbsent(Map.entry(l.tipoMovimentacao(), l.operacao()), k -> new ArrayList<>())
                        .add(l);
        }
        var creditos = BigDecimal.ZERO;
        var debitos = BigDecimal.ZERO;
        var movimentos = new ArrayList<GrupoVlmo.Movimento>();
        for (var e : porTipo.entrySet()) {
            var quantidade = BigDecimal.ZERO;
            var volume = BigDecimal.ZERO;
            int semVolume = 0;
            var numeros = new ArrayList<Integer>();
            for (var l : e.getValue()) {
                quantidade = quantidade.add(l.quantidade());
                if (l.volume() == null) semVolume++;
                else volume = volume.add(l.volume());
                numeros.add(l.linha());
            }
            movimentos.add(new GrupoVlmo.Movimento(
                    e.getKey().getKey(),
                    e.getKey().getValue(),
                    quantidade,
                    semVolume > 0 ? null : volume,
                    semVolume,
                    List.copyOf(numeros)));
            if (e.getKey().getValue() == MovimentoVlmo.Operacao.CREDITO) creditos = creditos.add(quantidade);
            else debitos = debitos.add(quantidade);
        }
        var saldoFinal =
                saldoInicial == null ? null : saldoInicial.add(creditos).subtract(debitos);
        return new GrupoVlmo(
                chave,
                posicao,
                saldoInicial,
                List.copyOf(linhasSaldo),
                List.copyOf(movimentos),
                creditos,
                debitos,
                saldoFinal,
                linhas.getFirst().arquivo());
    }

    /**
     * Uma diferença entre o saldo final calculado de um mês e o saldo inicial declarado no mês seguinte, para a mesma
     * posição. É dado: o VLMO de um mês pode ter sido reapresentado sem o seguinte, ou a posição pode ter mudado de
     * classificação. Não há correção. {@code saldoInicialSeguinte} nulo: a posição tinha saldo diferente de zero e
     * não aparece no mês seguinte.
     */
    public record Descontinuidade(
            GrupoVlmo.Posicao posicao,
            LocalDate mes,
            BigDecimal saldoFinalCalculado,
            LocalDate mesSeguinte,
            BigDecimal saldoInicialSeguinte) {
        public BigDecimal diferenca() {
            return saldoInicialSeguinte == null ? null : saldoInicialSeguinte.subtract(saldoFinalCalculado);
        }
    }

    /**
     * Compara meses consecutivos (um mês e o mês civil seguinte) de uma companhia, nos grupos da versão vigente que o
     * chamador passou. Mês sem o seguinte importado não é comparado; saldo final desconhecido (sem saldo inicial)
     * também não. Saldo final zero que some no mês seguinte não é diferença.
     */
    public static List<Descontinuidade> continuidade(List<GrupoVlmo> vigentes) {
        var porMes = new TreeMap<LocalDate, Map<GrupoVlmo.Posicao, GrupoVlmo>>();
        for (var g : vigentes)
            porMes.computeIfAbsent(g.chave().dataReferencia(), k -> new LinkedHashMap<>())
                    .put(g.posicao(), g);
        var achadas = new ArrayList<Descontinuidade>();
        for (var mes : porMes.entrySet()) {
            var seguinte = porMes.get(mes.getKey().plusMonths(1));
            if (seguinte == null) continue;
            for (var g : mes.getValue().values()) {
                var depois = seguinte.get(g.posicao());
                var fim = g.saldoFinalCalculado();
                if (fim == null) continue;
                if (depois == null || depois.saldoInicial() == null) {
                    if (fim.signum() != 0)
                        achadas.add(new Descontinuidade(
                                g.posicao(), mes.getKey(), fim, mes.getKey().plusMonths(1), null));
                    continue;
                }
                if (fim.compareTo(depois.saldoInicial()) != 0)
                    achadas.add(new Descontinuidade(
                            g.posicao(), mes.getKey(), fim, mes.getKey().plusMonths(1), depois.saldoInicial()));
            }
        }
        return List.copyOf(achadas);
    }
}
