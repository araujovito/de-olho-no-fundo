package br.dev.deolho.fundo.holding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.holding.SomaDasPartes.Entrada;
import br.dev.deolho.fundo.holding.SomaDasPartes.TipoEntrada;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.BigRange;
import org.junit.jupiter.api.Test;

/** Soma das partes com o quadro publicado (recurso versionado): aceite de 30/10 e recusa de datas diferentes. */
class SomaDasPartesTest {
    static String recurso(String nome) throws java.io.IOException {
        try (var in = SomaDasPartesTest.class.getResourceAsStream("/holding/itausa-2026-09-30/" + nome)) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    static final LocalDate OUT = LocalDate.of(2026, 10, 30);
    static final LocalDate SET = LocalDate.of(2026, 9, 30);
    static final Origem O = new Origem(null, null, null, null, "quadro", null, null, "https://x", "gerencial, RI");

    static List<Entrada> quadro() throws Exception {
        return SomaDasPartes.ler(recurso("soma-das-partes.csv"), (f, p, l) -> O);
    }

    static List<Entrada> de(LocalDate data, TipoEntrada... fora) throws Exception {
        return quadro().stream()
                .filter(e -> e.data().equals(data))
                .filter(e -> !List.of(fora).contains(e.tipo()))
                .toList();
    }

    static Entrada vm(LocalDate data) throws Exception {
        return SomaDasPartes.unica(de(data), TipoEntrada.VALOR_MERCADO_HOLDING);
    }

    @Test
    void aceiteDe30DeOutubro() throws Exception {
        var r = SomaDasPartes.calcular(de(OUT, TipoEntrada.VALOR_MERCADO_HOLDING), vm(OUT));
        assertThat(r.valorLiquido().valor()).isEqualByComparingTo("174734");
        assertThat(r.valorLiquido().estado()).isEqualTo(Valor.Estado.CALCULADO);
        assertThat(r.desconto().valor()).isEqualTo(new BigDecimal("20.15"));
        assertThat(r.valorLiquidoConfere()).isTrue();
        assertThat(r.descontoPublicado().valor().valor()).isEqualByComparingTo("-20.1");
        assertThat(r.diferencaDescontoPublicado().valor()).isEqualByComparingTo("0.05");
        assertThat(r.sensibilidade()).hasSize(7);
        assertThat(r.partes())
                .filteredOn(e -> e.tipo() == TipoEntrada.INVESTIDA)
                .allMatch(e -> e.participacao().temNumero());
    }

    @Test
    void trintaDeSetembro() throws Exception {
        var r = SomaDasPartes.calcular(de(SET, TipoEntrada.VALOR_MERCADO_HOLDING), vm(SET));
        assertThat(r.valorLiquido().valor()).isEqualByComparingTo("199225");
        assertThat(r.desconto().valor()).isEqualTo(new BigDecimal("17.87"));
        assertThat(r.datasBase()).containsExactly(SET);
        assertThat(r.partes())
                .filteredOn(e -> e.tipo() == TipoEntrada.INVESTIDA)
                .allMatch(e -> e.participacao().estado() == Valor.Estado.NAO_LOCALIZADO);
    }

    @Test
    void recusaValorDeMercadoDeOutraData() throws Exception {
        assertThatThrownBy(() -> SomaDasPartes.calcular(de(OUT, TipoEntrada.VALOR_MERCADO_HOLDING), vm(SET)))
                .isInstanceOf(SomaDasPartes.DatasDiferentes.class)
                .hasMessageContaining("2026-09-30")
                .hasMessageContaining("2026-10-30");
    }

    @Test
    void recusaLinhasDeQuadrosDiferentes() throws Exception {
        var misturado = new java.util.ArrayList<>(de(OUT, TipoEntrada.VALOR_MERCADO_HOLDING));
        misturado.set(0, de(SET).getFirst());
        assertThatThrownBy(() -> SomaDasPartes.calcular(misturado, vm(OUT)))
                .isInstanceOf(SomaDasPartes.DatasDiferentes.class);
    }

    @Test
    void valorLiquidoQueNaoConfere() throws Exception {
        var partes = new java.util.ArrayList<>(de(OUT, TipoEntrada.VALOR_MERCADO_HOLDING));
        var itau = partes.getFirst();
        partes.set(
                0,
                new Entrada(
                        itau.data(),
                        itau.ordem(),
                        itau.tipo(),
                        itau.investida(),
                        itau.rotulo(),
                        itau.metodo(),
                        itau.dataBase(),
                        itau.participacao(),
                        Valor.informado(new BigDecimal("160009"), Valor.MILHOES, O),
                        null));
        assertThat(SomaDasPartes.calcular(partes, vm(OUT)).valorLiquidoConfere())
                .isFalse();
        partes.set(
                0,
                new Entrada(
                        itau.data(),
                        itau.ordem(),
                        itau.tipo(),
                        itau.investida(),
                        itau.rotulo(),
                        itau.metodo(),
                        itau.dataBase(),
                        itau.participacao(),
                        Valor.informado(new BigDecimal("160005"), Valor.MILHOES, O),
                        null));
        assertThat(SomaDasPartes.calcular(partes, vm(OUT)).valorLiquidoConfere())
                .isTrue();
    }

    @Test
    void entradasInvalidas() throws Exception {
        assertThatThrownBy(() -> SomaDasPartes.calcular(List.of(), vm(OUT))).hasMessageContaining("sem linhas");
        var soPublicado = de(OUT).stream()
                .filter(e -> e.tipo() == TipoEntrada.VALOR_LIQUIDO_PUBLICADO)
                .toList();
        assertThatThrownBy(() -> SomaDasPartes.calcular(soPublicado, vm(OUT))).hasMessageContaining("sem investidas");
        var investida = de(OUT).getFirst();
        assertThatThrownBy(() -> SomaDasPartes.calcular(de(OUT), investida)).hasMessageContaining("não é da holding");
        assertThatThrownBy(() -> new Entrada(
                        OUT,
                        1,
                        TipoEntrada.AJUSTE,
                        "aegea",
                        "x",
                        "m",
                        null,
                        Valor.naoLocalizado("%", "m"),
                        Valor.informado(BigDecimal.ONE, "u", O),
                        null))
                .hasMessageContaining("investida");
        assertThatThrownBy(() -> SomaDasPartes.ler("x;y\n", (f, p, l) -> O)).hasMessageContaining("Cabeçalho");
        var semValor = new Entrada(
                OUT,
                1,
                TipoEntrada.INVESTIDA,
                "aegea",
                "x",
                "m",
                null,
                Valor.naoLocalizado("%", "m"),
                Valor.naoLocalizado(Valor.MILHOES, "sem valor"),
                null);
        assertThatThrownBy(() -> SomaDasPartes.calcular(List.of(semValor), vm(OUT)))
                .hasMessageContaining("ausente não vira zero");
        var duplo = new java.util.ArrayList<>(de(OUT));
        duplo.addAll(de(OUT).stream()
                .filter(e -> e.tipo() == TipoEntrada.VALOR_LIQUIDO_PUBLICADO)
                .toList());
        assertThatThrownBy(() -> SomaDasPartes.unica(duplo, TipoEntrada.VALOR_LIQUIDO_PUBLICADO))
                .hasMessageContaining("Mais de uma");
    }

    /** O efeito de −10% numa linha é sempre −10% do valor dela, e o desconto é 1 − VM/valor líquido. */
    @Property
    void sensibilidadeEDescontoCoerentes(
            @ForAll @BigRange(min = "1", max = "1000000") BigDecimal a,
            @ForAll @BigRange(min = "1", max = "1000000") BigDecimal b,
            @ForAll @BigRange(min = "1", max = "1000000") BigDecimal vm) {
        var ea = new Entrada(
                OUT,
                1,
                TipoEntrada.INVESTIDA,
                "aegea",
                "A",
                "m",
                OUT,
                Valor.naoLocalizado("%", "m"),
                Valor.informado(a, Valor.MILHOES, O),
                null);
        var eb = new Entrada(
                OUT,
                2,
                TipoEntrada.INVESTIDA,
                "nts",
                "B",
                "m",
                OUT,
                Valor.naoLocalizado("%", "m"),
                Valor.informado(b, Valor.MILHOES, O),
                null);
        var ev = new Entrada(
                OUT,
                3,
                TipoEntrada.VALOR_MERCADO_HOLDING,
                null,
                "VM",
                "m",
                OUT,
                Valor.naoSeAplica("%", "m", null),
                Valor.informado(vm, Valor.MILHOES, O),
                null);
        var r = SomaDasPartes.calcular(List.of(ea, eb), ev);
        assertThat(r.valorLiquidoConfere()).isFalse();
        var soma = a.add(b);
        assertThat(r.valorLiquido().valor()).isEqualByComparingTo(soma);
        var esperado = BigDecimal.ONE
                .subtract(vm.divide(soma, 12, java.math.RoundingMode.HALF_EVEN))
                .multiply(BigDecimal.valueOf(100));
        assertThat(r.desconto().valor().subtract(esperado).abs()).isLessThanOrEqualTo(new BigDecimal("0.005"));
        assertThat(r.sensibilidade()
                        .get(0)
                        .efeito()
                        .valor()
                        .add(a.divide(BigDecimal.TEN))
                        .abs())
                .isLessThanOrEqualTo(new BigDecimal("0.05"));
        assertThat(r.sensibilidade().get(0).efeito().valor().signum()).isLessThanOrEqualTo(0);
    }
}
