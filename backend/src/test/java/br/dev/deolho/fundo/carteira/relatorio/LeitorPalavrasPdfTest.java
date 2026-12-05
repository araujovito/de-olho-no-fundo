package br.dev.deolho.fundo.carteira.relatorio;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

/**
 * Como o leitor corta as letras em palavras e numera os trechos, direto em {@link LeitorPalavrasPdf#porPagina}. O
 * {@link PdfDeTeste} cobre o layout das tabelas; aqui o PDF controla o espaçamento entre letras (operador {@code Tc}),
 * para reproduzir o ajuste fino entre letras (kerning), o salto para trás da caneta e o vão entre textos.
 *
 * <p>Medidas com Helvetica 10: o PDFBox entrega numa chamada só as letras com vão até cerca de 1,4 pt; acima disso,
 * cada palavra vem numa chamada própria.
 */
class LeitorPalavrasPdfTest {
    private static final PDType1Font HELVETICA = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

    private record Texto(float x, float fonte, float espacamento, String texto) {}

    private final List<Texto> textos = new ArrayList<>();

    private LeitorPalavrasPdfTest texto(float x, float fonte, float espacamento, String texto) {
        textos.add(new Texto(x, fonte, espacamento, texto));
        return this;
    }

    /** Largura do texto em pontos, sem espaçamento extra. */
    private static float largura(String texto, float fonte) throws IOException {
        return HELVETICA.getStringWidth(texto) / 1000 * fonte;
    }

    private List<PalavraPdf> palavras() throws IOException {
        try (var doc = new PDDocument(); var saida = new ByteArrayOutputStream()) {
            var pagina = new PDPage(PDRectangle.A4);
            doc.addPage(pagina);
            try (var cs = new PDPageContentStream(doc, pagina)) {
                for (var t : textos) {
                    cs.beginText();
                    cs.setFont(HELVETICA, t.fonte());
                    cs.setCharacterSpacing(t.espacamento());
                    cs.newLineAtOffset(t.x(), 700);
                    cs.showText(t.texto());
                    cs.endText();
                }
            }
            doc.save(saida);
            return LeitorPalavrasPdf.porPagina(saida.toByteArray()).getFirst();
        }
    }

    @Test
    void letrasQueSeSobrepoemPoucoContinuamAMesmaPalavra() throws IOException {
        // 0,5 pt de sobreposição em fonte 10: abaixo de um quinto da fonte, é ajuste fino entre letras
        assertThat(texto(100, 10, -0.5f, "ABC").palavras()).extracting(PalavraPdf::texto, PalavraPdf::trecho)
                .containsExactly(tuple("ABC", 0));
    }

    @Test
    void saltoParaTrasAbreTrechoNovoACadaLetra() throws IOException {
        // 2,5 pt para trás em fonte 10: a caneta voltou; cada letra é um trecho, numerados na ordem do conteúdo
        assertThat(texto(100, 10, -2.5f, "ABC").palavras()).extracting(PalavraPdf::texto, PalavraPdf::trecho)
                .containsExactly(tuple("A", 0), tuple("B", 1), tuple("C", 2));
    }

    @Test
    void vaoPequenoEntreLetrasNaoSeparaPalavra() throws IOException {
        // 1 pt entre letras em fonte 10: o PDFBox entrega as três juntas, e o vão fica abaixo de um quinto da fonte
        assertThat(texto(100, 10, 1f, "ABC").palavras()).extracting(PalavraPdf::texto).containsExactly("ABC");
    }

    @Test
    void espacoDentroDoTextoSeparaPalavras() throws IOException {
        var palavras = texto(100, 10, 0, "AB CD").palavras();
        assertThat(palavras).extracting(PalavraPdf::texto, PalavraPdf::trecho)
                .containsExactly(tuple("AB", 0), tuple("CD", 0));
        assertThat(palavras.getFirst().x1()).isLessThan(palavras.get(1).x0());
    }

    @Test
    void vaoMaiorQueAFonteAbreTrecho() throws IOException {
        float ab = largura("AB", 10);
        // 9 pt de vão em fonte 10: palavras separadas, mesmo trecho
        assertThat(texto(100, 10, 0, "AB").texto(100 + ab + 9, 10, 0, "CD").palavras())
                .extracting(PalavraPdf::texto, PalavraPdf::trecho).containsExactly(tuple("AB", 0), tuple("CD", 0));
        textos.clear();
        // 11 pt: trecho novo
        assertThat(texto(100, 10, 0, "AB").texto(100 + ab + 11, 10, 0, "CD").palavras())
                .extracting(PalavraPdf::texto, PalavraPdf::trecho).containsExactly(tuple("AB", 0), tuple("CD", 1));
    }

    @Test
    void fonteAbaixoDeUmPontoUsaAAlturaDaLetra() throws IOException {
        // em fonte 0,5 o PDFBox informa tamanho 0 em pontos; vale a altura da letra (0,289 pt na Helvetica)
        float ab = largura("AB", 0.5f);
        var palavras = texto(100, 0.5f, 0, "AB").texto(100 + ab + 0.2f, 0.5f, 0, "CD").palavras();
        assertThat(palavras).extracting(PalavraPdf::texto, PalavraPdf::trecho).containsExactly(tuple("AB", 0), tuple("CD", 0));
        assertThat(palavras).allSatisfy(p -> assertThat(p.tamanhoFonte()).isBetween(0.28f, 0.30f));
        textos.clear();
        assertThat(texto(100, 0.5f, 0, "AB").texto(100 + ab + 0.4f, 0.5f, 0, "CD").palavras())
                .extracting(PalavraPdf::trecho).containsExactly(0, 1);
    }
}
