package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.*;

import br.dev.deolho.fundo.fundosnet.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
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
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

/** Prova opt-in, com arquivos oficiais, schema descartável e Fundos.NET simulado somente no transporte. */
class ConciliacaoPcipVigenciaQaTest {
    private static final String CNPJ = "28729197000113";
    private static final String BLOQUEADO = "FONTES_DIVERGENTES_OU_DESATUALIZADAS";
    private static final Instant AGORA = Instant.parse("2026-12-29T08:00:00Z");
    private static final String PARECER = "Parecer exclusivamente sintético da suíte de integração";

    @Test
    void cliIsolaCompetenciasRejeitaConflitosERevogacaoNaoReativa(@TempDir Path dir) throws Exception {
        String url = System.getenv("FUNDO_PG_TEST_URL");
        String pasta = System.getenv("FUNDO_FIXTURE_PCIP_DIR");
        String resultados = System.getenv("FUNDO_FIXTURE_PCIP_RESULTADOS_DIR");
        assumeTrue(
                url != null && pasta != null && resultados != null,
                "PostgreSQL local, três fontes oficiais e resultados auditados opcionais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var schema = "pcip_vigencia_qa_" + Long.toUnsignedString(System.nanoTime());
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
            var informes = transacional(new InformesFiiPapel(banco), tm, InformesFiiPapel.class);
            var gate = transacional(new ConciliacaoPcip11(banco, new ObjectMapper()), tm, ConciliacaoPcip11.class);
            var importador = new ImportarFiisPapel(new InformeFiiCvm(), informes);
            var arquivos = transacional(new ArquivosFundosNet(banco), tm, ArquivosFundosNet.class);
            var cri = new InformesCriGuardados(banco);
            var fnet = mock(ClienteFundosNet.class);
            var cli = new OperarConciliacaoPcip11(gate, fnet, arquivos);
            var fontes = Path.of(pasta);
            var jsons = Path.of(resultados);
            var junho = ConciliacaoPcipAmostra.exigir(YearMonth.of(2026, 6));
            var setembro = ConciliacaoPcipAmostra.exigir(YearMonth.of(2026, 9));
            var pdfJ = Files.readAllBytes(fontes.resolve(junho.idRelatorio() + ".pdf"));
            var pdfS = Files.readAllBytes(fontes.resolve(setembro.idRelatorio() + ".pdf"));
            var docs = List.of(documento(junho), documento(setembro));
            when(fnet.listar(CNPJ)).thenReturn(docs);
            when(fnet.baixar(junho.idRelatorio()))
                    .thenReturn(ColetarRelatoriosFiiPapelTest.arquivo(junho.idRelatorio(), pdfJ));
            when(fnet.baixar(setembro.idRelatorio()))
                    .thenReturn(ColetarRelatoriosFiiPapelTest.arquivo(setembro.idRelatorio(), pdfS));

            byte[] zip = Files.readAllBytes(fontes.resolve("inf_trimestral_fii_2026.zip"));
            Path zipLocal = dir.resolve("inf_trimestral_fii_2026.zip");
            Files.write(zipLocal, zip);
            importador.run(recorte(dir, "2026-06", "2026-09"));
            byte[] criZip = Files.readAllBytes(fontes.resolve("inf_mensal_cri_2026.zip"));
            for (var a : List.of(junho, setembro)) {
                var lote = new InformeCriCvm().ler(criZip, a.competencia().atDay(1), AGORA);
                tx.executeWithoutResult(s -> cri.gravar(lote));
                assertThat(gate.consultar(a).situacao()).isEqualTo("SEM_CONCILIACAO");
                cli.run(args(
                        a,
                        "importar",
                        "--pcip.resultado="
                                + jsons.resolve("pcip-"
                                        + String.format("%02d", a.competencia().getMonthValue()) + ".json")));
                assertThat(gate.consultar(a).situacao()).isEqualTo("PENDENTE_REVISAO");
                assertThat(gate.consultar(a).snapshotSha256()).isEqualTo(a.shaSnapshot());
            }
            assertThat(banco.queryForObject("select count(*) from conciliacao_pcip_snapshot", Integer.class))
                    .isEqualTo(2);
            // Replay é idempotente e ainda pendente; não altera a outra competência.
            cli.run(args(junho, "importar", "--pcip.resultado=" + jsons.resolve("pcip-06.json")));
            assertThat(banco.queryForObject("select count(*) from conciliacao_pcip_snapshot", Integer.class))
                    .isEqualTo(2);
            assertThatThrownBy(() -> aprovar(cli, setembro, junho.shaSnapshot()))
                    .isInstanceOf(IllegalArgumentException.class);
            aprovar(cli, junho, junho.shaSnapshot());
            assertThat(gate.consultar(junho).situacao()).isEqualTo("REVISADO");
            assertThat(gate.consultar(setembro).situacao()).isEqualTo("PENDENTE_REVISAO");
            aprovar(cli, setembro, setembro.shaSnapshot());
            assertThat(gate.consultar(setembro).situacao()).isEqualTo("REVISADO");

            LocalDate ref = setembro.referencia();
            // Uma adulteração do PDF sem atualizar o hash registrado deve suspender a leitura.
            byte[] adulterado = pdfS.clone();
            adulterado[adulterado.length - 1] ^= 1;
            banco.update("update documento_fundosnet set arquivo=? where id=?", adulterado, setembro.idRelatorio());
            assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            assertThat(gate.consultar(junho).situacao()).isEqualTo("REVISADO");
            banco.update("update documento_fundosnet set arquivo=? where id=?", pdfS, setembro.idRelatorio());
            assertThat(gate.consultar(setembro).situacao()).isEqualTo("REVISADO");

            // A posição do FII foi guardada; uma alteração de 1 centavo não pode passar pelo gate.
            int registro = banco.queryForObject(
                    """
                    select min(registro_csv) from ativo_trimestral_fii
                    where cnpj_classe=? and data_referencia=? and tipo='CRI/CRA'
                    """,
                    Integer.class,
                    CNPJ,
                    ref);
            banco.update(
                    """
                    update ativo_trimestral_fii set valor=valor+0.01
                    where cnpj_classe=? and data_referencia=? and registro_csv=?
                    """,
                    CNPJ,
                    ref,
                    registro);
            assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            banco.update(
                    """
                    update ativo_trimestral_fii set valor=valor-0.01
                    where cnpj_classe=? and data_referencia=? and registro_csv=?
                    """,
                    CNPJ,
                    ref,
                    registro);
            assertThat(gate.consultar(setembro).situacao()).isEqualTo("REVISADO");

            // O hash não substitui os metadados da fonte armazenados.
            String tab = "informe_trimestral_fii";
            var argsMeta = new Object[] {CNPJ, ref};
            String sqlMeta = " where cnpj_classe=? and data_referencia=? and versao=1";
            for (String campo : List.of("fonte_url", "arquivos_csv")) {
                String original =
                        banco.queryForObject("select " + campo + " from " + tab + sqlMeta, String.class, argsMeta);
                banco.update("update " + tab + " set " + campo + "='fonte alterada'" + sqlMeta, argsMeta);
                assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
                banco.update("update " + tab + " set " + campo + "=?" + sqlMeta, original, CNPJ, ref);
                assertThat(gate.consultar(setembro).situacao()).isEqualTo("REVISADO");
            }
            banco.update("update " + tab + " set valor_total=valor_total+0.01" + sqlMeta, argsMeta);
            assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            banco.update("update " + tab + " set valor_total=valor_total-0.01" + sqlMeta, argsMeta);
            assertThat(gate.consultar(setembro).situacao()).isEqualTo("REVISADO");
            banco.update(
                    "update radar_cri_lote set fonte_url='fonte alterada' where competencia=?", ref.withDayOfMonth(1));
            assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            banco.update(
                    "update radar_cri_lote set fonte_url=? where competencia=?",
                    InformeCriCvm.fonte(2026).toString(),
                    ref.withDayOfMonth(1));
            assertThat(gate.consultar(setembro).situacao()).isEqualTo("REVISADO");

            // A prova CRI usada por um grupo candidato precisa permanecer exata.
            var json = new ObjectMapper().readTree(Files.readAllBytes(jsons.resolve("pcip-09.json")));
            var grupos = json.required("grupos");
            var candidato = new ArrayList<com.fasterxml.jackson.databind.JsonNode>();
            grupos.forEach(g -> {
                if ("candidato_estrito".equals(g.required("estado").asText())) candidato.add(g);
            });
            assertThat(candidato).hasSize(72);
            var g = candidato.getFirst();
            int classe = g.required("provas_cri_chave_codigo")
                    .required(0)
                    .required("registro_classe")
                    .intValue();
            String codigo = g.required("codigo").asText();
            banco.update(
                    "update radar_cri_classe set codigo_cetip='99A0000000' where competencia=? and registro_classe=?",
                    ref.withDayOfMonth(1),
                    classe);
            assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            banco.update(
                    "update radar_cri_classe set codigo_cetip=? where competencia=? and registro_classe=?",
                    codigo,
                    ref.withDayOfMonth(1),
                    classe);
            assertThat(gate.consultar(setembro).situacao()).isEqualTo("REVISADO");

            // Observação de fonte CRI diferente e não legível: mesmo com hashes do snapshot intactos,
            // bloqueia somente setembro. Reprocessar o lote original não resolve a contestação.
            var mes = ref.withDayOfMonth(1);
            cri.observarFalha(InformeCriCvm.Tipo.CRI, mes, InformeCriCvm.fonte(2026), "fe".repeat(32), AGORA);
            assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            assertThat(gate.consultar(junho).situacao()).isEqualTo("REVISADO");
            assertThatThrownBy(() -> aprovar(cli, setembro, setembro.shaSnapshot()))
                    .isInstanceOf(IllegalStateException.class);
            var replay = new InformeCriCvm().ler(criZip, mes, AGORA);
            Boolean novaCarga = tx.execute(s -> cri.gravar(replay));
            assertThat(novaCarga).isFalse();
            assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            // Limpeza EXCLUSIVAMENTE no schema de teste para o caso independente de conflito FII abaixo.
            banco.update("delete from radar_fonte_observacao where tipo='CRI' and competencia=?", mes);
            assertThat(gate.consultar(setembro).situacao()).isEqualTo("REVISADO");

            // A v2 observada é rejeitada por recorte incompleto, mas a evidência impede revisão/replay antigos.
            Files.write(zipLocal, alterar(zip, ref, true));
            assertThatThrownBy(() -> importador.run(recorte(dir, "2026-09", "2026-12")))
                    .hasMessageContaining("PCIP11 2026");
            assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            assertThat(gate.consultar(junho).situacao()).isEqualTo("REVISADO");
            Files.write(zipLocal, zip);
            importador.run(recorte(dir, "2026-09"));
            assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            assertThatThrownBy(() -> aprovar(cli, setembro, setembro.shaSnapshot()))
                    .isInstanceOf(IllegalStateException.class);

            // Reset somente no schema descartável: conflito independente de mesma versão.
            banco.update("delete from manifesto_coleta_fii where resultado='PAR_INCOMPLETO'");
            Files.write(zipLocal, alterar(zip, ref, false));
            assertThatThrownBy(() -> importador.run(recorte(dir, "2026-09"))).hasMessageContaining("PCIP11 2026");
            assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            Files.write(zipLocal, zip);
            importador.run(recorte(dir, "2026-09"));
            assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);

            cli.run(args(junho, "revogar", "--pcip.sha256-snapshot=" + junho.shaSnapshot()));
            assertThat(gate.consultar(junho).situacao()).isEqualTo("REVOGADO");
            assertThatThrownBy(() -> aprovar(cli, junho, junho.shaSnapshot()))
                    .isInstanceOf(IllegalStateException.class);
            cli.run(args(junho, "importar", "--pcip.resultado=" + jsons.resolve("pcip-06.json")));
            assertThat(gate.consultar(junho).situacao()).isEqualTo("REVOGADO");
            // Isolar o efeito da nova fonte CRI dos conflitos trimestrais anteriores da fixture.
            banco.update("delete from manifesto_coleta_fii");
            assertThat(gate.consultar(setembro).situacao()).isEqualTo("REVISADO");
            var snapshots = banco.queryForList("select * from conciliacao_pcip_snapshot order by id");
            var revisoes = banco.queryForList("select * from conciliacao_pcip_revisao order by snapshot_id");
            byte[] substituto = VigenciaSecuritizacaoPgTest.alterar(criZip, InformeCriCvm.Tipo.CRI, mes);
            var novoLote = new InformeCriCvm().ler(substituto, mes, AGORA);
            assertThatThrownBy(() -> tx.executeWithoutResult(st -> cri.gravar(novoLote)))
                    .hasMessageContaining("outro ZIP");
            var revisarFonte =
                    transacional(new RevisaoFonteSecuritizacao(banco, cri), tm, RevisaoFonteSecuritizacao.class);
            long observacao = revisarFonte.ultima(InformeCriCvm.Tipo.CRI, mes).id();
            revisarFonte.aplicar(
                    new RevisaoFonteSecuritizacao.Pedido(
                            RevisaoFonteSecuritizacao.Acao.SUBSTITUIR,
                            InformeCriCvm.Tipo.CRI,
                            mes,
                            observacao,
                            CsvCvm.sha256(criZip),
                            novoLote.sha256(),
                            PARECER),
                    substituto,
                    AGORA);
            assertThat(VigenciaSecuritizacao.situacao(banco, InformeCriCvm.Tipo.CRI, mes))
                    .isEqualTo(VigenciaSecuritizacao.Situacao.VIGENTE);
            assertThat(gate.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            assertThat(gate.consultar(junho).situacao()).isEqualTo("REVOGADO");
            assertThat(banco.queryForList("select * from conciliacao_pcip_snapshot order by id"))
                    .isEqualTo(snapshots);
            assertThat(banco.queryForList("select * from conciliacao_pcip_revisao order by snapshot_id"))
                    .isEqualTo(revisoes);

        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    private static <T> T transacional(T alvo, DataSourceTransactionManager tm, Class<T> tipo) {
        var pf = new ProxyFactory(alvo);
        pf.setProxyTargetClass(true);
        pf.addAdvice(new TransactionInterceptor(tm, new AnnotationTransactionAttributeSource()));
        return tipo.cast(pf.getProxy());
    }

    private static DocumentoListado documento(ConciliacaoPcipAmostra a) {
        return ColetarRelatoriosFiiPapelTest.documento(
                a.idRelatorio(),
                1,
                "AC",
                a.referencia().format(DateTimeFormatter.ofPattern("dd/MM/uuuu")),
                a.competencia(),
                "PATRIA");
    }

    private static DefaultApplicationArguments args(ConciliacaoPcipAmostra a, String acao, String... extra) {
        var lista = new ArrayList<>(List.of("--pcip.competencia=" + a.competencia(), "--pcip.acao=" + acao));
        lista.addAll(List.of(extra));
        return new DefaultApplicationArguments(lista.toArray(String[]::new));
    }

    private static void aprovar(OperarConciliacaoPcip11 cli, ConciliacaoPcipAmostra a, String sha) throws Exception {
        cli.run(args(
                a,
                "aprovar",
                "--pcip.sha256-snapshot=" + sha,
                "--pcip.sha256-informe=" + ConciliacaoPcipAmostra.SHA_FII,
                "--pcip.sha256-relatorio=" + a.shaRelatorio(),
                "--pcip.sha256-cri=" + ConciliacaoPcipAmostra.SHA_CRI,
                "--pcip.parecer=" + PARECER));
    }

    private static DefaultApplicationArguments recorte(Path dir, String... competencias) {
        var args = new ArrayList<>(List.of(
                "--fiis-papel.ticker=PCIP11", "--fiis-papel.periodicidade=trimestral", "--fiis-papel.dir=" + dir));
        for (var c : competencias) args.add("--fiis-papel.competencia=" + c);
        return new DefaultApplicationArguments(args.toArray(String[]::new));
    }

    private static byte[] alterar(byte[] zip, LocalDate ref, boolean retificar) throws Exception {
        var out = new ByteArrayOutputStream();
        boolean alterado = false;
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip));
                var novo = new ZipOutputStream(out)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] dados = in.readAllBytes();
                if (e.getName().equals("inf_trimestral_fii_ativo_2026.csv")
                        || (retificar && e.getName().equals("inf_trimestral_fii_geral_2026.csv"))) {
                    var linhas = new String(dados, StandardCharsets.ISO_8859_1).split("\\r?\\n", -1);
                    var colunas = List.of(linhas[0].split(";", -1));
                    int cnpj = colunas.indexOf("CNPJ_Fundo_Classe");
                    int data = colunas.indexOf("Data_Referencia");
                    int versao = colunas.indexOf("Versao");
                    int valor = colunas.indexOf("Valor");
                    for (int i = 1; i < linhas.length; i++) {
                        var c = linhas[i].split(";", -1);
                        if (c.length == colunas.size()
                                && CsvCvm.digitos(c[cnpj]).equals(CNPJ)
                                && ref.toString().equals(c[data])) {
                            if (retificar) c[versao] = "2";
                            else
                                c[valor] = new java.math.BigDecimal(c[valor])
                                        .add(new java.math.BigDecimal("0.01"))
                                        .toPlainString();
                            linhas[i] = String.join(";", c);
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
