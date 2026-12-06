package br.dev.deolho.fundo.companhia;

import java.time.LocalDate;

/**
 * Uma linha do índice da DFP ({@code dfp_cia_aberta_AAAA.csv}): uma versão entregue do documento, com a data de
 * recebimento na CVM e o link do documento no sistema da CVM. O índice lista todas as versões; as demonstrações do
 * mesmo ZIP trazem só a última.
 */
public record EntregaDfp(
        String cnpj,
        LocalDate dataReferencia,
        int versao,
        String denominacao,
        String codigoCvm,
        long idDocumento,
        LocalDate dataEntrega,
        String linkDocumento,
        String arquivo,
        int linha) {

    /** Chave do documento: companhia, data de referência e versão. */
    public Chave chave() {
        return new Chave(cnpj, dataReferencia, versao);
    }

    public record Chave(String cnpj, LocalDate dataReferencia, int versao) {}
}
