package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DividendosMultigestorTest {
    private final ObjectMapper mapper =
            new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void consultaRealRecortesDocumentaisSemMisturarBases() throws Exception {
        var s = new DividendosFiiPapel(mapper);
        var jun = YearMonth.parse("2026-06");
        var set = YearMonth.parse("2026-09");
        var p = s.consultar("PCIP11", jun, set);
        assertThat(p.meses()).hasSize(2);
        assertThat(p.competenciasSemDados()).containsExactly(YearMonth.parse("2026-07"), YearMonth.parse("2026-08"));
        var d = p.meses().getFirst().demonstrativoGestor();
        assertThat(d.publicado().resultado()).isEqualByComparingTo("18903779");
        assertThat(d.diferenca()).isEqualByComparingTo("701253");
        assertThat(d.publicado().receitaExtraordinariaReais()).isEqualByComparingTo("-1125945");
        assertThat(d.publicado().pagamentoReportadoEm()).hasToString("2026-07-15");
        assertThat(p.meses().getFirst().lacunas())
                .contains("SEM_CAIXA_OPERACIONAL_DFC", "SEM_EVENTO_DE_PAGAMENTO_VERIFICADO");
        var i = s.consultar("IRIM11", jun, set);
        assertThat(i.meses()).hasSize(1);
        assertThat(i.meses().getFirst().demonstrativoGestor().cobertura()).isEqualByComparingTo("0.88");
        assertThat(i.competenciasSemDados()).contains(jun);
        assertThat(i.meses().getFirst().lacunas()).contains("SEM_RESERVAS_VERIFICADAS");
        var m = s.consultar("MCCI11", jun, set);
        assertThat(m.meses()).hasSize(3);
        assertThat(m.meses().getLast().lacunas()).contains("SEM_RESERVAS_VERIFICADAS");
        var julho = m.meses().getFirst().demonstrativoGestor().publicado();
        assertThat(julho.ganhoCapitalCreditoReais()).isNull();
        assertThat(julho.fonte().dataReferenciaDocumento()).hasToString("2026-10-28");
        assertThat(m.meses().getLast().demonstrativoGestor().diferenca()).isEqualByComparingTo("-91214");
        var r = s.consultar("RECR11", set, set).meses().getFirst().demonstrativoGestor();
        assertThat(r.publicado().distribuicao()).isEqualByComparingTo("0.6182");
        assertThat(r.publicado().situacaoDistribuicao()).isEqualTo("DISTRIBUICAO_PREVISTA");
        assertThat(r.publicado().resultado()).isNull();
        assertThat(r.cobertura()).isNull();
        for (var par : List.of(List.of("PCIP11", "MCCI11"), List.of("IRIM11", "KNCR11"), List.of("IRIM11", "RECR11"))) {
            assertThat(s.comparar(par, set).situacao()).isEqualTo("BASES_INCOMPATIVEIS");
        }
        assertThat(s.comparar(List.of("RECR11", "HCTR11"), set).situacao()).isEqualTo("DADOS_INSUFICIENTES");
    }

    @Test
    void rotaMensalEntregaNumerosFonteELacunasAosQuatroFundos() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new DividendosFiiPapelController(
                        new DividendosFiiPapel(mapper), mock(ResultadosTrimestraisFii.class)))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                .build();
        var ids = Map.of("PCIP11", 1356052, "MCCI11", 1360873, "IRIM11", 1349876, "RECR11", 1342523);
        for (var e : ids.entrySet()) {
            mvc.perform(get("/api/v1/fundos/papel/" + e.getKey() + "/dividendos")
                            .param("de", "2026-09")
                            .param("ate", "2026-09"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.meses[0].demonstrativoGestor.publicado.fonte.documentoId")
                            .value(e.getValue()))
                    .andExpect(jsonPath("$.meses[0].declaradoNoRelatorio").isEmpty())
                    .andExpect(jsonPath("$.meses[0].porCotaKinea").isEmpty());
        }
        mvc.perform(get("/api/v1/fundos/papel/RECR11/dividendos")
                        .param("de", "2026-09")
                        .param("ate", "2026-09"))
                .andExpect(jsonPath("$.meses[0].demonstrativoGestor.publicado.resultado")
                        .isEmpty())
                .andExpect(jsonPath("$.meses[0].demonstrativoGestor.cobertura").isEmpty());
    }
}
