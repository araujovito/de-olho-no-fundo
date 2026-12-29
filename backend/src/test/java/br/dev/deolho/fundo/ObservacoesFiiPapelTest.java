package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.zip.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

class ObservacoesFiiPapelTest {
    private static final String KNCR = "16706958000132";
    private static final String KNSC = "35864448000138";
    private static final LocalDate MAR = LocalDate.of(2026, 3, 31);
    private static final LocalDate JUN = LocalDate.of(2026, 6, 30);
    private static final LocalDate SET = LocalDate.of(2026, 9, 30);

    @Test
    void falhaDeOutraFonteNaoOcultaObservacoesTrimestraisNemInventaConflitos(@TempDir Path dir) throws Exception {
        var url = System.getenv("FUNDO_PG_TEST_URL");
        var fixture = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(url != null && fixture != null, "PostgreSQL e fontes oficiais opcionais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var schema = "observacoes_fii_teste_" + Long.toUnsignedString(System.nanoTime());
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
            var pf = new ProxyFactory(new InformesFiiPapel(banco));
            pf.addAdvice(new TransactionInterceptor(
                    new DataSourceTransactionManager(ds), new AnnotationTransactionAttributeSource()));
            var gravador = (InformesFiiPapel) pf.getProxy();
            var entrada = new ImportarFiisPapel(new InformeFiiCvm(), gravador);
            var mensal = dir.resolve("inf_mensal_fii_2026.zip");
            var trimestral = dir.resolve("inf_trimestral_fii_2026.zip");
            byte[] m = Files.readAllBytes(Path.of(fixture, mensal.getFileName().toString()));
            byte[] t =
                    Files.readAllBytes(Path.of(fixture, trimestral.getFileName().toString()));
            Files.write(mensal, m);
            Files.write(trimestral, t);
            var anual = new DefaultApplicationArguments(
                    "--fiis-papel.ano=2026", "--fiis-papel.ticker=KNCR11,KNSC11", "--fiis-papel.dir=" + dir);
            entrada.run(anual);
            var informes = banco.queryForList(
                    "select * from informe_trimestral_fii order by cnpj_classe,data_referencia,versao");
            var ativos = banco.queryForList(
                    "select * from ativo_trimestral_fii order by cnpj_classe,data_referencia,versao,ordem");
            var mensais =
                    banco.queryForList("select * from informe_mensal_fii order by cnpj_classe,competencia,versao");
            assertThat(informes).hasSize(6);
            // Ausência mensal não invalida a fonte trimestral validamente lida; ambas continuam sem gravação.
            Files.delete(mensal);
            byte[] conflitoDois = alterar(t, Set.of(MAR.toString(), SET.toString()), false, false);
            Files.write(trimestral, conflitoDois);
            assertThatThrownBy(() -> entrada.run(anual)).hasMessageContaining("Carga incompleta");
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, KNCR, MAR, 1, false))
                    .isTrue();
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, KNCR, SET, 1, false))
                    .isTrue();
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, KNCR, JUN, 1, false))
                    .isFalse();
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, KNSC, SET, 1, false))
                    .isFalse();
            assertThat(banco.queryForList(
                            """
                    select c->>'dataReferencia' from manifesto_coleta_fii m,
                        jsonb_array_elements(m.detalhe->'conflitosTrimestrais') c
                    where m.ticker='KNCR11' and m.resultado='FALHA_COLETA' order by 1
                    """,
                            String.class))
                    .containsExactly(MAR.toString(), SET.toString());
            assertThat(banco.queryForObject(
                            """
                    select detalhe #>> '{fonteTrimestral,sha256}' from manifesto_coleta_fii
                    where ticker='KNCR11' and resultado='FALHA_COLETA'
                    """,
                            String.class))
                    .isEqualTo(CsvCvm.sha256(conflitoDois));
            assertThat(banco.queryForObject(
                            """
                    select detalhe #>> '{conflitosTrimestrais,0,sha256ConteudoRecebido}'
                    from manifesto_coleta_fii where ticker='KNCR11' and resultado='FALHA_COLETA'
                    """,
                            String.class))
                    .matches("[0-9a-f]{64}");
            banco.update("delete from manifesto_coleta_fii where resultado='FALHA_COLETA'");
            // Reordenação de linhas conserva a identidade semântica, mesmo com outro SHA do ZIP.
            Files.write(trimestral, reordenar(t));
            assertThatThrownBy(() -> entrada.run(anual)).hasMessageContaining("Carga incompleta");
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, KNCR, SET, 1, false))
                    .isFalse();
            assertThat(banco.queryForObject(
                            """
                    select count(*) from manifesto_coleta_fii where resultado='FALHA_COLETA'
                    and jsonb_exists(detalhe, 'conflitosTrimestrais')
                    """,
                            Integer.class))
                    .isZero();
            banco.update("delete from manifesto_coleta_fii where resultado='FALHA_COLETA'");
            // Erro de parsing mensal tampouco oculta v2 trimestral válida; não é gravada.
            Files.write(mensal, new byte[0]);
            Files.write(trimestral, alterar(t, Set.of(SET.toString()), true, false));
            assertThatThrownBy(() -> entrada.run(anual)).hasMessageContaining("Carga incompleta");
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, KNCR, SET, 1, false))
                    .isTrue();
            assertThat(banco.queryForObject(
                            """
                    select count(*) from manifesto_coleta_fii m,
                    jsonb_array_elements(m.detalhe#>'{coberturaTrimestral,informes}') i
                    where m.resultado='FALHA_LEITURA' and m.ticker='KNCR11'
                      and i->>'competencia'='2026-09-30' and i->>'versao'='2'
                    """,
                            Integer.class))
                    .isEqualTo(1);
            banco.update("delete from manifesto_coleta_fii where resultado='FALHA_LEITURA'");
            // Um conflito mensal na gravação não impede detectar todos os conflitos trimestrais.
            Files.write(mensal, alterar(m, Set.of("2026-03-01"), false, true));
            Files.write(trimestral, conflitoDois);
            assertThatThrownBy(() -> entrada.run(anual)).hasMessageContaining("Carga incompleta");
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, KNCR, MAR, 1, false))
                    .isTrue();
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, KNCR, SET, 1, false))
                    .isTrue();
            assertThat(VigenciaInformeFii.evidenciaMensalDivergente(banco, KNCR, MAR.withDayOfMonth(1)))
                    .isTrue();
            assertThat(VigenciaInformeFii.evidenciaMensalDivergente(banco, KNCR, JUN.withDayOfMonth(1)))
                    .isFalse();
            assertThat(VigenciaInformeFii.evidenciaMensalDivergente(banco, KNSC, MAR.withDayOfMonth(1)))
                    .isFalse();
            assertThat(banco.queryForObject(
                            """
                            select detalhe #>> '{conflitosMensais,0,motivo}'
                            from manifesto_coleta_fii where ticker='KNCR11' and resultado='FALHA_GRAVACAO'
                            """,
                            String.class))
                    .isEqualTo("PATRIMONIO_LIQUIDO");
            banco.update("delete from manifesto_coleta_fii where resultado='FALHA_GRAVACAO'");
            // Fonte trimestral indisponível: observar conflitos mensais de todas as competências.
            Files.delete(trimestral);
            byte[] conflitoMensal = alterar(m, Set.of("2026-03-01", "2026-09-01"), false, true);
            Files.write(mensal, conflitoMensal);
            assertThatThrownBy(() -> entrada.run(anual)).hasMessageContaining("Carga incompleta");
            assertThat(banco.queryForList(
                            """
                        select c->>'competencia' from manifesto_coleta_fii m,
                            jsonb_array_elements(m.detalhe->'conflitosMensais') c
                        where m.ticker='KNCR11' and m.resultado='FALHA_COLETA' order by 1
                        """,
                            String.class))
                    .containsExactly("2026-03-01", "2026-09-01");
            assertThat(banco.queryForObject(
                            """
                        select detalhe #>> '{fonteMensal,sha256}' from manifesto_coleta_fii
                        where ticker='KNCR11' and resultado='FALHA_COLETA'
                        """,
                            String.class))
                    .isEqualTo(CsvCvm.sha256(conflitoMensal));
            assertThat(VigenciaInformeFii.evidenciaMensalDivergente(banco, KNCR, SET.withDayOfMonth(1)))
                    .isTrue();
            assertThat(VigenciaInformeFii.evidenciaMensalDivergente(banco, KNCR, SET.withDayOfMonth(1), 2))
                    .isFalse();
            Files.write(trimestral, conflitoDois);
            // Recorte explícito não deve inventar evidência de março, nem ignorar setembro por faltar dezembro.
            Files.write(mensal, m);
            var recorte = new DefaultApplicationArguments(
                    "--fiis-papel.ticker=KNCR11",
                    "--fiis-papel.competencia=2026-09",
                    "--fiis-papel.competencia=2026-12",
                    "--fiis-papel.periodicidade=trimestral",
                    "--fiis-papel.dir=" + dir);
            assertThatThrownBy(() -> entrada.run(recorte)).hasMessageContaining("KNCR11");
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, KNCR, SET, 1, false))
                    .isTrue();
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, KNCR, MAR, 1, false))
                    .isFalse();
            // Replay original mantém bloqueio; os informes e proveniência históricos permanecem imutáveis.
            Files.write(trimestral, t);
            entrada.run(anual);
            assertThat(VigenciaInformeFii.evidenciaDivergente(banco, KNCR, SET, 1, false))
                    .isTrue();
            assertThat(banco.queryForList(
                            "select * from informe_trimestral_fii order by cnpj_classe,data_referencia,versao"))
                    .isEqualTo(informes);
            assertThat(banco.queryForList(
                            "select * from ativo_trimestral_fii order by cnpj_classe,data_referencia,versao,ordem"))
                    .isEqualTo(ativos);
            assertThat(VigenciaInformeFii.evidenciaMensalDivergente(banco, KNCR, SET.withDayOfMonth(1)))
                    .isTrue();
            assertThat(banco.queryForList("select * from informe_mensal_fii order by cnpj_classe,competencia,versao"))
                    .isEqualTo(mensais);
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    private static byte[] reordenar(byte[] zip) throws Exception {
        var out = new ByteArrayOutputStream();
        boolean trocou = false;
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip));
                var novo = new ZipOutputStream(out)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] dados = in.readAllBytes();
                if (e.getName().equals("inf_trimestral_fii_ativo_2026.csv")) {
                    var linhas = new String(dados, StandardCharsets.ISO_8859_1).split("\\r?\\n", -1);
                    var colunas = List.of(linhas[0].split(";", -1));
                    int cnpj = colunas.indexOf("CNPJ_Fundo_Classe");
                    int data = colunas.indexOf("Data_Referencia");
                    int primeiro = -1;
                    for (int i = 1; i < linhas.length; i++) {
                        var campos = linhas[i].split(";", -1);
                        if (campos.length == colunas.size()
                                && CsvCvm.digitos(campos[cnpj]).equals(KNCR)
                                && SET.toString().equals(campos[data])) {
                            if (primeiro < 0) primeiro = i;
                            else {
                                var temp = linhas[primeiro];
                                linhas[primeiro] = linhas[i];
                                linhas[i] = temp;
                                trocou = true;
                                break;
                            }
                        }
                    }
                    dados = String.join("\n", linhas).getBytes(StandardCharsets.ISO_8859_1);
                }
                novo.putNextEntry(new ZipEntry(e.getName()));
                novo.write(dados);
                novo.closeEntry();
            }
        }
        assertThat(trocou).isTrue();
        return out.toByteArray();
    }

    private static byte[] alterar(byte[] zip, Set<String> datas, boolean retificar, boolean mensal) throws Exception {
        var out = new ByteArrayOutputStream();
        var alterados = new java.util.HashSet<String>();
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip));
                var novo = new ZipOutputStream(out)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] dados = in.readAllBytes();
                boolean alvo = mensal
                        ? e.getName().equals("inf_mensal_fii_complemento_2026.csv")
                        : e.getName().equals("inf_trimestral_fii_ativo_2026.csv")
                                || retificar && e.getName().equals("inf_trimestral_fii_geral_2026.csv");
                if (alvo) {
                    var linhas = new String(dados, StandardCharsets.ISO_8859_1).split("\\r?\\n", -1);
                    var colunas = List.of(linhas[0].split(";", -1));
                    int cnpj = colunas.indexOf("CNPJ_Fundo_Classe");
                    int data = colunas.indexOf("Data_Referencia");
                    int valor = colunas.indexOf(mensal ? "Patrimonio_Liquido" : "Valor");
                    int versao = colunas.indexOf("Versao");
                    var nestaEntrada = new java.util.HashSet<String>();
                    for (int i = 1; i < linhas.length; i++) {
                        var c = linhas[i].split(";", -1);
                        if (c.length == colunas.size()
                                && CsvCvm.digitos(c[cnpj]).equals(KNCR)
                                && datas.contains(c[data])
                                && (retificar || !nestaEntrada.contains(c[data]))) {
                            if (retificar) c[versao] = "2";
                            else
                                c[valor] = new BigDecimal(c[valor])
                                        .add(BigDecimal.ONE)
                                        .toPlainString();
                            linhas[i] = String.join(";", c);
                            nestaEntrada.add(c[data]);
                            alterados.add(c[data]);
                        }
                    }
                    dados = String.join("\n", linhas).getBytes(StandardCharsets.ISO_8859_1);
                }
                novo.putNextEntry(new ZipEntry(e.getName()));
                novo.write(dados);
                novo.closeEntry();
            }
        }
        assertThat(alterados).containsExactlyInAnyOrderElementsOf(datas);
        return out.toByteArray();
    }
}
