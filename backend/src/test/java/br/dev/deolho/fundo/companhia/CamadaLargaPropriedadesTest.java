package br.dev.deolho.fundo.companhia;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.StringLength;

class CamadaLargaPropriedadesTest {
    private static final LocalDate REF = LocalDate.of(2025, 12, 31);

    /** Embaralhar as linhas ou repetir uma conta com o mesmo valor não muda nenhum número nem o conteúdo. */
    @Property
    void ordemERepeticaoNaoMudamOsNumeros(@ForAll long semente, @ForAll @IntRange(min = 0, max = 7) int repetir) {
        var original = ExtratorCamadaLargaTest.empresa(Base.CONSOLIDADO);
        var antes = ExtratorCamadaLarga.extrair("1", REF, 1, original, List.of());
        var embaralhadas = new ArrayList<>(original);
        var r = original.get(repetir);
        embaralhadas.add(new LinhaDfp(
                r.arquivo(),
                1000 + repetir,
                r.demonstracao(),
                r.base(),
                r.cnpj(),
                r.dataReferencia(),
                r.versao(),
                r.codigoConta(),
                r.descricaoConta(),
                r.valor().setScale(10),
                r.escala(),
                r.contaFixa()));
        Collections.shuffle(embaralhadas, new Random(semente));
        var depois = ExtratorCamadaLarga.extrair("1", REF, 1, embaralhadas, List.of());
        assertThat(depois.conteudo()).isEqualTo(antes.conteudo());
        for (var i : Indicador.values()) {
            var a = (Numero.Informado) antes.numeros().get(i);
            var d = (Numero.Informado) depois.numeros().get(i);
            assertThat(d.origem()).isEqualTo(a.origem());
        }
    }

    /** No ITR, embaralhar as linhas não troca os períodos da DRE nem muda o conteúdo. */
    @Property
    void ordemDasLinhasNaoTrocaOsPeriodosDoItr(@ForAll long semente) {
        var original = ExtratorTrimestreTest.empresa(LocalDate.of(2025, 7, 1), LocalDate.of(2025, 1, 1));
        var antes = ExtratorTrimestre.extrair("1", LocalDate.of(2025, 9, 30), 1, original, List.of());
        var embaralhadas = new ArrayList<>(original);
        Collections.shuffle(embaralhadas, new Random(semente));
        var depois = ExtratorTrimestre.extrair("1", LocalDate.of(2025, 9, 30), 1, embaralhadas, List.of());
        assertThat(depois.conteudo()).isEqualTo(antes.conteudo());
        assertThat(depois.periodos()).isEqualTo(antes.periodos());
    }

    /** A mesma conta em MIL vale mil vezes a mesma conta em UNIDADE. */
    @Property
    void escalaMilEMilVezesUnidade(
            @ForAll @LongRange(min = -1_000_000_000_000L, max = 1_000_000_000_000L) long centavos) {
        var v = BigDecimal.valueOf(centavos, 2);
        assertThat(Escala.MIL.emReais(v))
                .isEqualByComparingTo(Escala.UNIDADE.emReais(v).multiply(BigDecimal.valueOf(1000)));
        assertThat(Escala.UNIDADE.emReais(v)).isEqualTo(v);
    }

    /** Dívida líquida + caixa = dívida bruta = circulante + não circulante, sem arredondar. */
    @Property
    void dividaLiquidaMaisCaixaEDividaBruta(
            @ForAll @LongRange(min = 0, max = 10_000_000_000_000L) long c,
            @ForAll @LongRange(min = 0, max = 10_000_000_000_000L) long nc,
            @ForAll @LongRange(min = 0, max = 10_000_000_000_000L) long caixa) {
        var circ = BigDecimal.valueOf(c, 4);
        var naoCirc = BigDecimal.valueOf(nc, 4);
        var cx = BigDecimal.valueOf(caixa, 4);
        var bruta = Calculos.dividaBruta(Plano.EMPRESAS, circ, naoCirc).valor();
        var liquida = Calculos.dividaLiquida(Plano.EMPRESAS, circ, naoCirc, cx).valor();
        assertThat(bruta).isEqualByComparingTo(circ.add(naoCirc));
        assertThat(liquida.add(cx)).isEqualByComparingTo(bruta);
    }

    /** Todo CNPJ válido sobrevive à perda dos zeros à esquerda; trocar um verificador o invalida. */
    @Property
    void cnpjValidoSobreviveAoZeroPerdido(
            @ForAll @StringLength(12) @net.jqwik.api.constraints.NumericChars String base) {
        var cnpj = base + Cnpj.verificadores(base);
        if (cnpj.chars().distinct().count() == 1) return;
        assertThat(Cnpj.normalizar(cnpj)).isEqualTo(cnpj);
        assertThat(Cnpj.normalizar(cnpj.replaceFirst("^0+", ""))).isEqualTo(cnpj);
        var trocado = cnpj.substring(0, 13) + (char) ('0' + (cnpj.charAt(13) - '0' + 1) % 10);
        assertThat(Cnpj.normalizar(trocado)).isNull();
    }
}
