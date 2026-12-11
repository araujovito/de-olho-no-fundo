package br.dev.deolho.fundo.holding;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Soma das partes da holding com o que ela publica, desconto e sensibilidade (fase I4).
 *
 * <p>Regra central: o desconto ({@code 1 − valor de mercado da holding ÷ valor líquido}) só é calculado com entradas
 * do mesmo quadro, isto é, da mesma {@link Entrada#data()}. Misturar o valor de mercado da holding de um dia com a
 * soma das partes de outro é recusado com {@link DatasDiferentes}. Dentro de um quadro, cada linha tem a própria
 * {@link Entrada#dataBase()} (a cotação do dia para as listadas, o balanço de setembro para Aegea, Copa, NTS e os
 * demais ativos e passivos): isso é a fotografia híbrida que a própria holding declara, e é devolvido na resposta.
 *
 * <p>A sensibilidade é cálculo, não projeção: quanto o valor líquido mudaria se só uma linha variasse 10%.
 */
public final class SomaDasPartes {
    public static final BigDecimal VARIACAO = new BigDecimal("-10");

    private SomaDasPartes() {}

    public enum TipoEntrada {
        INVESTIDA,
        AJUSTE,
        VALOR_LIQUIDO_PUBLICADO,
        VALOR_MERCADO_HOLDING,
        DESCONTO_PUBLICADO;

        public String codigo() {
            return name().toLowerCase().replace('_', '-');
        }

        public static TipoEntrada deCodigo(String codigo) {
            return valueOf(codigo.toUpperCase().replace('-', '_'));
        }
    }

    /**
     * Uma linha do quadro publicado.
     *
     * @param data data do quadro (o recorte); todas as linhas usadas num cálculo têm a mesma
     * @param dataBase data do valor desta linha dentro do quadro
     * @param participacao participação informada no quadro, quando houver; senão, não localizada
     */
    public record Entrada(
            LocalDate data,
            int ordem,
            TipoEntrada tipo,
            String investida,
            String rotulo,
            String metodo,
            LocalDate dataBase,
            Valor participacao,
            Valor valor,
            String nota) {

        public Entrada {
            Objects.requireNonNull(data, "data");
            Objects.requireNonNull(valor, "valor");
            if ((tipo == TipoEntrada.INVESTIDA) != (investida != null))
                throw new IllegalArgumentException("Só a linha de investida tem investida: " + rotulo);
        }
    }

    public static final class DatasDiferentes extends IllegalArgumentException {
        public DatasDiferentes(String mensagem) {
            super(mensagem);
        }
    }

    public record Sensibilidade(
            String investida, String rotulo, Valor variacao, Valor efeito, Valor efeitoPercentual) {}

    public record Resultado(
            LocalDate data,
            List<Entrada> partes,
            Valor valorLiquido,
            Entrada valorLiquidoPublicado,
            boolean valorLiquidoConfere,
            Entrada valorMercadoHolding,
            Valor desconto,
            Entrada descontoPublicado,
            Valor diferencaDescontoPublicado,
            List<Sensibilidade> sensibilidade,
            List<LocalDate> datasBase) {}

    /**
     * @param partes as linhas de investida e de ajuste, mais as publicadas (valor líquido e desconto), todas do quadro
     * @param valorMercadoHolding a linha com o valor de mercado da holding; tem de ser do mesmo quadro
     */
    public static Resultado calcular(List<Entrada> partes, Entrada valorMercadoHolding) {
        if (partes.isEmpty()) throw new IllegalArgumentException("Quadro sem linhas");
        var data = partes.getFirst().data();
        for (var e : partes)
            if (!e.data().equals(data))
                throw new DatasDiferentes("Linhas de quadros diferentes: " + data + " e " + e.data());
        if (valorMercadoHolding.tipo() != TipoEntrada.VALOR_MERCADO_HOLDING)
            throw new IllegalArgumentException("A linha do valor de mercado não é da holding");
        if (!valorMercadoHolding.data().equals(data))
            throw new DatasDiferentes("O valor de mercado da holding é de " + valorMercadoHolding.data()
                    + " e a soma das partes é de " + data + ": o desconto só é calculado com entradas da mesma data");
        var somadas = partes.stream()
                .filter(e -> e.tipo() == TipoEntrada.INVESTIDA || e.tipo() == TipoEntrada.AJUSTE)
                .toList();
        if (somadas.isEmpty()) throw new IllegalArgumentException("Quadro sem investidas");
        var soma = BigDecimal.ZERO;
        for (var e : somadas) {
            if (!e.valor().temNumero())
                throw new IllegalArgumentException(
                        "Linha sem valor no quadro: " + e.rotulo() + "; ausente não vira zero");
            soma = soma.add(e.valor().valor());
        }
        var liquido = Valor.calculado(soma, Valor.MILHOES, "soma das investidas e dos demais ativos e passivos");
        var publicado = unica(partes, TipoEntrada.VALOR_LIQUIDO_PUBLICADO);
        boolean confere = publicado != null
                && publicado
                                .valor()
                                .valor()
                                .subtract(soma)
                                .abs()
                                .compareTo(MotorHolding.MEIO.multiply(BigDecimal.valueOf(somadas.size())))
                        <= 0;
        var vm = valorMercadoHolding.valor().valor();
        var desconto = BigDecimal.ONE
                .subtract(vm.divide(soma, 12, RoundingMode.HALF_EVEN))
                .multiply(BigDecimal.valueOf(100))
                .setScale(2, RoundingMode.HALF_EVEN);
        var valorDesconto = Valor.calculado(
                desconto, Valor.PERCENTUAL, "(1 − valor de mercado da holding ÷ valor líquido calculado) × 100");
        var descontoPublicado = unica(partes, TipoEntrada.DESCONTO_PUBLICADO);
        Valor diferencaDesconto = null;
        if (descontoPublicado != null)
            diferencaDesconto = Valor.calculado(
                    desconto.subtract(descontoPublicado.valor().valor().abs()),
                    Valor.PONTOS_PERCENTUAIS,
                    "desconto calculado − |desconto publicado| (a fonte pode imprimir o desconto como diferença"
                            + " negativa de preço)");
        var sensibilidade = new ArrayList<Sensibilidade>();
        for (var e : somadas) {
            if (e.tipo() != TipoEntrada.INVESTIDA) continue;
            var efeito =
                    e.valor().valor().multiply(VARIACAO).divide(BigDecimal.valueOf(100), 1, RoundingMode.HALF_EVEN);
            var pct = efeito.multiply(BigDecimal.valueOf(100)).divide(soma, 2, RoundingMode.HALF_EVEN);
            sensibilidade.add(new Sensibilidade(
                    e.investida(),
                    e.rotulo(),
                    Valor.calculado(VARIACAO, Valor.PERCENTUAL, "variação hipotética só desta linha; não é projeção"),
                    Valor.calculado(efeito, Valor.MILHOES, "valor da linha × variação ÷ 100"),
                    Valor.calculado(pct, Valor.PERCENTUAL, "efeito ÷ valor líquido calculado × 100")));
        }
        var datasBase = partes.stream()
                .map(Entrada::dataBase)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        return new Resultado(
                data,
                List.copyOf(partes),
                liquido,
                publicado,
                confere,
                valorMercadoHolding,
                valorDesconto,
                descontoPublicado,
                diferencaDesconto,
                List.copyOf(sensibilidade),
                datasBase);
    }

    static Entrada unica(List<Entrada> partes, TipoEntrada tipo) {
        var achadas = partes.stream().filter(e -> e.tipo() == tipo).toList();
        if (achadas.size() > 1) throw new IllegalArgumentException("Mais de uma linha " + tipo);
        return achadas.isEmpty() ? null : achadas.getFirst();
    }

    /** Lê o recurso {@code soma-das-partes.csv}; a origem de cada linha vem de quem chama, pela fonte e página. */
    public static List<Entrada> ler(String texto, OrigemPorFonte origens) {
        var entradas = new ArrayList<Entrada>();
        String[] cabecalho = null;
        var linhas = texto.split("\r?\n", -1);
        for (int i = 0; i < linhas.length; i++) {
            var l = linhas[i];
            if (l.isBlank() || l.startsWith("#")) continue;
            var c = l.split(";", -1);
            if (cabecalho == null) {
                cabecalho = c;
                if (!String.join(";", c)
                        .equals(
                                "data;ordem;tipo;investida;rotulo;metodo;data_base;participacao;valor;fonte;pagina;nota"))
                    throw new IllegalArgumentException("Cabeçalho inesperado em soma-das-partes.csv");
                continue;
            }
            if (c.length != cabecalho.length)
                throw new IllegalArgumentException("soma-das-partes.csv, linha " + (i + 1) + ": número de campos");
            var pagina = c[10].isEmpty() ? null : Integer.parseInt(c[10]);
            var origem = origens.origem(c[9], pagina, i + 1);
            var tipo = TipoEntrada.deCodigo(c[2]);
            var unidade = tipo == TipoEntrada.DESCONTO_PUBLICADO ? Valor.PERCENTUAL : Valor.MILHOES;
            var participacao = c[7].isEmpty()
                    ? Valor.naoLocalizado(Valor.PERCENTUAL, "o quadro não traz a participação nesta linha")
                    : Valor.informado(NumeroImpresso.ler(c[7]).valor(), Valor.PERCENTUAL, origem);
            entradas.add(new Entrada(
                    java.time.LocalDate.parse(c[0]),
                    Integer.parseInt(c[1]),
                    tipo,
                    c[3].isEmpty() ? null : Investida.exigir(c[3]).chave(),
                    c[4],
                    c[5],
                    c[6].isEmpty() ? null : java.time.LocalDate.parse(c[6]),
                    tipo == TipoEntrada.INVESTIDA
                            ? participacao
                            : Valor.naoSeAplica(Valor.PERCENTUAL, "linha sem participação", null),
                    Valor.informado(NumeroImpresso.ler(c[8]).valor(), unidade, origem),
                    c[11].isEmpty() ? null : c[11]));
        }
        return List.copyOf(entradas);
    }

    /** Monta a origem de uma linha a partir da fonte declarada no recurso ({@code ra}, {@code quadro}). */
    public interface OrigemPorFonte {
        Origem origem(String fonte, Integer pagina, int linhaDoRecurso);
    }
}
