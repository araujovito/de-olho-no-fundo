package br.dev.deolho.fundo.alerta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.relatorio.PdfDeTeste;
import br.dev.deolho.fundo.fundosnet.Formato;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class TextoDoDocumentoTest {
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");
    /** Marca de ordem de bytes e espaço sem quebra, escritos pelo código para ficarem visíveis no fonte. */
    private static final char BOM = (char) 0xFEFF;

    private static final char NBSP = (char) 0x00A0;

    @Test
    void pdfViraTextoComEspacosNormalizados() throws Exception {
        var pdf = new PdfDeTeste()
                .em(50, 100, 10, "Fato Relevante")
                .em(50, 130, 10, "Comunicação aos titulares do CRA022007KK")
                .novaPagina()
                .em(50, 100, 10, "Página dois")
                .bytes();
        var texto = TextoDoDocumento.extrair(pdf, Formato.PDF);
        assertThat(texto).isEqualTo("Fato Relevante Comunicação aos titulares do CRA022007KK Página dois");
    }

    @Test
    void pdfInvalidoFalhaAlto() {
        assertThatThrownBy(() ->
                        TextoDoDocumento.extrair("%PDF-1.7 quebrado".getBytes(StandardCharsets.US_ASCII), Formato.PDF))
                .isInstanceOf(IOException.class);
    }

    @Test
    void xmlMantemAsMarcacoesEUsaOEncodingDeclarado() throws Exception {
        var xml = "<?xml version=\"1.0\" encoding=\"Windows-1252\"?>\n<Doc>\n\t<Situacao>Em atraso</Situacao>\n"
                + "\t<Nome>SECURITIZAÇÃO</Nome></Doc>";
        var texto = TextoDoDocumento.extrair(xml.getBytes(WINDOWS_1252), Formato.XML);
        assertThat(texto)
                .isEqualTo("<?xml version=\"1.0\" encoding=\"Windows-1252\"?> <Doc> <Situacao>Em atraso</Situacao> "
                        + "<Nome>SECURITIZAÇÃO</Nome></Doc>");
    }

    @Test
    void xmlSemDeclaracaoOuComEncodingDesconhecidoEhUtf8() {
        assertThat(TextoDoDocumento.charsetDoXml("<Doc/>".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo(StandardCharsets.UTF_8);
        assertThat(TextoDoDocumento.charsetDoXml("<?xml version=\"1.0\"?><Doc/>".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo(StandardCharsets.UTF_8);
        assertThat(TextoDoDocumento.charsetDoXml(
                        "<?xml version='1.0' encoding='x-nao-existe'?><Doc/>".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo(StandardCharsets.UTF_8);
        assertThat(TextoDoDocumento.charsetDoXml(
                        "<?xml version='1.0' encoding='iso-8859-1'?><Doc/>".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo(StandardCharsets.ISO_8859_1);
    }

    @Test
    void bomDeUtf8NaoAtrapalhaODeclaradoNemFicaNoTexto() throws Exception {
        var corpo = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Nome>AÇÃO</Nome>".getBytes(StandardCharsets.UTF_8);
        var comBom = new byte[corpo.length + 3];
        comBom[0] = (byte) 0xEF;
        comBom[1] = (byte) 0xBB;
        comBom[2] = (byte) 0xBF;
        System.arraycopy(corpo, 0, comBom, 3, corpo.length);
        assertThat(TextoDoDocumento.charsetDoXml(comBom)).isEqualTo(StandardCharsets.UTF_8);
        assertThat(TextoDoDocumento.extrair(comBom, Formato.XML))
                .startsWith("<?xml")
                .endsWith("<Nome>AÇÃO</Nome>");
    }

    @Test
    void normalizarTiraControlesEEspacosDuros() {
        assertThat(TextoDoDocumento.normalizar(BOM + " a\u0000b" + NBSP + NBSP + "c\r\n\td  "))
                .isEqualTo("a b c d");
    }
}
