package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.fator.Documento;
import br.dev.deolho.fundo.fator.Lote;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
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
 * Importação idempotente do dossiê de devedores e a API, a partir dos recortes do levantamento
 * (src/test/resources/devedores/README.md) e dos recortes oficiais de fatores externos. As respostas vão para
 * {@code target/dossie-devedores/}; com {@code DEVEDORES_DADOS} apontando o diretório completo, o último teste importa
 * tudo e grava as respostas de todos os devedores em {@code target/dossie-devedores-completo/} (de onde saem as
 * amostras do frontend).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class DossieDevedoresIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Instant COLETA = Instant.parse("2026-12-07T21:00:00Z");
    private static final Path RECORTE = Path.of("src/test/resources/devedores");

    @Autowired
    DossieDevedores dossie;

    @Autowired
    FatoresExternos fatores;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private static Documento documento(String url, byte[] bytes, String licenca) {
        return Documento.de(url, bytes, COLETA, licenca);
    }

    private void importarFatores() {
        var oni = br.dev.deolho.fundo.fator.Recortes.bytes("RONI.ascii.txt");
        fatores.gravar(Lote.enso(
                documento(ImportarFatores.RONI.toString(), oni, "domínio público"),
                "enso-roni",
                new String(oni, StandardCharsets.UTF_8)));
        var prob = br.dev.deolho.fundo.fator.Recortes.bytes("enso-probabilidades.html");
        fatores.gravar(Lote.probabilidades(
                documento(ImportarFatores.PROBABILIDADES.toString(), prob, "domínio público"),
                new String(prob, StandardCharsets.UTF_8)));
        var xlsx = br.dev.deolho.fundo.fator.Recortes.bytes("CMO-Historical-Data-Monthly.xlsx");
        fatores.gravar(
                Lote.pinkSheet(documento(ImportarFatores.COMMODITY_MARKETS.toString(), xlsx, "CC BY 4.0"), xlsx));
        var anp = br.dev.deolho.fundo.fator.Recortes.bytes("anp-diesel-2026-11.csv");
        fatores.gravar(Lote.dieselAnp(
                documento(
                        "https://www.gov.br/anp/pt-br/centrais-de-conteudo/dados-abertos/arquivos/shpc/dsan/2026/11-diesel-gnv.csv",
                        anp,
                        "dados abertos"),
                CsvCvm.texto(anp)));
        var conab = br.dev.deolho.fundo.fator.Recortes.bytes("LevantamentoGraos.txt");
        fatores.gravar(
                Lote.conab(documento(ImportarFatores.CONAB.toString(), conab, "CC BY-ND 3.0"), CsvCvm.texto(conab)));
    }

    private DossieDevedores.Resultado importar() throws Exception {
        return ImportarDevedores.importar(
                dossie,
                RECORTE,
                br.dev.deolho.fundo.dossie.Recortes.classificacao().getBytes(StandardCharsets.UTF_8));
    }

    private int contar(String tabela) {
        return banco.queryForObject("select count(*) from " + tabela, Integer.class);
    }

    @Test
    void reimportarOsMesmosArquivosNaoDuplicaNada() throws Exception {
        var r = importar();
        assertThat(r.devedores()).isEqualTo(14);
        assertThat(r.eventosNovos()).isPositive();
        assertThat(r.eventosIguais()).isZero();
        int eventos = contar("devedor_evento");
        int citados = contar("devedor_citado");
        int linhas = contar("devedor_linha");
        assertThat(eventos).isEqualTo(r.eventosNovos());
        assertThat(citados).isEqualTo(r.citadosNovos());

        var deNovo = importar();
        assertThat(deNovo.eventosNovos()).isZero();
        assertThat(deNovo.eventosIguais()).isEqualTo(eventos);
        assertThat(deNovo.citadosNovos()).isZero();
        assertThat(contar("devedor_evento")).isEqualTo(eventos);
        assertThat(contar("devedor_citado")).isEqualTo(citados);
        assertThat(contar("devedor_linha")).isEqualTo(linhas);
        assertThat(contar("devedor")).isEqualTo(14);
        assertThat(contar("devedor_importacao")).isEqualTo(3);
    }

    @Test
    void listaComSituacaoInformadaUltimoEventoEResumoDaMatriz() throws Exception {
        importarFatores();
        importar();
        mvc.perform(get("/api/devedores"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aviso", startsWith("Exposição não é impacto")))
                .andExpect(jsonPath("$.arquivos", hasSize(3)))
                .andExpect(jsonPath("$.arquivos[1].arquivo").value("documentos.json"))
                .andExpect(jsonPath("$.arquivos[1].geradoEm").value("07/12/2026"))
                .andExpect(jsonPath("$.fatores", hasSize(8)))
                .andExpect(jsonPath("$.regras[1].codigo").value("E1"))
                .andExpect(jsonPath("$.regras[1].fonteUrl").value(br.dev.deolho.fundo.dossie.Matriz.MAPA_URL))
                .andExpect(jsonPath("$.contagens.devedores").value(14))
                .andExpect(jsonPath("$.contagens.comEventos").value(12))
                .andExpect(
                        jsonPath("$.contagens.buscaFundosNet['fora do escopo']").value(1))
                .andExpect(jsonPath("$.devedores", hasSize(14)))
                // do maior valor impresso para o menor
                .andExpect(jsonPath("$.devedores[0].chave").value("fiagroquatrogeracoes"))
                .andExpect(jsonPath("$.devedores[0].fatores.diesel").value("não dá para saber"))
                .andExpect(jsonPath("$.devedores[?(@.chave=='dacalda')].situacaoInformada[0].situacao")
                        .value(contains("Adimplente")))
                .andExpect(jsonPath("$.devedores[?(@.chave=='dacalda')].ultimoEvento.tipo")
                        .value(contains("resgate_antecipado")))
                .andExpect(jsonPath("$.devedores[?(@.chave=='dacalda')].ultimoEvento.dataBase")
                        .value(contains("2026-11-24")))
                .andExpect(jsonPath("$.devedores[?(@.chave=='dacalda')].fatores.acucar")
                        .value(contains("exposto")))
                .andExpect(jsonPath("$.devedores[?(@.chave=='leal')].buscaFundosNet")
                        .value(contains("não localizado")))
                .andExpect(jsonPath("$.devedores[?(@.chave=='fiagroquatrogeracoes')].buscaFundosNet")
                        .value(contains("fora do escopo")))
                .andExpect(jsonPath("$.devedores[?(@.chave=='hohl')].exposicao.valorMilhoesSoma")
                        .value(contains(61.0)));
        var corpo = mvc.perform(get("/api/devedores")).andReturn().getResponse().getContentAsString();
        var contagens = json.readTree(corpo).get("contagens");
        assertThat(contagens.get("celulasExposto").asInt()
                        + contagens.get("celulasNaoExposto").asInt()
                        + contagens.get("celulasNaoDaParaSaber").asInt())
                .isEqualTo(14 * 8);
        gravar("devedores.json", corpo);
    }

    @Test
    void dossieDaDacaldaComALinhaDoTempoEOAcucarDaPinkSheet() throws Exception {
        importarFatores();
        importar();
        var r = mvc.perform(get("/api/devedores/dacalda"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Dacalda"))
                .andExpect(jsonPath("$.fundosNet.situacao").value("localizado"))
                .andExpect(jsonPath("$.emissoes[0].idFundo").value(9964))
                .andExpect(jsonPath("$.exposicao.competencia").value("2026-10"))
                .andExpect(jsonPath("$.linhas[0].percentualPlImpresso").value("0,5%"))
                .andExpect(jsonPath("$.linhas[0].fonte.url")
                        .value("https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1385016#page=11"))
                .andExpect(jsonPath("$.eventos", hasSize(6)))
                .andExpect(jsonPath("$.eventos[0].tipo").value("resgate_antecipado"))
                .andExpect(jsonPath("$.eventos[0].dataFato").value("2026-11-24"))
                .andExpect(jsonPath("$.eventos[0].observacao", containsString("efetivação não foi localizada")))
                .andExpect(jsonPath("$.eventos[?(@.tipo=='adimplente_informado')].informe.situacao")
                        .value(contains("Adimplente")))
                .andExpect(jsonPath("$.eventos[?(@.tipo=='adimplente_informado')].dataBase")
                        .value(contains("2026-10-01")))
                .andExpect(jsonPath("$.documentosSemEvento[0].trecho", startsWith("tivemos o pagamento")))
                .andExpect(jsonPath("$.fatores[?(@.fator=='acucar')].estado").value(contains("exposto")))
                .andExpect(jsonPath("$.fatores[?(@.fator=='acucar')].valores[0].serie")
                        .value(contains("pink-acucar")))
                .andExpect(jsonPath("$.fatores[?(@.fator=='acucar')].valores[0].periodo")
                        .value(contains("2026M11")))
                .andExpect(jsonPath("$.fatores[?(@.fator=='acucar')].valores[1].periodo")
                        .value(contains("2026M10")))
                .andExpect(jsonPath("$.fatores[?(@.fator=='acucar')].valores[0].documento.licenca")
                        .value(contains("CC BY 4.0")))
                // PR não está no recorte da ANP: célula exposta, sem valor importado
                .andExpect(jsonPath("$.fatores[?(@.fator=='diesel')].estado").value(contains("exposto")))
                .andExpect(
                        jsonPath("$.fatores[?(@.fator=='diesel')].valores[0]").doesNotExist())
                .andExpect(jsonPath("$.fatores[?(@.fator=='soja')].valores[0]").doesNotExist())
                .andReturn();
        gravar("devedor-dacalda.json", r.getResponse().getContentAsString());
    }

    @Test
    void dossiesComValoresDeEnsoDieselESafraEADivergenciaDeSecuritizadora() throws Exception {
        importarFatores();
        importar();
        var agro = mvc.perform(get("/api/devedores/agronorte"))
                .andExpect(jsonPath(
                                "$.eventos[?(@.tipo=='adimplente_informado')].informe.direitosCreditoriosVencidosNaoPagos")
                        .value(contains(90481279.17)))
                .andExpect(jsonPath("$.eventos[?(@.tipo=='adimplente_informado')].informe.nota")
                        .value(contains(startsWith("O Informe cobre 2 séries"))))
                .andExpect(jsonPath("$.fatores[?(@.fator=='enso')].estado").value(contains("exposto")))
                .andExpect(jsonPath("$.fatores[?(@.fator=='enso')].valores[0].serie")
                        .value(contains("enso-roni")))
                .andExpect(jsonPath("$.fatores[?(@.fator=='enso')].valores[1].serie")
                        .value(contains("enso-prob-el-nino")))
                .andExpect(jsonPath("$.fatores[?(@.fator=='enso')].valores[1].recorte")
                        .value(contains("emitida em 2026-11")))
                .andReturn();
        gravar("devedor-agronorte.json", agro.getResponse().getContentAsString());
        var mv = mvc.perform(get("/api/devedores/morroverde"))
                .andExpect(jsonPath("$.fatores[?(@.fator=='diesel')].valores[0].recorte")
                        .value(contains("MG")))
                .andExpect(jsonPath("$.fatores[?(@.fator=='diesel')].valores[0].observacoes")
                        .exists())
                .andExpect(
                        jsonPath("$.fatores[?(@.fator=='fertilizantes')].regra").value(contains("F1")))
                .andExpect(jsonPath("$.fatores[?(@.fator=='fertilizantes')].valores", contains(hasSize(6))))
                .andReturn();
        gravar("devedor-morroverde.json", mv.getResponse().getContentAsString());
        var leal = mvc.perform(get("/api/devedores/leal"))
                .andExpect(jsonPath("$.fundosNet.situacao").value("não localizado"))
                .andExpect(jsonPath("$.securitizadoras[0].nome").value("Vert Companhia Securitizadora"))
                .andExpect(jsonPath("$.securitizadoras[1].nome").value("OPEA SECURITIZADORA S.A."))
                .andExpect(jsonPath("$.divergencias[?(@.tipo=='securitizadora')].fontes[1].noXml")
                        .value(contains("LISTA_ATIV/TIT_AGRO_CRED_PRIV[14]")))
                .andExpect(jsonPath("$.eventos[0].tipo").value("nao_pagamento"))
                .andExpect(jsonPath("$.eventos[0].dataBase").value("2026-10-31"))
                .andExpect(jsonPath("$.fatores[?(@.fator=='safra')].estado").value(contains("exposto")))
                .andExpect(jsonPath("$.fatores[?(@.fator=='enso')].valores[0].valor")
                        .exists())
                .andExpect(jsonPath("$.fatores[?(@.fator=='safra')].nota")
                        .value(contains(startsWith("Valores como a Conab"))))
                .andReturn();
        gravar("devedor-leal.json", leal.getResponse().getContentAsString());
        var fundo = mvc.perform(get("/api/devedores/fiagroquatrogeracoes"))
                .andExpect(jsonPath("$.tipo").value("fundo"))
                .andExpect(jsonPath("$.eventos", hasSize(0)))
                .andExpect(jsonPath("$.fundosNet.nota", startsWith("Fundo investido")))
                .andReturn();
        gravar("devedor-fiagroquatrogeracoes.json", fundo.getResponse().getContentAsString());
        mvc.perform(get("/api/devedores/hohl"))
                .andExpect(jsonPath("$.eventos[0].tipo").value("adimplente_informado"))
                // a emissão da Höhl tem duas séries no Informe; o fundo tem a CRA02300LWZ
                .andExpect(jsonPath("$.eventos[0].informe.seriesDoInforme", contains("CRA02300LWZ", "CRA02300M2H")))
                .andExpect(jsonPath("$.eventos[1].tipo").value("waiver"));
    }

    @Test
    void chaveForaDoFormatoOuForaDoInventario() throws Exception {
        importar();
        mvc.perform(get("/api/devedores/Hohl")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/devedores/naoexiste")).andExpect(status().isNotFound());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "DEVEDORES_DADOS", matches = ".+")
    void levantamentoCompleto() throws Exception {
        importarFatores();
        var r = ImportarDevedores.importar(dossie, Path.of(System.getenv("DEVEDORES_DADOS")));
        assertThat(r.devedores()).isEqualTo(57);
        var saida = Path.of("target/dossie-devedores-completo");
        Files.createDirectories(saida);
        var lista = mvc.perform(get("/api/devedores")).andReturn().getResponse().getContentAsString();
        Files.writeString(saida.resolve("devedores.json"), bonito(lista));
        for (var no : json.readTree(lista).get("devedores")) {
            var chave = no.get("chave").asText();
            var corpo = mvc.perform(get("/api/devedores/" + chave))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            Files.writeString(saida.resolve("devedor-" + chave + ".json"), bonito(corpo));
        }
        assertThat(ImportarDevedores.importar(dossie, Path.of(System.getenv("DEVEDORES_DADOS")))
                        .eventosNovos())
                .isZero();
    }

    private String bonito(String corpo) throws Exception {
        return json.writerWithDefaultPrettyPrinter().writeValueAsString(json.readTree(corpo)) + "\n";
    }

    private void gravar(String nome, String corpo) throws Exception {
        var saida = Path.of("target/dossie-devedores");
        Files.createDirectories(saida);
        Files.writeString(saida.resolve(nome), bonito(corpo));
    }
}
