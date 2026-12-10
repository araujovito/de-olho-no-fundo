package br.dev.deolho.fundo.companhia.demonstracoes;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.companhia.Formulario;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

/** Propriedades da data de corte, com publicações sorteadas. */
class LeiturasPropriedadesTest {
    private static final LocalDate INICIO = LocalDate.of(2021, 1, 1);
    private static final LocalDate[] PERIODOS = {
        LocalDate.of(2023, 12, 31), LocalDate.of(2024, 12, 31), LocalDate.of(2025, 12, 31)
    };

    private record Sorteio(List<Leituras.Cobertura> com, List<Publicacao> sem) {}

    private static Sorteio sortear(long semente, int quantas) {
        var r = new Random(semente);
        var com = new ArrayList<Leituras.Cobertura>();
        var sem = new ArrayList<Publicacao>();
        for (int i = 0; i < quantas; i++) {
            var periodo = PERIODOS[r.nextInt(PERIODOS.length)];
            var entrega = periodo.plusDays(1 + r.nextInt(700));
            var conteudo = r.nextInt(4) > 0;
            var coluna = conteudo && r.nextBoolean() ? Coluna.PENULTIMO : Coluna.ULTIMO;
            var p = new Publicacao(Formulario.DFP, periodo, 1 + r.nextInt(3), 100_000 + i, entrega, coluna, conteudo);
            if (conteudo) com.add(new Leituras.Cobertura(p, periodo));
            else sem.add(p);
        }
        return new Sorteio(com, sem);
    }

    /** Nada entregue depois do corte aparece: nem como selecionada, nem nas versões. */
    @Property
    void corteNaoEnxergaOFuturo(
            @ForAll long semente,
            @ForAll @IntRange(min = 1, max = 30) int quantas,
            @ForAll @IntRange(max = 2500) int dias) {
        var s = sortear(semente, quantas);
        var corte = INICIO.plusDays(dias);
        for (var periodo : PERIODOS) {
            var c = Leituras.consultar(s.com(), s.sem(), periodo, corte);
            for (var v : c.versoes()) assertThat(v.entrega()).isBeforeOrEqualTo(corte);
            if (c.selecionada() != null) assertThat(c.selecionada().entrega()).isBeforeOrEqualTo(corte);
        }
    }

    /** Acrescentar publicações entregues depois do corte não muda a leitura no corte. */
    @Property
    void publicacaoPosteriorNaoMudaALeituraNoCorte(
            @ForAll long semente,
            @ForAll @IntRange(min = 1, max = 30) int quantas,
            @ForAll @IntRange(max = 2500) int dias) {
        var s = sortear(semente, quantas);
        var corte = INICIO.plusDays(dias);
        var antes = Leituras.consultar(s.com(), s.sem(), null, corte);
        var com = new ArrayList<>(s.com());
        for (var periodo : PERIODOS)
            com.add(new Leituras.Cobertura(
                    new Publicacao(Formulario.DFP, periodo, 9, 999_999, corte.plusDays(1), Coluna.ULTIMO, true),
                    periodo));
        var depois = Leituras.consultar(com, s.sem(), null, corte);
        assertThat(depois).isEqualTo(antes);
    }

    /** Sem corte, a selecionada é a última publicação do período, e nenhuma versão vem depois dela. */
    @Property
    void semCorteASelecionadaEAUltima(@ForAll long semente, @ForAll @IntRange(min = 1, max = 30) int quantas) {
        var s = sortear(semente, quantas);
        for (var periodo : PERIODOS) {
            var c = Leituras.consultar(s.com(), s.sem(), periodo, null);
            for (var v : c.versoes())
                assertThat(Publicacao.ORDEM.compare(v, c.selecionada())).isLessThanOrEqualTo(0);
            assertThat(c.versoes()).isSortedAccordingTo(Publicacao.ORDEM);
        }
    }
}
