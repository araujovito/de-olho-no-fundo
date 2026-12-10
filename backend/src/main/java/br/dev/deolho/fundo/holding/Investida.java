package br.dev.deolho.fundo.holding;

import java.util.List;
import java.util.Optional;

/**
 * Uma sociedade em que a holding declara participação. {@code chave} é o identificador estável usado nas
 * transcrições e na API; {@code cnpj} é nulo para a controlada no exterior, sem CNPJ.
 */
public record Investida(String chave, String nome, String cnpj) {

    public Investida {
        if (!chave.matches("[a-z0-9]+(-[a-z0-9]+)*")) throw new IllegalArgumentException("Chave inválida: " + chave);
        if (cnpj != null && !cnpj.matches("\\d{14}")) throw new IllegalArgumentException("CNPJ inválido: " + cnpj);
    }

    public static final String CNPJ_ITAUSA = "61532644000115";

    /** As sociedades do FRE 2026 v2 da Itaúsa (docs/ROTEIRO-itausa.md, seção 0), na ordem da nota 12.2. */
    public static final List<Investida> DA_ITAUSA = List.of(
            new Investida("dexco", "Dexco", "97837181000147"),
            new Investida("itautec", "Itautec", "54526082000131"),
            new Investida("ith-zux-cayman", "ITH Zux Cayman", null),
            new Investida("itau-unibanco", "Itaú Unibanco Holding", "60872504000123"),
            new Investida("iupar", "IUPAR (Itaú Unibanco Participações)", "04676564000108"),
            new Investida("alpargatas", "Alpargatas", "61079117000105"),
            new Investida("motiva", "Motiva Infraestrutura de Mobilidade", "02846056000197"),
            new Investida("aegea", "Aegea Saneamento e Participações", "08827501000158"),
            new Investida("aguas-do-rio", "Águas do Rio Investimentos", "50875903000194"),
            new Investida("copa-energia", "Copa Energia", "03237583000167"),
            new Investida("nts", "Nova Transportadora do Sudeste (NTS)", "04992714000184"));

    public static Optional<Investida> porChave(String chave) {
        return DA_ITAUSA.stream().filter(i -> i.chave.equals(chave)).findFirst();
    }

    public static Optional<Investida> porCnpj(String cnpj) {
        return DA_ITAUSA.stream().filter(i -> cnpj.equals(i.cnpj)).findFirst();
    }

    public static Investida exigir(String chave) {
        return porChave(chave).orElseThrow(() -> new IllegalArgumentException("Investida desconhecida: " + chave));
    }
}
