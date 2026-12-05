package br.dev.deolho.fundo.carteira;

import java.util.List;

/**
 * Resultado de uma regra que confere o próprio documento lido.
 *
 * <p>Uma regra {@link Gravidade#BLOQUEANTE} reprovada impede a importação: o documento foi lido de um jeito
 * que não se pode confiar. Uma regra {@link Gravidade#INFORMATIVA} reprovada é guardada como divergência:
 * o documento foi lido corretamente, e é ele que não fecha.
 */
public record Verificacao(String regra, Gravidade gravidade, boolean aprovada, String detalhe) {

    public enum Gravidade { BLOQUEANTE, INFORMATIVA }

    public static Verificacao bloqueante(String regra, boolean aprovada, String detalhe) {
        return new Verificacao(regra, Gravidade.BLOQUEANTE, aprovada, detalhe);
    }

    public static Verificacao informativa(String regra, boolean aprovada, String detalhe) {
        return new Verificacao(regra, Gravidade.INFORMATIVA, aprovada, detalhe);
    }

    public boolean bloqueia() {
        return gravidade == Gravidade.BLOQUEANTE && !aprovada;
    }

    /** Lança {@link DocumentoRecusado} se alguma regra bloqueante foi reprovada. */
    public static void exigir(String documento, List<Verificacao> verificacoes) {
        var falhas = verificacoes.stream().filter(Verificacao::bloqueia).toList();
        if (!falhas.isEmpty()) throw new DocumentoRecusado(documento, falhas);
    }
}
