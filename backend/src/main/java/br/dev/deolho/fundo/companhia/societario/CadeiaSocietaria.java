package br.dev.deolho.fundo.companhia.societario;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A cadeia societária a partir de uma companhia: quem ela declara ter, o que essas sociedades declaram ter, e assim por
 * diante, até uma profundidade dada.
 *
 * <p>Regras:
 *
 * <ul>
 *   <li><b>Participação efetiva (cálculo)</b> = produto dos percentuais ao longo do caminho: 66,53% de uma sociedade que
 *       tem 26,346% de outra dá 17,528...%. O produto é exato (sem arredondar), e cada caminho tem o seu: uma
 *       sociedade alcançada por dois caminhos (direto e por uma controlada) aparece duas vezes, e as duas
 *       participações não são somadas aqui, porque o percentual declarado pode já incluir a parte indireta.
 *   <li><b>Elo de nível 1 sobreposto</b>: quando uma sociedade de nível 1 também é alcançada por outro caminho (o
 *       Itaú Unibanco, direto e pela IUPAR), o percentual que a raiz declara para ela pode ser o total, direto mais
 *       indireto. Usar esse total como primeiro elo dos caminhos que descem por ela contaria a parte indireta duas
 *       vezes nas sociedades de baixo. Por isso, nesses caminhos, o primeiro elo passa a ser a posição direta que a
 *       própria investida informa ({@link Elo#POSICAO_DIRETA_NA_INVESTIDA}). Sem essa posição, o caminho fica com o
 *       declarado e marcado como {@link Elo#DECLARADO_SOBREPOSTO}: a efetiva dele não é independente das outras.
 *   <li>Percentual ausente não vira zero: o nó entra, com a efetiva nula, e o que está abaixo dele também.
 *   <li><b>Recusas</b>, mostradas e não escondidas: participação da sociedade nela mesma
 *       ({@link Motivo#AUTO_PARTICIPACAO}); sociedade que já está no caminho ({@link Motivo#CICLO}); percentual fora de
 *       0 a 100 ({@link Motivo#PERCENTUAL_FORA_DO_INTERVALO}). O que é recusado não é seguido.
 *   <li>Limites: {@link #PROFUNDIDADE_MAXIMA} níveis e {@link #MAXIMO_DE_NOS} nós; o que passa disso é marcado, não
 *       cortado em silêncio.
 * </ul>
 *
 * <p>A regra não sabe de onde vêm as participações: quem chama entrega uma {@link Fonte}.
 */
public final class CadeiaSocietaria {
    public static final int PROFUNDIDADE_MAXIMA = 5;
    public static final int MAXIMO_DE_NOS = 5000;
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private CadeiaSocietaria() {}

    public enum Motivo {
        AUTO_PARTICIPACAO,
        CICLO,
        PERCENTUAL_FORA_DO_INTERVALO
    }

    /**
     * De onde veio o primeiro elo do caminho (o percentual da raiz no nível 1). {@link #DECLARADO}: o que a raiz
     * declara, sem sobreposição conhecida. {@link #POSICAO_DIRETA_NA_INVESTIDA}: a sociedade de nível 1 também é
     * alcançada por outro caminho e o elo é a posição direta que ela informa. {@link #DECLARADO_SOBREPOSTO}: há
     * sobreposição, mas a posição direta não é conhecida.
     */
    public enum Elo {
        DECLARADO,
        POSICAO_DIRETA_NA_INVESTIDA,
        DECLARADO_SOBREPOSTO
    }

    /** A posição direta da raiz que a investida informa (percentual), ou nulo se não houver. */
    @FunctionalInterface
    public interface PosicaoDireta {
        BigDecimal naInvestida(String investida);
    }

    /** Uma participação declarada: a sociedade de destino (pela chave), o percentual e de onde ela veio. */
    public record Aresta<O>(String destino, BigDecimal percentual, O origem) {}

    /** As participações que uma sociedade tem, pela chave dela. Sem participações conhecidas: lista vazia. */
    @FunctionalInterface
    public interface Fonte<O> {
        List<Aresta<O>> de(String sociedade);
    }

    /**
     * Uma sociedade na cadeia. {@code caminho} vai da raiz até ela; {@code efetiva} é o produto dos percentuais do
     * caminho, nulo se algum faltou. {@code temMais} diz que a sociedade tem participações abaixo da profundidade
     * pedida. {@code primeiroElo} diz de onde veio {@code percentuais.get(0)}.
     */
    public record No<O>(
            Aresta<O> aresta,
            int nivel,
            List<String> caminho,
            List<BigDecimal> percentuais,
            BigDecimal efetiva,
            boolean temMais,
            Elo primeiroElo,
            List<No<O>> filhos) {}

    public record Recusada<O>(List<String> caminho, Aresta<O> aresta, Motivo motivo) {}

    public record Cadeia<O>(
            String raiz, int profundidade, List<No<O>> filhos, List<Recusada<O>> recusas, boolean truncada) {}

    public static <O> Cadeia<O> montar(String raiz, Fonte<O> fonte, int profundidade) {
        return montar(raiz, fonte, profundidade, investida -> null);
    }

    /**
     * Monta a cadeia em duas passagens: a primeira descobre as sociedades de nível 1 que também aparecem mais abaixo
     * (sobrepostas); a segunda refaz os caminhos que descem por elas com o primeiro elo trocado pela posição direta.
     */
    public static <O> Cadeia<O> montar(String raiz, Fonte<O> fonte, int profundidade, PosicaoDireta posicaoDireta) {
        if (profundidade < 1 || profundidade > PROFUNDIDADE_MAXIMA)
            throw new IllegalArgumentException("profundidade entre 1 e " + PROFUNDIDADE_MAXIMA);
        var primeira = new Montagem<>(fonte, profundidade, Map.of());
        var filhos = primeira.expandir(List.of(raiz), List.of(), Elo.DECLARADO);
        var abaixo = new HashSet<String>();
        coletarAbaixoDoNivel1(filhos, abaixo);
        var elos = new HashMap<String, BigDecimal>();
        var sobrepostas = new HashSet<String>();
        for (var n : filhos) {
            var destino = n.aresta().destino();
            if (!abaixo.contains(destino) || n.filhos().isEmpty()) continue;
            var direta = posicaoDireta.naInvestida(destino);
            if (direta != null && dentroDoIntervalo(direta)) elos.put(destino, direta);
            else sobrepostas.add(destino);
        }
        if (elos.isEmpty() && sobrepostas.isEmpty())
            return new Cadeia<>(raiz, profundidade, filhos, List.copyOf(primeira.recusas), primeira.truncada);
        var segunda = new Montagem<>(fonte, profundidade, elos, sobrepostas);
        filhos = segunda.expandir(List.of(raiz), List.of(), Elo.DECLARADO);
        return new Cadeia<>(raiz, profundidade, filhos, List.copyOf(segunda.recusas), segunda.truncada);
    }

    private static <O> void coletarAbaixoDoNivel1(List<No<O>> nos, Set<String> abaixo) {
        for (var n : nos)
            for (var f : n.filhos()) {
                abaixo.add(f.aresta().destino());
                coletarAbaixoDoNivel1(List.of(f), abaixo);
            }
    }

    /**
     * O produto dos percentuais, em percentual: {@code p1 × p2 × ... / 100^(n-1)}, exato. Nulo se algum faltar. Um
     * percentual fora de 0 a 100 é erro de quem chama (a montagem recusa a aresta antes).
     */
    public static BigDecimal efetiva(List<BigDecimal> percentuais) {
        if (percentuais.isEmpty()) throw new IllegalArgumentException("caminho vazio");
        var produto = BigDecimal.ONE;
        for (var p : percentuais) {
            if (p == null) return null;
            if (!dentroDoIntervalo(p)) throw new IllegalArgumentException("percentual fora de 0 a 100: " + p);
            produto = produto.multiply(p);
        }
        return produto.movePointLeft(2 * (percentuais.size() - 1)).stripTrailingZeros();
    }

    static boolean dentroDoIntervalo(BigDecimal p) {
        return p.signum() >= 0 && p.compareTo(CEM) <= 0;
    }

    private static final class Montagem<O> {
        private final Fonte<O> fonte;
        private final int profundidade;
        private final Map<String, BigDecimal> elos;
        private final Set<String> sobrepostas;
        private final List<Recusada<O>> recusas = new ArrayList<>();
        private int nos;
        private boolean truncada;

        Montagem(Fonte<O> fonte, int profundidade, Map<String, BigDecimal> elos) {
            this(fonte, profundidade, elos, Set.of());
        }

        Montagem(Fonte<O> fonte, int profundidade, Map<String, BigDecimal> elos, Set<String> sobrepostas) {
            this.fonte = fonte;
            this.profundidade = profundidade;
            this.elos = elos;
            this.sobrepostas = sobrepostas;
        }

        List<No<O>> expandir(List<String> caminho, List<BigDecimal> percentuais, Elo elo) {
            var atual = caminho.getLast();
            var filhos = new ArrayList<No<O>>();
            for (var a : fonte.de(atual)) {
                if (a.destino().equals(atual)) {
                    recusas.add(new Recusada<>(caminho, a, Motivo.AUTO_PARTICIPACAO));
                    continue;
                }
                if (caminho.contains(a.destino())) {
                    recusas.add(new Recusada<>(caminho, a, Motivo.CICLO));
                    continue;
                }
                if (a.percentual() != null && !dentroDoIntervalo(a.percentual())) {
                    recusas.add(new Recusada<>(caminho, a, Motivo.PERCENTUAL_FORA_DO_INTERVALO));
                    continue;
                }
                if (nos >= MAXIMO_DE_NOS) {
                    truncada = true;
                    break;
                }
                nos++;
                var novoCaminho = new ArrayList<>(caminho);
                novoCaminho.add(a.destino());
                var novos = new ArrayList<>(percentuais);
                novos.add(a.percentual());
                int nivel = novoCaminho.size() - 1;
                List<No<O>> netos = List.of();
                boolean temMais = false;
                // percentual ausente fica nulo na lista: List.copyOf não aceita nulos
                var percentuaisDoCaminho = Collections.unmodifiableList(novos);
                if (nivel < profundidade) {
                    // nos caminhos que descem por uma sociedade de nível 1 sobreposta, o primeiro elo muda
                    var paraBaixo = percentuaisDoCaminho;
                    var eloAbaixo = elo;
                    if (nivel == 1 && elos.containsKey(a.destino())) {
                        var trocados = new ArrayList<BigDecimal>();
                        trocados.add(elos.get(a.destino()));
                        paraBaixo = Collections.unmodifiableList(trocados);
                        eloAbaixo = Elo.POSICAO_DIRETA_NA_INVESTIDA;
                    } else if (nivel == 1 && sobrepostas.contains(a.destino())) eloAbaixo = Elo.DECLARADO_SOBREPOSTO;
                    netos = expandir(List.copyOf(novoCaminho), paraBaixo, eloAbaixo);
                } else temMais = !fonte.de(a.destino()).isEmpty();
                filhos.add(new No<>(
                        a, nivel, List.copyOf(novoCaminho), percentuaisDoCaminho, efetiva(novos), temMais, elo, netos));
            }
            return List.copyOf(filhos);
        }
    }
}
