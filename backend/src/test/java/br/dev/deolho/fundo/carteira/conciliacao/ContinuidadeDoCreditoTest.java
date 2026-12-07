package br.dev.deolho.fundo.carteira.conciliacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import br.dev.deolho.fundo.carteira.conciliacao.IdentificadorEstavel.Atributos;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * O histórico só confirma a continuidade de um título de crédito se a quantidade e a taxa declaradas na CDA não
 * mudaram além de {@link Tolerancias.Continuidade}. Os casos do motor usam os números reais das CDAs do RURA11.
 */
class ContinuidadeDoCreditoTest {
    private static final YearMonth MAR = YearMonth.of(2026, 3);
    private static final YearMonth JUN = YearMonth.of(2026, 6);
    private static final LocalDate VENC_COPAGRI = LocalDate.of(2026, 11, 18);
    private static final Parte OPEA = new Parte("02773542000122", "OPEA SECURITIZADORA S.A.");
    private static final Tolerancias.Continuidade LIMITE = Tolerancias.Continuidade.CALIBRADA;

    private static Par unico(ResultadoConciliacao r) {
        assertThat(r.pares()).hasSize(1);
        return r.pares().getFirst();
    }

    // ------------------------------------------------------------------ motor, com os números reais

    @Test
    void copagriEmSet2026AtributosMudaramEConfiancaCaiParaMedia() {
        // jun/2026 (id 1243612) e set/2026 (id 1348746): mesmo emissor, vencimento e indexador; quantidade e spread
        // mudam
        var junho = new Cenario()
                .em(JUN)
                .cra("6.5", "12305276.01", VENC_COPAGRI, "20885")
                .linha("Copagri", "CRA", "5.50", "12.3")
                .conciliar();
        assertThat(unico(junho).etapa()).isEqualTo(Etapa.SO_VALOR);
        var setembro = new Cenario()
                .cra("13", "12386836.85", VENC_COPAGRI, "102119")
                .linha("Copagri", "CRA", "5.50", "12.3")
                .conciliar(HistoricoDePares.vazio().com(junho));

        var p = unico(setembro);
        assertThat(p.etapa()).isEqualTo(Etapa.SO_VALOR);
        assertThat(p.candidatos()).isEqualTo(1);
        assertThat(p.historico()).isEqualTo(ConcordanciaHistorico.ATRIBUTOS_MUDARAM);
        assertThat(p.confianca()).isEqualTo(Confianca.MEDIA); // alta pela contagem, um nível abaixo
        assertThat(p.motivoHistorico())
                .contains("em jun/2026 o histórico liga Copagri a título do emissor CNPJ 02773542000122, vencimento"
                        + " 2026-11-18, OUT 100% (LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]); nesta CDA o título mudou além da"
                        + " tolerância: quantidade 20.885 → 102.119 (+389,0%; limite 110%); spread 6,5 → 13 (6,5 p.p.;"
                        + " limite 0,005 p.p.). O identificador é inferido (a CDA não traz o código do ativo), e a"
                        + " continuidade não é confirmada");

        // sem a regra (limites infinitos), o histórico confirmava e a confiança ficava alta
        var infinito = new BigDecimal("1E9");
        var antes = new Cenario()
                .cra("13", "12386836.85", VENC_COPAGRI, "102119")
                .linha("Copagri", "CRA", "5.50", "12.3")
                .conciliar(HistoricoDePares.vazio(new Tolerancias.Continuidade(infinito, infinito))
                        .com(junho));
        assertThat(unico(antes).historico()).isEqualTo(ConcordanciaHistorico.CONFIRMA);
        assertThat(unico(antes).confianca()).isEqualTo(Confianca.ALTA);
        assertThat(unico(antes).motivoHistorico()).isEmpty();
    }

    @Test
    void ecoCompraMaisDaMesmaSerieEContinuaConfirmada() {
        // ECO, vencimento 2029-12-17: 5.200 → 8.907 unidades (+71,3%) de mar para jun/2026, spread 2,9 nos dois
        var venc = LocalDate.of(2029, 12, 17);
        var marco = new Cenario()
                .em(MAR)
                .cra("2.9", "4993235.85", venc, "5200")
                .linha("FS Bio", "CRA", "2.90", "5.0")
                .conciliar();
        var junho = new Cenario()
                .em(JUN)
                .cra("2.9", "8952747.15", venc, "8907")
                .linha("FS Bio", "CRA", "2.90", "9.0")
                .conciliar(HistoricoDePares.vazio().com(marco));
        var p = unico(junho);
        assertThat(p.historico()).isEqualTo(ConcordanciaHistorico.CONFIRMA);
        assertThat(p.confianca()).isEqualTo(Confianca.ALTA);
        assertThat(p.motivoHistorico()).isEmpty();
    }

    @Test
    void amortizacaoReduzOValorComAQuantidadeConstanteEContinuaConfirmada() {
        // Frialto (OPEA, 2029-12-10): 60 unidades de dez/2025 a set/2026; o valor cai de R$ 41,79 para 35,02 mi
        var venc = LocalDate.of(2029, 12, 10);
        var marco = new Cenario()
                .em(MAR)
                .cra("5", "41788232.39", venc, "60")
                .linha("Frialto", "CRA", "6.50", "41.8")
                .conciliar();
        var junho = new Cenario()
                .em(JUN)
                .cra("5", "35023988.40", venc, "60")
                .linha("Frialto", "CRA", "6.50", "35.0")
                .conciliar(HistoricoDePares.vazio().com(marco));
        assertThat(unico(junho).historico()).isEqualTo(ConcordanciaHistorico.CONFIRMA);
        assertThat(unico(junho).confianca()).isEqualTo(Confianca.ALTA);
    }

    @Test
    void spreadMudandoSozinhoBastaParaNaoConfirmar() {
        var marco = new Cenario()
                .em(MAR)
                .cra("6.5", "12305276.01", VENC_COPAGRI, "20885")
                .linha("Copagri", "CRA", "5.50", "12.3")
                .conciliar();
        var junho = new Cenario()
                .em(JUN)
                .cra("6.51", "12305276.01", VENC_COPAGRI, "20885")
                .linha("Copagri", "CRA", "5.50", "12.3")
                .conciliar(HistoricoDePares.vazio().com(marco));
        var p = unico(junho);
        assertThat(p.historico()).isEqualTo(ConcordanciaHistorico.ATRIBUTOS_MUDARAM);
        assertThat(p.motivoHistorico().orElseThrow())
                .contains(
                        "nesta CDA o título mudou além da tolerância: spread 6,5 → 6,51 (0,01 p.p.; limite 0,005 p.p.).")
                .doesNotContain("quantidade");
    }

    @Test
    void quantidadeMudandoSozinhaAlemDoLimiteNaoConfirma() {
        var marco = new Cenario()
                .em(MAR)
                .cra("6.5", "12305276.01", VENC_COPAGRI, "1000")
                .linha("Copagri", "CRA", "5.50", "12.3")
                .conciliar();
        var junho = new Cenario()
                .em(JUN)
                .cra("6.5", "12305276.01", VENC_COPAGRI, "2101")
                .linha("Copagri", "CRA", "5.50", "12.3")
                .conciliar(HistoricoDePares.vazio().com(marco));
        assertThat(unico(junho).motivoHistorico().orElseThrow())
                .contains("tolerância: quantidade 1.000 → 2.101 (+110,1%; limite 110%).")
                .doesNotContain("spread");
    }

    @Test
    void cotaDeFundoFicaForaDaRegra() {
        // Portal Agro (63884798000100): 5.058 → 25.058 cotas (+395%) de dez/2025 para mar/2026, o mesmo devedor
        var dez = new Cenario()
                .em(YearMonth.of(2025, 12))
                .cota("63884798000100", "5088144.49")
                .linha("Portal Agro", "FIAGRO", "3.00", "5.1")
                .conciliar();
        var marco = new Cenario()
                .em(MAR)
                .cota("63884798000100", "21396271.93")
                .linha("Portal Agro", "FIAGRO", "3.00", "21.4")
                .conciliar(HistoricoDePares.vazio().com(dez));
        assertThat(unico(marco).historico()).isEqualTo(ConcordanciaHistorico.CONFIRMA);
    }

    // ------------------------------------------------------------------ histórico

    private static CreditoPrivado credito(int ordem, String spread, String quantidade) {
        return new CreditoPrivado(
                ordem,
                "LISTA_ATIV/TIT_AGRO_CRED_PRIV[" + ordem + "]",
                36,
                OPEA,
                VENC_COPAGRI,
                new Remuneracao.PosFixada("OUT", new BigDecimal("100"), new BigDecimal(spread)),
                true,
                BigDecimal.TEN,
                new Aplicacao(null, new BigDecimal(quantidade), 0, false));
    }

    private static Par par(CreditoPrivado posicao, String devedor) {
        var linha = new br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha(
                1,
                Optional.of(devedor),
                "Setor",
                "UF",
                "Garantia",
                Optional.of("CRA"),
                "CRA",
                "CDI+",
                BigDecimal.ONE,
                BigDecimal.TEN,
                BigDecimal.ONE,
                new br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo(1, 0, 0, 1, 1));
        return new Par(
                Etapa.SO_VALOR, List.of(linha), posicao, null, 1, ConcordanciaHistorico.SEM_HISTORICO, Confianca.ALTA);
    }

    @Test
    void historicoGuardaOsAtributosDoTitulo() {
        var r = new ResultadoConciliacao(
                JUN,
                Tolerancias.CALIBRADAS,
                List.of(par(credito(1, "6.5", "20885"), "Copagri")),
                List.of(),
                List.of(),
                List.of(),
                List.of());
        assertThat(HistoricoDePares.vazio().com(r).registros()).singleElement().satisfies(reg -> assertThat(
                        reg.atributos())
                .contains(new Atributos(
                        Optional.of(new BigDecimal("20885")), Optional.of(new BigDecimal("6.5")), "spread")));
    }

    @Test
    void comDuasSeriesDeMesmaChaveBastaUmaContinuar() {
        // como Frialto na OPEA 2029-12-10 (5,00 e 5,01): o devedor estava nas duas; a de agora bate com uma
        var r = new ResultadoConciliacao(
                JUN,
                Tolerancias.CALIBRADAS,
                List.of(par(credito(1, "5", "60"), "Frialto"), par(credito(2, "5.01", "7112"), "Frialto")),
                List.of(),
                List.of(),
                List.of(),
                List.of());
        var h = HistoricoDePares.vazio().com(r);
        var atual = credito(3, "5", "60");
        var a = h.avaliar(YearMonth.of(2026, 9), "Frialto", IdentificadorEstavel.de(atual), Atributos.de(atual));
        assertThat(a.concordancia()).isEqualTo(ConcordanciaHistorico.CONFIRMA);
        assertThat(a.registros()).singleElement().satisfies(reg -> assertThat(reg.caminho())
                .endsWith("[1]"));
        assertThat(a.motivo()).isEmpty();
        assertThat(a.pontos()).isEqualTo(1);

        var outra = credito(3, "7", "60");
        var b = h.avaliar(YearMonth.of(2026, 9), "Frialto", IdentificadorEstavel.de(outra), Atributos.de(outra));
        assertThat(b.concordancia()).isEqualTo(ConcordanciaHistorico.ATRIBUTOS_MUDARAM);
        assertThat(b.registros()).hasSize(2);
        assertThat(b.pontos()).isZero(); // no desempate, como a falta de histórico
        assertThat(b.motivo().orElseThrow())
                .contains("(LISTA_ATIV/TIT_AGRO_CRED_PRIV[1])")
                .contains("spread 5 → 7");
    }

    @Test
    void semAtributosNaPosicaoAtualConfirmaComoAntes() {
        var r = new ResultadoConciliacao(
                JUN,
                Tolerancias.CALIBRADAS,
                List.of(par(credito(1, "6.5", "20885"), "Copagri")),
                List.of(),
                List.of(),
                List.of(),
                List.of());
        var atual = credito(1, "13", "102119");
        assertThat(HistoricoDePares.vazio()
                        .com(r)
                        .avaliar(YearMonth.of(2026, 9), "Copagri", IdentificadorEstavel.de(atual))
                        .concordancia())
                .isEqualTo(ConcordanciaHistorico.CONFIRMA);
    }

    // ------------------------------------------------------------------ atributos e limites

    @Test
    void atributosDeCadaTipoDePosicao() {
        var aplic = new Aplicacao(null, new BigDecimal("10"), 0, false);
        CreditoPrivado pre = new CreditoPrivado(
                1,
                "c",
                36,
                OPEA,
                VENC_COPAGRI,
                new Remuneracao.PreFixada(new BigDecimal("12")),
                true,
                BigDecimal.TEN,
                aplic);
        assertThat(Atributos.de(pre))
                .contains(new Atributos(Optional.of(BigDecimal.TEN), Optional.of(new BigDecimal("12")), "taxa"));
        var semCupom = new CreditoPrivado(
                1,
                "c",
                36,
                OPEA,
                VENC_COPAGRI,
                new Remuneracao.PosFixada("DI", new BigDecimal("100"), null),
                true,
                BigDecimal.TEN,
                null);
        assertThat(Atributos.de(semCupom)).contains(new Atributos(Optional.empty(), Optional.empty(), "spread"));
        var naoInformada = new CreditoPrivado(
                1, "c", 36, OPEA, VENC_COPAGRI, new Remuneracao.NaoInformada(), true, BigDecimal.TEN, aplic);
        assertThat(Atributos.de(naoInformada))
                .contains(new Atributos(Optional.of(BigDecimal.TEN), Optional.empty(), "spread"));
        var outro = new OutroAtivo(1, "o", 48, "CRA PRE", Optional.of(OPEA), Natureza.ATIVO, BigDecimal.TEN, aplic);
        assertThat(Atributos.de(outro)).contains(new Atributos(Optional.of(BigDecimal.TEN), Optional.empty(), "taxa"));
        var saldo = new OutroAtivo(
                1, "o", 96, "VALORES A PAGAR", Optional.empty(), Natureza.PASSIVO, BigDecimal.TEN, aplic);
        assertThat(Atributos.de(saldo)).isEmpty();
        assertThat(Atributos.de(new CotaDeFundo(1, "c", "52908543000105", BigDecimal.TEN, aplic)))
                .isEmpty();
    }

    private static Atributos atributos(String quantidade, String taxa) {
        return new Atributos(
                Optional.ofNullable(quantidade).map(BigDecimal::new),
                Optional.ofNullable(taxa).map(BigDecimal::new),
                "spread");
    }

    @Test
    void noLimiteExatoAindaContinua() {
        assertThat(atributos("2100", "6.505").mudancaDesde(atributos("1000", "6.5"), LIMITE))
                .isEmpty();
        assertThat(atributos("2100.01", "6.5").mudancaDesde(atributos("1000", "6.5"), LIMITE))
                .isPresent();
        assertThat(atributos("1000", "6.4949").mudancaDesde(atributos("1000", "6.5"), LIMITE))
                .isPresent();
    }

    @Test
    void vendaNuncaPassaDoLimiteDeQuantidade() {
        // queda é no máximo 100%: venda parcial (ou quase total) continua sendo a mesma série
        assertThat(atributos("1", "6.5").mudancaDesde(atributos("1000", "6.5"), LIMITE))
                .isEmpty();
        var zero = new Tolerancias.Continuidade(new BigDecimal("0.5"), BigDecimal.ZERO);
        assertThat(atributos("400", "6.5").mudancaDesde(atributos("1000", "6.5"), zero))
                .contains("quantidade 1.000 → 400 (-60,0%; limite 50%)");
    }

    @Test
    void semOQueCompararNaoHaMudanca() {
        assertThat(atributos(null, null).mudancaDesde(atributos("1000", "6.5"), LIMITE))
                .isEmpty();
        assertThat(atributos("5000", "13").mudancaDesde(atributos(null, null), LIMITE))
                .isEmpty();
        assertThat(atributos("5000", null).mudancaDesde(atributos("0", "6.5"), LIMITE))
                .isEmpty();
    }

    // ------------------------------------------------------------------ confiança e par

    @Test
    void atributosMudaramDescemUmNivel() {
        assertThat(Confianca.de(1, ConcordanciaHistorico.ATRIBUTOS_MUDARAM)).isEqualTo(Confianca.MEDIA);
        assertThat(Confianca.de(2, ConcordanciaHistorico.ATRIBUTOS_MUDARAM)).isEqualTo(Confianca.BAIXA);
        assertThat(Confianca.de(3, ConcordanciaHistorico.ATRIBUTOS_MUDARAM)).isEqualTo(Confianca.BAIXA);
    }

    @Test
    void motivoSoEmAtributosMudaramEObrigatorioNele() {
        var p = par(credito(1, "6.5", "1"), "Copagri");
        assertThatThrownBy(() -> new Par(
                        p.etapa(),
                        p.linhas(),
                        p.posicao(),
                        null,
                        1,
                        ConcordanciaHistorico.CONFIRMA,
                        Confianca.ALTA,
                        Optional.of("x")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Par(
                        p.etapa(),
                        p.linhas(),
                        p.posicao(),
                        null,
                        1,
                        ConcordanciaHistorico.ATRIBUTOS_MUDARAM,
                        Confianca.MEDIA))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("motivo do histórico só em ATRIBUTOS_MUDARAM, e obrigatório nele");
    }

    @Test
    void toleranciaNegativaEhRecusada() {
        // zero é aceito: qualquer mudança conta
        var zero = new Tolerancias.Continuidade(BigDecimal.ZERO, BigDecimal.ZERO);
        assertThat(atributos("1001", "6.5").mudancaDesde(atributos("1000", "6.5"), zero))
                .isPresent();
        assertThatThrownBy(() -> new Tolerancias.Continuidade(new BigDecimal("-0.1"), BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Tolerancias.Continuidade(BigDecimal.ZERO, new BigDecimal("-0.1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(Tolerancias.Continuidade.CALIBRADA)
                .isEqualTo(new Tolerancias.Continuidade(new BigDecimal("1.10"), new BigDecimal("0.005")));
    }
}
