package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import br.dev.deolho.fundo.carteira.cda.ProcessadorCda;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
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
 * A conciliação servida pela API nos documentos oficiais do RURA11, com os ids reais do Fundos.NET. Opcional:
 *
 * <ul>
 *   <li>{@code COMPARADOR_FIXTURES}: a coleta do comparador ({@code manifesto.tsv} e {@code rura11/cda-AAAA-MM.xml},
 *       {@code rura11/relatorio-AAAA-MM.pdf}), com os quatro trimestres de dez/2025 a set/2026;</li>
 *   <li>{@code FUNDOSNET_LOOKTHROUGH} (se houver): a coleta do look-through, de onde entram os Relatórios Gerenciais do
 *       RURA11 que o comparador não tem (out/2026, um mês sem CDA).</li>
 * </ul>
 *
 * <p>Os números servidos têm de ser os de docs/conciliacao.md: 100,00 / 100,00 / 94,54 / 99,99% e, fora as duas
 * entradas de auditoria do desempate histórico, 12 / 19 / 14 / 22 divergências. As respostas vão para
 * {@code target/devedores-oficial/}, de onde saem os exemplos da documentação.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class DevedoresDocumentosOficiaisIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    static final Map<String, String> PERCENTUAL =
            Map.of("2025-12", "100.00", "2026-03", "100.00", "2026-06", "94.54", "2026-09", "99.99");
    static final Map<String, Integer> DIVERGENCIAS_ENTRE_FONTES =
            Map.of("2025-12", 12, "2026-03", 19, "2026-06", 14, "2026-09", 22);
    static final Map<String, Integer> DESEMPATES = Map.of("2025-12", 0, "2026-03", 2, "2026-06", 0, "2026-09", 2);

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

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void osQuatroTrimestresServidosBatemComADocumentacao() throws Exception {
        var comparador = System.getenv("COMPARADOR_FIXTURES");
        assumeTrue(comparador != null && !comparador.isBlank(), "Documentos oficiais locais são opcionais");
        var dir = Path.of(comparador);
        var cdas = new ArrayList<Long>();
        for (var linha : Files.readAllLines(dir.resolve("manifesto.tsv"))) {
            var c = linha.split("\t");
            if (!c[0].equals("rura11")) continue;
            boolean cda = c[1].equals("CDA");
            var arquivo = dir.resolve("rura11").resolve((cda ? "cda-" : "relatorio-") + c[2] + (cda ? ".xml" : ".pdf"));
            long id = Long.parseLong(c[3]);
            guardar(
                    id,
                    cda ? "Composição da Carteira (CDA)" : "Relatório Gerencial",
                    cda ? "XML" : "PDF",
                    c[2],
                    Integer.parseInt(c[4]),
                    "AC",
                    OffsetDateTime.parse(c[5].replaceFirst("([+-]\\d\\d:\\d\\d)$", ":00$1")),
                    c[6],
                    Instant.parse(c[7]),
                    Files.readAllBytes(arquivo));
            if (cda) cdas.add(id);
        }
        var lookthrough = System.getenv("FUNDOSNET_LOOKTHROUGH");
        if (lookthrough != null && !lookthrough.isBlank()) {
            var base = Path.of(lookthrough);
            for (var linha : Files.readAllLines(base.resolve("manifesto.tsv")).stream()
                    .skip(1)
                    .toList()) {
                var c = linha.split("\t");
                if (!c[1].equals(InformeCvm.CNPJ) || !c[2].equals("Relatório Gerencial")) continue;
                long id = Long.parseLong(c[0]);
                if (banco.queryForObject("select count(*) from documento_fundosnet where id=?", Long.class, id) > 0)
                    continue;
                guardar(
                        id,
                        c[2],
                        "PDF",
                        c[4],
                        Integer.parseInt(c[5]),
                        c[6],
                        OffsetDateTime.parse(c[7].replaceFirst("([+-]\\d\\d:\\d\\d)$", ":00$1")),
                        c[8],
                        Instant.parse(c[10]),
                        Files.readAllBytes(base.resolve(c[11])));
            }
        }
        for (long id : cdas)
            assertThat(processadorCda.processar(arquivos.carregar(id)).aceito())
                    .as("CDA %s", id)
                    .isTrue();
        var agora = Instant.parse("2026-12-05T15:00:00Z");
        for (long id : relatorios.guardados(InformeCvm.CNPJ))
            assertThat(relatorios.processar(id, agora).situacao())
                    .as("relatório %s", id)
                    .isEqualTo(RelatoriosGerenciaisImportados.Situacao.NOVO);
        var execucao = conciliacoes.conciliar(InformeCvm.CNPJ, agora);
        assertThat(execucao.puladas()).isEmpty();
        assertThat(execucao.gravadas()).hasSize(4);
        // de novo: nada novo
        assertThat(conciliacoes.conciliar(InformeCvm.CNPJ, agora).gravadas()).noneMatch(g -> g.nova());

        var saida = Path.of("target", "devedores-oficial");
        Files.createDirectories(saida);
        var lista = pegar("/api/fundos/rura11/conciliacoes", saida.resolve("conciliacoes.json"));
        assertThat(lista).hasSize(4);
        for (var resumo : lista) {
            var mes = resumo.get("competencia").asText();
            assertThat(resumo.get("percentualConciliado").decimalValue())
                    .as(mes)
                    .isEqualByComparingTo(PERCENTUAL.get(mes));
            var porTipo = resumo.get("divergenciasPorTipo");
            int desempates = porTipo.path("PAR_MUDOU_POR_DESEMPATE_HISTORICO").asInt(0);
            int total = 0;
            for (var it = porTipo.fields(); it.hasNext(); )
                total += it.next().getValue().asInt();
            assertThat(total - desempates)
                    .as("divergências entre as fontes em %s", mes)
                    .isEqualTo(DIVERGENCIAS_ENTRE_FONTES.get(mes));
            assertThat(desempates).as(mes).isEqualTo(DESEMPATES.get(mes));
            assertThat(porTipo.has("NOME_TROCADO_ENTRE_TRIMESTRES")).as(mes).isFalse();

            pegar("/api/fundos/rura11/conciliacoes/" + mes, saida.resolve("conciliacao-" + mes + ".json"));
            pegar("/api/fundos/rura11/divergencias/" + mes, saida.resolve("divergencias-" + mes + ".json"));
            var exposicao = pegar("/api/fundos/rura11/exposicao/" + mes, saida.resolve("exposicao-" + mes + ".json"));
            assertThat(exposicao.get("ligacao").get("mesmoMes").asBoolean()).isTrue();
        }
        var jun = pegar("/api/fundos/rura11/conciliacoes/2026-06", saida.resolve("conciliacao-2026-06.json"));
        assertThat(jun.get("sobrasRelatorio").get(0).get("devedor").asText()).isEqualTo("Consentini");
        var set = pegar("/api/fundos/rura11/conciliacoes/2026-09", saida.resolve("conciliacao-2026-09.json"));
        assertThat(set.get("sobrasRelatorio").get(0).get("devedor").asText()).isEqualTo("Copagri");
        // o único par cujo título de crédito mudou além da tolerância nos quatro trimestres (docs/conciliacao.md)
        var mudaram = new java.util.ArrayList<String>();
        for (var resumo : lista) {
            var mes = resumo.get("competencia").asText();
            var conciliacao =
                    json.readTree(saida.resolve("conciliacao-" + mes + ".json").toFile());
            for (var par : conciliacao.get("pares"))
                if (par.get("concordanciaHistorico").asText().equals("ATRIBUTOS_MUDARAM"))
                    mudaram.add(
                            mes + " " + par.get("linhas").get(0).get("devedor").asText() + " "
                                    + par.get("confianca").asText() + ": "
                                    + par.get("motivoHistorico").asText());
                else assertThat(par.get("motivoHistorico").isNull()).isTrue();
        }
        assertThat(mudaram).singleElement().satisfies(m -> assertThat(m)
                .startsWith("2026-09 Copagri MEDIA: em jun/2026 o histórico liga Copagri")
                .contains("quantidade 20.885 → 102.119 (+389,0%; limite 110%); spread 6,5 → 13"));

        pegar("/api/fundos/rura11/relatorios-gerenciais", saida.resolve("relatorios-gerenciais.json"));
        pegar("/api/fundos/rura11/devedores", saida.resolve("devedores.json"));
        var leal = pegar("/api/fundos/rura11/devedores/leal/linha-do-tempo", saida.resolve("linha-do-tempo-leal.json"));
        assertThat(leal.get("pontos")).isNotEmpty();
        if (banco.queryForObject(
                        "select count(*) from relatorio_gerencial where competencia=date '2026-10-01'", Long.class)
                > 0) {
            var outubro = pegar("/api/fundos/rura11/exposicao/2026-10", saida.resolve("exposicao-2026-10.json"));
            assertThat(outubro.get("ligacao").get("mesmoMes").asBoolean()).isFalse();
            assertThat(outubro.get("ligacao").get("competenciaCda").asText()).isEqualTo("2026-09");
        }
    }

    private JsonNode pegar(String caminho, Path destino) throws Exception {
        var corpo = http.perform(get(caminho)).andReturn().getResponse();
        assertThat(corpo.getStatus()).as(caminho).isEqualTo(200);
        var texto = corpo.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var no = json.readTree(texto);
        Files.writeString(destino, json.writerWithDefaultPrettyPrinter().writeValueAsString(no));
        return no;
    }

    private void guardar(
            long id,
            String tipo,
            String formato,
            String competencia,
            int versao,
            String status,
            OffsetDateTime entrega,
            String sha256,
            Instant coleta,
            byte[] arquivo)
            throws Exception {
        assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(arquivo)))
                .as("SHA-256 do documento %s contra o manifesto", id)
                .isEqualTo(sha256);
        banco.update(
                """
                insert into documento_fundosnet(id,cnpj_fundo,categoria,tipo,data_referencia_texto,competencia,
                    data_entrega,versao,status,fonte_url,arquivo_sha256,tamanho_bytes,formato,coletado_em,arquivo)
                values (?,?,'Relatórios',?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                id,
                InformeCvm.CNPJ,
                tipo,
                competencia,
                LocalDate.parse(competencia + "-01"),
                entrega,
                versao,
                status,
                "https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=" + id,
                sha256,
                arquivo.length,
                formato,
                coleta.atOffset(java.time.ZoneOffset.UTC),
                arquivo);
    }
}
