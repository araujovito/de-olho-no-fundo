package br.dev.deolho.fundo.companhia;

/** As demonstrações da DFP e do ITR que a camada larga usa. */
public enum Demonstracao {
    BPA("Balanço Patrimonial Ativo"),
    BPP("Balanço Patrimonial Passivo"),
    DRE("Demonstração do Resultado");

    private final String nome;

    Demonstracao(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }

    /** Nome do CSV dentro do ZIP anual da DFP: {@code dfp_cia_aberta_BPA_con_2025.csv}. */
    public String arquivo(Base base, int ano) {
        return Formulario.DFP.arquivo(this, base, ano);
    }
}
