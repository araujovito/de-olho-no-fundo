package br.dev.deolho.fundo;

import static br.dev.deolho.fundo.DemonstracoesAmostra.AEGEA;
import static br.dev.deolho.fundo.DemonstracoesAmostra.ITAUSA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.Formulario;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 * Demonstrações completas com os arquivos reais da CVM, se estiverem em {@code CVM_CIA_DADOS}
 * ({@code dfp_cia_aberta_2021.zip} a {@code 2025} e {@code itr_cia_aberta_2021.zip} a {@code 2026}, como a CVM
 * publica). Importa a camada funda inteira, confere os critérios de aceite da fase I2 nos arquivos completos e grava
 * em {@code target/itausa-demonstracoes-oficial/contagem.tsv} a contagem por companhia e arquivo
 * (docs/itausa-demonstracoes.md).
 *
 * <p>As amostras do frontend ({@code frontend/scripts/amostras/itausa-i2-demonstracoes-<cnpj>.json}) são respostas
 * desta API sobre os arquivos completos, com o SHA-256 e as linhas reais: Itaúsa (DRE individual do 3T26) e Aegea (DRE
 * consolidada de 2024, com a reapresentação). Sem {@code -Damostras.atualizar=true}, o teste compara a resposta com
 * a amostra gravada. Para rodar, o diretório precisa estar montado no contêiner do Maven:
 *
 * <pre>
 * docker run --rm --network host -v "$PWD":/w -w /w -v /var/run/docker.sock:/var/run/docker.sock \
 *   -v deolho-m2:/root/.m2 -e TESTCONTAINERS_HOST_OVERRIDE=127.0.0.1 \
 *   -v ~/Documents/de-olho-no-fundo-dados/cvm-cia:/dados:ro -e CVM_CIA_DADOS=/dados \
 *   maven:3.9-eclipse-temurin-21 mvn -B -ntp -f backend/pom.xml verify -Dtest=QuadroTest \
 *   -Dsurefire.failIfNoSpecifiedTests=false -Dit.test=DemonstracoesDocumentosOficiaisIT -Damostras.atualizar=true
 * </pre>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class DemonstracoesDocumentosOficiaisIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    DemonstracoesCvm leitor;

    @Autowired
    DemonstracoesCompletas demonstracoes;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    MockMvc mvc;

    private final ObjectMapper json = new ObjectMapper();

    private JsonNode consultar(String rota) throws Exception {
        var corpo = mvc.perform(get(rota))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return json.readTree(corpo);
    }

    private static JsonNode conta(JsonNode resposta, String codigo, String inicio) {
        for (var c : resposta.get("contas"))
            if (c.get("codigo").asText().equals(codigo)
                    && (inicio == null || c.get("inicio").asText().equals(inicio))) return c;
        throw new AssertionError("conta " + codigo + " " + inicio + " ausente");
    }

    @Test
    void camadaFundaCompletaEAmostras() throws Exception {
        var dir = System.getenv("CVM_CIA_DADOS");
        assumeTrue(dir != null && Files.isDirectory(Path.of(dir)), "CVM_CIA_DADOS não definido");
        var d = Path.of(dir);
        var saida = Path.of("target/itausa-demonstracoes-oficial");
        Files.createDirectories(saida);
        var relatorio = new ArrayList<String>();
        relatorio.add("arquivo\tentregas\tversoes_com_contas\tcontas\trecusas\tsha256");
        var lotes = new LinkedHashMap<String, DemonstracoesCvm.Lote>();
        for (var f : Formulario.values())
            for (int ano = 2021; ano <= 2026; ano++) {
                var zip = d.resolve(f.zip(ano));
                if (!Files.exists(zip)) continue;
                var lote = leitor.ler(
                        f,
                        Files.readAllBytes(zip),
                        ano,
                        demonstracoes.cnpjs(),
                        Files.getLastModifiedTime(zip).toInstant());
                assertThat(lote.recusas()).as(f.zip(ano)).isEmpty();
                var r = demonstracoes.gravar(lote);
                lotes.put(f.zip(ano), lote);
                relatorio.add(f.zip(ano) + "\t" + lote.entregas().size() + "\t" + r.versoesComContasNovas() + "\t"
                        + r.contasNovas() + "\t" + lote.recusas().size() + "\t" + lote.sha256());
            }
        assertThat(lotes).hasSize(11);
        relatorio.add("");
        relatorio.add("cnpj\tentregas\tversoes_com_contas\tversoes_sem_contas\tcontas");
        banco.query(
                """
            select cnpj, count(*) as entregas, count(conteudo_sha256) as com, count(*) - count(conteudo_sha256) as sem,
                coalesce(sum(contas), 0) as contas
            from demonstracao_entrega group by cnpj order by cnpj
            """,
                rs -> {
                    relatorio.add(rs.getString("cnpj") + "\t" + rs.getInt("entregas") + "\t" + rs.getInt("com") + "\t"
                            + rs.getInt("sem") + "\t" + rs.getLong("contas"));
                });
        relatorio.add("");
        relatorio.add("cnpj\tdemonstracao\tescopo\tcontas");
        banco.query(
                """
            select cnpj, demonstracao, escopo, count(*) as contas from demonstracao_conta
            group by cnpj, demonstracao, escopo order by cnpj, demonstracao, escopo
            """,
                rs -> {
                    relatorio.add(rs.getString("cnpj") + "\t" + rs.getString("demonstracao") + "\t"
                            + rs.getString("escopo") + "\t" + rs.getLong("contas"));
                });
        Files.write(saida.resolve("contagem.tsv"), relatorio);

        // Aceite 1: equivalência da Itaúsa no 3T26 (conta 3.04.06, individual, três meses)
        var itausa = consultar(
                "/api/companhias/" + ITAUSA + "/demonstracoes?demonstracao=DRE&escopo=ind" + "&periodo=2026-09-30");
        var equivalencia = conta(itausa, "3.04.06", "2026-07-01");
        assertThat(equivalencia.get("valor").asLong()).isEqualTo(4_910_000_000L);
        assertThat(equivalencia.get("origem").get("arquivo").asText()).isEqualTo("itr_cia_aberta_DRE_ind_2026.csv");
        assertThat(equivalencia.get("origem").get("linha").asInt()).isEqualTo(184179);
        assertThat(equivalencia.get("origem").get("documento").asLong()).isEqualTo(162174);
        assertThat(equivalencia.get("origem").get("sha256").asText())
                .isEqualTo("0722205f10db5bb9017ac844dcfb09ab1a3811f957ed62d678750f00807bd500");

        // Aceite 2: DFP 2025 da Aegea em duas versões; 2024 com a reapresentação ao lado
        var aegea2025 = consultar(
                "/api/companhias/" + AEGEA + "/demonstracoes?demonstracao=DRE&escopo=con" + "&periodo=2025-12-31");
        assertThat(aegea2025.get("versoes").findValuesAsText("documento")).containsExactly("156154", "156163");
        var aegea2024 = consultar(
                "/api/companhias/" + AEGEA + "/demonstracoes?demonstracao=DRE&escopo=con" + "&periodo=2024-12-31");
        var lucro = conta(aegea2024, "3.11", null);
        assertThat(lucro.get("valor").asLong()).isEqualTo(1_803_468_000L);
        assertThat(lucro.get("outrasVersoes").get(0).get("valor").asLong()).isEqualTo(2_396_851_000L);

        // Aceite 3: com corte antes da DFP 2025, a leitura é a da DFP 2024 v3, sem nada de abril de 2026
        var corte = consultar("/api/companhias/" + AEGEA + "/demonstracoes?demonstracao=DRE&escopo=con"
                + "&periodo=2024-12-31&corte=2026-01-01");
        assertThat(conta(corte, "3.11", null).get("valor").asLong()).isEqualTo(2_396_851_000L);
        for (var v : corte.get("versoes"))
            assertThat(LocalDate.parse(v.get("entregaEm").asText())).isBeforeOrEqualTo(LocalDate.of(2026, 1, 1));
        for (var p : corte.get("periodosDisponiveis"))
            assertThat(LocalDate.parse(p.asText())).isBefore(LocalDate.of(2026, 1, 1));

        // Revisão de 10/12/2026: em 12/04/2026 a DFP 2025 v1 (sem contas nos CSVs) já tinha sido entregue e traria
        // 2024 como comparativo; a leitura fica na DFP 2024 v3 (receita 14.212.394 mil) e avisa da v1
        var entre = consultar("/api/companhias/" + AEGEA + "/demonstracoes?demonstracao=DRE&escopo=con"
                + "&periodo=2024-12-31&corte=2026-04-12");
        assertThat(conta(entre, "3.01", null).get("valor").asLong()).isEqualTo(14_212_394_000L);
        assertThat(entre.get("versoes").findValuesAsText("documento")).contains("151964", "156154");
        assertThat(entre.get("avisos")).hasSize(1);
        assertThat(entre.at("/avisos/0").asText()).contains("156154", "11/04/2026");

        // Toda companhia com demonstrações tem DRE nos dois escopos ou declara o que falta
        for (var cnpj : demonstracoes.cnpjs())
            for (var b : Base.values()) {
                var r = consultar("/api/companhias/" + cnpj + "/demonstracoes?demonstracao=DRE&escopo=" + b.sufixo());
                relatorio.add(cnpj + "\tDRE " + b.sufixo() + "\t"
                        + r.get("estado").asText() + "\t" + r.get("periodo").asText() + "\t"
                        + r.get("periodosDisponiveis").size() + " períodos");
            }
        // CPF não aparece em nenhuma resposta (o DFP e o ITR não têm, e a resposta não pode passar a ter)
        for (var r : List.of(itausa, aegea2025, aegea2024, corte))
            assertThat(r.toString()).doesNotContainPattern("\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}");
        Files.write(saida.resolve("contagem.tsv"), relatorio);

        amostras(Map.of(ITAUSA, itausa, AEGEA, aegea2024));
    }

    private void amostras(Map<String, JsonNode> respostas) throws Exception {
        var pasta = Path.of("../frontend/scripts/amostras");
        var atualizar = Boolean.getBoolean("amostras.atualizar");
        for (var r : respostas.entrySet()) {
            var arquivo = pasta.resolve("itausa-i2-demonstracoes-" + r.getKey() + ".json");
            if (atualizar)
                Files.writeString(
                        arquivo, json.writerWithDefaultPrettyPrinter().writeValueAsString(r.getValue()) + "\n");
            else
                assertThat(json.readTree(Files.readString(arquivo)))
                        .as(arquivo.toString())
                        .isEqualTo(r.getValue());
        }
    }
}
