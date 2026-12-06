package br.dev.deolho.fundo.lookthrough;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.Fonte;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.LinhaDevedor;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.Motivo;
import br.dev.deolho.fundo.carteira.relatorio.PdfDeTeste;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * O caminho de um fundo investido até a conciliação com o relatório dele, num diretório de coleta montado no teste.
 * O relatório usa o layout do Itaú Asset ({@link PerfilTabela#ITAU_ASSET_RURAL}) só para exercitar o caminho: nenhum
 * investido real tem perfil registrado.
 */
class DevedoresDosInvestidosTest {
    static final String X = "11111111000191";
    static final YearMonth SET = YearMonth.of(2026, 9);
    static final Object[] CABECALHO = {
        17,
        "Devedor",
        116,
        "Setor",
        247,
        "Região",
        322,
        "Garantia",
        398,
        "Tipo",
        423,
        "Index",
        454,
        "Taxa",
        481,
        "R$",
        491,
        "MM",
        510,
        "%PL"
    };

    @TempDir
    Path dir;

    final FonteFalsa fonte = new FonteFalsa().shaReal();

    static byte[] cda(String cnpj, String pl) {
        var xml =
                """
                <?xml version="1.0" encoding="Windows-1252"?>
                <DOC_ARQ xmlns="urn:cda">
                <CAB_INFORM><COD_DOC>3</COD_DOC><VERSAO>3.0</VERSAO><DT_COMPT>09/2026</DT_COMPT>
                <DT_GERAC_ARQ>09/10/2026</DT_GERAC_ARQ></CAB_INFORM>
                <LISTA_INFORM><INFORM><CNPJ_FDO>%s</CNPJ_FDO><VL_PL>%s</VL_PL><LISTA_ATIV>
                %s
                %s
                <DEMAIS_N_CODIF><COD_TP_ATIV>999</COD_TP_ATIV><DESC>DISPONIBILIDADES</DESC><APLIC>
                  <COD_TP_APLIC>94</COD_TP_APLIC><QTDE_DIAS_CONFID>0</QTDE_DIAS_CONFID>
                  <POS_FIM><MERC_POS_FIM>34980000,00</MERC_POS_FIM></POS_FIM>
                </APLIC></DEMAIS_N_CODIF>
                </LISTA_ATIV></INFORM></LISTA_INFORM></DOC_ARQ>
                """
                        .formatted(
                                cnpj,
                                pl,
                                cra("33333333000191", "SECURITIZADORA ALFA S.A.", "4,75", "45000000,00"),
                                cra("44444444000191", "SECURITIZADORA BETA S.A.", "6", "20020000,00"));
        return xml.getBytes(Charset.forName("windows-1252"));
    }

    static String cra(String cnpj, String nome, String cupom, String valor) {
        return """
                <TIT_AGRO_CRED_PRIV><COD_TP_ATIV>36</COD_TP_ATIV>
                  <EMIS><TP_PF_PJ_EMIS>PJ</TP_PF_PJ_EMIS><NR_PF_PJ_EMIS>%s</NR_PF_PJ_EMIS><NM_EMIS>%s</NM_EMIS></EMIS>
                  <DT_VENC>29/12/2027</DT_VENC><ST_TIT_POS_FIX>S</ST_TIT_POS_FIX>
                  <TIT_POS_FIX_INDEX><TIT_POS_FIX_COD_INDEX>DI1</TIT_POS_FIX_COD_INDEX>
                  <TIT_POS_FIX_PR_INDEX>100</TIT_POS_FIX_PR_INDEX><TIT_POS_FIX_CUPOM>%s</TIT_POS_FIX_CUPOM>
                  </TIT_POS_FIX_INDEX><ST_TIT_REG_CETIP>S</ST_TIT_REG_CETIP>
                  <APLIC><COD_TP_APLIC>195</COD_TP_APLIC><EMPR_LIGADA>N</EMPR_LIGADA><QTDE_DIAS_CONFID>0</QTDE_DIAS_CONFID>
                  <POS_FIM><QTDE_POS_FIM>10</QTDE_POS_FIM><MERC_POS_FIM>%s</MERC_POS_FIM></POS_FIM></APLIC>
                </TIT_AGRO_CRED_PRIV>
                """
                .formatted(cnpj, nome, cupom, valor);
    }

    /** Alfa (45,0) e Beta (20,0) com devedor, caixa (35,0), total 100,0. */
    static byte[] relatorio(boolean comDevedores, String total) {
        var pdf = new PdfDeTeste().linha(100, 8, CABECALHO);
        if (comDevedores)
            pdf.linha(
                            112, 7, 17, "Alfa", 36, "Agro", 116, "Grãos", 253, "MT", 323, "AF", 400, "CRA", 426, "CDI+",
                            453, "4,75%", 487, "45,0", 510, "45,0%")
                    .linha(
                            124, 7, 17, "Beta", 36, "Usina", 116, "Açúcar", 253, "SP", 323, "Clean", 400, "CRA", 426,
                            "CDI+", 453, "5,00%", 487, "20,0", 510, "20,0%");
        return pdf.linha(
                        148, 7, 116, "Caixa", 253, "-", 330, "-", 423, "%CDI", 450, "100,0%", 487, "35,0", 510, "35,0%")
                .linha(164, 8, 17, "TOTAL", 482, total, 510, "100%")
                .bytes();
    }

    static DocumentoListado relatorioListado(long id, YearMonth competencia, String status) {
        return new DocumentoListado(
                id,
                "Relatórios",
                DevedoresDosInvestidos.TIPO_RELATORIO,
                "30/09/2026",
                competencia,
                OffsetDateTime.parse("2026-10-14T19:14-03:00"),
                1,
                status,
                "FUNDO X");
    }

    /** Lista e guarda os documentos dados; os de {@code soListados} ficam só na listagem. */
    ArquivoLocalFundosNet coletar(String cnpj, byte[] cda, byte[] pdf, List<DocumentoListado> soListados)
            throws Exception {
        var docs = new ArrayList<DocumentoListado>();
        docs.add(FonteFalsa.cda(10, SET, 1, "AC", "2026-10-14T12:00-03:00"));
        if (pdf != null) docs.add(relatorioListado(11, SET, "AC"));
        docs.addAll(soListados);
        fonte.fundo(cnpj, docs.toArray(DocumentoListado[]::new));
        fonte.arquivos.put(10L, cda);
        if (pdf != null) fonte.arquivos.put(11L, pdf);
        var arquivo = new ArquivoLocalFundosNet(dir, fonte);
        var listagem = arquivo.documentos(cnpj);
        arquivo.guardar(cnpj, listagem.getFirst());
        if (pdf != null) arquivo.guardar(cnpj, listagem.get(1));
        return new ArquivoLocalFundosNet(dir, LookThroughDoDisco.SEM_REDE);
    }

    Fonte fonte(ArquivoLocalFundosNet arquivo, Map<String, PerfilTabela> perfis) {
        return new DevedoresDosInvestidos(arquivo, perfis).fonte(X, 10);
    }

    static final Map<String, PerfilTabela> COM_PERFIL = Map.of(X, PerfilTabela.ITAU_ASSET_RURAL);

    @Test
    void relatorioLidoEConciliadoDaOsDevedoresDeCadaNoDaCda() throws Exception {
        var arquivo = coletar(X, cda(X, "100000000,00"), relatorio(true, "100,0"), List.of());
        var f = fonte(arquivo, COM_PERFIL);
        assertThat(f).isInstanceOf(Fonte.Conciliada.class);
        var l = ((Fonte.Conciliada) f).ligacoes();
        assertThat(l.cnpjFundo()).isEqualTo(X);
        assertThat(l.documentoCda()).isEqualTo(10);
        assertThat(l.documentoRelatorio()).isEqualTo(11);
        assertThat(l.perfil()).isEqualTo("itau-asset-rural");
        assertThat(l.pares()).containsOnlyKeys("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]");
        assertThat(l.pares().get("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]"))
                .singleElement()
                .extracting(LinhaDevedor::devedor, LinhaDevedor::ordem, LinhaDevedor::pagina)
                .containsExactly("Alfa Agro", 1, 1);
        assertThat(l.pares().get("LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]").getFirst().valorMilhoes())
                .isEqualByComparingTo("20.0");
        assertThat(l.sobras()).containsOnlyKeys("LISTA_ATIV/DEMAIS_N_CODIF[1]");
        assertThat(l.sobras().get("LISTA_ATIV/DEMAIS_N_CODIF[1]")).startsWith("CAIXA_E_EQUIVALENTES: ");
    }

    @Test
    void semPerfilDaGestoraOLayoutNaoESuportado() throws Exception {
        var arquivo = coletar(X, cda(X, "100000000,00"), relatorio(true, "100,0"), List.of());
        assertThat(fonte(arquivo, Map.of()))
                .isEqualTo(new Fonte.SemDevedor(
                        Motivo.LAYOUT_NAO_SUPORTADO,
                        "nenhum perfil de leitura registrado para o relatório deste fundo",
                        11L,
                        null));
        assertThat(DevedoresDosInvestidos.PERFIS_REGISTRADOS).isEmpty();
    }

    @Test
    void semRelatorioNaListagemDizQuantosDocumentosHaviaEOQueExiste() throws Exception {
        var arquivo = coletar(X, cda(X, "100000000,00"), null, List.of());
        assertThat(fonte(arquivo, COM_PERFIL))
                .isEqualTo(new Fonte.SemDevedor(
                        Motivo.SEM_RELATORIO_GERENCIAL,
                        "a listagem guardada (1 documentos) não tem Relatório Gerencial ativo de 2026-09; nem de outra"
                                + " competência",
                        null,
                        null));
    }

    @Test
    void relatorioDeOutraCompetenciaOuInativoNaoServe() throws Exception {
        var arquivo = coletar(
                X,
                cda(X, "100000000,00"),
                null,
                List.of(relatorioListado(20, YearMonth.of(2026, 8), "AC"), relatorioListado(21, SET, "IC")));
        var f = (Fonte.SemDevedor) fonte(arquivo, COM_PERFIL);
        assertThat(f.motivo()).isEqualTo(Motivo.SEM_RELATORIO_GERENCIAL);
        assertThat(f.detalhe())
                .endsWith("; tem 2 de outras competências ou inativos")
                .contains("(3 documentos)");
    }

    @Test
    void relatorioListadoMasNaoColetado() throws Exception {
        var arquivo = coletar(X, cda(X, "100000000,00"), null, List.of(relatorioListado(30, SET, "AC")));
        assertThat(fonte(arquivo, COM_PERFIL))
                .isEqualTo(new Fonte.SemDevedor(
                        Motivo.RELATORIO_NAO_COLETADO,
                        "o Relatório Gerencial 30 está na listagem, mas não no manifesto da coleta",
                        30L,
                        null));
    }

    @Test
    void entreDoisRelatoriosAtivosValeOMaiorVersao() throws Exception {
        var v2 = new DocumentoListado(
                31,
                "Relatórios",
                DevedoresDosInvestidos.TIPO_RELATORIO,
                "30/09/2026",
                SET,
                OffsetDateTime.parse("2026-10-10T19:14-03:00"),
                2,
                "AC",
                null);
        var arquivo = coletar(X, cda(X, "100000000,00"), relatorio(true, "100,0"), List.of(v2));
        var f = (Fonte.SemDevedor) fonte(arquivo, COM_PERFIL);
        assertThat(f.motivo()).isEqualTo(Motivo.RELATORIO_NAO_COLETADO);
        assertThat(f.documentoRelatorio()).isEqualTo(31L);
    }

    @Test
    void totalQueNaoBateComOPlDaCdaRecusaORelatorio() throws Exception {
        var arquivo = coletar(X, cda(X, "200000000,00"), relatorio(true, "100,0"), List.of());
        var f = (Fonte.SemDevedor) fonte(arquivo, COM_PERFIL);
        assertThat(f.motivo()).isEqualTo(Motivo.RELATORIO_RECUSADO);
        assertThat(f.detalhe()).startsWith("total-contra-pl-da-cda: ");
        assertThat(f.documentoRelatorio()).isEqualTo(11L);
        assertThat(f.perfil()).isEqualTo("itau-asset-rural");
    }

    @Test
    void somaQueNaoBateComOTotalRecusaORelatorio() throws Exception {
        var arquivo = coletar(X, cda(X, "100000000,00"), relatorio(true, "150,0"), List.of());
        var f = (Fonte.SemDevedor) fonte(arquivo, COM_PERFIL);
        assertThat(f.motivo()).isEqualTo(Motivo.RELATORIO_RECUSADO);
        assertThat(f.detalhe()).contains("soma-contra-total: ");
    }

    @Test
    void relatorioSoComCaixaNaoTemTabelaPorDevedor() throws Exception {
        var arquivo = coletar(X, cda(X, "100000000,00"), relatorio(false, "35,0"), List.of());
        var f = (Fonte.SemDevedor) fonte(arquivo, COM_PERFIL);
        assertThat(f.motivo()).isEqualTo(Motivo.SEM_TABELA_POR_DEVEDOR);
        assertThat(f.detalhe()).isEqualTo("nenhuma das 1 linhas lidas tem devedor");
    }

    @Test
    void pdfIlegivelRecusaORelatorio() throws Exception {
        var arquivo = coletar(X, cda(X, "100000000,00"), "%PDF-1.4 quebrado".getBytes(), List.of());
        var f = (Fonte.SemDevedor) fonte(arquivo, COM_PERFIL);
        assertThat(f.motivo()).isEqualTo(Motivo.RELATORIO_RECUSADO);
        assertThat(f.detalhe()).contains("PDF ilegível");
    }

    @Test
    void cdaQueALeituraEstritaRecusaNaoConcilia() throws Exception {
        var outroCnpj = coletar(X, cda("99999999000191", "100000000,00"), relatorio(true, "100,0"), List.of());
        var f = (Fonte.SemDevedor) fonte(outroCnpj, COM_PERFIL);
        assertThat(f.motivo()).isEqualTo(Motivo.CDA_RECUSADA_NA_CONCILIACAO);
        assertThat(f.documentoRelatorio()).isEqualTo(11L);
        assertThat(f.perfil()).isEqualTo("itau-asset-rural");
    }

    @Test
    void cdaConfidencialNaoCriaVinculoNoInvestido() throws Exception {
        var charset = Charset.forName("windows-1252");
        var xml = new String(cda(X, "100000000,00"), charset)
                .replaceFirst("<QTDE_DIAS_CONFID>0</QTDE_DIAS_CONFID>", "<QTDE_DIAS_CONFID>90</QTDE_DIAS_CONFID>")
                .getBytes(charset);
        var f = (Fonte.SemDevedor) fonte(coletar(X, xml, relatorio(true, "100,0"), List.of()), COM_PERFIL);
        assertThat(f.motivo()).isEqualTo(Motivo.CDA_RECUSADA_NA_CONCILIACAO);
        assertThat(f.detalhe()).contains("confidencialidade");
    }

    @Test
    void cdaIlegivelNaLeituraEstritaNaoConcilia() throws Exception {
        var xml = "<?xml version=\"1.0\"?><DOC_ARQ xmlns=\"urn:cda\"/>".getBytes();
        var f = (Fonte.SemDevedor) fonte(coletar(X, xml, relatorio(true, "100,0"), List.of()), COM_PERFIL);
        assertThat(f.motivo()).isEqualTo(Motivo.CDA_RECUSADA_NA_CONCILIACAO);
        assertThat(f.detalhe()).isNotBlank();
    }

    @Test
    void semListagemGuardadaNaoSeSabe() throws Exception {
        var arquivo = coletar(X, cda(X, "100000000,00"), null, List.of());
        Files.delete(dir.resolve("listagens").resolve(X + ".tsv"));
        assertThat(fonte(arquivo, COM_PERFIL))
                .isEqualTo(new Fonte.SemDevedor(
                        Motivo.LISTAGEM_NAO_GUARDADA,
                        "sem listagens/" + X + ".tsv no diretório da coleta",
                        null,
                        null));
    }

    @Test
    void cdaForaDoManifestoOuDeOutroFundoEArquivoTrocadoParam() throws Exception {
        var arquivo = coletar(X, cda(X, "100000000,00"), relatorio(true, "100,0"), List.of());
        var d = new DevedoresDosInvestidos(arquivo, COM_PERFIL);
        assertThatThrownBy(() -> d.fonte(X, 99)).hasMessageContaining("CDA 99");
        assertThatThrownBy(() -> d.fonte("22222222000191", 10)).hasMessageContaining("não está no manifesto");
        Files.write(dir.resolve(X + "/11.pdf"), relatorio(true, "99,0"));
        assertThatThrownBy(() -> d.fonte(X, 10))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("não confere com o manifesto");
    }
}
