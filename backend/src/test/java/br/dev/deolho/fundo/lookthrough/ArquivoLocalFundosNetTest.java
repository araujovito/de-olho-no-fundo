package br.dev.deolho.fundo.lookthrough;

import static br.dev.deolho.fundo.lookthrough.FonteFalsa.cda;
import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.fundosnet.FormatoInesperado;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArquivoLocalFundosNetTest {
    static final String FUNDO = "61080311000100";
    static final YearMonth SET = YearMonth.of(2026, 9);
    static final String XML = "<?xml version=\"1.0\"?><DOC_ARQ xmlns=\"urn:cda\"/>";

    @TempDir
    Path dir;

    @Test
    void guardaArquivoEManifestoENuncaBaixaOMesmoIdDuasVezes() throws Exception {
        var fonte = new FonteFalsa()
                .fundo(FUNDO, cda(10, SET, 1, "AC", "2026-10-14T12:00-03:00"))
                .arquivo(10, XML);
        var arquivo = new ArquivoLocalFundosNet(dir, fonte);
        var documento = arquivo.documentos(FUNDO).getFirst();

        var registro = arquivo.guardar(FUNDO, documento);

        assertThat(registro.arquivo()).isEqualTo(FUNDO + "/10.xml");
        assertThat(registro.sha256()).isEqualTo("sha-10");
        assertThat(registro.bytes()).isEqualTo(XML.length());
        assertThat(registro.competencia()).isEqualTo(SET);
        assertThat(registro.dataReferencia()).isEqualTo("09/2026");
        assertThat(registro.coletadoEm()).isEqualTo("2026-12-05T12:00:00Z");
        assertThat(Files.readString(dir.resolve(FUNDO + "/10.xml"))).isEqualTo(XML);
        assertThat(Files.exists(dir.resolve(FUNDO + "/10.xml.parcial"))).isFalse();
        assertThat(arquivo.downloads()).isEqualTo(1);
        assertThat(arquivo.listagens()).isEqualTo(1);

        assertThat(arquivo.guardar(FUNDO, documento)).isEqualTo(registro);
        // outra execução: lê o manifesto e a listagem guardada, sem rede
        var outra = new ArquivoLocalFundosNet(dir, fonte);
        assertThat(outra.documentos(FUNDO)).hasSize(1);
        assertThat(outra.guardar(FUNDO, documento)).isEqualTo(registro);
        assertThat(outra.registros()).containsExactly(registro);
        assertThat(outra.downloads()).isZero();
        assertThat(outra.listagens()).isZero();
        assertThat(fonte.baixados).containsExactly(10L);
        assertThat(fonte.listados).containsExactly(FUNDO);
        assertThat(outra.caminho(registro)).isEqualTo(dir.resolve(FUNDO + "/10.xml"));
        assertThat(outra.raiz()).isEqualTo(dir);

        var manifesto = Files.readAllLines(dir.resolve("manifesto.tsv"));
        assertThat(manifesto).hasSize(2);
        assertThat(manifesto.getFirst()).isEqualTo(ArquivoLocalFundosNet.CABECALHO_MANIFESTO);
    }

    @Test
    void listagemGuardadaPreservaOsCampos() throws Exception {
        var original = cda(10, SET, 2, "IC", "2026-10-14T12:00-03:00");
        var semCompetencia = new br.dev.deolho.fundo.fundosnet.DocumentoListado(
                11,
                "Assembleia",
                "AGE",
                "27/11/2026 09:00",
                null,
                OffsetDateTime.parse("2026-12-03T12:46-03:00"),
                1,
                "AC",
                null);
        var fonte = new FonteFalsa().fundo(FUNDO, original, semCompetencia);
        new ArquivoLocalFundosNet(dir, fonte).documentos(FUNDO);

        var lidos = new ArquivoLocalFundosNet(dir, fonte).documentos(FUNDO);

        assertThat(lidos.getFirst())
                .isEqualTo(new br.dev.deolho.fundo.fundosnet.DocumentoListado(
                        10,
                        original.categoria(),
                        original.tipo(),
                        "09/2026",
                        SET,
                        original.dataEntrega(),
                        2,
                        "IC",
                        "FUNDO COM TAB"));
        assertThat(lidos.get(1).competencia()).isNull();
        assertThat(lidos.get(1).descricaoFundo()).isNull();
        assertThat(lidos.get(1).dataReferenciaTexto()).isEqualTo("27/11/2026 09:00");
        assertThat(fonte.listados).hasSize(1);
    }

    @Test
    void campoAusenteNaListagemViraVazio() throws Exception {
        var semCampos = new br.dev.deolho.fundo.fundosnet.DocumentoListado(
                12, null, null, "09/2026", SET, OffsetDateTime.parse("2026-10-14T12:00-03:00"), 1, null, null);
        var fonte = new FonteFalsa().fundo(FUNDO, semCampos);
        new ArquivoLocalFundosNet(dir, fonte).documentos(FUNDO);

        var lido = new ArquivoLocalFundosNet(dir, fonte).documentos(FUNDO).getFirst();
        assertThat(lido.categoria()).isNullOrEmpty();
        assertThat(lido.status()).isNullOrEmpty();
    }

    @Test
    void idNoManifestoComArquivoSumidoParaEmVezDeBaixarDeNovo() throws Exception {
        var fonte = new FonteFalsa()
                .fundo(FUNDO, cda(10, SET, 1, "AC", "2026-10-14T12:00-03:00"))
                .arquivo(10, XML);
        var arquivo = new ArquivoLocalFundosNet(dir, fonte);
        var documento = arquivo.documentos(FUNDO).getFirst();
        arquivo.guardar(FUNDO, documento);
        Files.delete(dir.resolve(FUNDO + "/10.xml"));

        var outra = new ArquivoLocalFundosNet(dir, fonte);
        assertThatIllegalStateException()
                .isThrownBy(() -> outra.guardar(FUNDO, documento))
                .withMessageContaining("sumiu");
        assertThat(fonte.baixados).containsExactly(10L);
    }

    @Test
    void arquivoForaDoManifestoParaAColeta() throws Exception {
        var fonte = new FonteFalsa()
                .fundo(FUNDO, cda(10, SET, 1, "AC", "2026-10-14T12:00-03:00"))
                .arquivo(10, XML);
        Files.createDirectories(dir.resolve(FUNDO));
        Files.writeString(dir.resolve(FUNDO + "/10.xml"), "x");
        var arquivo = new ArquivoLocalFundosNet(dir, fonte);

        assertThatIllegalStateException()
                .isThrownBy(
                        () -> arquivo.guardar(FUNDO, arquivo.documentos(FUNDO).getFirst()))
                .withMessageContaining("fora do manifesto");
        assertThat(fonte.baixados).isEmpty();
    }

    @Test
    void formatoOuIdInesperadoNaoGrava() throws Exception {
        var fonte = new FonteFalsa()
                .fundo(
                        FUNDO,
                        cda(10, SET, 1, "AC", "2026-10-14T12:00-03:00"),
                        FonteFalsa.relatorio(11, SET),
                        FonteFalsa.relatorio(12, SET))
                .arquivo(10, "%PDF-1.4 x")
                .arquivo(11, XML)
                .arquivo(12, "%PDF-1.7 relatório");
        fonte.idTrocado.put(12L, 99L);
        var arquivo = new ArquivoLocalFundosNet(dir, fonte);
        var docs = arquivo.documentos(FUNDO);

        assertThatThrownBy(() -> arquivo.guardar(FUNDO, docs.get(0)))
                .isInstanceOf(FormatoInesperado.class)
                .hasMessageContaining("veio em PDF, esperado XML");
        assertThatThrownBy(() -> arquivo.guardar(FUNDO, docs.get(1)))
                .isInstanceOf(FormatoInesperado.class)
                .hasMessageContaining("veio em XML, esperado PDF");
        assertThatThrownBy(() -> arquivo.guardar(FUNDO, docs.get(2)))
                .isInstanceOf(FormatoInesperado.class)
                .hasMessageContaining("pedido o id 12, veio o 99");
        assertThat(arquivo.registros()).isEmpty();
        assertThat(Files.exists(dir.resolve("manifesto.tsv"))).isFalse();
        assertThat(arquivo.downloads()).isEqualTo(3);
    }

    @Test
    void relatorioViraPdf() throws Exception {
        var fonte = new FonteFalsa().fundo(FUNDO, FonteFalsa.relatorio(11, SET)).arquivo(11, "%PDF-1.7 relatório");
        var arquivo = new ArquivoLocalFundosNet(dir, fonte);

        var registro = arquivo.guardar(FUNDO, arquivo.documentos(FUNDO).getFirst());

        assertThat(registro.arquivo()).isEqualTo(FUNDO + "/11.pdf");
        assertThat(registro.tipo()).isEqualTo("Relatório Gerencial");
    }

    @Test
    void cdaAtivaEscolheAVersaoAtivaMaisAlta() {
        var documentos = List.of(
                cda(1, SET, 1, "IC", "2026-10-01T10:00-03:00"),
                cda(2, SET, 2, "AC", "2026-10-02T10:00-03:00"),
                cda(3, SET, 3, "CC", "2026-10-03T10:00-03:00"),
                cda(4, SET, 2, "AC", "2026-10-04T10:00-03:00"),
                cda(5, SET.minusMonths(3), 9, "AC", "2026-10-05T10:00-03:00"),
                FonteFalsa.relatorio(6, SET));

        assertThat(ArquivoLocalFundosNet.cdaAtiva(documentos, SET))
                .hasValueSatisfying(d -> assertThat(d.id()).isEqualTo(4));
        assertThat(ArquivoLocalFundosNet.cdaAtiva(documentos.subList(0, 3), SET))
                .hasValueSatisfying(d -> assertThat(d.id()).isEqualTo(2));
        assertThat(ArquivoLocalFundosNet.cdaAtiva(documentos, SET.minusMonths(1)))
                .isEmpty();
        assertThat(ArquivoLocalFundosNet.cdaAtiva(List.of(cda(1, SET, 1, "IC", "2026-10-01T10:00-03:00")), SET))
                .isEmpty();
    }

    @Test
    void cnpjForaDoPadraoNaoVaiARede() throws Exception {
        var fonte = new FonteFalsa();
        var arquivo = new ArquivoLocalFundosNet(dir, fonte);
        assertThatIllegalArgumentException().isThrownBy(() -> arquivo.documentos("../etc"));
        assertThat(fonte.listados).isEmpty();
    }

    @Test
    void manifestoOuListagemCorrompidosParam() throws Exception {
        Files.writeString(dir.resolve("manifesto.tsv"), "outro cabeçalho\n");
        assertThatIllegalStateException()
                .isThrownBy(() -> new ArquivoLocalFundosNet(dir, new FonteFalsa()))
                .withMessageContaining("cabeçalho");
        Files.writeString(dir.resolve("manifesto.tsv"), "");
        assertThatIllegalStateException().isThrownBy(() -> new ArquivoLocalFundosNet(dir, new FonteFalsa()));
        var linha = "10\t" + FUNDO
                + "\tComposição da Carteira (CDA)\t09/2026\t2026-09\t1\tAC\t2026-10-14T12:00-03:00\tsha\t5\t2026-12-05T12:00:00Z\t"
                + FUNDO + "/10.xml";
        Files.writeString(
                dir.resolve("manifesto.tsv"),
                ArquivoLocalFundosNet.CABECALHO_MANIFESTO + "\n" + linha + "\n" + linha + "\n");
        assertThatIllegalStateException()
                .isThrownBy(() -> new ArquivoLocalFundosNet(dir, new FonteFalsa()))
                .withMessageContaining("repetido");
        Files.writeString(dir.resolve("manifesto.tsv"), ArquivoLocalFundosNet.CABECALHO_MANIFESTO + "\n" + "1\t2\n");
        assertThatIllegalStateException()
                .isThrownBy(() -> new ArquivoLocalFundosNet(dir, new FonteFalsa()))
                .withMessageContaining("2 colunas");
        Files.writeString(
                dir.resolve("manifesto.tsv"),
                ArquivoLocalFundosNet.CABECALHO_MANIFESTO + "\n" + linha.replace("\t09/2026\t2026-09\t", "\t\t\t")
                        + "\n");
        var semCompetencia = new ArquivoLocalFundosNet(dir, new FonteFalsa())
                .registros()
                .iterator()
                .next();
        assertThat(semCompetencia.competencia()).isNull();
        assertThat(semCompetencia.dataReferencia()).isNull();

        Files.delete(dir.resolve("manifesto.tsv"));
        Files.createDirectories(dir.resolve("listagens"));
        Files.writeString(dir.resolve("listagens/" + FUNDO + ".tsv"), "errado\n", StandardCharsets.UTF_8);
        var arquivo = new ArquivoLocalFundosNet(dir, new FonteFalsa());
        assertThatIllegalStateException()
                .isThrownBy(() -> arquivo.documentos(FUNDO))
                .withMessageContaining("cabeçalho");
        Files.writeString(dir.resolve("listagens/" + FUNDO + ".tsv"), "", StandardCharsets.UTF_8);
        assertThatIllegalStateException().isThrownBy(() -> arquivo.documentos(FUNDO));
        Files.writeString(
                dir.resolve("listagens/" + FUNDO + ".tsv"),
                "id\tcategoria\ttipo\tdata_referencia\tcompetencia\tdata_entrega\tversao\tstatus\tdescricao_fundo\n1\t2\n");
        assertThatIllegalStateException()
                .isThrownBy(() -> arquivo.documentos(FUNDO))
                .withMessageContaining("2 colunas");
    }
}
