package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class ResultadosTrimestraisFiiTest {
    @Test
    void consultaIncluiPrimeiroMesEPreservaDataLiteralSemReaproveitarVersao() {
        var banco = mock(JdbcTemplate.class);
        var servico = new ResultadosTrimestraisFii(banco, mock(InformesFiiPapel.class));
        var cnpj = InformesFiiPapel.CLASSES.get("KNCR11");
        var literal = new ResultadosTrimestraisFii.Trimestre(
                LocalDate.parse("2017-12-29"),
                1,
                "DECLARADO",
                new ResultadoFiiCvm.Valores(null, null, null, null, null, null, null),
                null);
        var semResultado = new ResultadosTrimestraisFii.Trimestre(
                LocalDate.parse("2018-03-29"), 3, "SEM_RESULTADO_NA_VERSAO_VIGENTE", null, null);
        when(banco.query(
                        anyString(),
                        org.mockito.ArgumentMatchers.<RowMapper<ResultadosTrimestraisFii.Trimestre>>any(),
                        eq(cnpj),
                        eq(LocalDate.parse("2017-12-01")),
                        eq(LocalDate.parse("2018-06-30")),
                        eq(cnpj)))
                .thenReturn(List.of(literal, semResultado));
        when(banco.queryForList(
                        anyString(),
                        eq(Boolean.class),
                        eq(literal.dataReferencia()),
                        eq(1),
                        eq(0),
                        eq(cnpj),
                        eq(false)))
                .thenReturn(List.of(false));
        when(banco.queryForList(
                        anyString(),
                        eq(Boolean.class),
                        eq(semResultado.dataReferencia()),
                        eq(3),
                        eq(0),
                        eq(cnpj),
                        eq(false)))
                .thenReturn(List.of(false));
        var serie = servico.consultar("KNCR11", YearMonth.parse("2017-12"), YearMonth.parse("2018-06"));
        assertThat(serie.trimestres())
                .containsExactly(
                        literal,
                        semResultado,
                        new ResultadosTrimestraisFii.Trimestre(
                                LocalDate.parse("2018-06-30"), null, "SEM_INFORME", null, null));
    }

    @Test
    void datasDiferentesNoMesNaoSaoSomadasNemEscolhidas() {
        var banco = mock(JdbcTemplate.class);
        var servico = new ResultadosTrimestraisFii(banco, mock(InformesFiiPapel.class));
        var cnpj = InformesFiiPapel.CLASSES.get("KNCR11");
        var a = new ResultadosTrimestraisFii.Trimestre(LocalDate.parse("2017-12-29"), 1, "DECLARADO", null, null);
        var b = new ResultadosTrimestraisFii.Trimestre(
                LocalDate.parse("2017-12-31"), 4, "SEM_RESULTADO_NA_VERSAO_VIGENTE", null, null);
        when(banco.query(
                        anyString(),
                        org.mockito.ArgumentMatchers.<RowMapper<ResultadosTrimestraisFii.Trimestre>>any(),
                        eq(cnpj),
                        any(LocalDate.class),
                        any(LocalDate.class),
                        eq(cnpj)))
                .thenReturn(List.of(a, b));
        var serie = servico.consultar("KNCR11", YearMonth.parse("2017-12"), YearMonth.parse("2017-12"));
        assertThat(serie.trimestres())
                .containsExactly(new ResultadosTrimestraisFii.Trimestre(
                        LocalDate.parse("2017-12-31"), null, "DATAS_DIVERGENTES_NO_MES", null, null));
    }

    @Test
    void manifestosContestadosSuspendemApenasACompetenciaObservada() {
        var banco = mock(JdbcTemplate.class);
        var servico = new ResultadosTrimestraisFii(banco, mock(InformesFiiPapel.class));
        var cnpj = InformesFiiPapel.CLASSES.get("KNCR11");
        var junho = LocalDate.parse("2026-06-30");
        var setembro = LocalDate.parse("2026-09-30");
        var original = new ResultadosTrimestraisFii.Trimestre(junho, 1, "DECLARADO", null, null);
        var contestado = new ResultadosTrimestraisFii.Trimestre(setembro, 2, "DECLARADO", null, null);
        when(banco.query(
                        anyString(),
                        org.mockito.ArgumentMatchers.<RowMapper<ResultadosTrimestraisFii.Trimestre>>any(),
                        eq(cnpj),
                        any(LocalDate.class),
                        any(LocalDate.class),
                        eq(cnpj)))
                .thenReturn(List.of(original, contestado));
        when(banco.queryForList(anyString(), eq(Boolean.class), eq(junho), eq(1), eq(0), eq(cnpj), eq(false)))
                .thenReturn(List.of(false));
        when(banco.queryForList(anyString(), eq(Boolean.class), eq(setembro), eq(2), eq(0), eq(cnpj), eq(false)))
                .thenReturn(List.of(true));
        var serie = servico.consultar("KNCR11", YearMonth.parse("2026-06"), YearMonth.parse("2026-09"));
        assertThat(serie.trimestres())
                .containsExactly(
                        original,
                        new ResultadosTrimestraisFii.Trimestre(setembro, 2, "FONTE_TRIMESTRAL_CONTESTADA", null, null));
    }
}
