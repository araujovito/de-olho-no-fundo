package br.dev.deolho.fundo.companhia;

import java.util.List;
import java.util.Set;

/**
 * O plano de contas que a companhia usou na DFP, identificado pela estrutura que ela entregou, não pelo nome nem
 * pelo setor: a descrição da conta fixa 3.01 da DRE. Nos arquivos de 2023 a 2025 aparecem três planos; as
 * descrições abaixo são as que constam neles (docs/companhias.md).
 */
public enum Plano {
    EMPRESAS("comercial, industrial e outras", Set.of("Receita de Venda de Bens e/ou Serviços")),
    INSTITUICAO_FINANCEIRA(
            "instituição financeira",
            Set.of("Receitas de Intermediação Financeira", "Receitas da Intermediação Financeira")),
    SEGURADORA("seguradora", Set.of("Receitas das Atividades Seguradoras/Resseguradoras")),
    NAO_IDENTIFICADO("não identificado", Set.of());

    private final String nome;
    private final Set<String> descricoes301;

    Plano(String nome, Set<String> descricoes301) {
        this.nome = nome;
        this.descricoes301 = descricoes301;
    }

    public String nome() {
        return nome;
    }

    public boolean identificado() {
        return this != NAO_IDENTIFICADO;
    }

    /** Pela conta fixa 3.01 da DRE; mais de uma descrição, ou uma desconhecida, deixa o plano não identificado. */
    public static Plano identificar(List<LinhaDfp> linhas) {
        var descricoes = linhas.stream()
                .filter(l -> l.demonstracao() == Demonstracao.DRE
                        && l.contaFixa()
                        && l.codigoConta().equals("3.01"))
                .map(LinhaDfp::descricaoConta)
                .distinct()
                .toList();
        if (descricoes.size() != 1) return NAO_IDENTIFICADO;
        for (var plano : values()) if (plano.descricoes301.contains(descricoes.getFirst())) return plano;
        return NAO_IDENTIFICADO;
    }
}
