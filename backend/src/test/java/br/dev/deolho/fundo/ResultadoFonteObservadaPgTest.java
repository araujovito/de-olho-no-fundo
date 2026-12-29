package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.zip.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

class ResultadoFonteObservadaPgTest {
    private static final String MXRF = "97521225000125";
    private static final String ZIP = "inf_trimestral_fii_2026.zip";

    @Test
    void cliGuardaConflitoMesmoAposRollbackEReplaysSemContaminarCarteira(@TempDir Path dir) throws Exception {
        String url = System.getenv("FUNDO_PG_TEST_URL");
        String fixture = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(url != null && fixture != null, "PG descartável e fonte oficial opcionais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var admin = new JdbcTemplate(new DriverManagerDataSource(url, "testador", ""));
        String schema = "resultado_fonte_" + Long.toUnsignedString(System.nanoTime());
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
            var transacao = new DataSourceTransactionManager(ds);
            var informes = proxied(new InformesFiiPapel(banco), transacao, InformesFiiPapel.class);
            var resultados =
                    proxied(new ResultadosTrimestraisFii(banco, informes), transacao, ResultadosTrimestraisFii.class);
            var entrada = new ImportarResultadosFii(new InformeFiiCvm(), resultados);
            var args = new DefaultApplicationArguments(
                    "--fiis-papel.ano=2026", "--fiis-papel.ticker=MXRF11", "--fiis-papel.dir=" + dir);
            var original = Files.readAllBytes(Path.of(fixture, ZIP));
            var caminho = dir.resolve(ZIP);
            Files.write(caminho, original);
            entrada.run(args);
            var guardados =
                    banco.queryForList("select * from resultado_trimestral_fii order by data_referencia,versao");
            var carteira =
                    banco.queryForList("select * from ativo_trimestral_fii order by data_referencia,versao,ordem");
            var mapper =
                    new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
            var mvc = MockMvcBuilders.standaloneSetup(
                            new DividendosFiiPapelController(new DividendosFiiPapel(mapper, banco), resultados))
                    .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                    .build();
            var rota = "/api/v1/fundos/papel/MXRF11/dividendos/trimestral";
            // Uma nova embalagem ZIP e números de mesma escala semântica não são conflitos.
            Files.write(
                    caminho,
                    alterar(
                            original,
                            "resultado_contabil_financeiro",
                            "Resultado_Trimestral_Liquido_Financeiro",
                            "151245428.590"));
            entrada.run(args);
            assertThat(banco.queryForObject("select count(*) from manifesto_coleta_fii", Integer.class))
                    .isZero();
            // Falha genérica não caracteriza divergência; só linhas efetivamente diferentes são registradas.
            var coleta = java.time.Instant.now();
            var fonte = new ImportarFiisPapel.Arquivo(original, coleta);
            var mf = new ManifestoColetaFii(
                    "MXRF11",
                    2026,
                    coleta,
                    LocalDate.of(2026, 12, 29),
                    ManifestoColetaFii.Fonte.de(InformeFiiCvm.fonteMensal(2026), null, true),
                    ManifestoColetaFii.Fonte.de(InformeFiiCvm.fonteTrimestral(2026), fonte, true),
                    null);
            resultados.registrarFalha(
                    mf.comLotes(
                            null, new InformeFiiCvm().lerTrimestralFundo(original, 2026, coleta, MXRF), false, true),
                    ResultadoFiiCvm.ler(original, 2026, coleta, java.util.Set.of(MXRF)),
                    "FALHA_GRAVACAO",
                    "falha sintética sem divergência");
            assertThat(VigenciaInformeFii.evidenciaResultadoDivergente(banco, MXRF, LocalDate.of(2026, 9, 30), 1))
                    .isFalse();
            Files.write(
                    caminho,
                    alterar(
                            original,
                            "resultado_contabil_financeiro",
                            "Resultado_Trimestral_Liquido_Financeiro",
                            "999999999.99"));
            assertThatThrownBy(() -> entrada.run(args)).hasMessageContaining("Resultados de FII incompletos");
            mvc.perform(get(rota).param("de", "2026-06").param("ate", "2026-09"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.trimestres[0].situacao").value("DECLARADO"))
                    .andExpect(jsonPath("$.trimestres[1].situacao").value("FONTE_TRIMESTRAL_CONTESTADA"))
                    .andExpect(jsonPath("$.trimestres[1].valores").isEmpty())
                    .andExpect(jsonPath("$.trimestres[1].fonte").isEmpty());
            var setembro = LocalDate.of(2026, 9, 30);
            assertThat(VigenciaInformeFii.evidenciaResultadoDivergente(banco, MXRF, setembro, 1))
                    .isTrue();
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, MXRF, setembro, 1, false))
                    .isFalse();
            assertThat(banco.queryForObject(
                            """
                    select detalhe->'conflitosResultados'->0->>'sha256ArquivoAnterior'
                    from manifesto_coleta_fii where cnpj_classe=? and resultado='FALHA_GRAVACAO' and jsonb_exists(detalhe,'conflitosResultados')
                    """,
                            String.class,
                            MXRF))
                    .isEqualTo(CsvCvm.sha256(original));

            Files.write(caminho, original);
            entrada.run(args);
            assertThat(VigenciaInformeFii.evidenciaResultadoDivergente(banco, MXRF, setembro, 1))
                    .isTrue();
            assertThat(banco.queryForList("select * from resultado_trimestral_fii order by data_referencia,versao"))
                    .isEqualTo(guardados);

            // Rejeição da carteira no mesmo CLI também é evidência durável da fonte geral.
            Files.write(caminho, alterar(original, "inf_trimestral_fii_ativo_2026.csv", "Valor", "999999999.99"));
            assertThatThrownBy(() -> entrada.run(args)).hasMessageContaining("Resultados de FII incompletos");
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, MXRF, setembro, 1, false))
                    .isTrue();
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, MXRF, LocalDate.of(2026, 6, 30), 1, false))
                    .isFalse();
            assertThat(banco.queryForList("select * from ativo_trimestral_fii order by data_referencia,versao,ordem"))
                    .isEqualTo(carteira);
            assertThat(banco.queryForList("select * from resultado_trimestral_fii order by data_referencia,versao"))
                    .isEqualTo(guardados);
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    private static <T> T proxied(T alvo, DataSourceTransactionManager tm, Class<T> tipo) {
        var proxy = new ProxyFactory(alvo);
        proxy.addAdvice(new TransactionInterceptor(tm, new AnnotationTransactionAttributeSource()));
        return tipo.cast(proxy.getProxy());
    }

    private static byte[] alterar(byte[] zip, String arquivo, String coluna, String valor) throws IOException {
        var destino = new ByteArrayOutputStream();
        boolean mudou = false;
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip));
                var out = new ZipOutputStream(destino)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] dados = in.readAllBytes();
                if (e.getName().contains(arquivo)) {
                    var linhas = new String(dados, StandardCharsets.ISO_8859_1).split("\\r?\\n", -1);
                    int idx = java.util.Arrays.asList(linhas[0].split(";", -1)).indexOf(coluna);
                    assertThat(idx).isGreaterThanOrEqualTo(0);
                    for (int i = 1; i < linhas.length; i++) {
                        if (linhas[i].startsWith("97.521.225/0001-25;2026-09-30;1;")) {
                            var campos = linhas[i].split(";", -1);
                            campos[idx] = valor;
                            linhas[i] = String.join(";", campos);
                            mudou = true;
                            break;
                        }
                    }
                    dados = String.join("\r\n", linhas).getBytes(StandardCharsets.ISO_8859_1);
                }
                out.putNextEntry(new ZipEntry(e.getName()));
                out.write(dados);
                out.closeEntry();
            }
        }
        assertThat(mudou).isTrue();
        return destino.toByteArray();
    }
}
