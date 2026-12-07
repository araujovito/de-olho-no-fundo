package br.dev.deolho.fundo.carteira.demonstracao;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.carteira.demonstracao.LigacaoDfCda.Competencia;
import br.dev.deolho.fundo.carteira.demonstracao.LigacaoDfCda.Estado;
import br.dev.deolho.fundo.carteira.demonstracao.LigacaoDfCda.Posicao;
import br.dev.deolho.fundo.carteira.demonstracao.LigacaoDfCda.Regra;
import br.dev.deolho.fundo.carteira.demonstracao.LigacaoDfCda.ValorNaDf;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

class LigacaoDfCdaTest {
    private static final LocalDate VENC = LocalDate.of(2026, 11, 18);
    private static final String OPEA = "02773542000122";
    private static final String VERT = "25005683000109";
    private static final YearMonth DEZ = YearMonth.of(2025, 12);
    private static final YearMonth JUN = YearMonth.of(2026, 6);
    private static final YearMonth SET = YearMonth.of(2026, 9);

    private static Posicao cra(int ordem, String emissor, LocalDate venc, String valor) {
        return new Posicao(ordem, "TIT_AGRO_CRED_PRIV", emissor, venc, new BigDecimal(valor));
    }

    private static List<ValorNaDf> df(String mil) {
        return List.of(new ValorNaDf(LocalDate.of(2026, 6, 30), mil == null ? null : new BigDecimal(mil)));
    }

    @Test
    void ancoraPeloValorNaDataBaseEOutrosMesesPeloEmissor() {
        var r = LigacaoDfCda.ligar(
                VENC,
                df("12305"),
                List.of(
                        new Competencia(SET, List.of(cra(8, OPEA, VENC, "12386836.85"))),
                        new Competencia(
                                JUN,
                                List.of(
                                        cra(39, OPEA, VENC, "12305276.01"),
                                        cra(40, OPEA, VENC, "9000000"),
                                        new Posicao(41, "COTAS", OPEA, VENC, new BigDecimal("12305000")))),
                        new Competencia(DEZ, List.of(cra(25, OPEA, VENC, "12305276.01"), cra(26, VERT, VENC, "1")))));
        assertThat(r).extracting(LigacaoDfCda.Resultado::competencia).containsExactly(DEZ, JUN, SET);
        var dez = r.get(0);
        assertThat(dez.estado()).isEqualTo(Estado.PROVAVEL);
        assertThat(dez.regra()).isEqualTo(Regra.VENCIMENTO_E_EMISSOR_DA_ANCORA);
        assertThat(dez.posicao().ordem()).isEqualTo(25);
        assertThat(dez.candidatos()).isEqualTo(1);
        var jun = r.get(1);
        assertThat(jun.regra()).isEqualTo(Regra.VENCIMENTO_E_VALOR_NA_DATA_BASE_DA_DF);
        assertThat(jun.posicao().ordem()).isEqualTo(39);
        assertThat(r.get(2).posicao().ordem()).isEqualTo(8);
    }

    @Test
    void doisTitulosComOMesmoVencimentoEEmissorFicamAmbiguosForaDaDataBase() {
        var r = LigacaoDfCda.ligar(
                VENC,
                df("2424"),
                List.of(
                        new Competencia(JUN, List.of(cra(1, VERT, VENC, "2424200"), cra(2, VERT, VENC, "2239100"))),
                        new Competencia(SET, List.of(cra(1, VERT, VENC, "2100000"), cra(2, VERT, VENC, "2000000")))));
        assertThat(r.get(0).estado()).isEqualTo(Estado.PROVAVEL);
        assertThat(r.get(1).estado()).isEqualTo(Estado.AMBIGUO);
        assertThat(r.get(1).posicao()).isNull();
        assertThat(r.get(1).candidatos()).isEqualTo(2);
    }

    @Test
    void valorAmbiguoNaDataBaseNaoViraAncora() {
        var r = LigacaoDfCda.ligar(
                VENC,
                df("100"),
                List.of(
                        new Competencia(JUN, List.of(cra(1, OPEA, VENC, "100400"), cra(2, VERT, VENC, "99500"))),
                        new Competencia(SET, List.of(cra(1, OPEA, VENC, "1")))));
        assertThat(r.get(0).estado()).isEqualTo(Estado.AMBIGUO);
        assertThat(r.get(0).candidatos()).isEqualTo(2);
        assertThat(r.get(1).estado()).isEqualTo(Estado.SEM_ANCORA);
        assertThat(r.get(1).regra()).isNull();
    }

    @Test
    void tracoNaDfNaoLigaNemAncora() {
        var r = LigacaoDfCda.ligar(
                VENC,
                df(null),
                List.of(
                        new Competencia(JUN, List.of(cra(1, OPEA, VENC, "884000"))),
                        new Competencia(SET, List.of(cra(1, OPEA, VENC, "884000")))));
        assertThat(r.get(0).estado()).isEqualTo(Estado.FORA_DA_CARTEIRA_NA_DF);
        assertThat(r.get(0).regra()).isNull();
        assertThat(r.get(0).candidatos()).isZero();
        assertThat(r.get(1).estado()).isEqualTo(Estado.SEM_ANCORA);
    }

    @Test
    void semPosicaoComVencimentoValorOuEmissor() {
        var r = LigacaoDfCda.ligar(
                VENC,
                df("50"),
                List.of(
                        new Competencia(JUN, List.of(cra(1, OPEA, VENC, "50000"))),
                        new Competencia(
                                SET,
                                List.of(
                                        cra(1, VERT, VENC, "50000"),
                                        cra(2, OPEA, VENC.plusDays(1), "50000"),
                                        new Posicao(3, "DEMAIS_N_CODIF", null, VENC, BigDecimal.ONE))),
                        new Competencia(DEZ, List.of(cra(1, OPEA, VENC, "49000")))));
        assertThat(r.get(1).estado()).isEqualTo(Estado.PROVAVEL);
        assertThat(r.get(2).estado()).isEqualTo(Estado.SEM_POSICAO);
        assertThat(r.get(2).regra()).isEqualTo(Regra.VENCIMENTO_E_EMISSOR_DA_ANCORA);
        // em jun, só o valor ao R$ mil decide: 49.000 não é 50
        var soJun =
                LigacaoDfCda.ligar(VENC, df("50"), List.of(new Competencia(JUN, List.of(cra(1, OPEA, VENC, "49000")))));
        assertThat(soJun.getFirst().estado()).isEqualTo(Estado.SEM_POSICAO);
        assertThat(soJun.getFirst().regra()).isEqualTo(Regra.VENCIMENTO_E_VALOR_NA_DATA_BASE_DA_DF);
    }

    @Test
    void ancoraSemEmissorNaoLigaOutrosMeses() {
        var r = LigacaoDfCda.ligar(
                VENC,
                df("1"),
                List.of(
                        new Competencia(
                                JUN, List.of(new Posicao(1, "DEMAIS_N_CODIF", null, VENC, new BigDecimal("1000")))),
                        new Competencia(SET, List.of(new Posicao(1, "DEMAIS_N_CODIF", null, VENC, BigDecimal.TEN)))));
        assertThat(r.get(0).estado()).isEqualTo(Estado.PROVAVEL);
        assertThat(r.get(1).estado()).isEqualTo(Estado.SEM_ANCORA);
    }

    @Test
    void duasDfsNaMesmaDataBaseValeAPrimeira() {
        var r = LigacaoDfCda.ligar(
                VENC,
                List.of(
                        new ValorNaDf(LocalDate.of(2026, 6, 30), new BigDecimal("7")),
                        new ValorNaDf(LocalDate.of(2026, 6, 30), new BigDecimal("8"))),
                List.of(new Competencia(JUN, List.of(cra(1, OPEA, VENC, "7000")))));
        assertThat(r.getFirst().estado()).isEqualTo(Estado.PROVAVEL);
    }

    @Test
    void arredondaAMetadeParaCima() {
        assertThat(LigacaoDfCda.mil(new BigDecimal("12305499.99"))).isEqualByComparingTo("12305");
        assertThat(LigacaoDfCda.mil(new BigDecimal("12305500"))).isEqualByComparingTo("12306");
    }
}
