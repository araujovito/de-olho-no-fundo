package br.dev.deolho.fundo.companhia;

import java.time.LocalDate;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Um documento do IPE ({@code CIA_ABERTA/DOC/IPE}) como a CVM o lista: fato relevante ou comunicado ao mercado, com
 * as datas, a categoria, o tipo, a espécie e o assunto escritos pela companhia, e o link do documento na CVM. Nada é
 * resumido nem interpretado. {@code tipo}, {@code especie} e {@code assunto} são nulos quando vieram vazios.
 *
 * <p>{@code dataReferencia} é a data que a companhia informou e pode estar errada (há 3024 e 2924 nos arquivos de
 * 2024 a 2026); a data que a CVM registra é {@code dataEntrega}, e é por ela que a lista é ordenada.
 */
public record DocumentoIpe(
        String cnpj,
        String codigoCvm,
        String denominacao,
        LocalDate dataReferencia,
        LocalDate dataEntrega,
        String categoria,
        String tipo,
        String especie,
        String assunto,
        String tipoApresentacao,
        String protocolo,
        int versao,
        String link,
        String arquivo,
        int linha) {

    /**
     * O que decide se uma reimportação do mesmo link é igual ou conflitante. Arquivo e linha ficam de fora: a CVM
     * regera o arquivo do ano e as linhas mudam de lugar sem o documento mudar.
     */
    public String conteudo() {
        return Stream.of(
                        cnpj,
                        dataReferencia,
                        dataEntrega,
                        categoria,
                        tipo,
                        especie,
                        assunto,
                        tipoApresentacao,
                        protocolo,
                        versao,
                        link)
                .map(Objects::toString)
                .collect(Collectors.joining("|"));
    }
}
