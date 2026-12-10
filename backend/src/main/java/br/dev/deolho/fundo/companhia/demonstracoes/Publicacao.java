package br.dev.deolho.fundo.companhia.demonstracoes;

import br.dev.deolho.fundo.companhia.Formulario;
import java.time.LocalDate;
import java.util.Comparator;

/**
 * Uma publicação de um período: a versão de um documento (DFP ou ITR) e a coluna em que o período aparece nele.
 * O mesmo período pode ser publicado várias vezes: em versões novas do mesmo documento e, como coluna comparativa
 * ({@link Coluna#PENULTIMO}), no documento seguinte. {@code conteudoPublicado} é falso quando o índice prova a
 * entrega, mas os CSVs lidos não trazem as contas dessa versão.
 */
public record Publicacao(
        Formulario formulario,
        LocalDate dataReferenciaDocumento,
        int versao,
        long idDocumento,
        LocalDate entrega,
        Coluna coluna,
        boolean conteudoPublicado) {

    /**
     * Ordem de publicação: data de entrega; no mesmo dia, o número do documento na CVM (sequencial), depois a versão.
     * A data de entrega da CVM não tem hora: duas entregas no mesmo dia (Alpargatas, DFP 2024 v1 e v2, 24/02/2025)
     * ficam na ordem do número do documento.
     */
    public static final Comparator<Publicacao> ORDEM = Comparator.comparing(Publicacao::entrega)
            .thenComparingLong(Publicacao::idDocumento)
            .thenComparingInt(Publicacao::versao)
            .thenComparing(Publicacao::coluna);

    /** Visível numa consulta com data de corte: entregue até o dia do corte, inclusive. Sem corte, tudo é visível. */
    public boolean visivelEm(LocalDate corte) {
        return corte == null || !entrega.isAfter(corte);
    }
}
