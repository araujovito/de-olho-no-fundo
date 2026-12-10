package br.dev.deolho.fundo.companhia.governanca;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Uma prática recomendada do CGVN com a resposta e a explicação da companhia, como vieram. A explicação é o texto da
 * companhia, sem resumo; as quebras de linha vêm escritas como {@code \n} ou {@code # #} no arquivo da CVM e ficam
 * assim. {@code adotadaInformada} é o texto da coluna, ao lado da leitura em {@link Adocao}.
 */
public record PraticaCgvn(
        Chave chave,
        String item,
        String capitulo,
        String principio,
        String praticaRecomendada,
        String adotadaInformada,
        Adocao adocao,
        String explicacao,
        String arquivo,
        int linha) {

    public String conteudo() {
        return Stream.of(item, capitulo, principio, praticaRecomendada, adotadaInformada, explicacao)
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }
}
