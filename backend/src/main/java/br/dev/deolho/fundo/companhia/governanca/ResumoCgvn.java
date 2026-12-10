package br.dev.deolho.fundo.companhia.governanca;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Contagem das respostas de um CGVN por {@link Adocao}. É cálculo sobre as linhas; todas as adoções aparecem. */
public final class ResumoCgvn {
    private ResumoCgvn() {}

    public static Map<Adocao, Integer> contar(List<PraticaCgvn> praticas) {
        var contagem = new EnumMap<Adocao, Integer>(Adocao.class);
        for (var a : Adocao.values()) contagem.put(a, 0);
        for (var p : praticas) contagem.merge(p.adocao(), 1, Integer::sum);
        return contagem;
    }
}
