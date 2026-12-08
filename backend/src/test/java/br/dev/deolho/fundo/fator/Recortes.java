package br.dev.deolho.fundo.fator;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Recortes dos arquivos oficiais (src/test/resources/fatores/README.md) e planilhas montadas para os casos de erro. */
public final class Recortes {
    private Recortes() {}

    public static byte[] bytes(String nome) {
        try (InputStream in = Recortes.class.getResourceAsStream("/fatores/" + nome)) {
            if (in == null) throw new IllegalArgumentException("Recorte ausente: " + nome);
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String texto(String nome) {
        return new String(bytes(nome), StandardCharsets.UTF_8);
    }

    /** O arquivo da Conab é latin-1. */
    public static String latin1(String nome) {
        return new String(bytes(nome), Charset.forName("ISO-8859-1"));
    }

    /**
     * Uma planilha .xlsx com as abas pedidas, cada linha uma lista de células a partir da coluna A. Texto vira string
     * embutida (inlineStr); número vira valor. Célula nula fica vazia.
     */
    public static byte[] planilha(Map<String, List<List<String>>> abas) {
        var saida = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(saida)) {
            var workbook = new StringBuilder(
                    "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://"
                            + "schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>");
            var rels = new StringBuilder(
                    "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
            int i = 1;
            var folhas = new LinkedHashMap<String, String>();
            for (var aba : abas.entrySet()) {
                workbook.append("<sheet name=\"")
                        .append(aba.getKey())
                        .append("\" sheetId=\"")
                        .append(i)
                        .append("\" r:id=\"rId")
                        .append(i)
                        .append("\"/>");
                rels.append("<Relationship Id=\"rId")
                        .append(i)
                        .append("\" Target=\"worksheets/sheet")
                        .append(i)
                        .append(".xml\"/>");
                folhas.put("xl/worksheets/sheet" + i + ".xml", folha(aba.getValue()));
                i++;
            }
            entrada(
                    zip,
                    "xl/workbook.xml",
                    workbook.append("</sheets></workbook>").toString());
            entrada(
                    zip,
                    "xl/_rels/workbook.xml.rels",
                    rels.append("</Relationships>").toString());
            for (var f : folhas.entrySet()) entrada(zip, f.getKey(), f.getValue());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return saida.toByteArray();
    }

    static void entrada(ZipOutputStream zip, String nome, String conteudo) throws IOException {
        zip.putNextEntry(new ZipEntry(nome));
        zip.write(conteudo.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String folha(List<List<String>> linhas) {
        var xml = new StringBuilder(
                "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
        for (int l = 0; l < linhas.size(); l++) {
            xml.append("<row r=\"").append(l + 1).append("\">");
            var celulas = linhas.get(l);
            for (int c = 0; c < celulas.size(); c++) {
                var valor = celulas.get(c);
                if (valor == null) continue;
                var ref = coluna(c) + (l + 1);
                if (valor.matches("-?\\d+(\\.\\d+)?(E-?\\d+)?"))
                    xml.append("<c r=\"")
                            .append(ref)
                            .append("\"><v>")
                            .append(valor)
                            .append("</v></c>");
                else
                    xml.append("<c r=\"")
                            .append(ref)
                            .append("\" t=\"inlineStr\"><is><t>")
                            .append(valor.replace("&", "&amp;").replace("<", "&lt;"))
                            .append("</t></is></c>");
            }
            xml.append("</row>");
        }
        return xml.append("</sheetData></worksheet>").toString();
    }

    static String coluna(int indice) {
        var nome = new StringBuilder();
        int n = indice + 1;
        while (n > 0) {
            int resto = (n - 1) % 26;
            nome.insert(0, (char) ('A' + resto));
            n = (n - 1) / 26;
        }
        return nome.toString();
    }
}
