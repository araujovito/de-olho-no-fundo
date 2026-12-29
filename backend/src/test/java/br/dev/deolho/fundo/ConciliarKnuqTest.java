package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;

class ConciliarKnuqTest {
    private static final FundoConciliavel FUNDO = FundoConciliavel.KNUQ11;
    private static final Instant COLETA = Instant.parse("2026-12-28T20:00:00Z");
    private static final LocalDate SETEMBRO = LocalDate.of(2026, 9, 30);
    private static final long ID_SETEMBRO = 1345808L;
    private static final String SHA_FII = "7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe";
    private static final String SHA_SETEMBRO = "d7a866d255e85209e42bfe5ba43c1ec8c5e0e6485ceec38633b12570d91ee4eb";

    @Test
    void recusaIdentidadeDeOutraClasseAntesDaLeituraDoPdf() throws Exception {
        var lote = new InformeFiiCvm().lerTrimestral(SerieFiiAmostra.trimestral(), 2025, COLETA);
        var conciliador = new ConciliarFiiPapel(new ExtratorRelatorioGerencial());
        assertThatThrownBy(() -> conciliador.conciliarKnuq(
                        lote, new ConciliarFiiPapel.FonteRelatorio(ID_SETEMBRO, SETEMBRO, 1), new byte[0]))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("classe KNUQ11");
    }

    @Test
    void conciliaMarcoESetembroOficiaisSemDistribuirLinhasAgrupadas() throws Exception {
        var dir = System.getenv("FUNDO_FIXTURE_KNUQ_DIR");
        var cvm = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(dir != null && cvm != null, "Arquivos oficiais opcionais");
        var lote = lerCvm(cvm);
        var conciliador = new ConciliarFiiPapel(new ExtratorRelatorioGerencial());
        record Caso(
                LocalDate data,
                long id,
                String sha,
                int grupos,
                int ligados,
                int semLinha,
                int agrupadas,
                String totalInforme,
                String totalRelatorio,
                String valorLigado) {}

        for (var caso : List.of(
                new Caso(
                        LocalDate.of(2026, 3, 31),
                        1157303L,
                        "effdb9ba1ad1436610dc9696650f0c12ade64185235200fd095bc6f50beb1af2",
                        76,
                        147,
                        0,
                        0,
                        "1895117926.12",
                        "1915.8",
                        "1895117926.12"),
                new Caso(
                        SETEMBRO,
                        ID_SETEMBRO,
                        SHA_SETEMBRO,
                        73,
                        132,
                        39,
                        5,
                        "2009569279.3565",
                        "1949.0",
                        "1722973357.95"))) {
            byte[] pdf = Files.readAllBytes(Path.of(dir, caso.id() + ".pdf"));
            assertThat(CsvCvm.sha256(pdf)).isEqualTo(caso.sha());
            var fonte = new ConciliarFiiPapel.FonteRelatorio(caso.id(), caso.data(), 1);
            var r = conciliador.conciliarKnuq(lote, fonte, pdf);
            assertThat(r.conciliacao().grupos()).hasSize(caso.grupos());
            assertThat(r.conciliacao().grupos().stream()
                            .flatMap(g -> g.lotes().stream())
                            .count())
                    .isEqualTo(caso.ligados());
            assertThat(r.conciliacao().lotesSemLinha()).hasSize(caso.semLinha());
            assertThat(r.lotesSemChave()).isEmpty();
            assertThat(r.linhasAgrupadas()).hasSize(caso.agrupadas());
            assertThat(r.totalCriInformeReais()).isEqualByComparingTo(caso.totalInforme());
            assertThat(r.totalCriRelatorioMilhoes()).isEqualByComparingTo(caso.totalRelatorio());
            assertThat(r.valorInformeLigadoReais()).isEqualByComparingTo(caso.valorLigado());
            if (caso.data().equals(SETEMBRO)) {
                assertThat(r.linhasAgrupadas())
                        .allSatisfy(l -> assertThat(l.codigoTitulo()).isEmpty());
                assertThat(r.linhasAgrupadas().stream()
                                .map(l -> l.valorMilhoes())
                                .reduce(BigDecimal.ZERO, BigDecimal::add))
                        .isEqualByComparingTo("214.0");
                assertThat(r.conciliacao().grupos()).anySatisfy(g -> {
                    assertThat(g.codigo()).isEqualTo("25L4588349");
                    assertThat(g.lotes()).hasSize(1);
                    assertThat(g.somaInformeMilhoes()).isEqualByComparingTo("182.49734873");
                });
                assertThatThrownBy(() -> conciliador.conciliarKnuq(
                                lote,
                                new ConciliarFiiPapel.FonteRelatorio(caso.id(), LocalDate.of(2026, 6, 30), 1),
                                pdf))
                        .isInstanceOf(DocumentoRecusado.class)
                        .hasMessageContaining("Capa");
            }
        }
    }

    @Test
    void recusaRelatorioOficialDeJunhoComLacunaNaOrdemImpressa() throws Exception {
        var dir = System.getenv("FUNDO_FIXTURE_KNUQ_DIR");
        var cvm = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(dir != null && cvm != null, "Arquivos oficiais opcionais");
        var lote = lerCvm(cvm);
        var pdf = Files.readAllBytes(Path.of(dir, "1242377.pdf"));
        assertThat(CsvCvm.sha256(pdf)).isEqualTo("b9f0734322f4330ea8f0156e2f6e4609de220aa7a3308dc3c8162b29a551eb96");
        var fonte = new ConciliarFiiPapel.FonteRelatorio(1242377L, LocalDate.of(2026, 6, 30), 1);
        var conciliador = new ConciliarFiiPapel(new ExtratorRelatorioGerencial());
        assertThatThrownBy(() -> conciliador.conciliarKnuq(lote, fonte, pdf))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("ordem-continua");
    }

    @Test
    void postgresPublicaApenasResumoRevisadoSemMisturarLacunasComTitulos() throws Exception {
        var url = System.getenv("FUNDO_PG_TEST_URL");
        var dir = System.getenv("FUNDO_FIXTURE_KNUQ_DIR");
        var cvm = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(url != null && dir != null && cvm != null, "PostgreSQL e documentos oficiais opcionais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var schema = "knuq_conciliacao_teste_" + Long.toUnsignedString(System.nanoTime());
        var admin = new JdbcTemplate(new DriverManagerDataSource(url, "testador", ""));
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
            var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
            var gravador =
                    new ConciliacoesFiiPapelGravadas(banco, new ConciliarFiiPapel(new ExtratorRelatorioGerencial()));
            var resumos = new ResumoConciliacaoFiiPapel(banco, gravador);
            var mvc = MockMvcBuilders.standaloneSetup(new ConciliacaoFiiPapelController(resumos))
                    .build();
            var lote = lerCvm(cvm);
            byte[] pdf = Files.readAllBytes(Path.of(dir, ID_SETEMBRO + ".pdf"));
            assertThat(CsvCvm.sha256(pdf)).isEqualTo(SHA_SETEMBRO);
            var documento = ColetarRelatoriosFiiPapelTest.documento(
                    ID_SETEMBRO, 1, "AC", "30/09/2026", YearMonth.from(SETEMBRO), FUNDO.nomeListagem);
            tx.executeWithoutResult(s -> {
                new InformesFiiPapel(banco).gravarTrimestral(FUNDO.name(), lote);
                new ArquivosFundosNet(banco)
                        .guardar(FUNDO.cnpj, documento, ColetarRelatoriosFiiPapelTest.arquivo(ID_SETEMBRO, pdf));
            });
            var snapshot = tx.execute(s -> gravador.gravar(FUNDO, SETEMBRO, ID_SETEMBRO, COLETA));
            String rota = "/api/fundos/papel/KNUQ11/conciliacao";
            mvc.perform(get(rota))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.situacao").value("PENDENTE_REVISAO"))
                    .andExpect(jsonPath("$.resumo").isEmpty());
            assertThat(banco.queryForObject(
                            """
                    select apto_publicacao from conciliacao_fii_papel_versao where id=?
                    """,
                            Boolean.class,
                            snapshot.id()))
                    .isFalse();

            var revisao = tx.execute(s -> resumos.revisar(
                    FUNDO,
                    SETEMBRO,
                    snapshot.conteudoSha256(),
                    lote.sha256(),
                    SHA_SETEMBRO,
                    "Revisão humana simulada deste teste de integração",
                    COLETA));
            assertThat(revisao.nova()).isTrue();
            mvc.perform(get(rota))
                    .andExpect(jsonPath("$.situacao").value("REVISADO"))
                    .andExpect(jsonPath("$.resumo.lotesLigados").value(132))
                    .andExpect(jsonPath("$.resumo.lotesSemLinha").value(39))
                    .andExpect(jsonPath("$.resumo.linhasAgrupadas").value(5))
                    .andExpect(jsonPath("$.resumo.resultadoJson").doesNotExist())
                    .andExpect(jsonPath("$.resumo.parecer").doesNotExist());

            banco.update("update documento_fundosnet set status='IC' where id=?", ID_SETEMBRO);
            mvc.perform(get(rota))
                    .andExpect(jsonPath("$.situacao").value("FONTES_DIVERGENTES_OU_DESATUALIZADAS"))
                    .andExpect(jsonPath("$.resumo").isEmpty());
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    private static InformeFiiCvm.LoteTrimestral lerCvm(String cvm) throws Exception {
        var zip = Files.readAllBytes(Path.of(cvm, "inf_trimestral_fii_2026.zip"));
        assertThat(CsvCvm.sha256(zip)).isEqualTo(SHA_FII);
        return new InformeFiiCvm().lerTrimestralFundo(zip, 2026, COLETA, FUNDO.cnpj);
    }
}
