package br.dev.deolho.fundo.holding;

import br.dev.deolho.fundo.carteira.Verificacao;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Autoverificação das tabelas transcritas da nota 12 do ITR. As regras bloqueantes recusam a importação inteira:
 * uma transcrição que não fecha não pode alimentar conciliação nenhuma.
 *
 * <ul>
 *   <li>{@code colunas-fecham}: em cada investida, saldo inicial + movimentos = saldo final (valores impressos,
 *       sem tolerância: a própria tabela fecha assim).
 *   <li>{@code total-por-linha}: em cada linha de saldo e de movimento, a soma das investidas = coluna Total.
 *   <li>{@code soma-contra-3.04.06}: a soma do resultado de participação societária das investidas = conta 3.04.06
 *       (Resultado de Equivalência Patrimonial) do CSV individual do ITR, acumulado do exercício, em R$ milhões.
 *       Tolerância de meio milhão por parcela somada, porque cada parcela foi arredondada para a nota.
 *   <li>{@code reconciliacao-*}: a tabela 12.3 confere com ela mesma e com a 12.2 (ver cada método).
 * </ul>
 */
public final class VerificacoesNota {
    static final List<String> MOVIMENTOS =
            List.of("resultado", "dividendos", "aquisicao", "capital", "ora", "ajustes", "outros");
    static final BigDecimal MEIO = new BigDecimal("0.5");

    private VerificacoesNota() {}

    public static List<Verificacao> movimentacao(TabelaTranscrita t) {
        var v = new ArrayList<Verificacao>();
        var investidas = t.colunas().stream().filter(c -> !c.equals("total")).toList();
        var falhasColuna = new ArrayList<String>();
        for (var col : investidas) {
            var soma = t.exigir("saldo-inicial").celula(col).valor();
            for (var m : MOVIMENTOS) soma = soma.add(t.exigir(m).celula(col).valor());
            var fim = t.exigir("saldo-final").celula(col).valor();
            if (soma.compareTo(fim) != 0)
                falhasColuna.add(col + ": " + soma.toPlainString() + " × " + fim.toPlainString());
        }
        v.add(Verificacao.bloqueante(
                "colunas-fecham",
                falhasColuna.isEmpty(),
                falhasColuna.isEmpty()
                        ? investidas.size() + " investidas: saldo em 31/12/2025 + movimentos = saldo em 30/09/2026"
                        : "não fecham: " + String.join("; ", falhasColuna)));
        var falhasLinha = new ArrayList<String>();
        var linhas = new ArrayList<String>(List.of("saldo-inicial", "saldo-final"));
        linhas.addAll(MOVIMENTOS);
        for (var chave : linhas) {
            var l = t.exigir(chave);
            var soma = investidas.stream().map(c -> l.celula(c).valor()).reduce(BigDecimal.ZERO, BigDecimal::add);
            var total = l.celula("total").valor();
            if (total == null || soma.compareTo(total) != 0)
                falhasLinha.add(chave + ": " + soma.toPlainString() + " × "
                        + (total == null ? "ausente" : total.toPlainString()));
        }
        v.add(Verificacao.bloqueante(
                "total-por-linha",
                falhasLinha.isEmpty(),
                falhasLinha.isEmpty()
                        ? linhas.size() + " linhas: soma das investidas = coluna Total"
                        : "não somam: " + String.join("; ", falhasLinha)));
        return v;
    }

    /**
     * @param equivalenciaCvmMilhoes conta 3.04.06 do CSV individual, acumulada no exercício, já em R$ milhões; nula se
     *     a conta não foi encontrada (a regra reprova: sem a conta não há autoverificação)
     */
    public static Verificacao contraCvm(TabelaTranscrita t, BigDecimal equivalenciaCvmMilhoes) {
        var linha = t.exigir("resultado");
        var parcelas = t.colunas().stream()
                .filter(c -> !c.equals("total"))
                .map(linha::celula)
                .filter(c -> !c.traco())
                .map(NumeroImpresso::valor)
                .toList();
        var soma = parcelas.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (equivalenciaCvmMilhoes == null)
            return Verificacao.bloqueante(
                    "soma-contra-3.04.06", false, "conta 3.04.06 não localizada no CSV individual do ITR");
        var tolerancia = MEIO.multiply(BigDecimal.valueOf(parcelas.size()));
        var diferenca = soma.subtract(equivalenciaCvmMilhoes);
        boolean ok = diferenca.abs().compareTo(tolerancia) <= 0;
        return Verificacao.bloqueante(
                "soma-contra-3.04.06",
                ok,
                "soma das " + parcelas.size() + " investidas na nota = " + soma.toPlainString() + "; conta 3.04.06 = "
                        + equivalenciaCvmMilhoes.stripTrailingZeros().toPlainString() + " (R$ milhões); diferença "
                        + diferenca.stripTrailingZeros().toPlainString() + ", tolerância "
                        + tolerancia.toPlainString());
    }

    /**
     * Tabela 12.3 contra ela mesma e contra a 12.2.
     *
     * <ul>
     *   <li>{@code reconciliacao-percentual} (bloqueante): PL × % = participação no investimento, com tolerância do
     *       que a tabela arredonda: meio milhão na participação, meio milhão no PL vezes o %, e meia unidade da
     *       segunda casa do % (0,005 p.p.) vezes o PL.
     *   <li>{@code reconciliacao-componentes} (bloqueante): participação + resultados não realizados + outros + mais
     *       valia + ágio = saldo contábil.
     *   <li>{@code reconciliacao-contra-movimentacao} (bloqueante): saldo contábil da 12.3 = saldo em 30/09/2026 da
     *       12.2, investida a investida.
     * </ul>
     */
    public static List<Verificacao> reconciliacao(TabelaTranscrita r, TabelaTranscrita m) {
        var falhasPct = new ArrayList<String>();
        var falhasComp = new ArrayList<String>();
        var falhasMov = new ArrayList<String>();
        for (var col : r.colunas()) {
            var pl = r.exigir("pl").celula(col).valor();
            var pct = r.exigir("percentual").celula(col).valor();
            var part = r.exigir("participacao").celula(col).valor();
            var esperado = pl.multiply(pct).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_EVEN);
            var tol = MEIO.add(MEIO.multiply(pct).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_EVEN))
                    .add(pl.abs().multiply(new BigDecimal("0.00005")));
            if (esperado.subtract(part).abs().compareTo(tol) > 0)
                falhasPct.add(col + ": " + esperado.setScale(1, RoundingMode.HALF_EVEN) + " × " + part);
            var soma = part;
            for (var k : List.of("nao-realizados", "outros", "mais-valia", "agio"))
                soma = soma.add(r.exigir(k).celula(col).valor());
            var saldo = r.exigir("saldo").celula(col).valor();
            if (soma.compareTo(saldo) != 0) falhasComp.add(col + ": " + soma + " × " + saldo);
            var final122 = m.exigir("saldo-final").celula(col).valor();
            if (final122 == null || final122.compareTo(saldo) != 0)
                falhasMov.add(col + ": " + saldo + " × " + final122);
        }
        int n = r.colunas().size();
        return List.of(
                Verificacao.bloqueante(
                        "reconciliacao-percentual",
                        falhasPct.isEmpty(),
                        falhasPct.isEmpty()
                                ? n + " investidas: PL × % = participação, dentro do arredondamento impresso"
                                : "não confere: " + String.join("; ", falhasPct)),
                Verificacao.bloqueante(
                        "reconciliacao-componentes",
                        falhasComp.isEmpty(),
                        falhasComp.isEmpty()
                                ? n + " investidas: participação + ajustes = saldo contábil"
                                : "não confere: " + String.join("; ", falhasComp)),
                Verificacao.bloqueante(
                        "reconciliacao-contra-movimentacao",
                        falhasMov.isEmpty(),
                        falhasMov.isEmpty()
                                ? n + " investidas: saldo contábil da 12.3 = saldo final da 12.2"
                                : "não confere: " + String.join("; ", falhasMov)));
    }
}
