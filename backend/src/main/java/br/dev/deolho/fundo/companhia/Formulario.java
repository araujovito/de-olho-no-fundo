package br.dev.deolho.fundo.companhia;

/**
 * Os dois formulários de demonstrações da CVM que a camada larga lê. Os ZIPs anuais têm a mesma estrutura (índice
 * com todas as versões entregues e um CSV por demonstração e base, só com a última versão); muda o prefixo dos
 * arquivos e a categoria do documento no índice.
 *
 * <ul>
 *   <li>{@code DFP}: Demonstrações Financeiras Padronizadas, anuais ({@code CIA_ABERTA/DOC/DFP}).
 *   <li>{@code ITR}: Informações Trimestrais, do 1º ao 3º trimestre do exercício ({@code CIA_ABERTA/DOC/ITR}); o
 *       4º trimestre não tem ITR, está na DFP.
 * </ul>
 */
public enum Formulario {
    DFP("dfp", "A DFP"),
    ITR("itr", "O ITR");

    private final String prefixo;
    private final String comArtigo;

    Formulario(String prefixo, String comArtigo) {
        this.prefixo = prefixo;
        this.comArtigo = comArtigo;
    }

    /** "A DFP" ou "O ITR", para os motivos escritos. */
    public String comArtigo() {
        return comArtigo;
    }

    /** Nome do ZIP anual na CVM: {@code itr_cia_aberta_2025.zip}. */
    public String zip(int ano) {
        return prefixo + "_cia_aberta_" + ano + ".zip";
    }

    /** Nome do índice dentro do ZIP: {@code itr_cia_aberta_2025.csv}. */
    public String arquivoIndice(int ano) {
        return prefixo + "_cia_aberta_" + ano + ".csv";
    }

    /** Nome do CSV de uma demonstração dentro do ZIP: {@code itr_cia_aberta_BPA_con_2025.csv}. */
    public String arquivo(Demonstracao demonstracao, Base base, int ano) {
        return prefixo + "_cia_aberta_" + demonstracao.name() + "_" + base.sufixo() + "_" + ano + ".csv";
    }
}
