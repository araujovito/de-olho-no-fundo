package br.dev.deolho.fundo.companhia.demonstracoes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.Formulario;
import org.junit.jupiter.api.Test;

class QuadroTest {
    @Test
    void nomesDosArquivos() {
        assertThat(Quadro.DFC_MI.arquivo(Formulario.ITR, Base.CONSOLIDADO, 2026))
                .isEqualTo("itr_cia_aberta_DFC_MI_con_2026.csv");
        assertThat(Quadro.DMPL.arquivo(Formulario.DFP, Base.INDIVIDUAL, 2021))
                .isEqualTo("dfp_cia_aberta_DMPL_ind_2021.csv");
    }

    @Test
    void saldosEFluxos() {
        assertThat(Quadro.BPA.temInicio()).isFalse();
        assertThat(Quadro.BPP.temInicio()).isFalse();
        for (var q : new Quadro[] {Quadro.DRE, Quadro.DRA, Quadro.DFC_MD, Quadro.DFC_MI, Quadro.DMPL, Quadro.DVA})
            assertThat(q.temInicio()).as(q.name()).isTrue();
        for (var q : Quadro.values()) assertThat(q.temColunaDf()).as(q.name()).isEqualTo(q == Quadro.DMPL);
        assertThat(Quadro.DVA.nome()).isEqualTo("Demonstração do Valor Adicionado");
    }

    @Test
    void parametros() {
        assertThat(Quadro.doParametro("dre")).isEqualTo(Quadro.DRE);
        assertThat(Quadro.doParametro(" dfc-mi ")).isEqualTo(Quadro.DFC_MI);
        assertThat(Quadro.doParametro("DFC_MD")).isEqualTo(Quadro.DFC_MD);
        assertThatThrownBy(() -> Quadro.doParametro("DOAR")).hasMessage("demonstração desconhecida: DOAR");
        assertThatThrownBy(() -> Quadro.doParametro(null)).hasMessage("demonstração não informada");
        assertThat(Quadro.escopo("ind")).isEqualTo(Base.INDIVIDUAL);
        assertThat(Quadro.escopo("Individual")).isEqualTo(Base.INDIVIDUAL);
        assertThat(Quadro.escopo(" CON")).isEqualTo(Base.CONSOLIDADO);
        assertThat(Quadro.escopo("consolidado")).isEqualTo(Base.CONSOLIDADO);
        assertThatThrownBy(() -> Quadro.escopo("ambos")).hasMessage("escopo desconhecido: ambos");
        assertThatThrownBy(() -> Quadro.escopo(null)).hasMessage("escopo não informado");
    }

    @Test
    void coluna() {
        assertThat(Coluna.de("ÚLTIMO")).isEqualTo(Coluna.ULTIMO);
        assertThat(Coluna.de("PENÚLTIMO")).isEqualTo(Coluna.PENULTIMO);
        assertThatThrownBy(() -> Coluna.de("ANTEPENÚLTIMO")).hasMessage("ORDEM_EXERC desconhecida: ANTEPENÚLTIMO");
    }
}
