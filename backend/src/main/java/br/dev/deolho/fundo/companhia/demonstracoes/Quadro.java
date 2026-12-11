package br.dev.deolho.fundo.companhia.demonstracoes;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.Formulario;
import java.util.Locale;

/**
 * As oito demonstrações da DFP e do ITR que a CVM publica em CSV, cada uma num arquivo por escopo (individual e
 * consolidado). O nome do enum é o pedaço do nome do arquivo ({@code itr_cia_aberta_DFC_MI_con_2026.csv}).
 *
 * <p>BPA e BPP são saldos na data de fim do exercício: o arquivo não tem {@code DT_INI_EXERC}. As outras são fluxos de
 * um período, com início e fim. A DMPL tem também {@code COLUNA_DF}, o componente do patrimônio (capital, reservas,
 * lucros acumulados...): a mesma conta aparece uma vez por componente.
 */
public enum Quadro {
    BPA("Balanço Patrimonial Ativo"),
    BPP("Balanço Patrimonial Passivo"),
    DRE("Demonstração do Resultado"),
    DRA("Demonstração do Resultado Abrangente"),
    DFC_MD("Demonstração do Fluxo de Caixa, método direto"),
    DFC_MI("Demonstração do Fluxo de Caixa, método indireto"),
    DMPL("Demonstração das Mutações do Patrimônio Líquido"),
    DVA("Demonstração do Valor Adicionado");

    private final String nome;

    Quadro(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }

    /** Fluxo de um período (tem {@code DT_INI_EXERC}); BPA e BPP são saldos. */
    public boolean temInicio() {
        return this != BPA && this != BPP;
    }

    /** Só a DMPL tem {@code COLUNA_DF}. */
    public boolean temColunaDf() {
        return this == DMPL;
    }

    /** Nome do CSV dentro do ZIP anual: {@code dfp_cia_aberta_DMPL_ind_2025.csv}. */
    public String arquivo(Formulario formulario, Base base, int ano) {
        return formulario.name().toLowerCase(Locale.ROOT) + "_cia_aberta_" + name() + "_" + base.sufixo() + "_" + ano
                + ".csv";
    }

    /** O parâmetro da API: o nome do enum, sem diferença de caixa e com hífen no lugar do sublinhado. */
    public static Quadro doParametro(String informado) {
        if (informado == null) throw new IllegalArgumentException("demonstração não informada");
        var nome = informado.strip().toUpperCase(Locale.ROOT).replace('-', '_');
        for (var q : values()) if (q.name().equals(nome)) return q;
        throw new IllegalArgumentException("demonstração desconhecida: " + informado);
    }

    /** O escopo da API: {@code ind} ou {@code con} (ou o nome por extenso). */
    public static Base escopo(String informado) {
        if (informado == null) throw new IllegalArgumentException("escopo não informado");
        var e = informado.strip().toLowerCase(Locale.ROOT);
        return switch (e) {
            case "ind", "individual" -> Base.INDIVIDUAL;
            case "con", "consolidado" -> Base.CONSOLIDADO;
            default -> throw new IllegalArgumentException("escopo desconhecido: " + informado);
        };
    }
}
