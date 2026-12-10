package br.dev.deolho.fundo.companhia.governanca;

import java.time.LocalDate;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Auditor independente declarado no FRE (item 9.1). O CPF do auditor (coluna {@code CPF_Auditor}, para auditor
 * pessoa física) é descartado na leitura e nunca é gravado. Auditor sem CNPJ, ou com nome sem marca de pessoa
 * jurídica, fica com o nome omitido. A remuneração é texto livre da companhia e fica como veio.
 */
public record Auditor(
        Chave chave,
        String nome,
        boolean nomeOmitido,
        String cnpjAuditor,
        String codigoCvm,
        String tipoOrigem,
        LocalDate inicioContratacao,
        LocalDate fimContratacao,
        LocalDate inicioPrestacao,
        String servico,
        String remuneracao,
        String justificativaSubstituicao,
        String razaoApresentada,
        String arquivo,
        int linha) {

    public String conteudo() {
        return Stream.of(
                        nome,
                        nomeOmitido,
                        cnpjAuditor,
                        codigoCvm,
                        tipoOrigem,
                        inicioContratacao,
                        fimContratacao,
                        inicioPrestacao,
                        servico,
                        remuneracao,
                        justificativaSubstituicao,
                        razaoApresentada)
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }
}
