package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.CotaDeFundo;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.TituloPublico;
import br.dev.deolho.fundo.carteira.conciliacao.HistoricoDePares.Registro;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.*;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * As regras do histórico de pares, uma a uma, sem passar pelo motor: o que entra em {@link HistoricoDePares#com}, qual
 * trimestre conta em {@code avaliar} e {@code noTrimestreAnterior}, e quando a resposta é CONFIRMA, CONTRARIA ou
 * SEM_HISTORICO. Os resultados são montados à mão, só com o que o histórico lê (competência, devedor das linhas e
 * posição).
 */
class HistoricoDeParesTest {
    private static final YearMonth DEZ = YearMonth.of(2025, 12);
    private static final YearMonth MAR = YearMonth.of(2026, 3);
    private static final YearMonth JUN = YearMonth.of(2026, 6);
    private static final YearMonth SET = YearMonth.of(2026, 9);
    private static final Retangulo ORIGEM = new Retangulo(1, 0, 0, 1, 1);

    private static final CotaDeFundo X = cota(1, "11111111000111");
    private static final CotaDeFundo Y = cota(2, "22222222000122");

    private static CotaDeFundo cota(int ordem, String cnpj) {
        return new CotaDeFundo(ordem, "LISTA_ATIV/COTAS[" + ordem + "]", cnpj, BigDecimal.TEN, null);
    }

    private static IdentificadorEstavel id(PosicaoCda p) {
        return IdentificadorEstavel.de(p).orElseThrow();
    }

    private static Linha linha(String devedor) {
        return new Linha(1, Optional.of(devedor), "Setor", "UF", "Garantia", Optional.of("FIAGRO"), "FIAGRO", "CDI+",
                BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ONE, ORIGEM);
    }

    /** Um par para o histórico: as linhas (pelo devedor de cada uma) e a posição. */
    private static Par par(PosicaoCda posicao, String... devedores) {
        return new Par(Etapa.COTA_VALOR_RELATIVO, List.of(devedores).stream().map(HistoricoDeParesTest::linha).toList(),
                posicao, null, 1, ConcordanciaHistorico.SEM_HISTORICO, Confianca.ALTA);
    }

    private static ResultadoConciliacao resultado(YearMonth competencia, Par... pares) {
        return new ResultadoConciliacao(competencia, Tolerancias.CALIBRADAS, List.of(pares), List.of(), List.of(),
                List.of(), List.of());
    }

    private static HistoricoDePares historico(ResultadoConciliacao... resultados) {
        var h = HistoricoDePares.vazio();
        for (var r : resultados) h = h.com(r);
        return h;
    }

    // ------------------------------------------------------------------ com

    @Test
    void cadaDevedorDistintoDoParViraUmRegistro() {
        var h = historico(resultado(JUN, par(X, "Biotrop", "Biotrop", "Portal Agro"), par(Y, "Ponto Rural")));
        assertThat(h.registros()).containsExactly(
                new Registro(JUN, "Biotrop", id(X), "LISTA_ATIV/COTAS[1]"),
                new Registro(JUN, "Portal Agro", id(X), "LISTA_ATIV/COTAS[1]"),
                new Registro(JUN, "Ponto Rural", id(Y), "LISTA_ATIV/COTAS[2]"));
        assertThat(h.estaVazio()).isFalse();
        assertThat(h.ultimaCompetencia()).contains(JUN);
    }

    @Test
    void posicaoSemIdentificadorEstavelNaoEntra() {
        var titulo = new TituloPublico(3, "LISTA_ATIV/TIT_PUB[3]", "760199", LocalDate.of(2027, 5, 15), BigDecimal.TEN, null);
        var h = historico(resultado(JUN, par(titulo, "Tesouro"), par(X, "Biotrop")));
        assertThat(h.registros()).extracting(Registro::devedor).containsExactly("Biotrop");
    }

    @Test
    void comNaoAlteraOHistoricoOriginal() {
        var vazio = HistoricoDePares.vazio();
        var jun = vazio.com(resultado(JUN, par(X, "Biotrop")));
        assertThat(vazio.estaVazio()).isTrue();
        assertThat(vazio.registros()).isEmpty();
        assertThat(vazio.ultimaCompetencia()).isEmpty();
        var set = jun.com(resultado(SET, par(Y, "Biotrop")));
        assertThat(jun.registros()).hasSize(1);
        assertThat(set.registros()).extracting(Registro::competencia).containsExactly(JUN, SET);
        assertThat(set.ultimaCompetencia()).contains(SET);
    }

    @Test
    void trimestreIgualAoUltimoEhRecusado() {
        var h = historico(resultado(JUN, par(X, "Biotrop")));
        assertThatThrownBy(() -> h.com(resultado(JUN, par(Y, "Ponto Rural"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("o histórico vai até 2026-06; 2026-06 precisa ser posterior (os trimestres entram em ordem)");
    }

    @Test
    void resultadoSemParesNaoMarcaTrimestre() {
        // sem registro, não há trimestre no histórico: um trimestre anterior ainda pode entrar depois
        var h = historico(resultado(SET));
        assertThat(h.estaVazio()).isTrue();
        assertThat(h.ultimaCompetencia()).isEmpty();
        assertThat(h.com(resultado(JUN, par(X, "Biotrop"))).ultimaCompetencia()).contains(JUN);
    }

    // ------------------------------------------------------------------ avaliar

    @Test
    void historicoVazioNaoDizNada() {
        var a = HistoricoDePares.vazio().avaliar(SET, "Biotrop", Optional.of(id(X)));
        assertThat(a.concordancia()).isEqualTo(ConcordanciaHistorico.SEM_HISTORICO);
        assertThat(a.registros()).isEmpty();
        assertThat(a.pontos()).isZero();
    }

    @Test
    void posicaoSemIdentificadorNaoTemHistorico() {
        var h = historico(resultado(JUN, par(X, "Biotrop")));
        assertThat(h.avaliar(SET, "Biotrop", Optional.empty()).concordancia())
                .isEqualTo(ConcordanciaHistorico.SEM_HISTORICO);
    }

    @Test
    void confirmaQuandoODevedorEstavaNaMesmaPosicao() {
        var h = historico(resultado(JUN, par(X, "Fiagro Biotrop"), par(Y, "Ponto Rural")));
        var a = h.avaliar(SET, "FIAGRO  biotrop", Optional.of(id(X)));
        assertThat(a.concordancia()).isEqualTo(ConcordanciaHistorico.CONFIRMA);
        assertThat(a.registros()).extracting(Registro::devedor).containsExactly("Fiagro Biotrop");
        assertThat(a.pontos()).isEqualTo(1);
    }

    @Test
    void contrariaQuandoAPosicaoEstavaComOutroDevedor() {
        var h = historico(resultado(JUN, par(X, "Fiagro Biotrop"), par(Y, "Ponto Rural")));
        var a = h.avaliar(SET, "Ponto Rural", Optional.of(id(X)));
        assertThat(a.concordancia()).isEqualTo(ConcordanciaHistorico.CONTRARIA);
        assertThat(a.registros()).extracting(Registro::devedor).containsExactly("Fiagro Biotrop");
        assertThat(a.pontos()).isEqualTo(-1);
    }

    @Test
    void devedorEmPosicaoNovaNaoEhContrariado() {
        // o devedor estava em Y; X é nova no histórico: a carteira mudou, não é indício de par errado
        var h = historico(resultado(JUN, par(Y, "Minerva")));
        var a = h.avaliar(SET, "Minerva", Optional.of(id(X)));
        assertThat(a.concordancia()).isEqualTo(ConcordanciaHistorico.SEM_HISTORICO);
        assertThat(a.registros()).isEmpty();
    }

    @Test
    void valeOTrimestreMaisRecenteDoDevedor() {
        // em mar o devedor estava em X; em jun, em Y. Só jun conta para confirmar
        var h = historico(resultado(MAR, par(X, "Biotrop")), resultado(JUN, par(Y, "Biotrop")));
        assertThat(h.avaliar(SET, "Biotrop", Optional.of(id(Y))).registros())
                .extracting(Registro::competencia).containsExactly(JUN);
        assertThat(h.avaliar(SET, "Biotrop", Optional.of(id(X))).concordancia())
                .isEqualTo(ConcordanciaHistorico.SEM_HISTORICO);
    }

    @Test
    void valeOTrimestreMaisRecenteDaPosicao() {
        // X estava com Verde em mar e com Biotrop em jun; em jun, Verde passou para Y. Para Verde em X, vale jun: contraria
        var h = historico(resultado(MAR, par(X, "Verde")), resultado(JUN, par(X, "Biotrop"), par(Y, "Verde")));
        var a = h.avaliar(SET, "Verde", Optional.of(id(X)));
        assertThat(a.concordancia()).isEqualTo(ConcordanciaHistorico.CONTRARIA);
        assertThat(a.registros()).extracting(Registro::competencia, Registro::devedor)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(JUN, "Biotrop"));
        assertThat(h.avaliar(SET, "Biotrop", Optional.of(id(X))).concordancia())
                .isEqualTo(ConcordanciaHistorico.CONFIRMA);
    }

    @Test
    void devedorAusenteNoUltimoTrimestreAindaConfirmaPeloTrimestreEmQueApareceu() {
        // a regra 1 olha o trimestre mais recente do devedor, não o do histórico: Portal Agro em X em mar confirma,
        // mesmo com X ligada a Biotrop em jun
        var h = historico(resultado(MAR, par(X, "Portal Agro")), resultado(JUN, par(X, "Biotrop")));
        var a = h.avaliar(SET, "Portal Agro", Optional.of(id(X)));
        assertThat(a.concordancia()).isEqualTo(ConcordanciaHistorico.CONFIRMA);
        assertThat(a.registros()).extracting(Registro::competencia).containsExactly(MAR);
    }

    @Test
    void posicaoDivididaComODevedorNaoContraria() {
        // jun: X com Biotrop e Portal Agro somados; set: Biotrop já aparece em Y. X ainda tem Biotrop: não contraria
        var h = historico(resultado(JUN, par(X, "Biotrop", "Portal Agro")), resultado(SET, par(Y, "Biotrop")));
        var a = h.avaliar(YearMonth.of(2026, 12), "Biotrop", Optional.of(id(X)));
        assertThat(a.concordancia()).isEqualTo(ConcordanciaHistorico.SEM_HISTORICO);
    }

    @Test
    void soContaOQueEhAnteriorAoTrimestreAvaliado() {
        var h = historico(resultado(MAR, par(Y, "Biotrop")), resultado(JUN, par(X, "Biotrop")));
        // em jun, só mar é anterior: Biotrop estava em Y, e X não aparece antes de jun
        assertThat(h.avaliar(JUN, "Biotrop", Optional.of(id(X))).concordancia())
                .isEqualTo(ConcordanciaHistorico.SEM_HISTORICO);
        assertThat(h.avaliar(JUN, "Biotrop", Optional.of(id(Y))).concordancia())
                .isEqualTo(ConcordanciaHistorico.CONFIRMA);
        assertThat(h.avaliar(JUN, "Ponto Rural", Optional.of(id(X))).concordancia())
                .isEqualTo(ConcordanciaHistorico.SEM_HISTORICO);
        assertThat(h.avaliar(MAR, "Biotrop", Optional.of(id(Y))).concordancia())
                .isEqualTo(ConcordanciaHistorico.SEM_HISTORICO);
    }

    // ------------------------------------------------------------------ noTrimestreAnterior

    @Test
    void noTrimestreAnteriorDevolveOsDevedoresDaPosicaoNoUltimoTrimestreAntes() {
        var h = historico(resultado(DEZ, par(X, "Portal Agro")), resultado(MAR, par(X, "Biotrop", "Verde")),
                resultado(JUN, par(Y, "Biotrop")));
        // para set, o anterior é jun, em que X não aparece: não volta a mar
        assertThat(h.noTrimestreAnterior(SET, id(X))).isEmpty();
        assertThat(h.noTrimestreAnterior(SET, id(Y))).extracting(Registro::devedor).containsExactly("Biotrop");
        // para jun, o anterior é mar
        assertThat(h.noTrimestreAnterior(JUN, id(X))).extracting(Registro::devedor).containsExactly("Biotrop", "Verde");
        // para mar, o anterior é dez; para dez, não há anterior
        assertThat(h.noTrimestreAnterior(MAR, id(X))).extracting(Registro::devedor).containsExactly("Portal Agro");
        assertThat(h.noTrimestreAnterior(DEZ, id(X))).isEmpty();
        assertThat(HistoricoDePares.vazio().noTrimestreAnterior(SET, id(X))).isEmpty();
    }

    // ------------------------------------------------------------------ valor

    @Test
    void igualdadePeloConteudo() {
        var a = historico(resultado(JUN, par(X, "Biotrop")), resultado(SET, par(Y, "Biotrop")));
        var b = historico(resultado(JUN, par(X, "Biotrop")), resultado(SET, par(Y, "Biotrop")));
        var outro = historico(resultado(JUN, par(Y, "Biotrop")));
        assertThat(a).isEqualTo(b).hasSameHashCodeAs(b).isNotEqualTo(outro).isNotEqualTo("HistoricoDePares");
        assertThat(a.hashCode()).isEqualTo(a.registros().hashCode());
        assertThat(a).hasToString("HistoricoDePares[2026-06, 2026-09]");
        assertThat(HistoricoDePares.vazio()).isEqualTo(historico(resultado(SET)));
    }
}
