package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.companhia.CamadaLarga;
import br.dev.deolho.fundo.companhia.Indicador;
import br.dev.deolho.fundo.companhia.Numero;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.EnumMap;
import java.util.LinkedHashMap;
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

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class CompanhiasApiIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Instant COLETA = Instant.parse("2026-12-06T13:00:00Z");
    private static final String LINK_PETROBRAS_2025 =
            "http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=155122";

    @Autowired
    CompanhiasCvm leitor;

    @Autowired
    Companhias companhias;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    MockMvc mvc;

    private CompanhiasCvm.LoteDfp dfp2025;

    @BeforeEach
    void importar() throws Exception {
        companhias.gravarUniverso(leitor.lerCadastro(CompanhiasAmostra.cadastro(), COLETA));
        var universo = companhias.universo();
        assertThat(companhias.gravarDfp(leitor.lerDfp(CompanhiasAmostra.dfp(2024), 2024, universo, COLETA)))
                .isEqualTo(2);
        dfp2025 = leitor.lerDfp(CompanhiasAmostra.dfp(2025), 2025, universo, COLETA);
        assertThat(companhias.gravarDfp(dfp2025)).isEqualTo(5);
    }

    @Test
    void listaDoUniversoComOUltimoExercicio() throws Exception {
        mvc.perform(get("/api/companhias"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.criterio").value(Companhias.CRITERIO))
                .andExpect(jsonPath("$.total").value(7))
                .andExpect(jsonPath("$.comDfp").value(6))
                .andExpect(jsonPath("$.companhias", hasSize(7)))
                // ordem alfabética pela denominação social; a Aeris não tem DFP no recorte
                .andExpect(jsonPath("$.companhias[0].companhia.cnpj").value(CompanhiasAmostra.AERIS))
                .andExpect(jsonPath("$.companhias[0].ultimoExercicio").value(nullValue()))
                .andExpect(
                        jsonPath("$.companhias[?(@.companhia.cnpj=='33000167000101')].ultimoExercicio.dataReferencia")
                                .value(contains("2025-12-31")))
                .andExpect(
                        jsonPath("$.companhias[?(@.companhia.cnpj=='13009717000146')].ultimoExercicio.dataReferencia")
                                .value(contains("2024-12-31")));
    }

    @Test
    void detalheComSerieAnualEProveniencia() throws Exception {
        // com pontuação (sem a barra, que não cabe no caminho) o CNPJ também é aceito
        mvc.perform(get("/api/companhias/33.000.167-0001-01")).andExpect(status().isOk());
        mvc.perform(get("/api/companhias/33000167000101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companhia.denominacaoSocial").value("PETRÓLEO BRASILEIRO S.A. - PETROBRAS"))
                .andExpect(jsonPath("$.companhia.setorAtividade").value("Petróleo e Gás"))
                .andExpect(jsonPath("$.companhia.tipoMercado").value("BOLSA"))
                .andExpect(jsonPath("$.companhia.cadastro.arquivo").value("cad_cia_aberta.csv"))
                .andExpect(jsonPath("$.companhia.cadastro.linha").value(13))
                .andExpect(jsonPath("$.companhia.cadastro.fonteUrl").value(CompanhiasCvm.FONTE_CADASTRO.toString()))
                .andExpect(jsonPath("$.exercicios[*].dataReferencia", contains("2024-12-31", "2025-12-31")))
                .andExpect(jsonPath("$.exercicios[1].versao").value(1))
                .andExpect(jsonPath("$.exercicios[1].dataEntrega").value("2026-03-05"))
                .andExpect(jsonPath("$.exercicios[1].idDocumento").value(155122))
                .andExpect(jsonPath("$.exercicios[1].linkDocumento").value(LINK_PETROBRAS_2025))
                .andExpect(jsonPath("$.exercicios[1].base").value("CONSOLIDADO"))
                .andExpect(jsonPath("$.exercicios[1].plano").value("EMPRESAS"))
                .andExpect(jsonPath("$.exercicios[1].arquivoSha256").value(dfp2025.sha256()))
                .andExpect(jsonPath("$.exercicios[1].fonteUrl")
                        .value("https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/DFP/DADOS/dfp_cia_aberta_2025.zip"))
                .andExpect(jsonPath(
                        "$.exercicios[1].numeros[*].indicador",
                        contains(
                                "ATIVO_TOTAL",
                                "CAIXA_E_EQUIVALENTES",
                                "EMPRESTIMOS_CIRCULANTE",
                                "EMPRESTIMOS_NAO_CIRCULANTE",
                                "PATRIMONIO_LIQUIDO",
                                "RECEITA",
                                "LUCRO_LIQUIDO")))
                .andExpect(jsonPath("$.exercicios[1].numeros[0].situacao").value("INFORMADO"))
                .andExpect(jsonPath("$.exercicios[1].numeros[0].valorReais").value(1223389000000L))
                .andExpect(jsonPath("$.exercicios[1].numeros[0].valorInformado").value(1223389000))
                .andExpect(jsonPath("$.exercicios[1].numeros[0].escala").value("MIL"))
                .andExpect(jsonPath("$.exercicios[1].numeros[0].codigoConta").value("1"))
                .andExpect(jsonPath("$.exercicios[1].numeros[0].descricaoConta").value("Ativo Total"))
                .andExpect(jsonPath("$.exercicios[1].numeros[0].demonstracao").value("Balanço Patrimonial Ativo"))
                .andExpect(jsonPath("$.exercicios[1].numeros[0].arquivo").value("dfp_cia_aberta_BPA_con_2025.csv"))
                .andExpect(jsonPath("$.exercicios[1].numeros[0].linha").value(20))
                .andExpect(jsonPath("$.exercicios[1].numeros[0].linhasRepetidas", hasSize(0)))
                .andExpect(jsonPath("$.exercicios[1].calculos[0].indicador").value("DIVIDA_BRUTA"))
                .andExpect(jsonPath("$.exercicios[1].calculos[0].calculo").value(true))
                .andExpect(jsonPath("$.exercicios[1].calculos[0].valorReais").value(384025000000L))
                .andExpect(jsonPath("$.exercicios[1].calculos[1].indicador").value("DIVIDA_LIQUIDA"))
                .andExpect(jsonPath("$.exercicios[1].calculos[1].rotulo").value("Dívida líquida (cálculo)"))
                .andExpect(jsonPath("$.exercicios[1].calculos[1].valorReais").value(348417000000L))
                .andExpect(jsonPath("$.exercicios[1].versoesEntregues", hasSize(1)));
    }

    @Test
    void entregaIndexadaMaisNovaNaoViraOrigemDosNumerosAntigos() throws Exception {
        banco.update(
                """
            insert into dfp_entrega(cnpj, data_referencia, versao, denominacao_informada, id_documento,
                data_entrega, link_documento, fonte_url, arquivo_csv, numero_linha, arquivo_sha256, coletado_em)
            select cnpj, date '2026-06-30', 1, denominacao_informada, 999001, date '2026-09-03',
                link_documento, fonte_url, arquivo_csv, numero_linha, arquivo_sha256, coletado_em
            from dfp_entrega where cnpj=? and data_referencia='2025-12-31' and versao=1
            """,
                CompanhiasAmostra.PETROBRAS);
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.PETROBRAS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ultimaEntregaIndexada.idDocumento").value(999001))
                .andExpect(jsonPath("$.ultimaEntregaIndexada.dataReferencia").value("2026-06-30"))
                .andExpect(jsonPath("$.exercicios[1].idDocumento").value(155122))
                .andExpect(jsonPath("$.exercicios[1].dataReferencia").value("2025-12-31"));
    }

    @Test
    void bancoComNaoSeAplicaEConsolidadoZeradoComMotivo() throws Exception {
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.BRADESCO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exercicios[0].plano").value("INSTITUICAO_FINANCEIRA"))
                .andExpect(jsonPath("$.exercicios[0].numeros[5].indicador").value("RECEITA"))
                .andExpect(jsonPath("$.exercicios[0].numeros[5].situacao").value("NAO_SE_APLICA"))
                .andExpect(jsonPath("$.exercicios[0].numeros[5].valorReais").value(nullValue()))
                .andExpect(jsonPath("$.exercicios[0].numeros[5].linha").value(nullValue()))
                .andExpect(jsonPath("$.exercicios[0].numeros[5].motivo").isString())
                .andExpect(
                        jsonPath("$.exercicios[0].calculos[*].situacao", contains("NAO_SE_APLICA", "NAO_SE_APLICA")));
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.TIM))
                .andExpect(jsonPath("$.exercicios[0].base").value("INDIVIDUAL"))
                .andExpect(jsonPath("$.exercicios[0].motivoBase")
                        .value("A demonstração consolidada foi entregue com ativo total zero."))
                .andExpect(jsonPath("$.exercicios[0].numeros[0].arquivo").value("dfp_cia_aberta_BPA_ind_2025.csv"));
        mvc.perform(get("/api/companhias/13009717000146"))
                .andExpect(jsonPath("$.exercicios[0].versao").value(2))
                .andExpect(jsonPath("$.exercicios[0].numeros[1].situacao").value("NAO_LOCALIZADO"))
                .andExpect(jsonPath("$.exercicios[0].versoesEntregues[*].versao", contains(1, 2)));
    }

    @Test
    void cnpjInvalidoOuForaDoUniverso() throws Exception {
        mvc.perform(get("/api/companhias/123")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/companhias/11222333000181")).andExpect(status().isNotFound());
        // sem o zero à esquerda, o CNPJ é recomposto
        mvc.perform(get("/api/companhias/2421421000111")).andExpect(status().isOk());
    }

    @Test
    void reimportarNaoDuplicaEArquivoRegeradoMantemAPrimeiraProveniencia() throws Exception {
        var regerado = new CompanhiasCvm.LoteDfp(
                2025,
                dfp2025.entregas(),
                dfp2025.camadas(),
                List.of(),
                dfp2025.fonte(),
                "f".repeat(64),
                COLETA.plusSeconds(3600));
        assertThat(companhias.gravarDfp(regerado)).isZero();
        assertThat(banco.queryForObject("select count(*) from dfp_camada_larga", Integer.class))
                .isEqualTo(7);
        assertThat(banco.queryForObject("select count(*) from dfp_numero", Integer.class))
                .isEqualTo(49);
        assertThat(banco.queryForObject(
                        "select count(*) from dfp_camada_larga where arquivo_sha256=?", Integer.class, "f".repeat(64)))
                .isZero();
    }

    @Test
    void mesmaVersaoComValorDiferenteFalhaSemSobrescrever() {
        var petrobras = dfp2025.camadas().stream()
                .filter(c -> c.cnpj().equals(CompanhiasAmostra.PETROBRAS))
                .findFirst()
                .orElseThrow();
        var numeros = new EnumMap<>(petrobras.numeros());
        numeros.put(Indicador.RECEITA, new Numero.NaoLocalizado("teste"));
        var alterada = new CamadaLarga(
                petrobras.cnpj(),
                petrobras.dataReferencia(),
                petrobras.versao(),
                petrobras.base(),
                null,
                petrobras.plano(),
                numeros);
        var conflito = new CompanhiasCvm.LoteDfp(
                2025, List.of(), List.of(alterada), List.of(), dfp2025.fonte(), dfp2025.sha256(), COLETA);
        assertThatThrownBy(() -> companhias.gravarDfp(conflito)).hasMessageContaining("valores diferentes");
        assertThat(banco.queryForObject(
                        "select situacao from dfp_numero where cnpj=? and indicador='RECEITA' and data_referencia='2025-12-31'",
                        String.class,
                        CompanhiasAmostra.PETROBRAS))
                .isEqualTo("INFORMADO");
    }

    @Test
    void entregaExistenteComOutroLinkFalha() {
        var e = dfp2025.entregas().getFirst();
        var outra = new br.dev.deolho.fundo.companhia.EntregaDfp(
                e.cnpj(),
                e.dataReferencia(),
                e.versao(),
                e.denominacao(),
                e.codigoCvm(),
                e.idDocumento(),
                e.dataEntrega(),
                e.linkDocumento() + "&x",
                e.arquivo(),
                e.linha());
        var lote = new CompanhiasCvm.LoteDfp(
                2025, List.of(outra), List.of(), List.of(), dfp2025.fonte(), dfp2025.sha256(), COLETA);
        assertThatThrownBy(() -> companhias.gravarDfp(lote))
                .hasMessageContaining("Entrega existente com dados diferentes");
    }

    @Test
    void versaoNovaViraVigenteEAAntigaFica() throws Exception {
        var petrobras = dfp2025.camadas().stream()
                .filter(c -> c.cnpj().equals(CompanhiasAmostra.PETROBRAS))
                .findFirst()
                .orElseThrow();
        var entrega = dfp2025.entregas().stream()
                .filter(e -> e.cnpj().equals(CompanhiasAmostra.PETROBRAS))
                .findFirst()
                .orElseThrow();
        var v2 = new br.dev.deolho.fundo.companhia.EntregaDfp(
                entrega.cnpj(),
                entrega.dataReferencia(),
                2,
                entrega.denominacao(),
                entrega.codigoCvm(),
                999999,
                entrega.dataEntrega().plusDays(10),
                "http://www.rad.cvm.gov.br/v2",
                entrega.arquivo(),
                entrega.linha());
        var numeros = new EnumMap<>(petrobras.numeros());
        numeros.put(Indicador.RECEITA, new Numero.NaoLocalizado("teste"));
        var camadaV2 = new CamadaLarga(
                petrobras.cnpj(), petrobras.dataReferencia(), 2, petrobras.base(), null, petrobras.plano(), numeros);
        var lote = new CompanhiasCvm.LoteDfp(
                2025, List.of(v2), List.of(camadaV2), List.of(), dfp2025.fonte(), dfp2025.sha256(), COLETA);
        assertThat(companhias.gravarDfp(lote)).isEqualTo(1);
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.PETROBRAS))
                .andExpect(jsonPath("$.exercicios[1].versao").value(2))
                .andExpect(jsonPath("$.exercicios[1].idDocumento").value(999999))
                .andExpect(jsonPath("$.exercicios[1].numeros[5].situacao").value("NAO_LOCALIZADO"))
                .andExpect(jsonPath("$.exercicios[1].versoesEntregues[*].versao", contains(1, 2)));
        assertThat(banco.queryForObject(
                        "select count(*) from dfp_camada_larga where cnpj=? and data_referencia='2025-12-31'",
                        Integer.class,
                        CompanhiasAmostra.PETROBRAS))
                .isEqualTo(2);
    }

    @Test
    void companhiaQueSaiDoCriterioFicaForaDaListaComOsDados() throws Exception {
        var cadastro = new String(CompanhiasAmostra.cadastro(), java.nio.charset.StandardCharsets.ISO_8859_1)
                .replaceAll("(02\\.421\\.421/0001-11;[^\\r\\n]*?;)ATIVO;", "$1CANCELADA;");
        companhias.gravarUniverso(
                leitor.lerCadastro(cadastro.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1), COLETA));
        assertThat(companhias.universo()).hasSize(6).doesNotContain(CompanhiasAmostra.TIM);
        mvc.perform(get("/api/companhias")).andExpect(jsonPath("$.total").value(6));
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.TIM))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exercicios", hasSize(1)));
    }

    /**
     * As amostras de companhias do frontend ({@code frontend/scripts/amostras/companhias.json} e
     * {@code companhia-<cnpj>.json}, servidas pelo {@code scripts/api-amostras.mjs} no job de acessibilidade) são as
     * respostas desta API sobre o recorte de teste: se o contrato mudar, este teste falha. Para regerar:
     * {@code ./ferramentas/testar.sh verify -Dit.test=CompanhiasApiIT -Damostras.atualizar=true}. O SHA-256 que elas
     * citam é o do ZIP montado com o recorte, não o do arquivo completo da CVM.
     */
    @Test
    void amostrasDoFrontendSaoARespostaDaApi() throws Exception {
        var json = new ObjectMapper();
        var pasta = Path.of("../frontend/scripts/amostras");
        var atualizar = Boolean.getBoolean("amostras.atualizar");
        var rotas = new LinkedHashMap<String, String>();
        rotas.put("companhias", "/api/companhias");
        for (var cnpj : companhias.universo().stream().sorted().toList())
            rotas.put("companhia-" + cnpj, "/api/companhias/" + cnpj);
        for (var rota : rotas.entrySet()) {
            var corpo = mvc.perform(get(rota.getValue()))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);
            var resposta = json.readTree(corpo);
            var arquivo = pasta.resolve(rota.getKey() + ".json");
            if (atualizar)
                Files.writeString(arquivo, json.writerWithDefaultPrettyPrinter().writeValueAsString(resposta) + "\n");
            else
                assertThat(json.readTree(Files.readString(arquivo)))
                        .as(arquivo.toString())
                        .isEqualTo(resposta);
        }
    }
}
