package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.carteira.demonstracao.DfDeTeste;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Importação da DF a partir do diretório da coleta e a API de crédito por código, com uma DF de teste
 * ({@link DfDeTeste}). Roda no CI: não depende dos documentos oficiais.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CreditoApiIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final String CABECALHO =
            "id\tcnpj\ttipo\tdata_referencia\tcompetencia\tversao\tstatus\tdata_entrega\tsha256\tbytes\tcoletado_em\tarquivo";

    @Autowired
    MockMvc http;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    DataSource fonte;

    @Autowired
    DemonstracoesFinanceirasImportadas dfs;

    @TempDir
    Path coleta;

    private void escrever(Path raiz, long id, byte[] pdf, String sha) throws Exception {
        var arquivo = "42479593000160/" + id + ".pdf";
        Files.createDirectories(raiz.resolve("42479593000160"));
        Files.write(raiz.resolve(arquivo), pdf);
        var manifesto = raiz.resolve("manifesto.tsv");
        if (!Files.exists(manifesto)) Files.writeString(manifesto, CABECALHO + "\n");
        Files.writeString(
                manifesto,
                String.join(
                                "\t",
                                Long.toString(id),
                                InformeCvm.CNPJ,
                                DemonstracoesFinanceirasImportadas.TIPO,
                                "30/06/2026",
                                "2026-06",
                                "1",
                                "AC",
                                "2026-09-26T21:30-03:00",
                                sha == null ? DemonstracoesFinanceirasImportadas.sha256(pdf) : sha,
                                Integer.toString(pdf.length),
                                "2026-12-07T22:09:35Z",
                                arquivo)
                        + "\n",
                java.nio.file.StandardOpenOption.APPEND);
    }

    /** Linhas gravadas da DF 1329258: os outros testes desta classe importam DFs próprias no mesmo banco. */
    private List<Long> contar() {
        return List.of(
                banco.queryForObject("select count(*) from df_titulo where documento_id=1329258", Long.class),
                banco.queryForObject("select count(*) from df_titulo_valor where documento_id=1329258", Long.class),
                banco.queryForObject("select count(*) from df_provisao where documento_id=1329258", Long.class),
                banco.queryForObject(
                        "select count(*) from df_provisao_subitem where documento_id=1329258", Long.class));
    }

    /**
     * Tira do banco uma DF importada por um teste, com o documento: a DF vigente de uma data-base é a de maior id, e uma
     * DF de teste que ficasse mudaria o que os outros testes leem da API.
     */
    private void esquecer(long id) {
        for (var tabela : List.of(
                "df_provisao_subitem",
                "df_provisao",
                "df_titulo_valor",
                "df_titulo",
                "demonstracao_financeira",
                "verificacao_documento")) banco.update("delete from " + tabela + " where documento_id=?", id);
        banco.update("delete from documento_fundosnet where id=?", id);
    }

    @Test
    void importaUmaVezEServePorCodigo() throws Exception {
        escrever(coleta, 1329258L, new DfDeTeste().bytes(), null);
        // um documento de outro tipo no mesmo manifesto não é tocado
        Files.writeString(
                coleta.resolve("manifesto.tsv"),
                "1\t" + InformeCvm.CNPJ + "\tRelatório Gerencial\t10/2026\t2026-10\t1\tAC\t2026-11-10T10:00-03:00\t"
                        + "0".repeat(64) + "\t1\t2026-12-07T22:09:35Z\t42479593000160/1.pdf\n",
                java.nio.file.StandardOpenOption.APPEND);
        var guardas = dfs.guardarDoDiretorio(coleta, InformeCvm.CNPJ);
        assertThat(guardas)
                .containsExactly(new DemonstracoesFinanceirasImportadas.Guarda(
                        1329258L, "30/06/2026", ArquivosFundosNet.Guarda.NOVO));
        assertThat(banco.queryForObject("select categoria from documento_fundosnet where id=1329258", String.class))
                .isEqualTo("Não informada na coleta");
        var agora = Instant.parse("2026-12-07T15:00:00Z");
        var p = dfs.processar(1329258L, agora);
        assertThat(p.situacao()).isEqualTo(DemonstracoesFinanceirasImportadas.Situacao.NOVO);
        assertThat(p.titulos()).isEqualTo(4);
        assertThat(p.provisoes()).isEqualTo(2);
        assertThat(p.detalhe()).isEqualTo("todas as verificações aprovadas");
        var contagem = contar();
        assertThat(contagem).containsExactly(4L, 8L, 2L, 2L);

        // reimportar: mesmo arquivo, mesma leitura, nada gravado em dobro
        assertThat(dfs.guardarDoDiretorio(coleta, InformeCvm.CNPJ))
                .extracting(DemonstracoesFinanceirasImportadas.Guarda::situacao)
                .containsExactly(ArquivosFundosNet.Guarda.IDENTICO);
        assertThat(dfs.processar(1329258L, agora.plusSeconds(60)).situacao())
                .isEqualTo(DemonstracoesFinanceirasImportadas.Situacao.IGUAL);
        assertThat(contar()).isEqualTo(contagem);
        // leitura diferente da gravada (extrator corrigido): substitui, não acumula
        banco.update("update demonstracao_financeira set extracao_sha256=? where documento_id=1329258", "0".repeat(64));
        assertThat(dfs.processar(1329258L, agora.plusSeconds(120)).situacao())
                .isEqualTo(DemonstracoesFinanceirasImportadas.Situacao.ATUALIZADO);
        assertThat(contar()).isEqualTo(contagem);
        assertThat(banco.queryForObject(
                        "select count(*) from verificacao_documento where documento_id=1329258 and not aprovada",
                        Long.class))
                .isZero();

        http.perform(get("/api/credito"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titulos.length()").value(4))
                .andExpect(jsonPath("$.demonstracoes[0].dataBase").value("2026-06-30"))
                .andExpect(jsonPath("$.demonstracoes[0].documento.documentoId").value(1329258))
                .andExpect(jsonPath("$.titulos[0].codigo").value("CRA0190020E"))
                .andExpect(jsonPath("$.titulos[0].valorMil").doesNotExist())
                .andExpect(jsonPath("$.titulos[0].valorImpresso").value("-"))
                .andExpect(jsonPath("$.titulos[1].codigo").value("CRA022007KK"))
                .andExpect(jsonPath("$.titulos[1].citadoEmProvisao").value(true))
                .andExpect(jsonPath("$.titulos[2].codigo").value("CRA022008HL"))
                .andExpect(jsonPath("$.titulos[2].citadoEmProvisao").value(false));

        http.perform(get("/api/credito/cra022007kk"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("CRA022007KK"))
                .andExpect(jsonPath("$.tipo").value("CRA"))
                .andExpect(jsonPath("$.demonstracoes.length()").value(1))
                .andExpect(jsonPath("$.demonstracoes[0].vinculo").value("CONFIRMADO_POR_CODIGO"))
                .andExpect(jsonPath("$.demonstracoes[0].numero").value(3))
                .andExpect(jsonPath("$.demonstracoes[0].secao").value("5(d)"))
                .andExpect(jsonPath("$.demonstracoes[0].devedor").value("Copagri Comercial Paranaesnse Agrícola"))
                .andExpect(jsonPath("$.demonstracoes[0].vencimento").value("2026-11-18"))
                .andExpect(jsonPath("$.demonstracoes[0].valores[0].exercicio").value("2026-06-30"))
                .andExpect(jsonPath("$.demonstracoes[0].valores[0].valorMil").value(12305))
                .andExpect(jsonPath("$.demonstracoes[0].valores[0].valor").value(12305000))
                .andExpect(jsonPath("$.demonstracoes[0].valores[1].exercicio").value("2025-06-30"))
                .andExpect(jsonPath("$.demonstracoes[0].origem.pagina").value(1))
                .andExpect(jsonPath("$.demonstracoes[0].nota.garantias[0]").value("Cessão Fiduciária"))
                .andExpect(jsonPath("$.demonstracoes[0].nota.origem.pagina").value(2))
                .andExpect(jsonPath("$.demonstracoes[0].nota.taxaAquisicao").value("CDI + 5,50%"))
                .andExpect(jsonPath("$.provisoes.length()").value(1))
                .andExpect(jsonPath("$.provisoes[0].item").value("b"))
                .andExpect(jsonPath("$.provisoes[0].totalMil").value(48160))
                .andExpect(jsonPath("$.provisoes[0].codigosCitados.length()").value(2))
                .andExpect(jsonPath("$.provisoes[0].subitem.rotulo").value("b.2"))
                .andExpect(jsonPath("$.provisoes[0].subitem.percentual").doesNotExist())
                .andExpect(jsonPath("$.cda.length()").value(0))
                .andExpect(jsonPath("$.relatorio.length()").value(0));
        http.perform(get("/api/credito/CRA024002S4"))
                .andExpect(jsonPath("$.provisoes[0].subitem.percentual").value(20))
                .andExpect(jsonPath("$.provisoes[0].subitem.percentualImpresso").value("provisão de 20%"));
        http.perform(get("/api/credito/CRA02300GTM")).andExpect(status().isNotFound());
        http.perform(get("/api/credito/CRA-22")).andExpect(status().isBadRequest());
        http.perform(get("/api/credito/CRA0000000X")).andExpect(status().isNotFound());
    }

    @Test
    void tituloSemNotaVemComNotaNulaENaoComUmaNotaVazia(@TempDir Path outra) throws Exception {
        // id maior que o da DF do outro teste: esta é a vigente na data-base enquanto o teste roda
        long id = 1_400_000L;
        try {
            escrever(outra, id, new DfDeTeste().semNota(3).bytes(), null);
            dfs.guardarDoDiretorio(outra, InformeCvm.CNPJ);
            var p = dfs.processar(id, Instant.parse("2026-12-07T15:00:00Z"));
            assertThat(p.situacao()).isEqualTo(DemonstracoesFinanceirasImportadas.Situacao.NOVO);
            assertThat(p.detalhe()).isEqualTo("divergências informativas [nota-de-cada-titulo]");
            // a ausência é dita explicitamente: nota nula, não um objeto com número, página e texto nulos
            http.perform(get("/api/credito/CRA022007KK"))
                    .andExpect(status().isOk())
                    .andExpect(
                            jsonPath("$.demonstracoes[0].documento.documentoId").value(id))
                    .andExpect(jsonPath("$.demonstracoes[0].numero").value(3))
                    .andExpect(jsonPath("$.demonstracoes[0].nota").value(nullValue()));
            // o título com nota continua com ela
            http.perform(get("/api/credito/CRA024002S4"))
                    .andExpect(jsonPath("$.demonstracoes[0].nota.numero").value(1))
                    .andExpect(jsonPath("$.demonstracoes[0].nota.origem.pagina").value(2));
        } finally {
            esquecer(id);
        }
    }

    @Test
    void erroDoBancoNumaDfViraRecusaGravadaEAImportacaoSegueComAProxima(@TempDir Path outra) throws Exception {
        long falha = 1_400_001L, seguinte = 1_400_002L;
        // uma restrição que o extrator não confere, só nesta DF: simula a gravação que o banco recusa
        banco.execute("alter table df_titulo add constraint teste_recusa check (documento_id <> " + falha + ")");
        try {
            escrever(outra, falha, new DfDeTeste().bytes(), null);
            escrever(outra, seguinte, new DfDeTeste().semNota(4).bytes(), null);
            assertThatThrownBy(() -> new ImportarDemonstracaoFinanceira(dfs, outra.toString()).run(null))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(falha + " (gravacao-no-banco (o banco recusou a gravação: ")
                    .hasMessageContaining("teste_recusa");
            // a DF que falhou fica recusada com o motivo, sem linhas pela metade
            assertThat(banco.queryForMap(
                            "select gravidade, aprovada from verificacao_documento where documento_id=? and regra=?",
                            falha,
                            "gravacao-no-banco"))
                    .containsEntry("gravidade", "BLOQUEANTE")
                    .containsEntry("aprovada", false);
            assertThat(banco.queryForObject("select count(*) from df_titulo where documento_id=?", Long.class, falha))
                    .isZero();
            // e a seguinte foi importada
            assertThat(banco.queryForObject(
                            "select count(*) from df_titulo where documento_id=?", Long.class, seguinte))
                    .isEqualTo(4);
        } finally {
            banco.execute("alter table df_titulo drop constraint teste_recusa");
            esquecer(falha);
            esquecer(seguinte);
        }
    }

    @Test
    void erroTransitorioDoBancoNaoApagaADfJaImportada(@TempDir Path outra) throws Exception {
        long id = 1_400_003L;
        var pool = fonte.unwrap(HikariDataSource.class).getHikariPoolMXBean();
        var base = POSTGRES.getDatabaseName();
        try {
            escrever(outra, id, new DfDeTeste().bytes(), null);
            dfs.guardarDoDiretorio(outra, InformeCvm.CNPJ);
            assertThat(dfs.processar(id, Instant.parse("2026-12-07T15:00:00Z")).situacao())
                    .isEqualTo(DemonstracoesFinanceirasImportadas.Situacao.NOVO);
            // leitura gravada diferente: a próxima importação vai até a gravação
            banco.update(
                    "update demonstracao_financeira set extracao_sha256=? where documento_id=?", "0".repeat(64), id);
            // erro transitório: outra conexão segura a linha do documento e o lock_timeout estoura no "for update"
            // (o Spring não classifica o 55P03 do PostgreSQL: sai como UncategorizedSQLException, ainda uma
            // DataAccessException; por isso pegar DataAccessException inteira apagava a DF)
            banco.execute("alter database " + base + " set lock_timeout = '300ms'");
            pool.softEvictConnections();
            try (var outraConexao = DriverManager.getConnection(
                    POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
                outraConexao.setAutoCommit(false);
                try (var trava = outraConexao.prepareStatement(
                        "select id from documento_fundosnet where id=? for no key update")) {
                    trava.setLong(1, id);
                    trava.executeQuery().close();
                }
                assertThatThrownBy(() -> new ImportarDemonstracaoFinanceira(dfs, "").run(null))
                        .isInstanceOf(DataAccessException.class)
                        .hasMessageContaining("lock timeout");
                outraConexao.rollback();
            }
            // a DF importada antes continua inteira, sem recusa registrada
            assertThat(banco.queryForObject("select count(*) from df_titulo where documento_id=?", Long.class, id))
                    .isEqualTo(4);
            assertThat(banco.queryForObject(
                            "select count(*) from verificacao_documento where documento_id=? and not aprovada",
                            Long.class,
                            id))
                    .isZero();
        } finally {
            banco.execute("alter database " + base + " reset lock_timeout");
            pool.softEvictConnections();
            esquecer(id);
        }
    }

    @Test
    void dfQueNaoFechaERecusadaEOComandoTerminaComErro(@TempDir Path outra) throws Exception {
        escrever(outra, 999L, new DfDeTeste().total2026("1").bytes(), null);
        dfs.guardarDoDiretorio(outra, InformeCvm.CNPJ);
        var p = dfs.processar(999L, Instant.parse("2026-12-07T15:00:00Z"));
        assertThat(p.situacao()).isEqualTo(DemonstracoesFinanceirasImportadas.Situacao.RECUSADO);
        assertThat(p.detalhe()).startsWith("total-cra-2026-06-30 (");
        assertThat(banco.queryForObject(
                        "select count(*) from demonstracao_financeira where documento_id=999", Long.class))
                .isZero();
        assertThat(banco.queryForObject(
                        "select count(*) from verificacao_documento where documento_id=999 and not aprovada",
                        Long.class))
                .isEqualTo(1);
        assertThatThrownBy(() -> new ImportarDemonstracaoFinanceira(dfs, outra.toString()).run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DF recusada: 999");
    }

    @Test
    void arquivoDiferenteDoManifestoNaoEntra(@TempDir Path outra) throws Exception {
        escrever(outra, 998L, new DfDeTeste().bytes(), "a".repeat(64));
        assertThatThrownBy(() -> dfs.guardarDoDiretorio(outra, InformeCvm.CNPJ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("diferente do manifesto");
        assertThat(banco.queryForObject("select count(*) from documento_fundosnet where id=998", Long.class))
                .isZero();
    }
}
