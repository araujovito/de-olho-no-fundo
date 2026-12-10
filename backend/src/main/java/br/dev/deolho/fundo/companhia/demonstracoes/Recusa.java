package br.dev.deolho.fundo.companhia.demonstracoes;

import br.dev.deolho.fundo.companhia.EntregaDfp;

/** Um documento recusado inteiro, com o motivo: nada dele é gravado. */
public record Recusa(EntregaDfp.Chave chave, String motivo) {}
