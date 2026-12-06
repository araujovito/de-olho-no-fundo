package br.dev.deolho.fundo.companhia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LeitorDfpTest {
    private static final String CABECALHO_BPA =
            "CNPJ_CIA;DT_REFER;VERSAO;DENOM_CIA;CD_CVM;GRUPO_DFP;MOEDA;ESCALA_MOEDA;ORDEM_EXERC;DT_FIM_EXERC;CD_CONTA;DS_CONTA;VL_CONTA;ST_CONTA_FIXA\r\n";
    private static final String CABECALHO_INDICE =
            "CNPJ_CIA;DT_REFER;VERSAO;DENOM_CIA;CD_CVM;CATEG_DOC;ID_DOC;DT_RECEB;LINK_DOC\r\n";
    private static final Set<String> PETROBRAS = Set.of(Recorte.PETROBRAS);

    private static String bpa(String moeda, String escala, String ordem, String conta, String fixa) {
        return CABECALHO_BPA + "33.000.167/0001-01;2025-12-31;1;PETROBRAS;009512;DF Consolidado - BPA;" + moeda + ";"
                + escala + ";" + ordem + ";2025-12-31;" + conta + ";Ativo Total;1223389000.0000000000;" + fixa + "\r\n";
    }

    private static String indice(String linha) {
        return CABECALHO_INDICE + linha + "\r\n";
    }

    @Test
    void indiceDoRecorteSoComOUniverso() {
        var entregas = LeitorDfp.lerIndice(
                "dfp_cia_aberta_2025.csv", Recorte.texto("dfp_cia_aberta_2025.csv"), Recorte.UNIVERSO);
        // o Banco Votorantim (fora do universo) está no recorte, com duas linhas para a mesma versão
        assertThat(entregas).extracting(EntregaDfp::cnpj).doesNotContain("59588111000103");
        var petrobras = entregas.stream()
                .filter(e -> e.cnpj().equals(Recorte.PETROBRAS))
                .findFirst()
                .orElseThrow();
        assertThat(petrobras)
                .isEqualTo(new EntregaDfp(
                        Recorte.PETROBRAS,
                        LocalDate.of(2025, 12, 31),
                        1,
                        "PETROLEO BRASILEIRO S.A. PETROBRAS",
                        "009512",
                        155122,
                        LocalDate.of(2026, 3, 5),
                        "http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=155122",
                        "dfp_cia_aberta_2025.csv",
                        3));
        assertThat(petrobras.chave()).isEqualTo(new EntregaDfp.Chave(Recorte.PETROBRAS, LocalDate.of(2025, 12, 31), 1));
        assertThat(LeitorDfp.arquivoIndice(2025)).isEqualTo("dfp_cia_aberta_2025.csv");
    }

    @Test
    void indiceRecusaLinhaInvalidaDoUniverso() {
        var base = "33.000.167/0001-01;2025-12-31;%s;PETROBRAS;009512;%s;155122;%s;%s";
        String link = "http://www.rad.cvm.gov.br/x";
        assertThatThrownBy(() ->
                        LeitorDfp.lerIndice("i.csv", indice(base.formatted("1", "ITR", "2026-03-05", link)), PETROBRAS))
                .hasMessage("Linha 2 de i.csv: CATEG_DOC não é DFP");
        assertThatThrownBy(() ->
                        LeitorDfp.lerIndice("i.csv", indice(base.formatted("0", "DFP", "2026-03-05", link)), PETROBRAS))
                .hasMessageContaining("versão, data de entrega ou link inválidos");
        assertThatThrownBy(() ->
                        LeitorDfp.lerIndice("i.csv", indice(base.formatted("1", "DFP", "2025-12-30", link)), PETROBRAS))
                .hasMessageContaining("versão, data de entrega ou link inválidos");
        assertThatThrownBy(() -> LeitorDfp.lerIndice(
                        "i.csv", indice(base.formatted("1", "DFP", "2026-03-05", "ftp://x")), PETROBRAS))
                .hasMessageContaining("versão, data de entrega ou link inválidos");
        assertThatThrownBy(() ->
                        LeitorDfp.lerIndice("i.csv", indice(base.formatted("1", "DFP", "05/03/2026", link)), PETROBRAS))
                .hasMessageStartingWith("Linha 2 de i.csv");
        // entrega no próprio dia de referência é aceita; fora do universo nada é conferido
        assertThat(LeitorDfp.lerIndice("i.csv", indice(base.formatted("1", "DFP", "2025-12-31", link)), PETROBRAS))
                .hasSize(1);
        assertThat(LeitorDfp.lerIndice("i.csv", indice(base.formatted("x", "ITR", "x", "x")), Set.of()))
                .isEmpty();
    }

    @Test
    void demonstracaoDoRecorteSoUltimoNivelAteTresEUniverso() {
        var nome = "dfp_cia_aberta_BPA_con_2025.csv";
        var linhas = LeitorDfp.lerDemonstracao(
                nome, Recorte.texto(nome), Demonstracao.BPA, Base.CONSOLIDADO, Recorte.UNIVERSO);
        assertThat(linhas).allSatisfy(l -> {
            assertThat(LinhaDfp.nivel(l.codigoConta())).isLessThanOrEqualTo(3);
            assertThat(Recorte.UNIVERSO).contains(l.cnpj());
        });
        var ativo = linhas.stream()
                .filter(l ->
                        l.cnpj().equals(Recorte.PETROBRAS) && l.codigoConta().equals("1"))
                .toList();
        // a linha 19 é o PENÚLTIMO (2024) e fica de fora
        assertThat(ativo)
                .singleElement()
                .isEqualTo(new LinhaDfp(
                        nome,
                        20,
                        Demonstracao.BPA,
                        Base.CONSOLIDADO,
                        Recorte.PETROBRAS,
                        LocalDate.of(2025, 12, 31),
                        1,
                        "1",
                        "Ativo Total",
                        new BigDecimal("1223389000.0000000000"),
                        Escala.MIL,
                        true));
        assertThat(ativo.getFirst().valorEmReais()).isEqualByComparingTo("1223389000000");
    }

    @Test
    void nivelDaConta() {
        assertThat(LinhaDfp.nivel("1")).isEqualTo(1);
        assertThat(LinhaDfp.nivel("2.03")).isEqualTo(2);
        assertThat(LinhaDfp.nivel("2.01.04")).isEqualTo(3);
        assertThat(LinhaDfp.nivel("2.01.04.01")).isEqualTo(4);
    }

    @Test
    void contaNaoFixaEEscalaUnidade() {
        var linhas = LeitorDfp.lerDemonstracao(
                "b.csv", bpa("REAL", "UNIDADE", "ÚLTIMO", "1", "N"), Demonstracao.BPA, Base.INDIVIDUAL, PETROBRAS);
        assertThat(linhas).singleElement().satisfies(l -> {
            assertThat(l.contaFixa()).isFalse();
            assertThat(l.escala()).isEqualTo(Escala.UNIDADE);
            assertThat(l.base()).isEqualTo(Base.INDIVIDUAL);
            assertThat(l.valorEmReais()).isEqualByComparingTo("1223389000");
        });
    }

    @Test
    void filtraNivelQuatroPenultimoEOutraCompanhia() {
        assertThat(LeitorDfp.lerDemonstracao(
                        "b.csv",
                        bpa("REAL", "MIL", "ÚLTIMO", "1.01.01.01", "S"),
                        Demonstracao.BPA,
                        Base.CONSOLIDADO,
                        PETROBRAS))
                .isEmpty();
        assertThat(LeitorDfp.lerDemonstracao(
                        "b.csv",
                        bpa("REAL", "MIL", "PENÚLTIMO", "1", "S"),
                        Demonstracao.BPA,
                        Base.CONSOLIDADO,
                        PETROBRAS))
                .isEmpty();
        assertThat(LeitorDfp.lerDemonstracao(
                        "b.csv",
                        bpa("REAL", "MIL", "ÚLTIMO", "1", "S"),
                        Demonstracao.BPA,
                        Base.CONSOLIDADO,
                        Set.of(Recorte.TIM)))
                .isEmpty();
        assertThat(LeitorDfp.lerDemonstracao(
                        "b.csv",
                        bpa("REAL", "MIL", "ÚLTIMO", "1.01.01", "S"),
                        Demonstracao.BPA,
                        Base.CONSOLIDADO,
                        PETROBRAS))
                .hasSize(1);
    }

    @Test
    void recusaOrdemMoedaEscalaEFixaDesconhecidas() {
        // "ÚLTIMO" decodificado como UTF-8 de um arquivo latin-1 não casaria: o leitor recusa em vez de devolver vazio
        assertThatThrownBy(() -> LeitorDfp.lerDemonstracao(
                        "b.csv", bpa("REAL", "MIL", "ÃšLTIMO", "1", "S"), Demonstracao.BPA, Base.CONSOLIDADO, Set.of()))
                .hasMessage("ORDEM_EXERC desconhecida na linha 2 de b.csv");
        assertThatThrownBy(() -> LeitorDfp.lerDemonstracao(
                        "b.csv",
                        bpa("DOLAR", "MIL", "ÚLTIMO", "1", "S"),
                        Demonstracao.BPA,
                        Base.CONSOLIDADO,
                        PETROBRAS))
                .hasMessage("Linha 2 de b.csv: moeda não é REAL");
        assertThatThrownBy(() -> LeitorDfp.lerDemonstracao(
                        "b.csv",
                        bpa("REAL", "MILHAO", "ÚLTIMO", "1", "S"),
                        Demonstracao.BPA,
                        Base.CONSOLIDADO,
                        PETROBRAS))
                .hasMessage("Linha 2 de b.csv: Escala desconhecida: MILHAO");
        assertThatThrownBy(() -> LeitorDfp.lerDemonstracao(
                        "b.csv", bpa("REAL", "MIL", "ÚLTIMO", "1", "X"), Demonstracao.BPA, Base.CONSOLIDADO, PETROBRAS))
                .hasMessage("Linha 2 de b.csv: ST_CONTA_FIXA inválido");
        var versaoZero = bpa("REAL", "MIL", "ÚLTIMO", "1", "S").replace(";2025-12-31;1;", ";2025-12-31;0;");
        assertThatThrownBy(() ->
                        LeitorDfp.lerDemonstracao("b.csv", versaoZero, Demonstracao.BPA, Base.CONSOLIDADO, PETROBRAS))
                .hasMessage("Linha 2 de b.csv: versão inválida");
    }

    @Test
    void nomesDosArquivos() {
        assertThat(Demonstracao.BPP.arquivo(Base.INDIVIDUAL, 2024)).isEqualTo("dfp_cia_aberta_BPP_ind_2024.csv");
        assertThat(Demonstracao.DRE.arquivo(Base.CONSOLIDADO, 2025)).isEqualTo("dfp_cia_aberta_DRE_con_2025.csv");
        assertThat(Demonstracao.DRE.nome()).isEqualTo("Demonstração do Resultado");
    }
}
