package br.dev.deolho.fundo;

import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.Formato;
import java.io.IOException;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;

/** Confere a procedência do arquivo e a localização exata do que foi classificado pelo operador. */
final class EvidenciaEventoCredito {
    private static final String FNET = "https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=";
    private static final Pattern ESPACOS = Pattern.compile("[\\s\\p{Cntrl}\\u00A0]+");

    private EvidenciaEventoCredito() {}

    static void conferirArquivo(ArquivoBaixado arquivo) {
        if (arquivo.id() < 1
                || arquivo.formato() != Formato.PDF
                || !arquivo.fonte().toString().equals(FNET + arquivo.id())
                || !arquivo.sha256().equals(CsvCvm.sha256(arquivo.conteudo()))
                || arquivo.conteudo().length < 1
                || arquivo.conteudo().length > 16 * 1024 * 1024)
            throw new IllegalArgumentException("Informe um PDF oficial do Fundos.NET com SHA-256 conferido");
    }

    static void conferirPagina(
            ArquivoBaixado arquivo, int pagina, String codigo, String cnpj, String trecho, String lastro)
            throws IOException {
        conferirArquivo(arquivo);
        if (pagina < 1 || pagina > 1000) throw new IllegalArgumentException("Página fora do intervalo aceito");
        try (var pdf = Loader.loadPDF(arquivo.conteudo())) {
            if (pagina > pdf.getNumberOfPages()) throw new IllegalArgumentException("Página ausente no documento");
            var extrator = new PDFTextStripper();
            extrator.setSortByPosition(true);
            extrator.setStartPage(pagina);
            extrator.setEndPage(pagina);
            var texto = normalizar(extrator.getText(pdf));
            if (!codigoNaPagina(texto, codigo) || !cnpjNaPagina(texto, cnpj))
                throw new IllegalArgumentException("Página sem código do título e CNPJ da securitizadora");
            if (!texto.contains(trecho) || (lastro != null && !texto.contains(lastro)))
                throw new IllegalArgumentException("Trecho ou lastro literal não encontrado na página");
        }
    }

    private static boolean codigoNaPagina(String texto, String codigo) {
        return Pattern.compile("(?<![0-9A-Z])" + Pattern.quote(codigo) + "(?![0-9A-Z])")
                .matcher(texto)
                .find();
    }

    private static boolean cnpjNaPagina(String texto, String cnpj) {
        String formatado = cnpj.replaceFirst("(\\d{2})(\\d{3})(\\d{3})(\\d{4})(\\d{2})", "$1.$2.$3/$4-$5");
        return Pattern.compile("(?<![0-9])(?:" + Pattern.quote(cnpj) + "|" + Pattern.quote(formatado) + ")(?![0-9])")
                .matcher(texto)
                .find();
    }

    static String normalizar(String texto) {
        return texto == null ? null : ESPACOS.matcher(texto).replaceAll(" ").strip();
    }
}
