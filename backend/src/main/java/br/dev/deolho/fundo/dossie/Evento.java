package br.dev.deolho.fundo.dossie;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Um evento de crédito de um devedor, com o trecho literal do documento que o sustenta.
 *
 * <ul>
 *   <li>{@code dataBase}: a data a que o evento se refere para ordenar a linha do tempo. No Informe Mensal é a
 *       competência; nos outros documentos, a data do fato quando o trecho a traz, senão a data de entrega.
 *   <li>{@code dataFato}: só quando o trecho diz a data (por exemplo, o resgate de 30/11/2026).
 *   <li>{@code dataDocumento}: a entrega no Fundos.NET; nula nos documentos do fundo que a listagem não data.
 * </ul>
 */
public record Evento(
        String chave,
        String codigo,
        TipoEvento tipo,
        LocalDate dataFato,
        LocalDate dataDocumento,
        LocalDate dataBase,
        long documentoId,
        String rotuloDocumento,
        String link,
        String trecho,
        String observacao,
        DetalheInforme informe) {

    public Evento {
        if (trecho == null || trecho.isBlank()) throw new IllegalArgumentException("Evento sem trecho: " + chave);
        if (dataBase == null) throw new IllegalArgumentException("Evento sem data-base: " + chave + " " + documentoId);
    }

    /** O que o Informe Mensal declara, campo a campo, quando o evento vem dele. */
    public record DetalheInforme(
            String situacao,
            LocalDate competencia,
            LocalDate vencimento,
            List<String> seriesDoInforme,
            BigDecimal direitosCreditoriosVencidosNaoPagos,
            BigDecimal valorParcelasEmAtraso,
            String nota) {
        public DetalheInforme {
            seriesDoInforme = List.copyOf(seriesDoInforme);
        }
    }

    /** Trecho de documento lido que não sustenta nenhum dos tipos de evento (pauta de assembleia, anuência de imóvel). */
    public record Citado(
            String chave,
            long documentoId,
            String rotuloDocumento,
            LocalDate dataDocumento,
            String link,
            String trecho,
            String motivo) {}
}
