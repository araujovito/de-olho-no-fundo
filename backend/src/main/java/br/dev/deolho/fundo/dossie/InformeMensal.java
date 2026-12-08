package br.dev.deolho.fundo.dossie;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

/**
 * O Informe Mensal de CRA/CRI (XML do Fundos.NET): a competência, as séries da emissão (código de negociação,
 * {@code <Situacao>} e vencimento de cada uma) e os campos de direitos creditórios, que são da emissão inteira.
 * Quando a emissão tem mais de uma série, um valor como {@code DirCredVencidosNaoPagos} não é da série que o fundo
 * tem: o dossiê diz isso ao lado do número.
 */
public record InformeMensal(
        LocalDate competencia,
        List<Serie> series,
        BigDecimal direitosCreditoriosVencidosNaoPagos,
        BigDecimal valorParcelasEmAtraso) {

    public record Serie(String codigo, String situacao, LocalDate vencimento) {}

    public InformeMensal {
        series = List.copyOf(series);
    }

    public static InformeMensal ler(byte[] xml) {
        try {
            var fabrica = DocumentBuilderFactory.newInstance();
            fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            var doc = fabrica.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
            var competencia = texto(doc.getDocumentElement(), "Competencia");
            if (competencia == null) throw new IllegalArgumentException("Informe sem <Competencia>");
            var series = new ArrayList<Serie>();
            var nos = doc.getElementsByTagName("Serie");
            for (int i = 0; i < nos.getLength(); i++) {
                var s = (Element) nos.item(i);
                var codigo = texto(s, "CodigoNegociacaoMercadoSec");
                // DetalhesSeries repete <Serie> sem o código; só as de DadosGerais identificam a série
                if (codigo == null) continue;
                var vencimento = texto(s, "DataVencimento");
                series.add(new Serie(
                        codigo, texto(s, "Situacao"), vencimento == null ? null : LocalDate.parse(vencimento)));
            }
            if (series.isEmpty()) throw new IllegalArgumentException("Informe sem série com código de negociação");
            return new InformeMensal(
                    LocalDate.parse(competencia),
                    series,
                    decimal(texto(doc.getDocumentElement(), "DirCredVencidosNaoPagos")),
                    decimal(texto(doc.getDocumentElement(), "VlrTotalParcelasAtraso")));
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Informe Mensal ilegível: " + e.getMessage(), e);
        }
    }

    public Serie serie(String codigo) {
        return series.stream()
                .filter(s -> s.codigo().equals(codigo))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Informe sem a série " + codigo));
    }

    /**
     * O trecho literal das tags que sustentam o evento: o código e a situação da série e, quando maior que zero, os
     * direitos creditórios vencidos e não pagos (da emissão).
     */
    public String trecho(String codigo) {
        var s = serie(codigo);
        var t = new StringBuilder("<CodigoNegociacaoMercadoSec>")
                .append(s.codigo())
                .append("</CodigoNegociacaoMercadoSec> … <Situacao>")
                .append(s.situacao())
                .append("</Situacao>");
        if (positivo(direitosCreditoriosVencidosNaoPagos))
            t.append(" … <DirCredVencidosNaoPagos>")
                    .append(direitosCreditoriosVencidosNaoPagos.toPlainString())
                    .append("</DirCredVencidosNaoPagos>");
        return t.toString();
    }

    /** Nota sobre o alcance dos campos da emissão; nula com uma série só. */
    public String notaSeries() {
        if (series.size() < 2) return null;
        var codigos = series.stream().map(Serie::codigo).toList();
        return "O Informe cobre " + series.size() + " séries (" + String.join(", ", codigos)
                + "); os campos de direitos creditórios são da emissão inteira, não só da série do fundo.";
    }

    static boolean positivo(BigDecimal v) {
        return v != null && v.signum() > 0;
    }

    private static String texto(Element pai, String tag) {
        var nos = pai.getElementsByTagName(tag);
        if (nos.getLength() == 0) return null;
        var t = nos.item(0).getTextContent();
        return t == null || t.isBlank() ? null : t.strip();
    }

    private static BigDecimal decimal(String v) {
        return v == null ? null : new BigDecimal(v);
    }
}
