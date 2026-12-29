package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import br.dev.deolho.fundo.fundosnet.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

class ResumoConciliacaoFiiPapelTest {
    private static final LocalDate DATA = LocalDate.of(2026, 9, 30);
    private static final Instant AGORA = Instant.parse("2026-12-28T20:00:00Z");

    @Test
    void exigeHashesEParecerAntesDeTocarBanco() {
        var servico = new ResumoConciliacaoFiiPapel(null, null);
        assertThatThrownBy(
                        () -> servico.revisar(FundoConciliavel.KNCR11, DATA, "ruim", "ruim", "ruim", "parecer", AGORA))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SHA-256");
        assertThatThrownBy(() -> servico.revisar(
                        FundoConciliavel.KNCR11, DATA, "0".repeat(64), "0".repeat(64), "0".repeat(64), "sim", AGORA))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Parecer");
    }

    @Test
    void gateExatoResumoSanitizadoRevogacaoENovaFonteInvalidamNoPostgres() throws Exception {
        var url = System.getenv("FUNDO_PG_TEST_URL");
        var cvmDir = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        var kncrDir = System.getenv("FUNDO_FIXTURE_KINEA_DIR");
        var knscDir = System.getenv("FUNDO_FIXTURE_KNSC_DIR");
        assumeTrue(url != null && cvmDir != null && kncrDir != null && knscDir != null, "PostgreSQL e fontes oficiais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var schema = "fiis_revisao_teste_" + Long.toUnsignedString(System.nanoTime());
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
            var gate = new ResumoConciliacaoFiiPapel(banco, gravador);
            var mvc = MockMvcBuilders.standaloneSetup(new ConciliacaoFiiPapelController(gate))
                    .build();
            var arquivos = new ArquivosFundosNet(banco);
            var informes = new InformesFiiPapel(banco);
            byte[] zip = Files.readAllBytes(Path.of(cvmDir, "inf_trimestral_fii_2026.zip"));
            record Caso(FundoConciliavel fundo, long id, String dir, String fracao, int divergencias) {}
            for (var c : List.of(
                    new Caso(FundoConciliavel.KNCR11, 1345792L, kncrDir, "0.9671010816025099", 12),
                    new Caso(FundoConciliavel.KNSC11, 1345803L, knscDir, "0.7770592960044702", 2))) {
                var lote = new InformeFiiCvm().lerTrimestralFundo(zip, 2026, AGORA, c.fundo().cnpj);
                byte[] pdf = Files.readAllBytes(Path.of(c.dir(), c.id() + ".pdf"));
                var a = ColetarRelatoriosFiiPapelTest.arquivo(c.id(), pdf);
                // Metadados mínimos apenas para o fixture; coleta live separada testa listagem oficial.
                var d = ColetarRelatoriosFiiPapelTest.documento(
                        c.id(), 1, "AC", "30/09/2026", YearMonth.from(DATA), c.fundo().nomeListagem);
                tx.executeWithoutResult(s -> {
                    informes.gravarTrimestral(c.fundo().name(), lote);
                    arquivos.guardar(c.fundo().cnpj, d, a);
                });
                var g = tx.execute(s -> gravador.gravar(c.fundo(), DATA, c.id(), AGORA));
                assertThat(gate.consultar(c.fundo()).situacao())
                        .isEqualTo(ResumoConciliacaoFiiPapel.Situacao.PENDENTE_REVISAO);
                assertThat(gate.consultar(c.fundo()).resumo()).isNull();
                assertThatThrownBy(() -> tx.execute(s -> gate.revisar(
                                c.fundo(),
                                DATA,
                                "0".repeat(64),
                                lote.sha256(),
                                a.sha256(),
                                "Parecer de revisão fictício do teste",
                                AGORA)))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("Hashes");
                assertThat(banco.queryForObject(
                                "select count(*) from conciliacao_fii_papel_revisao_resumo where snapshot_id=?",
                                Integer.class,
                                g.id()))
                        .isZero();
                var revisao = tx.execute(s -> gate.revisar(
                        c.fundo(),
                        DATA,
                        g.conteudoSha256(),
                        lote.sha256(),
                        a.sha256(),
                        "Parecer fictício: cobertura e diferenças conferidas",
                        AGORA));
                assertThat(revisao.nova()).isTrue();
                var consulta = gate.consultar(c.fundo());
                assertThat(consulta.situacao()).isEqualTo(ResumoConciliacaoFiiPapel.Situacao.REVISADO);
                assertThat(consulta.resumo().divergencias()).hasSize(c.divergencias());
                assertThat(consulta.resumo().fracaoInformeLigada()).isEqualByComparingTo(c.fracao());
                assertThat(consulta.resumo()
                                .valorInformeLigadoReais()
                                .add(consulta.resumo().valorInformeNaoLigadoReais()))
                        .isEqualByComparingTo(consulta.resumo().totalInformeReais());
                assertThat(banco.queryForObject(
                                "select apto_publicacao from conciliacao_fii_papel_versao where id=?",
                                Boolean.class,
                                g.id()))
                        .isFalse();
                mvc.perform(get("/api/fundos/papel/" + c.fundo().name() + "/conciliacao"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.situacao").value("REVISADO"))
                        .andExpect(jsonPath("$.resumo.relatorio.documentoId").value(c.id()))
                        .andExpect(jsonPath("$.resumo.divergencias.length()").value(c.divergencias()))
                        .andExpect(jsonPath("$.resumo.resultadoJson").doesNotExist())
                        .andExpect(jsonPath("$.resumo.parecer").doesNotExist())
                        .andExpect(jsonPath("$.resumo.divergencias[0].devedor").doesNotExist());
                if (c.fundo() == FundoConciliavel.KNCR11) {
                    // Um snapshot adulterado ou um arquivo concorrente não pode ser servido após uma revisão.
                    var original = banco.queryForObject(
                            "select resultado_json from conciliacao_fii_papel_versao where id=?", String.class, g.id());
                    banco.update("update conciliacao_fii_papel_versao set resultado_json='{}' where id=?", g.id());
                    assertThat(gate.consultar(c.fundo()).situacao())
                            .isEqualTo(ResumoConciliacaoFiiPapel.Situacao.FONTES_DIVERGENTES_OU_DESATUALIZADAS);
                    assertThat(gate.consultar(c.fundo()).resumo()).isNull();
                    banco.update(
                            "update conciliacao_fii_papel_versao set resultado_json=? where id=?", original, g.id());
                    var bytesDivergentes = java.util.Arrays.copyOf(pdf, pdf.length + 1);
                    bytesDivergentes[bytesDivergentes.length - 1] = '\n';
                    tx.executeWithoutResult(s -> arquivos.guardar(
                            c.fundo().cnpj, d, ColetarRelatoriosFiiPapelTest.arquivo(c.id(), bytesDivergentes)));
                    assertThat(gate.consultar(c.fundo()).situacao())
                            .isEqualTo(ResumoConciliacaoFiiPapel.Situacao.FONTES_DIVERGENTES_OU_DESATUALIZADAS);
                    assertThat(gate.consultar(c.fundo()).resumo()).isNull();
                    assertThat((Boolean) tx.execute(
                                    s -> gate.revogar(c.fundo(), DATA, g.conteudoSha256(), AGORA.plusSeconds(1))))
                            .isTrue();
                    assertThat(gate.consultar(c.fundo()).situacao())
                            .isEqualTo(ResumoConciliacaoFiiPapel.Situacao.REVOGADO);
                    assertThat(gate.consultar(c.fundo()).resumo()).isNull();
                } else {
                    // Retificação fictícia mais recente, sem nova revisão: não serve o resumo antigo.
                    var t = lote.trimestres().stream()
                            .filter(x -> x.dataReferencia().equals(DATA))
                            .max(java.util.Comparator.comparingInt(InformeFiiCvm.TrimestreFii::versao))
                            .orElseThrow();
                    var novo = new InformeFiiCvm.TrimestreFii(
                            DATA, t.versao() + 1, t.entrega().plusDays(1), t.nome(), t.ativos());
                    var retificacao = new InformeFiiCvm.LoteTrimestral(
                            c.fundo().cnpj, List.of(novo), lote.fonte(), lote.arquivos(), lote.sha256(), AGORA);
                    tx.executeWithoutResult(
                            s -> informes.gravarTrimestral(c.fundo().name(), retificacao));
                    assertThat(gate.consultar(c.fundo()).situacao())
                            .isEqualTo(ResumoConciliacaoFiiPapel.Situacao.FONTES_DIVERGENTES_OU_DESATUALIZADAS);
                    assertThat(gate.consultar(c.fundo()).resumo()).isNull();
                }
            }
            mvc.perform(get("/api/fundos/papel/MXRF11/conciliacao")).andExpect(status().isNotFound());
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    @Test
    void conflitoCvmObservadoPelaEntradaOperacionalNaoMantemResumoAprovado(@TempDir Path dir) throws Exception {
        var url = System.getenv("FUNDO_PG_TEST_URL");
        var cvmDir = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        var kncrDir = System.getenv("FUNDO_FIXTURE_KINEA_DIR");
        assumeTrue(url != null && cvmDir != null && kncrDir != null, "PostgreSQL e fontes oficiais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var schema = "fiis_conflito_cvm_teste_" + Long.toUnsignedString(System.nanoTime());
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
            var tm = new DataSourceTransactionManager(ds);
            var tx = new TransactionTemplate(tm);
            var factory = new ProxyFactory(new InformesFiiPapel(banco));
            factory.addAdvice(new TransactionInterceptor(tm, new AnnotationTransactionAttributeSource()));
            var informes = (InformesFiiPapel) factory.getProxy();
            var comando = new ImportarFiisPapel(new InformeFiiCvm(), informes);
            var gravador =
                    new ConciliacoesFiiPapelGravadas(banco, new ConciliarFiiPapel(new ExtratorRelatorioGerencial()));
            var gate = new ResumoConciliacaoFiiPapel(banco, gravador);
            var arquivos = new ArquivosFundosNet(banco);
            var fonte = dir.resolve("inf_trimestral_fii_2026.zip");
            var zip = Files.readAllBytes(Path.of(cvmDir, fonte.getFileName().toString()));
            Files.write(fonte, zip);
            var args = new DefaultApplicationArguments(
                    "--fiis-papel.ticker=KNCR11",
                    "--fiis-papel.competencia=2026-09",
                    "--fiis-papel.periodicidade=trimestral",
                    "--fiis-papel.dir=" + dir);
            comando.run(args);
            var fundo = FundoConciliavel.KNCR11;
            long id = 1345792;
            var pdf = Files.readAllBytes(Path.of(kncrDir, id + ".pdf"));
            var a = ColetarRelatoriosFiiPapelTest.arquivo(id, pdf);
            var d = ColetarRelatoriosFiiPapelTest.documento(
                    id, 1, "AC", "30/09/2026", YearMonth.from(DATA), fundo.nomeListagem);
            tx.executeWithoutResult(status -> arquivos.guardar(fundo.cnpj, d, a));
            var g = tx.execute(status -> gravador.gravar(fundo, DATA, id, AGORA));
            tx.execute(status -> gate.revisar(
                    fundo,
                    DATA,
                    g.conteudoSha256(),
                    CsvCvm.sha256(zip),
                    a.sha256(),
                    "Parecer fictício: cobertura e diferenças conferidas",
                    AGORA));
            var mvc = MockMvcBuilders.standaloneSetup(new ConciliacaoFiiPapelController(gate))
                    .build();
            mvc.perform(get("/api/fundos/papel/KNCR11/conciliacao"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.situacao").value("REVISADO"));
            var dadosOriginais = banco.queryForList("select * from informe_trimestral_fii");
            var mensalAusente = new DefaultApplicationArguments(
                    "--fiis-papel.ticker=KNCR11",
                    "--fiis-papel.competencia=2026-09",
                    "--fiis-papel.periodicidade=mensal",
                    "--fiis-papel.dir=" + dir);
            assertThatThrownBy(() -> comando.run(mensalAusente)).hasMessageContaining("Carga incompleta");
            mvc.perform(get("/api/fundos/papel/KNCR11/conciliacao"))
                    .andExpect(jsonPath("$.situacao").value("REVISADO"));
            // Retificação observada e não aplicada por faltar outra competência do recorte.
            Files.write(fonte, alterarZipKncr(zip, true));
            var recorteLacuna = new DefaultApplicationArguments(
                    "--fiis-papel.ticker=KNCR11",
                    "--fiis-papel.competencia=2026-09",
                    "--fiis-papel.competencia=2026-12",
                    "--fiis-papel.periodicidade=trimestral",
                    "--fiis-papel.dir=" + dir);
            assertThatThrownBy(() -> comando.run(recorteLacuna)).hasMessageContaining("KNCR11 2026");
            assertThat(banco.queryForList("select * from informe_trimestral_fii"))
                    .isEqualTo(dadosOriginais);
            assertThat(banco.queryForObject(
                            "select detalhe #>> '{coberturaTrimestral,informes,0,versao}' from manifesto_coleta_fii where resultado='PAR_INCOMPLETO'",
                            String.class))
                    .isEqualTo("2");
            mvc.perform(get("/api/fundos/papel/KNCR11/conciliacao"))
                    .andExpect(jsonPath("$.situacao").value("FONTES_DIVERGENTES_OU_DESATUALIZADAS"))
                    .andExpect(jsonPath("$.resumo").doesNotExist());
            // Reset exclusivamente no schema descartável, para isolar o segundo contraexemplo.
            banco.update("delete from manifesto_coleta_fii where resultado='PAR_INCOMPLETO'");
            mvc.perform(get("/api/fundos/papel/KNCR11/conciliacao"))
                    .andExpect(jsonPath("$.situacao").value("REVISADO"));
            Files.write(fonte, alterarZipKncr(zip, false));
            assertThatThrownBy(() -> comando.run(args))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("KNCR11 2026");
            assertThat(banco.queryForList("select * from informe_trimestral_fii"))
                    .isEqualTo(dadosOriginais);
            assertThat(banco.queryForList("select resultado from manifesto_coleta_fii order by id", String.class))
                    .containsExactly("APLICADA", "FALHA_COLETA", "FALHA_GRAVACAO");
            assertThat(banco.queryForObject(
                            "select detalhe #>> '{conflitoTrimestral,dataReferencia}' from manifesto_coleta_fii where resultado='FALHA_GRAVACAO'",
                            String.class))
                    .isEqualTo(DATA.toString());
            mvc.perform(get("/api/fundos/papel/KNCR11/conciliacao"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.situacao").value("FONTES_DIVERGENTES_OU_DESATUALIZADAS"))
                    .andExpect(jsonPath("$.resumo").doesNotExist());
            // Nem nova aprovação nem reimportação de bytes antigos resolve uma contradição já observada.
            assertThatThrownBy(() -> tx.execute(status -> gate.revisar(
                            fundo,
                            DATA,
                            g.conteudoSha256(),
                            CsvCvm.sha256(zip),
                            a.sha256(),
                            "Parecer fictício repetido sem resolver a fonte",
                            AGORA)))
                    .isInstanceOf(IllegalStateException.class);
            Files.write(fonte, zip);
            comando.run(args);
            mvc.perform(get("/api/fundos/papel/KNCR11/conciliacao"))
                    .andExpect(jsonPath("$.situacao").value("FONTES_DIVERGENTES_OU_DESATUALIZADAS"))
                    .andExpect(jsonPath("$.resumo").doesNotExist());
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    private static byte[] alterarZipKncr(byte[] original, boolean retificar) throws Exception {
        var out = new ByteArrayOutputStream();
        boolean alterado = false;
        try (var in = new ZipInputStream(new ByteArrayInputStream(original));
                var novo = new ZipOutputStream(out)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] dados = in.readAllBytes();
                boolean ativo = e.getName().equals("inf_trimestral_fii_ativo_2026.csv");
                boolean geral = e.getName().equals("inf_trimestral_fii_geral_2026.csv");
                if (ativo || (retificar && geral)) {
                    var linhas = new String(dados, StandardCharsets.ISO_8859_1).split("\\r?\\n", -1);
                    var colunas = List.of(linhas[0].split(";", -1));
                    int cnpj = colunas.indexOf("CNPJ_Fundo_Classe");
                    int data = colunas.indexOf("Data_Referencia");
                    int valor = colunas.indexOf("Valor");
                    int versao = colunas.indexOf("Versao");
                    for (int n = 1; n < linhas.length; n++) {
                        var campos = linhas[n].split(";", -1);
                        if (campos.length == colunas.size()
                                && CsvCvm.digitos(campos[cnpj]).equals(FundoConciliavel.KNCR11.cnpj)
                                && campos[data].equals(DATA.toString())) {
                            if (retificar) campos[versao] = "2";
                            else
                                campos[valor] = new java.math.BigDecimal(campos[valor])
                                        .add(java.math.BigDecimal.ONE)
                                        .toPlainString();
                            linhas[n] = String.join(";", campos);
                            alterado = true;
                            if (!retificar) break;
                        }
                    }
                    dados = String.join("\n", linhas).getBytes(StandardCharsets.ISO_8859_1);
                }
                novo.putNextEntry(new ZipEntry(e.getName()));
                novo.write(dados);
                novo.closeEntry();
            }
        }
        assertThat(alterado).isTrue();
        return out.toByteArray();
    }
}
