package br.dev.deolho.fundo.fator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

class IndiceEnsoTest {

    @Test
    void oniLeAAnomaliaEAFaseDeCadaTrimestre() {
        var pontos = IndiceEnso.ler(Recortes.texto("oni.ascii.txt"));
        assertThat(pontos).hasSize(22);
        var primeiro = pontos.getFirst();
        assertThat(primeiro.periodo()).isEqualTo("DJF 2025");
        assertThat(primeiro.referencia()).isEqualTo(LocalDate.of(2025, 1, 1));
        assertThat(primeiro.recorte()).isEmpty();
        assertThat(primeiro.observacoes()).isNull();
        var ultimo = pontos.getLast();
        assertThat(ultimo.periodo()).isEqualTo("SON 2026");
        assertThat(ultimo.referencia()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(ultimo.valor()).isEqualByComparingTo("2.73");
        assertThat(ultimo.rotulo()).isEqualTo("El Niño");
    }

    @Test
    void roniTemTresColunasEAchaAAnomaliaPeloNome() {
        var pontos = IndiceEnso.ler(Recortes.texto("RONI.ascii.txt"));
        assertThat(pontos).hasSize(22);
        assertThat(pontos.getFirst().valor()).isEqualByComparingTo("-1.10");
        assertThat(pontos.getFirst().rotulo()).isEqualTo("La Niña");
        assertThat(pontos.getLast().valor()).isEqualByComparingTo("2.15");
    }

    @Test
    void ndjFicaEmDezembroDoAnoDaLinha() {
        var pontos = IndiceEnso.ler("SEAS YR ANOM\nOND 2026 0.4\nNDJ 2026 -0.2\nDJF 2027 0.0\n");
        assertThat(pontos)
                .extracting(Ponto::referencia)
                .containsExactly(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1));
        assertThat(pontos).extracting(Ponto::rotulo).containsExactly("Neutro", "Neutro", "Neutro");
    }

    @Test
    void recusaCabecalhoSemAsColunas() {
        assertThatThrownBy(() -> IndiceEnso.ler("SEAS YEAR ANOM\nDJF 2025 0.1"))
                .hasMessageContaining("SEAS, YR ou ANOM");
        assertThatThrownBy(() -> IndiceEnso.ler("YR ANOM\n2025 0.1")).hasMessageContaining("SEAS, YR ou ANOM");
        assertThatThrownBy(() -> IndiceEnso.ler("SEAS YR TOTAL\nDJF 2025 0.1"))
                .hasMessageContaining("SEAS, YR ou ANOM");
    }

    @Test
    void recusaTrimestreForaDeSequencia() {
        assertThatThrownBy(() -> IndiceEnso.ler("SEAS YR ANOM\nDJF 2025 0.1\nFMA 2025 0.2"))
                .hasMessageContaining("fora de sequência na linha 3")
                .hasMessageContaining("depois de DJF 2025");
        assertThatThrownBy(() -> IndiceEnso.ler("SEAS YR ANOM\nDJF 2025 0.1\nDJF 2025 0.1"))
                .hasMessageContaining("fora de sequência");
    }

    @Test
    void recusaLinhaComOutroNumeroDeColunasOuSemTrimestre() {
        assertThatThrownBy(() -> IndiceEnso.ler("SEAS YR ANOM\nDJF 2025 25.1 0.1"))
                .hasMessageContaining("Linha 2 com 4 colunas; o cabeçalho tem 3");
        assertThatThrownBy(() -> IndiceEnso.ler("SEAS YR ANOM\n")).hasMessageContaining("sem nenhum trimestre");
        assertThatThrownBy(() -> IndiceEnso.ler("SEAS YR ANOM\nXYZ 2025 0.1"))
                .hasMessageContaining("desconhecido: XYZ");
    }

    @Test
    void faseUsaOLimiarOficialComIgualdade() {
        assertThat(Fase.de(new BigDecimal("0.5"))).isEqualTo(Fase.EL_NINO);
        assertThat(Fase.de(new BigDecimal("0.49"))).isEqualTo(Fase.NEUTRO);
        assertThat(Fase.de(new BigDecimal("-0.5"))).isEqualTo(Fase.LA_NINA);
        assertThat(Fase.de(new BigDecimal("-0.49"))).isEqualTo(Fase.NEUTRO);
        assertThat(Fase.de(BigDecimal.ZERO).nome()).isEqualTo("Neutro");
        assertThat(Fase.EL_NINO.nome()).isEqualTo("El Niño");
        assertThat(Fase.LA_NINA.nome()).isEqualTo("La Niña");
    }

    @Test
    void estacaoPeloMesDoMeio() {
        assertThat(Estacao.mesDoMeio("DJF")).isEqualTo(1);
        assertThat(Estacao.mesDoMeio("NDJ")).isEqualTo(12);
        assertThat(Estacao.codigo(YearMonth.of(2026, 10))).isEqualTo("SON");
        assertThat(Estacao.referencia("JJA", 2026)).isEqualTo(LocalDate.of(2026, 7, 1));
    }
}
