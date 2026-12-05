package br.dev.deolho.fundo.carteira.rastreabilidade;

import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Quanto da carteira de um fundo, num trimestre, é rastreável até o devedor: o valor das posições da CDA que a
 * conciliação ligou a uma linha do Relatório Gerencial, dividido pelo PL da mesma CDA.
 *
 * <p>Numerador e denominador vêm do mesmo documento (a CDA entregue à CVM), em reais, sem arredondar. O
 * relatório entra só para decidir quais posições têm devedor conhecido. Caixa, títulos públicos e o que a
 * conciliação deixou como sobra ficam fora do numerador; é isso que a métrica mede.
 *
 * @param situacao             se houve medida e, se não, por quê
 * @param plCda                PL declarado na CDA, em reais; ausente se não há CDA
 * @param valorConciliado      soma das posições da CDA ligadas a um devedor, em reais (crédito + cotas)
 * @param valorCredito         parte do conciliado em títulos de crédito (CRA, CRI, CPR)
 * @param valorCotas           parte do conciliado em cotas de outros fundos, ligadas a uma linha de cota do
 *                             relatório: rastreável até o fundo investido, não até as empresas dentro dele
 * @param pares                pares formados pela conciliação
 * @param linhasRelatorio      linhas extraídas da tabela de devedores
 * @param motivo               explicação, sempre preenchida quando não houve medida
 */
public record Rastreabilidade(
        YearMonth competencia,
        Situacao situacao,
        Optional<BigDecimal> plCda,
        BigDecimal valorConciliado,
        BigDecimal valorCredito,
        BigDecimal valorCotas,
        int pares,
        int linhasRelatorio,
        String motivo) {

    public enum Situacao {
        /** CDA e relatório lidos e conciliados. */
        MEDIDA,
        /** O relatório da gestora não traz tabela por devedor: a métrica é 0%, não falta. */
        SEM_TABELA_POR_DEVEDOR,
        /** Falta a CDA ou o relatório da competência: sem número. */
        DOCUMENTO_AUSENTE,
        /** A leitura do relatório não passou na autoverificação: sem número, porque a leitura não é confiável. */
        LEITURA_RECUSADA
    }

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    public Rastreabilidade {
        if (situacao != Situacao.MEDIDA && (motivo == null || motivo.isBlank()))
            throw new IllegalArgumentException("sem medida, o motivo é obrigatório");
        if (valorCredito.add(valorCotas).compareTo(valorConciliado) != 0)
            throw new IllegalArgumentException("crédito + cotas difere do conciliado");
    }

    /**
     * Mede um trimestre. A leitura do relatório passa antes pela autoverificação bloqueante (tabela encontrada,
     * linhas completas, soma das linhas contra o total): se ela falha, não há medida.
     */
    public static Rastreabilidade medir(
            CarteiraCda cda, RelatorioGerencial relatorio, ResultadoConciliacao conciliacao) {
        if (!cda.competencia().equals(conciliacao.competencia()))
            throw new IllegalArgumentException(
                    "conciliação de " + conciliacao.competencia() + " para a CDA de " + cda.competencia());
        var falhas = relatorio.verificar(Optional.of(cda.patrimonioLiquido())).stream()
                .filter(Verificacao::bloqueia)
                .map(v -> v.regra() + ": " + v.detalhe())
                .collect(Collectors.joining("; "));
        if (!falhas.isEmpty()) return recusada(cda.competencia(), cda.patrimonioLiquido(), falhas);
        var credito = BigDecimal.ZERO;
        var cotas = BigDecimal.ZERO;
        for (var par : conciliacao.pares()) {
            if (par.posicao() instanceof PosicaoCda.CotaDeFundo)
                cotas = cotas.add(par.posicao().valor());
            else credito = credito.add(par.posicao().valor());
        }
        return new Rastreabilidade(
                cda.competencia(),
                Situacao.MEDIDA,
                Optional.of(cda.patrimonioLiquido()),
                credito.add(cotas),
                credito,
                cotas,
                conciliacao.pares().size(),
                relatorio.linhas().size(),
                "");
    }

    public static Rastreabilidade semTabelaPorDevedor(YearMonth competencia, BigDecimal plCda, String motivo) {
        return new Rastreabilidade(
                competencia,
                Situacao.SEM_TABELA_POR_DEVEDOR,
                Optional.of(plCda),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                0,
                0,
                motivo);
    }

    public static Rastreabilidade ausente(YearMonth competencia, Optional<BigDecimal> plCda, String motivo) {
        return new Rastreabilidade(
                competencia,
                Situacao.DOCUMENTO_AUSENTE,
                plCda,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                0,
                0,
                motivo);
    }

    public static Rastreabilidade recusada(YearMonth competencia, BigDecimal plCda, String motivo) {
        return new Rastreabilidade(
                competencia,
                Situacao.LEITURA_RECUSADA,
                Optional.of(plCda),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                0,
                0,
                motivo);
    }

    /** Há número para comparar: medida, ou 0% por falta de tabela por devedor. */
    public boolean comparavel() {
        return situacao == Situacao.MEDIDA || situacao == Situacao.SEM_TABELA_POR_DEVEDOR;
    }

    /** Percentual do PL rastreável, com duas casas; vazio quando não há número (documento ausente, leitura recusada). */
    public Optional<BigDecimal> percentualDoPl() {
        if (!comparavel()) return Optional.empty();
        var pl = plCda.orElseThrow();
        return Optional.of(
                pl.signum() == 0
                        ? BigDecimal.ZERO.setScale(2)
                        : valorConciliado.multiply(CEM).divide(pl, 2, RoundingMode.HALF_UP));
    }

    /** O mesmo, só da parte em crédito (sem as cotas de outros fundos). */
    public Optional<BigDecimal> percentualCreditoDoPl() {
        if (!comparavel()) return Optional.empty();
        var pl = plCda.orElseThrow();
        return Optional.of(
                pl.signum() == 0
                        ? BigDecimal.ZERO.setScale(2)
                        : valorCredito.multiply(CEM).divide(pl, 2, RoundingMode.HALF_UP));
    }
}
