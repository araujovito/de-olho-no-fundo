package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Monta uma CDA e um relatório sintéticos, com a mesma forma dos documentos reais. */
final class Cenario {
    private static final Aplicacao APLICACAO = new Aplicacao(null, BigDecimal.ONE, 0, false);
    private static final Retangulo ORIGEM = new Retangulo(1, 0, 0, 1, 1);

    final List<PosicaoCda> posicoes = new ArrayList<>();
    final List<Linha> linhas = new ArrayList<>();
    private BigDecimal pl;
    private YearMonth competencia = YearMonth.of(2026, 9);
    private Retangulo origem = ORIGEM;

    /** Competência da CDA (padrão: set/2026). Para montar trimestres encadeados com histórico. */
    Cenario em(YearMonth competencia) {
        this.competencia = competencia;
        return this;
    }

    /** CRA na CDA: 100% do DI + spread (ou sem cupom, se {@code spread} for null). Valor em reais. */
    Cenario cra(String spread, String valorReais) {
        return cra(spread, valorReais, LocalDate.of(2030, 1, 1));
    }

    /** CRA com vencimento próprio: o vencimento entra no {@link IdentificadorEstavel}, e o padrão é o mesmo para todos. */
    Cenario cra(String spread, String valorReais, LocalDate vencimento) {
        return cra(spread, valorReais, vencimento, APLICACAO);
    }

    /** CRA com a quantidade declarada ({@code QTDE_POS_FIM}): para conferir a continuidade do título entre trimestres. */
    Cenario cra(String spread, String valorReais, LocalDate vencimento, String quantidade) {
        return cra(spread, valorReais, vencimento, new Aplicacao(null, new BigDecimal(quantidade), 0, false));
    }

    private Cenario cra(String spread, String valorReais, LocalDate vencimento, Aplicacao aplicacao) {
        int n = posicoes.size() + 1;
        posicoes.add(new CreditoPrivado(
                n,
                "LISTA_ATIV/TIT_AGRO_CRED_PRIV[" + n + "]",
                36,
                new Parte("02773542000122", "OPEA SECURITIZADORA S.A."),
                vencimento,
                new Remuneracao.PosFixada("OUT", new BigDecimal("100"), spread == null ? null : new BigDecimal(spread)),
                true,
                new BigDecimal(valorReais),
                aplicacao));
        return this;
    }

    /** CRA na CDA com percentual do DI e cupom zero (ex.: 106,5% do DI + 0). */
    Cenario craPercentual(String percentual, String valorReais) {
        int n = posicoes.size() + 1;
        posicoes.add(new CreditoPrivado(
                n,
                "LISTA_ATIV/TIT_AGRO_CRED_PRIV[" + n + "]",
                36,
                new Parte("10753164000143", "ECO SECURITIZADORA"),
                LocalDate.of(2030, 1, 1),
                new Remuneracao.PosFixada("OUT", new BigDecimal(percentual), BigDecimal.ZERO),
                true,
                new BigDecimal(valorReais),
                APLICACAO));
        return this;
    }

    Cenario cota(String cnpj, String valorReais) {
        int n = posicoes.size() + 1;
        posicoes.add(new CotaDeFundo(n, "LISTA_ATIV/COTAS[" + n + "]", cnpj, new BigDecimal(valorReais), APLICACAO));
        return this;
    }

    Cenario tituloPublico(String valorReais) {
        int n = posicoes.size() + 1;
        posicoes.add(new TituloPublico(
                n,
                "LISTA_ATIV/TIT_PUB[" + n + "]",
                "760199",
                LocalDate.of(2027, 5, 15),
                new BigDecimal(valorReais),
                APLICACAO));
        return this;
    }

    /** Página do PDF das linhas seguintes (padrão: 1). Para conferir a proveniência na redação. */
    Cenario naPagina(int pagina) {
        this.origem = new Retangulo(pagina, 0, 0, 1, 1);
        return this;
    }

    /** Linha do relatório; {@code pct} é o %PL impresso. Devedor null = linha de caixa. */
    Cenario linha(String devedor, String tipo, String indexador, String taxa, String valorMilhoes, String pct) {
        linhas.add(new Linha(
                linhas.size() + 1,
                Optional.ofNullable(devedor),
                devedor == null ? "Caixa" : "Setor",
                "UF",
                "Garantia",
                Optional.ofNullable(tipo),
                tipo == null ? "" : tipo,
                indexador,
                taxa == null ? null : new BigDecimal(taxa),
                new BigDecimal(valorMilhoes),
                new BigDecimal(pct),
                origem));
        return this;
    }

    /** Linha com o %PL calculado sobre o PL informado (uma casa, como o relatório imprime). */
    Cenario linha(String devedor, String tipo, String taxa, String valorMilhoes) {
        return linha(devedor, tipo, "CDI+", taxa, valorMilhoes, percentual(new BigDecimal(valorMilhoes)));
    }

    Cenario pl(String plReais) {
        this.pl = new BigDecimal(plReais);
        return this;
    }

    private String percentual(BigDecimal valorMilhoes) {
        return valorMilhoes
                .movePointRight(8)
                .divide(plOuSoma(), 1, RoundingMode.HALF_UP)
                .toPlainString();
    }

    private BigDecimal plOuSoma() {
        if (pl != null) return pl;
        var soma = posicoes.stream().map(PosicaoCda::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        return soma.signum() == 0 ? BigDecimal.ONE : soma;
    }

    CarteiraCda cda() {
        return new CarteiraCda(
                "42479593000160", competencia, competencia.plusMonths(1).atDay(10), plOuSoma(), posicoes);
    }

    RelatorioGerencial relatorio() {
        var total = linhas.stream().map(Linha::valorMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new RelatorioGerencial("sintetico", linhas, total, ORIGEM, List.of());
    }

    ResultadoConciliacao conciliar() {
        return new MotorConciliacao().conciliar(cda(), relatorio());
    }

    ResultadoConciliacao conciliar(HistoricoDePares historico) {
        return new MotorConciliacao().conciliar(cda(), relatorio(), historico);
    }
}
