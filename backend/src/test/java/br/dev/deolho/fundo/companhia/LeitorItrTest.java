package br.dev.deolho.fundo.companhia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** A leitura do ITR: mesmo leitor da DFP, com o período de cada linha conferido. */
class LeitorItrTest {
    private static final String CABECALHO_BPA =
            "CNPJ_CIA;DT_REFER;VERSAO;DENOM_CIA;CD_CVM;GRUPO_DFP;MOEDA;ESCALA_MOEDA;ORDEM_EXERC;DT_FIM_EXERC;CD_CONTA;DS_CONTA;VL_CONTA;ST_CONTA_FIXA\r\n";
    private static final String CABECALHO_DRE =
            "CNPJ_CIA;DT_REFER;VERSAO;DENOM_CIA;CD_CVM;GRUPO_DFP;MOEDA;ESCALA_MOEDA;ORDEM_EXERC;DT_INI_EXERC;DT_FIM_EXERC;CD_CONTA;DS_CONTA;VL_CONTA;ST_CONTA_FIXA\r\n";
    private static final Set<String> PETROBRAS = Set.of(Recorte.PETROBRAS);

    private static String bpa(String fim) {
        return CABECALHO_BPA + "33.000.167/0001-01;2025-09-30;1;PETROBRAS;009512;DF Consolidado - BPA;REAL;MIL;ÚLTIMO;"
                + fim + ";1;Ativo Total;1212038000.0000000000;S\r\n";
    }

    private static String dre(String ordem, String inicio, String fim) {
        return CABECALHO_DRE + "33.000.167/0001-01;2025-09-30;1;PETROBRAS;009512;DF Consolidado - DRE;REAL;MIL;" + ordem
                + ";" + inicio + ";" + fim + ";3.01;Receita de Venda de Bens e/ou Serviços;127906000.0000000000;S\r\n";
    }

    @Test
    void nomesDosArquivosDosDoisFormularios() {
        assertThat(Formulario.ITR.zip(2025)).isEqualTo("itr_cia_aberta_2025.zip");
        assertThat(Formulario.DFP.zip(2024)).isEqualTo("dfp_cia_aberta_2024.zip");
        assertThat(Formulario.ITR.arquivoIndice(2026)).isEqualTo("itr_cia_aberta_2026.csv");
        assertThat(Formulario.ITR.arquivo(Demonstracao.DRE, Base.INDIVIDUAL, 2025))
                .isEqualTo("itr_cia_aberta_DRE_ind_2025.csv");
        assertThat(Demonstracao.BPP.arquivo(Base.CONSOLIDADO, 2023)).isEqualTo("dfp_cia_aberta_BPP_con_2023.csv");
        assertThat(Formulario.ITR.comArtigo()).isEqualTo("O ITR");
        assertThat(Formulario.DFP.comArtigo()).isEqualTo("A DFP");
    }

    @Test
    void indiceDoRecorteComDuasVersoesDoMesmoTrimestre() {
        var entregas = LeitorDfp.lerIndice(
                Formulario.ITR,
                "itr_cia_aberta_2025.csv",
                Recorte.texto("itr_cia_aberta_2025.csv"),
                Set.of(Recorte.PETROBRAS, Recorte.BRADESCO));
        assertThat(entregas).hasSize(7);
        var segundoTrimestre = entregas.stream()
                .filter(e ->
                        e.cnpj().equals(Recorte.PETROBRAS) && e.dataReferencia().equals(LocalDate.of(2025, 6, 30)))
                .toList();
        assertThat(segundoTrimestre).extracting(EntregaDfp::versao).containsExactly(1, 2);
        assertThat(segundoTrimestre.get(1))
                .isEqualTo(new EntregaDfp(
                        Recorte.PETROBRAS,
                        LocalDate.of(2025, 6, 30),
                        2,
                        "PETROLEO BRASILEIRO S.A. PETROBRAS",
                        "009512",
                        150784,
                        LocalDate.of(2025, 8, 7),
                        "http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=150784",
                        "itr_cia_aberta_2025.csv",
                        8));
    }

    @Test
    void indiceDoItrRecusaOutraCategoria() {
        var texto = "CNPJ_CIA;DT_REFER;VERSAO;DENOM_CIA;CD_CVM;CATEG_DOC;ID_DOC;DT_RECEB;LINK_DOC\r\n"
                + "33.000.167/0001-01;2025-09-30;1;PETROBRAS;009512;DFP;1;2025-11-06;http://x\r\n";
        assertThatThrownBy(() -> LeitorDfp.lerIndice(Formulario.ITR, "i.csv", texto, PETROBRAS))
                .hasMessage("Linha 2 de i.csv: CATEG_DOC não é ITR");
        assertThat(LeitorDfp.lerIndice(Formulario.DFP, "i.csv", texto, PETROBRAS))
                .hasSize(1);
    }

    @Test
    void demonstracoesDoRecorteComOPeriodoDaDre() {
        var dre = LeitorDfp.lerDemonstracao(
                Formulario.ITR,
                "itr_cia_aberta_DRE_con_2025.csv",
                Recorte.texto("itr_cia_aberta_DRE_con_2025.csv"),
                Demonstracao.DRE,
                Base.CONSOLIDADO,
                PETROBRAS);
        // só ÚLTIMO e até o nível 3: a 3.01.01 e as linhas PENÚLTIMO do recorte ficam de fora
        assertThat(dre).allSatisfy(l -> {
            assertThat(LinhaDfp.nivel(l.codigoConta())).isLessThanOrEqualTo(3);
            assertThat(l.inicioPeriodo()).isNotNull();
        });
        var receitas = dre.stream()
                .filter(l ->
                        l.codigoConta().equals("3.01") && l.dataReferencia().equals(LocalDate.of(2025, 9, 30)))
                .toList();
        assertThat(receitas)
                .extracting(LinhaDfp::inicioPeriodo)
                .containsExactly(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 7, 1));
        assertThat(receitas.get(1).linha()).isEqualTo(92);
        assertThat(receitas.get(1).valor()).isEqualTo(new BigDecimal("127906000.0000000000"));

        var bpa = LeitorDfp.lerDemonstracao(
                Formulario.ITR,
                "itr_cia_aberta_BPA_con_2025.csv",
                Recorte.texto("itr_cia_aberta_BPA_con_2025.csv"),
                Demonstracao.BPA,
                Base.CONSOLIDADO,
                PETROBRAS);
        assertThat(bpa).allSatisfy(l -> assertThat(l.inicioPeriodo()).isNull());
        assertThat(bpa.stream().filter(l -> l.codigoConta().equals("1")))
                .extracting(LinhaDfp::linha)
                .contains(35);
    }

    @Test
    void linhaQueNaoTerminaNaDataDeReferenciaRecusaOArquivo() {
        assertThat(LeitorDfp.lerDemonstracao(
                        Formulario.ITR, "b.csv", bpa("2025-09-30"), Demonstracao.BPA, Base.CONSOLIDADO, PETROBRAS))
                .singleElement()
                .satisfies(l -> assertThat(l.inicioPeriodo()).isNull());
        assertThatThrownBy(() -> LeitorDfp.lerDemonstracao(
                        Formulario.ITR, "b.csv", bpa("2025-06-30"), Demonstracao.BPA, Base.CONSOLIDADO, PETROBRAS))
                .hasMessage("Linha 2 de b.csv: DT_FIM_EXERC diferente de DT_REFER");
        assertThatThrownBy(() -> LeitorDfp.lerDemonstracao(
                        Formulario.ITR,
                        "d.csv",
                        dre("ÚLTIMO", "2025-07-01", "2025-10-31"),
                        Demonstracao.DRE,
                        Base.CONSOLIDADO,
                        PETROBRAS))
                .hasMessage("Linha 2 de d.csv: DT_FIM_EXERC diferente de DT_REFER");
        // na DFP a coluna não é conferida (o leitor da DFP é o de antes)
        assertThat(LeitorDfp.lerDemonstracao(
                        Formulario.DFP, "b.csv", bpa("2025-06-30"), Demonstracao.BPA, Base.CONSOLIDADO, PETROBRAS))
                .hasSize(1);
        // PENÚLTIMO e fora do universo não são conferidos
        assertThat(LeitorDfp.lerDemonstracao(
                        Formulario.ITR,
                        "d.csv",
                        dre("PENÚLTIMO", "x", "y"),
                        Demonstracao.DRE,
                        Base.CONSOLIDADO,
                        PETROBRAS))
                .isEmpty();
        assertThat(LeitorDfp.lerDemonstracao(
                        Formulario.ITR, "d.csv", dre("ÚLTIMO", "x", "y"), Demonstracao.DRE, Base.CONSOLIDADO, Set.of()))
                .isEmpty();
    }

    @Test
    void inicioDoPeriodoTemDeSerAnteriorAReferencia() {
        assertThat(LeitorDfp.lerDemonstracao(
                        Formulario.ITR,
                        "d.csv",
                        dre("ÚLTIMO", "2025-09-29", "2025-09-30"),
                        Demonstracao.DRE,
                        Base.CONSOLIDADO,
                        PETROBRAS))
                .singleElement()
                .satisfies(l -> assertThat(l.inicioPeriodo()).isEqualTo(LocalDate.of(2025, 9, 29)));
        assertThatThrownBy(() -> LeitorDfp.lerDemonstracao(
                        Formulario.ITR,
                        "d.csv",
                        dre("ÚLTIMO", "2025-09-30", "2025-09-30"),
                        Demonstracao.DRE,
                        Base.CONSOLIDADO,
                        PETROBRAS))
                .hasMessage("Linha 2 de d.csv: DT_INI_EXERC não é anterior a DT_REFER");
        assertThatThrownBy(() -> LeitorDfp.lerDemonstracao(
                        Formulario.ITR,
                        "d.csv",
                        dre("ÚLTIMO", "01/07/2025", "2025-09-30"),
                        Demonstracao.DRE,
                        Base.CONSOLIDADO,
                        PETROBRAS))
                .hasMessageStartingWith("Linha 2 de d.csv");
    }

    @Test
    void itrSemAsColunasDoPeriodoRecusaOArquivo() {
        // o BPA do ITR sem DT_FIM_EXERC; a DRE sem DT_INI_EXERC
        var semFim = bpa("2025-09-30").replace(";DT_FIM_EXERC", ";OUTRA");
        assertThatThrownBy(() -> LeitorDfp.lerDemonstracao(
                        Formulario.ITR, "b.csv", semFim, Demonstracao.BPA, Base.CONSOLIDADO, PETROBRAS))
                .hasMessage("Cabeçalho de b.csv sem a coluna DT_FIM_EXERC");
        var semInicio = dre("ÚLTIMO", "2025-07-01", "2025-09-30").replace(";DT_INI_EXERC", ";OUTRA");
        assertThatThrownBy(() -> LeitorDfp.lerDemonstracao(
                        Formulario.ITR, "d.csv", semInicio, Demonstracao.DRE, Base.CONSOLIDADO, PETROBRAS))
                .hasMessage("Cabeçalho de d.csv sem a coluna DT_INI_EXERC");
        // o BPA não precisa de DT_INI_EXERC
        assertThat(LeitorDfp.COLUNAS_BALANCO_ITR).doesNotContain("DT_INI_EXERC");
        // a DFP não exige as colunas do período
        assertThat(LeitorDfp.lerDemonstracao(
                        Formulario.DFP, "b.csv", semFim, Demonstracao.BPA, Base.CONSOLIDADO, PETROBRAS))
                .hasSize(1);
        assertThat(LeitorDfp.lerDemonstracao(
                        Formulario.DFP, "d.csv", semInicio, Demonstracao.DRE, Base.CONSOLIDADO, PETROBRAS))
                .singleElement()
                .satisfies(l -> assertThat(l.inicioPeriodo()).isNull());
    }
}
