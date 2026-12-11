package br.dev.deolho.fundo.companhia.demonstracoes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.Escala;
import br.dev.deolho.fundo.companhia.Formulario;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LeitorContasTest {
    static final String ITAUSA = "61532644000115";
    static final String CAB_DRE = "CNPJ_CIA;DT_REFER;VERSAO;DENOM_CIA;CD_CVM;GRUPO_DFP;MOEDA;ESCALA_MOEDA;ORDEM_EXERC;"
            + "DT_INI_EXERC;DT_FIM_EXERC;CD_CONTA;DS_CONTA;VL_CONTA;ST_CONTA_FIXA";
    static final String CAB_BPA = "CNPJ_CIA;DT_REFER;VERSAO;DENOM_CIA;CD_CVM;GRUPO_DFP;MOEDA;ESCALA_MOEDA;ORDEM_EXERC;"
            + "DT_FIM_EXERC;CD_CONTA;DS_CONTA;VL_CONTA;ST_CONTA_FIXA";
    static final String CAB_DMPL = "CNPJ_CIA;DT_REFER;VERSAO;DENOM_CIA;CD_CVM;GRUPO_DFP;MOEDA;ESCALA_MOEDA;"
            + "ORDEM_EXERC;DT_INI_EXERC;DT_FIM_EXERC;COLUNA_DF;CD_CONTA;DS_CONTA;VL_CONTA;ST_CONTA_FIXA";
    /** Linha 184179 do itr_cia_aberta_DRE_ind_2026.csv da CVM: a equivalência do 3T26 da Itaúsa. */
    static final String EQUIVALENCIA_3T26 = "61.532.644/0001-15;2026-09-30;1;ITAÚSA S.A.;007617;DF Individual - "
            + "Demonstração do Resultado;REAL;MIL;ÚLTIMO;2026-07-01;2026-09-30;3.04.06;Resultado de Equivalência "
            + "Patrimonial;4910000.0000000000;S";

    static LeitorContas dre() {
        return LeitorContas.para(
                Formulario.ITR,
                Quadro.DRE,
                Base.INDIVIDUAL,
                "itr_cia_aberta_DRE_ind_2026.csv",
                CAB_DRE,
                Set.of(ITAUSA));
    }

    static String dre(String ordem, String inicio, String fim, String moeda, String escala, String fixa) {
        return "61.532.644/0001-15;2026-09-30;1;ITAÚSA S.A.;007617;DF;" + moeda + ";" + escala + ";" + ordem + ";"
                + inicio + ";" + fim + ";3.04.06;Equivalência;10.5;" + fixa;
    }

    @Test
    void leLinhaRealDaEquivalencia() {
        var c = dre().ler(184179, EQUIVALENCIA_3T26);
        assertThat(c.cnpj()).isEqualTo(ITAUSA);
        assertThat(c.arquivo()).isEqualTo("itr_cia_aberta_DRE_ind_2026.csv");
        assertThat(c.linha()).isEqualTo(184179);
        assertThat(c.formulario()).isEqualTo(Formulario.ITR);
        assertThat(c.quadro()).isEqualTo(Quadro.DRE);
        assertThat(c.base()).isEqualTo(Base.INDIVIDUAL);
        assertThat(c.dataReferencia()).isEqualTo(LocalDate.of(2026, 9, 30));
        assertThat(c.versao()).isEqualTo(1);
        assertThat(c.coluna()).isEqualTo(Coluna.ULTIMO);
        assertThat(c.inicio()).isEqualTo(LocalDate.of(2026, 7, 1));
        assertThat(c.fim()).isEqualTo(LocalDate.of(2026, 9, 30));
        assertThat(c.colunaDf()).isNull();
        assertThat(c.codigo()).isEqualTo("3.04.06");
        assertThat(c.descricao()).isEqualTo("Resultado de Equivalência Patrimonial");
        assertThat(c.valor()).isEqualByComparingTo("4910000");
        assertThat(c.escala()).isEqualTo(Escala.MIL);
        assertThat(c.valorEmReais()).isEqualByComparingTo(new BigDecimal("4910000000"));
        assertThat(c.contaFixa()).isTrue();
        assertThat(c.documento().versao()).isEqualTo(1);
    }

    @Test
    void outraCompanhiaELinhaVaziaFicamDeFora() {
        var outra = EQUIVALENCIA_3T26.replace("61.532.644/0001-15", "33.000.167/0001-01");
        assertThat(dre().ler(2, outra)).isNull();
        assertThat(dre().ler(2, "")).isNull();
        // CNPJ inválido também não é das pedidas
        assertThat(dre().ler(2, EQUIVALENCIA_3T26.replace("61.532.644/0001-15", "61.532.644/0001-16")))
                .isNull();
    }

    @Test
    void penultimoComFimAnteriorEContaNaoFixa() {
        var c = dre().ler(3, dre("PENÚLTIMO", "2025-07-01", "2025-09-30", "REAL", "UNIDADE", "N"));
        assertThat(c.coluna()).isEqualTo(Coluna.PENULTIMO);
        assertThat(c.fim()).isEqualTo(LocalDate.of(2025, 9, 30));
        assertThat(c.escala()).isEqualTo(Escala.UNIDADE);
        assertThat(c.valorEmReais()).isEqualByComparingTo("10.5");
        assertThat(c.contaFixa()).isFalse();
    }

    @Test
    void recusaLinhasForaDaRegra() {
        assertRecusa(dre("ULTIMO", "2026-07-01", "2026-09-30", "REAL", "MIL", "S"), "ORDEM_EXERC");
        // "ÚLTIMO" lido com a decodificação errada
        assertRecusa(dre("ÃšLTIMO", "2026-07-01", "2026-09-30", "REAL", "MIL", "S"), "ORDEM_EXERC");
        assertRecusa(dre("ÚLTIMO", "2026-07-01", "2026-09-30", "DOLAR", "MIL", "S"), "moeda");
        assertRecusa(dre("ÚLTIMO", "2026-07-01", "2026-09-30", "REAL", "MILHAO", "S"), "Escala");
        assertRecusa(dre("ÚLTIMO", "2026-07-01", "2026-09-30", "REAL", "MIL", "X"), "ST_CONTA_FIXA");
        assertRecusa(dre("ÚLTIMO", "2026-07-01", "2026-09-29", "REAL", "MIL", "S"), "ÚLTIMO diferente");
        assertRecusa(dre("PENÚLTIMO", "2026-07-01", "2026-09-30", "REAL", "MIL", "S"), "PENÚLTIMO não é anterior");
        assertRecusa(dre("PENÚLTIMO", "2026-07-01", "2026-10-30", "REAL", "MIL", "S"), "PENÚLTIMO não é anterior");
        assertRecusa(dre("ÚLTIMO", "2026-09-30", "2026-09-30", "REAL", "MIL", "S"), "DT_INI_EXERC");
        assertRecusa(dre("ÚLTIMO", "2026-10-01", "2026-09-30", "REAL", "MIL", "S"), "DT_INI_EXERC");
        assertRecusa(EQUIVALENCIA_3T26.replace(";1;ITAÚSA", ";0;ITAÚSA"), "versão inválida");
        assertRecusa(EQUIVALENCIA_3T26.replace("3.04.06", "3.04.x"), "CD_CONTA");
        assertRecusa(EQUIVALENCIA_3T26.replace("3.04.06", "3.04."), "CD_CONTA");
        assertRecusa(EQUIVALENCIA_3T26.replace("4910000.0000000000", "n/d"), "Linha 9 de");
        assertRecusa(EQUIVALENCIA_3T26 + ";extra", "tem 16 colunas");
        // a contagem de colunas vale para qualquer linha, mesmo de outra companhia
        assertThatThrownBy(() -> dre().ler(9, "33.000.167/0001-01;2026-09-30"))
                .hasMessageContaining("Linha 9 de itr_cia_aberta_DRE_ind_2026.csv tem 2 colunas");
    }

    private static void assertRecusa(String linha, String trecho) {
        assertThatThrownBy(() -> dre().ler(9, linha))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Linha 9 de itr_cia_aberta_DRE_ind_2026.csv")
                .hasMessageContaining(trecho);
    }

    @Test
    void balancoNaoTemInicio() {
        var leitor = LeitorContas.para(Formulario.DFP, Quadro.BPA, Base.CONSOLIDADO, "a.csv", CAB_BPA, Set.of(ITAUSA));
        var c = leitor.ler(
                2,
                "61.532.644/0001-15;2025-12-31;2;ITAÚSA S.A.;007617;DF;REAL;MIL;ÚLTIMO;2025-12-31;1;Ativo Total;"
                        + "100;S");
        assertThat(c.inicio()).isNull();
        assertThat(c.versao()).isEqualTo(2);
        assertThat(c.formulario()).isEqualTo(Formulario.DFP);
        // a DRE exige DT_INI_EXERC no cabeçalho
        assertThatThrownBy(() -> LeitorContas.para(
                        Formulario.DFP, Quadro.DRE, Base.CONSOLIDADO, "b.csv", CAB_BPA, Set.of(ITAUSA)))
                .hasMessage("Cabeçalho de b.csv sem a coluna DT_INI_EXERC");
    }

    @Test
    void dmplTemComponente() {
        var leitor = LeitorContas.para(Formulario.ITR, Quadro.DMPL, Base.INDIVIDUAL, "d.csv", CAB_DMPL, Set.of(ITAUSA));
        var c = leitor.ler(
                5,
                "61.532.644/0001-15;2026-09-30;1;ITAÚSA S.A.;007617;DF;REAL;MIL;ÚLTIMO;2026-01-01;2026-09-30;"
                        + "Reservas de Lucro;5.01;Saldos Iniciais;10945000.0000000000;S");
        assertThat(c.colunaDf()).isEqualTo("Reservas de Lucro");
        assertThatThrownBy(() -> leitor.ler(
                        6,
                        "61.532.644/0001-15;2026-09-30;1;ITAÚSA S.A.;007617;DF;REAL;MIL;ÚLTIMO;2026-01-01;2026-09-30;"
                                + " ;5.01;Saldos Iniciais;1;S"))
                .hasMessageContaining("COLUNA_DF vazia");
        assertThatThrownBy(() -> LeitorContas.para(
                        Formulario.ITR, Quadro.DMPL, Base.INDIVIDUAL, "d.csv", CAB_DRE, Set.of(ITAUSA)))
                .hasMessageContaining("sem a coluna COLUNA_DF");
    }

    @Test
    void cabecalho() {
        // BOM no início é aceito
        assertThat(LeitorContas.para(
                                Formulario.ITR, Quadro.DRE, Base.INDIVIDUAL, "x.csv", "﻿" + CAB_DRE, Set.of(ITAUSA))
                        .ler(2, EQUIVALENCIA_3T26))
                .isNotNull();
        assertThatThrownBy(() -> LeitorContas.para(Formulario.ITR, Quadro.DRE, Base.INDIVIDUAL, "x.csv", " ", Set.of()))
                .hasMessage("CSV vazio: x.csv");
        assertThatThrownBy(
                        () -> LeitorContas.para(Formulario.ITR, Quadro.DRE, Base.INDIVIDUAL, "x.csv", null, Set.of()))
                .hasMessage("CSV vazio: x.csv");
        assertThatThrownBy(() -> LeitorContas.para(
                        Formulario.ITR, Quadro.DRE, Base.INDIVIDUAL, "x.csv", CAB_DRE + ";VERSAO", Set.of()))
                .hasMessage("Coluna repetida em x.csv: VERSAO");
    }

    @Test
    void separarMantemCamposVazios() {
        assertThat(LeitorContas.separar("a;;b;")).containsExactly("a", "", "b", "");
        assertThat(LeitorContas.separar("")).containsExactly("");
        assertThat(LeitorContas.separar(";a")).containsExactly("", "a");
    }
}
