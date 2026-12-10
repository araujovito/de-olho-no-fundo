package br.dev.deolho.fundo.companhia.demonstracoes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Compara a versão selecionada de um período com outra publicação do mesmo período, conta a conta. A divergência é
 * dado: o valor da outra publicação aparece ao lado, com a origem, e nenhum dos dois é corrigido.
 *
 * <p>A conta é a mesma quando código, componente da DMPL, início e fim coincidem; a descrição pode ter mudado e vai
 * junto. Valores iguais em escalas diferentes (MIL e UNIDADE) não são divergência: a comparação é em reais.
 */
public final class Reapresentacoes {
    private Reapresentacoes() {}

    public record ChaveConta(String codigo, String colunaDf, LocalDate inicio, LocalDate fim) {}

    /** As contas de {@code outra} que existem na selecionada com outro valor em reais. */
    public static <T> List<T> divergentes(
            List<T> selecionada, List<T> outra, Function<T, ChaveConta> chave, Function<T, BigDecimal> reais) {
        var valores = new HashMap<ChaveConta, Set<BigDecimal>>();
        for (var c : selecionada)
            valores.computeIfAbsent(chave.apply(c), k -> new HashSet<>()).add(normalizar(reais.apply(c)));
        var divergentes = new ArrayList<T>();
        for (var c : outra) {
            var daSelecionada = valores.get(chave.apply(c));
            if (daSelecionada != null && !daSelecionada.contains(normalizar(reais.apply(c)))) divergentes.add(c);
        }
        return List.copyOf(divergentes);
    }

    /** Agrupa as divergências pela chave da conta, para pendurá-las em cada conta da selecionada. */
    public static <T> Map<ChaveConta, List<T>> porConta(List<T> divergencias, Function<T, ChaveConta> chave) {
        var mapa = new HashMap<ChaveConta, List<T>>();
        for (var d : divergencias)
            mapa.computeIfAbsent(chave.apply(d), k -> new ArrayList<>()).add(d);
        return mapa;
    }

    private static BigDecimal normalizar(BigDecimal v) {
        return v.stripTrailingZeros();
    }
}
