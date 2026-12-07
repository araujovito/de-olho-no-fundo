package br.dev.deolho.fundo.carteira.conciliacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.*;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

/** O histórico de pares como evidência: desempata o que o valor não decide, e só isso. */
class LigacaoEntreTrimestresTest {
    private static final YearMonth JUN = YearMonth.of(2026, 6);
    private static final YearMonth SET = YearMonth.of(2026, 9);
    private static final String BIOTROP = "52908543000105";
    private static final String PONTO_RURAL = "57131490000182";

    /** jun/2026 com os números reais: os valores separam as duas cotas, e o par sai sem dúvida. */
    private static ResultadoConciliacao junho() {
        return new Cenario()
                .em(JUN)
                .cota(BIOTROP, "16517070.33")
                .cota(PONTO_RURAL, "15170420.19")
                .linha("Fiagro Biotrop", "FIAGRO", "3.00", "16.8")
                .linha("FIAGRO Ponto Rural", "FIAGRO", "3.00", "15.2")
                .conciliar();
    }

    /** set/2026: R$ 15,67 e 15,70 mi para linhas de 15,8 e 15,7; as duas atribuições têm praticamente o mesmo erro. */
    private static Cenario setembro() {
        return new Cenario()
                .cota(BIOTROP, "15670000")
                .cota(PONTO_RURAL, "15700000")
                .linha("FIAGRO Ponto Rural", "FIAGRO", "3.00", "15.8")
                .linha("Fiagro Biotrop", "FIAGRO", "3.00", "15.7");
    }

    private static String cnpjDe(Par p) {
        return ((PosicaoCda.CotaDeFundo) p.posicao()).cnpjFundo();
    }

    private static String devedor(Par p) {
        return p.linhas().getFirst().devedor().orElseThrow();
    }

    @Test
    void semHistoricoOEmpateSaiPeloMenorErroEInverteOPar() {
        var r = setembro().conciliar();
        assertThat(r.pares()).allSatisfy(p -> assertThat(p.historico()).isEqualTo(ConcordanciaHistorico.SEM_HISTORICO));
        assertThat(r.pares())
                .filteredOn(p -> devedor(p).equals("Fiagro Biotrop"))
                .singleElement()
                .satisfies(p -> assertThat(cnpjDe(p)).isEqualTo(PONTO_RURAL));
    }

    @Test
    void oHistoricoDesempataBiotropEPontoRural() {
        var historico = HistoricoDePares.vazio().com(junho());
        var semHistorico = setembro().conciliar();
        var r = setembro().conciliar(historico);

        assertThat(r.pares())
                .filteredOn(p -> devedor(p).equals("Fiagro Biotrop"))
                .singleElement()
                .satisfies(p -> assertThat(cnpjDe(p)).isEqualTo(BIOTROP));
        assertThat(r.pares())
                .filteredOn(p -> devedor(p).equals("FIAGRO Ponto Rural"))
                .singleElement()
                .satisfies(p -> assertThat(cnpjDe(p)).isEqualTo(PONTO_RURAL));
        assertThat(r.pares()).allSatisfy(p -> {
            assertThat(p.historico()).isEqualTo(ConcordanciaHistorico.CONFIRMA);
            assertThat(p.candidatos()).isEqualTo(2);
            assertThat(p.confianca()).isEqualTo(Confianca.ALTA); // média pela contagem, confirmada pelo histórico
        });
        assertThat(r.valorConciliadoMilhoes()).isEqualByComparingTo(semHistorico.valorConciliadoMilhoes());

        assertThat(r.divergencias())
                .filteredOn(d -> d.tipo() == TipoDivergencia.PAR_MUDOU_POR_DESEMPATE_HISTORICO)
                .hasSize(2)
                .first()
                .satisfies(
                        d -> assertThat(d.redacao())
                                .isEqualTo(
                                        "o relatório informa FIAGRO Ponto Rural (linha 1), R$ 15,8 mi; pelo menor erro ficaria com "
                                                + "LISTA_ATIV/COTAS[1] (R$ 15,67 mi) e Fiagro Biotrop (linha 2) com LISTA_ATIV/COTAS[2]; "
                                                + "a CDA informa LISTA_ATIV/COTAS[2] (cotas do fundo CNPJ 57131490000182), R$ 15,70 mi; "
                                                + "no histórico, LISTA_ATIV/COTAS[2] (cotas do fundo CNPJ 57131490000182) estava ligada a "
                                                + "FIAGRO Ponto Rural em 2026-06 (LISTA_ATIV/COTAS[2]). Trocar os dois pares muda o erro "
                                                + "normalizado total de 0.1266 para 0.1268, dentro do arredondamento do relatório (0.0487)"));
        assertThat(r.divergencias()).noneMatch(d -> d.tipo() == TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES);
    }

    @Test
    void oHistoricoNaoTrocaUmParQueOValorDecide() {
        // o histórico diz Biotrop ↔ 52908543, mas agora o valor separa as duas cotas com folga
        var historico = HistoricoDePares.vazio().com(junho());
        var r = new Cenario()
                .cota(BIOTROP, "15010000")
                .cota(PONTO_RURAL, "15690000")
                .linha("FIAGRO Ponto Rural", "FIAGRO", "3.00", "15.0")
                .linha("Fiagro Biotrop", "FIAGRO", "3.00", "15.7")
                .conciliar(historico);

        assertThat(r.pares())
                .filteredOn(p -> devedor(p).equals("Fiagro Biotrop"))
                .singleElement()
                .satisfies(p -> {
                    assertThat(cnpjDe(p)).isEqualTo(PONTO_RURAL);
                    assertThat(p.historico()).isEqualTo(ConcordanciaHistorico.CONTRARIA);
                    assertThat(p.confianca()).isEqualTo(Confianca.BAIXA);
                });
        assertThat(r.divergencias()).noneMatch(d -> d.tipo() == TipoDivergencia.PAR_MUDOU_POR_DESEMPATE_HISTORICO);
        assertThat(r.divergencias())
                .filteredOn(d -> d.tipo() == TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES)
                .hasSize(2)
                .anySatisfy(d -> assertThat(d.redacao())
                        .isEqualTo(
                                "em jun/2026 o relatório chama de FIAGRO Ponto Rural (linha 2, p. 1); em set/2026, de "
                                        + "Fiagro Biotrop (linha 2, p. 1); a CDA informa a mesma posição nos dois trimestres: "
                                        + "cotas do fundo CNPJ 57131490000182 (jun/2026: LISTA_ATIV/COTAS[2]; set/2026: "
                                        + "LISTA_ATIV/COTAS[2])"));
    }

    @Test
    void nomeTrocadoEntreTrimestresComValorUnico() {
        var antes = new Cenario()
                .em(JUN)
                .cota(BIOTROP, "16517070.33")
                .linha("Fiagro Biotrop", "FIAGRO", "3.00", "16.8")
                .conciliar();
        var r = new Cenario()
                .cota(BIOTROP, "15670000")
                .linha("Fiagro Verde", "FIAGRO", "3.00", "15.7")
                .conciliar(HistoricoDePares.vazio().com(antes));
        assertThat(r.pares()).singleElement().satisfies(p -> {
            assertThat(p.candidatos()).isEqualTo(1);
            assertThat(p.historico()).isEqualTo(ConcordanciaHistorico.CONTRARIA);
            assertThat(p.confianca()).isEqualTo(Confianca.BAIXA);
        });
        assertThat(r.divergencias())
                .extracting(Divergencia::tipo)
                .containsOnlyOnce(TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES);
    }

    @Test
    void creditoTemIdentificadorEstavelSemOSpread() {
        // Copagri: mesma chave (emissor, vencimento, 100% do indexador), spread 6,5 em jun e 13 em set. O histórico
        // acha a posição (não é SEM_HISTORICO), mas a taxa mudou além da tolerância: não confirma a continuidade
        // (ContinuidadeDoCreditoTest tem o caso com os números reais)
        var jun = new Cenario()
                .em(JUN)
                .cra("6.5", "10000000")
                .linha("Copagri", "CRA", "5.50", "10.0")
                .conciliar();
        var set = new Cenario()
                .cra("13", "10000000")
                .linha("Copagri", "CRA", "5.50", "10.0")
                .conciliar(HistoricoDePares.vazio().com(jun));
        assertThat(set.pares()).singleElement().satisfies(p -> {
            assertThat(p.historico()).isEqualTo(ConcordanciaHistorico.ATRIBUTOS_MUDARAM);
            assertThat(p.motivoHistorico().orElseThrow()).contains("spread 6,5 → 13");
        });
        assertThat(set.divergencias())
                .extracting(Divergencia::tipo)
                .doesNotContain(TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES);
    }

    @Test
    void aOrdemDosTrimestresEhExplicita() {
        var historico = HistoricoDePares.vazio().com(setembro().conciliar());
        assertThatThrownBy(() -> historico.com(junho()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("posterior");
        assertThatThrownBy(() -> setembro().conciliar(historico))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("só trimestres anteriores");
    }

    @Test
    void historicoVazioEhOMesmoQueConciliarSemHistorico() {
        assertThat(setembro().conciliar(HistoricoDePares.vazio()))
                .isEqualTo(setembro().conciliar());
    }

    @Test
    void nomeDoDevedorEhNormalizado() {
        assertThat(HistoricoDePares.normalizar("FIAGRO  Ponto-Rural"))
                .isEqualTo(HistoricoDePares.normalizar("Fiagro Ponto Rural"));
        assertThat(HistoricoDePares.normalizar("Agrológica")).isEqualTo("agrologica");
    }
}
