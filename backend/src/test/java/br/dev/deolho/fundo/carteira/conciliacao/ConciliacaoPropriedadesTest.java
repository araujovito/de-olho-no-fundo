package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.Etapa;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import net.jqwik.api.*;
import net.jqwik.api.constraints.IntRange;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Invariantes da conciliação conferidas em carteiras geradas: cada uma com créditos e cotas de valores, taxas e
 * tamanhos variados, posições que só existem num dos lados, taxas que divergem entre as fontes, cotas avaliadas
 * com diferença de até 4% e linhas abertas em até três tranches. Quando uma invariante falha, o jqwik reduz a
 * carteira até o menor exemplo que ainda falha.
 */
class ConciliacaoPropriedadesTest {
    private final MotorConciliacao motor = new MotorConciliacao();

    enum Presenca { AMBOS, SO_CDA, SO_RELATORIO }

    /**
     * Um ativo da carteira gerada.
     *
     * @param valorMil     valor na CDA, em R$ mil
     * @param spread       spread em centésimos de ponto (450 = CDI + 4,50%)
     * @param tranches     em quantas linhas o relatório abre o ativo
     * @param ruidoPorMil  diferença entre o valor do relatório e o da CDA (só cotas)
     * @param taxaDiverge  o relatório informa outra taxa (só créditos)
     */
    record Ativo(boolean cota, int valorMil, int spread, int tranches, int ruidoPorMil, boolean taxaDiverge,
                 Presenca presenca) {}

    record Documentos(CarteiraCda cda, RelatorioGerencial relatorio) {}

    @Provide
    Arbitrary<List<Ativo>> carteiras() {
        return Combinators.combine(
                Arbitraries.of(true, false),
                Arbitraries.integers().between(500, 90_000),
                Arbitraries.integers().between(20, 160).map(x -> x * 5),
                Arbitraries.frequency(Tuple.of(6, 1), Tuple.of(2, 2), Tuple.of(1, 3)),
                Arbitraries.integers().between(-40, 40),
                Arbitraries.frequency(Tuple.of(5, false), Tuple.of(1, true)),
                Arbitraries.frequency(Tuple.of(8, Presenca.AMBOS), Tuple.of(1, Presenca.SO_CDA), Tuple.of(1, Presenca.SO_RELATORIO))
        ).as(Ativo::new).list().ofMinSize(1).ofMaxSize(30);
    }

    static Documentos montar(List<Ativo> ativos) {
        var c = new Cenario();
        for (int i = 0; i < ativos.size(); i++) {
            var a = ativos.get(i);
            if (a.presenca() == Presenca.SO_RELATORIO) continue;
            var valor = String.valueOf(a.valorMil() * 1000L + i); // + i: nenhum valor exatamente igual a outro
            if (a.cota()) c.cota(String.format("%014d", i + 1), valor);
            else c.cra(taxa(a.spread(), false), valor);
        }
        for (int i = 0; i < ativos.size(); i++) {
            var a = ativos.get(i);
            if (a.presenca() == Presenca.SO_CDA) continue;
            var valor = BigDecimal.valueOf(a.valorMil() * 1000L + i).movePointLeft(6);
            if (a.cota()) valor = valor.multiply(BigDecimal.valueOf(1000 + a.ruidoPorMil())).movePointLeft(3);
            for (var parte : tranches(valor, a.tranches()))
                c.linha("Devedor " + i, a.cota() ? "FIAGRO" : "CRA", taxa(a.spread(), a.taxaDiverge()), parte.toPlainString());
        }
        return new Documentos(c.cda(), c.relatorio());
    }

    /** Divide o valor em partes iguais e arredonda cada uma como o relatório imprime (uma casa). */
    static List<BigDecimal> tranches(BigDecimal valor, int n) {
        var partes = new ArrayList<BigDecimal>();
        var resto = valor;
        for (int k = n; k > 1; k--) {
            var parte = valor.divide(BigDecimal.valueOf(n), 6, RoundingMode.HALF_UP);
            partes.add(parte);
            resto = resto.subtract(parte);
        }
        partes.add(resto);
        return partes.stream().map(p -> p.setScale(1, RoundingMode.HALF_UP)).toList();
    }

    private static String taxa(int spread, boolean diverge) {
        return BigDecimal.valueOf(spread + (diverge ? 50 : 0), 2).toPlainString();
    }

    @Property(tries = 300)
    void permutarLinhasEPosicoesNaoMudaOResultado(@ForAll("carteiras") List<Ativo> ativos, @ForAll Random aleatorio) {
        var d = montar(ativos);
        var linhas = new ArrayList<>(d.relatorio().linhas());
        var posicoes = new ArrayList<>(d.cda().posicoes());
        Collections.shuffle(linhas, aleatorio);
        Collections.shuffle(posicoes, aleatorio);
        var rel = d.relatorio();
        var cda = d.cda();
        var permutado = motor.conciliar(
                new CarteiraCda(cda.cnpjFundo(), cda.competencia(), cda.geradoEm(), cda.patrimonioLiquido(), posicoes),
                new RelatorioGerencial(rel.perfil(), linhas, rel.totalMilhoes(), rel.origemTotal(), rel.linhasIncompletas()));
        assertThat(permutado).isEqualTo(motor.conciliar(cda, rel));
    }

    @Property(tries = 300)
    void nenhumaPosicaoNemLinhaEhUsadaDuasVezes(@ForAll("carteiras") List<Ativo> ativos) {
        var d = montar(ativos);
        var r = motor.conciliar(d.cda(), d.relatorio());
        var posicoes = new HashSet<Integer>();
        var linhas = new HashSet<Integer>();
        for (var p : r.pares()) {
            assertThat(posicoes.add(p.posicao().ordem())).as("posição %s usada duas vezes", p.posicao().caminho()).isTrue();
            p.linhas().forEach(l -> assertThat(linhas.add(l.ordem())).as("linha %d usada duas vezes", l.ordem()).isTrue());
        }
        // e tudo aparece em algum lugar: par, sobra ou caixa
        r.sobrasRelatorio().forEach(s -> assertThat(linhas.add(s.linha().ordem())).isTrue());
        r.linhasDeCaixa().forEach(l -> assertThat(linhas.add(l.ordem())).isTrue());
        r.sobrasCda().forEach(s -> assertThat(posicoes.add(s.posicao().ordem())).isTrue());
        assertThat(linhas).hasSize(d.relatorio().linhas().size());
        assertThat(posicoes).hasSize(d.cda().posicoes().size());
    }

    @Property(tries = 300)
    void aSomaConciliadaNuncaPassaDoTotal(@ForAll("carteiras") List<Ativo> ativos) {
        var d = montar(ativos);
        var r = motor.conciliar(d.cda(), d.relatorio());
        var comDevedor = d.relatorio().linhas().stream().filter(l -> l.devedor().isPresent())
                .map(Linha::valorMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(r.valorConciliavelMilhoes()).isEqualByComparingTo(comDevedor);
        assertThat(r.valorConciliadoMilhoes()).isLessThanOrEqualTo(r.valorConciliavelMilhoes());
        assertThat(r.fracaoConciliada()).isBetween(BigDecimal.ZERO, BigDecimal.ONE);
        r.pares().forEach(p -> assertThat(p.evidencia().erroNormalizado()).isBetween(0.0, 1.0));
    }

    @Property(tries = 300)
    void dividirUmaPosicaoEmTranchesEhRecompostoPelaEtapa4(
            @ForAll boolean cota, @ForAll @IntRange(min = 2, max = 4) int partes,
            @ForAll @IntRange(min = 5_000, max = 60_000) int valorMil,
            @ForAll @IntRange(min = 20, max = 160) int spread, @ForAll("fundo") List<Ativo> fundo) {
        // o fundo da carteira fica entre R$ 100 e 300 mi, longe da posição dividida (R$ 5 a 60 mi)
        var ativos = new ArrayList<>(fundo);
        ativos.add(new Ativo(cota, valorMil, spread * 5, partes, 0, false, Presenca.AMBOS));
        var d = montar(ativos);
        var dividida = d.cda().posicoes().getLast();
        var tranchesDaPosicao = d.relatorio().linhas().stream()
                .filter(l -> l.devedor().orElseThrow().equals("Devedor " + (ativos.size() - 1))).toList();

        var r = motor.conciliar(d.cda(), d.relatorio());

        assertThat(r.pares()).filteredOn(p -> p.posicao().equals(dividida)).singleElement().satisfies(p -> {
            assertThat(p.etapa()).isEqualTo(Etapa.SOMA_DE_LINHAS);
            assertThat(p.linhas()).containsExactlyElementsOf(tranchesDaPosicao);
        });
    }

    @Provide
    Arbitrary<List<Ativo>> fundo() {
        return Combinators.combine(Arbitraries.of(true, false), Arbitraries.integers().between(100_000, 300_000),
                        Arbitraries.integers().between(20, 160).map(x -> x * 5), Arbitraries.integers().between(-40, 40))
                .as((cota, valor, spread, ruido) -> new Ativo(cota, valor, spread, 1, ruido, false, Presenca.AMBOS))
                .list().ofMaxSize(15);
    }

    @Example
    void umaCarteiraSemNadaEmComum() {
        var d = montar(List.of(new Ativo(false, 10_000, 400, 1, 0, false, Presenca.SO_CDA),
                new Ativo(true, 20_000, 400, 1, 0, false, Presenca.SO_RELATORIO)));
        var r = motor.conciliar(d.cda(), d.relatorio());
        assertThat(r.pares()).isEmpty();
        assertThat(r.sobrasRelatorio()).hasSize(1);
        assertThat(r.sobrasCda()).extracting(s -> s.posicao()).allMatch(PosicaoCda.CreditoPrivado.class::isInstance);
    }
}
