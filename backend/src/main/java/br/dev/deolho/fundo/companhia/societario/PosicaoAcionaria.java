package br.dev.deolho.fundo.companhia.societario;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Uma linha da posição acionária já sem dado pessoal. Para {@link TipoAcionista#PJ}, {@link TipoAcionista#OUTROS} e
 * {@link TipoAcionista#TESOURARIA}, é a linha da CVM; para {@link TipoAcionista#PESSOAS_FISICAS}, é a soma das pessoas
 * físicas que têm o mesmo acionista de cima ({@code idPai}), com a quantidade de pessoas em {@code pessoas} e as
 * linhas de origem em {@code linhas}: nem nome nem CPF.
 *
 * <p>{@code idPai} nulo quer dizer acionista direto da companhia; preenchido, a linha detalha quem está por trás do
 * acionista {@code idPai} (os percentuais, então, são do capital desse acionista, como a CVM pede). Quantidades e
 * percentuais nulos vieram vazios; numa agregação, basta uma pessoa sem o número para a soma ficar nula.
 */
public record PosicaoAcionaria(
        long idDocumento,
        String chave,
        Long idAcionista,
        Long idPai,
        TipoAcionista tipo,
        String nome,
        String cnpj,
        int pessoas,
        BigDecimal quantidadeOrdinarias,
        BigDecimal percentualOrdinarias,
        BigDecimal quantidadePreferenciais,
        BigDecimal percentualPreferenciais,
        BigDecimal quantidadeTotal,
        BigDecimal percentualTotal,
        int controladores,
        int participantesAcordo,
        LocalDate dataComposicaoCapital,
        LocalDate dataUltimaAlteracao,
        String arquivo,
        List<Integer> linhas) {

    public PosicaoAcionaria {
        linhas = List.copyOf(linhas);
        if ((tipo == TipoAcionista.PESSOAS_FISICAS) != (nome == null))
            throw new IllegalArgumentException("só o agregado de pessoas físicas fica sem nome");
        if (tipo == TipoAcionista.PESSOAS_FISICAS && (idAcionista != null || cnpj != null))
            throw new IllegalArgumentException("o agregado de pessoas físicas não tem identificador nem documento");
    }

    String conteudo() {
        return Stream.of(
                        chave,
                        idAcionista,
                        idPai,
                        tipo,
                        nome,
                        cnpj,
                        pessoas,
                        Numeros.texto(quantidadeOrdinarias),
                        Numeros.texto(percentualOrdinarias),
                        Numeros.texto(quantidadePreferenciais),
                        Numeros.texto(percentualPreferenciais),
                        Numeros.texto(quantidadeTotal),
                        Numeros.texto(percentualTotal),
                        controladores,
                        participantesAcordo,
                        dataComposicaoCapital,
                        dataUltimaAlteracao)
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }
}
