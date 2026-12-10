package br.dev.deolho.fundo.companhia.societario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CadeiaSocietariaTest {
    /** Grafo de teste: chave → arestas (destino, percentual). */
    static CadeiaSocietaria.Fonte<String> grafo(Object... trincas) {
        Map<String, List<CadeiaSocietaria.Aresta<String>>> mapa = new HashMap<>();
        for (int i = 0; i < trincas.length; i += 3) {
            var de = (String) trincas[i];
            var para = (String) trincas[i + 1];
            var p = trincas[i + 2] == null ? null : new BigDecimal((String) trincas[i + 2]);
            mapa.computeIfAbsent(de, k -> new ArrayList<>())
                    .add(new CadeiaSocietaria.Aresta<>(para, p, de + "->" + para));
        }
        return s -> mapa.getOrDefault(s, List.of());
    }

    static BigDecimal bd(String s) {
        return new BigDecimal(s);
    }

    /** O caso que motiva a regra: Itaúsa → IUPAR (66,53%) → Itaú Unibanco (26,346%) e Itaúsa → Itaú (direto). */
    @Test
    void efetivaEhOProdutoExatoDoCaminhoEDiretaEIndiretaFicamSeparadas() {
        var fonte = grafo(
                "itausa", "iupar", "66.53", "itausa", "itau", "37.52", "iupar", "itau", "26.346", "itausa", "aegea",
                "13.27", "aegea", "aguas", "49.81", "itausa", "aguas", "2.56");
        var cadeia = CadeiaSocietaria.montar("itausa", fonte, 3);
        assertThat(cadeia.recusas()).isEmpty();
        assertThat(cadeia.truncada()).isFalse();
        assertThat(cadeia.filhos())
                .extracting(n -> n.aresta().destino())
                .containsExactly("iupar", "itau", "aegea", "aguas");
        var iupar = cadeia.filhos().getFirst();
        assertThat(iupar.nivel()).isEqualTo(1);
        assertThat(iupar.efetiva()).isEqualByComparingTo("66.53");
        var viaIupar = iupar.filhos().getFirst();
        assertThat(viaIupar.caminho()).containsExactly("itausa", "iupar", "itau");
        assertThat(viaIupar.nivel()).isEqualTo(2);
        // 66,53 × 26,346 / 100 = 17,5279938, sem arredondar
        assertThat(viaIupar.efetiva()).isEqualTo(bd("17.5279938"));
        var viaAegea = cadeia.filhos().get(2).filhos().getFirst();
        assertThat(viaAegea.efetiva()).isEqualTo(bd("6.609787"));
        // a direta em Águas do Rio (2,56%) não é somada à indireta
        assertThat(cadeia.filhos().get(3).efetiva()).isEqualByComparingTo("2.56");
        assertThat(cadeia.filhos().get(3).filhos()).isEmpty();
    }

    @Test
    void cicloEAutoParticipacaoSaoRecusadosEListados() {
        var fonte = grafo("a", "a", "100", "a", "b", "50", "b", "c", "50", "c", "a", "10", "c", "b", "5");
        var cadeia = CadeiaSocietaria.montar("a", fonte, 5);
        assertThat(cadeia.recusas())
                .extracting(r -> r.aresta().origem(), CadeiaSocietaria.Recusada::motivo)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("a->a", CadeiaSocietaria.Motivo.AUTO_PARTICIPACAO),
                        org.assertj.core.groups.Tuple.tuple("c->a", CadeiaSocietaria.Motivo.CICLO),
                        org.assertj.core.groups.Tuple.tuple("c->b", CadeiaSocietaria.Motivo.CICLO));
        assertThat(cadeia.recusas().get(1).caminho()).containsExactly("a", "b", "c");
        var c = cadeia.filhos().getFirst().filhos().getFirst();
        assertThat(c.efetiva()).isEqualTo(bd("25"));
        assertThat(c.filhos()).isEmpty();
    }

    @Test
    void percentualForaDoIntervaloEhRecusadoEAusenteNaoViraZero() {
        var fonte =
                grafo("a", "b", "120", "a", "c", "-1", "a", "d", null, "d", "e", "50", "a", "f", "0", "f", "g", "100");
        var cadeia = CadeiaSocietaria.montar("a", fonte, 3);
        assertThat(cadeia.recusas())
                .extracting(CadeiaSocietaria.Recusada::motivo)
                .containsOnly(CadeiaSocietaria.Motivo.PERCENTUAL_FORA_DO_INTERVALO)
                .hasSize(2);
        var d = cadeia.filhos().getFirst();
        assertThat(d.aresta().destino()).isEqualTo("d");
        assertThat(d.efetiva()).isNull();
        assertThat(d.filhos().getFirst().efetiva()).isNull();
        assertThat(d.filhos().getFirst().percentuais()).containsExactly(null, bd("50"));
        var g = cadeia.filhos().get(1).filhos().getFirst();
        assertThat(g.efetiva()).isEqualByComparingTo("0");
    }

    @Test
    void profundidadeMarcaQuemTemMaisAbaixo() {
        var fonte = grafo("a", "b", "50", "b", "c", "50", "c", "d", "50");
        var cadeia = CadeiaSocietaria.montar("a", fonte, 2);
        var c = cadeia.filhos().getFirst().filhos().getFirst();
        assertThat(c.nivel()).isEqualTo(2);
        assertThat(c.temMais()).isTrue();
        assertThat(c.filhos()).isEmpty();
        assertThat(cadeia.filhos().getFirst().temMais()).isFalse();
        assertThat(CadeiaSocietaria.montar("a", fonte, 3)
                        .filhos()
                        .getFirst()
                        .filhos()
                        .getFirst()
                        .temMais())
                .isFalse();
        assertThatThrownBy(() -> CadeiaSocietaria.montar("a", fonte, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CadeiaSocietaria.montar("a", fonte, CadeiaSocietaria.PROFUNDIDADE_MAXIMA + 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(CadeiaSocietaria.montar("a", fonte, CadeiaSocietaria.PROFUNDIDADE_MAXIMA)
                        .profundidade())
                .isEqualTo(CadeiaSocietaria.PROFUNDIDADE_MAXIMA);
    }

    @Test
    void limiteDeNosMarcaACadeiaComoTruncada() {
        // 100 filhos por nível, 2 níveis: 100 + 10.000 nós passa do limite
        CadeiaSocietaria.Fonte<String> fonte = s -> s.length() > 6
                ? List.of()
                : java.util.stream.IntStream.range(0, 100)
                        .mapToObj(i -> new CadeiaSocietaria.Aresta<>(s + "." + i, bd("1"), ""))
                        .toList();
        var cadeia = CadeiaSocietaria.montar("r", fonte, 2);
        assertThat(cadeia.truncada()).isTrue();
        var nos = cadeia.filhos().size()
                + cadeia.filhos().stream().mapToInt(n -> n.filhos().size()).sum();
        assertThat(nos).isEqualTo(CadeiaSocietaria.MAXIMO_DE_NOS);
        assertThat(CadeiaSocietaria.montar("r", s -> s.equals("r") ? fonte.de(s) : List.of(), 2)
                        .truncada())
                .isFalse();
    }

    @Test
    void efetivaRecusaEntradaInvalida() {
        assertThat(CadeiaSocietaria.efetiva(List.of(bd("100"), bd("100"), bd("100"))))
                .isEqualByComparingTo("100");
        assertThat(CadeiaSocietaria.efetiva(List.of(bd("0")))).isEqualByComparingTo("0");
        assertThat(CadeiaSocietaria.efetiva(Arrays.asList(bd("10"), null))).isNull();
        assertThatThrownBy(() -> CadeiaSocietaria.efetiva(List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CadeiaSocietaria.efetiva(List.of(bd("100.0001"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CadeiaSocietaria.efetiva(List.of(bd("50"), bd("-0.1"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(CadeiaSocietaria.dentroDoIntervalo(bd("100"))).isTrue();
        assertThat(CadeiaSocietaria.dentroDoIntervalo(bd("0"))).isTrue();
    }
}
