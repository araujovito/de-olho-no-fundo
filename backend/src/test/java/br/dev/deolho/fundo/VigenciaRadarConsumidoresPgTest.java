package br.dev.deolho.fundo;

import static br.dev.deolho.fundo.EventosCreditoFiiPapel.*;
import static br.dev.deolho.fundo.RadarCreditoFiiPapelTest.*;
import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import br.dev.deolho.fundo.InformeCriCvm.Tipo;
import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.Formato;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class VigenciaRadarConsumidoresPgTest {
    @Test
    void consultaPublicaSuspendeSomenteProvasContestadas() throws Exception {
        String url = System.getenv("FUNDO_PG_TEST_URL");
        assumeTrue(url != null, "PG descartável opcional");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var admin = new JdbcTemplate(new DriverManagerDataSource(url, "testador", ""));
        String schema = "radar_cons_" + Long.toUnsignedString(System.nanoTime());
        admin.execute("create schema " + schema);
        try {
            var ds = new DriverManagerDataSource(url + "?currentSchema=" + schema, "testador", "");
            Flyway.configure()
                    .dataSource(ds)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .load()
                    .migrate();
            var banco = new JdbcTemplate(ds);
            var json = new ObjectMapper().findAndRegisterModules();
            var gravador = new InformesCriGuardados(banco);
            var cri = new InformeCriCvm().ler(Tipo.CRI, zip(false, false), MES, COLETA);
            var cra = new InformeCriCvm().ler(Tipo.CRA, zipCra(), MES, COLETA);
            gravador.gravar(cri);
            gravador.gravar(cra);
            var data = MES.plusDays(29);
            var cnpj = InformesFiiPapel.CLASSES.get("KNCR11");
            new InformesFiiPapel(banco)
                    .gravarTrimestral(
                            "KNCR11",
                            new InformeFiiCvm.LoteTrimestral(
                                    cnpj,
                                    List.of(new InformeFiiCvm.TrimestreFii(
                                            data,
                                            1,
                                            data.plusDays(5),
                                            "Fictício",
                                            List.of(
                                                    posicao(1, CODIGO, "CRI", "2", "60"),
                                                    posicao(2, CRA, "CRA", "10", "40")))),
                                    InformeFiiCvm.fonteTrimestral(2026),
                                    List.of("teste.csv"),
                                    "ab".repeat(32),
                                    COLETA));
            var radar = new RadarCreditoFiiPapel(banco, new ConciliacaoMxrf11(banco, json));
            var eventos = new EventosCreditoFiiPapel(banco, radar);
            String trecho = "Esta previsto o resgate dos certificados desta classe.";
            var doc = pdf(trecho);
            eventos.arquivar(doc);
            var id = eventos.registrar(
                            CRA,
                            MES,
                            new Declaracao(Categoria.RESGATE, data, Natureza.PREVISTO, Escopo.CLASSE, null),
                            new Trecho(1, trecho),
                            doc)
                    .eventoId();
            var mvc = MockMvcBuilders.standaloneSetup(
                            new RadarCreditoFiiPapelController(radar), new EventosCreditoFiiPapelController(eventos))
                    .build();
            var base = "/api/fundos/papel/KNCR11/radar-credito";
            var ativo = "/api/fundos/papel/radar-credito/ativos/" + CRA + "/eventos";
            var fundo = base + "/eventos";
            assertThat(resposta(mvc, json, base)
                            .at("/cobertura/posicoesLigadas")
                            .asInt())
                    .isEqualTo(2);
            assertThat(resposta(mvc, json, ativo).at("/totalEventos").asInt()).isOne();
            VigenciaSecuritizacao.observarFalha(banco, Tipo.CRI, MES, cri.fonte(), "ff".repeat(32), COLETA);
            var somenteCri = resposta(mvc, json, base);
            assertThat(somenteCri.at("/posicoes/0/vinculo").asText()).isEqualTo("FONTE_CONTESTADA");
            assertThat(somenteCri.at("/posicoes/0/evidencia").isNull()).isTrue();
            assertThat(somenteCri.at("/posicoes/1/vinculo").asText()).isEqualTo("CONFIRMADO_CODIGO_CHAVE");
            assertThat(somenteCri.at("/cobertura/fracaoValorLigado").asDouble()).isEqualTo(0.4);
            assertThat(somenteCri.at("/fonteCri/arquivoSha256").asText()).isEqualTo(cri.sha256());
            assertThat(resposta(mvc, json, ativo)
                            .at("/eventos/0/evento/declaracao")
                            .isObject())
                    .isTrue();
            VigenciaSecuritizacao.observarFalha(banco, Tipo.CRA, MES, cra.fonte(), "ee".repeat(32), COLETA);
            var bloqueado = resposta(mvc, json, base);
            assertThat(bloqueado.at("/cobertura/valorCriCra").asDouble()).isEqualTo(100.0);
            assertThat(bloqueado.at("/cobertura/fracaoValorLigado").asDouble()).isZero();
            var e = resposta(mvc, json, ativo).at("/eventos/0/evento");
            assertThat(e.at("/identidadeContestada").asBoolean()).isTrue();
            assertThat(e.at("/verificabilidade").asText()).isEqualTo("FONTE_DIVERGENTE");
            assertThat(e.at("/declaracao").isNull()).isTrue();
            assertThat(e.at("/evidencia/trecho").isNull()).isTrue();
            assertThat(resposta(mvc, json, "/api/fundos/papel/radar-credito/eventos/" + id + "/historico")
                            .at("/0/identidadeContestada")
                            .asBoolean())
                    .isTrue();
            assertThat(resposta(mvc, json, fundo).at("/totalEventos").asInt()).isZero();
            banco.update(
                    "insert into manifesto_coleta_fii(ticker,cnpj_classe,ano,iniciado_em,resultado,detalhe)"
                            + " values ('KNCR11',?,2026,now(),'FALHA_GRAVACAO',?::jsonb)",
                    cnpj,
                    "{\"conflitoTrimestral\":{\"dataReferencia\":\"2026-09-30\",\"versao\":1}}");
            assertThat(resposta(mvc, json, base).at("/lacunas").toString()).contains("FONTE_TRIMESTRAL_CONTESTADA");
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    private static JsonNode resposta(MockMvc mvc, ObjectMapper json, String rota) throws Exception {
        var r = mvc.perform(get(rota)).andReturn().getResponse();
        assertThat(r.getStatus()).as(rota + ": " + r.getContentAsString()).isEqualTo(200);
        return json.readTree(r.getContentAsByteArray());
    }

    private static InformeFiiCvm.AtivoFii posicao(int ordem, String codigo, String tipo, String emissao, String valor) {
        return new InformeFiiCvm.AtivoFii(
                ordem,
                tipo,
                "Posição sintética " + codigo,
                CNPJ,
                CNPJ,
                emissao,
                "1",
                null,
                null,
                null,
                null,
                new BigDecimal(valor),
                ordem + 1);
    }

    private static ArquivoBaixado pdf(String trecho) throws Exception {
        try (var documento = new PDDocument();
                var bytes = new ByteArrayOutputStream()) {
            var pagina = new PDPage();
            documento.addPage(pagina);
            try (var texto = new PDPageContentStream(documento, pagina)) {
                texto.beginText();
                texto.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                texto.newLineAtOffset(45, 700);
                texto.showText("Documento de teste para " + CRA + ", CNPJ 02.773.542/0001-22.");
                texto.newLineAtOffset(0, -20);
                texto.showText(trecho);
                texto.endText();
            }
            documento.save(bytes);
            byte[] b = bytes.toByteArray();
            return new ArquivoBaixado(
                    123L,
                    URI.create("https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=123"),
                    b,
                    Formato.PDF,
                    CsvCvm.sha256(b),
                    COLETA);
        }
    }
}
