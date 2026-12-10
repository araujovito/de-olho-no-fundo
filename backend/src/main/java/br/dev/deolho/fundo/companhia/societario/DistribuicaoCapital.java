package br.dev.deolho.fundo.companhia.societario;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A linha de {@code distribuicao_capital}: quantos acionistas pessoas físicas, jurídicas e investidores
 * institucionais a companhia declara (contagens, sem identificar ninguém) e as ações em circulação por classe.
 */
public record DistribuicaoCapital(
        long idDocumento,
        Long acionistasPessoaFisica,
        Long acionistasPessoaJuridica,
        Long investidoresInstitucionais,
        BigDecimal ordinariasCirculacao,
        BigDecimal percentualOrdinariasCirculacao,
        BigDecimal preferenciaisCirculacao,
        BigDecimal percentualPreferenciaisCirculacao,
        BigDecimal totalCirculacao,
        BigDecimal percentualTotalCirculacao,
        LocalDate dataUltimaAssembleia,
        String arquivo,
        int linha) {

    String conteudo() {
        return Stream.of(
                        acionistasPessoaFisica,
                        acionistasPessoaJuridica,
                        investidoresInstitucionais,
                        Numeros.texto(ordinariasCirculacao),
                        Numeros.texto(percentualOrdinariasCirculacao),
                        Numeros.texto(preferenciaisCirculacao),
                        Numeros.texto(percentualPreferenciaisCirculacao),
                        Numeros.texto(totalCirculacao),
                        Numeros.texto(percentualTotalCirculacao),
                        dataUltimaAssembleia)
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }
}
