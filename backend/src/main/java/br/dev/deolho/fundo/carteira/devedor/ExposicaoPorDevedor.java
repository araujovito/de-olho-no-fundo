package br.dev.deolho.fundo.carteira.devedor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.*;
import java.util.function.Function;

/**
 * Agrupa as linhas de um Relatório Gerencial por devedor e mede a concentração. Só o que o relatório imprime: R$ e %PL
 * de cada linha, somados. Linha sem devedor (caixa) fica de fora.
 *
 * <p>O devedor é reconhecido pelo nome normalizado ({@link #chave}): sem acento, sem caixa, só letras e dígitos. É o
 * mesmo critério da ligação entre trimestres: o nome é o único identificador que o relatório traz, e a mesma gestora o
 * escreve a cada mês.
 */
public final class ExposicaoPorDevedor {
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private ExposicaoPorDevedor() {}

    /**
     * Um devedor e as linhas dele, na ordem do documento.
     *
     * @param nome          como a primeira linha dele o escreve
     * @param valorMilhoes  soma do R$ impresso nas linhas
     * @param percentualPl  soma do %PL impresso nas linhas
     */
    public record Devedor<T>(
            String chave, String nome, List<T> linhas, BigDecimal valorMilhoes, BigDecimal percentualPl) {
        public Devedor {
            linhas = List.copyOf(linhas);
        }
    }

    /**
     * Os {@code maiores} devedores somados.
     *
     * @param percentualPl      soma do %PL impresso nas linhas deles
     * @param percentualDoTotal valor deles ÷ total da tabela, em %, com duas casas: a conta sobre o R$ impresso
     */
    public record Concentracao(
            int maiores,
            int devedores,
            BigDecimal valorMilhoes,
            BigDecimal percentualPl,
            BigDecimal percentualDoTotal) {}

    /** "FIAGRO Ponto Rural", "Fiagro  Ponto-Rural" e "fiagro ponto rural" viram "fiagropontorural". */
    public static String chave(String nome) {
        return Normalizer.normalize(nome, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }

    /**
     * Devedores do maior para o menor valor; no empate, pela chave. Linhas sem devedor ficam de fora.
     *
     * @param devedor nome do devedor da linha, vazio no caixa
     */
    public static <T> List<Devedor<T>> agrupar(
            List<T> linhas,
            Function<T, Optional<String>> devedor,
            Function<T, BigDecimal> valorMilhoes,
            Function<T, BigDecimal> percentualPl) {
        var grupos = new LinkedHashMap<String, List<T>>();
        var nomes = new HashMap<String, String>();
        for (var l : linhas) {
            var nome = devedor.apply(l);
            if (nome.isEmpty()) continue;
            var chave = chave(nome.get());
            if (chave.isEmpty()) continue;
            nomes.putIfAbsent(chave, nome.get());
            grupos.computeIfAbsent(chave, k -> new ArrayList<>()).add(l);
        }
        var devedores = new ArrayList<Devedor<T>>();
        grupos.forEach((chave, doDevedor) -> devedores.add(new Devedor<>(
                chave,
                nomes.get(chave),
                doDevedor,
                doDevedor.stream().map(valorMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add),
                doDevedor.stream().map(percentualPl).reduce(BigDecimal.ZERO, BigDecimal::add))));
        devedores.sort(Comparator.comparing((Devedor<T> d) -> d.valorMilhoes())
                .reversed()
                .thenComparing(Devedor::chave));
        return devedores;
    }

    /**
     * Os {@code maiores} primeiros de {@code devedores} (já ordenados por {@link #agrupar}). Com menos devedores que
     * isso, soma os que houver e diz quantos.
     *
     * @param totalMilhoes total da tabela, como impresso
     */
    public static Concentracao concentracao(
            List<? extends Devedor<?>> devedores, int maiores, BigDecimal totalMilhoes) {
        if (maiores < 1) throw new IllegalArgumentException("concentração de pelo menos um devedor");
        var topo = devedores.subList(0, Math.min(maiores, devedores.size()));
        var valor = topo.stream().map(Devedor::valorMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add);
        var percentual = topo.stream().map(Devedor::percentualPl).reduce(BigDecimal.ZERO, BigDecimal::add);
        var doTotal =
                totalMilhoes.signum() == 0 ? null : valor.multiply(CEM).divide(totalMilhoes, 2, RoundingMode.HALF_UP);
        return new Concentracao(maiores, topo.size(), valor, percentual, doTotal);
    }
}
