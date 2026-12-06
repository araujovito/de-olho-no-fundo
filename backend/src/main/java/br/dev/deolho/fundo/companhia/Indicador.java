package br.dev.deolho.fundo.companhia;

import java.util.EnumSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Os números da camada larga e a conta de onde cada um sai. A conta é reconhecida pelo código <em>e</em> pela
 * descrição exata de conta fixa do plano da CVM ({@code ST_CONTA_FIXA = S}); uma conta parecida com outro nome
 * nunca é usada no lugar. Os códigos e descrições foram conferidos nos arquivos da DFP de 2023 a 2025
 * (docs/companhias.md).
 *
 * <p>Onde o plano de contas não tem a conta (receita de venda e empréstimos e financiamentos em bancos e
 * seguradoras), o número fica "não se aplica".
 */
public enum Indicador {
    ATIVO_TOTAL(Demonstracao.BPA, "Ativo total", "1", c -> c.equals("1"), Set.of("Ativo Total"), todos()),
    CAIXA_E_EQUIVALENTES(
            Demonstracao.BPA,
            "Caixa e equivalentes de caixa",
            "1.01 ou 1.01.01",
            c -> c.equals("1.01") || c.equals("1.01.01"),
            Set.of("Caixa e Equivalentes de Caixa"),
            todos()),
    EMPRESTIMOS_CIRCULANTE(
            Demonstracao.BPP,
            "Empréstimos e financiamentos, circulante",
            "2.01.04",
            c -> c.equals("2.01.04"),
            Set.of("Empréstimos e Financiamentos"),
            EnumSet.of(Plano.EMPRESAS)),
    EMPRESTIMOS_NAO_CIRCULANTE(
            Demonstracao.BPP,
            "Empréstimos e financiamentos, não circulante",
            "2.02.01",
            c -> c.equals("2.02.01"),
            Set.of("Empréstimos e Financiamentos"),
            EnumSet.of(Plano.EMPRESAS)),
    PATRIMONIO_LIQUIDO(
            Demonstracao.BPP,
            "Patrimônio líquido",
            "2.xx (nível 2)",
            c -> c.startsWith("2.") && LinhaDfp.nivel(c) == 2,
            Set.of("Patrimônio Líquido Consolidado", "Patrimônio Líquido"),
            todos()),
    RECEITA(
            Demonstracao.DRE,
            "Receita de venda de bens e/ou serviços",
            "3.01",
            c -> c.equals("3.01"),
            Set.of("Receita de Venda de Bens e/ou Serviços"),
            EnumSet.of(Plano.EMPRESAS)),
    LUCRO_LIQUIDO(
            Demonstracao.DRE,
            "Lucro ou prejuízo do período",
            "3.xx (nível 2)",
            c -> c.startsWith("3.") && LinhaDfp.nivel(c) == 2,
            Set.of(
                    "Lucro/Prejuízo Consolidado do Período",
                    "Lucro/Prejuízo do Período",
                    "Lucro ou Prejuízo Líquido Consolidado do Período",
                    "Lucro ou Prejuízo Líquido do Período"),
            todos());

    private final Demonstracao demonstracao;
    private final String rotulo;
    private final String codigos;
    private final Predicate<String> codigo;
    private final Set<String> descricoes;
    private final Set<Plano> planos;

    Indicador(
            Demonstracao demonstracao,
            String rotulo,
            String codigos,
            Predicate<String> codigo,
            Set<String> descricoes,
            Set<Plano> planos) {
        this.demonstracao = demonstracao;
        this.rotulo = rotulo;
        this.codigos = codigos;
        this.codigo = codigo;
        this.descricoes = descricoes;
        this.planos = planos;
    }

    private static Set<Plano> todos() {
        return EnumSet.of(Plano.EMPRESAS, Plano.INSTITUICAO_FINANCEIRA, Plano.SEGURADORA);
    }

    public Demonstracao demonstracao() {
        return demonstracao;
    }

    public String rotulo() {
        return rotulo;
    }

    /** O código ou a regra de código, para a documentação e o motivo de "não localizado". */
    public String codigos() {
        return codigos;
    }

    public Set<String> descricoes() {
        return descricoes;
    }

    /** Os números que saem da DRE (receita e lucro): no ITR, têm o período do trimestre e o acumulado. */
    public static Set<Indicador> daDre() {
        var dre = EnumSet.noneOf(Indicador.class);
        for (var i : values()) if (i.demonstracao == Demonstracao.DRE) dre.add(i);
        return dre;
    }

    public boolean aplicaSe(Plano plano) {
        return planos.contains(plano);
    }

    /** A linha é a conta deste indicador: mesma demonstração, conta fixa, código e descrição exata. */
    public boolean reconhece(LinhaDfp linha) {
        return linha.demonstracao() == demonstracao
                && linha.contaFixa()
                && codigo.test(linha.codigoConta())
                && descricoes.contains(linha.descricaoConta());
    }
}
