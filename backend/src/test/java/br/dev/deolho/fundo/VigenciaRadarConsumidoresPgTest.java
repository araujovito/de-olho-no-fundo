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
            var originalCra = zipCra();
            var cra = new InformeCriCvm().ler(Tipo.CRA, originalCra, MES, COLETA);
            gravador.gravar(cri);
            gravador.gravar(cra);
            var junho = MES.minusMonths(3);
            var dataJunho = junho.plusDays(29);
            gravador.gravar(new InformeCriCvm().ler(Tipo.CRI, outroMes(zip(false, false)), junho, COLETA));
            gravador.gravar(new InformeCriCvm().ler(Tipo.CRA, outroMes(zipCra()), junho, COLETA));
            var data = MES.plusDays(29);
            var cnpj = InformesFiiPapel.CLASSES.get("KNCR11");
            new InformesFiiPapel(banco)
                    .gravarTrimestral(
                            "KNCR11",
                            new InformeFiiCvm.LoteTrimestral(
                                    cnpj,
                                    List.of(
                                            new InformeFiiCvm.TrimestreFii(
                                                    data,
                                                    1,
                                                    data.plusDays(5),
                                                    "Fictício",
                                                    List.of(
                                                            posicao(1, CODIGO, "CRI", "2", "60"),
                                                            posicao(2, CRA, "CRA", "10", "40"))),
                                            new InformeFiiCvm.TrimestreFii(
                                                    dataJunho,
                                                    1,
                                                    dataJunho.plusDays(5),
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
            // Manifesto com versão conflitante deve impedir ligações mesmo com fontes mensais vigentes.
            banco.update(
                    "insert into manifesto_coleta_fii(ticker,cnpj_classe,ano,iniciado_em,resultado,detalhe) values"
                            + " ('KNCR11',?,2026,now(),'FALHA_GRAVACAO',?::jsonb)",
                    cnpj,
                    "{\"conflitoTrimestral\":{\"dataReferencia\":\"2026-09-30\",\"versao\":1}}");
            var conflitoFii = resposta(mvc, json, base);
            assertThat(conflitoFii.at("/cobertura/posicoesLigadas").asInt()).isZero();
            assertThat(conflitoFii.at("/lacunas").toString()).contains("FONTE_TRIMESTRAL_CONTESTADA");
            assertThat(resposta(mvc, json, base + "?dataReferencia=" + dataJunho)
                            .at("/cobertura/posicoesLigadas")
                            .asInt())
                    .isEqualTo(2);
            banco.update("delete from manifesto_coleta_fii"); // apenas a fixture isolada, não ação operacional.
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
            var fundoJunho = resposta(mvc, json, fundo + "?dataReferencia=" + dataJunho);
            assertThat(fundoJunho.at("/cobertura/posicoesLigadas").asInt()).isEqualTo(2);
            assertThat(fundoJunho.at("/totalEventos").asInt()).isZero();
            assertThat(fundoJunho.at("/lacunas").toString()).contains("EVENTO_COM_FONTE_IDENTIDADE_CONTESTADA");
            for (String categoria : List.of("RESGATE", "ATRASO")) {
                var filtrado = resposta(mvc, json, ativo + "?categoria=" + categoria);
                assertThat(filtrado.at("/totalEventos").asInt()).isZero();
                assertThat(filtrado.at("/lacunas").toString()).contains("EVENTO_COM_FONTE_IDENTIDADE_CONTESTADA");
            }
            banco.update(
                    "insert into manifesto_coleta_fii(ticker,cnpj_classe,ano,iniciado_em,resultado,detalhe)"
                            + " values ('KNCR11',?,2026,now(),'FALHA_GRAVACAO',?::jsonb)",
                    cnpj,
                    "{\"conflitoTrimestral\":{\"dataReferencia\":\"2026-09-30\",\"versao\":1}}");
            assertThat(resposta(mvc, json, base).at("/lacunas").toString()).contains("FONTE_TRIMESTRAL_CONTESTADA");
            banco.update("delete from manifesto_coleta_fii");
            var tm = new org.springframework.jdbc.datasource.DataSourceTransactionManager(ds);
            var gravadorTx = VigenciaSecuritizacaoPgTest.proxy(gravador, tm, InformesCriGuardados.class);
            var revisao = VigenciaSecuritizacaoPgTest.proxy(
                    new RevisaoFonteSecuritizacao(banco, gravadorTx), tm, RevisaoFonteSecuritizacao.class);
            var original = originalCra;
            // O mesmo arquivo reproduz a prova histórica só após a decisão explícita de revisão.
            long pendente = revisao.ultima(Tipo.CRA, MES).id();
            revisao.aplicar(
                    new RevisaoFonteSecuritizacao.Pedido(
                            RevisaoFonteSecuritizacao.Acao.REVALIDAR,
                            Tipo.CRA,
                            MES,
                            pendente,
                            cra.sha256(),
                            cra.sha256(),
                            "Validação explícita apenas da fixture."),
                    original,
                    COLETA);
            assertThat(resposta(mvc, json, ativo)
                            .at("/eventos/0/evento/declaracao")
                            .isObject())
                    .isTrue();
            assertThat(resposta(mvc, json, fundo).at("/totalEventos").asInt()).isOne();
            // Mesma chave declarada, mas novos bytes: o lote pode ser substituído, a prova de evento não.
            var alterado = alterarCra(original);
            var candidato = new InformeCriCvm().ler(Tipo.CRA, alterado, MES, COLETA);
            assertThatThrownBy(() -> gravadorTx.gravar(candidato)).hasMessageContaining("outro ZIP");
            long conflito = revisao.ultima(Tipo.CRA, MES).id();
            revisao.aplicar(
                    new RevisaoFonteSecuritizacao.Pedido(
                            RevisaoFonteSecuritizacao.Acao.SUBSTITUIR,
                            Tipo.CRA,
                            MES,
                            conflito,
                            cra.sha256(),
                            candidato.sha256(),
                            "Substituição explícita apenas da fixture."),
                    alterado,
                    COLETA);
            var publicado = resposta(mvc, json, base);
            assertThat(publicado.at("/fonteCra/arquivoSha256").asText()).isEqualTo(candidato.sha256());
            assertThat(publicado.at("/posicoes/1/vinculo").asText()).isEqualTo("CONFIRMADO_CODIGO_CHAVE");
            assertThat(resposta(mvc, json, ativo)
                            .at("/eventos/0/evento/identidadeContestada")
                            .asBoolean())
                    .isTrue();
            assertThat(resposta(mvc, json, ativo)
                            .at("/eventos/0/evento/declaracao")
                            .isNull())
                    .isTrue();
            assertThat(resposta(mvc, json, fundo).at("/totalEventos").asInt()).isZero();
            assertThatThrownBy(() -> eventos.registrar(
                            CRA,
                            MES,
                            new Declaracao(Categoria.RESGATE, data, Natureza.PREVISTO, Escopo.CLASSE, null),
                            new Trecho(1, trecho),
                            doc))
                    .hasMessageContaining("outra prova da identidade");
            assertThat(resposta(mvc, json, "/api/fundos/papel/radar-credito/eventos/" + id + "/historico")
                            .at("/0/identidadeContestada")
                            .asBoolean())
                    .isTrue();
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    @Test
    void medeConsultasDeVigenciaEIdentidadeEmEventosDoMesmoPeriodo() throws Exception {
        String url = System.getenv("FUNDO_PG_TEST_URL");
        assumeTrue(url != null, "PG descartável opcional");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var admin = new JdbcTemplate(new DriverManagerDataSource(url, "testador", ""));
        var schema = "radar_medicao_" + Long.toUnsignedString(System.nanoTime());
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
            var codigos = List.of("CRA020001P7", "CRA020001P8", "CRA020001P9", "CRA020001P0");
            var lote = new InformeCriCvm().ler(Tipo.CRA, multiplicarCra(zipCra(), codigos), MES, COLETA);
            new InformesCriGuardados(banco).gravar(lote);
            var data = MES.plusDays(29);
            var cnpj = InformesFiiPapel.CLASSES.get("KNCR11");
            var posicoes = new java.util.ArrayList<InformeFiiCvm.AtivoFii>();
            for (int i = 0; i < codigos.size(); i++) posicoes.add(posicao(i + 1, codigos.get(i), "CRA", "10", "10"));
            new InformesFiiPapel(banco)
                    .gravarTrimestral(
                            "KNCR11",
                            new InformeFiiCvm.LoteTrimestral(
                                    cnpj,
                                    List.of(new InformeFiiCvm.TrimestreFii(
                                            data, 1, data.plusDays(5), "Fictício", posicoes)),
                                    InformeFiiCvm.fonteTrimestral(2026),
                                    List.of("teste.csv"),
                                    "ab".repeat(32),
                                    COLETA));
            var radar = new RadarCreditoFiiPapel(banco, new ConciliacaoMxrf11(banco, json));
            var eventos = new EventosCreditoFiiPapel(banco, radar);
            for (int i = 0; i < codigos.size(); i++)
                for (int j = 0; j < 5; j++) {
                    var codigo = codigos.get(i);
                    String trecho = "Esta previsto o resgate dos certificados desta classe.";
                    var doc = pdf(trecho, 1000L + i * 5 + j, codigo);
                    eventos.arquivar(doc);
                    eventos.registrar(
                            codigo,
                            MES,
                            new Declaracao(Categoria.RESGATE, data.plusDays(j), Natureza.PREVISTO, Escopo.CLASSE, null),
                            new Trecho(1, trecho),
                            doc);
                }
            var medidor = new Medidor(ds);
            var tm = new org.springframework.jdbc.datasource.DataSourceTransactionManager(ds);
            var leitura = VigenciaSecuritizacaoPgTest.proxy(
                    new EventosCreditoFiiPapel(medidor, radar), tm, EventosCreditoFiiPapel.class);
            var mvc = MockMvcBuilders.standaloneSetup(new EventosCreditoFiiPapelController(leitura))
                    .build();
            var resultado = resposta(mvc, json, "/api/fundos/papel/KNCR11/radar-credito/eventos");
            assertThat(resultado.at("/totalEventos").asInt()).isEqualTo(20);
            assertThat(medidor.situacoes).isOne();
            assertThat(medidor.identidades).isEqualTo(4);
            // Medição cobre leituras SQL de revalidação de identidade, não consultas trimestrais.
            System.out.printf(
                    "20 eventos: %d consulta(s) de vigência, %d de identidade%n",
                    medidor.situacoes, medidor.identidades);
            VigenciaSecuritizacao.observarFalha(banco, Tipo.CRA, MES, lote.fonte(), "ff".repeat(32), COLETA);
            medidor.situacoes = 0;
            medidor.identidades = 0;
            var suspenso =
                    resposta(mvc, json, "/api/fundos/papel/radar-credito/ativos/" + codigos.getFirst() + "/eventos");
            assertThat(suspenso.at("/totalEventos").asInt()).isEqualTo(5);
            assertThat(suspenso.at("/eventos/0/evento/identidadeContestada").asBoolean())
                    .isTrue();
            assertThat(medidor.situacoes).isOne();
            assertThat(medidor.identidades).isZero();
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    private static final class Medidor extends JdbcTemplate {
        int situacoes;
        int identidades;

        Medidor(javax.sql.DataSource ds) {
            super(ds);
        }

        @Override
        public <T> T queryForObject(String sql, Class<T> tipo, Object... args) {
            if (sql.contains("pendencias as (select o.estado")) situacoes++;
            return super.queryForObject(sql, tipo, args);
        }

        @Override
        public <T> List<T> query(String sql, org.springframework.jdbc.core.RowMapper<T> m, Object... args) {
            if (sql.contains("where c.competencia=? and c.codigo_cetip=?")) identidades++;
            return super.query(sql, m, args);
        }
    }

    private static byte[] multiplicarCra(byte[] zip, List<String> codigos) throws Exception {
        var arquivos = new java.util.HashMap<String, byte[]>();
        try (var in = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip))) {
            for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                var dados = in.readAllBytes();
                if (e.getName().equals(Tipo.CRA.arquivo("classe", 2026))) {
                    var linhas = new String(dados, java.nio.charset.StandardCharsets.UTF_8).split("\\R");
                    var sb = new StringBuilder(linhas[0]).append("\n");
                    for (var codigo : codigos)
                        sb.append(linhas[1].replace(CRA, codigo)).append("\n");
                    dados = sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                }
                arquivos.put(e.getName(), dados);
            }
        }
        return SerieFiiAmostra.zip(arquivos);
    }

    private static byte[] alterarCra(byte[] zip) throws Exception {
        var arquivos = new java.util.HashMap<String, byte[]>();
        try (var in = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip))) {
            for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                var dados = in.readAllBytes();
                if (e.getName().equals(Tipo.CRA.arquivo("classe", 2026))) {
                    dados = new String(dados, java.nio.charset.StandardCharsets.UTF_8)
                            .replace("Em atraso", "Adimplente")
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8);
                }
                arquivos.put(e.getName(), dados);
            }
        }
        return SerieFiiAmostra.zip(arquivos);
    }

    private static byte[] outroMes(byte[] zip) throws Exception {
        var arquivos = new java.util.HashMap<String, byte[]>();
        try (var in = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip))) {
            for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                var conteudo = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)
                        .replace("2026-09-01", "2026-06-01");
                arquivos.put(e.getName(), conteudo.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        return SerieFiiAmostra.zip(arquivos);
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
        return pdf(trecho, 123L, CRA);
    }

    private static ArquivoBaixado pdf(String trecho, long id, String codigo) throws Exception {
        try (var documento = new PDDocument();
                var bytes = new ByteArrayOutputStream()) {
            var pagina = new PDPage();
            documento.addPage(pagina);
            try (var texto = new PDPageContentStream(documento, pagina)) {
                texto.beginText();
                texto.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                texto.newLineAtOffset(45, 700);
                texto.showText("Documento de teste para " + codigo + ", CNPJ 02.773.542/0001-22.");
                texto.newLineAtOffset(0, -20);
                texto.showText(trecho);
                texto.endText();
            }
            documento.save(bytes);
            byte[] b = bytes.toByteArray();
            return new ArquivoBaixado(
                    id,
                    URI.create("https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=" + id),
                    b,
                    Formato.PDF,
                    CsvCvm.sha256(b),
                    COLETA);
        }
    }
}
