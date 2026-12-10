package br.dev.deolho.fundo.companhia.societario;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

/**
 * Propriedades da cadeia em grafos gerados (com ciclos, autoparticipação, percentuais ausentes e fora do intervalo):
 * a participação efetiva nunca passa de 100% nem fica negativa, nunca cresce ao descer um nível, nenhum caminho
 * repete uma sociedade, e toda aresta que fecharia um ciclo aparece como recusa.
 */
class CadeiaSocietariaPropriedadesTest {

    record Grafo(Map<String, List<CadeiaSocietaria.Aresta<String>>> arestas) implements CadeiaSocietaria.Fonte<String> {
        @Override
        public List<CadeiaSocietaria.Aresta<String>> de(String s) {
            return arestas.getOrDefault(s, List.of());
        }
    }

    static Grafo gerar(long semente, int sociedades, int arestas) {
        var r = new Random(semente);
        var mapa = new HashMap<String, List<CadeiaSocietaria.Aresta<String>>>();
        var pares = new HashSet<String>();
        for (int i = 0; i < arestas; i++) {
            var de = "s" + r.nextInt(sociedades);
            var para = "s" + r.nextInt(sociedades);
            // uma declaração por par, como no FRE (uma linha por sociedade investida)
            if (!pares.add(de + ">" + para)) continue;
            BigDecimal p;
            int sorteio = r.nextInt(20);
            if (sorteio == 0) p = null;
            else if (sorteio == 1) p = BigDecimal.valueOf(100 + r.nextInt(50) + 1);
            else if (sorteio == 2) p = BigDecimal.valueOf(-(r.nextInt(10) + 1));
            else if (sorteio == 3) p = BigDecimal.valueOf(100);
            else p = BigDecimal.valueOf(r.nextInt(100_000_001), 6); // 0 a 100, seis casas
            mapa.computeIfAbsent(de, k -> new ArrayList<>())
                    .add(new CadeiaSocietaria.Aresta<>(para, p, de + ">" + para));
        }
        return new Grafo(mapa);
    }

    @Property
    void efetivaFicaEntreZeroECemENuncaCresceAoDescer(
            @ForAll long semente,
            @ForAll @IntRange(min = 1, max = 12) int sociedades,
            @ForAll @IntRange(min = 0, max = 40) int arestas,
            @ForAll @IntRange(min = 1, max = 4) int profundidade) {
        var cadeia = CadeiaSocietaria.montar("s0", gerar(semente, sociedades, arestas), profundidade);
        var pilha = new ArrayList<>(cadeia.filhos());
        while (!pilha.isEmpty()) {
            var n = pilha.removeLast();
            assertThat(n.nivel()).isBetween(1, profundidade);
            assertThat(n.caminho()).hasSize(n.nivel() + 1).doesNotHaveDuplicates();
            assertThat(n.caminho().getFirst()).isEqualTo("s0");
            if (n.efetiva() != null) {
                assertThat(n.efetiva()).isBetween(BigDecimal.ZERO, BigDecimal.valueOf(100));
                assertThat(n.percentuais()).doesNotContainNull();
            } else assertThat(n.percentuais()).containsNull();
            for (var f : n.filhos()) {
                if (n.efetiva() != null && f.efetiva() != null)
                    assertThat(f.efetiva()).isLessThanOrEqualTo(n.efetiva());
                if (n.efetiva() == null) assertThat(f.efetiva()).isNull();
            }
            pilha.addAll(n.filhos());
        }
    }

    @Property
    void arestaQueVoltaAoCaminhoViraRecusaENaoNo(
            @ForAll long semente,
            @ForAll @IntRange(min = 1, max = 8) int sociedades,
            @ForAll @IntRange(min = 0, max = 30) int arestas) {
        var grafo = gerar(semente, sociedades, arestas);
        var cadeia = CadeiaSocietaria.montar("s0", grafo, 4);
        for (var r : cadeia.recusas()) {
            var origem = r.caminho().getLast();
            switch (r.motivo()) {
                case AUTO_PARTICIPACAO -> assertThat(r.aresta().destino()).isEqualTo(origem);
                case CICLO -> assertThat(r.caminho()).contains(r.aresta().destino());
                case PERCENTUAL_FORA_DO_INTERVALO ->
                    assertThat(CadeiaSocietaria.dentroDoIntervalo(r.aresta().percentual()))
                            .isFalse();
            }
        }
        // todo nó expandido (abaixo da profundidade) tem cada aresta ou como filho, ou como recusa
        var pilha = new ArrayList<>(cadeia.filhos());
        while (!pilha.isEmpty()) {
            var n = pilha.removeLast();
            if (n.nivel() < 4 && !cadeia.truncada()) {
                int saidas = grafo.de(n.aresta().destino()).size();
                long recusasAqui = cadeia.recusas().stream()
                        .filter(r -> r.caminho().equals(n.caminho()))
                        .count();
                assertThat(n.filhos().size() + recusasAqui).isEqualTo(saidas);
            }
            pilha.addAll(n.filhos());
        }
    }
}
