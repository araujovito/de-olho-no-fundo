package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.dev.deolho.fundo.carteira.cda.ProcessadorCda;
import br.dev.deolho.fundo.carteira.relatorio.PdfDeTeste;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Extração dos relatórios guardados, conciliação versionada e a API de devedores, contra um PostgreSQL real e
 * documentos sintéticos (nenhum documento oficial no repositório): uma CDA de set/2026, o relatório do mesmo mês, o de
 * out/2026 (sem CDA, com uma versão anterior substituída) e o de ago/2026, que o extrator recusa.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class DevedoresApiIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    static final Charset WINDOWS_1252 = Charset.forName("windows-1252");
    static final String CDA = "Composição da Carteira (CDA)", RG = "Relatório Gerencial";
    static final Instant AGORA = Instant.parse("2026-12-05T15:00:00Z");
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

    @Autowired
    MockMvc http;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    ArquivosFundosNet arquivos;

    @Autowired
    ProcessadorCda processadorCda;

    @Autowired
    RelatoriosGerenciaisImportados relatorios;

    @Autowired
    ConciliacoesGravadas conciliacoes;

    @BeforeEach
    void limpar() {
        banco.execute("truncate conciliacao_versao, conciliacao_par, conciliacao_linha, conciliacao_posicao, "
                + "conciliacao_divergencia, linha_relatorio, relatorio_gerencial, posicao_cda, carteira_cda, "
                + "verificacao_documento, documento_fundosnet cascade");
    }

    /** CDA de set/2026 em R$: PL de R$ 100 mi, dois CRAs, uma cota de Fiagro e disponibilidades. */
    static byte[] cda() {
        var xml =
                """
                <?xml version="1.0" encoding="Windows-1252"?>
                <DOC_ARQ xmlns="urn:cda">
                <CAB_INFORM><COD_DOC>3</COD_DOC><VERSAO>3.0</VERSAO><DT_COMPT>09/2026</DT_COMPT>
                <DT_GERAC_ARQ>09/10/2026</DT_GERAC_ARQ></CAB_INFORM>
                <LISTA_INFORM><INFORM><CNPJ_FDO>42479593000160</CNPJ_FDO><VL_PL>100000000,00</VL_PL><LISTA_ATIV>
                %s
                %s
                <COTAS><CNPJ_FDO>22222222000191</CNPJ_FDO><APLIC><EMPR_LIGADA>N</EMPR_LIGADA>
                  <QTDE_DIAS_CONFID>0</QTDE_DIAS_CONFID>
                  <POS_FIM><QTDE_POS_FIM>1000</QTDE_POS_FIM><MERC_POS_FIM>25500000,00</MERC_POS_FIM></POS_FIM>
                </APLIC></COTAS>
                <DEMAIS_N_CODIF><COD_TP_ATIV>999</COD_TP_ATIV><DESC>DISPONIBILIDADES</DESC><APLIC>
                  <COD_TP_APLIC>94</COD_TP_APLIC><QTDE_DIAS_CONFID>0</QTDE_DIAS_CONFID>
                  <POS_FIM><MERC_POS_FIM>9480000,00</MERC_POS_FIM></POS_FIM>
                </APLIC></DEMAIS_N_CODIF>
                </LISTA_ATIV></INFORM></LISTA_INFORM></DOC_ARQ>
                """
                        .formatted(
                                cra("33333333000191", "SECURITIZADORA ALFA S.A.", "4,75", "45000000,00"),
                                cra("44444444000191", "SECURITIZADORA BETA S.A.", "6", "20020000,00"));
        return xml.getBytes(WINDOWS_1252);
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

    /** Relatório de set/2026: Alfa (CRA, etapa 1), Beta (CRA, taxa diverge, etapa 2), Gama (cota, etapa 3), caixa. */
    static byte[] relatorioSetembro() {
        return new PdfDeTeste()
                .em(40, 60, 26, "Portfólio de investimentos")
                .linha(100, 8, CABECALHO)
                .linha(
                        112,
                        7,
                        17,
                        "Alfa",
                        36,
                        "Agro",
                        116,
                        "Grãos",
                        253,
                        "MT",
                        323,
                        "AF Terras",
                        400,
                        "CRA",
                        426,
                        "CDI+",
                        453,
                        "4,75%",
                        487,
                        "45,0",
                        510,
                        "45,0%")
                .linha(
                        124,
                        7,
                        17,
                        "Beta",
                        36,
                        "Usina",
                        116,
                        "Sucroenergético",
                        253,
                        "SP",
                        323,
                        "Clean",
                        400,
                        "CRA",
                        426,
                        "CDI+",
                        453,
                        "5,00%",
                        487,
                        "20,0",
                        510,
                        "20,0%")
                .linha(
                        136, 7, 17, "Fiagro", 42, "Gama", 116, "Fiagro", 253, "-", 330, "-", 394, "FIAGRO", 426, "CDI+",
                        453, "3,00%", 487, "25,0", 510, "25,0%")
                .linha(148, 7, 116, "Caixa", 253, "-", 330, "-", 423, "%CDI", 450, "100,0%", 487, "10,0", 510, "10,0%")
                .linha(164, 8, 17, "TOTAL", 482, "100,0", 510, "100%")
                .bytes();
    }

    /** Relatório de out/2026, sem CDA: Beta saiu, Delta entrou. */
    static byte[] relatorioOutubro() {
        return new PdfDeTeste()
                .linha(100, 8, CABECALHO)
                .linha(
                        112,
                        7,
                        17,
                        "Alfa",
                        36,
                        "Agro",
                        116,
                        "Grãos",
                        253,
                        "MT",
                        323,
                        "AF Terras",
                        400,
                        "CRA",
                        426,
                        "CDI+",
                        453,
                        "4,75%",
                        487,
                        "44,0",
                        510,
                        "44,0%")
                .linha(
                        124, 7, 17, "Fiagro", 42, "Gama", 116, "Fiagro", 253, "-", 330, "-", 394, "FIAGRO", 426, "CDI+",
                        453, "3,00%", 487, "26,0", 510, "26,0%")
                .linha(
                        136, 7, 17, "Delta", 40, "Nova", 116, "Algodão", 253, "BA", 323, "Clean", 400, "CPR", 426,
                        "CDI+", 453, "2,25%", 487, "20,0", 510, "20,0%")
                .linha(148, 7, 116, "Caixa", 253, "-", 330, "-", 423, "%CDI", 450, "100,0%", 487, "10,0", 510, "10,0%")
                .linha(164, 8, 17, "TOTAL", 482, "100,0", 510, "100%")
                .bytes();
    }

    void guardar(long id, String tipo, String formato, String competencia, int versao, String status, byte[] arquivo)
            throws Exception {
        banco.update(
                """
                insert into documento_fundosnet(id,cnpj_fundo,categoria,tipo,data_referencia_texto,competencia,
                    data_entrega,versao,status,fonte_url,arquivo_sha256,tamanho_bytes,formato,coletado_em,arquivo)
                values (?,?,'x',?,?,?,?,?,?,'https://fnet.example/x',?,?,?,?,?)
                """,
                id,
                InformeCvm.CNPJ,
                tipo,
                competencia,
                LocalDate.parse(competencia + "-01"),
                OffsetDateTime.parse("2026-10-14T19:14-03:00"),
                versao,
                status,
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(arquivo)),
                arquivo.length,
                formato,
                OffsetDateTime.parse("2026-12-05T12:05:38Z"),
                arquivo);
    }

    void importar() throws Exception {
        guardar(501, CDA, "XML", "2026-09", 1, "AC", cda());
        guardar(502, RG, "PDF", "2026-09", 1, "AC", relatorioSetembro());
        guardar(
                503,
                RG,
                "PDF",
                "2026-10",
                1,
                "IC",
                new PdfDeTeste().em(40, 100, 8, "versão substituída").bytes());
        guardar(504, RG, "PDF", "2026-10", 2, "AC", relatorioOutubro());
        guardar(
                505,
                RG,
                "PDF",
                "2026-08",
                1,
                "AC",
                new PdfDeTeste().em(40, 100, 8, "Carta do gestor").bytes());
        assertThat(processadorCda.processar(arquivos.carregar(501)).aceito()).isTrue();
        processarRelatorios();
    }

    ConciliacoesGravadas.Execucao processarRelatorios() {
        for (long id : relatorios.guardados(InformeCvm.CNPJ)) relatorios.processar(id, AGORA);
        return conciliacoes.conciliar(InformeCvm.CNPJ, AGORA);
    }

    @Test
    void extraiOsRelatoriosGuardadosComPaginaERetanguloEGravaAsRecusasComMotivo() throws Exception {
        importar();
        assertThat(banco.queryForList("select documento_id from relatorio_gerencial order by 1", Long.class))
                .containsExactly(502L, 504L);
        assertThat(banco.queryForMap("select * from linha_relatorio where documento_id=502 and ordem=1"))
                .containsEntry("devedor", "Alfa Agro")
                .containsEntry("tipo", "CRA")
                .containsEntry("pagina", 1);
        assertThat(banco.queryForList(
                        "select regra from verificacao_documento where documento_id=505 and not aprovada",
                        String.class))
                .containsExactly("leitura-relatorio");
        // o TOTAL é conferido contra o PL da CDA do mesmo mês
        assertThat(banco.queryForObject(
                        "select aprovada from verificacao_documento where documento_id=502 and regra='total-contra-pl-da-cda'",
                        Boolean.class))
                .isTrue();

        http.perform(get("/api/fundos/rura11/relatorios-gerenciais"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].competencia", contains("2026-10", "2026-09", "2026-08")))
                .andExpect(jsonPath("$[0].documento.documentoId").value(504))
                .andExpect(jsonPath("$[0].outrasVersoes", contains(503)))
                .andExpect(jsonPath("$[0].temCda").value(false))
                .andExpect(jsonPath("$[1].situacao").value("ACEITO"))
                .andExpect(jsonPath("$[1].linhas").value(4))
                .andExpect(jsonPath("$[2].situacao").value("RECUSADO"))
                .andExpect(jsonPath("$[2].verificacoes[0].detalhe", containsString("linha de total")));
    }

    @Test
    void reprocessarNaoGravaNadaEExtracaoDiferenteSubstituiAsLinhas() throws Exception {
        importar();
        assertThat(relatorios.processar(502, AGORA).situacao())
                .isEqualTo(RelatoriosGerenciaisImportados.Situacao.IGUAL);
        var segunda = processarRelatorios();
        assertThat(segunda.gravadas()).singleElement().satisfies(g -> {
            assertThat(g.nova()).isFalse();
            assertThat(g.versao()).isEqualTo(1);
        });
        assertThat(banco.queryForObject("select count(*) from conciliacao_versao", Long.class))
                .isEqualTo(1);

        // uma extração gravada por outro extrator (outro SHA) é substituída pela de agora
        banco.update("update relatorio_gerencial set extracao_sha256=? where documento_id=502", "0".repeat(64));
        assertThat(relatorios.processar(502, AGORA).situacao())
                .isEqualTo(RelatoriosGerenciaisImportados.Situacao.ATUALIZADO);
        assertThat(banco.queryForObject("select count(*) from linha_relatorio where documento_id=502", Long.class))
                .isEqualTo(4);
    }

    @Test
    void conciliacaoTrimestralComParesSobrasEVersoes() throws Exception {
        var execucao = importar0();
        assertThat(execucao.puladas()).isEmpty();
        http.perform(get("/api/fundos/rura11/conciliacoes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].competencia").value("2026-09"))
                .andExpect(jsonPath("$[0].percentualConciliado").value(100.00))
                .andExpect(jsonPath("$[0].versao.versao").value(1))
                .andExpect(jsonPath("$[0].cda.documentoId").value(501))
                .andExpect(jsonPath("$[0].relatorio.documentoId").value(502))
                .andExpect(jsonPath("$[0].relatorio.coletadoEm").value("2026-12-05T12:05:38Z"))
                .andExpect(jsonPath("$[0].paresPorEtapa", is(java.util.Map.of("1", 1, "2", 1, "3", 1))));

        http.perform(get("/api/fundos/rura11/conciliacoes/2026-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pares[0].etapa").value(1))
                .andExpect(jsonPath("$.pares[0].confianca").value("ALTA"))
                .andExpect(jsonPath("$.pares[0].linhas[0].devedor").value("Alfa Agro"))
                .andExpect(jsonPath("$.pares[0].linhas[0].origem.pagina").value(1))
                .andExpect(jsonPath("$.pares[0].linhas[0].origem.documentoId").value(502))
                .andExpect(jsonPath("$.pares[0].posicao.caminhoXml").value("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]"))
                .andExpect(jsonPath("$.pares[0].posicao.documentoId").value(501))
                .andExpect(jsonPath("$.pares[0].securitizadora.nome").value("SECURITIZADORA ALFA S.A."))
                .andExpect(jsonPath("$.pares[1].etapa").value(2))
                .andExpect(jsonPath("$.pares[2].etapa").value(3))
                .andExpect(jsonPath("$.pares[2].securitizadora").value(nullValue()))
                .andExpect(jsonPath("$.pares[2].posicao.cnpjFundoInvestido").value("22222222000191"))
                .andExpect(jsonPath("$.sobrasCda[0].motivoSobra").value("CAIXA_E_EQUIVALENTES"))
                .andExpect(jsonPath("$.linhasDeCaixa[0].setor").value("Caixa"));

        // regra nova vira versão nova; a anterior continua consultável
        var carregada = banco.queryForObject("select id from conciliacao_versao", Long.class);
        assertThat(carregada).isNotNull();
        var plana = execucao.gravadas().getFirst().plana();
        var outraRegra = new br.dev.deolho.fundo.carteira.devedor.ConciliacaoPlana(
                plana.cnpjFundo(),
                plana.competencia(),
                plana.regra() + " (regra nova)",
                plana.tolerancias(),
                plana.historico(),
                plana.documentoCda(),
                plana.documentoRelatorio(),
                plana.patrimonioLiquidoCda(),
                plana.totalRelatorioMilhoes(),
                plana.valorConciliavelMilhoes(),
                plana.valorConciliadoMilhoes(),
                plana.fracaoConciliada(),
                plana.linhas(),
                plana.posicoes(),
                plana.pares(),
                plana.divergencias());
        assertThat(conciliacoes.gravar(outraRegra, AGORA).versao()).isEqualTo(2);
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-09"))
                .andExpect(jsonPath("$.resumo.versao.versao").value(2))
                .andExpect(jsonPath("$.resumo.versoes", hasSize(2)));
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-09?versao=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.versao.regra", not(containsString("regra nova"))));
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-09?versao=3")).andExpect(status().isNotFound());
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-10")).andExpect(status().isNotFound());
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-1")).andExpect(status().isBadRequest());
    }

    @Test
    void atributosMudaramComMotivoSaoGravadosEServidos() throws Exception {
        var plana = importar0().gravadas().getFirst().plana();
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-09"))
                .andExpect(jsonPath("$.pares[1].concordanciaHistorico").value("SEM_HISTORICO"))
                .andExpect(jsonPath("$.pares[1].motivoHistorico").value(nullValue()));
        var motivo = "em jun/2026 o histórico liga Beta Usina a título do emissor CNPJ 44444444000191; nesta CDA o"
                + " título mudou além da tolerância: quantidade 10 → 49 (+390,0%; limite 110%)";
        var pares = new java.util.ArrayList<>(plana.pares());
        var beta = pares.get(1);
        pares.set(
                1,
                new br.dev.deolho.fundo.carteira.devedor.ConciliacaoPlana.ParPlano(
                        beta.ordem(),
                        beta.etapa(),
                        beta.etapaDescricao(),
                        "MEDIA",
                        beta.candidatos(),
                        "ATRIBUTOS_MUDARAM",
                        motivo,
                        beta.regra(),
                        beta.erroNormalizado(),
                        beta.valorRelatorioMilhoes(),
                        beta.valorCdaMilhoes(),
                        beta.percentualPlRelatorio(),
                        beta.percentualPlCda(),
                        beta.taxaRelatorio(),
                        beta.taxaCda(),
                        beta.linhas(),
                        beta.posicao()));
        var comMotivo = new br.dev.deolho.fundo.carteira.devedor.ConciliacaoPlana(
                plana.cnpjFundo(),
                plana.competencia(),
                plana.regra(),
                plana.tolerancias(),
                plana.historico(),
                plana.documentoCda(),
                plana.documentoRelatorio(),
                plana.patrimonioLiquidoCda(),
                plana.totalRelatorioMilhoes(),
                plana.valorConciliavelMilhoes(),
                plana.valorConciliadoMilhoes(),
                plana.fracaoConciliada(),
                plana.linhas(),
                plana.posicoes(),
                pares,
                plana.divergencias());
        assertThat(comMotivo.conteudoSha256()).isNotEqualTo(plana.conteudoSha256());
        assertThat(conciliacoes.gravar(comMotivo, AGORA).versao()).isEqualTo(2);
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-09"))
                .andExpect(jsonPath("$.pares[1].confianca").value("MEDIA"))
                .andExpect(jsonPath("$.pares[1].concordanciaHistorico").value("ATRIBUTOS_MUDARAM"))
                .andExpect(jsonPath("$.pares[1].motivoHistorico").value(motivo))
                .andExpect(jsonPath("$.pares[0].motivoHistorico").value(nullValue()));
        http.perform(get("/api/fundos/rura11/exposicao/2026-09"))
                .andExpect(jsonPath("$.devedores[2].nome").value("Beta Usina"))
                .andExpect(jsonPath("$.devedores[2].ativosNaCda[0].concordanciaHistorico")
                        .value("ATRIBUTOS_MUDARAM"))
                .andExpect(jsonPath("$.devedores[2].ativosNaCda[0].motivoHistorico")
                        .value(motivo));
    }

    private ConciliacoesGravadas.Execucao importar0() throws Exception {
        guardar(501, CDA, "XML", "2026-09", 1, "AC", cda());
        guardar(502, RG, "PDF", "2026-09", 1, "AC", relatorioSetembro());
        guardar(504, RG, "PDF", "2026-10", 2, "AC", relatorioOutubro());
        guardar(
                505,
                RG,
                "PDF",
                "2026-08",
                1,
                "AC",
                new PdfDeTeste().em(40, 100, 8, "Carta do gestor").bytes());
        processadorCda.processar(arquivos.carregar(501));
        return processarRelatorios();
    }

    @Test
    void sigiloBloqueiaVersoesAntigasERelatorioPermaneceSemVinculo() throws Exception {
        importar();
        banco.update("update conciliacao_versao set apto_publicacao=false");
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-09").param("versao", "1"))
                .andExpect(status().isNotFound());
        var recalculo = processarRelatorios();
        assertThat(recalculo.gravadas().getFirst().versao()).isEqualTo(2);
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.versoes", hasSize(1)));

        byte[] restrita = new String(cda(), WINDOWS_1252)
                .replaceFirst("<QTDE_DIAS_CONFID>0</QTDE_DIAS_CONFID>", "<QTDE_DIAS_CONFID>90</QTDE_DIAS_CONFID>")
                .getBytes(WINDOWS_1252);
        guardar(509, CDA, "XML", "2026-09", 2, "AC", restrita);
        assertThat(processadorCda.processar(arquivos.carregar(509)).aceito()).isTrue();
        var bloqueada = processarRelatorios();
        assertThat(bloqueada.gravadas()).isEmpty();
        assertThat(bloqueada.puladas()).anyMatch(p -> p.motivo().contains("confidencialidade"));
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-09").param("versao", "2"))
                .andExpect(status().isNotFound());
        http.perform(get("/api/fundos/rura11/divergencias/2026-09")).andExpect(status().isNotFound());
        http.perform(get("/api/fundos/rura11/exposicao/2026-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.devedores[*].ativosNaCda[*]", hasSize(0)));
    }

    private void importarComHistoricoDeSetembro() throws Exception {
        importar();
        byte[] outubro = new String(cda(), WINDOWS_1252)
                .replace("<DT_COMPT>09/2026</DT_COMPT>", "<DT_COMPT>10/2026</DT_COMPT>")
                .replace("<DT_GERAC_ARQ>09/10/2026</DT_GERAC_ARQ>", "<DT_GERAC_ARQ>09/11/2026</DT_GERAC_ARQ>")
                .getBytes(WINDOWS_1252);
        guardar(506, CDA, "XML", "2026-10", 1, "AC", outubro);
        assertThat(processadorCda.processar(arquivos.carregar(506)).aceito()).isTrue();
        processarRelatorios();
        assertThat(banco.queryForObject(
                        """
                        select count(*) from conciliacao_versao
                        where competencia='2026-10-01' and versao=1 and apto_publicacao
                            and jsonb_exists(historico, '2026-09')
                        """,
                        Long.class))
                .isEqualTo(1);
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-10").param("versao", "1"))
                .andExpect(status().isOk());
    }

    private void conferirHistoricoRevogado() throws Exception {
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-09").param("versao", "1"))
                .andExpect(status().isNotFound());
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-10").param("versao", "1"))
                .andExpect(status().isNotFound());
        http.perform(get("/api/fundos/rura11/conciliacoes/2026-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.versao.versao").value(2))
                .andExpect(jsonPath("$.resumo.versoes", hasSize(1)));
        assertThat(banco.queryForObject(
                        """
                        select count(*) from conciliacao_versao
                        where apto_publicacao and jsonb_exists(historico, '2026-09')
                        """,
                        Long.class))
                .isZero();
        var repetida = processarRelatorios();
        assertThat(repetida.gravadas()).singleElement().satisfies(g -> {
            assertThat(g.nova()).isFalse();
            assertThat(g.versao()).isEqualTo(2);
        });
    }

    @Test
    void sigiloDaCdaRevogaHistoricoMesmoComRelatorioVigenteRecusado() throws Exception {
        importarComHistoricoDeSetembro();
        byte[] restrita = new String(cda(), WINDOWS_1252)
                .replaceFirst("<QTDE_DIAS_CONFID>0</QTDE_DIAS_CONFID>", "<QTDE_DIAS_CONFID>90</QTDE_DIAS_CONFID>")
                .getBytes(WINDOWS_1252);
        guardar(509, CDA, "XML", "2026-09", 2, "AC", restrita);
        assertThat(processadorCda.processar(arquivos.carregar(509)).aceito()).isTrue();
        guardar(
                510,
                RG,
                "PDF",
                "2026-09",
                2,
                "AC",
                new PdfDeTeste().em(40, 100, 8, "Carta do gestor").bytes());
        var execucao = processarRelatorios();
        assertThat(relatorios.lido(510)).isEmpty();
        assertThat(execucao.puladas()).anyMatch(p -> p.motivo().contains("confidencialidade"));
        conferirHistoricoRevogado();
    }

    @Test
    void cdaVigenteRecusadaRevogaVersoesQueUsaramSeuHistorico() throws Exception {
        importarComHistoricoDeSetembro();
        byte[] competenciaErrada = new String(cda(), WINDOWS_1252)
                .replace("<DT_COMPT>09/2026</DT_COMPT>", "<DT_COMPT>08/2026</DT_COMPT>")
                .getBytes(WINDOWS_1252);
        guardar(509, CDA, "XML", "2026-09", 2, "AC", competenciaErrada);
        assertThat(processadorCda.processar(arquivos.carregar(509)).aceito()).isFalse();
        var execucao = processarRelatorios();
        assertThat(execucao.puladas()).anyMatch(p -> p.motivo().contains("não foi aceita"));
        conferirHistoricoRevogado();
    }

    @Test
    void divergenciasComOsDoisLadosEOLinkParaODocumentoEAPagina() throws Exception {
        importar();
        http.perform(get("/api/fundos/rura11/divergencias/2026-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aviso", containsString("sem escolher um lado")))
                .andExpect(jsonPath("$.porTipo.TAXA_DIVERGE").value(1))
                .andExpect(jsonPath("$.porTipo.VALOR_DIVERGE").value(1))
                .andExpect(jsonPath(
                        "$.divergencias[?(@.tipo=='TAXA_DIVERGE')].redacao",
                        contains(allOf(
                                startsWith("o relatório informa taxa CDI+ 5"),
                                containsString("; a CDA informa taxa DI1")))))
                .andExpect(jsonPath(
                        "$.divergencias[?(@.tipo=='TAXA_DIVERGE')].relatorio.linhas[0].devedor",
                        contains("Beta Usina")))
                .andExpect(jsonPath(
                        "$.divergencias[?(@.tipo=='TAXA_DIVERGE')].relatorio.linhas[0].origem.pagina", contains(1)))
                .andExpect(jsonPath(
                        "$.divergencias[?(@.tipo=='TAXA_DIVERGE')].relatorio.fonte.url",
                        contains(endsWith("exibirDocumento?id=502"))))
                .andExpect(jsonPath(
                        "$.divergencias[?(@.tipo=='TAXA_DIVERGE')].cda.posicao.caminhoXml",
                        contains("LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]")))
                .andExpect(jsonPath(
                        "$.divergencias[?(@.tipo=='TAXA_DIVERGE')].cda.fonte.coletadoEm",
                        contains("2026-12-05T12:05:38Z")));
        http.perform(get("/api/fundos/rura11/divergencias/2026-10")).andExpect(status().isNotFound());
    }

    @Test
    void exposicaoPorDevedorNoMesComCda() throws Exception {
        importar();
        http.perform(get("/api/fundos/rura11/exposicao/2026-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.relatorio.documentoId").value(502))
                .andExpect(jsonPath("$.ligacao.mesmoMes").value(true))
                .andExpect(jsonPath("$.ligacao.competenciaCda").value("2026-09"))
                .andExpect(jsonPath("$.devedores[*].nome", contains("Alfa Agro", "Fiagro Gama", "Beta Usina")))
                .andExpect(jsonPath("$.devedores[0].chave").value("alfaagro"))
                .andExpect(jsonPath("$.devedores[0].valorMilhoes").value(45.0))
                .andExpect(jsonPath("$.devedores[0].percentualPl").value(45.0))
                .andExpect(jsonPath("$.devedores[0].setores", contains("Grãos")))
                .andExpect(jsonPath("$.devedores[0].regioes", contains("MT")))
                .andExpect(jsonPath("$.devedores[0].garantias", contains("AF Terras")))
                .andExpect(jsonPath("$.devedores[0].instrumentos", contains("CRA")))
                .andExpect(jsonPath("$.devedores[0].linhas[0].par").value(1))
                .andExpect(jsonPath("$.devedores[0].ativosNaCda[0].etapa").value(1))
                .andExpect(jsonPath("$.devedores[0].ativosNaCda[0].confianca").value("ALTA"))
                .andExpect(jsonPath("$.devedores[0].ativosNaCda[0].securitizadora.cnpj")
                        .value("33333333000191"))
                .andExpect(
                        jsonPath("$.devedores[1].ativosNaCda[0].securitizadora").value(nullValue()))
                .andExpect(jsonPath("$.devedores[1].ativosNaCda[0].posicao.cnpjFundoInvestido")
                        .value("22222222000191"))
                .andExpect(jsonPath("$.top5.devedores").value(3))
                .andExpect(jsonPath("$.top5.valorMilhoes").value(90.0))
                .andExpect(jsonPath("$.top5.percentualDoTotal").value(90.0))
                .andExpect(jsonPath("$.top10.devedores").value(3))
                .andExpect(jsonPath("$.linhasSemDevedor", hasSize(1)))
                .andExpect(jsonPath("$.aviso", containsString("não o devedor")));
    }

    @Test
    void mesSemCdaMostraSoORelatorioELigaPeloUltimoTrimestre() throws Exception {
        importar();
        http.perform(get("/api/fundos/rura11/exposicao/2026-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.relatorio.documentoId").value(504))
                .andExpect(jsonPath("$.ligacao.mesmoMes").value(false))
                .andExpect(jsonPath("$.ligacao.competenciaCda").value("2026-09"))
                .andExpect(jsonPath("$.ligacao.cda.documentoId").value(501))
                .andExpect(jsonPath("$.ligacao.aviso", containsString("Neste mês não há CDA")))
                .andExpect(jsonPath("$.ligacao.aviso", containsString("conciliação de 2026-09")))
                .andExpect(jsonPath("$.devedores[0].nome").value("Alfa Agro"))
                .andExpect(jsonPath("$.devedores[0].valorMilhoes").value(44.0))
                .andExpect(jsonPath("$.devedores[0].linhas[0].par").value(nullValue()))
                .andExpect(
                        jsonPath("$.devedores[0].ativosNaCda[0].competenciaCda").value("2026-09"))
                .andExpect(jsonPath("$.devedores[?(@.chave=='deltanova')].ativosNaCda[*]", hasSize(0)));
        // mês sem relatório aceito
        http.perform(get("/api/fundos/rura11/exposicao/2026-08")).andExpect(status().isNotFound());
        // antes de qualquer conciliação: só o relatório
        http.perform(get("/api/fundos/rura11/exposicao/2026-07")).andExpect(status().isNotFound());
    }

    @Test
    void linhaDoTempoDoDevedorComEntradaESaida() throws Exception {
        importar();
        http.perform(get("/api/fundos/rura11/devedores"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].chave", hasItems("alfaagro", "betausina", "deltanova", "fiagrogama")))
                .andExpect(jsonPath("$[?(@.chave=='betausina')].ultimaAparicao", contains("2026-09")));

        http.perform(get("/api/fundos/rura11/devedores/betausina/linha-do-tempo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Beta Usina"))
                .andExpect(jsonPath("$.pontos[*].competencia", contains("2026-09", "2026-10")))
                .andExpect(jsonPath("$.pontos[0].situacao").value("PRESENTE"))
                .andExpect(jsonPath("$.pontos[0].valorMilhoes").value(20.0))
                .andExpect(jsonPath("$.pontos[0].percentualPl").value(20.0))
                .andExpect(jsonPath("$.pontos[0].linhas[0].origem.pagina").value(1))
                .andExpect(jsonPath("$.pontos[0].relatorio.documentoId").value(502))
                .andExpect(jsonPath("$.pontos[1].situacao").value("AUSENTE"))
                .andExpect(jsonPath("$.periodos[0].entrada").value("2026-09"))
                .andExpect(jsonPath("$.periodos[0].entradaObservada").value(false))
                .andExpect(jsonPath("$.periodos[0].saida").value("2026-10"))
                .andExpect(jsonPath("$.provisao").value(nullValue()))
                .andExpect(jsonPath("$.pendencias[0]", containsString("provisão")));

        http.perform(get("/api/fundos/rura11/devedores/deltanova/linha-do-tempo"))
                .andExpect(jsonPath("$.periodos[0].entrada").value("2026-10"))
                .andExpect(jsonPath("$.periodos[0].ausenteAntesEm").value("2026-09"))
                .andExpect(jsonPath("$.periodos[0].saida").value(nullValue()));
        http.perform(get("/api/fundos/rura11/devedores/ninguem/linha-do-tempo")).andExpect(status().isNotFound());
        http.perform(get("/api/fundos/rura11/devedores/Beta Usina/linha-do-tempo"))
                .andExpect(status().isBadRequest());
    }
}
