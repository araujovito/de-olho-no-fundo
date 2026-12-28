package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import br.dev.deolho.fundo.fundosnet.Formato;
import br.dev.deolho.fundo.fundosnet.TipoColetado;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

class ConciliacoesFiiPapelGravadasTest {
    private static final String KNCR = "16706958000132";
    private static final LocalDate DATA = LocalDate.of(2026, 9, 30);
    private static final Instant COLETA = Instant.parse("2026-12-28T20:00:00Z");
    private static final long DOCUMENTO = 1345792L; // relatório público de setembro, versão 1

    @Test
    void rejeitaDataMensalOuDocumentoInvalidoAntesDoBanco() {
        var gravador = new ConciliacoesFiiPapelGravadas(null, null);
        assertThatThrownBy(() -> gravador.gravarKncr(LocalDate.of(2026, 10, 31), DOCUMENTO, COLETA))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("trimestral");
        assertThatThrownBy(() -> gravador.gravarKncr(DATA, 0, COLETA))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("inválido");
    }

    @Test
    void guardaSnapshotsComFontesHistoricoLacunasERecusaFontesIncompletas() throws Exception {
        var url = System.getenv("FUNDO_PG_TEST_URL");
        var cvmDir = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        var pdfDir = System.getenv("FUNDO_FIXTURE_KINEA_DIR");
        assumeTrue(url != null && cvmDir != null && pdfDir != null, "PostgreSQL e ZIP/PDF oficiais opcionais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var schema = "fii_conc_teste_" + Long.toUnsignedString(System.nanoTime());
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
            var cvm = new InformeFiiCvm()
                    .lerTrimestralFundo(
                            Files.readAllBytes(Path.of(cvmDir, "inf_trimestral_fii_2026.zip")), 2026, COLETA, KNCR);
            var pdf = Files.readAllBytes(Path.of(pdfDir, DOCUMENTO + ".pdf"));
            var shaPdf = CsvCvm.sha256(pdf);
            var fontes = new ArquivosFundosNet(banco);
            var servico = new InformesFiiPapel(banco);
            var gravador =
                    new ConciliacoesFiiPapelGravadas(banco, new ConciliarFiiPapel(new ExtratorRelatorioGerencial()));
            tx.executeWithoutResult(s -> {
                servico.gravarTrimestral("KNCR11", cvm);
                guardar(fontes, KNCR, DOCUMENTO, DATA, 1, "AC", pdf);
            });

            var primeira = tx.execute(s -> gravador.gravarKncr(DATA, DOCUMENTO, COLETA));
            assertThat(primeira.nova()).isTrue();
            assertThat(primeira.versao()).isEqualTo(1);
            var repetida = tx.execute(s -> gravador.gravarKncr(DATA, DOCUMENTO, COLETA.plusSeconds(10)));
            assertThat(repetida.nova()).isFalse();
            assertThat(repetida.id()).isEqualTo(primeira.id());
            assertThat(contagem(banco)).isEqualTo(1);
            var row = banco.queryForMap("select * from conciliacao_fii_papel_versao where id=?", primeira.id());
            var payload = (String) row.get("resultado_json");
            assertThat(CsvCvm.sha256(payload.getBytes(StandardCharsets.UTF_8))).isEqualTo(primeira.conteudoSha256());
            assertThat(row.get("sha256_relatorio")).isEqualTo(shaPdf);
            assertThat(row.get("sha256_informe")).isEqualTo(cvm.sha256());
            assertThat(row.get("cnpj_classe")).isEqualTo(KNCR);
            assertThat(row.get("apto_publicacao")).isEqualTo(false);
            assertThat(row.get("linhas_agrupadas")).isEqualTo(2);
            assertThat((BigDecimal) row.get("fracao_informe_ligada")).isEqualByComparingTo("0.9671010816025099");
            var json = new ObjectMapper().readTree(payload);
            var resultado = json.path("resultado");
            assertThat(resultado.path("conciliacao").path("grupos").isArray()).isTrue();
            assertThat(resultado.path("conciliacao").path("lotesSemLinha").isArray())
                    .isTrue();
            assertThat(resultado.path("linhasAgrupadas").size()).isEqualTo(2);
            assertThat(resultado.path("verificacoes").size()).isPositive();
            assertThat(resultado.path("relatorio").path("idFundosNet").longValue())
                    .isEqualTo(DOCUMENTO);

            // Fontes do teste abaixo são sintetizadas deliberadamente; nunca representam um documento real novo da
            // CVM/FNET.
            long idFicticioOutraClasse = 999000001L;
            guardar(fontes, "35864448000138", idFicticioOutraClasse, DATA, 2, "AC", pdf);
            assertThatThrownBy(() -> tx.execute(s -> gravador.gravarKncr(DATA, idFicticioOutraClasse, COLETA)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("outro fundo");
            assertThat(contagem(banco)).isEqualTo(1);

            long idFicticioNovo = 999000002L;
            guardar(fontes, KNCR, idFicticioNovo, DATA, 2, "AC", pdf);
            // Uma nova versão ativa torna a anterior obsoleta, sem apagar o histórico persistido.
            assertThatThrownBy(() -> tx.execute(s -> gravador.gravarKncr(DATA, DOCUMENTO, COLETA)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("vigente");
            // Uma falha do fluxo que chamou o gravador desfaz a inserção completa.
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
                        assertThat(gravador.gravarKncr(DATA, idFicticioNovo, COLETA.plusSeconds(20))
                                        .nova())
                                .isTrue();
                        throw new IllegalStateException("rollback deliberado de teste");
                    }))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("rollback deliberado");
            assertThat(contagem(banco)).isEqualTo(1);
            var segunda = tx.execute(s -> gravador.gravarKncr(DATA, idFicticioNovo, COLETA.plusSeconds(20)));
            assertThat(segunda.nova()).isTrue();
            assertThat(segunda.versao()).isEqualTo(2);
            assertThat(segunda.conteudoSha256()).isNotEqualTo(primeira.conteudoSha256());
            assertThat(banco.queryForObject(
                            "select resultado_json from conciliacao_fii_papel_versao where id=?",
                            String.class,
                            primeira.id()))
                    .isEqualTo(payload);

            // A versão mais nova da CVM foi guardada sem nenhuma posição. Não recuar para a versão 1.
            var trimestre = cvm.trimestres().stream()
                    .filter(x -> x.dataReferencia().equals(DATA))
                    .max(java.util.Comparator.comparingInt(InformeFiiCvm.TrimestreFii::versao))
                    .orElseThrow();
            var incompleto = new InformeFiiCvm.TrimestreFii(
                    DATA, trimestre.versao() + 1, trimestre.entrega().plusDays(1), trimestre.nome(), List.of());
            var retificacao = new InformeFiiCvm.LoteTrimestral(
                    KNCR, List.of(incompleto), cvm.fonte(), cvm.arquivos(), cvm.sha256(), COLETA);
            tx.executeWithoutResult(s -> servico.gravarTrimestral("KNCR11", retificacao));
            assertThatThrownBy(() -> tx.execute(s -> gravador.gravarKncr(DATA, idFicticioNovo, COLETA)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("incompleto");
            assertThat(contagem(banco)).isEqualTo(2);

            // Mesmo SQL direto não pode marcar o piloto como público antes de migração/revisão.
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> banco.update(
                            "update conciliacao_fii_papel_versao set apto_publicacao=true where id=?", segunda.id())))
                    .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
            assertThat(banco.queryForObject(
                            "select count(*) from conciliacao_fii_papel_versao where apto_publicacao", Integer.class))
                    .isZero();
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    private static int contagem(JdbcTemplate banco) {
        return banco.queryForObject("select count(*) from conciliacao_fii_papel_versao", Integer.class);
    }

    /** Metadados mínimos de teste, para verificar o contrato de persistência; não consulta nem simula listagem oficial. */
    private static void guardar(
            ArquivosFundosNet arquivos, String classe, long id, LocalDate data, int versao, String status, byte[] pdf) {
        var documento = new DocumentoListado(
                id,
                "Relatórios",
                TipoColetado.RELATORIO_GERENCIAL.rotulo(),
                data.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu")),
                YearMonth.from(data),
                data.plusDays(10).atStartOfDay().atOffset(ZoneOffset.UTC),
                versao,
                status,
                "Amostra de teste");
        var arquivo = new ArquivoBaixado(
                id,
                URI.create("https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=" + id),
                pdf,
                Formato.PDF,
                CsvCvm.sha256(pdf),
                COLETA);
        arquivos.guardar(classe, documento, arquivo);
    }
}
