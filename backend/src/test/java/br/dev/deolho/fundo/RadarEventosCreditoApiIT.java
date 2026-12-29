package br.dev.deolho.fundo;

import static br.dev.deolho.fundo.RadarCreditoFiiPapelTest.*;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.dev.deolho.fundo.EventosCreditoFiiPapel.Acao;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Categoria;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Declaracao;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Escopo;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Natureza;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Trecho;
import br.dev.deolho.fundo.InformeCriCvm.Tipo;
import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.ClienteFundosNet;
import br.dev.deolho.fundo.fundosnet.Formato;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RadarEventosCreditoApiIT {
    private static final String API = "/api/fundos/papel";
    private static final String ATIVO = API + "/radar-credito/ativos/" + CRA + "/eventos";
    private static final String FUNDO = API + "/KNCR11/radar-credito/eventos";
    private static final LocalDate BASE = LocalDate.of(2026, 9, 30);
    private static PostgreSQLContainer<?> postgres;

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry p) {
        String local = System.getenv("FUNDO_PG_TEST_RADAR_URL");
        if (local != null) {
            if (!local.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_radar_teste"))
                throw new IllegalArgumentException("Banco descartável obrigatório");
            p.add("spring.datasource.url", () -> local);
            p.add("spring.datasource.username", () -> "testador");
            p.add("spring.datasource.password", () -> "");
        } else {
            postgres = new PostgreSQLContainer<>("postgres:16-alpine");
            postgres.start();
            p.add("spring.datasource.url", postgres::getJdbcUrl);
            p.add("spring.datasource.username", postgres::getUsername);
            p.add("spring.datasource.password", postgres::getPassword);
        }
    }

    @AfterAll
    static void parar() {
        if (postgres != null) postgres.stop();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    InformesCriGuardados cri;

    @Autowired
    InformesFiiPapel fii;

    @Autowired
    EventosCreditoFiiPapel eventos;

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate banco;

    @Test
    void versionaComNovoDocumentoEExibeSomenteExposicaoConfirmada() throws Exception {
        carregarIdentidadeSintetica();
        String previsto = "Esta previsto o resgate dos certificados desta classe.";
        var doc = pdf(1, previsto);
        eventos.arquivar(doc);
        mvc.perform(get("/api/v1/operacao/qualidade"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coberturaEventos").value("NAO_MEDIDA"))
                .andExpect(jsonPath("$.evidenciasLocais.eventos.estado").value("EVIDENCIA_LOCAL_PARCIAL"))
                .andExpect(jsonPath("$.evidenciasLocais.eventos.eventosRegistrados")
                        .value(0))
                .andExpect(jsonPath("$.evidenciasLocais.eventos.arquivosFonteVersionados")
                        .value(1))
                .andExpect(jsonPath("$.evidenciasLocais.coberturaExternaNaoVerificada")
                        .value(true));
        var d = new Declaracao(Categoria.RESGATE, BASE, Natureza.PREVISTO, Escopo.CLASSE, null);
        var trecho = new Trecho(1, previsto);
        var primeira = eventos.registrar(CRA, MES, d, trecho, doc);
        assertThat(eventos.registrar(CRA, MES, d, trecho, doc).nova()).isFalse();

        String pago = "Informamos a conclusao do resgate desta classe em 2 de outubro.";
        var novo = pdf(2, pago);
        eventos.arquivar(novo);
        var retificacao = new Declaracao(Categoria.PAGAMENTO, BASE.plusDays(2), Natureza.OCORRIDO, Escopo.CLASSE, null);
        assertThat(eventos.revisar(primeira.eventoId(), 1, Acao.RETIFICACAO, retificacao, new Trecho(1, pago), novo)
                        .versao())
                .isEqualTo(2);
        assertThat(eventos.revisar(primeira.eventoId(), 1, Acao.RETIFICACAO, retificacao, new Trecho(1, pago), novo)
                        .nova())
                .isFalse();

        mvc.perform(get(ATIVO + "?categoria=RESGATE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEventos").value(0));
        mvc.perform(get(ATIVO + "?categoria=PAGAMENTO&de=2026-10-02&ate=2026-10-02&tamanhoPagina=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEventos").value(1))
                .andExpect(jsonPath("$.eventos[0].evento.declaracao.natureza").value("OCORRIDO"))
                .andExpect(jsonPath("$.eventos[0].evento.evidencia.documentoId").value(2))
                .andExpect(jsonPath("$.eventos[0].evento.evidencia.trecho").value(pago))
                .andExpect(jsonPath("$.eventos[0].posicoesTrimestrais", hasSize(0)));

        mvc.perform(get(FUNDO)).andExpect(jsonPath("$.eventos", hasSize(0)));
        var ativos = List.of(posicao(1, "1", "60"), posicao(2, "0", "40"));
        fii.gravarTrimestral(
                "KNCR11",
                new InformeFiiCvm.LoteTrimestral(
                        InformesFiiPapel.CLASSES.get("KNCR11"),
                        List.of(new InformeFiiCvm.TrimestreFii(BASE, 1, BASE.plusDays(5), "FII fictício", ativos)),
                        InformeFiiCvm.fonteTrimestral(2026),
                        List.of("teste.csv"),
                        "cd".repeat(32),
                        COLETA));
        mvc.perform(get(FUNDO + "?dataReferencia=2026-09-30"))
                .andExpect(jsonPath("$.fontePosicoes.dataReferencia").value("2026-09-30"))
                .andExpect(jsonPath("$.cobertura.posicoesCriCra").value(2))
                .andExpect(jsonPath("$.eventos[0].posicoesTrimestrais", hasSize(1)))
                .andExpect(
                        jsonPath("$.eventos[0].posicoesTrimestrais[0].valorFii").value(60));

        String cancelado = "A divulgacao anterior foi cancelada pela securitizadora.";
        var correcao = pdf(3, cancelado);
        eventos.arquivar(correcao);
        eventos.revisar(primeira.eventoId(), 2, Acao.CANCELAMENTO, null, new Trecho(1, cancelado), correcao);
        mvc.perform(get("/api/v1/operacao/qualidade"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evidenciasLocais.eventos.eventosRegistrados")
                        .value(1))
                .andExpect(jsonPath("$.evidenciasLocais.eventos.eventosUltimaVersaoCancelada")
                        .value(1))
                .andExpect(jsonPath("$.evidenciasLocais.eventos.arquivosFonteVersionados")
                        .value(3));
        mvc.perform(get(ATIVO))
                .andExpect(jsonPath("$.eventos[0].evento.acao").value("CANCELAMENTO"))
                .andExpect(jsonPath("$.lacunas", hasItem("SEM_EVENTO_VIGENTE_VERIFICADO_NO_RECORTE")));
        mvc.perform(get(API + "/radar-credito/eventos/" + primeira.eventoId() + "/historico"))
                .andExpect(jsonPath("$[*].acao", contains("REGISTRO", "RETIFICACAO", "CANCELAMENTO")));
        assertThatThrownBy(() -> eventos.revisar(primeira.eventoId(), 3, Acao.RETIFICACAO, retificacao, trecho, doc))
                .hasMessageContaining("evento cancelado");
    }

    @Test
    void fonteDivergenteOcultaConteudoEExibeLacuna() throws Exception {
        carregarIdentidadeSintetica();
        String previsto = "O resgate desta classe esta previsto para outubro.";
        var doc = pdf(10, previsto);
        eventos.arquivar(doc);
        eventos.registrar(
                CRA,
                MES,
                new Declaracao(Categoria.RESGATE, BASE, Natureza.PREVISTO, Escopo.CLASSE, null),
                new Trecho(1, previsto),
                doc);
        eventos.arquivar(pdf(10, "O mesmo documento agora traz outros bytes."));
        mvc.perform(get("/api/v1/operacao/qualidade"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evidenciasLocais.eventos.estado").value("FONTE_CONTESTADA"))
                .andExpect(jsonPath("$.evidenciasLocais.eventos.eventosComPdfFonteDivergente")
                        .value(1))
                .andExpect(jsonPath("$.evidenciasLocais.eventos.documentosFonteComMultiplosHashes")
                        .value(1));
        banco.update(
                """
                insert into radar_fonte_observacao (tipo,competencia,sha_aceito,sha_observado,coletado_em,
                    fonte_url,estado,sha_recorte_aceito)
                select 'CRA', competencia, arquivo_sha256, repeat('f',64), now(), fonte_url,
                    'PENDENTE_LEITURA', sha_recorte from radar_cra_lote
                """);
        assertThat(VigenciaSecuritizacao.situacao(banco, Tipo.CRA, MES))
                .isEqualTo(VigenciaSecuritizacao.Situacao.FONTE_PENDENTE);
        mvc.perform(get("/api/v1/operacao/qualidade"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evidenciasLocais.eventos.eventosComFonteMensalBloqueada")
                        .value(1));
        // O caso de PDF divergente abaixo isola a causa documental.
        banco.update("delete from radar_fonte_observacao where tipo='CRA' and estado='PENDENTE_LEITURA'");
        mvc.perform(get(ATIVO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventos[0].evento.verificabilidade").value("FONTE_DIVERGENTE"))
                .andExpect(jsonPath("$.eventos[0].evento.evidencia.trecho").value(nullValue()))
                .andExpect(jsonPath("$.eventos[0].evento.declaracao").value(nullValue()))
                .andExpect(jsonPath("$.lacunas", hasItem("EVENTO_COM_FONTE_DIVERGENTE")));
        mvc.perform(get(ATIVO + "?de=2026-10-02&ate=2026-10-01")).andExpect(status().isBadRequest());
        mvc.perform(get(ATIVO + "?pagina=0")).andExpect(status().isBadRequest());
        mvc.perform(post(ATIVO)).andExpect(status().isMethodNotAllowed());
        mvc.perform(get(API + "/RURA11/radar-credito/eventos")).andExpect(status().isNotFound());
    }

    @Test
    void mesmoTrechoNaoGeraSegundoEventoDeCategoriaDiferente() throws Exception {
        carregarIdentidadeSintetica();
        String previsto = "Esta previsto o resgate desta classe para outubro.";
        var doc = pdf(20, previsto);
        var trecho = new Trecho(1, previsto);
        eventos.arquivar(doc);
        eventos.registrar(
                CRA, MES, new Declaracao(Categoria.RESGATE, BASE, Natureza.PREVISTO, Escopo.CLASSE, null), trecho, doc);
        assertThatThrownBy(() -> eventos.registrar(
                        CRA,
                        MES,
                        new Declaracao(Categoria.PAGAMENTO, BASE, Natureza.PREVISTO, Escopo.CLASSE, null),
                        trecho,
                        doc))
                .hasMessageContaining("Evidência já utilizada");
    }

    @Test
    void pdfOficialComResgatePrevistoNaoViraPagamento() throws Exception {
        String dir = System.getenv("FUNDO_FIXTURE_CVM_CRA_DIR");
        assumeTrue(dir != null, "Fontes oficiais opcionais");
        Path base = Path.of(dir);
        assumeTrue(Files.isRegularFile(base.resolve("1414602.pdf")), "Fato relevante oficial opcional");
        var lote = new InformeCriCvm()
                .ler(Tipo.CRA, Files.readAllBytes(base.resolve("inf_mensal_cra_2026.zip")), MES, COLETA);
        cri.gravar(lote);
        var arquivo = arquivo(1414602, Files.readAllBytes(base.resolve("1414602.pdf")));
        assertThat(arquivo.sha256()).isEqualTo("39057a6c9e5a7a79de410e5c575e24b3f10ca880eaa6f87de93de3969fc03148");
        var cliente = Mockito.mock(ClienteFundosNet.class);
        Mockito.when(cliente.baixar(1414602L)).thenReturn(arquivo);
        var comando = new OperarEventoCreditoFiiPapel(eventos, cliente);
        String trecho = "está previsto o resgate dos CRA dos investidores alocados na Opção C.";
        var args = new DefaultApplicationArguments(
                "--radar-evento.acao=registrar",
                "--radar-evento.documento-id=1414602",
                "--radar-evento.pagina=1",
                "--radar-evento.sha256=" + arquivo.sha256(),
                "--radar-evento.codigo=" + CRA,
                "--radar-evento.competencia-identidade=2026-09",
                "--radar-evento.categoria=RESGATE",
                "--radar-evento.data-evento=2026-12-16",
                "--radar-evento.natureza=PREVISTO",
                "--radar-evento.escopo=CLASSE",
                "--radar-evento.trecho=" + trecho);
        comando.run(args);
        comando.run(args);
        mvc.perform(get(ATIVO + "?de=2026-12-16&ate=2026-12-16&categoria=RESGATE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEventos").value(1))
                .andExpect(jsonPath("$.eventos[0].evento.declaracao.natureza").value("PREVISTO"))
                .andExpect(jsonPath("$.eventos[0].evento.ativo.certificado").value("BRAPCSCRA0T1"))
                .andExpect(jsonPath("$.eventos[0].evento.evidencia.pagina").value(1));
        assertThatThrownBy(() -> eventos.registrar(
                        CRA,
                        MES,
                        new Declaracao(
                                Categoria.PAGAMENTO,
                                LocalDate.parse("2026-12-16"),
                                Natureza.OCORRIDO,
                                Escopo.CLASSE,
                                null),
                        new Trecho(1, trecho),
                        arquivo))
                .hasMessageContaining("trecho de previsão");
    }

    private void carregarIdentidadeSintetica() throws Exception {
        cri.gravar(new InformeCriCvm().ler(Tipo.CRA, zipCra(), MES, COLETA));
    }

    private static InformeFiiCvm.AtivoFii posicao(int ordem, String serie, String valor) {
        return new InformeFiiCvm.AtivoFii(
                ordem,
                "CRI/CRA",
                "Posição sintética " + CRA,
                CNPJ,
                CNPJ,
                "10",
                serie,
                null,
                null,
                null,
                null,
                new BigDecimal(valor),
                ordem + 1);
    }

    private static ArquivoBaixado pdf(long id, String trecho) throws Exception {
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
            return arquivo(id, bytes.toByteArray());
        }
    }

    private static ArquivoBaixado arquivo(long id, byte[] bytes) {
        return new ArquivoBaixado(
                id,
                URI.create("https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=" + id),
                bytes,
                Formato.PDF,
                CsvCvm.sha256(bytes),
                COLETA);
    }
}
