package br.dev.deolho.fundo.fundosnet;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Coleta e importação de ponta a ponta: Fundos.NET falso (servidor HTTP do JDK), PostgreSQL real
 * (Testcontainers) e a amostra sintética da CDA. Nenhum documento oficial entra no repositório.
 */
@SpringBootTest
@Testcontainers
class ImportacaoCarteiraIT {
    private static final String FUNDO = "11111111000191";
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");
    private static final byte[] CDA = amostra();
    /** A mesma CDA declarando outro fundo: lida sem erro, mas reprovada na verificação de CNPJ. */
    private static final byte[] CDA_DE_OUTRO_FUNDO = new String(CDA, WINDOWS_1252)
            .replace("<CNPJ_FDO>11111111000191</CNPJ_FDO>", "<CNPJ_FDO>99999999000191</CNPJ_FDO>")
            .getBytes(WINDOWS_1252);
    /** XML que não é CDA: a leitura recusa. */
    private static final byte[] XML_ESTRANHO =
            "<?xml version=\"1.0\"?><OUTRO_DOC/>".getBytes(StandardCharsets.US_ASCII);

    private static final byte[] PDF = "%PDF-1.7 relatório de teste".getBytes(StandardCharsets.UTF_8);
    private static final Map<String, byte[]> ARQUIVOS = Map.of(
            "10",
            CDA,
            "11",
            CDA_DE_OUTRO_FUNDO,
            "12",
            PDF,
            "15",
            XML_ESTRANHO,
            "16",
            "<!DOCTYPE html><html>manutenção</html>".getBytes(StandardCharsets.UTF_8));
    private static final List<String> LISTAGEM = List.of(
            ClienteFundosNetTest.item(16, "Relatórios", "Relatório Gerencial", "31/10/2026", "13/11/2026 19:14"),
            ClienteFundosNetTest.item(
                    15, "Informes Periódicos", "Composição da Carteira (CDA)", "09/2026", "20/10/2026 10:00"),
            ClienteFundosNetTest.item(
                    14, "Informes Periódicos", "Informe Mensal Estruturado ", "01/09/2026", "15/10/2026 10:00"),
            ClienteFundosNetTest.item(13, "Fato Relevante", "", "15/10/2026", "15/10/2026 09:00"),
            ClienteFundosNetTest.item(12, "Relatórios", "Relatório Gerencial", "30/09/2026", "14/10/2026 19:14"),
            ClienteFundosNetTest.item(
                    11, "Informes Periódicos", "Composição da Carteira (CDA)", "09/2026", "14/10/2026 13:00"),
            ClienteFundosNetTest.item(
                    10, "Informes Periódicos", "Composição da Carteira (CDA) ", "09/2026", "14/10/2026 12:37"));

    static final ServidorFalso FUNDOS_NET = new ServidorFalso(p -> {
        if (p.uri().getPath().endsWith("/pesquisarGerenciadorDocumentosDados"))
            return ClienteFundosNetTest.listagem(LISTAGEM).apply(p);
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
    }

    @AfterAll
    static void desligar() {
        FUNDOS_NET.close();
    }

    @Autowired
    ColetorFundosNet coletor;

    @Autowired
    ArquivosFundosNet arquivos;

    @Autowired
    JdbcTemplate banco;

    @BeforeEach
    void limpar() {
        banco.execute("truncate rastreabilidade_trimestral, linha_relatorio, relatorio_gerencial, documento_fundosnet, "
                + "documento_fundosnet_divergente, "
                + "verificacao_documento, "
                + "carteira_cda, posicao_cda, demonstracao_financeira cascade");
        FUNDOS_NET.pedidos.clear();
    }

    @Test
    void importarDuasVezesNaoBaixaNemGravaEmDobro() throws Exception {
        var primeira = coletor.importar(FUNDO);
        assertThat(primeira).isEqualTo(new ColetorFundosNet.Resumo(7, 5, 4, 0, 0, 1, 1, 2, 0, 1));
        var contagem = contagens();

        var segunda = coletor.importar(FUNDO);
        // O que já está guardado não é baixado; a CDA aceita não é relida; as recusadas são conferidas de novo
        assertThat(segunda).isEqualTo(new ColetorFundosNet.Resumo(7, 5, 0, 4, 0, 1, 0, 2, 1, 1));
        assertThat(contagens()).isEqualTo(contagem);
        assertThat(contagem)
                .containsEntry("documento_fundosnet", 4L)
                .containsEntry("carteira_cda", 1L)
                .containsEntry("posicao_cda", 7L)
                .containsEntry("documento_fundosnet_divergente", 0L);

        // Cada id baixado uma vez só; o relatório que veio como página HTML é tentado de novo, porque não foi guardado
        for (var id : List.of("10", "11", "12", "15"))
            assertThat(FUNDOS_NET.pedidos.stream().filter(p -> id.equals(p.parametro("id"))))
                    .as(id)
                    .hasSize(1);
        assertThat(FUNDOS_NET.pedidos.stream().filter(p -> "16".equals(p.parametro("id"))))
                .hasSize(2);
        assertThat(FUNDOS_NET.pedidos.stream()
                        .filter(p -> "13".equals(p.parametro("id")) || "14".equals(p.parametro("id"))))
                .isEmpty();
    }

    @Test
    void guardaOArquivoCruComOsMetadadosDaListagem() throws Exception {
        coletor.importar(FUNDO);
        var cda = banco.queryForMap("select * from documento_fundosnet where id=10");
        assertThat(cda.get("tipo")).isEqualTo("Composição da Carteira (CDA)");
        assertThat(cda.get("data_referencia_texto")).isEqualTo("09/2026");
        assertThat(cda.get("competencia").toString()).isEqualTo("2026-09-01");
        assertThat(cda.get("formato")).isEqualTo("XML");
        assertThat((byte[]) cda.get("arquivo")).isEqualTo(CDA);
        assertThat(cda.get("arquivo_sha256")).isEqualTo(sha256(CDA));
        assertThat(cda.get("fonte_url").toString()).endsWith("/fnet/publico/downloadDocumento?id=10");
        assertThat(banco.queryForObject(
                        "select data_entrega from documento_fundosnet where id=10", OffsetDateTime.class))
                .isEqualTo(OffsetDateTime.parse("2026-10-14T12:37-03:00"));
        assertThat(banco.queryForObject("select formato from documento_fundosnet where id=12", String.class))
                .isEqualTo("PDF");
        assertThat(banco.queryForObject("select count(*) from documento_fundosnet where id=16", Long.class))
                .isZero();
    }

    @Test
    void cdaAceitaGravaPosicoesNaOrdemDoDocumentoComProveniencia() throws Exception {
        coletor.importar(FUNDO);
        var carteira = banco.queryForMap("select * from carteira_cda where documento_id=10");
        assertThat(carteira.get("competencia").toString()).isEqualTo("2026-09-01");
        assertThat((java.math.BigDecimal) carteira.get("patrimonio_liquido")).isEqualByComparingTo("1000.00");

        assertThat(banco.queryForList(
                        "select caminho_xml from posicao_cda where documento_id=10 order by ordem", String.class))
                .containsExactly(
                        "LISTA_ATIV/TIT_PUB[1]",
                        "LISTA_ATIV/COTAS[1]",
                        "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]",
                        "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]",
                        "LISTA_ATIV/DEMAIS_N_CODIF[1]",
                        "LISTA_ATIV/DEMAIS_N_CODIF[2]",
                        "LISTA_ATIV/DEMAIS_N_CODIF[3]");
        var cra = banco.queryForMap("select * from posicao_cda where documento_id=10 and ordem=3");
        assertThat(cra.get("emissor_cnpj")).isEqualTo("33333333000191");
        assertThat(cra.get("emissor_nome")).isEqualTo("SECURITIZADORA ALFA S.A.");
        assertThat(cra.get("remuneracao")).isEqualTo("POS_FIXADA");
        assertThat(cra.get("indexador")).isEqualTo("DI1");
        assertThat((java.math.BigDecimal) cra.get("spread")).isEqualByComparingTo("4.75");
        assertThat((java.math.BigDecimal) cra.get("valor")).isEqualByComparingTo("450.00");
        assertThat(banco.queryForObject(
                        "select cnpj_fundo_investido from posicao_cda where documento_id=10 and ordem=2", String.class))
                .isEqualTo("22222222000191");
        assertThat(banco.queryForList(
                        "select natureza from posicao_cda where documento_id=10 and ordem>=5 order by ordem",
                        String.class))
                .containsExactly("ATIVO", "DERIVATIVO", "PASSIVO");

        assertThat(banco.queryForList(
                        """
                select regra from verificacao_documento where documento_id=10 and aprovada order by regra
                """,
                        String.class))
                .containsExactly(
                        "cnpj-do-fundo",
                        "competencia-da-listagem",
                        "ha-posicoes",
                        "leitura-cda",
                        "patrimonio-positivo",
                        "saldo-contra-pl",
                        "sem-posicao-confidencial");
    }

    @Test
    void documentoRecusadoNaoGravaPosicaoMasGuardaOMotivo() throws Exception {
        var resumo = coletor.importar(FUNDO);
        assertThat(resumo.recusados()).isEqualTo(2);
        assertThat(resumo.comFalhas()).isTrue();

        for (long id : List.of(11L, 15L)) {
            assertThat(banco.queryForObject("select count(*) from carteira_cda where documento_id=?", Long.class, id))
                    .isZero();
            assertThat(banco.queryForObject("select count(*) from posicao_cda where documento_id=?", Long.class, id))
                    .isZero();
            // O arquivo cru fica guardado: um leitor corrigido pode reprocessá-lo sem novo download
            assertThat(banco.queryForObject("select count(*) from documento_fundosnet where id=?", Long.class, id))
                    .isOne();
        }
        assertThat(
                        banco.queryForMap(
                                """
                select aprovada, gravidade, detalhe from verificacao_documento
                where documento_id=11 and regra='cnpj-do-fundo'
                """))
                .containsEntry("aprovada", false)
                .containsEntry("gravidade", "BLOQUEANTE");
        assertThat(banco.queryForMap("select aprovada, detalhe from verificacao_documento where documento_id=15")
                        .get("detalhe")
                        .toString())
                .contains("raiz não é DOC_ARQ");
    }

    @Test
    void conteudoDiferenteParaOMesmoIdEhRegistradoSemSobrescrever() throws Exception {
        coletor.importar(FUNDO);
        var listado = new DocumentoListado(
                12,
                "Relatórios",
                "Relatório Gerencial",
                "30/09/2026",
                YearMonth.of(2026, 9),
                OffsetDateTime.parse("2026-10-14T19:14-03:00"),
                1,
                "AC",
                "FUNDO DE TESTE");
        var outro = "%PDF-1.7 relatório alterado".getBytes(StandardCharsets.UTF_8);
        var fonte = URI.create("http://exemplo.invalid/fnet/publico/downloadDocumento?id=12");

        assertThat(arquivos.guardar(
                        FUNDO, listado, new ArquivoBaixado(12, fonte, PDF, Formato.PDF, sha256(PDF), Instant.EPOCH)))
                .isEqualTo(ArquivosFundosNet.Guarda.IDENTICO);
        for (int vez = 0; vez < 2; vez++)
            assertThat(arquivos.guardar(
                            FUNDO,
                            listado,
                            new ArquivoBaixado(12, fonte, outro, Formato.PDF, sha256(outro), Instant.EPOCH)))
                    .isEqualTo(ArquivosFundosNet.Guarda.DIVERGENTE);

        assertThat(banco.queryForObject("select arquivo_sha256 from documento_fundosnet where id=12", String.class))
                .isEqualTo(sha256(PDF));
        assertThat(banco.queryForObject("select arquivo from documento_fundosnet where id=12", byte[].class))
                .isEqualTo(PDF);
        assertThat(banco.queryForList(
                        "select arquivo_sha256 from documento_fundosnet_divergente where documento_id=12",
                        String.class))
                .containsExactly(sha256(outro));
    }

    private Map<String, Long> contagens() {
        return Map.of(
                "documento_fundosnet", contar("documento_fundosnet"),
                "documento_fundosnet_divergente", contar("documento_fundosnet_divergente"),
                "verificacao_documento", contar("verificacao_documento"),
                "carteira_cda", contar("carteira_cda"),
                "posicao_cda", contar("posicao_cda"));
    }

    private long contar(String tabela) {
        return Objects.requireNonNull(banco.queryForObject("select count(*) from " + tabela, Long.class));
    }

    private static byte[] amostra() {
        try (var in = ImportacaoCarteiraIT.class.getResourceAsStream("/cda/amostra.xml")) {
            return Objects.requireNonNull(in).readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String sha256(byte[] conteudo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
