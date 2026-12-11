package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.holding.Importacao;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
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
 * Motor da holding de ponta a ponta sobre o recorte real (src/test/resources/itausa/i3-motor): ZIPs da CVM montados
 * com as linhas do recorte, as páginas do PDF do ITR, a V23 e a API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class HoldingsApiIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    static final String ITAUSA = "61532644000115";
    static final String AEGEA = "08827501000158";
    /** Data fixa da importação: as amostras do frontend saem iguais em qualquer máquina. */
    static final Instant IMPORTACAO = Instant.parse("2026-12-10T22:00:00Z");

    @Autowired
    HoldingsCvm leitor;

    @Autowired
    HoldingsGravadas gravadas;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    MockMvc mvc;

    private Importacao.Lote lote;

    static byte[] recorte(String nome) throws Exception {
        try (var in = HoldingsApiIT.class.getResourceAsStream("/itausa/i3-motor/" + nome)) {
            return in.readAllBytes();
        }
    }

    static Importacao.Fontes fontes(HoldingsCvm leitor) throws Exception {
        var itr = new LinkedHashMap<String, byte[]>();
        for (var nome : List.of(
                "itr_cia_aberta_2026.csv",
                "itr_cia_aberta_DRE_ind_2026.csv",
                "itr_cia_aberta_DRE_con_2026.csv",
                "itr_cia_aberta_DFC_MI_ind_2026.csv")) itr.put(nome, recorte(nome));
        // um CSV que o motor não usa, como no ZIP real
        itr.put("itr_cia_aberta_DVA_con_2026.csv", "CNPJ_CIA;X\r\n".getBytes());
        var fre = new LinkedHashMap<String, byte[]>();
        for (var nome : List.of("fre_cia_aberta_2026.csv", "fre_cia_aberta_participacao_sociedade_2026.csv"))
            fre.put(nome, recorte(nome));
        var pacote = CompanhiasAmostra.zip(Map.of(
                "162174_007617_paginas.pdf", recorte("itr-2026-09-30-doc162174-paginas.pdf"),
                "FormularioCadastral.xml", "<x/>".getBytes()));
        return leitor.fontes(
                CompanhiasAmostra.zip(itr), CompanhiasAmostra.zip(fre), pacote, "itr-2026-09-30-doc162174-v1.zip");
    }

    @BeforeEach
    void importar() throws Exception {
        lote = Importacao.montar(fontes(leitor));
        assertThat(gravadas.gravar(lote, IMPORTACAO)).isTrue();
    }

    @Test
    void reimportarNaoGravaEmDobro() throws Exception {
        assertThat(gravadas.gravar(Importacao.montar(fontes(leitor)), IMPORTACAO.plusSeconds(60)))
                .isFalse();
        assertThat(banco.queryForObject("SELECT count(*) FROM holding_importacao", Integer.class))
                .isEqualTo(1);
        assertThat(banco.queryForObject("SELECT count(*) FROM holding_verificacao WHERE NOT aprovada", Integer.class))
                .isZero();
    }

    @Test
    void conciliacoesDaItausa() throws Exception {
        mvc.perform(get("/api/holdings/61.532.644-0001-15/conciliacoes")).andExpect(status().isOk());
        mvc.perform(get("/api/holdings/" + ITAUSA + "/conciliacoes?periodo=2026-09-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.holding.nome").value("Itaúsa S.A."))
                .andExpect(jsonPath("$.papel").value("holding"))
                .andExpect(jsonPath("$.periodo").value("2026-09-30"))
                .andExpect(jsonPath("$.importadoEm").value("2026-12-10T22:00:00Z"))
                .andExpect(jsonPath("$.verificacoes[?(@.regra=='soma-contra-3.04.06')].aprovada")
                        .value(contains(true)))
                // proventos recebidos: R$ 5.503 mi na DFC × R$ 5.564 mi no RI
                .andExpect(jsonPath("$.conciliacoes[?(@.tipo=='proventos-recebidos')].estado")
                        .value(contains("divergente-sem-causa")))
                .andExpect(jsonPath("$.conciliacoes[?(@.tipo=='proventos-recebidos')].etapas[0].valor.valor")
                        .value(contains(5503)))
                .andExpect(jsonPath("$.conciliacoes[?(@.tipo=='proventos-recebidos')].etapas[0].valor.origem.arquivo")
                        .value(contains("itr_cia_aberta_2026.zip/itr_cia_aberta_DFC_MI_ind_2026.csv")))
                .andExpect(jsonPath("$.conciliacoes[?(@.tipo=='proventos-recebidos')].etapas[1].valor.origem.rotulo")
                        .value(contains("gerencial, RI")))
                .andExpect(jsonPath("$.conciliacoes[?(@.tipo=='proventos-pagos')].estado")
                        .value(contains("conciliado")))
                .andExpect(jsonPath(
                                "$.conciliacoes[?(@.tipo=='participacao' && @.comparacao=='fre-x-nota' && @.investida.chave=='aegea')].estado")
                        .value(contains("divergente-com-causa-declarada")))
                .andExpect(jsonPath(
                                "$.conciliacoes[?(@.tipo=='equivalencia' && @.investida.chave=='copa-energia')].diferenca.valor")
                        .value(contains(nullValue())))
                .andExpect(jsonPath(
                                "$.conciliacoes[?(@.tipo=='equivalencia' && @.investida.chave=='copa-energia')].estado")
                        .value(contains("sem-fonte-para-comparar")));
    }

    @Test
    void conciliacoesDeUmaInvestida() throws Exception {
        mvc.perform(get("/api/holdings/" + AEGEA + "/conciliacoes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.papel").value("investida"))
                .andExpect(jsonPath("$.investida.chave").value("aegea"))
                .andExpect(jsonPath("$.holding.cnpj").value(ITAUSA))
                .andExpect(jsonPath("$.conciliacoes[*].investida.chave", everyItem(org.hamcrest.Matchers.is("aegea"))))
                .andExpect(jsonPath("$.conciliacoes[?(@.tipo=='equivalencia')].causas[*].origem.pagina")
                        .value(org.hamcrest.Matchers.containsInAnyOrder(63, 40)));
        mvc.perform(get("/api/holdings/11111111000111/conciliacoes")).andExpect(status().isNotFound());
        mvc.perform(get("/api/holdings/123/conciliacoes")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/holdings/" + ITAUSA + "/conciliacoes?periodo=2026-06-30"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/holdings/" + ITAUSA + "/conciliacoes?periodo=set"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void somaDasPartesDe30DeOutubro() throws Exception {
        mvc.perform(get("/api/holdings/" + ITAUSA + "/soma-das-partes?data=2026-10-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rotulo").value("gerencial, RI"))
                .andExpect(jsonPath("$.valorLiquido.valor").value(174734))
                .andExpect(jsonPath("$.valorLiquido.estado").value("calculado"))
                .andExpect(jsonPath("$.valorLiquidoConfere").value(true))
                .andExpect(jsonPath("$.avisos[1]", containsString("(30/09/2026, 30/10/2026)")))
                .andExpect(jsonPath("$.valorMercadoHolding.valor.valor").value(139532))
                .andExpect(jsonPath("$.desconto.valor").value(20.15))
                .andExpect(jsonPath("$.entradas", hasSize(10)))
                .andExpect(jsonPath("$.entradas[0].investida.chave").value("itau-unibanco"))
                .andExpect(jsonPath("$.entradas[0].participacao.valor").value(37.5))
                .andExpect(jsonPath("$.entradas[0].valor.origem.url").value(Importacao.URL_QUADRO))
                .andExpect(jsonPath("$.entradas[0].valor.origem.sha256").value(nullValue()))
                .andExpect(jsonPath("$.sensibilidade[0].efeito.valor").value(-16000.1))
                .andExpect(jsonPath("$.sensibilidade[0].efeitoPercentual.valor").value(-9.16))
                .andExpect(jsonPath("$.rotuloSensibilidade").value("cálculo, não projeção"))
                .andExpect(jsonPath("$.datasBase", contains("2026-09-30", "2026-10-30")))
                .andExpect(jsonPath("$.datasDisponiveis", contains("2026-09-30", "2026-10-30")));
        mvc.perform(get("/api/holdings/" + ITAUSA + "/soma-das-partes?data=2026-09-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorLiquido.valor").value(199225))
                .andExpect(jsonPath("$.desconto.valor").value(17.87))
                .andExpect(jsonPath("$.entradas[0].valor.origem.pagina").value(31))
                .andExpect(jsonPath("$.entradas[0].valor.origem.documento").value("162174"));
    }

    @Test
    void recusaDatasDiferentes() throws Exception {
        mvc.perform(get("/api/holdings/" + ITAUSA + "/soma-das-partes?data=2026-10-30&dataValorDeMercado=2026-09-30"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.erro").value("datas-diferentes"))
                .andExpect(jsonPath("$.mensagem", containsString("mesma data")));
        mvc.perform(get("/api/holdings/" + ITAUSA + "/soma-das-partes?data=2026-10-15"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/holdings/" + ITAUSA + "/soma-das-partes?data=2026-10-30&dataValorDeMercado=2026-10-15"))
                .andExpect(status().isNotFound());
    }

    @Test
    void somaDasPartesDeUmaInvestida() throws Exception {
        mvc.perform(get("/api/holdings/" + AEGEA + "/soma-das-partes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.papel").value("investida"))
                .andExpect(jsonPath("$.data").value("2026-10-30"))
                .andExpect(jsonPath("$.entradas", hasSize(1)))
                .andExpect(jsonPath("$.entradas[0].valor.valor").value(6233))
                .andExpect(jsonPath("$.entradas[0].nota").value("valor estimado pela Itaúsa, não é cotação"))
                .andExpect(jsonPath("$.pesoNoValorLiquido.valor").value(3.57))
                .andExpect(jsonPath("$.sensibilidade", hasSize(1)));
    }

    /** Nenhum CPF (formatado ou só dígitos de 11 posições isolados) nas respostas. */
    @Test
    void respostasSemCpf() throws Exception {
        var cpf = Pattern.compile("\\b\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}\\b|(?<![\\d/])\\d{11}(?![\\d/])");
        for (var rota : rotas().values()) {
            var corpo = mvc.perform(get(rota)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(cpf.matcher(corpo).find()).as(rota).isFalse();
        }
    }

    static Map<String, Map<String, String>> amostras() {
        var porCnpj = new LinkedHashMap<String, Map<String, String>>();
        for (var cnpj : List.of(ITAUSA, AEGEA)) {
            var rotas = new LinkedHashMap<String, String>();
            rotas.put("/api/holdings/" + cnpj + "/conciliacoes?periodo=2026-09-30", null);
            rotas.put("/api/holdings/" + cnpj + "/soma-das-partes?data=2026-10-30", null);
            rotas.put("/api/holdings/" + cnpj + "/soma-das-partes?data=2026-09-30", null);
            porCnpj.put(cnpj, rotas);
        }
        return porCnpj;
    }

    static Map<String, String> rotas() {
        var todas = new LinkedHashMap<String, String>();
        amostras().values().forEach(m -> m.keySet().forEach(r -> todas.put(r, r)));
        return todas;
    }

    /**
     * Amostras do frontend ({@code frontend/scripts/amostras/itausa-i3-motor-<cnpj>.json}): um objeto por CNPJ, com a
     * resposta real de cada rota, indexada pelo caminho. Se o contrato mudar, este teste falha. Para regerar:
     * {@code ./ferramentas/testar.sh verify -Dit.test=HoldingsApiIT -Damostras.atualizar=true}. O SHA-256 dos CSVs nas
     * amostras é o dos ZIPs montados com o recorte; o do PDF é o do recorte de páginas.
     */
    @Test
    void amostrasDoFrontendSaoARespostaDaApi() throws Exception {
        var json = new ObjectMapper();
        var pasta = Path.of("../frontend/scripts/amostras");
        var atualizar = Boolean.getBoolean("amostras.atualizar");
        for (var cnpj : amostras().entrySet()) {
            var objeto = JsonNodeFactory.instance.objectNode();
            for (var rota : cnpj.getValue().keySet()) {
                var corpo = mvc.perform(get(rota))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);
                objeto.set(rota, json.readTree(corpo));
            }
            var arquivo = pasta.resolve("itausa-i3-motor-" + cnpj.getKey() + ".json");
            if (atualizar || !Files.exists(arquivo))
                Files.writeString(arquivo, json.writerWithDefaultPrettyPrinter().writeValueAsString(objeto) + "\n");
            else
                assertThat(json.readTree(Files.readString(arquivo)))
                        .as(arquivo.toString())
                        .isEqualTo(objeto);
        }
    }
}
