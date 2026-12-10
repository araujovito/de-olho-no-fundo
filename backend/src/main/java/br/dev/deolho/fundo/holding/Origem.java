package br.dev.deolho.fundo.holding;

import java.time.LocalDate;

/**
 * De onde um número saiu: arquivo e linha (CSV da CVM), página (PDF), versão e identificador do documento, data de
 * entrega, SHA-256 do arquivo lido e o link. {@code rotulo} diz que tipo de fonte é ("CVM, ITR individual",
 * "CVM, nota explicativa", "gerencial, RI"), para a tela nunca misturar número contábil com gerencial sem aviso.
 *
 * <p>Campos que a fonte não tem ficam nulos (o quadro mensal do RI não tem página nem versão); nunca são inventados.
 */
public record Origem(
        String arquivo,
        Integer linha,
        Integer pagina,
        Integer versao,
        String documento,
        LocalDate entregaEm,
        String sha256,
        String url,
        String rotulo) {

    public Origem {
        if (rotulo == null || rotulo.isBlank()) throw new IllegalArgumentException("Origem sem rótulo");
        if (sha256 != null && !sha256.matches("[0-9a-f]{64}"))
            throw new IllegalArgumentException("SHA-256 inválido: " + sha256);
    }

    /** A mesma origem em outra página (os trechos do mesmo PDF). */
    public Origem naPagina(int outra) {
        return new Origem(arquivo, null, outra, versao, documento, entregaEm, sha256, url, rotulo);
    }

    public Origem comRotulo(String outro) {
        return new Origem(arquivo, linha, pagina, versao, documento, entregaEm, sha256, url, outro);
    }
}
