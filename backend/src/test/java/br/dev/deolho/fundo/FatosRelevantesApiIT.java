package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.companhia.DocumentoIpe;
import java.time.Instant;
import java.util.HashSet;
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

/** Fatos relevantes e comunicados com o recorte real do IPE: gravação, reimportação, conflito e a API. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class FatosRelevantesApiIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Instant COLETA = Instant.parse("2026-12-06T13:00:00Z");
    private static final String BEMOBI = "09042817000105";

    @Autowired
    CompanhiasCvm leitor;

    @Autowired
    Companhias companhias;

    @Autowired
    FatosRelevantes fatos;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    MockMvc mvc;

    private CompanhiasCvm.LoteIpe ipe2025;

    @BeforeEach
    void importar() throws Exception {
        companhias.gravarUniverso(leitor.lerCadastro(CompanhiasAmostra.cadastro(), COLETA));
        // a Bemobi é lida, mas não está no universo do recorte: não é gravada
        var lidos = new HashSet<>(companhias.universo());
        lidos.add(BEMOBI);
        ipe2025 = leitor.lerIpe(CompanhiasAmostra.ipe(2025), 2025, lidos, COLETA);
        assertThat(ipe2025.documentos()).hasSize(16);
        assertThat(fatos.gravarIpe(ipe2025)).isEqualTo(15);
    }

    @Test
    void maisRecentesPrimeiroComOLinkEAOrigem() throws Exception {
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.BRADESCO + "/fatos-relevantes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companhia.cnpj").value(CompanhiasAmostra.BRADESCO))
                .andExpect(jsonPath("$.criterio").value(FatosRelevantes.CRITERIO))
                .andExpect(jsonPath("$.total").value(8))
                .andExpect(jsonPath("$.documentos", hasSize(8)))
                .andExpect(jsonPath("$.documentos[0].dataEntrega").value("2025-12-18"))
                .andExpect(jsonPath("$.documentos[0].categoria").value("Fato Relevante"))
                .andExpect(jsonPath("$.documentos[0].tipo").value(nullValue()))
                .andExpect(jsonPath("$.documentos[0].assunto")
                        .value(org.hamcrest.Matchers.startsWith("Aprovação de proposta para pagamento de juros")))
                .andExpect(jsonPath("$.documentos[0].versao").value(1))
                .andExpect(jsonPath("$.documentos[0].linkDocumento")
                        .value(org.hamcrest.Matchers.startsWith(
                                "https://www.rad.cvm.gov.br/ENET/frmDownloadDocumento.aspx?")))
                .andExpect(jsonPath("$.documentos[0].origem.arquivo").value("ipe_cia_aberta_2025.csv"))
                .andExpect(jsonPath("$.documentos[0].origem.linha").value(19))
                .andExpect(jsonPath("$.documentos[0].origem.arquivoSha256").value(ipe2025.sha256()))
                .andExpect(jsonPath("$.documentos[0].origem.fonteUrl")
                        .value("https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/IPE/DADOS/ipe_cia_aberta_2025.zip"))
                .andExpect(jsonPath("$.documentos[1].dataEntrega").value("2025-10-29"))
                .andExpect(jsonPath("$.documentos[1].categoria").value("Comunicado ao Mercado"))
                .andExpect(jsonPath("$.documentos[7].dataEntrega").value("2025-02-07"));
    }

    @Test
    void limiteEOrdemNoMesmoDia() throws Exception {
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.BRADESCO + "/fatos-relevantes?limite=2"))
                .andExpect(jsonPath("$.total").value(8))
                .andExpect(jsonPath("$.documentos", hasSize(2)));
        // a Petrobras entregou dois documentos no mesmo protocolo e no mesmo dia; a ordem é a do link
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.PETROBRAS + "/fatos-relevantes"))
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath(
                        "$.documentos[*].dataEntrega",
                        contains("2025-11-28", "2025-10-29", "2025-02-20", "2025-02-20", "2025-01-29")))
                .andExpect(jsonPath("$.documentos[1].assunto").value(nullValue()))
                .andExpect(jsonPath("$.documentos[1].especie")
                        .value(org.hamcrest.Matchers.startsWith("Declaração de Alienação")))
                .andExpect(jsonPath("$.documentos[2].origem.linha").value(9))
                .andExpect(jsonPath("$.documentos[3].origem.linha").value(10))
                .andExpect(jsonPath("$.documentos[4].tipoApresentacao").value("RE - Reapresentação Espontânea"))
                .andExpect(jsonPath("$.documentos[4].versao").value(2));
    }

    @Test
    void limiteForaDaFaixaCnpjInvalidoOuForaDoUniverso() throws Exception {
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.BRADESCO + "/fatos-relevantes?limite=0"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.BRADESCO + "/fatos-relevantes?limite=101"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.BRADESCO + "/fatos-relevantes?limite=100"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/companhias/123/fatos-relevantes")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/companhias/" + BEMOBI + "/fatos-relevantes")).andExpect(status().isNotFound());
        mvc.perform(get("/api/companhias/" + CompanhiasAmostra.AERIS + "/fatos-relevantes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.documentos", hasSize(0)));
        assertThatThrownBy(() -> fatos.recentes(CompanhiasAmostra.BRADESCO, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> fatos.recentes(CompanhiasAmostra.BRADESCO, 101))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(fatos.recentes(CompanhiasAmostra.BRADESCO, 1).orElseThrow().documentos())
                .hasSize(1);
    }

    @Test
    void reimportarNaoDuplicaEDocumentoAlteradoFalhaSemSobrescrever() {
        var regerado = new CompanhiasCvm.LoteIpe(2025, ipe2025.documentos(), ipe2025.fonte(), "f".repeat(64), COLETA);
        assertThat(fatos.gravarIpe(regerado)).isZero();
        assertThat(banco.queryForObject("select count(*) from ipe_documento", Integer.class))
                .isEqualTo(15);
        var d = ipe2025.documentos().stream()
                .filter(x -> x.cnpj().equals(CompanhiasAmostra.BRADESCO))
                .findFirst()
                .orElseThrow();
        var alterado = new DocumentoIpe(
                d.cnpj(),
                d.codigoCvm(),
                d.denominacao(),
                d.dataReferencia(),
                d.dataEntrega(),
                d.categoria(),
                d.tipo(),
                d.especie(),
                "outro assunto",
                d.tipoApresentacao(),
                d.protocolo(),
                d.versao(),
                d.link(),
                d.arquivo(),
                d.linha());
        var conflito = new CompanhiasCvm.LoteIpe(2025, List.of(alterado), ipe2025.fonte(), ipe2025.sha256(), COLETA);
        assertThatThrownBy(() -> fatos.gravarIpe(conflito)).hasMessageContaining("dados diferentes");
        assertThat(banco.queryForObject(
                        "select assunto from ipe_documento where link_documento=?", String.class, d.link()))
                .isEqualTo(d.assunto());
    }
}
