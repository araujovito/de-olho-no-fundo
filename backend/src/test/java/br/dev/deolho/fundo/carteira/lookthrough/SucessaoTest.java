package br.dev.deolho.fundo.carteira.lookthrough;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

class SucessaoTest {
    private static final Sucessao.CraOriginal CRA = new Sucessao.CraOriginal(
            "41811375000119", LocalDate.of(2030, 5, 6), BigDecimal.ONE, YearMonth.of(2026, 6), "conciliação");

    @Test
    void semEvidenciaDocumentalNaoHaLigacao() {
        assertThatIllegalArgumentException()
                .isThrownBy(() ->
                        new Sucessao("X", CRA, "61080311000100", "V", YearMonth.of(2026, 9), List.of(), List.of()))
                .withMessage("sem evidência documental, não há ligação entre X e 61080311000100");
        var apoio = new Sucessao.Evidencia("Relatório", 1, 4, "trecho", false);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Sucessao(
                        "X", CRA, "61080311000100", "V", YearMonth.of(2026, 9), List.of(apoio), List.of()));
        var afirma = new Sucessao.Evidencia("Relatório", 1, 4, "trecho", true);
        assertThat(new Sucessao(
                                "X",
                                CRA,
                                "61080311000100",
                                "V",
                                YearMonth.of(2026, 9),
                                List.of(apoio, afirma),
                                List.of())
                        .evidencias())
                .hasSize(2);
    }

    @Test
    void casosRegistradosTemEvidenciaComIdEPagina() {
        assertThat(Sucessoes.REGISTRADAS).extracting(Sucessao::devedor).containsExactly("Portal Agro", "Consentini");
        for (var s : Sucessoes.REGISTRADAS) {
            assertThat(s.evidencias()).anyMatch(e -> e.documental() && e.documento() > 0 && e.pagina() != null);
            assertThat(s.lacunas()).isNotEmpty();
        }
        assertThat(Sucessoes.doVeiculo("61080311000100")).contains(Sucessoes.CONSENTINI);
        assertThat(Sucessoes.doVeiculo("63884798000100")).contains(Sucessoes.PORTAL_AGRO);
        assertThat(Sucessoes.doVeiculo("42479593000160")).isEmpty();
    }
}
