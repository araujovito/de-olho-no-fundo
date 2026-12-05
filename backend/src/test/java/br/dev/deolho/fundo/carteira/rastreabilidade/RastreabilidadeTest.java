package br.dev.deolho.fundo.carteira.rastreabilidade;

import static br.dev.deolho.fundo.carteira.rastreabilidade.Rastreabilidade.Situacao.*;
import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import br.dev.deolho.fundo.carteira.conciliacao.MotorConciliacao;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RastreabilidadeTest {
    static final YearMonth SET = YearMonth.of(2026, 9);
    private static final Aplicacao APLICACAO = new Aplicacao(null, BigDecimal.ONE, 0, false);
    private static final Retangulo ORIGEM = new Retangulo(1, 0, 0, 1, 1);

    /** Carteira de R$ 100 mi: CRA de 40, cota de 30, título público de 20 e CRA de 10 que o relatório não lista. */
    static CarteiraCda cda() {
        return new CarteiraCda(
                "41745701000137",
                SET,
                LocalDate.of(2026, 10, 9),
                new BigDecimal("100000000"),
                List.of(
                        cra(1, "40000000"),
                        new CotaDeFundo(
                                2, "LISTA_ATIV/COTAS[1]", "11111111000111", new BigDecimal("30000000"), APLICACAO),
                        new TituloPublico(
                                3,
                                "LISTA_ATIV/TIT_PUB[1]",
                                "760199",
                                LocalDate.of(2027, 5, 15),
                                new BigDecimal("20000000"),
                                APLICACAO),
                        cra(4, "10000000")));
    }

    private static PosicaoCda cra(int ordem, String valor) {
        return new CreditoPrivado(
                ordem,
                "LISTA_ATIV/TIT_AGRO_CRED_PRIV[" + ordem + "]",
                36,
                new Parte("02773542000122", "OPEA"),
                LocalDate.of(2030, 1, 1),
                new Remuneracao.PosFixada("DI1", new BigDecimal("100"), new BigDecimal("4.5")),
                true,
                new BigDecimal(valor),
                APLICACAO);
    }

    private static Linha linha(int ordem, String devedor, String tipo, String valor, String pct) {
        return new Linha(
                ordem,
                Optional.ofNullable(devedor),
                "",
                "",
                "",
                Optional.ofNullable(tipo),
                tipo == null ? "" : tipo,
                "CDI+",
                new BigDecimal("4.50"),
                new BigDecimal(valor),
                new BigDecimal(pct),
                ORIGEM);
    }

    static RelatorioGerencial relatorio(List<Linha> linhas, String total) {
        return new RelatorioGerencial("sintetico", linhas, new BigDecimal(total), ORIGEM, List.of());
    }

    static RelatorioGerencial relatorioQueFecha() {
        return relatorio(
                List.of(
                        linha(1, "Hohl", "CRA", "40.0", "40.0"),
                        linha(2, "Fiagro X", "FIDC", "30.0", "30.0"),
                        linha(3, null, null, "30.0", "30.0")),
                "100.0");
    }

    @Test
    void medeOValorDasPosicoesLigadasSobreOPlDaMesmaCda() {
        var cda = cda();
        var rel = relatorioQueFecha();
        var m = Rastreabilidade.medir(cda, rel, new MotorConciliacao().conciliar(cda, rel));
        assertThat(m.situacao()).isEqualTo(MEDIDA);
        assertThat(m.competencia()).isEqualTo(SET);
        assertThat(m.plCda()).contains(new BigDecimal("100000000"));
        assertThat(m.valorConciliado()).isEqualByComparingTo("70000000");
        assertThat(m.valorCredito()).isEqualByComparingTo("40000000");
        assertThat(m.valorCotas()).isEqualByComparingTo("30000000");
        assertThat(m.pares()).isEqualTo(2);
        assertThat(m.linhasRelatorio()).isEqualTo(3);
        assertThat(m.motivo()).isEmpty();
        assertThat(m.comparavel()).isTrue();
        assertThat(m.percentualDoPl()).contains(new BigDecimal("70.00"));
        assertThat(m.percentualCreditoDoPl()).contains(new BigDecimal("40.00"));
    }

    @Test
    void percentualArredondaParaDuasCasas() {
        var m = new Rastreabilidade(
                SET,
                MEDIDA,
                Optional.of(new BigDecimal("300")),
                new BigDecimal("200"),
                new BigDecimal("100"),
                new BigDecimal("100"),
                2,
                2,
                "");
        assertThat(m.percentualDoPl()).contains(new BigDecimal("66.67"));
        assertThat(m.percentualCreditoDoPl()).contains(new BigDecimal("33.33"));
    }

    @Test
    void leituraQueNaoFechaComOTotalNaoViraMedida() {
        var cda = cda();
        var rel = relatorio(List.of(linha(1, "Hohl", "CRA", "40.0", "40.0")), "100.0");
        var m = Rastreabilidade.medir(cda, rel, new MotorConciliacao().conciliar(cda, rel));
        assertThat(m.situacao()).isEqualTo(LEITURA_RECUSADA);
        assertThat(m.motivo()).startsWith("soma-contra-total: soma 40.0 − total 100.0");
        assertThat(m.valorConciliado()).isZero();
        assertThat(m.plCda()).contains(new BigDecimal("100000000"));
        assertThat(m.comparavel()).isFalse();
        assertThat(m.percentualDoPl()).isEmpty();
        assertThat(m.percentualCreditoDoPl()).isEmpty();
    }

    @Test
    void variasFalhasBloqueantesVaoTodasParaOMotivo() {
        var cda = cda();
        var rel =
                new RelatorioGerencial("sintetico", List.of(), new BigDecimal("100.0"), ORIGEM, List.of("p.1: 1 CRA"));
        var m = Rastreabilidade.medir(cda, rel, new MotorConciliacao().conciliar(cda, rel));
        assertThat(m.motivo()).contains("tabela-encontrada: 0 linhas; linhas-completas: p.1: 1 CRA; soma-contra-total");
    }

    @Test
    void conciliacaoDeOutraCompetenciaEhErroDeQuemChama() {
        var cda = cda();
        var outra = new CarteiraCda(
                cda.cnpjFundo(), SET.minusMonths(3), cda.geradoEm(), cda.patrimonioLiquido(), cda.posicoes());
        var r = new MotorConciliacao().conciliar(outra, relatorioQueFecha());
        assertThatThrownBy(() -> Rastreabilidade.medir(cda, relatorioQueFecha(), r))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("conciliação de 2026-06 para a CDA de 2026-09");
    }

    @Test
    void semTabelaPorDevedorEhZeroComMotivoENaoFalta() {
        var m = Rastreabilidade.semTabelaPorDevedor(SET, new BigDecimal("100000000"), "relatório só traz setor");
        assertThat(m.situacao()).isEqualTo(SEM_TABELA_POR_DEVEDOR);
        assertThat(m.comparavel()).isTrue();
        assertThat(m.percentualDoPl()).contains(new BigDecimal("0.00"));
        assertThat(m.percentualCreditoDoPl()).contains(new BigDecimal("0.00"));
        assertThat(m.motivo()).isEqualTo("relatório só traz setor");
    }

    @Test
    void ausenteNaoTemNumero() {
        var m = Rastreabilidade.ausente(SET, Optional.empty(), "sem CDA");
        assertThat(m.situacao()).isEqualTo(DOCUMENTO_AUSENTE);
        assertThat(m.comparavel()).isFalse();
        assertThat(m.percentualDoPl()).isEmpty();
        assertThat(m.plCda()).isEmpty();
    }

    @Test
    void plZeroDaZeroSemDividirPorZero() {
        var m = Rastreabilidade.semTabelaPorDevedor(SET, BigDecimal.ZERO, "x");
        assertThat(m.percentualDoPl()).contains(new BigDecimal("0.00"));
        assertThat(m.percentualCreditoDoPl()).contains(new BigDecimal("0.00"));
        var medida = new Rastreabilidade(
                SET, MEDIDA, Optional.of(BigDecimal.ZERO), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO, 1, 1, "");
        assertThat(medida.percentualDoPl()).contains(new BigDecimal("0.00"));
    }

    @Test
    void semMedidaOMotivoEhObrigatorio() {
        assertThatThrownBy(() -> Rastreabilidade.ausente(SET, Optional.empty(), " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("sem medida, o motivo é obrigatório");
        assertThatThrownBy(() -> Rastreabilidade.recusada(SET, BigDecimal.ONE, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new Rastreabilidade(
                                SET,
                                MEDIDA,
                                Optional.of(BigDecimal.TEN),
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                0,
                                0,
                                null)
                        .motivo())
                .isNull();
    }

    @Test
    void creditoMaisCotasPrecisaSomarOConciliado() {
        assertThatThrownBy(() -> new Rastreabilidade(
                        SET,
                        MEDIDA,
                        Optional.of(BigDecimal.TEN),
                        BigDecimal.TEN,
                        BigDecimal.ONE,
                        BigDecimal.ONE,
                        1,
                        1,
                        ""))
                .hasMessage("crédito + cotas difere do conciliado");
        // escala diferente não é diferença
        assertThat(new Rastreabilidade(
                                SET,
                                MEDIDA,
                                Optional.of(BigDecimal.TEN),
                                new BigDecimal("2.00"),
                                BigDecimal.ONE,
                                BigDecimal.ONE,
                                1,
                                1,
                                "")
                        .valorConciliado())
                .isEqualByComparingTo("2");
    }

    @Test
    void posicaoUsadaComoCaixaNaoEntraNoNumerador() {
        var posicoes = new ArrayList<>(cda().posicoes());
        var cda = new CarteiraCda(
                "41745701000137", SET, LocalDate.of(2026, 10, 9), new BigDecimal("100000000"), posicoes);
        var rel = relatorio(List.of(linha(1, null, null, "100.0", "100.0")), "100.0");
        var m = Rastreabilidade.medir(cda, rel, new MotorConciliacao().conciliar(cda, rel));
        assertThat(m.situacao()).isEqualTo(MEDIDA);
        assertThat(m.valorConciliado()).isZero();
        assertThat(m.percentualDoPl()).contains(new BigDecimal("0.00"));
    }
}
