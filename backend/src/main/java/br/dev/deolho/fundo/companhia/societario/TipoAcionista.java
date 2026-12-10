package br.dev.deolho.fundo.companhia.societario;

import java.util.regex.Pattern;

/**
 * Como uma linha de {@code posicao_acionaria} é tratada. Pessoa física nunca sai daqui com nome nem CPF: ela só existe
 * agregada ({@link #PESSOAS_FISICAS}), por acionista de cima e por classe de ação.
 */
public enum TipoAcionista {
    /** Pessoa jurídica, pelo nome e, quando o documento é um CNPJ válido, pelo CNPJ. */
    PJ,
    /** As pessoas físicas de um mesmo nível, agregadas: quantidade de pessoas e somas por classe. */
    PESSOAS_FISICAS,
    /** A linha "Outros" que a CVM pede em cada nível. */
    OUTROS,
    /** A linha "Ações Tesouraria". */
    TESOURARIA;

    /** CPF formatado ({@code 000.000.000-00}) ou com 11 dígitos em qualquer formatação. */
    static final Pattern CPF = Pattern.compile("(?<![0-9])[0-9]{3}\\.?[0-9]{3}\\.?[0-9]{3}-?[0-9]{2}(?![0-9])");

    /**
     * A regra, na ordem: (1) {@code Tipo_Pessoa_Acionista = PF} é pessoa física; (2) um documento com 11 dígitos, ou um
     * nome com algo no formato de CPF, também é tratado como pessoa física, mesmo que o tipo diga outra coisa: na
     * dúvida, agrega-se; (3) {@code PJ} é pessoa jurídica; (4) sem tipo, só "Ações Tesouraria" e "Outros" são aceitos
     * (é o que os arquivos de 2023 a 2026 trazem). Qualquer outra combinação devolve nulo, e o documento é recusado.
     */
    static TipoAcionista classificar(String tipoPessoa, String documento, String nome) {
        var tipo = tipoPessoa == null ? "" : tipoPessoa.strip();
        var digitos = documento == null ? "" : documento.replaceAll("[^0-9]", "");
        if (tipo.equals("PF")
                || digitos.length() == 11
                || (nome != null && CPF.matcher(nome).find())) return PESSOAS_FISICAS;
        if (tipo.equals("PJ")) return PJ;
        if (!tipo.isEmpty() || !digitos.isEmpty() || nome == null) return null;
        var n = nome.strip();
        if (n.equalsIgnoreCase("Ações Tesouraria")) return TESOURARIA;
        if (n.equalsIgnoreCase("Outros")) return OUTROS;
        return null;
    }
}
