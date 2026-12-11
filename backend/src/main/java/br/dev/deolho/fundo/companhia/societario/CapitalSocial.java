package br.dev.deolho.fundo.companhia.societario;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Uma linha de {@code capital_social}: o capital emitido, subscrito, integralizado ou autorizado, com a quantidade de
 * ações ordinárias, preferenciais e total, como veio.
 */
public record CapitalSocial(
        long idDocumento,
        long idCapitalSocial,
        String tipoCapital,
        LocalDate dataAutorizacao,
        BigDecimal valor,
        String prazoIntegralizacao,
        BigDecimal quantidadeOrdinarias,
        BigDecimal quantidadePreferenciais,
        BigDecimal quantidadeTotal,
        String arquivo,
        int linha) {

    String conteudo() {
        return Stream.of(
                        idCapitalSocial,
                        tipoCapital,
                        dataAutorizacao,
                        Numeros.texto(valor),
                        prazoIntegralizacao,
                        Numeros.texto(quantidadeOrdinarias),
                        Numeros.texto(quantidadePreferenciais),
                        Numeros.texto(quantidadeTotal))
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }

    /** Uma linha de {@code capital_social_classe_acao}: ações de uma classe preferencial num capital. */
    public record Classe(
            long idDocumento, long idCapitalSocial, String classe, BigDecimal quantidade, String arquivo, int linha) {
        String conteudo() {
            return idCapitalSocial + "|" + classe + "|" + Numeros.texto(quantidade);
        }
    }
}
