package br.dev.deolho.fundo.companhia;

/**
 * Uma linha do cadastro de companhias abertas da CVM ({@code cad_cia_aberta.csv}), como veio. O cadastro repete o
 * CNPJ em várias linhas, uma por tipo de mercado e registro; {@code cnpj} é nulo quando o texto informado não é um
 * CNPJ válido.
 */
public record RegistroCadastro(
        int linha,
        String cnpjInformado,
        String cnpj,
        String denominacaoSocial,
        String codigoCvm,
        String setorAtividade,
        String situacao,
        String categoriaRegistro,
        String tipoMercado) {}
