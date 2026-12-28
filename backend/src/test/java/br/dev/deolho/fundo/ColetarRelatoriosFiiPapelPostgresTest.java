package br.dev.deolho.fundo;

import static br.dev.deolho.fundo.ColetarRelatoriosFiiPapelTest.*;
import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.*;

import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import br.dev.deolho.fundo.fundosnet.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.Arrays;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.util.unit.DataSize;

class ColetarRelatoriosFiiPapelPostgresTest {
    @Test
    void retificacaoInativaAnteriorDivergenciaPreservaOriginalEConciliaSoComCvm() throws Exception {
        var cvmDir = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        var pdfDir = System.getenv("FUNDO_FIXTURE_KINEA_DIR");
        assumeTrue(cvmDir != null && pdfDir != null, "PDF e ZIP oficiais opcionais");
        try (var ambiente = banco()) {
            var pdf = Files.readAllBytes(Path.of(pdfDir, "1345792.pdf"));
            // IDs e situações abaixo são fictícios e deliberadamente isolados no banco de teste.
            var cliente = mock(ClienteFundosNet.class);
            var coletor = ambiente.coletor(cliente);
            var antiga = listado(999000101L, 1, "AC");
            when(cliente.listar(CNPJ)).thenReturn(List.of(antiga));
            var original = arquivo(antiga.id(), pdf);
            when(cliente.baixar(antiga.id())).thenReturn(original);
            // O PDF fica guardado mesmo sem informe correspondente; nenhuma conciliação é criada.
            assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), true, AGORA))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("guardado")
                    .hasMessageContaining("Identidade KNCR11");
            assertThat(ambiente.banco.queryForObject("select count(*) from documento_fundosnet", Integer.class))
                    .isEqualTo(1);
            assertThat(ambiente.contagemConciliacao()).isZero();
            ambiente.importarCvm(cvmDir);
            var nova = listado(999000102L, 2, "AC");
            var antigaInativa = listado(antiga.id(), 1, "IC");
            var pdfNovo = arquivo(nova.id(), pdf);
            when(cliente.listar(CNPJ)).thenReturn(List.of(antigaInativa, nova));
            when(cliente.baixar(nova.id())).thenReturn(pdfNovo);
            var resultado = coletor.importarKncr(List.of(DATA), true, AGORA);
            assertThat(resultado).singleElement().satisfies(r -> assertThat(r.conciliacao())
                    .isPresent());
            assertThat(ambiente.banco.queryForObject(
                            "select status from documento_fundosnet where id=?", String.class, antiga.id()))
                    .isEqualTo("IC");
            assertThat(ambiente.contagemConciliacao()).isEqualTo(1);
            // Idempotência: a mesma versão/hash não duplica documento nem conciliação.
            assertThat(coletor.importarKncr(List.of(DATA), true, AGORA))
                    .singleElement()
                    .satisfies(r -> {
                        assertThat(r.guarda()).isEqualTo(ArquivosFundosNet.Guarda.IDENTICO);
                        assertThat(r.conciliacao())
                                .hasValueSatisfying(g -> assertThat(g.nova()).isFalse());
                    });
            var divergente = Arrays.copyOf(pdf, pdf.length + 1);
            divergente[divergente.length - 1] = '\n';
            when(cliente.baixar(nova.id())).thenReturn(arquivo(nova.id(), divergente));
            assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), true, AGORA))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("divergente");
            assertThat(ambiente.banco.queryForObject(
                            "select arquivo_sha256 from documento_fundosnet where id=?", String.class, nova.id()))
                    .isEqualTo(pdfNovo.sha256());
            assertThat(ambiente.banco.queryForObject(
                            "select count(*) from documento_fundosnet_divergente where documento_id=?",
                            Integer.class,
                            nova.id()))
                    .isEqualTo(1);
            assertThat(ambiente.contagemConciliacao()).isEqualTo(1);

            // Colisão de ID+hash com outra classe não pode ser tratada como um PDF KNCR11 idêntico.
            var outra = listado(999000103L, 3, "AC");
            var arquivoOutra = arquivo(outra.id(), pdf);
            ambiente.arquivos.guardar("35864448000138", outra, arquivoOutra);
            when(cliente.listar(CNPJ)).thenReturn(List.of(outra));
            when(cliente.baixar(outra.id())).thenReturn(arquivoOutra);
            assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), true, AGORA))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Metadados conflitantes");
            assertThat(ambiente.banco.queryForObject(
                            "select cnpj_fundo from documento_fundosnet where id=?", String.class, outra.id()))
                    .isEqualTo("35864448000138");
            assertThat(ambiente.contagemConciliacao()).isEqualTo(1);
            // Se a nova versão for explicitamente cancelada, a situação é guardada, mesmo sem novo PDF ativo.
            when(cliente.listar(CNPJ)).thenReturn(List.of(antigaInativa, listado(nova.id(), 2, "CC")));
            assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), true, AGORA))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Sem relatório");
            assertThat(ambiente.banco.queryForObject(
                            "select status from documento_fundosnet where id=?", String.class, nova.id()))
                    .isEqualTo("CC");
            assertThat(ambiente.contagemConciliacao()).isEqualTo(1);
        }
    }

    @Test
    void entradaManualContraListagemEDownloadReaisDoFnet() throws Exception {
        var cvmDir = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(
                "true".equals(System.getenv("FUNDO_FIXTURE_FNET_LIVE")) && cvmDir != null,
                "Acesso ao Fundos.NET real apenas opt-in");
        try (var ambiente = banco()) {
            ambiente.importarCvm(cvmDir);
            var cliente = new ClienteFundosNet(
                    new PropriedadesFundosNet(
                            URI.create("https://fnet.bmfbovespa.com.br/fnet"),
                            Duration.ofMillis(1500),
                            3,
                            Duration.ofSeconds(2),
                            100,
                            Duration.ofSeconds(35),
                            DataSize.ofMegabytes(20)),
                    HttpClient.newBuilder()
                            .connectTimeout(Duration.ofSeconds(20))
                            .followRedirects(HttpClient.Redirect.NORMAL)
                            .build(),
                    Tempo.SISTEMA);
            new ImportarRelatoriosFiiPapel(ambiente.coletor(cliente))
                    .run(new DefaultApplicationArguments(
                            "--fundo.importar-relatorios-fii-papel=true", "--fundo.ticker=KNCR11",
                            "--fundo.data-referencia=2026-03-31", "--fundo.data-referencia=2026-06-30",
                            "--fundo.data-referencia=2026-09-30", "--fundo.conciliar-fii-papel=true"));
            assertThat(ambiente.banco.queryForList("select id from documento_fundosnet order by id", Long.class))
                    .containsExactly(1157297L, 1242367L, 1345792L);
            assertThat(ambiente.contagemConciliacao()).isEqualTo(3);
            assertThat(ambiente.banco.queryForObject(
                            "select count(*) from conciliacao_fii_papel_versao where apto_publicacao", Integer.class))
                    .isZero();
        }
    }

    @Test
    void entradaKnscContraListagemEDownloadReaisDoFnet() throws Exception {
        var cvmDir = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(
                "true".equals(System.getenv("FUNDO_FIXTURE_FNET_LIVE")) && cvmDir != null,
                "Acesso ao Fundos.NET real apenas opt-in");
        try (var ambiente = banco()) {
            ambiente.importarCvm(cvmDir, FundoConciliavel.KNSC11);
            var cliente = new ClienteFundosNet(
                    new PropriedadesFundosNet(
                            URI.create("https://fnet.bmfbovespa.com.br/fnet"),
                            Duration.ofMillis(1500),
                            3,
                            Duration.ofSeconds(2),
                            100,
                            Duration.ofSeconds(35),
                            DataSize.ofMegabytes(20)),
                    HttpClient.newBuilder()
                            .connectTimeout(Duration.ofSeconds(20))
                            .followRedirects(HttpClient.Redirect.NORMAL)
                            .build(),
                    Tempo.SISTEMA);
            new ImportarRelatoriosFiiPapel(ambiente.coletor(cliente))
                    .run(new DefaultApplicationArguments(
                            "--fundo.importar-relatorios-fii-papel=true", "--fundo.ticker=KNSC11",
                            "--fundo.data-referencia=2026-03-31", "--fundo.data-referencia=2026-06-30",
                            "--fundo.data-referencia=2026-09-30", "--fundo.conciliar-fii-papel=true"));
            assertThat(ambiente.banco.queryForList("select id from documento_fundosnet order by id", Long.class))
                    .containsExactly(1157302L, 1242374L, 1345803L);
            assertThat(ambiente.contagemConciliacao()).isEqualTo(3);
            assertThat(ambiente.banco.queryForObject(
                            "select count(*) from conciliacao_fii_papel_revisao_resumo", Integer.class))
                    .isZero();
            System.out.println(
                    "KNSC fontes reais: "
                            + ambiente.banco.queryForList(
                                    """
                    select data_referencia,total_cri_informe_reais,total_cri_relatorio_milhoes,valor_informe_ligado_reais,
                        fracao_informe_ligada,lotes_sem_chave,lotes_sem_linha,linhas_agrupadas
                    from conciliacao_fii_papel_versao order by data_referencia
                    """));
        }
    }

    private static Ambiente banco() {
        String url = System.getenv("FUNDO_PG_TEST_URL");
        assumeTrue(url != null, "PostgreSQL de teste opcional");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var schema = "fiis_coleta_teste_" + Long.toUnsignedString(System.nanoTime());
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
            var tx = new DataSourceTransactionManager(ds);
            return new Ambiente(admin, schema, banco, tx, transacional(new ArquivosFundosNet(banco), tx));
        } catch (RuntimeException e) {
            admin.execute("drop schema " + schema + " cascade");
            throw e;
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T transacional(T alvo, PlatformTransactionManager tx) {
        var f = new ProxyFactory(alvo);
        f.setProxyTargetClass(true);
        f.addAdvice(new TransactionInterceptor(tx, new AnnotationTransactionAttributeSource()));
        return (T) f.getProxy();
    }

    private record Ambiente(
            JdbcTemplate admin,
            String schema,
            JdbcTemplate banco,
            PlatformTransactionManager tx,
            ArquivosFundosNet arquivos)
            implements AutoCloseable {
        ColetarRelatoriosFiiPapel coletor(ClienteFundosNet cliente) {
            return new ColetarRelatoriosFiiPapel(
                    cliente,
                    transacional(new RelatoriosFiiPapelGuardados(banco, arquivos), tx),
                    transacional(
                            new ConciliacoesFiiPapelGravadas(
                                    banco, new ConciliarFiiPapel(new ExtratorRelatorioGerencial())),
                            tx));
        }

        void importarCvm(String dir) throws Exception {
            importarCvm(dir, FundoConciliavel.KNCR11);
        }

        void importarCvm(String dir, FundoConciliavel fundo) throws Exception {
            var lote = new InformeFiiCvm()
                    .lerTrimestralFundo(
                            Files.readAllBytes(Path.of(dir, "inf_trimestral_fii_2026.zip")), 2026, AGORA, fundo.cnpj);
            transacional(new InformesFiiPapel(banco), tx).gravarTrimestral(fundo.name(), lote);
        }

        int contagemConciliacao() {
            return banco.queryForObject("select count(*) from conciliacao_fii_papel_versao", Integer.class);
        }

        public void close() {
            admin.execute("drop schema " + schema + " cascade");
        }
    }
}
