package br.dev.deolho.fundo.carteira.rastreabilidade;

import static br.dev.deolho.fundo.carteira.rastreabilidade.FundoComparado.*;
import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;
import net.jqwik.api.*;
import org.junit.jupiter.api.Test;

class ComparacaoTest {
    private static final YearMonth DEZ = YearMonth.of(2025, 12),
            MAR = YearMonth.of(2026, 3),
            JUN = YearMonth.of(2026, 6);

    private static Rastreabilidade medida(YearMonth mes, String conciliado) {
        var v = new BigDecimal(conciliado);
        return new Rastreabilidade(
                mes,
                Rastreabilidade.Situacao.MEDIDA,
                Optional.of(new BigDecimal("100")),
                v,
                v,
                BigDecimal.ZERO,
                1,
                1,
                "");
    }

    @Test
    void competenciaSoEhComparavelComNumeroDeTodos() {
        var c = Comparacao.de(
                TODOS,
                Map.of(
                        "RURA11", List.of(medida(MAR, "80"), medida(DEZ, "86")),
                        "KNCA11",
                                List.of(
                                        medida(DEZ, "96"),
                                        Rastreabilidade.semTabelaPorDevedor(MAR, BigDecimal.TEN, "sem tabela")),
                        "XPAG11",
                                List.of(
                                        medida(DEZ, "79"),
                                        Rastreabilidade.recusada(MAR, BigDecimal.TEN, "soma não fecha"),
                                        medida(JUN, "77"))));

        assertThat(c.metodo()).isEqualTo(Comparacao.METODO).contains("mesma CDA");
        assertThat(c.fundos()).containsExactly(RURA11, KNCA11, XPAG11);
        assertThat(c.competencias())
                .extracting(Comparacao.Competencia::competencia)
                .containsExactly(DEZ, MAR, JUN);
        var dez = c.competencias().get(0);
        assertThat(dez.comparavel()).isTrue();
        assertThat(dez.faltas()).isEmpty();
        assertThat(dez.celulas())
                .extracting(
                        cel -> cel.fundo().ticker(),
                        cel -> cel.medida().percentualDoPl().orElseThrow())
                .containsExactly(
                        tuple("RURA11", new BigDecimal("86.00")),
                        tuple("KNCA11", new BigDecimal("96.00")),
                        tuple("XPAG11", new BigDecimal("79.00")));
        var mar = c.competencias().get(1);
        assertThat(mar.comparavel()).isFalse();
        assertThat(mar.faltas()).containsExactly("XPAG11: soma não fecha");
        var jun = c.competencias().get(2);
        assertThat(jun.faltas())
                .containsExactly(
                        "RURA11: sem CDA e Relatório Gerencial desta competência",
                        "KNCA11: sem CDA e Relatório Gerencial desta competência");
        assertThat(jun.celulas().getFirst().medida().situacao()).isEqualTo(Rastreabilidade.Situacao.DOCUMENTO_AUSENTE);
        assertThat(c.comparaveis())
                .extracting(Comparacao.Competencia::competencia)
                .containsExactly(DEZ);
    }

    @Test
    void fundoSemNenhumRegistroApareceComoFalta() {
        var c = Comparacao.de(List.of(RURA11, KNCA11), Map.of("RURA11", List.of(medida(DEZ, "86"))));
        assertThat(c.competencias()).singleElement().satisfies(comp -> {
            assertThat(comp.comparavel()).isFalse();
            assertThat(comp.faltas()).singleElement().asString().startsWith("KNCA11:");
        });
    }

    @Test
    void semMedidasNaoHaCompetencia() {
        assertThat(Comparacao.de(TODOS, Map.of()).competencias()).isEmpty();
    }

    @Test
    void duasMedidasDoMesmoFundoNoMesmoMesSaoRecusadas() {
        assertThatThrownBy(() -> Comparacao.de(TODOS, Map.of("RURA11", List.of(medida(DEZ, "1"), medida(DEZ, "2")))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("RURA11 com duas medidas em 2025-12");
    }

    @Test
    void listasDaComparacaoSaoImutaveis() {
        var c = Comparacao.de(TODOS, Map.of("RURA11", List.of(medida(DEZ, "86"))));
        assertThatThrownBy(() -> c.competencias().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> c.competencias().getFirst().celulas().clear())
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> c.competencias().getFirst().faltas().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void fundosDoComparadorSaoOsDaRegraComUmPerfilCada() {
        assertThat(TODOS).extracting(FundoComparado::ticker).containsExactly("RURA11", "KNCA11", "XPAG11");
        assertThat(TODOS)
                .extracting(FundoComparado::perfil)
                .containsExactly(
                        PerfilTabela.ITAU_ASSET_RURAL, PerfilTabela.KINEA_CREDITO_AGRO, PerfilTabela.XP_CREDITO_AGRO);
        assertThat(TODOS).extracting(FundoComparado::cnpj).doesNotHaveDuplicates();
        assertThatThrownBy(() -> new FundoComparado("X", "41.745.701/0001-37", "x", "x", PerfilTabela.ITAU_ASSET_RURAL))
                .hasMessageContaining("CNPJ fora do padrão");
    }

    // ------------------------------------------------------------------ propriedades

    /** A ordem em que as medidas chegam não muda nada; uma competência é comparável se e só se todos têm número. */
    @Property(tries = 200)
    void ordemDasMedidasNaoImportaEComparavelEhTodosComNumero(
            @ForAll("medidas") Map<String, List<Rastreabilidade>> medidas, @ForAll Random aleatorio) {
        var embaralhadas = new HashMap<String, List<Rastreabilidade>>();
        medidas.forEach((k, v) -> {
            var copia = new ArrayList<>(v);
            Collections.shuffle(copia, aleatorio);
            embaralhadas.put(k, copia);
        });
        var a = Comparacao.de(TODOS, medidas);
        var b = Comparacao.de(TODOS, embaralhadas);
        assertThat(b).isEqualTo(a);
        for (var comp : a.competencias()) {
            assertThat(comp.celulas())
                    .extracting(cel -> cel.fundo().ticker())
                    .containsExactly("RURA11", "KNCA11", "XPAG11");
            assertThat(comp.celulas())
                    .allSatisfy(cel -> assertThat(cel.medida().competencia()).isEqualTo(comp.competencia()));
            boolean todos = comp.celulas().stream().allMatch(cel -> cel.medida().comparavel());
            assertThat(comp.comparavel()).isEqualTo(todos);
            assertThat(comp.faltas()).hasSize((int) comp.celulas().stream()
                    .filter(cel -> !cel.medida().comparavel())
                    .count());
        }
        assertThat(a.competencias())
                .extracting(Comparacao.Competencia::competencia)
                .isSorted();
    }

    @Provide
    Arbitrary<Map<String, List<Rastreabilidade>>> medidas() {
        var meses = Arbitraries.integers().between(0, 7).map(i -> YearMonth.of(2025, 3)
                .plusMonths(3L * i));
        Arbitrary<Rastreabilidade> uma = Combinators.combine(
                        meses,
                        Arbitraries.integers().between(0, 3),
                        Arbitraries.integers().between(0, 100))
                .as((mes, tipo, v) -> switch (tipo) {
                    case 0 -> medida(mes, String.valueOf(v));
                    case 1 -> Rastreabilidade.semTabelaPorDevedor(mes, BigDecimal.TEN, "sem tabela");
                    case 2 -> Rastreabilidade.recusada(mes, BigDecimal.TEN, "recusada");
                    default -> Rastreabilidade.ausente(mes, Optional.empty(), "ausente");
                });
        Arbitrary<List<Rastreabilidade>> doFundo = uma.list().ofMaxSize(8).uniqueElements(Rastreabilidade::competencia);
        return Combinators.combine(doFundo, doFundo, doFundo)
                .as((r, k, x) -> Map.of("RURA11", r, "KNCA11", k, "XPAG11", x));
    }
}
