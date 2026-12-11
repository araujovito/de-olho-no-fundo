package br.dev.deolho.fundo.companhia.demonstracoes;

import java.time.LocalDate;
import java.time.Period;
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
 *
 * <p>Como a versão sem contas não entra na coluna comparativa, uma publicação mais recente pode ter republicado o
 * período sem que se saiba com que valores (Aegea: a DFP 2025 v1, entregue em 11/04/2026, sem contas nos CSVs, trazia
 * 2024 reapresentado). Ela não é selecionada, mas é devolvida em {@link Consulta#posterioresSemContas()} quando vem
 * depois da selecionada e quando os documentos visíveis mostram o padrão: um documento do mesmo formulário que traz,
 * na coluna comparativa, o período à mesma distância da data de referência dele (DFP de 2024 com o comparativo de
 * 2023, logo DFP de 2025 com o de 2024).
 */
public final class Leituras {
    private Leituras() {}

    /** Uma publicação e o fim do período que ela traz. */
    public record Cobertura(Publicacao publicacao, LocalDate fim) {}

    /**
     * {@code periodo}: o pedido ou, se não houve pedido, o mais recente visível (nulo se nada é visível).
     * {@code versoes}: as publicações visíveis desse período, na ordem de publicação. {@code selecionada}: a última
     * delas, ou nulo. {@code posterioresSemContas}: versões sem contas de documentos posteriores, visíveis, que pelo
     * padrão trariam o período como comparativo e foram entregues depois da selecionada.
     */
    public record Consulta(
            List<LocalDate> periodosDisponiveis,
            LocalDate periodo,
            List<Publicacao> versoes,
            Publicacao selecionada,
            List<Publicacao> posterioresSemContas) {}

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
        var selecionada = versoes.isEmpty() ? null : versoes.getLast();
        var posteriores = new ArrayList<Publicacao>();
        if (alvo != null && todas.size() > comConteudo.size())
            for (var p : semConteudo)
                if (p.visivelEm(corte)
                        && p.dataReferenciaDocumento().isAfter(alvo)
                        && (selecionada == null || Publicacao.ORDEM.compare(p, selecionada) > 0)
                        && trariaComoComparativo(comConteudo, p, alvo, corte)) posteriores.add(p);
        posteriores.sort(Publicacao.ORDEM);
        return new Consulta(List.copyOf(periodos), alvo, List.copyOf(versoes), selecionada, List.copyOf(posteriores));
    }

    /** Algum documento visível do mesmo formulário traz na coluna comparativa o período à mesma distância? */
    static boolean trariaComoComparativo(List<Cobertura> comConteudo, Publicacao p, LocalDate alvo, LocalDate corte) {
        var distancia = Period.between(alvo, p.dataReferenciaDocumento());
        for (var c : comConteudo) {
            var q = c.publicacao();
            if (q.visivelEm(corte)
                    && q.coluna() == Coluna.PENULTIMO
                    && q.formulario() == p.formulario()
                    && Period.between(c.fim(), q.dataReferenciaDocumento()).equals(distancia)) return true;
        }
        return false;
    }
}
