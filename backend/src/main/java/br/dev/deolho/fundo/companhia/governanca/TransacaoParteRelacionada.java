package br.dev.deolho.fundo.companhia.governanca;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Uma transação com parte relacionada do FRE (item 11.2), como a companhia declarou.
 *
 * <p>Quando o nome da parte não é reconhecido como de pessoa jurídica ({@link PessoaJuridica}), {@code parte} é nulo
 * e {@code parteOmitida} é verdadeiro; os textos livres da linha (objeto, natureza, garantia, rescisão, duração, taxa,
 * posição) também ficam nulos, porque podem repetir o nome. Ficam a relação com o emissor, a data e os valores.
 *
 * <p>{@code montante} vem de coluna numérica. Saldo e montante de interesse vêm de texto livre: o texto fica como
 * veio e o valor só quando o formato é inequívoco ({@link Valores#deTexto}).
 */
public record TransacaoParteRelacionada(
        Chave chave,
        String parte,
        boolean parteOmitida,
        String relacao,
        LocalDate dataTransacao,
        String objeto,
        BigDecimal montante,
        String saldoInformado,
        BigDecimal saldo,
        String interesseInformado,
        BigDecimal interesse,
        String garantia,
        String duracao,
        String emprestimo,
        String rescisao,
        String natureza,
        String taxaJuros,
        String posicao,
        String especificacaoPosicao,
        String arquivo,
        int linha) {

    public String conteudo() {
        return Stream.of(
                        parte,
                        parteOmitida,
                        relacao,
                        dataTransacao,
                        objeto,
                        montante,
                        saldoInformado,
                        interesseInformado,
                        garantia,
                        duracao,
                        emprestimo,
                        rescisao,
                        natureza,
                        taxaJuros,
                        posicao,
                        especificacaoPosicao)
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }
}
