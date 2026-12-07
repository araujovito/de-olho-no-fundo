package br.dev.deolho.fundo.fundosnet;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * De quem são os documentos que a listagem do Fundos.NET devolve. Conferido na página pública em 07/12/2026:
 *
 * <ul>
 *   <li>{@link Tipo#FUNDO}: {@code cnpjFundo=<CNPJ>}, a forma que o coletor do RURA11 sempre usou;</li>
 *   <li>{@link Tipo#EMISSORA}: o CNPJ de uma securitizadora só lista com {@code paginaCertificados=true}, e devolve
 *       os documentos da companhia (atas, demonstrações, formulários), não os de cada CRA;</li>
 *   <li>{@link Tipo#CERTIFICADO}: os documentos de um CRA (informe mensal, fato relevante, assembleias) ficam sob o
 *       id interno da emissão no Fundos.NET ({@code idFundo=<id>&paginaCertificados=true}). O id aparece na busca
 *       de certificados da página pública, ao lado do ISIN.</li>
 * </ul>
 *
 * @param identificador CNPJ com 14 dígitos (fundo, emissora) ou o id interno da emissão (certificado)
 */
public record OrigemFundosNet(Tipo tipo, String identificador) {
    private static final Pattern CNPJ = Pattern.compile("\\d{14}");
    private static final Pattern ID = Pattern.compile("[1-9]\\d{0,9}");

    public enum Tipo {
        FUNDO,
        EMISSORA,
        CERTIFICADO
    }

    public OrigemFundosNet {
        if (tipo == null || identificador == null) throw new IllegalArgumentException("origem incompleta");
        var padrao = tipo == Tipo.CERTIFICADO ? ID : CNPJ;
        if (!padrao.matcher(identificador).matches())
            throw new IllegalArgumentException(
                    (tipo == Tipo.CERTIFICADO ? "id de certificado" : "CNPJ") + " fora do padrão: " + identificador);
    }

    public static OrigemFundosNet fundo(String cnpj) {
        return new OrigemFundosNet(Tipo.FUNDO, cnpj);
    }

    /** Os parâmetros da listagem, sem paginação nem ordem. */
    String parametros() {
        return switch (tipo) {
            case FUNDO -> "cnpjFundo=" + identificador;
            case EMISSORA -> "cnpjFundo=" + identificador + "&paginaCertificados=true";
            case CERTIFICADO -> "idFundo=" + identificador + "&paginaCertificados=true";
        };
    }

    /** Forma curta e estável, gravada com cada documento: {@code fundo:42479593000160}, {@code certificado:9082}. */
    public String chave() {
        return tipo.name().toLowerCase(Locale.ROOT) + ":" + identificador;
    }
}
