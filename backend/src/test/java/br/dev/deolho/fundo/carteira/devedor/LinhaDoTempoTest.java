package br.dev.deolho.fundo.carteira.devedor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.devedor.LinhaDoTempo.Periodo;
import br.dev.deolho.fundo.carteira.devedor.LinhaDoTempo.Ponto;
import br.dev.deolho.fundo.carteira.devedor.LinhaDoTempo.Situacao;
import java.time.YearMonth;
import java.util.Optional;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class LinhaDoTempoTest {
    static YearMonth m(int ano, int mes) {
        return YearMonth.of(ano, mes);
    }

    @Test
    void semRelatorioNaoHaPonto() {
        var t = LinhaDoTempo.de(new TreeMap<YearMonth, Optional<String>>());
        assertThat(t.pontos()).isEmpty();
        assertThat(t.periodos()).isEmpty();
    }

    @Test
    void entradaObservadaSaidaEVolta() {
        var serie = new TreeMap<YearMonth, Optional<String>>();
        serie.put(m(2026, 1), Optional.empty());
        serie.put(m(2026, 2), Optional.of("fev"));
        serie.put(m(2026, 3), Optional.of("mar"));
        serie.put(m(2026, 4), Optional.empty());
        serie.put(m(2026, 6), Optional.of("jun"));
        var t = LinhaDoTempo.de(serie);
        assertThat(t.pontos())
                .extracting(Ponto::situacao)
                .containsExactly(
                        Situacao.AUSENTE,
                        Situacao.PRESENTE,
                        Situacao.PRESENTE,
                        Situacao.AUSENTE,
                        Situacao.SEM_RELATORIO,
                        Situacao.PRESENTE);
        assertThat(t.pontos())
                .extracting(Ponto::competencia)
                .containsExactly(m(2026, 1), m(2026, 2), m(2026, 3), m(2026, 4), m(2026, 5), m(2026, 6));
        assertThat(t.pontos()).extracting(Ponto::dado).containsExactly(null, "fev", "mar", null, null, "jun");
        assertThat(t.periodos())
                .containsExactly(
                        new Periodo(m(2026, 2), m(2026, 1), m(2026, 3), m(2026, 4)),
                        new Periodo(m(2026, 6), m(2026, 4), m(2026, 6), null));
        assertThat(t.periodos().getFirst().entradaObservada()).isTrue();
    }

    @Test
    void mesSemRelatorioNoMeioNaoInterrompeEPresencaNoInicioNaoEhEntradaObservada() {
        var serie = new TreeMap<YearMonth, Optional<Integer>>();
        serie.put(m(2025, 11), Optional.of(1));
        serie.put(m(2026, 2), Optional.of(2));
        serie.put(m(2026, 3), Optional.empty());
        var t = LinhaDoTempo.de(serie);
        assertThat(t.pontos()).hasSize(5);
        assertThat(t.periodos()).singleElement().satisfies(p -> {
            assertThat(p.entrada()).isEqualTo(m(2025, 11));
            assertThat(p.entradaObservada()).isFalse();
            assertThat(p.ausenteAntesEm()).isNull();
            assertThat(p.ultimaPresenca()).isEqualTo(m(2026, 2));
            assertThat(p.saida()).isEqualTo(m(2026, 3));
        });
    }

    @Test
    void sempreAusenteNaoTemPeriodo() {
        var serie = new TreeMap<YearMonth, Optional<String>>();
        serie.put(m(2026, 1), Optional.empty());
        serie.put(m(2026, 2), Optional.empty());
        var t = LinhaDoTempo.de(serie);
        assertThat(t.periodos()).isEmpty();
        assertThatThrownBy(() -> t.pontos().add(null)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> t.periodos().add(null)).isInstanceOf(UnsupportedOperationException.class);
    }
}
