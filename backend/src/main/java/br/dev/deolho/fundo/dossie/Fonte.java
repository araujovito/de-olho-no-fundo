package br.dev.deolho.fundo.dossie;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Onde um dado foi lido: o documento do Fundos.NET (id) e, quando há, a página do PDF ou o nó do XML. {@code obs} é
 * a anotação do inventário (por exemplo, o setor como impresso).
 */
public record Fonte(long documentoId, Integer pagina, String noXml, String obs) {
    public Fonte {
        if (documentoId < 1) throw new IllegalArgumentException("Documento sem id");
        if (pagina != null && pagina < 1) throw new IllegalArgumentException("Página inválida: " + pagina);
    }

    static Fonte de(JsonNode no) {
        if (no == null || !no.hasNonNull("documentoId")) throw new IllegalArgumentException("Fonte sem documentoId");
        return new Fonte(
                no.get("documentoId").asLong(),
                no.hasNonNull("pagina") ? no.get("pagina").asInt() : null,
                texto(no, "noXml"),
                texto(no, "obs"));
    }

    static String texto(JsonNode no, String campo) {
        var v = no.get(campo);
        return v == null || v.isNull() || v.asText().isBlank() ? null : v.asText();
    }

    /** Página ou nó do XML, como texto; vazio quando a fonte é o documento inteiro. */
    public String localizador() {
        if (pagina != null) return "p. " + pagina;
        return noXml == null ? "" : noXml;
    }
}
