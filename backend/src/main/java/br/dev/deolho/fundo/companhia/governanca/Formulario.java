package br.dev.deolho.fundo.companhia.governanca;

import java.util.List;

/**
 * Os formulários da CVM lidos na governança, com as colunas do índice de cada um (os nomes mudam de um conjunto para
 * outro: o FRE e o FCA usam {@code CNPJ_CIA}, o CGVN e o VLMO, {@code CNPJ_Companhia}).
 *
 * <p>O identificador do documento é o {@code ID_DOC} (FRE, FCA) ou o {@code ID_Documento} (CGVN). O VLMO não tem esse
 * campo: o identificador é o protocolo de entrega, que aparece também no link.
 */
public enum Formulario {
    FRE("fre", "CNPJ_CIA", "DT_REFER", "VERSAO", "DENOM_CIA", "ID_DOC", "DT_RECEB", "LINK_DOC", null),
    FCA("fca", "CNPJ_CIA", "DT_REFER", "VERSAO", "DENOM_CIA", "ID_DOC", "DT_RECEB", "LINK_DOC", null),
    CGVN(
            "cgvn",
            "CNPJ_Companhia",
            "Data_Referencia",
            "Versao",
            "Nome_Empresarial",
            "ID_Documento",
            "Data_Entrega",
            "Link_Download",
            null),
    VLMO(
            "vlmo",
            "CNPJ_Companhia",
            "Data_Referencia",
            "Versao",
            "Nome_Companhia",
            "Protocolo_Entrega",
            "Data_Entrega",
            "Link_Download",
            "Tipo_Apresentacao");

    final String prefixo;
    final String cnpj;
    final String referencia;
    final String versao;
    final String nome;
    final String id;
    final String entrega;
    final String link;
    final String apresentacao;

    Formulario(
            String prefixo,
            String cnpj,
            String referencia,
            String versao,
            String nome,
            String id,
            String entrega,
            String link,
            String apresentacao) {
        this.prefixo = prefixo;
        this.cnpj = cnpj;
        this.referencia = referencia;
        this.versao = versao;
        this.nome = nome;
        this.id = id;
        this.entrega = entrega;
        this.link = link;
        this.apresentacao = apresentacao;
    }

    /** O ZIP anual no portal de dados abertos ({@code fre_cia_aberta_2026.zip}). */
    public String zip(int ano) {
        return prefixo + "_cia_aberta_" + ano + ".zip";
    }

    /** O CSV do índice dentro do ZIP ({@code fre_cia_aberta_2026.csv}). */
    public String indice(int ano) {
        return prefixo + "_cia_aberta_" + ano + ".csv";
    }

    /** Um CSV de detalhe dentro do ZIP ({@code fre_cia_aberta_auditor_2026.csv}). */
    public String arquivo(String parte, int ano) {
        return prefixo + "_cia_aberta_" + parte + "_" + ano + ".csv";
    }

    List<String> colunasIndice() {
        return apresentacao == null
                ? List.of(cnpj, referencia, versao, nome, id, entrega, link)
                : List.of(cnpj, referencia, versao, nome, id, entrega, link, apresentacao);
    }
}
