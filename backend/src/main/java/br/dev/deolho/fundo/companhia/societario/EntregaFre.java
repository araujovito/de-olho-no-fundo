package br.dev.deolho.fundo.companhia.societario;

import java.time.LocalDate;

/**
 * Uma versão entregue do Formulário de Referência (FRE), como o índice anual da CVM ({@code fre_cia_aberta_AAAA.csv})
 * a lista. O índice tem todas as versões; os CSVs de conteúdo trazem só a mais recente de cada companhia e data de
 * referência.
 *
 * <p>A chave é o {@code idDocumento}: no índice de 2026 há duas companhias (B3 e Energisa Minas Rio) com dois
 * documentos diferentes na mesma versão 1. {@code dataReferencia} é o fim do exercício a que o FRE se refere (em geral
 * 31/12 do ano do arquivo, posterior à entrega); a data que vale para dizer "quando a companhia declarou" é
 * {@code dataEntrega}.
 */
public record EntregaFre(
        String cnpj,
        LocalDate dataReferencia,
        int versao,
        String denominacao,
        String codigoCvm,
        String categoria,
        long idDocumento,
        LocalDate dataEntrega,
        String link,
        String arquivo,
        int linha) {}
