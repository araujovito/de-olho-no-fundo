package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.dev.deolho.fundo.fundosnet.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.List;
import java.util.zip.*;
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

class ConciliacaoMxrfVigenciaTest {
    private static final String CNPJ = ConciliacaoMxrfAmostra.CNPJ;
    private static final Instant AGORA = Instant.parse("2026-12-28T20:00:00Z");
    private static final LocalDate SET = LocalDate.of(2026, 9, 30);
    private static final String ROTA = "/api/fundos/papel/MXRF11";
    private static final String BLOQUEADO = "FONTES_DIVERGENTES_OU_DESATUALIZADAS";

    @Test
    void gateComFontesOficiaisHistoricoRadarEventosEConflitoObservado(@TempDir Path dir) throws Exception {
        var url = System.getenv("FUNDO_PG_TEST_URL");
        var fixtures = System.getenv("FUNDO_FIXTURE_MXRF_CONCILIACAO_DIR");
        assumeTrue(url != null && fixtures != null, "PostgreSQL e três fontes oficiais opcionais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var fontes = Path.of(fixtures);
        var schema = "mxrf_vigencia_teste_" + Long.toUnsignedString(System.nanoTime());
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
            var pf = new ProxyFactory(new InformesFiiPapel(banco));
            pf.addAdvice(new TransactionInterceptor(tm, new AnnotationTransactionAttributeSource()));
            var informes = (InformesFiiPapel) pf.getProxy();
            var comando = new ImportarFiisPapel(new InformeFiiCvm(), informes);
            var arquivoZip = dir.resolve("inf_trimestral_fii_2026.zip");
            byte[] zip =
                    Files.readAllBytes(fontes.resolve(arquivoZip.getFileName().toString()));
            Files.write(arquivoZip, zip);
            var set = recorte(dir, "2026-09");
            comando.run(recorte(dir, "2026-06", "2026-09"));
            var mxrf = new ConciliacaoMxrf11(banco, new ObjectMapper());
            var arquivos = new ArquivosFundosNet(banco);
            var cri = new InformesCriGuardados(banco);
            byte[] criZip = Files.readAllBytes(fontes.resolve("inf_mensal_cri_2026.zip"));
            var junho = ConciliacaoMxrfAmostra.exigir(YearMonth.of(2026, 6));
            var setembro = ConciliacaoMxrfAmostra.exigir(YearMonth.of(2026, 9));
            for (var a : List.of(junho, setembro)) {
                var pdf = Files.readAllBytes(fontes.resolve(a.idRelatorio() + ".pdf"));
                var d = ColetarRelatoriosFiiPapelTest.documento(
                        a.idRelatorio(),
                        1,
                        "AC",
                        a.referencia().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu")),
                        a.competencia(),
                        "MAXI RENDA");
                var lote = new InformeCriCvm().ler(criZip, a.competencia().atDay(1), AGORA);
                byte[] resultado = Files.readAllBytes(fontes.resolve(a.competencia() + ".json"));
                tx.executeWithoutResult(s -> {
                    cri.gravar(lote);
                    arquivos.guardar(CNPJ, d, ColetarRelatoriosFiiPapelTest.arquivo(a.idRelatorio(), pdf));
                    mxrf.importar(a, resultado, AGORA);
                    mxrf.revisar(
                            a,
                            a.shaSnapshot(),
                            ConciliacaoMxrfAmostra.SHA_FII,
                            a.shaRelatorio(),
                            ConciliacaoMxrfAmostra.SHA_CRI,
                            "Parecer sintético da revisão para teste",
                            AGORA);
                });
            }
            var radar = new RadarCreditoFiiPapel(banco, mxrf);
            var eventos = new EventosCreditoFiiPapel(banco, radar);
            var mvc = MockMvcBuilders.standaloneSetup(
                            new ConciliacaoMxrf11Controller(mxrf),
                            new RadarCreditoFiiPapelController(radar),
                            new EventosCreditoFiiPapelController(eventos))
                    .build();
            var hist = get(ROTA + "/carteira/comparacao").param("de", "2026-06").param("ate", "2026-09");
            mvc.perform(hist)
                    .andExpect(jsonPath("$.comparacao.codigosComparaveis").value(43));
            mvc.perform(get(ROTA + "/conciliacao/2026-10")).andExpect(status().isNotFound());
            var codigos = mxrf.codigosParaRadar(SET, 1, ConciliacaoMxrfAmostra.SHA_FII);
            assertThat(codigos).hasSize(46).doesNotContainKey(38506);
            assertThat(codigos.get(38594).codigo()).isEqualTo("24F2269312");
            assertThat(codigos.get(38488).codigo()).isEqualTo("24F2269311");
            mvc.perform(get(ROTA + "/radar-credito").param("dataReferencia", SET.toString()))
                    .andExpect(jsonPath("$.cobertura.posicoesLigadas").value(46));
            var pdfEvento = Files.readAllBytes(fontes.resolve("1416270.pdf"));
            var documento = new ArquivoBaixado(
                    1416270L,
                    URI.create("https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1416270"),
                    pdfEvento,
                    Formato.PDF,
                    CsvCvm.sha256(pdfEvento),
                    AGORA);
            eventos.arquivar(documento);
            eventos.registrar(
                    "23I1696564",
                    SET.withDayOfMonth(1),
                    new EventosCreditoFiiPapel.Declaracao(
                            EventosCreditoFiiPapel.Categoria.RENEGOCIACAO,
                            LocalDate.of(2027, 1, 8),
                            EventosCreditoFiiPapel.Natureza.PREVISTO,
                            EventosCreditoFiiPapel.Escopo.EMISSAO,
                            null),
                    new EventosCreditoFiiPapel.Trecho(
                            1, "Repactuação. Autorizar a alteração de determinados termos e condições dos CRI"),
                    documento);
            var eventoAtivo = get("/api/fundos/papel/radar-credito/ativos/23I1696564/eventos");
            mvc.perform(eventoAtivo)
                    .andExpect(jsonPath("$.totalEventos").value(1))
                    .andExpect(
                            jsonPath("$.eventos[0].evento.declaracao.natureza").value("PREVISTO"))
                    .andExpect(jsonPath("$.eventos[0].posicoesTrimestrais").isEmpty());
            mvc.perform(get(ROTA + "/radar-credito/eventos").param("dataReferencia", SET.toString()))
                    .andExpect(jsonPath("$.totalEventos").value(0));
            // Adulteração de bytes mantendo o hash registrado: o antigo gate aceitava.
            byte[] pdf = Files.readAllBytes(fontes.resolve("1367646.pdf"));
            byte[] pdfAdulterado = pdf.clone();
            pdfAdulterado[pdfAdulterado.length - 1] ^= 1;
            banco.update("update documento_fundosnet set arquivo=? where id=1367646", pdfAdulterado);
            assertThat(mxrf.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            banco.update("update documento_fundosnet set arquivo=? where id=1367646", pdf);
            assertThat(mxrf.consultar(setembro).situacao()).isEqualTo("REVISADO");
            // Troca de registro CSV ou valor adulterado não pode alimentar radar.
            banco.update(
                    "update ativo_trimestral_fii set registro_csv=999999 where cnpj_classe=? and data_referencia=? and"
                            + " registro_csv=38594",
                    CNPJ,
                    SET);
            assertThat(mxrf.codigosParaRadar(SET, 1, ConciliacaoMxrfAmostra.SHA_FII))
                    .isEmpty();
            banco.update(
                    "update ativo_trimestral_fii set registro_csv=38594 where cnpj_classe=? and data_referencia=? and"
                            + " registro_csv=999999",
                    CNPJ,
                    SET);
            banco.update(
                    "update ativo_trimestral_fii set valor=valor+1 where cnpj_classe=? and data_referencia=? and"
                            + " registro_csv=38594",
                    CNPJ,
                    SET);
            assertThat(mxrf.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            banco.update(
                    "update ativo_trimestral_fii set valor=valor-1 where cnpj_classe=? and data_referencia=? and"
                            + " registro_csv=38594",
                    CNPJ,
                    SET);
            var urlCri = InformeCriCvm.fonte(2026).toString();
            banco.update(
                    "update radar_cri_lote set fonte_url='https://example.invalid' where competencia=?",
                    SET.withDayOfMonth(1));
            assertThat(mxrf.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            banco.update("update radar_cri_lote set fonte_url=? where competencia=?", urlCri, SET.withDayOfMonth(1));
            // Registro de prova CRI alterado, sem trocar metadados de hash do lote.
            banco.update(
                    "update radar_cri_classe set codigo_cetip='24F2269310' where competencia=? and"
                            + " registro_classe=27467",
                    SET.withDayOfMonth(1));
            assertThat(mxrf.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            banco.update(
                    "update radar_cri_classe set codigo_cetip='24F2269312' where competencia=? and"
                            + " registro_classe=27467",
                    SET.withDayOfMonth(1));
            assertThat(mxrf.consultar(setembro).situacao()).isEqualTo("REVISADO");
            // Observação de fonte CRI sem alterar o ZIP arquivado: a aprovação de setembro se torna
            // indisponível e o evento conserva apenas a referência documental, sem o trecho ou declaração.
            var mes = SET.withDayOfMonth(1);
            cri.observarFalha(InformeCriCvm.Tipo.CRI, mes, InformeCriCvm.fonte(2026), "fe".repeat(32), AGORA);
            assertThat(mxrf.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            assertThat(mxrf.consultar(junho).situacao()).isEqualTo("REVISADO");
            assertThat(mxrf.codigosParaRadar(SET, 1, ConciliacaoMxrfAmostra.SHA_FII))
                    .isEmpty();
            mvc.perform(get(ROTA + "/radar-credito").param("dataReferencia", SET.toString()))
                    .andExpect(jsonPath("$.cobertura.posicoesLigadas").value(0));
            mvc.perform(eventoAtivo)
                    .andExpect(
                            jsonPath("$.eventos[0].evento.identidadeContestada").value(true))
                    .andExpect(jsonPath("$.eventos[0].evento.declaracao").doesNotExist());
            var replay = new InformeCriCvm().ler(criZip, mes, AGORA);
            Boolean novaCarga = tx.execute(s -> cri.gravar(replay));
            assertThat(novaCarga).isFalse();
            assertThat(mxrf.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            // Limpeza EXCLUSIVAMENTE no schema de teste para o caso independente de conflito FII abaixo.
            banco.update("delete from radar_fonte_observacao where tipo='CRI' and competencia=?", mes);
            assertThat(mxrf.consultar(setembro).situacao()).isEqualTo("REVISADO");
            var antes = banco.queryForList("select * from informe_trimestral_fii order by data_referencia,versao");
            // A versão v2 observada não entra porque dezembro está ausente no arquivo.
            Files.write(arquivoZip, alterar(zip, true));
            assertThatThrownBy(() -> comando.run(recorte(dir, "2026-09", "2026-12")))
                    .hasMessageContaining("MXRF11 2026");
            assertThat(banco.queryForList("select * from informe_trimestral_fii order by data_referencia,versao"))
                    .isEqualTo(antes);
            assertThat(mxrf.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            assertThat(mxrf.consultar(junho).situacao()).isEqualTo("REVISADO");
            // Reset exclusivamente no schema descartável para reproduzir conflito de mesma versão.
            banco.update("delete from manifesto_coleta_fii where resultado='PAR_INCOMPLETO'");
            Files.write(arquivoZip, alterar(zip, false));
            assertThatThrownBy(() -> comando.run(set)).hasMessageContaining("MXRF11 2026");
            assertThat(banco.queryForList("select * from informe_trimestral_fii order by data_referencia,versao"))
                    .isEqualTo(antes);
            assertThat(mxrf.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            Files.write(arquivoZip, zip);
            comando.run(set);
            mvc.perform(hist)
                    .andExpect(jsonPath("$.de.situacao").value("REVISADO"))
                    .andExpect(jsonPath("$.ate.situacao").value(BLOQUEADO))
                    .andExpect(jsonPath("$.comparacao").doesNotExist());
            mvc.perform(get(ROTA + "/radar-credito").param("dataReferencia", SET.toString()))
                    .andExpect(jsonPath("$.cobertura.posicoesLigadas").value(0));
            mvc.perform(eventoAtivo).andExpect(jsonPath("$.totalEventos").value(1));
            assertThat(mxrf.codigosParaRadar(SET, 1, ConciliacaoMxrfAmostra.SHA_FII))
                    .isEmpty();
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> mxrf.revisar(
                            setembro,
                            setembro.shaSnapshot(),
                            ConciliacaoMxrfAmostra.SHA_FII,
                            setembro.shaRelatorio(),
                            ConciliacaoMxrfAmostra.SHA_CRI,
                            "Parecer sintético que não resolve conflito da fonte",
                            AGORA)))
                    .isInstanceOf(IllegalStateException.class);
            // Reset da aprovação de junho exclusivamente nesta fixture, para provar que a FK de snapshot
            // pendente também sobrevive à troca de fonte sem permitir futura aprovação automática.
            banco.update(
                    """
                    delete from conciliacao_mxrf_revisao where snapshot_id in
                      (select id from conciliacao_mxrf_snapshot where data_referencia=?)
                    """,
                    junho.referencia());
            assertThat(mxrf.consultar(junho).situacao()).isEqualTo("PENDENTE_REVISAO");
            var snapshots = banco.queryForList("select * from conciliacao_mxrf_snapshot order by id");
            var revisoes = banco.queryForList("select * from conciliacao_mxrf_revisao order by snapshot_id");
            var mesJunho = junho.referencia().withDayOfMonth(1);
            var substituto = VigenciaSecuritizacaoPgTest.alterar(criZip, InformeCriCvm.Tipo.CRI, mesJunho);
            var novoLote = new InformeCriCvm().ler(substituto, mesJunho, AGORA);
            assertThatThrownBy(() -> tx.executeWithoutResult(st -> cri.gravar(novoLote)))
                    .hasMessageContaining("outro ZIP");
            var revisarFonte = VigenciaSecuritizacaoPgTest.proxy(
                    new RevisaoFonteSecuritizacao(banco, cri), tm, RevisaoFonteSecuritizacao.class);
            long observacao =
                    revisarFonte.ultima(InformeCriCvm.Tipo.CRI, mesJunho).id();
            revisarFonte.aplicar(
                    new RevisaoFonteSecuritizacao.Pedido(
                            RevisaoFonteSecuritizacao.Acao.SUBSTITUIR,
                            InformeCriCvm.Tipo.CRI,
                            mesJunho,
                            observacao,
                            CsvCvm.sha256(criZip),
                            novoLote.sha256(),
                            "Parecer sintético somente da fixture."),
                    substituto,
                    AGORA);
            assertThat(VigenciaSecuritizacao.situacao(banco, InformeCriCvm.Tipo.CRI, mesJunho))
                    .isEqualTo(VigenciaSecuritizacao.Situacao.VIGENTE);
            assertThat(mxrf.consultar(junho).situacao()).isEqualTo(BLOQUEADO);
            assertThat(mxrf.consultar(setembro).situacao()).isEqualTo(BLOQUEADO);
            assertThat(banco.queryForList("select * from conciliacao_mxrf_snapshot order by id"))
                    .isEqualTo(snapshots);
            assertThat(banco.queryForList("select * from conciliacao_mxrf_revisao order by snapshot_id"))
                    .isEqualTo(revisoes);
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    private static DefaultApplicationArguments recorte(Path dir, String... competencias) {
        var args = new java.util.ArrayList<>(List.of(
                "--fiis-papel.ticker=MXRF11", "--fiis-papel.periodicidade=trimestral", "--fiis-papel.dir=" + dir));
        for (var c : competencias) args.add("--fiis-papel.competencia=" + c);
        return new DefaultApplicationArguments(args.toArray(String[]::new));
    }

    private static byte[] alterar(byte[] zip, boolean retificar) throws Exception {
        var out = new ByteArrayOutputStream();
        boolean alterado = false;
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip));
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
                    for (int i = 1; i < linhas.length; i++) {
                        var c = linhas[i].split(";", -1);
                        if (c.length == colunas.size()
                                && CsvCvm.digitos(c[cnpj]).equals(CNPJ)
                                && SET.toString().equals(c[data])) {
                            if (retificar) c[versao] = "2";
                            else
                                c[valor] = new java.math.BigDecimal(c[valor])
                                        .add(java.math.BigDecimal.ONE)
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
