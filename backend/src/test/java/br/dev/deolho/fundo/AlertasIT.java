package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.alerta.VerificadorDeAlertas;
import br.dev.deolho.fundo.carteira.relatorio.PdfDeTeste;
import br.dev.deolho.fundo.fundosnet.ServidorFalso;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Alertas de ponta a ponta: Fundos.NET falso servindo as respostas gravadas em {@code src/test/resources/alertas},
 * PostgreSQL real e a API. Cobre a deduplicação (reexecução não baixa nem alerta de novo), o limite de downloads, a
 * reapresentação e o código procurado pelo texto guardado, sem novo download.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class AlertasIT {
    private static final String CODIGO = "CRA099999ZZ";

    private static final Map<String, byte[]> ARQUIVOS = Map.of(
            "101", recurso("informe-mensal-cra.xml"),
            "102",
                    pdf(
                            "FATO RELEVANTE",
                            "A emissora comunica aos titulares do CRA099999ZZ que",
                            "o CRA099999ZZ segue."),
            "103", pdf("COMUNICADO AO MERCADO", "Sem menção ao título vigiado."),
            "106", "<!DOCTYPE html><html>manutenção</html>".getBytes(StandardCharsets.UTF_8),
            "107", pdf("FATO RELEVANTE (reapresentação)", "Titulares do CRA099999ZZ, versão corrigida."),
            "202", pdf("Relatório Gerencial", "Carteira: cra099999zz, devedora fictícia."),
            "108", recurso("pdf-que-derruba-o-pdfbox.pdf"),
            "109", new byte[0],
            "110", pdf("COMUNICADO", "O banco recusa este; o CRA099999ZZ não chega a ser procurado."),
            "111", pdf("FATO RELEVANTE", "Depois das falhas, o CRA099999ZZ é verificado."));

    /** A listagem do certificado muda no meio do teste (reapresentação); a do fundo é fixa. */
    private static final AtomicReference<String> LISTAGEM_CERTIFICADO = new AtomicReference<>();

    static final ServidorFalso FUNDOS_NET = new ServidorFalso(p -> {
        if (p.uri().getPath().endsWith("/pesquisarGerenciadorDocumentosDados")) {
            if ("77".equals(p.parametro("idFundo"))) return ServidorFalso.Resposta.ok(LISTAGEM_CERTIFICADO.get());
            if ("22222222000191".equals(p.parametro("cnpjFundo")))
                return ServidorFalso.Resposta.ok(recurso("listagem-fundo.json"));
            return ServidorFalso.Resposta.status(400);
        }
        var arquivo = ARQUIVOS.get(p.parametro("id"));
        return arquivo == null ? ServidorFalso.Resposta.status(404) : ServidorFalso.Resposta.ok(arquivo);
    });

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
        propriedades.add("fundosnet.base", () -> FUNDOS_NET.base().toString());
        propriedades.add("fundosnet.intervalo-minimo", () -> "0s");
        propriedades.add("fundosnet.espera-inicial", () -> "0s");
        propriedades.add("fundosnet.tentativas", () -> "1");
        propriedades.add("alertas.lista", () -> "classpath:alertas/lista-teste.json");
        propriedades.add("alertas.limite-downloads", () -> "4");
    }

    @AfterAll
    static void desligar() {
        FUNDOS_NET.close();
    }

    @Autowired
    VerificadorDeAlertas verificador;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    MockMvc mvc;

    @BeforeEach
    void limpar() {
        banco.execute("truncate alerta_verificacao, alerta_documento");
        FUNDOS_NET.pedidos.clear();
        LISTAGEM_CERTIFICADO.set(new String(recurso("listagem-certificado.json"), StandardCharsets.UTF_8));
    }

    @Test
    void reexecutarNaoBaixaNemAlertaDeNovo() throws Exception {
        var primeira = verificador.verificar();
        // 101, 102, 103 e 106 gastam os 4 downloads (106 devolve HTML e falha); 202, do fundo, fica para depois.
        // 104 é anterior ao "desde", 105 é versão inativa e 201 é CDA: nenhum dos três é baixado.
        assertThat(primeira).isEqualTo(new VerificadorDeAlertas.Resumo(2, 8, 5, 3, 0, 1, 0, 1, 3, 2, 0, 2));

        var segunda = verificador.verificar();
        // 106 é tentado de novo (não foi guardado) e 202 entra agora
        assertThat(segunda).isEqualTo(new VerificadorDeAlertas.Resumo(2, 8, 2, 1, 0, 0, 0, 1, 1, 1, 0, 2));
        var contagem = contagens();

        var terceira = verificador.verificar();
        assertThat(terceira).isEqualTo(new VerificadorDeAlertas.Resumo(2, 8, 1, 0, 0, 0, 0, 1, 0, 0, 0, 2));
        assertThat(contagens())
                .isEqualTo(contagem)
                .containsEntry("alerta_documento", 4L)
                .containsEntry("alerta_verificacao", 4L)
                .containsEntry("alertas", 3L);

        for (var id : List.of("101", "102", "103", "202"))
            assertThat(downloads(id)).as(id).isEqualTo(1);
        assertThat(downloads("106")).isEqualTo(3);
        for (var id : List.of("104", "105", "201"))
            assertThat(downloads(id)).as(id).isZero();

        var alerta102 = banco.queryForMap(
                "select ocorrencias, trecho from alerta_verificacao where documento_id=102 and codigo=?", CODIGO);
        assertThat(alerta102.get("ocorrencias")).isEqualTo(2);
        assertThat((String) alerta102.get("trecho"))
                .isEqualTo("FATO RELEVANTE A emissora comunica aos titulares do CRA099999ZZ que o CRA099999ZZ segue.");
        assertThat(banco.queryForObject("select trecho from alerta_verificacao where documento_id=101", String.class))
                .contains("<CodigoNegociacaoMercadoSec>CRA099999ZZ</CodigoNegociacaoMercadoSec>");
        // o documento verificado sem ocorrência fica registrado (é o que impede baixar de novo), sem trecho
        assertThat(banco.queryForMap("select ocorrencias, trecho from alerta_verificacao where documento_id=103"))
                .containsEntry("ocorrencias", 0)
                .containsEntry("trecho", null);
        assertThat(banco.queryForMap("select origem, cnpj from alerta_documento where documento_id=202"))
                .containsEntry("origem", "fundo:22222222000191")
                .containsEntry("cnpj", "22222222000191");
        assertThat(banco.queryForObject("select origem from alerta_documento where documento_id=101", String.class))
                .isEqualTo("certificado:77");
    }

    @Test
    void documentoQueFalhaNaLeituraOuNaGravacaoContaComoFalhaEOsSeguintesSaoVerificados() throws Exception {
        LISTAGEM_CERTIFICADO.set(new String(recurso("listagem-certificado-com-falhas.json"), StandardCharsets.UTF_8));
        // 110: uma restrição só para ele simula a gravação que o banco recusa (DataIntegrityViolationException)
        banco.execute("alter table alerta_documento add constraint teste_recusa check (documento_id <> 110)");
        try {
            var r = verificador.verificar();
            // 108 derruba o PDFBox (RuntimeException), 109 vem vazio, 110 o banco recusa: três falhas contadas, e o
            // 111,
            // depois deles na fila, é baixado e verificado. O 202 do fundo fica para depois (limite de 4 downloads).
            assertThat(r).isEqualTo(new VerificadorDeAlertas.Resumo(2, 6, 5, 1, 0, 1, 0, 3, 1, 1, 0, 2));
            // o 108 chegou e não pôde ser lido: fica registrado sem texto, com o motivo, e sem verificação
            assertThat(banco.queryForList(
                            "select documento_id from alerta_documento order by documento_id", Long.class))
                    .containsExactly(108L, 111L);
            assertThat(banco.queryForMap("select texto, falha_na_leitura from alerta_documento where documento_id=108"))
                    .containsEntry("texto", null)
                    .hasEntrySatisfying("falha_na_leitura", f -> assertThat((String) f)
                            .startsWith("java.lang.IndexOutOfBoundsException"));
            assertThat(banco.queryForObject(
                            "select count(*) from alerta_verificacao where documento_id=108", Long.class))
                    .isZero();
            for (var id : List.of("108", "109", "110", "111"))
                assertThat(downloads(id)).as(id).isEqualTo(1);
        } finally {
            banco.execute("alter table alerta_documento drop constraint teste_recusa");
        }
        // na execução seguinte o 108 não é baixado de novo (ler o mesmo arquivo dá o mesmo erro); 109 e 110 são
        // tentados de novo (nada foi gravado deles) e o 202 entra
        FUNDOS_NET.pedidos.clear();
        var segunda = verificador.verificar();
        assertThat(segunda.ilegiveis()).isEqualTo(1);
        assertThat(segunda.falhas()).isEqualTo(1);
        assertThat(segunda.baixados()).isEqualTo(2);
        assertThat(downloads("108")).isZero();
        assertThat(downloads("109")).isEqualTo(1);
        // e continua sem cobertura: nenhuma verificação "não citado" foi inventada para ele
        assertThat(banco.queryForObject("select count(*) from alerta_verificacao where documento_id=108", Long.class))
                .isZero();
    }

    @Test
    void documentoQueFalhaNaVerificacaoContaSoComoFalhaEOLogTrazAPilha(CapturedOutput saida) throws Exception {
        // 102 é baixado e guardado, mas o banco recusa a verificação dele (só ele): o documento não foi tratado
        banco.execute("alter table alerta_verificacao add constraint teste_recusa check (documento_id <> 102)");
        try {
            var primeira = verificador.verificar();
            // baixados: 101 e 103; falhas: 106 (HTML) e 102
            assertThat(primeira.baixados()).isEqualTo(2);
            assertThat(primeira.falhas()).isEqualTo(2);
            var segunda = verificador.verificar();
            // 102 sai do texto guardado e falha de novo: não conta como lido do cache
            assertThat(segunda.doCache()).isZero();
            assertThat(segunda.falhas()).isEqualTo(2);
        } finally {
            banco.execute("alter table alerta_verificacao drop constraint teste_recusa");
        }
        // a entrada do erro (até a próxima linha de log) traz a exceção e a pilha
        var log = saida.getOut();
        int i = log.indexOf("documento 102 (Fato Relevante, certificado:77) não verificado");
        assertThat(i).isNotNegative();
        var entrada = log.substring(i).split("\\R(?=\\d{4}-\\d{2}-\\d{2}T)", 2)[0];
        assertThat(entrada)
                .contains("DataIntegrityViolationException")
                .containsPattern("\\R\\s+at org\\.springframework\\.jdbc\\.");
    }

    @Test
    void reapresentacaoEhDocumentoNovoEAAnteriorFicaComOStatusAtualizado() throws Exception {
        verificador.verificar();
        verificador.verificar();
        FUNDOS_NET.pedidos.clear();
        LISTAGEM_CERTIFICADO.set(
                new String(recurso("listagem-certificado-reapresentado.json"), StandardCharsets.UTF_8));

        var r = verificador.verificar();

        // só a versão 2 (107) é baixada; a 102 vira IC sem novo download e o alerta dela continua
        assertThat(r).isEqualTo(new VerificadorDeAlertas.Resumo(2, 9, 2, 1, 0, 0, 0, 1, 1, 1, 1, 2));
        assertThat(downloads("107")).isEqualTo(1);
        assertThat(downloads("102")).isZero();
        assertThat(banco.queryForMap("select status, versao from alerta_documento where documento_id=102"))
                .containsEntry("status", "IC")
                .containsEntry("versao", 1);
        assertThat(banco.queryForObject("select versao from alerta_documento where documento_id=107", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void codigoAindaNaoVerificadoNumDocumentoGuardadoUsaOTextoSemBaixarDeNovo() throws Exception {
        verificador.verificar();
        verificador.verificar();
        // simula um código que entrou na lista depois que o documento 103 foi verificado
        banco.update("delete from alerta_verificacao where documento_id=103");
        FUNDOS_NET.pedidos.clear();

        var r = verificador.verificar();

        assertThat(r.doCache()).isEqualTo(1);
        assertThat(r.baixados()).isZero();
        assertThat(r.verificacoes()).isEqualTo(1);
        assertThat(downloads("103")).isZero();
    }

    @Test
    void apiListaOsAlertasDoMaisRecenteAoMaisAntigoSemInterpretar() throws Exception {
        mvc.perform(get("/api/alertas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acompanhados[0].codigo").value(CODIGO))
                .andExpect(jsonPath("$.acompanhados[0].documentosVerificados").value(0))
                .andExpect(jsonPath("$.alertas", hasSize(0)));

        verificador.verificar();
        verificador.verificar();

        mvc.perform(get("/api/alertas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.criterio", containsString("inadimplência documentada")))
                .andExpect(jsonPath("$.acompanhados[0].criterios", contains("VENCIDO_SEM_LIQUIDACAO_CONFIRMADA")))
                .andExpect(jsonPath("$.acompanhados[0].origens", contains("Certificado de teste", "Fundo de teste")))
                .andExpect(jsonPath("$.acompanhados[0].documentosVerificados").value(4))
                .andExpect(jsonPath("$.alertas[*].documentoId", contains(202, 101, 102)))
                .andExpect(jsonPath("$.alertas[0].codigo").value(CODIGO))
                .andExpect(jsonPath("$.alertas[0].categoria").value("Relatórios"))
                .andExpect(jsonPath("$.alertas[0].tipo").value("Relatório Gerencial"))
                .andExpect(jsonPath("$.alertas[0].status").value("AC"))
                .andExpect(jsonPath("$.alertas[0].versao").value(1))
                .andExpect(jsonPath("$.alertas[0].cnpj").value("22222222000191"))
                .andExpect(
                        jsonPath("$.alertas[0].fonte").value(FUNDOS_NET.base() + "/publico/downloadDocumento?id=202"))
                .andExpect(jsonPath("$.alertas[0].trecho", containsString("cra099999zz")))
                .andExpect(jsonPath("$.alertas[0].texto").doesNotExist())
                .andExpect(jsonPath("$.alertas[2].ocorrencias").value(2));

        mvc.perform(get("/api/alertas").param("codigo", CODIGO).param("limite", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alertas[*].documentoId", contains(202)));
        mvc.perform(get("/api/alertas").param("codigo", "CRA000000AA")).andExpect(status().isNotFound());
        mvc.perform(get("/api/alertas").param("limite", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/alertas").param("limite", "201")).andExpect(status().isBadRequest());
    }

    private long downloads(String id) {
        return FUNDOS_NET.pedidos.stream()
                .filter(p -> p.uri().getPath().endsWith("/downloadDocumento") && id.equals(p.parametro("id")))
                .count();
    }

    private Map<String, Long> contagens() {
        return Map.of(
                "alerta_documento", contar("select count(*) from alerta_documento"),
                "alerta_verificacao", contar("select count(*) from alerta_verificacao"),
                "alertas", contar("select count(*) from alerta_verificacao where ocorrencias > 0"));
    }

    private long contar(String sql) {
        return Objects.requireNonNull(banco.queryForObject(sql, Long.class));
    }

    private static byte[] pdf(String... linhas) {
        var pdf = new PdfDeTeste();
        for (int i = 0; i < linhas.length; i++) pdf.em(50, 100 + 20 * i, 10, linhas[i]);
        return pdf.bytes();
    }

    private static byte[] recurso(String nome) {
        try (var entrada = AlertasIT.class.getResourceAsStream("/alertas/" + nome)) {
            return Objects.requireNonNull(entrada, nome).readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
