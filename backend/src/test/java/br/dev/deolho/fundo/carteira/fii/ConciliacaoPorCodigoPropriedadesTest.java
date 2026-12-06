package br.dev.deolho.fundo.carteira.fii;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.Classe;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

class ConciliacaoPorCodigoPropriedadesTest {

    private static final List<String> CODIGOS =
            List.of("22G0282284", "22G0282370", "17I0141606", "17I0141643", "26H4361238", "24H2231338", "14C0138075");

    /** Uma carteira: linhas do relatório e lotes do informe, com códigos sorteados de um conjunto pequeno. */
    record Carteira(List<LinhaRelatorio> linhas, List<LoteInforme> lotes) {}

    @Provide
    Arbitrary<Carteira> carteiras() {
        var linha = Combinators.combine(
                        Arbitraries.of(CODIGOS),
                        Arbitraries.of("A", "B", "C"),
                        Arbitraries.integers().between(1, 5000))
                .as((codigo, devedor, decimos) -> new Object[] {codigo, devedor, decimos});
        var lote = Combinators.combine(
                        Arbitraries.of(CODIGOS),
                        Arbitraries.longs().between(1, 500_000_000_00L),
                        Arbitraries.of("", " (COMPROMISSADA)"))
                .as((codigo, centavos, obs) -> new Object[] {codigo, centavos, obs});
        return Combinators.combine(linha.list().ofMaxSize(6), lote.list().ofMaxSize(9))
                .as((ls, os) -> {
                    var linhas = new ArrayList<LinhaRelatorio>();
                    for (int i = 0; i < ls.size(); i++) {
                        var l = ls.get(i);
                        linhas.add(new LinhaRelatorio(
                                i + 1,
                                (String) l[0],
                                (String) l[1],
                                "CDI+",
                                BigDecimal.valueOf((int) l[2], 1),
                                "p. 1, linha " + (i + 1)));
                    }
                    var lotes = new ArrayList<LoteInforme>();
                    for (int i = 0; i < os.size(); i++) {
                        var o = os.get(i);
                        lotes.add(new LoteInforme(
                                (String) o[0],
                                "SEC - CRI - " + o[0] + o[2],
                                1,
                                BigDecimal.valueOf((long) o[1], 2),
                                "linha " + (i + 1)));
                    }
                    return new Carteira(linhas, lotes);
                });
    }

    @Property(tries = 300)
    void cadaLoteApareceExatamenteUmaVez(@ForAll("carteiras") Carteira c) {
        var r = new ConciliacaoPorCodigo().conciliar(c.linhas(), c.lotes());
        var vistos = new IdentityHashMap<LoteInforme, Integer>();
        r.grupos().forEach(g -> g.lotes().forEach(l -> vistos.merge(l, 1, Integer::sum)));
        r.lotesSemLinha().forEach(s -> vistos.merge(s.lote(), 1, Integer::sum));
        assertThat(vistos).hasSize(c.lotes().size());
        assertThat(vistos.values()).allMatch(n -> n == 1);
        // dentro do grupo, cada lote vai para no máximo uma tranche, e só lote do próprio grupo
        for (var g : r.grupos()) {
            var nasTranches =
                    g.tranches().stream().flatMap(t -> t.lotes().stream()).toList();
            assertThat(nasTranches).doesNotHaveDuplicates();
            assertThat(g.lotes()).containsAll(nasTranches);
            assertThat(nasTranches).allMatch(l -> l.codigo().equals(g.codigo()));
            assertThat(g.tranches()).allMatch(t -> t.linha().codigo().equals(g.codigo()));
        }
        assertThat(r.tranches().count()).isEqualTo(c.linhas().size());
    }

    @Property(tries = 300)
    void permutarAEntradaNaoMudaOResultado(@ForAll("carteiras") Carteira c, @ForAll Random aleatorio) {
        var linhas = new ArrayList<>(c.linhas());
        var lotes = new ArrayList<>(c.lotes());
        Collections.shuffle(linhas, aleatorio);
        Collections.shuffle(lotes, aleatorio);
        var motor = new ConciliacaoPorCodigo();
        assertThat(motor.conciliar(linhas, lotes)).isEqualTo(motor.conciliar(c.linhas(), c.lotes()));
    }

    @Property(tries = 300)
    void lotesQueSomamALinhaSaoIguais(@ForAll("partes") List<Long> centavos, @ForAll Random aleatorio) {
        long total = centavos.stream().mapToLong(Long::longValue).sum();
        // a linha imprime o total em R$ mi com uma casa; os lotes somam exatamente o total arredondado
        var impresso = BigDecimal.valueOf(total, 2).movePointLeft(6).setScale(1, java.math.RoundingMode.HALF_UP);
        var lotes = new ArrayList<LoteInforme>();
        for (int i = 0; i < centavos.size(); i++)
            lotes.add(new LoteInforme(
                    "22G0282284", "SEC", 1, BigDecimal.valueOf(centavos.get(i), 2), "linha " + (i + 1)));
        Collections.shuffle(lotes, aleatorio);
        var r = new ConciliacaoPorCodigo()
                .conciliar(List.of(new LinhaRelatorio(1, "22G0282284", "A", "CDI+", impresso, "p. 1")), lotes);
        assertThat(r.tranches()).extracting(t -> t.classe()).containsExactly(Classe.IGUAL);
    }

    @Provide
    Arbitrary<List<Long>> partes() {
        return Arbitraries.longs()
                .between(1, 300_000_000_00L)
                .list()
                .ofMinSize(1)
                .ofMaxSize(8);
    }
}
