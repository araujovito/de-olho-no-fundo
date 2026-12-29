package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.fundosnet.*;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.time.*;
import java.util.List;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

class ColetarRelatoriosFiiPapelTest {
    static final LocalDate DATA = LocalDate.of(2026, 9, 30);
    static final Instant AGORA = Instant.parse("2026-12-28T20:00:00Z");
    static final String CNPJ = ColetarRelatoriosFiiPapel.CNPJ;
    static final String NOME = "KINEA RENDIMENTOS IMOBILIÁRIOS FUNDO DE INVESTIMENTO IMOBILIÁRIO";

    private final ClienteFundosNet cliente = mock(ClienteFundosNet.class);
    private final RelatoriosFiiPapelGuardados guardados = mock(RelatoriosFiiPapelGuardados.class);
    private final ConciliacoesFiiPapelGravadas conciliacoes = mock(ConciliacoesFiiPapelGravadas.class);
    private final ColetarRelatoriosFiiPapel coletor = new ColetarRelatoriosFiiPapel(cliente, guardados, conciliacoes);

    @Test
    void maiorVersaoAtivaDataExataEConciliaSomenteQuandoSolicitado() throws Exception {
        var antiga = listado(101, 1, "IC");
        var atual = listado(102, 2, "AC");
        var cancelada = listado(103, 3, "CC");
        var outraData = documento(104, 3, "AC", "29/09/2026", YearMonth.from(DATA), NOME);
        var apenasMes = documento(105, 4, "AC", "09/2026", YearMonth.from(DATA), NOME);
        when(cliente.listar(CNPJ)).thenReturn(List.of(antiga, atual, cancelada, outraData, apenasMes));
        var arquivo = arquivo(atual.id(), pdfCapa("KNCR11 16.706.958/0001-32 COTA PATRIMONIAL EM 30/09/26"));
        when(cliente.baixar(atual.id())).thenReturn(arquivo);
        when(guardados.guardar(atual, arquivo)).thenReturn(ArquivosFundosNet.Guarda.NOVO);
        var r = coletor.importarKncr(List.of(DATA), false, AGORA);
        assertThat(r).singleElement().satisfies(x -> {
            assertThat(x.documentoId()).isEqualTo(atual.id());
            assertThat(x.versao()).isEqualTo(2);
            assertThat(x.sha256()).isEqualTo(arquivo.sha256());
            assertThat(x.conciliacao()).isEmpty();
        });
        verify(guardados).atualizarInativos(List.of(antiga, cancelada));
        verify(cliente).baixar(atual.id());
        verify(cliente, never()).baixar(antiga.id());
        verify(cliente, never()).baixar(cancelada.id());
        verify(cliente, never()).baixar(outraData.id());
        verify(cliente, never()).baixar(apenasMes.id());
        verifyNoInteractions(conciliacoes);

        var gravacao = new ConciliacoesFiiPapelGravadas.Gravacao(250, 1, true, "hash-de-teste");
        when(conciliacoes.gravarKncr(DATA, atual.id(), AGORA)).thenReturn(gravacao);
        assertThat(coletor.importarKncr(List.of(DATA), true, AGORA))
                .singleElement()
                .satisfies(x -> assertThat(x.conciliacao()).contains(gravacao));
    }

    @Test
    void falhaDaVersaoVigenteNaoBaixaAnteriorNemGrava() throws Exception {
        var antiga = listado(101, 1, "AC");
        var atual = listado(102, 2, "AC");
        when(cliente.listar(CNPJ)).thenReturn(List.of(antiga, atual));
        when(cliente.baixar(atual.id())).thenThrow(new IOException("download falhou"));
        assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), true, AGORA))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("falhou");
        verify(cliente, never()).baixar(antiga.id());
        verify(guardados, never()).guardar(any(), any());
        verifyNoInteractions(conciliacoes);
    }

    @Test
    void inativosOuVersaoEmpatadaOuIdentidadeErradaNaoBaixam() throws Exception {
        when(cliente.listar(CNPJ)).thenReturn(List.of(listado(101, 1, "IC"), listado(102, 2, "CC")));
        assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), false, AGORA))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Sem relatório");
        when(cliente.listar(CNPJ)).thenReturn(List.of(listado(103, 2, "AC"), listado(104, 2, "AC")));
        assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), false, AGORA))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ambígua");
        when(cliente.listar(CNPJ))
                .thenReturn(List.of(documento(
                        105,
                        2,
                        "AC",
                        "30/09/2026",
                        YearMonth.from(DATA),
                        "KINEA SECURITIES FUNDO DE INVESTIMENTO IMOBILIÁRIO")));
        assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), false, AGORA))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("não confirmam");
        verify(cliente, never()).baixar(anyLong());
        verify(guardados, never()).guardar(any(), any());
    }

    @Test
    void recusaCapaIncorretaHashDivergenciaeSemInformeVigente() throws Exception {
        var atual = listado(102, 2, "AC");
        when(cliente.listar(CNPJ)).thenReturn(List.of(atual));
        var outro = arquivo(atual.id(), pdfCapa("KNSC11 35.864.448/0001-38 COTA PATRIMONIAL EM 30/09/26"));
        when(cliente.baixar(atual.id())).thenReturn(outro);
        assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), true, AGORA))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("Capa");
        var correto = arquivo(atual.id(), pdfCapa("KNCR11 16.706.958/0001-32 COTA PATRIMONIAL EM 30/09/26"));
        when(cliente.baixar(atual.id()))
                .thenReturn(new ArquivoBaixado(
                        correto.id(), correto.fonte(), correto.conteudo(), Formato.PDF, "0".repeat(64), AGORA));
        assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), true, AGORA))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SHA-256");
        verify(guardados, never()).guardar(any(), any());
        verifyNoInteractions(conciliacoes);
        when(cliente.baixar(atual.id())).thenReturn(correto);
        when(guardados.guardar(atual, correto)).thenReturn(ArquivosFundosNet.Guarda.DIVERGENTE);
        assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), true, AGORA))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("divergente");
        verifyNoInteractions(conciliacoes);
        when(guardados.guardar(atual, correto)).thenReturn(ArquivosFundosNet.Guarda.IDENTICO);
        when(conciliacoes.gravarKncr(DATA, atual.id(), AGORA))
                .thenThrow(new IllegalStateException("Sem informe trimestral"));
        assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), true, AGORA))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PDF 102 guardado")
                .hasMessageContaining("Sem informe trimestral");
    }

    @Test
    void listagemInterrompidaNaoViraAusenciaNemDisparaDownload() throws Exception {
        when(cliente.listar(CNPJ)).thenThrow(new IOException("listagem incompleta"));
        assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA), true, AGORA))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("listagem incompleta");
        verify(cliente, never()).baixar(anyLong());
        verifyNoInteractions(guardados, conciliacoes);
    }

    @Test
    void entradaExigeTickerDataExataEFlagExplicita() throws Exception {
        var entrada = new ImportarRelatoriosFiiPapel(coletor);
        assertThatThrownBy(() -> entrada.run(
                        new DefaultApplicationArguments("--fundo.ticker=MXRF11", "--fundo.data-referencia=2026-09-30")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> entrada.run(new DefaultApplicationArguments("--fundo.ticker=KNCR11")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> entrada.run(
                        new DefaultApplicationArguments("--fundo.ticker=KNCR11", "--fundo.data-referencia=2026-08-31")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> entrada.run(new DefaultApplicationArguments(
                        "--fundo.ticker=KNCR11",
                        "--fundo.data-referencia=2026-09-30",
                        "--fundo.conciliar-fii-papel=typo")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> coletor.importarKncr(List.of(DATA, DATA), false, AGORA))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(cliente, guardados, conciliacoes);
    }

    static DocumentoListado listado(long id, int versao, String status) {
        return documento(id, versao, status, "30/09/2026", YearMonth.from(DATA), NOME);
    }

    static DocumentoListado documento(
            long id, int versao, String status, String referencia, YearMonth competencia, String nome) {
        return new DocumentoListado(
                id,
                "Relatórios",
                TipoColetado.RELATORIO_GERENCIAL.rotulo(),
                referencia,
                competencia,
                DATA.plusDays(10).atStartOfDay().atOffset(ZoneOffset.UTC),
                versao,
                status,
                nome);
    }

    static ArquivoBaixado arquivo(long id, byte[] bytes) {
        return new ArquivoBaixado(
                id,
                URI.create("https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=" + id),
                bytes,
                Formato.PDF,
                CsvCvm.sha256(bytes),
                AGORA);
    }

    private static byte[] pdfCapa(String texto) throws IOException {
        try (var doc = new PDDocument();
                var saida = new ByteArrayOutputStream()) {
            var page = new PDPage();
            doc.addPage(page);
            try (var cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 9);
                cs.newLineAtOffset(25, 700);
                cs.showText(texto);
                cs.endText();
            }
            doc.save(saida);
            return saida.toByteArray();
        }
    }
}
