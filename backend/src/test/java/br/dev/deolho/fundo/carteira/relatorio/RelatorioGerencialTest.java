package br.dev.deolho.fundo.carteira.relatorio;

import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** As regras de {@link RelatorioGerencial#verificar} nas fronteiras, sem passar pelo PDF. */
class RelatorioGerencialTest {
    private static final Retangulo ORIGEM = new Retangulo(1, 0, 0, 1, 1);

    private static RelatorioGerencial.Linha linha(int ordem, String valor, String pct) {
        return new RelatorioGerencial.Linha(
                ordem,
                Optional.of("Devedor " + ordem),
                "Setor",
                "UF",
                "Clean",
                Optional.of("CRA"),
                "CRA",
                "CDI+",
                new BigDecimal("2.00"),
                new BigDecimal(valor),
                new BigDecimal(pct),
                ORIGEM);
    }

    private static RelatorioGerencial relatorio(
            String total, List<String> incompletas, RelatorioGerencial.Linha... linhas) {
        return new RelatorioGerencial("teste", Arrays.asList(linhas), new BigDecimal(total), ORIGEM, incompletas);
    }

    private static Verificacao regra(List<Verificacao> v, String nome) {
        return v.stream().filter(x -> x.regra().equals(nome)).findFirst().orElseThrow();
    }

    @Test
    void linhasCompletasDizQueTodasTemValorEPercentual() {
        var v = relatorio("10.0", List.of(), linha(1, "10.0", "100.0")).verificar(Optional.empty());
        assertThat(regra(v, "linhas-completas").detalhe()).isEqualTo("todas com R$ e %PL");

        var comFalta = relatorio("10.0", List.of("p.1: A 1,0", "p.2: B 2,0"), linha(1, "10.0", "100.0"))
                .verificar(Optional.empty());
        assertThat(regra(comFalta, "linhas-completas").bloqueia()).isTrue();
        assertThat(regra(comFalta, "linhas-completas").detalhe()).isEqualTo("p.1: A 1,0 | p.2: B 2,0");
    }

    @Test
    void somaNoLimiteExatoDoArredondamentoEhAprovada() {
        // duas linhas: limite de 0,05 × (2 + 1) = 0,15
        var noLimite = relatorio("29.85", List.of(), linha(1, "10.0", "33.5"), linha(2, "20.0", "67.0"));
        assertThat(regra(noLimite.verificar(Optional.empty()), "soma-contra-total")
                        .aprovada())
                .isTrue();
        var alem = relatorio("29.84", List.of(), linha(1, "10.0", "33.5"), linha(2, "20.0", "67.0"));
        assertThat(regra(alem.verificar(Optional.empty()), "soma-contra-total").bloqueia())
                .isTrue();
    }

    @Test
    void tabelaEmReaisNaoPassaPorMilhoes() {
        // relatório de jun/2025 (id 943896): soma e total batem, mas na unidade errada
        var emReais = relatorio("47764218", List.of(), linha(1, "24911097", "52.2"), linha(2, "22853121", "47.8"));
        var escala = regra(emReais.verificar(Optional.empty()), "escala-em-milhoes");
        assertThat(escala.bloqueia()).isTrue();
        assertThat(escala.detalhe()).contains("em reais");
        assertThat(regra(emReais.verificar(Optional.empty()), "soma-contra-total")
                        .aprovada())
                .isTrue();

        var noTeto = relatorio("999999.9", List.of(), linha(1, "999999.9", "100.0"));
        assertThat(regra(noTeto.verificar(Optional.empty()), "escala-em-milhoes")
                        .aprovada())
                .isTrue();
        var linhaEmReais = relatorio("10.0", List.of(), linha(1, "1000000", "100.0"));
        assertThat(regra(linhaEmReais.verificar(Optional.empty()), "escala-em-milhoes")
                        .bloqueia())
                .isTrue();
    }

    @Test
    void totalContraPlDaCdaAteMeioDecimo() {
        var rel = relatorio("100.0", List.of(), linha(1, "100.0", "100.0"));
        assertThat(regra(rel.verificar(Optional.of(new BigDecimal("100050000.00"))), "total-contra-pl-da-cda")
                        .aprovada())
                .isTrue();
        var longe = regra(rel.verificar(Optional.of(new BigDecimal("100060000.00"))), "total-contra-pl-da-cda");
        assertThat(longe.aprovada()).isFalse();
        assertThat(longe.bloqueia()).isFalse();
        assertThat(rel.verificar(Optional.empty())).noneMatch(x -> x.regra().equals("total-contra-pl-da-cda"));
    }

    @Test
    void totalZeroNaoConferePercentuais() {
        var rel = relatorio("0.0", List.of(), linha(1, "0.0", "0.0"));
        assertThatCode(() -> rel.verificar(Optional.empty())).doesNotThrowAnyException();
        assertThat(rel.verificar(Optional.empty())).noneMatch(x -> x.regra().equals("percentual-coerente"));
    }

    @Test
    void percentualNoLimiteDaToleranciaNaoEhDivergencia() {
        // 10,6 ÷ 100 = 10,60%; impresso 10,66%: diferença de exatamente 0,06 ponto
        var rel = relatorio("100.0", List.of(), linha(1, "10.6", "10.66"), linha(2, "89.4", "89.4"));
        assertThat(rel.verificar(Optional.empty())).noneMatch(x -> x.regra().equals("percentual-coerente"));
    }

    @Test
    void retangulosDePaginasDiferentesNaoSeUnem() {
        var a = new Retangulo(1, 0, 0, 1, 1);
        var b = new Retangulo(2, 0, 0, 1, 1);
        assertThatThrownBy(() -> a.unir(b)).isInstanceOf(IllegalArgumentException.class);
        assertThat(a.unir(new Retangulo(1, 2, -1, 3, 0.5f))).isEqualTo(new Retangulo(1, 0, -1, 3, 1));
    }
}
