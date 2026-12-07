package br.dev.deolho.fundo.alerta;

import br.dev.deolho.fundo.fundosnet.Formato;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Locale;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * O texto de um documento do Fundos.NET, para procurar códigos. Não interpreta nada: o PDF vira o texto que o
 * PDFBox extrai, página a página; o XML fica como veio (com as marcações), para que o trecho mostre o campo em que o
 * código apareceu ({@code <CodigoNegociacaoMercadoSec>}) em vez de um número solto.
 *
 * <p>Espaços, quebras de linha e caracteres de controle viram um espaço só. Isso deixa o trecho legível e o texto
 * gravável no PostgreSQL, que recusa o caractere nulo.
 */
public final class TextoDoDocumento {
    private static final Pattern ENCODING =
            Pattern.compile("^\\s*<\\?xml[^>]*encoding\\s*=\\s*[\"']([A-Za-z0-9._-]+)[\"']");
    private static final Pattern ESPACOS = Pattern.compile("[\\s\\p{Cntrl}\\u00A0]+");

    private TextoDoDocumento() {}

    public static String extrair(byte[] conteudo, Formato formato) throws IOException {
        var bruto =
                switch (formato) {
                    case PDF -> pdf(conteudo);
                    case XML -> new String(conteudo, charsetDoXml(conteudo));
                };
        return normalizar(bruto);
    }

    static String normalizar(String texto) {
        var semBom = texto.startsWith("\uFEFF") ? texto.substring(1) : texto;
        return ESPACOS.matcher(semBom).replaceAll(" ").strip();
    }

    /** O encoding declarado no prólogo (as CDAs do RURA11 usam Windows-1252); sem declaração, UTF-8, como manda o XML. */
    static Charset charsetDoXml(byte[] conteudo) {
        var inicio = new String(conteudo, 0, Math.min(200, conteudo.length), StandardCharsets.ISO_8859_1);
        if (inicio.startsWith("\u00EF\u00BB\u00BF")) inicio = inicio.substring(3);
        var m = ENCODING.matcher(inicio);
        if (!m.find()) return StandardCharsets.UTF_8;
        try {
            return Charset.forName(m.group(1).toUpperCase(Locale.ROOT));
        } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
            return StandardCharsets.UTF_8;
        }
    }

    private static String pdf(byte[] conteudo) throws IOException {
        try (var documento = Loader.loadPDF(conteudo)) {
            var extrator = new PDFTextStripper();
            extrator.setSortByPosition(true);
            return extrator.getText(documento);
        }
    }
}
