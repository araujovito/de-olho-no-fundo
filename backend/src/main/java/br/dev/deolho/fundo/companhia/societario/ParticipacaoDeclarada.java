package br.dev.deolho.fundo.companhia.societario;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Uma linha de {@code participacao_sociedade}: uma sociedade em que a companhia declara participação, como veio.
 *
 * <p>{@code cnpjSociedade} é o CNPJ com os dígitos verificadores conferidos, ou nulo; {@code documentoInformado} guarda
 * o texto da CVM quando ele não é um CNPJ válido (sociedades no exterior vêm com {@code 00000000000000}, algumas com
 * {@code NA}). {@code percentual} é o campo {@code Participacao_Emissor} (percentual do capital), nulo se veio vazio.
 */
public record ParticipacaoDeclarada(
        String cnpjCompanhia,
        long idDocumento,
        long idSociedade,
        String razaoSocial,
        String cnpjSociedade,
        String documentoInformado,
        String tipoSociedade,
        String paisSede,
        String ufSede,
        String municipioSede,
        BigDecimal percentual,
        String possuiRegistroCvm,
        String codigoCvm,
        LocalDate dataValorMercado,
        BigDecimal valorMercado,
        LocalDate dataValorContabil,
        BigDecimal valorContabil,
        String arquivo,
        int linha) {

    /** O que decide se uma reimportação é igual ou conflitante; arquivo e linha ficam de fora. */
    String conteudo() {
        return Stream.of(
                        idSociedade,
                        razaoSocial,
                        cnpjSociedade,
                        documentoInformado,
                        tipoSociedade,
                        paisSede,
                        ufSede,
                        municipioSede,
                        Numeros.texto(percentual),
                        possuiRegistroCvm,
                        codigoCvm,
                        dataValorMercado,
                        Numeros.texto(valorMercado),
                        dataValorContabil,
                        Numeros.texto(valorContabil))
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }
}
