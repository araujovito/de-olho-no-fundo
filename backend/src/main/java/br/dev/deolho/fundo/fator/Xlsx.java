package br.dev.deolho.fundo.fator;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Leitor mínimo de planilha .xlsx (Office Open XML) só com a biblioteca padrão: ZIP mais XML. Devolve o texto de
 * cada célula de uma aba, pela referência (A7, BI809), sem fórmulas, estilos nem datas.
 *
 * <p>Por que não o Apache POI: a única planilha lida no projeto é a Pink Sheet, de leitura simples, e o POI traria
 * dezenas de megabytes de dependência ao backend. Os limites de tamanho barram uma planilha inesperada antes de ela
 * ocupar a memória; o XML é lido sem DTD nem entidades externas.
 */
public final class Xlsx {
    static final int LIMITE_ENTRADA = 64 * 1024 * 1024;
    private static final String WORKBOOK = "xl/workbook.xml";
    private static final String RELACOES = "xl/_rels/workbook.xml.rels";
    private static final String TEXTOS = "xl/sharedStrings.xml";

    private final Map<String, byte[]> partes;
    private final List<String> textosCompartilhados;

    private Xlsx(Map<String, byte[]> partes) {
        this.partes = partes;
        var textos = partes.get(TEXTOS);
        this.textosCompartilhados = textos == null ? List.of() : lerTextos(textos);
    }

    /** Uma linha da aba: número (1 em diante) e células não vazias pela referência. */
    public record Linha(int numero, Map<String, String> celulas) {
        public String get(String coluna) {
            return celulas.get(coluna + numero);
        }
    }

    public static Xlsx abrir(byte[] arquivo) {
        var partes = new HashMap<String, byte[]>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(arquivo))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                var bytes = zip.readNBytes(LIMITE_ENTRADA + 1);
                if (bytes.length > LIMITE_ENTRADA)
                    throw new IllegalArgumentException("Parte da planilha acima do limite: " + e.getName());
                partes.put(e.getName(), bytes);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (!partes.containsKey(WORKBOOK)) throw new IllegalArgumentException("Arquivo não é uma planilha .xlsx");
        return new Xlsx(partes);
    }

    /** As linhas da aba com esse nome exato, na ordem do arquivo. */
    public List<Linha> aba(String nome) {
        var alvo = caminhoDaAba(nome);
        var bytes = partes.get(alvo);
        if (bytes == null) throw new IllegalArgumentException("Parte ausente na planilha: " + alvo);
        var linhas = new ArrayList<Linha>();
        ler(bytes, r -> {
            Map<String, String> celulas = null;
            int numero = 0;
            String ref = null;
            String tipo = null;
            String valor = null;
            while (r.hasNext()) {
                int evento = r.next();
                if (evento == XMLStreamConstants.START_ELEMENT) {
                    switch (r.getLocalName()) {
                        case "row" -> {
                            numero = Integer.parseInt(r.getAttributeValue(null, "r"));
                            celulas = new LinkedHashMap<>();
                        }
                        case "c" -> {
                            ref = r.getAttributeValue(null, "r");
                            tipo = r.getAttributeValue(null, "t");
                            valor = null;
                        }
                        case "v" -> valor = r.getElementText();
                        case "t" -> valor = valor == null ? r.getElementText() : valor + r.getElementText();
                        default -> {}
                    }
                } else if (evento == XMLStreamConstants.END_ELEMENT) {
                    if (r.getLocalName().equals("c") && valor != null)
                        celulas.put(ref, "s".equals(tipo) ? textosCompartilhados.get(Integer.parseInt(valor)) : valor);
                    else if (r.getLocalName().equals("row")) linhas.add(new Linha(numero, celulas));
                }
            }
        });
        return linhas;
    }

    private String caminhoDaAba(String nome) {
        var ids = new HashMap<String, String>();
        ler(partes.get(WORKBOOK), r -> {
            while (r.hasNext())
                if (r.next() == XMLStreamConstants.START_ELEMENT
                        && r.getLocalName().equals("sheet"))
                    ids.put(
                            r.getAttributeValue(null, "name"),
                            r.getAttributeValue(
                                    "http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id"));
        });
        var id = ids.get(nome);
        if (id == null) throw new IllegalArgumentException("Planilha sem a aba \"" + nome + "\"");
        var alvos = new HashMap<String, String>();
        var relacoes = partes.get(RELACOES);
        if (relacoes == null) throw new IllegalArgumentException("Parte ausente na planilha: " + RELACOES);
        ler(relacoes, r -> {
            while (r.hasNext())
                if (r.next() == XMLStreamConstants.START_ELEMENT
                        && r.getLocalName().equals("Relationship"))
                    alvos.put(r.getAttributeValue(null, "Id"), r.getAttributeValue(null, "Target"));
        });
        var alvo = alvos.get(id);
        if (alvo == null) throw new IllegalArgumentException("Aba \"" + nome + "\" sem destino nas relações");
        return alvo.startsWith("/") ? alvo.substring(1) : "xl/" + alvo;
    }

    private static List<String> lerTextos(byte[] xml) {
        var textos = new ArrayList<String>();
        ler(xml, r -> {
            StringBuilder atual = null;
            boolean fonetico = false;
            while (r.hasNext()) {
                int evento = r.next();
                if (evento == XMLStreamConstants.START_ELEMENT) {
                    switch (r.getLocalName()) {
                        case "si" -> atual = new StringBuilder();
                        case "rPh" -> fonetico = true;
                        case "t" -> {
                            var t = r.getElementText();
                            if (!fonetico) atual.append(t);
                        }
                        default -> {}
                    }
                } else if (evento == XMLStreamConstants.END_ELEMENT) {
                    if (r.getLocalName().equals("si")) textos.add(atual.toString());
                    else if (r.getLocalName().equals("rPh")) fonetico = false;
                }
            }
        });
        return textos;
    }

    private interface Leitura {
        void ler(XMLStreamReader r) throws XMLStreamException;
    }

    private static void ler(byte[] xml, Leitura leitura) {
        var fabrica = XMLInputFactory.newFactory();
        fabrica.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        fabrica.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        try {
            var r = fabrica.createXMLStreamReader(new ByteArrayInputStream(xml));
            try {
                leitura.ler(r);
            } finally {
                r.close();
            }
        } catch (XMLStreamException e) {
            throw new IllegalArgumentException("XML ilegível na planilha: " + e.getMessage(), e);
        }
    }
}
