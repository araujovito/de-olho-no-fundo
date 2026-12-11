package br.dev.deolho.fundo.companhia.demonstracoes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.companhia.Formulario;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Com as datas reais da Aegea: DFP 2024 v1 a v3 e DFP 2025 v1 e v2 (docs/itausa-demonstracoes.md). */
class LeiturasTest {
    static final LocalDate EX2024 = LocalDate.of(2024, 12, 31);
    static final LocalDate EX2025 = LocalDate.of(2025, 12, 31);

    static Publicacao dfp(LocalDate ref, int versao, long id, String entrega, Coluna coluna, boolean conteudo) {
        return new Publicacao(Formulario.DFP, ref, versao, id, LocalDate.parse(entrega), coluna, conteudo);
    }

    static final Publicacao DFP24_V1 = dfp(EX2024, 1, 147000, "2025-03-19", Coluna.ULTIMO, false);
    static final Publicacao DFP24_V2 = dfp(EX2024, 2, 147100, "2025-03-20", Coluna.ULTIMO, false);
    static final Publicacao DFP24_V3 = dfp(EX2024, 3, 151964, "2025-09-19", Coluna.ULTIMO, true);
    static final Publicacao DFP25_V1 = dfp(EX2025, 1, 156154, "2026-04-11", Coluna.ULTIMO, false);
    static final Publicacao DFP25_V2_ULTIMO = dfp(EX2025, 2, 156163, "2026-04-13", Coluna.ULTIMO, true);
    static final Publicacao DFP25_V2_PENULTIMO = dfp(EX2025, 2, 156163, "2026-04-13", Coluna.PENULTIMO, true);

    static final LocalDate EX2023 = LocalDate.of(2023, 12, 31);
    static final Publicacao DFP24_V3_PENULTIMO = dfp(EX2024, 3, 151964, "2025-09-19", Coluna.PENULTIMO, true);

    static final List<Leituras.Cobertura> COM_CONTEUDO = List.of(
            new Leituras.Cobertura(DFP24_V3, EX2024),
            new Leituras.Cobertura(DFP24_V3_PENULTIMO, EX2023),
            new Leituras.Cobertura(DFP25_V2_ULTIMO, EX2025),
            new Leituras.Cobertura(DFP25_V2_PENULTIMO, EX2024));
    static final List<Publicacao> SEM_CONTEUDO = List.of(DFP24_V1, DFP24_V2, DFP25_V1);

    @Test
    void ultimaVersaoEAReapresentacao() {
        var c = Leituras.consultar(COM_CONTEUDO, SEM_CONTEUDO, EX2024, null);
        assertThat(c.periodosDisponiveis()).containsExactly(EX2023, EX2024, EX2025);
        assertThat(c.periodo()).isEqualTo(EX2024);
        assertThat(c.posterioresSemContas()).isEmpty();
        assertThat(c.versoes()).containsExactly(DFP24_V1, DFP24_V2, DFP24_V3, DFP25_V2_PENULTIMO);
        assertThat(c.selecionada()).isEqualTo(DFP25_V2_PENULTIMO);
    }

    @Test
    void reapresentacaoDe2025AparecemComoDuasVersoes() {
        var c = Leituras.consultar(COM_CONTEUDO, SEM_CONTEUDO, null, null);
        assertThat(c.periodo()).isEqualTo(EX2025);
        assertThat(c.versoes()).containsExactly(DFP25_V1, DFP25_V2_ULTIMO);
        assertThat(c.selecionada()).isEqualTo(DFP25_V2_ULTIMO);
    }

    @Test
    void corteNaoEnxergaODocumentoEntregueDepois() {
        var c = Leituras.consultar(COM_CONTEUDO, SEM_CONTEUDO, EX2024, LocalDate.of(2026, 1, 1));
        assertThat(c.periodosDisponiveis()).containsExactly(EX2023, EX2024);
        assertThat(c.versoes()).containsExactly(DFP24_V1, DFP24_V2, DFP24_V3);
        assertThat(c.posterioresSemContas()).isEmpty();
        assertThat(c.selecionada()).isEqualTo(DFP24_V3);
        // o dia da entrega conta como entregue
        var noDia = Leituras.consultar(COM_CONTEUDO, SEM_CONTEUDO, EX2024, LocalDate.of(2025, 9, 19));
        assertThat(noDia.selecionada()).isEqualTo(DFP24_V3);
        // na véspera, a vigente seria a v2, sem contas; com outra publicação com contas visível, ela aparece
        var comItr = new java.util.ArrayList<>(COM_CONTEUDO);
        comItr.add(new Leituras.Cobertura(
                new Publicacao(
                        Formulario.ITR,
                        LocalDate.of(2025, 3, 31),
                        1,
                        150000,
                        LocalDate.parse("2025-05-07"),
                        Coluna.PENULTIMO,
                        true),
                EX2024));
        var vespera = Leituras.consultar(comItr, SEM_CONTEUDO, EX2024, LocalDate.of(2025, 9, 18));
        assertThat(vespera.versoes()).extracting(Publicacao::idDocumento).containsExactly(147000L, 147100L, 150000L);
        assertThat(vespera.selecionada().formulario()).isEqualTo(Formulario.ITR);
    }

    @Test
    void entreAsDuasVersoesDe2025AVigenteNaoTemContas() {
        var c = Leituras.consultar(COM_CONTEUDO, SEM_CONTEUDO, null, LocalDate.of(2026, 4, 12));
        assertThat(c.periodosDisponiveis()).containsExactly(EX2023, EX2024, EX2025);
        assertThat(c.periodo()).isEqualTo(EX2025);
        assertThat(c.versoes()).containsExactly(DFP25_V1);
        assertThat(c.selecionada()).isEqualTo(DFP25_V1);
        assertThat(c.posterioresSemContas()).isEmpty();
        // o 2024 dessa data continua o da DFP 2024 v3, a mais recente com valores conhecidos; a v1 da DFP 2025, sem
        // contas, traria 2024 como comparativo (a DFP 2024 traz 2023): ela é devolvida à parte, não selecionada
        var em2024 = Leituras.consultar(COM_CONTEUDO, SEM_CONTEUDO, EX2024, LocalDate.of(2026, 4, 12));
        assertThat(em2024.selecionada()).isEqualTo(DFP24_V3);
        assertThat(em2024.versoes()).containsExactly(DFP24_V1, DFP24_V2, DFP24_V3);
        assertThat(em2024.posterioresSemContas()).containsExactly(DFP25_V1);
        // no dia seguinte, a v2 traz 2024 com contas e é selecionada; a v1 fica antes dela e não vira aviso
        var depois = Leituras.consultar(COM_CONTEUDO, SEM_CONTEUDO, EX2024, LocalDate.of(2026, 4, 13));
        assertThat(depois.selecionada()).isEqualTo(DFP25_V2_PENULTIMO);
        assertThat(depois.posterioresSemContas()).isEmpty();
        // sem o padrão visível (nenhum documento com coluna comparativa), nada é inferido
        var semPadrao = Leituras.consultar(
                List.of(new Leituras.Cobertura(DFP24_V3, EX2024)), SEM_CONTEUDO, EX2024, LocalDate.of(2026, 4, 12));
        assertThat(semPadrao.posterioresSemContas()).isEmpty();
        // um ITR não segue o padrão de uma DFP
        assertThat(Leituras.trariaComoComparativo(
                        COM_CONTEUDO,
                        new Publicacao(
                                Formulario.ITR, EX2025, 1, 1, LocalDate.parse("2026-01-01"), Coluna.ULTIMO, false),
                        EX2024,
                        null))
                .isFalse();
        // nem um documento a outra distância (DFP de 2026 para o período de 2024)
        assertThat(Leituras.trariaComoComparativo(
                        COM_CONTEUDO,
                        dfp(LocalDate.of(2026, 12, 31), 1, 2, "2027-03-01", Coluna.ULTIMO, false),
                        EX2024,
                        null))
                .isFalse();
    }

    @Test
    void nadaVisivel() {
        var c = Leituras.consultar(COM_CONTEUDO, SEM_CONTEUDO, null, LocalDate.of(2020, 1, 1));
        assertThat(c.periodosDisponiveis()).isEmpty();
        assertThat(c.periodo()).isNull();
        assertThat(c.versoes()).isEmpty();
        assertThat(c.selecionada()).isNull();
        var pedido = Leituras.consultar(COM_CONTEUDO, SEM_CONTEUDO, LocalDate.of(2019, 12, 31), null);
        assertThat(pedido.periodo()).isEqualTo(LocalDate.of(2019, 12, 31));
        assertThat(pedido.selecionada()).isNull();
    }

    @Test
    void semContasNaDemonstracaoAVersaoSemConteudoNaoAbrePeriodo() {
        var c = Leituras.consultar(List.of(), SEM_CONTEUDO, null, null);
        assertThat(c.periodosDisponiveis()).isEmpty();
        assertThat(c.selecionada()).isNull();
        // a regra olha só o que é visível no corte: em 19/03/2025 nenhuma versão com contas tinha sido entregue
        var corte = Leituras.consultar(COM_CONTEUDO, SEM_CONTEUDO, null, LocalDate.of(2025, 3, 19));
        assertThat(corte.periodosDisponiveis()).isEmpty();
        assertThat(corte.selecionada()).isNull();
    }

    @Test
    void versaoSemConteudoPrecisaSerDoUltimoESemContas() {
        assertThatThrownBy(() -> Leituras.consultar(COM_CONTEUDO, List.of(DFP24_V3), null, null))
                .hasMessageContaining("publicação sem conteúdo");
        var penultimo = dfp(EX2025, 1, 156154, "2026-04-11", Coluna.PENULTIMO, false);
        assertThatThrownBy(() -> Leituras.consultar(COM_CONTEUDO, List.of(penultimo), null, null))
                .hasMessageContaining("publicação sem conteúdo");
    }

    @Test
    void mesmoDiaVaiPeloNumeroDoDocumento() {
        var v1 = dfp(EX2024, 1, 145000, "2025-02-24", Coluna.ULTIMO, false);
        var v2 = dfp(EX2024, 2, 145010, "2025-02-24", Coluna.ULTIMO, true);
        var c = Leituras.consultar(List.of(new Leituras.Cobertura(v2, EX2024)), List.of(v1), null, null);
        assertThat(c.versoes()).containsExactly(v1, v2);
        assertThat(c.selecionada()).isEqualTo(v2);
        assertThat(Publicacao.ORDEM.compare(v1, v2)).isNegative();
        var mesmoDoc = dfp(EX2024, 3, 145010, "2025-02-24", Coluna.ULTIMO, true);
        assertThat(Publicacao.ORDEM.compare(v2, mesmoDoc)).isNegative();
        var penultimo = dfp(EX2024, 2, 145010, "2025-02-24", Coluna.PENULTIMO, true);
        assertThat(Publicacao.ORDEM.compare(v2, penultimo)).isNegative();
    }

    @Test
    void visibilidade() {
        assertThat(DFP24_V3.visivelEm(null)).isTrue();
        assertThat(DFP24_V3.visivelEm(LocalDate.of(2025, 9, 19))).isTrue();
        assertThat(DFP24_V3.visivelEm(LocalDate.of(2025, 9, 18))).isFalse();
    }
}
