package br.dev.deolho.fundo.companhia.governanca;

import java.time.LocalDate;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Um valor mobiliário declarado no FCA ({@code fca_cia_aberta_valor_mobiliario_AAAA.csv}): espécie, classe, código de
 * negociação, mercado e segmento. É de onde sai que ITSA3 é a ação ordinária da Itaúsa e ITSA4, a preferencial; nada
 * de preço.
 */
public record ValorMobiliario(
        Chave chave,
        String especie,
        String siglaClassePreferencial,
        String codigoNegociacao,
        String mercado,
        String segmento,
        LocalDate inicioNegociacao,
        LocalDate fimNegociacao,
        String arquivo,
        int linha) {

    public static final String ORDINARIAS = "Ações Ordinárias";
    public static final String PREFERENCIAIS = "Ações Preferenciais";

    /**
     * A classe como o VLMO a escreve ({@code ON}, {@code PN}, {@code PNA}), ou nulo se não for ação. Preferencial sem
     * sigla de classe é {@code PN}.
     */
    public String classe() {
        if (ORDINARIAS.equals(especie)) return "ON";
        if (PREFERENCIAIS.equals(especie)) return siglaClassePreferencial == null ? "PN" : siglaClassePreferencial;
        return null;
    }

    public String conteudo() {
        return Stream.of(
                        especie,
                        siglaClassePreferencial,
                        codigoNegociacao,
                        mercado,
                        segmento,
                        inicioNegociacao,
                        fimNegociacao)
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }
}
