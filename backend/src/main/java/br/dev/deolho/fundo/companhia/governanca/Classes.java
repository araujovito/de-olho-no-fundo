package br.dev.deolho.fundo.companhia.governanca;

import java.util.List;
import java.util.Optional;

/**
 * Liga a classe de ação escrita no VLMO ou no programa de recompra ao código de negociação declarado no FCA. Só há
 * código quando exatamente um valor mobiliário da companhia tem aquela classe; dois códigos para a mesma classe, ou
 * nenhum, deixam sem código (a classe continua aparecendo).
 */
public final class Classes {
    private Classes() {}

    public static Optional<ValorMobiliario> daClasse(String classe, List<ValorMobiliario> valores) {
        if (classe == null) return Optional.empty();
        var achados = valores.stream()
                .filter(v -> classe.equals(v.classe()) && v.codigoNegociacao() != null)
                .toList();
        return achados.size() == 1 ? Optional.of(achados.getFirst()) : Optional.empty();
    }

    /**
     * A classe de um programa de recompra, escrita como no VLMO: {@code ORDINÁRIAS} é {@code ON}; {@code PREFERENCIAIS}
     * sem classe é {@code PN}, com classe {@code A} é {@code PNA} (e {@code PNA} continua {@code PNA}). Units e outras
     * espécies ficam sem classe.
     */
    public static String daRecompra(String especie, String classe) {
        var c = classe == null ? "" : classe.strip();
        if (c.equalsIgnoreCase("units")) return null;
        if ("ORDINÁRIAS".equals(especie)) return "ON";
        if ("PREFERENCIAIS".equals(especie)) {
            if (c.isEmpty()) return "PN";
            return c.startsWith("PN") ? c : "PN" + c;
        }
        return null;
    }
}
