package br.dev.deolho.fundo.companhia.governanca;

import java.time.LocalDate;

/** Um documento de um formulário: companhia, data de referência e versão. É o que liga o detalhe ao índice. */
public record Chave(Formulario formulario, String cnpj, LocalDate dataReferencia, int versao) {}
