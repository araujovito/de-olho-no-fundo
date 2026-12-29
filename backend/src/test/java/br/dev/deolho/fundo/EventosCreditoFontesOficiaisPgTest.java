package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.dev.deolho.fundo.EventosCreditoFiiPapel.Categoria;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Declaracao;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Escopo;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Natureza;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Trecho;
import br.dev.deolho.fundo.InformeCriCvm.Tipo;
import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.ClienteFundosNet;
import br.dev.deolho.fundo.fundosnet.Formato;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class EventosCreditoFontesOficiaisPgTest {
    private static final Instant COLETA = Instant.parse("2026-12-29T10:13:00Z");
    private static final LocalDate SET = LocalDate.parse("2026-09-01");
    private static final String LOT = "CRA023006BT";
    private static final String ATIVO = "/api/fundos/papel/radar-credito/ativos/" + LOT + "/eventos";

    @Test
    void atrasoDeclaradoNaoConfirmaCaloteNemRecebimentoEImagemSemTextoNaoGeraEvento() throws Exception {
        var url = System.getenv("FUNDO_PG_TEST_URL");
        var documentos = System.getenv("FUNDO_FIXTURE_EVENTOS_OFICIAIS_DIR");
        var fontes = System.getenv("FUNDO_FIXTURE_CVM_CRA_DIR");
        assumeTrue(url != null && documentos != null && fontes != null, "PG e fontes oficiais opcionais");
        assertThat(url).matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_teste");
        var schema = "eventos_oficiais_teste_" + Long.toUnsignedString(System.nanoTime());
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
            var cri = new InformesCriGuardados(banco);
            cri.gravar(new InformeCriCvm()
                    .ler(Tipo.CRA, Files.readAllBytes(Path.of(fontes, "inf_mensal_cra_2026.zip")), SET, COLETA));
            var servico = new EventosCreditoFiiPapel(banco, new RadarCreditoFiiPapel(banco, null));
            var mvc = MockMvcBuilders.standaloneSetup(new EventosCreditoFiiPapelController(servico))
                    .build();
            var cliente = Mockito.mock(ClienteFundosNet.class);
            var doc = arquivo(documentos, 1414580, "d857b6da5873b07c43a90f7e88e16fb00af1dc2a687959b21412e0b60c3b7770");
            var sumario =
                    arquivo(documentos, 1418843, "cc6d3ad77156e4996a319e963940782054eb0ab523c086bea88bc350fc77ba1f");
            var ata = arquivo(documentos, 1419245, "304d4760081029415b47f8ea1b4e476ca075a3eb19c93565fd42e918be84d8fa");
            Mockito.when(cliente.baixar(1414580L)).thenReturn(doc);
            var cli = new OperarEventoCreditoFiiPapel(servico, cliente);
            var trecho = "não foram realizados por insuficiência de recursos no Patrimônio Separado";
            var args = new DefaultApplicationArguments(
                    "--radar-evento.acao=registrar",
                    "--radar-evento.codigo=" + LOT,
                    "--radar-evento.competencia-identidade=2026-09",
                    "--radar-evento.documento-id=1414580",
                    "--radar-evento.sha256=" + doc.sha256(),
                    "--radar-evento.pagina=1",
                    "--radar-evento.trecho=" + trecho,
                    "--radar-evento.categoria=ATRASO",
                    "--radar-evento.data-evento=2026-12-15",
                    "--radar-evento.natureza=OCORRIDO",
                    "--radar-evento.escopo=CLASSE");
            cli.run(args);
            cli.run(args);
            mvc.perform(get(ATIVO))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalEventos").value(1))
                    .andExpect(
                            jsonPath("$.eventos[0].evento.declaracao.categoria").value("ATRASO"))
                    .andExpect(jsonPath("$.eventos[0].evento.declaracao.escopo").value("CLASSE"))
                    .andExpect(jsonPath("$.eventos[0].evento.ativo.certificado").value("BRRBRACRA348"))
                    .andExpect(jsonPath("$.eventos[0].posicoesTrimestrais").isEmpty());
            // O sumário oficial confirma repasse em outra página, não a liquidação do saldo do fundo.
            // O gate atual exige código, CNPJ e trecho na MESMA página: não amplia evidência por inferência.
            servico.arquivar(sumario);
            var repasse = new Declaracao(
                    Categoria.PAGAMENTO, LocalDate.parse("2026-12-21"), Natureza.OCORRIDO, Escopo.CLASSE, null);
            assertThatThrownBy(() -> servico.registrar(
                            LOT,
                            SET,
                            repasse,
                            new Trecho(
                                    2,
                                    "Parcela Novembro foi paga pelo Devedor e repassada pela Emissora aos Titulares"
                                            + " dos CRA"),
                            sumario))
                    .hasMessageContaining("Página sem código");
            servico.arquivar(ata);
            assertThatThrownBy(() -> servico.registrar(
                            LOT, SET, repasse, new Trecho(1, "Parcela Novembro foi paga pelo Devedor"), ata))
                    .hasMessageContaining("Página sem código");
            assertThatThrownBy(() -> servico.registrar(
                            LOT,
                            SET,
                            new Declaracao(
                                    Categoria.ATRASO,
                                    LocalDate.parse("2026-12-15"),
                                    Natureza.OCORRIDO,
                                    Escopo.LASTRO,
                                    "Lastro inventado"),
                            new Trecho(1, trecho),
                            doc))
                    .hasMessageContaining("Trecho ou lastro literal");
            mvc.perform(get(ATIVO + "?categoria=PAGAMENTO"))
                    .andExpect(jsonPath("$.totalEventos").value(0))
                    .andExpect(jsonPath("$.lacunas", hasItem("SEM_EVENTO_VIGENTE_VERIFICADO_NO_RECORTE")));
            assertThat(banco.queryForObject("select count(*) from radar_evento_credito", Integer.class))
                    .isEqualTo(1);
            assertThat(banco.queryForObject("select count(*) from radar_evento_fonte", Integer.class))
                    .isEqualTo(3);
        } finally {
            admin.execute("drop schema " + schema + " cascade");
        }
    }

    private static ArquivoBaixado arquivo(String dir, long id, String sha) throws Exception {
        byte[] bytes = Files.readAllBytes(Path.of(dir, id + ".pdf"));
        assertThat(CsvCvm.sha256(bytes)).isEqualTo(sha);
        return new ArquivoBaixado(
                id,
                URI.create("https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=" + id),
                bytes,
                Formato.PDF,
                sha,
                COLETA);
    }
}
