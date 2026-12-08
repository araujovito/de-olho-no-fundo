package br.dev.deolho.fundo.dossie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ClassificacaoTest {
    private static final String CAB = Classificacao.CABECALHO + "\n";

    @Test
    void leTipoDatasRecorteEObservacaoEPulaComentarios() {
        var lista = Classificacao.ler(CAB
                + "# comentário\n\n"
                + "dacalda;1390449;1;resgate_antecipado;2026-11-24;;o Resgate;Anunciado\r\n"
                + "leal;1350030;2;nao_pagamento;;2026-09-30; ; \n"
                + "x;5;1;-;;;;Pauta de assembleia\n");
        assertThat(lista).hasSize(3);
        var r = lista.getFirst();
        assertThat(r.chave()).isEqualTo("dacalda");
        assertThat(r.documentoId()).isEqualTo(1390449);
        assertThat(r.ordem()).isEqualTo(1);
        assertThat(r.tipo()).isEqualTo(TipoEvento.RESGATE_ANTECIPADO);
        assertThat(r.dataFato()).isEqualTo(LocalDate.of(2026, 11, 24));
        assertThat(r.dataBase()).isNull();
        assertThat(r.recorte()).isEqualTo("o Resgate");
        assertThat(r.observacao()).isEqualTo("Anunciado");
        assertThat(r.semEvento()).isFalse();
        var leal = lista.get(1);
        assertThat(leal.ordem()).isEqualTo(2);
        assertThat(leal.dataBase()).isEqualTo(LocalDate.of(2026, 9, 30));
        assertThat(leal.recorte()).isNull();
        assertThat(leal.observacao()).isNull();
        assertThat(lista.get(2).semEvento()).isTrue();
        assertThat(lista.get(2).tipo()).isNull();
    }

    @Test
    void recusaCabecalhoColunasOrdemETrechoSemMotivo() {
        assertThatThrownBy(() -> Classificacao.ler("a;b\n")).hasMessageContaining("Cabeçalho");
        assertThatThrownBy(() -> Classificacao.ler(CAB + "a;1;1;waiver;;;\n")).hasMessageContaining("Linha 2 com 7");
        assertThatThrownBy(() -> Classificacao.ler(CAB + "a;1;0;waiver;;;;\n")).hasMessageContaining("Ordem");
        assertThatThrownBy(() -> Classificacao.ler(CAB + "a;1;1;-;;;;\n")).hasMessageContaining("motivo");
        assertThatThrownBy(() -> Classificacao.ler(CAB + "a;1;1;-;;;; \n")).hasMessageContaining("motivo");
        assertThatThrownBy(() -> Classificacao.ler(CAB + "a;1;1;outro;;;;x\n")).hasMessageContaining("desconhecido");
    }

    @Test
    void aClassificacaoVersionadaLeSemErro() {
        var lista = Classificacao.ler(Recortes.classificacao());
        assertThat(lista).isNotEmpty();
        assertThat(lista).allMatch(c -> c.semEvento() || c.tipo() != null);
    }

    @Test
    void tiposDeEvento() {
        assertThat(TipoEvento.de("waiver")).isEqualTo(TipoEvento.WAIVER);
        assertThat(TipoEvento.WAIVER.codigo()).isEqualTo("waiver");
        assertThat(TipoEvento.EM_ATRASO.rotulo()).isEqualTo("Em atraso (Informe Mensal)");
        assertThatThrownBy(() -> TipoEvento.de("perda")).hasMessageContaining("desconhecido: perda");
        assertThat(TipoEvento.daSituacao("Adimplente")).isEqualTo(TipoEvento.ADIMPLENTE_INFORMADO);
        assertThat(TipoEvento.daSituacao(" Em atraso ")).isEqualTo(TipoEvento.EM_ATRASO);
        assertThatThrownBy(() -> TipoEvento.daSituacao("Inadimplente")).hasMessageContaining("não prevista");
        assertThatThrownBy(() -> TipoEvento.daSituacao(null)).hasMessageContaining("não prevista");
    }
}
