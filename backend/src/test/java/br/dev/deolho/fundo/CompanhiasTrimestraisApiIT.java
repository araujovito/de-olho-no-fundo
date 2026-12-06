package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.companhia.CamadaTrimestral;
import br.dev.deolho.fundo.companhia.Indicador;
import br.dev.deolho.fundo.companhia.Numero;
import java.time.Instant;
import java.util.EnumMap;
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

/** O ITR com o recorte real: gravação, reimportação, conflito e a API dos trimestres. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class CompanhiasTrimestraisApiIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Instant COLETA = Instant.parse("2026-12-06T13:00:00Z");

    @Autowired
    CompanhiasCvm leitor;

    @Autowired
    Companhias companhias;

    @Autowired
    CompanhiasTrimestrais trimestrais;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    MockMvc mvc;

    private CompanhiasCvm.LoteItr itr2025;

    @BeforeEach
    void importar() throws Exception {
        companhias.gravarUniverso(leitor.lerCadastro(CompanhiasAmostra.cadastro(), COLETA));
        itr2025 = leitor.lerItr(CompanhiasAmostra.itr(2025), 2025, companhias.universo(), COLETA);
        assertThat(trimestrais.gravarItr(itr2025)).isEqualTo(5);
    }

    @Test
    void trimestresComOsDoisPeriodosEProveniencia() throws Exception {
        mvc.perform(get("/api/companhias/33.000.167-0001-01/trimestres")).andExpect(status().isOk());
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.PETROBRAS + "/trimestres"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companhia.cnpj").value(CompanhiasAmostra.PETROBRAS))
                .andExpect(
                        jsonPath("$.trimestres[*].dataReferencia", contains("2025-03-31", "2025-06-30", "2025-09-30")))
                .andExpect(jsonPath("$.trimestres[2].versao").value(1))
                .andExpect(jsonPath("$.trimestres[2].dataEntrega").value("2025-11-06"))
                .andExpect(jsonPath("$.trimestres[2].idDocumento").value(152792))
                .andExpect(
                        jsonPath("$.trimestres[2].linkDocumento")
                                .value(
                                        "http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=152792"))
                .andExpect(jsonPath("$.trimestres[2].base").value("CONSOLIDADO"))
                .andExpect(jsonPath("$.trimestres[2].plano").value("EMPRESAS"))
                .andExpect(jsonPath("$.trimestres[2].fonteUrl")
                        .value("https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/ITR/DADOS/itr_cia_aberta_2025.zip"))
                .andExpect(jsonPath("$.trimestres[2].arquivoSha256").value(itr2025.sha256()))
                .andExpect(jsonPath("$.trimestres[2].periodoTrimestre.inicio").value("2025-07-01"))
                .andExpect(jsonPath("$.trimestres[2].periodoTrimestre.fim").value("2025-09-30"))
                .andExpect(jsonPath("$.trimestres[2].periodoAcumulado.inicio").value("2025-01-01"))
                .andExpect(jsonPath("$.trimestres[2].periodoAcumulado.fim").value("2025-09-30"))
                .andExpect(jsonPath(
                        "$.trimestres[2].numeros[*].indicador",
                        contains(
                                "ATIVO_TOTAL",
                                "CAIXA_E_EQUIVALENTES",
                                "EMPRESTIMOS_CIRCULANTE",
                                "EMPRESTIMOS_NAO_CIRCULANTE",
                                "PATRIMONIO_LIQUIDO",
                                "RECEITA",
                                "LUCRO_LIQUIDO")))
                .andExpect(jsonPath("$.trimestres[2].numeros[0].valorReais").value(1212038000000L))
                .andExpect(jsonPath("$.trimestres[2].numeros[0].arquivo").value("itr_cia_aberta_BPA_con_2025.csv"))
                .andExpect(jsonPath("$.trimestres[2].numeros[0].linha").value(35))
                .andExpect(jsonPath("$.trimestres[2].numeros[5].valorReais").value(127906000000L))
                .andExpect(jsonPath("$.trimestres[2].numeros[5].linha").value(92))
                .andExpect(jsonPath("$.trimestres[2].numeros[5].demonstracao").value("Demonstração do Resultado"))
                .andExpect(jsonPath("$.trimestres[2].acumulado[*].indicador", contains("RECEITA", "LUCRO_LIQUIDO")))
                .andExpect(jsonPath("$.trimestres[2].acumulado[0].valorReais").value(370178000000L))
                .andExpect(jsonPath("$.trimestres[2].acumulado[0].linha").value(91))
                .andExpect(jsonPath("$.trimestres[2].acumulado[1].valorReais").value(94952000000L))
                .andExpect(jsonPath("$.trimestres[2].calculos[0].indicador").value("DIVIDA_BRUTA"))
                .andExpect(jsonPath("$.trimestres[2].calculos[0].calculo").value(true))
                .andExpect(jsonPath("$.trimestres[2].calculos[0].valorReais").value(376083000000L))
                .andExpect(jsonPath("$.trimestres[2].calculos[1].valorReais").value(328408000000L))
                // 2º trimestre: vigente a versão 2, com a 1 ao lado
                .andExpect(jsonPath("$.trimestres[1].versao").value(2))
                .andExpect(jsonPath("$.trimestres[1].idDocumento").value(150784))
                .andExpect(jsonPath("$.trimestres[1].versoesEntregues[*].versao", contains(1, 2)))
                .andExpect(jsonPath("$.trimestres[1].numeros[5].valorReais").value(119128000000L))
                .andExpect(jsonPath("$.trimestres[1].acumulado[0].valorReais").value(242272000000L))
                // 1º trimestre: os dois períodos são o mesmo
                .andExpect(jsonPath("$.trimestres[0].periodoTrimestre.inicio").value("2025-01-01"))
                .andExpect(jsonPath("$.trimestres[0].periodoAcumulado.inicio").value("2025-01-01"))
                .andExpect(jsonPath("$.trimestres[0].acumulado[0].valorReais").value(123144000000L));
    }

    @Test
    void bancoESemConsolidado() throws Exception {
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.BRADESCO + "/trimestres"))
                .andExpect(jsonPath("$.trimestres", hasSize(1)))
                .andExpect(jsonPath("$.trimestres[0].plano").value("INSTITUICAO_FINANCEIRA"))
                .andExpect(jsonPath("$.trimestres[0].numeros[5].situacao").value("NAO_SE_APLICA"))
                .andExpect(jsonPath("$.trimestres[0].acumulado[0].situacao").value("NAO_SE_APLICA"))
                .andExpect(jsonPath("$.trimestres[0].acumulado[0].valorReais").value(nullValue()))
                .andExpect(jsonPath("$.trimestres[0].acumulado[1].valorReais").value(17382943000L))
                // o índice tem os três trimestres; só o de setembro está nas demonstrações do recorte
                .andExpect(jsonPath("$.trimestres[0].versoesEntregues", hasSize(1)));
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.TIM + "/trimestres"))
                .andExpect(jsonPath("$.trimestres[0].base").value("INDIVIDUAL"))
                .andExpect(jsonPath("$.trimestres[0].motivoBase").value("O ITR não tem demonstração consolidada."))
                .andExpect(jsonPath("$.trimestres[0].numeros[0].arquivo").value("itr_cia_aberta_BPA_ind_2025.csv"));
        assertThat(banco.queryForObject("select count(*) from itr_entrega", Integer.class))
                .isEqualTo(11);
    }

    @Test
    void cnpjInvalidoForaDoUniversoOuSemItr() throws Exception {
        mvc.perform(get("/api/companhias/123/trimestres")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/companhias/11222333000181/trimestres")).andExpect(status().isNotFound());
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.AERIS + "/trimestres"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trimestres", hasSize(0)));
    }

    @Test
    void reimportarNaoDuplicaEArquivoRegeradoMantemAPrimeiraProveniencia() {
        var regerado = new CompanhiasCvm.LoteItr(
                2025,
                itr2025.entregas(),
                itr2025.camadas(),
                List.of(),
                itr2025.fonte(),
                "f".repeat(64),
                COLETA.plusSeconds(3600));
        assertThat(trimestrais.gravarItr(regerado)).isZero();
        assertThat(banco.queryForObject("select count(*) from itr_camada_larga", Integer.class))
                .isEqualTo(5);
        // sete números por trimestre, mais receita e lucro acumulados
        assertThat(banco.queryForObject("select count(*) from itr_numero", Integer.class))
                .isEqualTo(45);
        assertThat(banco.queryForObject("select count(*) from itr_numero where periodo='ACUMULADO'", Integer.class))
                .isEqualTo(10);
        assertThat(banco.queryForObject(
                        "select count(*) from itr_camada_larga where arquivo_sha256=?", Integer.class, "f".repeat(64)))
                .isZero();
    }

    @Test
    void mesmaVersaoComAcumuladoDiferenteFalhaSemSobrescrever() {
        var t = itr2025.camadas().stream()
                .filter(c -> c.camada().cnpj().equals(CompanhiasAmostra.PETROBRAS))
                .findFirst()
                .orElseThrow();
        var acumulado = new EnumMap<>(t.acumulado());
        acumulado.put(Indicador.RECEITA, new Numero.NaoLocalizado("teste"));
        var conflito = new CompanhiasCvm.LoteItr(
                2025,
                List.of(),
                List.of(new CamadaTrimestral(t.camada(), t.periodos(), acumulado)),
                List.of(),
                itr2025.fonte(),
                itr2025.sha256(),
                COLETA);
        assertThatThrownBy(() -> trimestrais.gravarItr(conflito)).hasMessageContaining("valores diferentes");
        assertThat(banco.queryForObject(
                        """
                select situacao from itr_numero where cnpj=? and indicador='RECEITA' and periodo='ACUMULADO'
                    and data_referencia=?
                """,
                        String.class,
                        CompanhiasAmostra.PETROBRAS,
                        t.camada().dataReferencia()))
                .isEqualTo("INFORMADO");
    }

    @Test
    void entregaDoItrComOutroLinkFalha() {
        var e = itr2025.entregas().getFirst();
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
        var lote = new CompanhiasCvm.LoteItr(
                2025, List.of(outra), List.of(), List.of(), itr2025.fonte(), itr2025.sha256(), COLETA);
        assertThatThrownBy(() -> trimestrais.gravarItr(lote))
                .hasMessageContaining("Entrega existente com dados diferentes");
        assertThatThrownBy(() -> companhias.gravarEntregas("companhia", List.of(), "x", "0".repeat(64), null))
                .hasMessage("Tabela de entregas desconhecida: companhia");
    }
}
