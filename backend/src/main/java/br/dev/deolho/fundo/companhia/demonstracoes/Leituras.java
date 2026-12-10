package br.dev.deolho.fundo.companhia.demonstracoes;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * As duas leituras de um período, sobre as publicações de uma companhia numa demonstração e num escopo:
 *
 * <ul>
 *   <li><b>última versão</b> (sem data de corte): a publicação mais recente do período, que é a reapresentação
 *       quando houve uma;
 *   <li><b>como divulgado na época</b> (com data de corte): a publicação mais recente entre as entregues até o corte.
 *       Nada entregue depois do corte entra: nem a versão, nem a lista de versões, nem a lista de períodos.
 * </ul>
 *
 * <p>Uma versão sem contas nos dados abertos ({@code conteudoPublicado = false}) continua sendo publicação: se ela é
 * a vigente, a leitura fica sem contas e diz por quê, em vez de cair para uma versão anterior. Ela conta só no período
 * do próprio documento (coluna {@code ÚLTIMO}): sem as contas, não se sabe o que a coluna comparativa dela trazia. E
 * só entra se a companhia tem contas nesta demonstração e neste escopo em algum documento visível no corte, para não
 * abrir um período de uma demonstração que a companhia não entrega (a NTS não tem consolidado). A regra olha só o
 * que é visível: nem a estrutura de um documento posterior ao corte é usada.
 */
public final class Leituras {
    private Leituras() {}

    /** Uma publicação e o fim do período que ela traz. */
    public record Cobertura(Publicacao publicacao, LocalDate fim) {}

    /**
     * {@code periodo}: o pedido ou, se não houve pedido, o mais recente visível (nulo se nada é visível).
     * {@code versoes}: as publicações visíveis desse período, na ordem de publicação. {@code selecionada}: a última
     * delas, ou nulo.
     */
    public record Consulta(
            List<LocalDate> periodosDisponiveis, LocalDate periodo, List<Publicacao> versoes, Publicacao selecionada) {}

    public static Consulta consultar(
            List<Cobertura> comConteudo, List<Publicacao> semConteudo, LocalDate periodo, LocalDate corte) {
        var todas = new ArrayList<Cobertura>(comConteudo);
        if (comConteudo.stream().anyMatch(c -> c.publicacao().visivelEm(corte)))
            for (var p : semConteudo) {
                if (p.conteudoPublicado() || p.coluna() != Coluna.ULTIMO)
                    throw new IllegalArgumentException("publicação sem conteúdo deve ser do ÚLTIMO e sem contas: " + p);
                todas.add(new Cobertura(p, p.dataReferenciaDocumento()));
            }
        var periodos = new TreeSet<LocalDate>();
        for (var c : todas) if (c.publicacao().visivelEm(corte)) periodos.add(c.fim());
        var alvo = periodo != null ? periodo : periodos.isEmpty() ? null : periodos.last();
        var versoes = new ArrayList<Publicacao>();
        for (var c : todas) if (c.publicacao().visivelEm(corte) && c.fim().equals(alvo)) versoes.add(c.publicacao());
        versoes.sort(Publicacao.ORDEM);
        return new Consulta(
                List.copyOf(periodos), alvo, List.copyOf(versoes), versoes.isEmpty() ? null : versoes.getLast());
    }
}
