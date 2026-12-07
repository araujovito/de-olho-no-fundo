package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import br.dev.deolho.fundo.carteira.cda.ProcessadorCda;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * A ficha de crédito servida pela API com a DF de 30/06/2026 do RURA11 (Fundos.NET 1329258) importada do diretório da
 * coleta, como em produção, e a conciliação dos quatro trimestres. Opcional: precisa de {@code COMPARADOR_FIXTURES} (CDA
 * e relatórios, como em {@link DevedoresDocumentosOficiaisIT}) e de {@code FUNDOSNET_LOOKTHROUGH} (a coleta com o
 * {@code manifesto.tsv} em que está a DF).
 *
 * <p>Confere contra o PDF, por amostra, o que a DF imprime para a Copagri (linha 29 da nota 5(d), p. 23; nota 29, p. 28;
 * nota 21 (b.4), p. 62) e a reimportação sem duplicar. As respostas vão para {@code target/credito-oficial/}, de onde
 * saem as amostras de {@code frontend/scripts/amostras/}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CreditoDocumentosOficiaisIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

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

    @Autowired
    DemonstracoesFinanceirasImportadas dfs;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void fichaDaCopagriComDfCdaERelatorio() throws Exception {
        var comparador = System.getenv("COMPARADOR_FIXTURES");
        var coleta = System.getenv("FUNDOSNET_LOOKTHROUGH");
        assumeTrue(
                comparador != null && !comparador.isBlank() && coleta != null && !coleta.isBlank(),
                "Documentos oficiais locais são opcionais");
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
                    OffsetDateTime.parse(c[5].replaceFirst("([+-]\\d\\d:\\d\\d)$", ":00$1")),
                    c[6],
                    Instant.parse(c[7]),
                    Files.readAllBytes(arquivo));
            if (cda) cdas.add(id);
        }
        // os Relatórios Gerenciais que a coleta do look-through tem e o comparador não (out/2026, mês sem CDA)
        for (var linha : Files.readAllLines(Path.of(coleta).resolve("manifesto.tsv")).stream()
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
                    OffsetDateTime.parse(c[7].replaceFirst("([+-]\\d\\d:\\d\\d)$", ":00$1")),
                    c[8],
                    Instant.parse(c[10]),
                    Files.readAllBytes(Path.of(coleta).resolve(c[11])));
        }
        for (long id : cdas)
            assertThat(processadorCda.processar(arquivos.carregar(id)).aceito()).isTrue();
        var agora = Instant.parse("2026-12-07T15:00:00Z");
        for (long id : relatorios.guardados(InformeCvm.CNPJ)) relatorios.processar(id, agora);
        assertThat(conciliacoes.conciliar(InformeCvm.CNPJ, agora).gravadas()).hasSize(4);

        // a DF entra pelo mesmo caminho da produção: o diretório da coleta, sem rede
        var guardas = dfs.guardarDoDiretorio(Path.of(coleta), InformeCvm.CNPJ);
        assertThat(guardas)
                .extracting(DemonstracoesFinanceirasImportadas.Guarda::documentoId)
                .contains(1329258L);
        var primeira = dfs.processar(1329258L, agora);
        assertThat(primeira.situacao()).isEqualTo(DemonstracoesFinanceirasImportadas.Situacao.NOVO);
        assertThat(primeira.titulos()).isEqualTo(69);
        assertThat(primeira.provisoes()).isEqualTo(2);
        var contagem = contar();
        assertThat(contagem).containsExactly(69L, 138L, 2L, 4L);
        // reimportar: o arquivo é o mesmo e a leitura também; nada muda
        assertThat(dfs.guardarDoDiretorio(Path.of(coleta), InformeCvm.CNPJ))
                .extracting(DemonstracoesFinanceirasImportadas.Guarda::situacao)
                .containsOnly(ArquivosFundosNet.Guarda.IDENTICO);
        assertThat(dfs.processar(1329258L, Instant.parse("2026-12-08T15:00:00Z"))
                        .situacao())
                .isEqualTo(DemonstracoesFinanceirasImportadas.Situacao.IGUAL);
        assertThat(contar()).isEqualTo(contagem);

        var saida = Path.of("target", "credito-oficial");
        Files.createDirectories(saida);
        var lista = pegar("/api/credito", saida.resolve("credito.json"));
        assertThat(lista.get("titulos")).hasSize(69);
        assertThat(lista.get("demonstracoes").get(0).get("dataBase").asText()).isEqualTo("2026-06-30");

        var copagri = pegar("/api/credito/CRA022007KK", saida.resolve("credito-CRA022007KK.json"));
        var df = copagri.get("demonstracoes").get(0);
        // conferência contra o PDF: linha 29 da tabela de CRA, p. 23
        assertThat(df.get("numero").asInt()).isEqualTo(29);
        assertThat(df.get("secao").asText()).isEqualTo("5(d)");
        assertThat(df.get("emissor").asText()).isEqualTo("Opea Securitizadora S.A.");
        assertThat(df.get("devedor").asText()).isEqualTo("Copagri Comercial Paranaesnse Agrícola S.A.");
        assertThat(df.get("vencimento").asText()).isEqualTo("2026-11-18");
        assertThat(df.get("origem").get("pagina").asInt()).isEqualTo(23);
        assertThat(df.get("valores").findValuesAsText("impresso")).containsExactly("12.305", "12.305");
        assertThat(df.get("valores").get(0).get("valor").decimalValue()).isEqualByComparingTo("12305000");
        // nota 29, p. 28
        var nota = df.get("nota");
        assertThat(nota.get("origem").get("pagina").asInt()).isEqualTo(28);
        assertThat(json.convertValue(nota.get("garantias"), List.class)).containsExactly("Aval", "Cessão Fiduciária");
        assertThat(nota.get("emitidoEm").asText()).isEqualTo("2022-11-07");
        assertThat(nota.get("taxaAquisicao").asText()).isEqualTo("CDI + 5,50%");
        // nota 21 (b): agregado de quatro códigos, sem valor por código; subitem b.4 na p. 62
        var provisao = copagri.get("provisoes").get(0);
        assertThat(provisao.get("totalMil").decimalValue()).isEqualByComparingTo("48160");
        assertThat(json.convertValue(provisao.get("codigosCitados"), List.class))
                .containsExactly("CRA023006BT", "CRA024002S4", "CRA0240058Y", "CRA022007KK");
        assertThat(provisao.get("subitem").get("rotulo").asText()).isEqualTo("b.4");
        assertThat(provisao.get("subitem").get("origem").get("pagina").asInt()).isEqualTo(62);
        assertThat(provisao.get("subitem").get("percentual").isNull()).isTrue();
        assertThat(provisao.get("subitem").get("texto").asText()).contains("encontra-se inadimplente");
        // CDA: âncora em jun/2026 pelo valor; nos outros trimestres, pelo emissor da âncora
        var cda = copagri.get("cda");
        assertThat(cda).hasSize(4);
        for (var c : cda) {
            assertThat(c.get("vinculo").asText())
                    .as(c.get("competencia").asText())
                    .isEqualTo("PROVAVEL");
            assertThat(c.get("posicao").get("vencimento").asText()).isEqualTo("2026-11-18");
        }
        var jun = cda.get(2);
        assertThat(jun.get("regra").asText()).isEqualTo("VENCIMENTO_E_VALOR_NA_DATA_BASE_DA_DF");
        assertThat(jun.get("par").get("linhas").get(0).get("devedor").asText()).isEqualTo("Copagri");
        // set/2026: quantidade e spread mudaram além da tolerância (V17); a confiança desce e o motivo vem junto
        var set = cda.get(3).get("par");
        assertThat(set.get("confianca").asText()).isEqualTo("MEDIA");
        assertThat(set.get("concordanciaHistorico").asText()).isEqualTo("ATRIBUTOS_MUDARAM");
        assertThat(set.get("motivoHistorico").asText()).contains("quantidade 20.885 → 102.119");
        assertThat(jun.get("par").get("motivoHistorico").isNull()).isTrue();
        assertThat(copagri.get("relatorio").get(0).get("chave").asText()).isEqualTo("copagri");

        // CRA024002S4: o único percentual que a nota imprime para um código
        var canal = pegar("/api/credito/CRA024002S4", saida.resolve("credito-CRA024002S4.json"));
        assertThat(canal.get("provisoes")
                        .get(0)
                        .get("subitem")
                        .get("percentual")
                        .decimalValue())
                .isEqualByComparingTo("20");
        // CRA0190020E: só na coluna de 2025 (traço em 2026), sem posição em CDA ligada
        var coruripe = pegar("/api/credito/CRA0190020E", saida.resolve("credito-CRA0190020E.json"));
        assertThat(coruripe.get("demonstracoes").get(0).get("valores").findValuesAsText("impresso"))
                .containsExactly("-", "884");
        assertThat(coruripe.get("cda").findValuesAsText("vinculo")).containsOnly("SEM_VINCULO");
        // UISA: dois CRAs com o mesmo vencimento e o mesmo emissor; o valor de junho separa
        var qs = pegar("/api/credito/CRA021005QS", saida.resolve("credito-CRA021005QS.json"));
        assertThat(qs.get("cda").get(2).get("estado").asText()).isEqualTo("PROVAVEL");
        assertThat(qs.get("cda").get(0).get("estado").asText()).isEqualTo("AMBIGUO");
    }

    private List<Long> contar() {
        return List.of(
                banco.queryForObject("select count(*) from df_titulo", Long.class),
                banco.queryForObject("select count(*) from df_titulo_valor", Long.class),
                banco.queryForObject("select count(*) from df_provisao", Long.class),
                banco.queryForObject("select count(*) from df_provisao_subitem", Long.class));
    }

    private JsonNode pegar(String caminho, Path destino) throws Exception {
        var corpo = http.perform(get(caminho)).andReturn().getResponse();
        assertThat(corpo.getStatus()).as(caminho).isEqualTo(200);
        var no = json.readTree(corpo.getContentAsString(StandardCharsets.UTF_8));
        Files.writeString(destino, json.writerWithDefaultPrettyPrinter().writeValueAsString(no));
        return no;
    }

    private void guardar(
            long id,
            String tipo,
            String formato,
            String competencia,
            int versao,
            OffsetDateTime entrega,
            String sha256,
            Instant coleta,
            byte[] arquivo) {
        assertThat(DemonstracoesFinanceirasImportadas.sha256(arquivo))
                .as("SHA-256 de %s", id)
                .isEqualTo(sha256);
        banco.update(
                """
                insert into documento_fundosnet(id,cnpj_fundo,categoria,tipo,data_referencia_texto,competencia,
                    data_entrega,versao,status,fonte_url,arquivo_sha256,tamanho_bytes,formato,coletado_em,arquivo)
                values (?,?,'Relatórios',?,?,?,?,?,'AC',?,?,?,?,?,?)
                """,
                id,
                InformeCvm.CNPJ,
                tipo,
                competencia,
                LocalDate.parse(competencia + "-01"),
                entrega,
                versao,
                "https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=" + id,
                sha256,
                arquivo.length,
                formato,
                coleta.atOffset(java.time.ZoneOffset.UTC),
                arquivo);
    }
}
