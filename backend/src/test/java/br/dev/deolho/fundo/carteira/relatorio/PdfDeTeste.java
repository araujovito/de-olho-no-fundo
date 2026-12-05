package br.dev.deolho.fundo.carteira.relatorio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/**
 * Monta um PDF com texto em posições exatas, para reproduzir num teste as armadilhas de layout encontradas
 * nos relatórios reais. Coordenadas como o extrator as vê: origem no canto superior esquerdo, y na linha de base.
 */
public final class PdfDeTeste {
    private record Texto(int pagina, float x, float base, float fonte, String texto) {}

    private final List<Texto> textos = new ArrayList<>();
    private int pagina = 0;

    public PdfDeTeste novaPagina() {
        pagina++;
        return this;
    }

    public PdfDeTeste em(float x, float base, float fonte, String texto) {
        if (pagina == 0) novaPagina();
        textos.add(new Texto(pagina, x, base, fonte, texto));
        return this;
    }

    /** Uma linha com várias células: pares (x, texto) na mesma linha de base e fonte. */
    public PdfDeTeste linha(float base, float fonte, Object... xTexto) {
        for (int i = 0; i < xTexto.length; i += 2)
            em(((Number) xTexto[i]).floatValue(), base, fonte, (String) xTexto[i + 1]);
        return this;
    }

    public byte[] bytes() {
        try (var doc = new PDDocument();
                var saida = new ByteArrayOutputStream()) {
            var fonte = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (int p = 1; p <= pagina; p++) {
                var pag = new PDPage(PDRectangle.A4);
                doc.addPage(pag);
                float altura = pag.getMediaBox().getHeight();
                try (var cs = new PDPageContentStream(doc, pag)) {
                    for (var t : textos) {
                        if (t.pagina() != p) continue;
                        cs.beginText();
                        cs.setFont(fonte, t.fonte());
                        cs.newLineAtOffset(t.x(), altura - t.base());
                        cs.showText(t.texto());
                        cs.endText();
                    }
                }
            }
            doc.save(saida);
            return saida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
