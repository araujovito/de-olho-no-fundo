package br.dev.deolho.fundo.companhia.demonstracoes;

import br.dev.deolho.fundo.companhia.EntregaDfp;
import java.util.List;

/**
 * Uma versão entregue (linha do índice) com as contas que os CSVs trouxeram para ela. {@code conteudoSha256} resume
 * as contas sem arquivo nem linha: reimportar a mesma versão com o mesmo conteúdo não grava nada; com conteúdo
 * diferente, a importação falha em vez de sobrescrever.
 */
public record DocumentoLido(EntregaDfp entrega, List<ContaLida> contas, String conteudoSha256) {
    public DocumentoLido {
        contas = List.copyOf(contas);
        if (contas.isEmpty()) throw new IllegalArgumentException("documento sem contas");
    }
}
