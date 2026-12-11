package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.companhia.societario.LeitorFre;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.StreamSupport;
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
 * As três rotas do FRE sobre o recorte real de src/test/resources/itausa/i1-fre (2023 a 2026), com os critérios de
 * aceite da fase I1 (docs/ROTEIRO-itausa.md): as 11 sociedades da Itaúsa com versão e data, o histórico da Aegea, a
 * cadeia com a participação efetiva calculada e nenhum CPF no banco nem na API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class FreSocietarioApiIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    static final Instant COLETA = Instant.parse("2026-12-10T22:01:43Z");
    /** O universo de bolsa dentro do recorte; Aegea (balcão) e NTS (categoria B) entram só pela camada funda. */
    static final Set<String> UNIVERSO = Set.of(
            FreAmostra.ITAUSA,
            FreAmostra.ITAU,
            FreAmostra.MOTIVA,
            FreAmostra.ALPARGATAS,
            FreAmostra.DEXCO,
            FreAmostra.B3,
            FreAmostra.BEMOBI,
            FreAmostra.BANRISUL);

    static final Pattern CPF_FORMATADO = Pattern.compile("[0-9]{3}\\.[0-9]{3}\\.[0-9]{3}-[0-9]{2}");

    @Autowired
    FreCvm leitor;

    @Autowired
    FreSocietario fre;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    MockMvc mvc;

    final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void importar() throws Exception {
        for (int ano = 2023; ano <= 2026; ano++) {
            var lote = leitor.ler(FreAmostra.fre(ano), ano, UNIVERSO, COLETA);
            assertThat(lote.recusas()).as("recusas de " + ano).isEmpty();
            fre.gravar(lote);
        }
    }

    JsonNode getJson(String rota) throws Exception {
        var corpo = mvc.perform(get(rota))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return json.readTree(corpo);
    }

    static JsonNode porCnpj(JsonNode lista, String campo, String cnpj) {
        for (var n : lista) if (cnpj.equals(n.path(campo).path("cnpj").asText())) return n;
        throw new AssertionError("sem " + cnpj);
    }

    /** Aceite: as 11 sociedades da tabela do roteiro, com a versão e a data do FRE (versão 2, doc. 159348, 03/07/2026). */
    @Test
    void asOnzeSociedadesDaItausaComVersaoEData() throws Exception {
        var r = getJson("/api/companhias/61532644000115/participacoes");
        assertThat(r.at("/companhia/nome").asText()).isEqualTo("ITAÚSA S.A.");
        assertThat(r.at("/companhia/camadaFundaItausa").asBoolean()).isTrue();
        assertThat(r.at("/vigente/versao").asInt()).isEqualTo(2);
        assertThat(r.at("/vigente/documento").asLong()).isEqualTo(159348);
        assertThat(r.at("/vigente/entregaEm").asText()).isEqualTo("2026-07-03");
        var participacoes = r.get("participacoes");
        assertThat(participacoes).hasSize(11);
        var esperado = new LinkedHashMap<String, String>();
        esperado.put(FreAmostra.ITAU, "37.52");
        esperado.put(FreAmostra.IUPAR, "66.53");
        esperado.put(FreAmostra.AEGEA, "13.27");
        esperado.put(FreAmostra.MOTIVA, "10.38");
        esperado.put(FreAmostra.ALPARGATAS, "30.16");
        esperado.put(FreAmostra.DEXCO, "37.75");
        esperado.put(FreAmostra.NTS, "8.50");
        esperado.put("03237583000167", "48.93");
        esperado.put(FreAmostra.AGUAS_DO_RIO, "2.56");
        esperado.put("54526082000131", "100.00");
        for (var e : esperado.entrySet()) {
            var p = porCnpj(participacoes, "sociedade", e.getKey());
            assertThat(p.at("/percentual/valor").decimalValue()).isEqualByComparingTo(e.getValue());
            assertThat(p.at("/percentual/estado").asText()).isEqualTo("informado");
            assertThat(p.at("/percentual/origem/versao").asInt()).isEqualTo(2);
            assertThat(p.at("/percentual/origem/documento").asLong()).isEqualTo(159348);
            assertThat(p.at("/percentual/origem/entregaEm").asText()).isEqualTo("2026-07-03");
            assertThat(p.at("/percentual/origem/arquivo").asText())
                    .isEqualTo("fre_cia_aberta_participacao_sociedade_2026.csv");
            assertThat(p.at("/percentual/origem/url").asText()).endsWith("NumeroSequencialDocumento=159348");
            assertThat(p.at("/percentual/origem/sha256").asText()).matches("[0-9a-f]{64}");
        }
        // a 11ª: a controlada no exterior, sem CNPJ
        var semCnpj = StreamSupport.stream(participacoes.spliterator(), false)
                .filter(p -> p.at("/sociedade/cnpj").isNull())
                .toList();
        assertThat(semCnpj).hasSize(1);
        assertThat(semCnpj.getFirst().at("/sociedade/nome").asText()).isEqualTo("ITH ZUX CAYMAN COMPANY LIMITED");
        assertThat(semCnpj.getFirst().at("/sociedade/documentoInformado").asText())
                .isEqualTo("00000000000000");
        var aegea = porCnpj(participacoes, "sociedade", FreAmostra.AEGEA);
        assertThat(aegea.at("/percentual/origem/linha").asInt()).isEqualTo(173);
        assertThat(r.at("/vigente/fonte").asText()).endsWith("fre_cia_aberta_2026.zip");
        assertThat(r.at("/vigente/coletadoEm").asText()).startsWith("2026-12-10");
    }

    /** Aceite: o histórico de versões mostra a Aegea mudando entre os FRE (12,88 → 12,82 → 12,82 → 13,27). */
    @Test
    void historicoMostraAAegeaMudandoEntreOsFre() throws Exception {
        var r = getJson("/api/companhias/61532644000115/participacoes");
        var versoes = r.get("versoes");
        assertThat(versoes).hasSize(22);
        var comConteudo = StreamSupport.stream(versoes.spliterator(), false)
                .filter(v -> v.get("comConteudo").asBoolean())
                .map(v -> v.get("documento").asLong())
                .toList();
        assertThat(comConteudo).containsExactly(137667L, 147440L, 157244L, 159348L);
        var aegea = porCnpj(r.get("historico"), "sociedade", FreAmostra.AEGEA);
        assertThat(aegea.get("mudou").asBoolean()).isTrue();
        var pontos = new ArrayList<String>();
        for (var p : aegea.get("pontos"))
            pontos.add(p.at("/versao/dataReferencia").asText() + " v"
                    + p.at("/versao/versao").asInt() + " "
                    + p.at("/versao/entregaEm").asText() + " "
                    + p.at("/percentual/valor")
                            .decimalValue()
                            .stripTrailingZeros()
                            .toPlainString());
        assertThat(pontos)
                .containsExactly(
                        "2023-12-31 v6 2024-05-17 12.88",
                        "2024-12-31 v8 2025-05-12 12.82",
                        "2025-12-31 v6 2026-05-12 12.82",
                        "2026-12-31 v2 2026-07-03 13.27");
        var copa = porCnpj(r.get("historico"), "sociedade", "03237583000167");
        assertThat(copa.get("mudou").asBoolean()).isFalse();
        var itau = porCnpj(r.get("historico"), "sociedade", FreAmostra.ITAU);
        assertThat(itau.get("mudou").asBoolean()).isTrue();
    }

    @Test
    void cadeiaSegueIuparPelaPosicaoDoItauEAegeaAteAguasDoRio() throws Exception {
        var r = getJson("/api/companhias/61532644000115/cadeia?profundidade=2");
        assertThat(r.get("profundidade").asInt()).isEqualTo(2);
        assertThat(r.get("truncada").asBoolean()).isFalse();
        var iupar = porCnpj(r.get("participacoes"), "sociedade", FreAmostra.IUPAR);
        assertThat(iupar.get("relacao").asText()).isEqualTo("direta");
        assertThat(iupar.at("/percentual/valor").decimalValue()).isEqualByComparingTo("66.53");
        assertThat(iupar.get("efetiva").isNull()).isTrue();
        var itau = porCnpj(iupar.get("participacoes"), "sociedade", FreAmostra.ITAU);
        assertThat(itau.get("relacao").asText()).isEqualTo("indireta");
        assertThat(itau.get("fonte").asText()).isEqualTo("posicao-acionaria-da-investida");
        assertThat(itau.at("/percentual/valor").decimalValue()).isEqualByComparingTo("26.346");
        assertThat(itau.at("/percentual/origem/documento").asLong()).isEqualTo(161946);
        assertThat(itau.at("/efetiva/estado").asText()).isEqualTo("calculado");
        assertThat(itau.at("/efetiva/valor").decimalValue()).isEqualByComparingTo("17.5279938");
        assertThat(itau.at("/efetiva/formula").asText()).startsWith("66,53% × 26,346%");
        assertThat(itau.at("/efetiva/origem").isNull()).isTrue();

        var aegea = porCnpj(r.get("participacoes"), "sociedade", FreAmostra.AEGEA);
        var aguas = porCnpj(aegea.get("participacoes"), "sociedade", FreAmostra.AGUAS_DO_RIO);
        assertThat(aguas.get("fonte").asText()).isEqualTo("participacao-declarada");
        assertThat(aguas.at("/percentual/valor").decimalValue()).isEqualByComparingTo("49.81");
        assertThat(aguas.at("/percentual/origem/documento").asLong()).isEqualTo(162748);
        assertThat(aguas.at("/efetiva/valor").decimalValue()).isEqualByComparingTo("6.609787");

        // por sociedade: direta e indiretas separadas, sem soma
        var porAguas = porCnpj(r.get("porSociedade"), "sociedade", FreAmostra.AGUAS_DO_RIO);
        assertThat(porAguas.at("/direta/valor").decimalValue()).isEqualByComparingTo("2.56");
        assertThat(porAguas.get("indiretas")).hasSize(1);
        assertThat(porAguas.at("/indiretas/0/caminho/1/cnpj").asText()).isEqualTo(FreAmostra.AEGEA);
        assertThat(porAguas.at("/indiretas/0/efetiva/valor").decimalValue()).isEqualByComparingTo("6.609787");

        // Itaú: a Itaúsa declara 37,52%; o Itaú informa 19,975% de posição direta da Itaúsa
        var porItau = porCnpj(r.get("porSociedade"), "sociedade", FreAmostra.ITAU);
        assertThat(porItau.at("/direta/valor").decimalValue()).isEqualByComparingTo("37.52");
        assertThat(porItau.at("/diretaNaPosicaoDaInvestida/valor").decimalValue())
                .isEqualByComparingTo("19.975");
        assertThat(porItau.at("/diretaNaPosicaoDaInvestida/origem/documento").asLong())
                .isEqualTo(161946);
        assertThat(porItau.at("/conferencia/valor").decimalValue()).isEqualByComparingTo("37.5029938");
        assertThat(porItau.at("/conferencia/estado").asText()).isEqualTo("calculado");
        assertThat(porItau.get("observacao").asText())
                .contains("37,52%", "19,975%", "37,5029938%")
                .doesNotContainIgnoringCase("erro");
        assertThat(r.get("recusas")).isEmpty();
    }

    /**
     * Um neto do Itaú (Banco Itaú Veículos, 100% do Itaú) é alcançado por dois caminhos. O direto usa como primeiro elo
     * os 19,975% que o Itaú informa (e não os 37,52% declarados, que já incluem a parte pela IUPAR); a soma dos dois
     * caminhos fica nos 37,50%, perto dos 37,52% da nota 12.4 do ITR 3T26, e não nos 55%.
     */
    @Test
    void netoDoItauNaoContaAParteDaIuparDuasVezes() throws Exception {
        var r = getJson("/api/companhias/61532644000115/cadeia?profundidade=3");
        var veiculos = porCnpj(r.get("porSociedade"), "sociedade", "61190658000106");
        var indiretas = veiculos.get("indiretas");
        assertThat(indiretas).hasSize(2);
        var soma = java.math.BigDecimal.ZERO;
        var elos = new java.util.ArrayList<String>();
        for (var i : indiretas) {
            soma = soma.add(i.at("/efetiva/valor").decimalValue());
            elos.add(i.get("primeiroElo").asText());
        }
        assertThat(soma).isEqualByComparingTo("37.5029938").isLessThanOrEqualTo(new java.math.BigDecimal("37.52"));
        assertThat(elos).containsExactlyInAnyOrder("posicao-direta-na-investida", "declarado");
        for (var i : indiretas)
            if (i.get("primeiroElo").asText().equals("posicao-direta-na-investida")) {
                assertThat(i.at("/efetiva/valor").decimalValue()).isEqualByComparingTo("19.975");
                assertThat(i.at("/efetiva/formula").asText()).startsWith("19,975% × 100%");
                assertThat(i.get("observacao").asText()).contains("19,975%", "posição direta");
            } else assertThat(i.get("observacao").isNull()).isTrue();
        // no Itaú em si nada muda: a direta declarada continua 37,52%
        var porItau = porCnpj(r.get("porSociedade"), "sociedade", FreAmostra.ITAU);
        assertThat(porItau.at("/direta/valor").decimalValue()).isEqualByComparingTo("37.52");
    }

    @Test
    void autoParticipacaoDeclaradaApareceComoRecusa() throws Exception {
        var r = getJson("/api/companhias/" + FreAmostra.BEMOBI + "/cadeia?profundidade=1");
        var recusas = r.get("recusas");
        assertThat(recusas).hasSize(1);
        assertThat(recusas.at("/0/motivo").asText()).isEqualTo("AUTO_PARTICIPACAO");
        // a Bemobi declara uma controlada no exterior com o CNPJ dela mesma
        assertThat(recusas.at("/0/destino/cnpj").asText()).isEqualTo(FreAmostra.BEMOBI);
        assertThat(recusas.at("/0/destino/nome").asText()).isEqualTo("BEMOBI INTERNATIONAL AS");
        assertThat(recusas.at("/0/percentual/valor").decimalValue()).isEqualByComparingTo("100");
    }

    @Test
    void controleMostraPjPeloNomeEPessoasFisicasSomadas() throws Exception {
        var r = getJson("/api/companhias/" + FreAmostra.ITAU + "/controle");
        assertThat(r.at("/vigente/documento").asLong()).isEqualTo(161946);
        var diretos = r.get("acionistas");
        var itausa = porCnpjSimples(diretos, FreAmostra.ITAUSA);
        assertThat(itausa.get("nome").asText()).isEqualTo("Itaúsa S.A.");
        assertThat(itausa.at("/total/percentual/valor").decimalValue()).isEqualByComparingTo("19.975");
        assertThat(itausa.at("/ordinarias/percentual/valor").decimalValue()).isEqualByComparingTo("39.205");
        assertThat(itausa.get("controladores").asInt()).isEqualTo(1);
        var iupar = porCnpjSimples(diretos, FreAmostra.IUPAR);
        assertThat(iupar.at("/total/percentual/valor").decimalValue()).isEqualByComparingTo("26.346");
        // a composição da IUPAR: Itaúsa com 66,532% e Cia. E. Johnston
        var naIupar = porCnpjSimples(iupar.get("composicao"), FreAmostra.ITAUSA);
        assertThat(naIupar.at("/total/percentual/valor").decimalValue()).isEqualByComparingTo("66.532");
        // pessoas físicas na composição da Itaúsa: só somadas
        var pfs = new ArrayList<JsonNode>();
        coletar(diretos, "pessoas-fisicas", pfs);
        assertThat(pfs).isNotEmpty();
        for (var pf : pfs) {
            assertThat(pf.get("nome").asText()).isEqualTo("Pessoas físicas (somadas)");
            assertThat(pf.get("cnpj").isNull()).isTrue();
            assertThat(pf.get("pessoas").asInt()).isPositive();
            assertThat(pf.get("composicao")).isEmpty();
            var pessoas = pf.get("pessoas").asInt();
            if (pessoas > 1) {
                assertThat(pf.at("/origem/linhas")).hasSize(pessoas);
                // soma de linhas do FRE: cálculo com fórmula, mantendo as linhas na origem
                for (var campo : List.of("/total/quantidade", "/total/percentual", "/ordinarias/percentual"))
                    if (!pf.at(campo + "/valor").isNull()) {
                        assertThat(pf.at(campo + "/estado").asText()).isEqualTo("calculado");
                        assertThat(pf.at(campo + "/formula").asText())
                                .startsWith("soma de " + pessoas + " linhas de pessoas físicas");
                        assertThat(pf.at(campo + "/origem/linhas")).hasSize(pessoas);
                    }
            } else {
                assertThat(pf.path("origem").has("linhas")).isFalse();
                assertThat(pf.at("/total/percentual/estado").asText()).isIn("informado", "nao-localizado");
            }
        }
        assertThat(r.get("capitalSocial")).isNotEmpty();
        assertThat(r.at("/distribuicao/acionistasPessoaFisica/valor").asLong()).isPositive();
        assertThat(r.get("historico")).hasSize(1);
    }

    private static JsonNode porCnpjSimples(JsonNode lista, String cnpj) {
        for (var n : lista) if (cnpj.equals(n.path("cnpj").asText())) return n;
        throw new AssertionError("sem " + cnpj);
    }

    private static void coletar(JsonNode lista, String tipo, List<JsonNode> saida) {
        for (var n : lista) {
            if (tipo.equals(n.get("tipo").asText())) saida.add(n);
            coletar(n.get("composicao"), tipo, saida);
        }
    }

    /** Os CPFs e nomes fictícios do recorte (README): nenhum pode chegar ao banco nem à API. */
    static Set<String> dadosPessoaisDoRecorte() throws Exception {
        var proibidos = new HashSet<String>();
        for (int ano = 2023; ano <= 2026; ano++) {
            var texto = new String(
                    FreAmostra.recorte(LeitorFre.arquivo("posicao_acionaria", ano)), StandardCharsets.ISO_8859_1);
            var m = CPF_FORMATADO.matcher(texto);
            while (m.find()) {
                proibidos.add(m.group());
                proibidos.add(m.group().replaceAll("[^0-9]", ""));
            }
            var n = Pattern.compile("PESSOA FISICA [0-9]{3}").matcher(texto);
            while (n.find()) proibidos.add(n.group());
        }
        return proibidos;
    }

    /** Aceite: nenhum CPF na API; a varredura usa os CPFs do próprio recorte e o padrão de CPF formatado. */
    @Test
    void nenhumCpfNemNomeDePessoaFisicaNaApi() throws Exception {
        var proibidos = dadosPessoaisDoRecorte();
        assertThat(proibidos).hasSizeGreaterThan(100);
        for (var cnpj : List.of(
                FreAmostra.ITAUSA,
                FreAmostra.ITAU,
                FreAmostra.AEGEA,
                FreAmostra.MOTIVA,
                FreAmostra.ALPARGATAS,
                FreAmostra.DEXCO,
                FreAmostra.NTS,
                FreAmostra.B3,
                FreAmostra.BEMOBI,
                FreAmostra.BANRISUL))
            for (var rota : List.of("participacoes", "cadeia?profundidade=5", "controle")) {
                var corpo = mvc.perform(get("/api/companhias/" + cnpj + "/" + rota))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);
                assertThat(CPF_FORMATADO.matcher(corpo).find())
                        .as(cnpj + " " + rota)
                        .isFalse();
                for (var p : proibidos) assertThat(corpo).as(cnpj + " " + rota).doesNotContain(p);
            }
    }

    /** Aceite: nenhum CPF no banco. Varre todo texto das tabelas do FRE. */
    @Test
    void nenhumCpfNemNomeDePessoaFisicaNoBanco() throws Exception {
        var proibidos = dadosPessoaisDoRecorte();
        var tabelas = List.of(
                "fre_entrega",
                "fre_documento",
                "fre_participacao",
                "fre_posicao_acionaria",
                "fre_capital_social",
                "fre_capital_social_classe",
                "fre_distribuicao_capital");
        for (var t : tabelas) {
            var linhas = banco.queryForList("select t::text from " + t + " t", String.class);
            assertThat(linhas).as(t).isNotEmpty();
            for (var l : linhas) {
                assertThat(CPF_FORMATADO.matcher(l).find()).as(t + ": " + l).isFalse();
                for (var p : proibidos) assertThat(l).as(t).doesNotContain(p);
            }
        }
        assertThat(banco.queryForObject(
                        "select count(*) from fre_posicao_acionaria where tipo='PESSOAS_FISICAS' and nome is not null",
                        Integer.class))
                .isZero();
        // o banco também barra: um nome com CPF não entra
        assertThatThrownBy(() ->
                        banco.update("update fre_posicao_acionaria set nome='FULANO 123.456.789-09' where tipo='PJ'"))
                .hasMessageContaining("check");
    }

    @Test
    void reimportarNaoGravaEmDobroEConteudoDiferenteFalha() throws Exception {
        var lote = leitor.ler(FreAmostra.fre(2026), 2026, UNIVERSO, COLETA.plusSeconds(3600));
        var g = fre.gravar(lote);
        assertThat(g.entregasNovas()).isZero();
        assertThat(g.documentosNovos()).isZero();
        var contagem = banco.queryForObject("select count(*) from fre_documento", Integer.class);
        assertThat(contagem).isEqualTo(3 + 10);
        var camadas = banco.queryForList(
                """
            select e.cnpj || ':' || d.camada from fre_documento d join fre_entrega e using (id_documento)
            where e.data_referencia = '2026-12-31' order by e.cnpj
            """,
                String.class);
        assertThat(camadas)
                .contains(
                        FreAmostra.AEGEA + ":CAMADA_FUNDA_ITAUSA",
                        FreAmostra.NTS + ":CAMADA_FUNDA_ITAUSA",
                        FreAmostra.ITAU + ":UNIVERSO_E_CAMADA_FUNDA_ITAUSA",
                        FreAmostra.B3 + ":UNIVERSO");

        var arquivos = new LinkedHashMap<String, byte[]>();
        arquivos.put(LeitorFre.indice(2026), FreAmostra.recorte(LeitorFre.indice(2026)));
        for (var t : LeitorFre.TABELAS) {
            var nome = LeitorFre.arquivo(t, 2026);
            var bytes = FreAmostra.recorte(nome);
            if (t.equals("participacao_sociedade"))
                bytes = new String(bytes, StandardCharsets.ISO_8859_1)
                        .replace("13.27000000", "13.28000000")
                        .getBytes(StandardCharsets.ISO_8859_1);
            arquivos.put(nome, bytes);
        }
        var alterado = leitor.ler(CompanhiasAmostra.zip(arquivos), 2026, UNIVERSO, COLETA);
        assertThatThrownBy(() -> fre.gravar(alterado))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("159348");
    }

    @Autowired
    Companhias companhias;

    /** O importador lê os ZIPs de um diretório (--fre.dir); rodar de novo não grava nada, e ano sem arquivo falha. */
    @Test
    void importadorLeDoDiretorioEFalhaAltoSemOArquivo(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        for (int ano = 2023; ano <= 2026; ano++)
            Files.write(dir.resolve("fre_cia_aberta_" + ano + ".zip"), FreAmostra.fre(ano));
        var antes = banco.queryForObject("select count(*) from fre_entrega", Integer.class);
        var importador = new ImportarFreSocietario(leitor, fre, companhias);
        importador.run(new org.springframework.boot.DefaultApplicationArguments("--fre.dir=" + dir));
        assertThat(banco.queryForObject("select count(*) from fre_entrega", Integer.class))
                .isEqualTo(antes);
        assertThatThrownBy(() -> importador.run(
                        new org.springframework.boot.DefaultApplicationArguments("--fre.dir=" + dir, "--fre.ano=2022")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("1 arquivo");
    }

    @Test
    void b3ComDuasEntregasNaVersaoUmGuardaAsDuas() throws Exception {
        var r = getJson("/api/companhias/" + FreAmostra.B3 + "/participacoes");
        var versoes = r.get("versoes");
        assertThat(versoes).hasSize(11);
        assertThat(versoes.at("/0/versao").asInt()).isEqualTo(1);
        assertThat(versoes.at("/0/documento").asLong()).isEqualTo(155098);
        assertThat(versoes.at("/1/versao").asInt()).isEqualTo(1);
        assertThat(versoes.at("/1/documento").asLong()).isEqualTo(158176);
        assertThat(r.at("/vigente/versao").asInt()).isEqualTo(10);
        assertThat(r.at("/vigente/documento").asLong()).isEqualTo(162700);
    }

    @Test
    void erros() throws Exception {
        mvc.perform(get("/api/companhias/11111111111111/participacoes")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/companhias/" + FreAmostra.IUPAR + "/controle")).andExpect(status().isNotFound());
        mvc.perform(get("/api/companhias/" + FreAmostra.ITAUSA + "/cadeia?profundidade=0"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/companhias/" + FreAmostra.ITAUSA + "/cadeia?profundidade=6"))
                .andExpect(status().isBadRequest());
    }

    /**
     * Amostras para o frontend ({@code frontend/scripts/amostras/itausa-i1-fre-<cnpj>.json}): as três respostas da API
     * sobre o recorte, para a Itaúsa e o Itaú Unibanco (investida com a IUPAR entre os acionistas). Se o contrato mudar, este teste falha. Para regerar:
     * {@code ./ferramentas/testar.sh verify -Dit.test=FreSocietarioApiIT -Damostras.atualizar=true}. O SHA-256 que
     * elas citam é o do ZIP montado com o recorte, não o do arquivo completo da CVM.
     */
    @Test
    void amostrasDoFrontendSaoARespostaDaApi() throws Exception {
        var pasta = Path.of("../frontend/scripts/amostras");
        var atualizar = Boolean.getBoolean("amostras.atualizar");
        for (var cnpj : List.of(FreAmostra.ITAUSA, FreAmostra.ITAU)) {
            var resposta = json.createObjectNode();
            resposta.set("participacoes", getJson("/api/companhias/" + cnpj + "/participacoes"));
            resposta.set("cadeia", getJson("/api/companhias/" + cnpj + "/cadeia"));
            resposta.set("controle", getJson("/api/companhias/" + cnpj + "/controle"));
            var arquivo = pasta.resolve("itausa-i1-fre-" + cnpj + ".json");
            if (atualizar)
                Files.writeString(arquivo, json.writerWithDefaultPrettyPrinter().writeValueAsString(resposta) + "\n");
            else
                assertThat(json.readTree(Files.readString(arquivo)))
                        .as(arquivo.toString())
                        .isEqualTo(resposta);
        }
    }
}
