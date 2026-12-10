package br.dev.deolho.fundo.companhia.governanca;

import java.time.LocalDate;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Uma entrega listada no índice anual de um formulário (FRE, FCA, CGVN ou VLMO): versão, data de entrega e link do
 * documento na CVM. {@code tipoApresentacao} só existe no VLMO (apresentação ou reapresentação espontânea).
 */
public record Documento(
        Chave chave,
        String nome,
        String idDocumento,
        LocalDate dataEntrega,
        String link,
        String tipoApresentacao,
        String arquivo,
        int linha) {

    /** O que decide se a mesma entrega lida de novo é igual; arquivo e linha ficam de fora (a CVM regera o ZIP). */
    public String conteudo() {
        return Stream.of(
                        chave.formulario(),
                        chave.cnpj(),
                        chave.dataReferencia(),
                        chave.versao(),
                        idDocumento,
                        dataEntrega,
                        link,
                        tipoApresentacao)
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }
}
