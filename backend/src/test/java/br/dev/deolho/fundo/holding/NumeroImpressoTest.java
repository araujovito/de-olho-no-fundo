package br.dev.deolho.fundo.holding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class NumeroImpressoTest {
    @Test
    void formatosDaItausa() {
        assertThat(NumeroImpresso.ler("98.679").valor()).isEqualByComparingTo("98679");
        assertThat(NumeroImpresso.ler("(2.020)").valor()).isEqualByComparingTo("-2020");
        assertThat(NumeroImpresso.ler("−20,1").valor()).isEqualByComparingTo("-20.1");
        assertThat(NumeroImpresso.ler("-3").valor()).isEqualByComparingTo("-3");
        assertThat(NumeroImpresso.ler("37,74%").valor()).isEqualByComparingTo("37.74");
        assertThat(NumeroImpresso.ler("14,0").valor().scale()).isEqualTo(1);
        assertThat(NumeroImpresso.ler(" 7 ").impresso()).isEqualTo("7");
    }

    @Test
    void tracoEhZeroDeclaradoEVazioEhAusente() {
        var traco = NumeroImpresso.ler("-");
        assertThat(traco.traco()).isTrue();
        assertThat(traco.valor()).isZero();
        assertThat(traco.ausente()).isFalse();
        assertThat(NumeroImpresso.ler("–").traco()).isTrue();
        var vazio = NumeroImpresso.ler("  ");
        assertThat(vazio.ausente()).isTrue();
        assertThat(vazio.traco()).isFalse();
        assertThat(NumeroImpresso.ler("12").traco()).isFalse();
        assertThat(NumeroImpresso.ler("12").ausente()).isFalse();
    }

    @Test
    void foraDoPadraoEhRecusado() {
        for (var t : new String[] {"98679", "1.23", "abc", "(12", "12,", "1.2345"})
            assertThatThrownBy(() -> NumeroImpresso.ler(t)).as(t).isInstanceOf(IllegalArgumentException.class);
    }
}
