package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class OperacaoLeituraTest {
    @Test
    void vivoIndependeDoBancoEProntidaoFalhaSemVazarDetalhe() throws Exception {
        var servico = mock(OperacaoLeitura.class);
        var mvc = MockMvcBuilders.standaloneSetup(new OperacaoLeituraController(servico))
                .build();
        doThrow(new DataAccessResourceFailureException("host/segredo-ficticio"))
                .when(servico)
                .verificarProntidao();
        when(servico.qualidade()).thenThrow(new DataAccessResourceFailureException("host/segredo-ficticio"));
        mvc.perform(get("/api/v1/operacao/vivo"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("{\"estado\":\"VIVO\"}"));
        verifyNoInteractions(servico);
        mvc.perform(get("/api/v1/operacao/prontidao"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content()
                        .json("{\"estado\":\"INDISPONIVEL\",\"leituraDisponivel\":false}", JsonCompareMode.STRICT));
        mvc.perform(get("/api/v1/operacao/qualidade"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("{\"estado\":\"INDISPONIVEL\"}", JsonCompareMode.STRICT));
    }

    @Test
    void contagensNaoTransformamFonteLocalEmCoberturaCompleta() {
        var vigente = VigenciaSecuritizacao.Situacao.VIGENTE;
        assertThat(EvidenciasOperacionaisLocais.estadoRadar(vigente, 1, 1, 2, 2))
                .isEqualTo(EvidenciasOperacionaisLocais.Estado.EVIDENCIA_LOCAL_PARCIAL);
        assertThat(EvidenciasOperacionaisLocais.estadoRadar(vigente, 1, 0, 2, 2))
                .isEqualTo(EvidenciasOperacionaisLocais.Estado.INCONSISTENTE_LOCAL);
        for (var bloqueada : java.util.List.of(
                VigenciaSecuritizacao.Situacao.FONTE_DIVERGENTE, VigenciaSecuritizacao.Situacao.FONTE_PENDENTE)) {
            assertThat(EvidenciasOperacionaisLocais.estadoRadar(bloqueada, 1, 0, 2, 2))
                    .isEqualTo(EvidenciasOperacionaisLocais.Estado.FONTE_CONTESTADA);
        }
    }

    @Test
    void alvosPorMesPreservamDataLiteralEAtravessamAno() {
        assertThat(OperacaoLeitura.fechamentoAnteriorOuIgual(YearMonth.parse("2027-02")))
                .isEqualTo(YearMonth.parse("2026-12"));
        assertThat(OperacaoLeitura.fechamentoAnteriorOuIgual(YearMonth.parse("2026-09")))
                .isEqualTo(YearMonth.parse("2026-09"));
        var fonte = OperacaoLeitura.Fonte.CVM_INFORME_FII_TRIMESTRAL;
        var hoje = LocalDate.parse("2027-02-14");
        var dataLiteral = LocalDate.parse("2026-12-29");
        var alvo = YearMonth.parse("2026-12");
        var i = OperacaoLeitura.indicador(fonte, dataLiteral, null, false, false, hoje, alvo);
        assertThat(i.dataReferencia()).isEqualTo(dataLiteral);
        assertThat(i.estado()).isEqualTo(OperacaoLeitura.Estado.NA_META);
        i = OperacaoLeitura.indicador(fonte, LocalDate.parse("2026-09-30"), null, true, false, hoje, alvo);
        assertThat(i.estado()).isEqualTo(OperacaoLeitura.Estado.FONTE_CONTESTADA);
        assertThat(i.defasado()).isTrue();
        assertThat(OperacaoLeitura.indicador(fonte, null, null, false, false, hoje, alvo)
                        .defasado())
                .isNull();
        assertThat(OperacaoLeitura.indicador(fonte, hoje.plusMonths(1), null, false, false, hoje, alvo)
                        .estado())
                .isEqualTo(OperacaoLeitura.Estado.DATA_FUTURA);
        assertThatThrownBy(() -> new OperacaoLeitura(null, null, Clock.systemUTC(), 0, 2))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
