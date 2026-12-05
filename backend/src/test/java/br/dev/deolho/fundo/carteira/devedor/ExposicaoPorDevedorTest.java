package br.dev.deolho.fundo.carteira.devedor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.devedor.ExposicaoPorDevedor.Devedor;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

class ExposicaoPorDevedorTest {
    record L(String devedor, String valor, String pct) {}

    static List<Devedor<L>> agrupar(List<L> linhas) {
        return ExposicaoPorDevedor.agrupar(
                linhas,
                l -> Optional.ofNullable(l.devedor()),
                l -> new BigDecimal(l.valor()),
                l -> new BigDecimal(l.pct()));
    }

    @Test
    void chaveIgnoraAcentoCaixaEPontuacao() {
        assertThat(ExposicaoPorDevedor.chave("FIAGRO Ponto-Rural")).isEqualTo("fiagropontorural");
        assertThat(ExposicaoPorDevedor.chave("Fiagro  Ponto Rural")).isEqualTo("fiagropontorural");
        assertThat(ExposicaoPorDevedor.chave("Agrológica Açúcar")).isEqualTo("agrologicaacucar");
        assertThat(ExposicaoPorDevedor.chave("UISA 2")).isEqualTo("uisa2");
    }

    @Test
    void somaAsLinhasDoMesmoDevedorEOrdenaDoMaiorParaOMenor() {
        var devedores = agrupar(List.of(
                new L("Minerva", "10.0", "0.6"),
                new L("Hohl", "62.3", "3.8"),
                new L(null, "254.0", "15.4"),
                new L("MINERVA", "5.5", "0.3"),
                new L("Ubyfol", "62.3", "3.8"),
                new L("  ", "1.0", "0.1")));
        assertThat(devedores).extracting(Devedor::chave).containsExactly("hohl", "ubyfol", "minerva");
        var minerva = devedores.getLast();
        assertThat(minerva.nome()).isEqualTo("Minerva");
        assertThat(minerva.linhas()).hasSize(2);
        assertThat(minerva.valorMilhoes()).isEqualByComparingTo("15.5");
        assertThat(minerva.percentualPl()).isEqualByComparingTo("0.9");
        assertThatThrownBy(() -> minerva.linhas().add(null)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void nomeSemLetraNemDigitoNaoViraDevedor() {
        assertThat(agrupar(List.of(new L("-", "1.0", "0.1"), new L("A", "2.0", "0.2"))))
                .extracting(Devedor::nome)
                .containsExactly("A");
    }

    @Test
    void concentracaoDosMaioresContraOTotal() {
        var devedores = agrupar(List.of(
                new L("A", "50.0", "5.0"),
                new L("B", "30.0", "3.0"),
                new L("C", "20.0", "2.0"),
                new L("D", "1.0", "0.1")));
        var top2 = ExposicaoPorDevedor.concentracao(devedores, 2, new BigDecimal("300.0"));
        assertThat(top2.maiores()).isEqualTo(2);
        assertThat(top2.devedores()).isEqualTo(2);
        assertThat(top2.valorMilhoes()).isEqualByComparingTo("80.0");
        assertThat(top2.percentualPl()).isEqualByComparingTo("8.0");
        assertThat(top2.percentualDoTotal()).isEqualByComparingTo("26.67");
        assertThat(top2.percentualDoTotal().scale()).isEqualTo(2);

        var top10 = ExposicaoPorDevedor.concentracao(devedores, 10, new BigDecimal("300.0"));
        assertThat(top10.maiores()).isEqualTo(10);
        assertThat(top10.devedores()).isEqualTo(4);
        assertThat(top10.valorMilhoes()).isEqualByComparingTo("101.0");

        var um = ExposicaoPorDevedor.concentracao(devedores, 1, new BigDecimal("300.0"));
        assertThat(um.devedores()).isEqualTo(1);
        assertThat(um.valorMilhoes()).isEqualByComparingTo("50.0");

        assertThat(ExposicaoPorDevedor.concentracao(devedores, 2, BigDecimal.ZERO)
                        .percentualDoTotal())
                .isNull();
        assertThat(ExposicaoPorDevedor.concentracao(List.of(), 5, BigDecimal.TEN)
                        .valorMilhoes())
                .isEqualByComparingTo("0");
        assertThatThrownBy(() -> ExposicaoPorDevedor.concentracao(devedores, 0, BigDecimal.TEN))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** Concentração cresce com o número de devedores e nunca passa da soma de todos. */
    @Property
    void concentracaoMonotona(@ForAll @IntRange(min = 1, max = 20) int n, @ForAll @IntRange(min = 1, max = 30) int k) {
        var linhas = new java.util.ArrayList<L>();
        for (int i = 0; i < n; i++) linhas.add(new L("D" + i, String.valueOf((i * 7) % 11 + 1), "1"));
        var devedores = agrupar(linhas);
        var total = devedores.stream().map(Devedor::valorMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add);
        var menor = ExposicaoPorDevedor.concentracao(devedores, k, total);
        var maior = ExposicaoPorDevedor.concentracao(devedores, k + 1, total);
        assertThat(maior.valorMilhoes()).isGreaterThanOrEqualTo(menor.valorMilhoes());
        assertThat(maior.valorMilhoes()).isLessThanOrEqualTo(total);
        assertThat(menor.devedores()).isEqualTo(Math.min(k, n));
    }
}
