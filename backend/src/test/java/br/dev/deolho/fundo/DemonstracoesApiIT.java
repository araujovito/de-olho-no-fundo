package br.dev.deolho.fundo;

import static br.dev.deolho.fundo.DemonstracoesAmostra.AEGEA;
import static br.dev.deolho.fundo.DemonstracoesAmostra.ITAUSA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.companhia.Formulario;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Demonstrações completas com o recorte real (Itaúsa: DRE individual e DMPL do ITR 2026; Aegea: DRE consolidada da
 * DFP 2024 e 2025): os critérios de aceite da fase I2, a gravação sem sobrescrita e a API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class DemonstracoesApiIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Instant COLETA = Instant.parse("2026-12-10T22:01:43Z");
    private static final String API = "/api/companhias/";
    private static final String LINK = "http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?"
            + "CodigoInstituicao=1&NumeroSequencialDocumento=";

    @Autowired
    DemonstracoesCvm leitor;

    @Autowired
    DemonstracoesCompletas demonstracoes;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    MockMvc mvc;

    private DemonstracoesCvm.Lote itr2026;
    private DemonstracoesCvm.Lote dfp2024;

    private DemonstracoesCvm.Lote ler(Formulario f, int ano) throws Exception {
        return leitor.ler(f, DemonstracoesAmostra.zip(f, ano), ano, demonstracoes.cnpjs(), COLETA);
    }

    @BeforeEach
    void importar() throws Exception {
        dfp2024 = ler(Formulario.DFP, 2024);
        assertThat(demonstracoes.gravar(dfp2024)).isEqualTo(new DemonstracoesCompletas.Resumo(5, 1, 64));
        assertThat(demonstracoes.gravar(ler(Formulario.DFP, 2025)))
                .isEqualTo(new DemonstracoesCompletas.Resumo(3, 1, 64));
        itr2026 = ler(Formulario.ITR, 2026);
        assertThat(itr2026.recusas()).isEmpty();
        assertThat(demonstracoes.gravar(itr2026)).isEqualTo(new DemonstracoesCompletas.Resumo(4, 3, 856));
    }

    /** Aceite: equivalência patrimonial da Itaúsa no 3T26, conta 3.04.06 individual, R$ 4.910 mi no trimestre. */
    @Test
    void equivalenciaDaItausaNo3t26() throws Exception {
        var trimestre = "$.contas[?(@.codigo=='3.04.06' && @.inicio=='2026-07-01')]";
        mvc.perform(get(API + "61.532.644-0001-15/demonstracoes?demonstracao=DRE&escopo=ind&periodo=2026-09-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companhia.cnpj").value(ITAUSA))
                .andExpect(jsonPath("$.companhia.papel").value("HOLDING"))
                .andExpect(jsonPath("$.demonstracao").value("DRE"))
                .andExpect(jsonPath("$.escopo").value("ind"))
                .andExpect(jsonPath("$.periodo").value("2026-09-30"))
                .andExpect(jsonPath("$.leitura").value("ultima-versao"))
                .andExpect(jsonPath("$.estado").value("informado"))
                .andExpect(jsonPath("$.motivo").value(nullValue()))
                .andExpect(jsonPath("$.versoes", hasSize(1)))
                .andExpect(jsonPath("$.versoes[0].formulario").value("ITR"))
                .andExpect(jsonPath("$.versoes[0].documento").value(162174))
                .andExpect(jsonPath("$.versoes[0].entregaEm").value("2026-11-09"))
                .andExpect(jsonPath("$.versoes[0].coluna").value("ULTIMO"))
                .andExpect(jsonPath("$.versoes[0].selecionada").value(true))
                // a DRE do 3T26 tem 60 linhas no ÚLTIMO: 30 contas, nos três meses e no acumulado
                .andExpect(jsonPath("$.versoes[0].contas").value(60))
                .andExpect(jsonPath("$.contas", hasSize(60)))
                .andExpect(jsonPath(trimestre + ".valor", contains(4910000000L)))
                .andExpect(jsonPath(trimestre + ".unidade", contains("BRL")))
                .andExpect(jsonPath(trimestre + ".valorInformado", contains(4910000)))
                .andExpect(jsonPath(trimestre + ".escala", contains("MIL")))
                .andExpect(jsonPath(trimestre + ".estado", contains("informado")))
                .andExpect(jsonPath(trimestre + ".descricao", contains("Resultado de Equivalência Patrimonial")))
                .andExpect(jsonPath(trimestre + ".origem.arquivo", contains("itr_cia_aberta_DRE_ind_2026.csv")))
                .andExpect(jsonPath(trimestre + ".origem.linha", contains(221)))
                .andExpect(jsonPath(trimestre + ".origem.versao", contains(1)))
                .andExpect(jsonPath(trimestre + ".origem.documento", contains(162174)))
                .andExpect(jsonPath(trimestre + ".origem.entregaEm", contains("2026-11-09")))
                .andExpect(jsonPath(trimestre + ".origem.sha256", contains(itr2026.sha256())))
                .andExpect(jsonPath(trimestre + ".origem.url", contains(LINK + "162174")))
                .andExpect(jsonPath(
                        trimestre + ".origem.fonteUrl",
                        contains("https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/ITR/DADOS/itr_cia_aberta_2026.zip")))
                .andExpect(jsonPath(trimestre + ".outrasVersoes[*]", empty()))
                // o acumulado do ano está ao lado, com o próprio início
                .andExpect(jsonPath(
                        "$.contas[?(@.codigo=='3.04.06' && @.inicio=='2026-01-01')].valor", contains(15039000000L)));
        // o mesmo trimestre de 2025, como a coluna comparativa do ITR 3T26 o publica
        mvc.perform(get(API + ITAUSA + "/demonstracoes?demonstracao=DRE&escopo=ind&periodo=2025-09-30"))
                .andExpect(jsonPath("$.versoes[0].coluna").value("PENULTIMO"))
                .andExpect(jsonPath("$.contas[0].origem.coluna").value("PENULTIMO"))
                .andExpect(jsonPath(
                        "$.contas[?(@.codigo=='3.04.06' && @.inicio=='2025-07-01')].valor", contains(4327000000L)));
    }

    /** Aceite: a reapresentação da DFP 2025 da Aegea aparece como duas versões, não como uma sobrescrita. */
    @Test
    void reapresentacaoDaAegeaEmDuasVersoes() throws Exception {
        mvc.perform(get(API + AEGEA + "/demonstracoes?demonstracao=DRE&escopo=con"))
                .andExpect(jsonPath("$.periodo").value("2025-12-31"))
                .andExpect(jsonPath("$.periodosDisponiveis", contains("2023-12-31", "2024-12-31", "2025-12-31")))
                .andExpect(jsonPath("$.versoes[*].versao", contains(1, 2)))
                .andExpect(jsonPath("$.versoes[*].documento", contains(156154, 156163)))
                .andExpect(jsonPath("$.versoes[*].entregaEm", contains("2026-04-11", "2026-04-13")))
                .andExpect(jsonPath("$.versoes[*].conteudoPublicado", contains(false, true)))
                .andExpect(jsonPath("$.versoes[0].contas").value(nullValue()))
                .andExpect(jsonPath("$.versoes[*].selecionada", contains(false, true)))
                .andExpect(jsonPath("$.estado").value("informado"))
                .andExpect(jsonPath("$.contas[?(@.codigo=='3.11')].valor", contains(1280100000)));
        // 2024: a DFP 2024 (três versões, só a v3 com contas) e a coluna comparativa da DFP 2025 v2
        mvc.perform(get(API + AEGEA + "/demonstracoes?demonstracao=DRE&escopo=con&periodo=2024-12-31"))
                .andExpect(jsonPath("$.versoes[*].documento", contains(145563, 145588, 151964, 156163)))
                .andExpect(jsonPath("$.versoes[*].coluna", contains("ULTIMO", "ULTIMO", "ULTIMO", "PENULTIMO")))
                .andExpect(jsonPath("$.versoes[3].selecionada").value(true))
                .andExpect(jsonPath("$.contas[?(@.codigo=='3.11')].valor", contains(1803468000)))
                .andExpect(jsonPath("$.contas[?(@.codigo=='3.11')].origem.linha", contains(50)))
                .andExpect(jsonPath("$.contas[?(@.codigo=='3.11')].outrasVersoes[0].valor", contains(2396851000L)))
                .andExpect(
                        jsonPath("$.contas[?(@.codigo=='3.11')].outrasVersoes[0].origem.documento", contains(151964)))
                .andExpect(jsonPath("$.contas[?(@.codigo=='3.11')].outrasVersoes[0].origem.linha", contains(51)))
                .andExpect(jsonPath(
                        "$.contas[?(@.codigo=='3.11')].outrasVersoes[0].origem.sha256", contains(dfp2024.sha256())))
                .andExpect(jsonPath("$.contas[?(@.codigo=='3.11.01')].valor", contains(104025000)))
                .andExpect(jsonPath("$.contas[?(@.codigo=='3.11.01')].outrasVersoes[0].valor", contains(773875000)));
    }

    /** Aceite: a consulta com data de corte não enxerga documento entregue depois dela. */
    @Test
    void dataDeCorte() throws Exception {
        var corte = mvc.perform(get(API + AEGEA + "/demonstracoes?demonstracao=DRE&escopo=con&periodo=2024-12-31"
                        + "&corte=2026-01-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leitura").value("vigente-no-corte"))
                .andExpect(jsonPath("$.corte").value("2026-01-01"))
                .andExpect(jsonPath("$.periodosDisponiveis", contains("2023-12-31", "2024-12-31")))
                .andExpect(jsonPath("$.versoes[*].documento", contains(145563, 145588, 151964)))
                .andExpect(jsonPath("$.versoes[2].selecionada").value(true))
                .andExpect(jsonPath("$.contas[?(@.codigo=='3.11')].valor", contains(2396851000L)))
                .andExpect(jsonPath("$.contas[*].outrasVersoes[*]", empty()))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        // nada da DFP 2025 (documentos 156154 e 156163, entregues em abril de 2026) na resposta
        assertThat(corte).doesNotContain("156154", "156163", "2026-04-1", "1803468");
        // entre as duas versões da DFP 2025, a vigente é a v1, que não tem contas nos dados abertos: sem número
        var entre = mvc.perform(get(API + AEGEA + "/demonstracoes?demonstracao=DRE&escopo=con&corte=2026-04-12"))
                .andExpect(jsonPath("$.periodo").value("2025-12-31"))
                .andExpect(jsonPath("$.estado").value("nao-localizado"))
                .andExpect(jsonPath("$.motivo", notNullValue()))
                .andExpect(jsonPath("$.versoes[*].documento", contains(156154)))
                .andExpect(jsonPath("$.contas", empty()))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(entre).doesNotContain("156163", "2026-04-13").contains("não estão nos arquivos de dados abertos");
        // o 2024 nesse mesmo corte: a DFP 2025 v1 (sem contas) traria 2024 reapresentado como comparativo. Ela não é
        // selecionada (os valores dela não são conhecidos), mas aparece em 'versoes' e num aviso
        mvc.perform(get(API + AEGEA + "/demonstracoes?demonstracao=DRE&escopo=con&periodo=2024-12-31"
                        + "&corte=2026-04-12"))
                .andExpect(jsonPath("$.estado").value("informado"))
                .andExpect(jsonPath("$.versoes[*].documento", contains(145563, 145588, 151964, 156154)))
                .andExpect(jsonPath("$.versoes[2].selecionada").value(true))
                .andExpect(jsonPath("$.versoes[3].selecionada").value(false))
                .andExpect(jsonPath("$.versoes[3].coluna").value("PENULTIMO"))
                .andExpect(jsonPath("$.versoes[3].conteudoPublicado").value(false))
                .andExpect(jsonPath("$.avisos", hasSize(1)))
                .andExpect(jsonPath("$.avisos[0]", containsString("documento 156154, entregue em 11/04/2026")))
                .andExpect(jsonPath("$.contas[?(@.codigo=='3.11')].valor", contains(2396851000L)));
        // antes de qualquer entrega
        mvc.perform(get(API + AEGEA + "/demonstracoes?demonstracao=DRE&escopo=con&corte=2020-01-01"))
                .andExpect(jsonPath("$.estado").value("nao-localizado"))
                .andExpect(jsonPath("$.periodo").value(nullValue()))
                .andExpect(jsonPath("$.periodosDisponiveis", empty()))
                .andExpect(jsonPath("$.motivo")
                        .value("Nenhum documento com esta demonstração neste escopo entregue até a data de corte."));
    }

    /** Itaúsa, ITR de 30/06/2026: v1 e v2 entregues em dias seguidos; o CSV só traz as contas da v2. */
    @Test
    void versaoSemContasNosDadosAbertos() throws Exception {
        mvc.perform(get(API + ITAUSA + "/demonstracoes?demonstracao=DRE&escopo=ind&periodo=2026-06-30"))
                .andExpect(jsonPath("$.versoes[*].documento", contains(160371, 160385)))
                .andExpect(jsonPath("$.versoes[*].conteudoPublicado", contains(false, true)))
                .andExpect(jsonPath(
                        "$.contas[?(@.codigo=='3.04.06' && @.inicio=='2026-04-01')].valor", contains(5583000000L)));
        mvc.perform(get(API + ITAUSA + "/demonstracoes?demonstracao=DRE&escopo=ind&periodo=2026-06-30"
                        + "&corte=2026-08-10"))
                .andExpect(jsonPath("$.estado").value("nao-localizado"))
                .andExpect(jsonPath("$.versoes[*].documento", contains(160371)))
                .andExpect(jsonPath("$.contas", empty()));
    }

    @Test
    void dmplComComponenteDoPatrimonio() throws Exception {
        mvc.perform(get(API + ITAUSA + "/demonstracoes?demonstracao=dmpl&escopo=individual"))
                .andExpect(jsonPath("$.demonstracao").value("DMPL"))
                .andExpect(jsonPath("$.periodo").value("2026-09-30"))
                .andExpect(jsonPath("$.contas[*].colunaDf", everyItem(notNullValue())))
                .andExpect(jsonPath(
                        "$.contas[?(@.codigo=='5.01' && @.colunaDf=='Capital Social Integralizado')].valor",
                        contains(83689000000L)));
    }

    @Test
    void lacunaForaDaCamadaEParametrosInvalidos() throws Exception {
        mvc.perform(get(API + "03237583000167/demonstracoes?demonstracao=BPA&escopo=con"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companhia.nome").value("Copa Energia S.A."))
                .andExpect(jsonPath("$.companhia.participacaoFre").value(48.93))
                .andExpect(jsonPath("$.estado").value("nao-localizado"))
                .andExpect(jsonPath("$.motivo", not(empty())))
                .andExpect(jsonPath("$.contas", empty()));
        // BPA consolidado da Itaúsa não está no recorte: nenhuma publicação, nenhum zero
        mvc.perform(get(API + ITAUSA + "/demonstracoes?demonstracao=BPA&escopo=con"))
                .andExpect(jsonPath("$.estado").value("nao-localizado"))
                .andExpect(jsonPath("$.versoes", empty()))
                .andExpect(jsonPath("$.contas", empty()));
        mvc.perform(get(API + "33000167000101/demonstracoes?demonstracao=DRE&escopo=con"))
                .andExpect(status().isNotFound());
        mvc.perform(get(API + "123/demonstracoes?demonstracao=DRE&escopo=con")).andExpect(status().isBadRequest());
        mvc.perform(get(API + ITAUSA + "/demonstracoes?demonstracao=DOAR&escopo=con"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(API + ITAUSA + "/demonstracoes?demonstracao=DRE")).andExpect(status().isBadRequest());
        mvc.perform(get(API + ITAUSA + "/demonstracoes?escopo=ind")).andExpect(status().isBadRequest());
        mvc.perform(get(API + ITAUSA + "/demonstracoes?demonstracao=DRE&escopo=ind&periodo=30/09/2026"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(API + ITAUSA + "/demonstracoes?demonstracao=DRE&escopo=ind&corte=ontem"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reimportarNaoGravaEmDobroEConteudoDiferenteNaoSobrescreve() throws Exception {
        assertThat(demonstracoes.gravar(ler(Formulario.ITR, 2026)))
                .isEqualTo(new DemonstracoesCompletas.Resumo(0, 0, 0));
        assertThat(banco.queryForObject("select count(*) from demonstracao_conta", Integer.class))
                .isEqualTo(64 + 64 + 856);
        var arquivos = DemonstracoesAmostra.arquivos(Formulario.ITR, 2026);
        var nome = "itr_cia_aberta_DRE_ind_2026.csv";
        var alterado = new String(arquivos.get(nome), StandardCharsets.ISO_8859_1)
                .replace(";4910000.0000000000;", ";4910001.0000000000;");
        arquivos.put(nome, alterado.getBytes(StandardCharsets.ISO_8859_1));
        var lote = leitor.ler(Formulario.ITR, CompanhiasAmostra.zip(arquivos), 2026, demonstracoes.cnpjs(), COLETA);
        assertThatThrownBy(() -> demonstracoes.gravar(lote))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Versão existente com contas diferentes");
        assertThat(banco.queryForList(
                        "select valor_informado from demonstracao_conta where codigo_conta='3.04.06'"
                                + " and inicio_periodo='2026-07-01' and fim_periodo='2026-09-30'",
                        java.math.BigDecimal.class))
                .singleElement()
                .satisfies(v -> assertThat(v).isEqualByComparingTo("4910000"));
    }

    /**
     * Uma coleta mais nova que não traz mais as contas de uma versão (como acontece quando a CVM recebe uma versão
     * nova e o CSV passa a trazer só ela) não apaga o que já foi gravado.
     */
    @Test
    void contasGravadasFicamQuandoOArquivoNovoNaoAsTraz() throws Exception {
        var arquivos = DemonstracoesAmostra.arquivos(Formulario.ITR, 2026);
        for (var nome : List.of(
                "itr_cia_aberta_DRE_ind_2026.csv",
                "itr_cia_aberta_DMPL_ind_2026.csv",
                "itr_cia_aberta_BPA_ind_2026.csv")) {
            var linhas = new String(arquivos.get(nome), StandardCharsets.ISO_8859_1).split("(?<=\r\n)");
            var sem3t26 = new StringBuilder();
            for (var l : linhas) if (!l.startsWith("61.532.644/0001-15;2026-09-30;1;")) sem3t26.append(l);
            arquivos.put(nome, sem3t26.toString().getBytes(StandardCharsets.ISO_8859_1));
        }
        var lote = leitor.ler(Formulario.ITR, CompanhiasAmostra.zip(arquivos), 2026, demonstracoes.cnpjs(), COLETA);
        assertThat(lote.documentos()).hasSize(2);
        assertThat(demonstracoes.gravar(lote)).isEqualTo(new DemonstracoesCompletas.Resumo(0, 0, 0));
        mvc.perform(get(API + ITAUSA + "/demonstracoes?demonstracao=DRE&escopo=ind&periodo=2026-09-30"))
                .andExpect(jsonPath("$.estado").value("informado"))
                .andExpect(jsonPath("$.contas", hasSize(60)));
    }

    @Test
    void entregaComOutroLinkFalha() throws Exception {
        var arquivos = DemonstracoesAmostra.arquivos(Formulario.DFP, 2024);
        var nome = "dfp_cia_aberta_2024.csv";
        var alterado = new String(arquivos.get(nome), StandardCharsets.ISO_8859_1)
                .replace("NumeroSequencialDocumento=151964", "NumeroSequencialDocumento=151964&x=1");
        arquivos.put(nome, alterado.getBytes(StandardCharsets.ISO_8859_1));
        var lote = leitor.ler(Formulario.DFP, CompanhiasAmostra.zip(arquivos), 2024, demonstracoes.cnpjs(), COLETA);
        assertThatThrownBy(() -> demonstracoes.gravar(lote))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Entrega existente com dados diferentes");
    }

    @Test
    void zipSemUmaDasDemonstracoesERecusado() throws Exception {
        var arquivos = DemonstracoesAmostra.arquivos(Formulario.DFP, 2024);
        arquivos.remove("dfp_cia_aberta_DVA_ind_2024.csv");
        assertThatThrownBy(() -> leitor.ler(
                        Formulario.DFP, CompanhiasAmostra.zip(arquivos), 2024, demonstracoes.cnpjs(), COLETA))
                .hasMessage("CSV não localizado: dfp_cia_aberta_DVA_ind_2024.csv");
        var semIndice = DemonstracoesAmostra.arquivos(Formulario.DFP, 2024);
        semIndice.remove("dfp_cia_aberta_2024.csv");
        assertThatThrownBy(() -> leitor.ler(
                        Formulario.DFP, CompanhiasAmostra.zip(semIndice), 2024, demonstracoes.cnpjs(), COLETA))
                .hasMessage("CSV não localizado: dfp_cia_aberta_2024.csv");
        // um arquivo em UTF-8 não casa com ÚLTIMO lido em latin-1: recusa, em vez de gravar texto trocado
        var utf8 = DemonstracoesAmostra.arquivos(Formulario.DFP, 2024);
        var nome = "dfp_cia_aberta_DRE_con_2024.csv";
        utf8.put(nome, new String(utf8.get(nome), StandardCharsets.ISO_8859_1).getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() ->
                        leitor.ler(Formulario.DFP, CompanhiasAmostra.zip(utf8), 2024, demonstracoes.cnpjs(), COLETA))
                .hasMessageContaining("ORDEM_EXERC desconhecida");
    }

    @Test
    void camadaFundaTemSeteCompanhiasComDemonstracoes() {
        assertThat(demonstracoes.cnpjs()).hasSize(7).contains(ITAUSA, AEGEA);
        assertThat(banco.queryForList("select distinct cnpj from demonstracao_entrega order by cnpj", String.class))
                .isEqualTo(List.of(AEGEA, ITAUSA));
    }
}
