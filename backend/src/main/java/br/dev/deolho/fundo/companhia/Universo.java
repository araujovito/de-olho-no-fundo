package br.dev.deolho.fundo.companhia;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * O critério público do universo de companhias (docs/ROTEIRO.md, Fase 9; docs/companhias.md): registro ativo na CVM,
 * categoria A e negociação em bolsa, tudo como o cadastro da CVM declara. Nenhuma companhia entra ou sai por
 * escolha pessoal.
 *
 * <p>O cadastro tem uma linha por tipo de mercado: a mesma companhia aparece com "BOLSA" e "BALCÃO ORGANIZADO".
 * O universo é contado por CNPJ; a linha que satisfaz o critério é a que fica como origem.
 */
public final class Universo {
    public static final String SITUACAO = "ATIVO";
    public static final String CATEGORIA = "Categoria A";
    public static final String MERCADO = "BOLSA";

    private Universo() {}

    public static boolean noCriterio(RegistroCadastro r) {
        return SITUACAO.equals(r.situacao())
                && CATEGORIA.equals(r.categoriaRegistro())
                && MERCADO.equals(r.tipoMercado());
    }

    /**
     * As linhas que satisfazem o critério, uma por CNPJ. Recusa o cadastro se uma delas não tiver CNPJ válido ou
     * se o mesmo CNPJ satisfizer o critério em duas linhas: escolher uma seria palpite.
     */
    public static List<RegistroCadastro> selecionar(List<RegistroCadastro> cadastro) {
        var vistos = new HashSet<String>();
        var universo = new ArrayList<RegistroCadastro>();
        for (var r : cadastro) {
            if (!noCriterio(r)) continue;
            if (r.cnpj() == null)
                throw new IllegalArgumentException(
                        "CNPJ inválido na linha " + r.linha() + " do cadastro: " + r.cnpjInformado());
            if (!vistos.add(r.cnpj()))
                throw new IllegalArgumentException(
                        "CNPJ " + r.cnpj() + " satisfaz o critério em mais de uma linha do cadastro");
            universo.add(r);
        }
        return List.copyOf(universo);
    }
}
