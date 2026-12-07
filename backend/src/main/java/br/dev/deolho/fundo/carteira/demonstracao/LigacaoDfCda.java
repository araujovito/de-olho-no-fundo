package br.dev.deolho.fundo.carteira.demonstracao;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/**
 * Liga um título da Demonstração Financeira (que tem código) a uma posição da CDA (que não tem). A ligação é sempre
 * <b>provável</b>, nunca confirmada: a CDA não imprime o código do título.
 *
 * <p>Duas regras, nesta ordem, sem aproximação por nome:
 *
 * <ol>
 *   <li><b>Âncora</b>, no mês da data-base de uma DF: posição de crédito com o mesmo vencimento e o mesmo valor ao R$
 *       mil que a DF imprime para o código. É a ligação da auditoria de jun/2026 ({@code docs/auditoria-df-2026-06.md}),
 *       que não teve nenhum caso ambíguo entre as posições pareadas.</li>
 *   <li><b>Outros meses</b>: posição de crédito com o mesmo vencimento e o mesmo CNPJ de emissor da posição-âncora. Sem
 *       âncora, nenhum outro mês é ligado.</li>
 * </ol>
 *
 * <p>Mais de uma posição que atende a regra é {@link Estado#AMBIGUO}: nenhuma é escolhida. Na data-base em que a DF
 * imprime traço para o código, o fundo não tinha o título, e a posição de mesmo vencimento é de outro título.
 */
public final class LigacaoDfCda {
    private static final Set<String> BLOCOS_DE_CREDITO = Set.of("TIT_AGRO_CRED_PRIV", "DEMAIS_N_CODIF");

    private LigacaoDfCda() {}

    /** Uma posição da CDA, como a conciliação a copiou. {@code ordem} identifica a posição na versão. */
    public record Posicao(int ordem, String bloco, String emissorCnpj, LocalDate vencimento, BigDecimal valor) {}

    /** As posições de uma competência com CDA (só as de conciliação liberada para publicação). */
    public record Competencia(YearMonth mes, List<Posicao> posicoes) {}

    /**
     * O valor que uma DF imprime para o código numa data-base.
     *
     * @param valorMil nulo quando a DF imprime traço
     */
    public record ValorNaDf(LocalDate dataBase, BigDecimal valorMil) {}

    public enum Estado {
        /** Uma posição atende a regra. */
        PROVAVEL,
        /** Mais de uma posição atende a regra: nenhuma é escolhida. */
        AMBIGUO,
        /** Nenhuma posição atende a regra. */
        SEM_POSICAO,
        /** A DF desta data-base imprime traço para o código: o fundo não tinha o título. */
        FORA_DA_CARTEIRA_NA_DF,
        /** Mês sem DF e sem posição-âncora em nenhuma data-base: não há base para ligar. */
        SEM_ANCORA
    }

    public enum Regra {
        VENCIMENTO_E_VALOR_NA_DATA_BASE_DA_DF,
        VENCIMENTO_E_EMISSOR_DA_ANCORA
    }

    /** @param posicao a posição ligada; nula fora de {@link Estado#PROVAVEL} */
    public record Resultado(YearMonth competencia, Estado estado, Regra regra, Posicao posicao, int candidatos) {}

    public static List<Resultado> ligar(LocalDate vencimento, List<ValorNaDf> naDf, List<Competencia> competencias) {
        var porMes = new HashMap<YearMonth, ValorNaDf>();
        naDf.forEach(v -> porMes.putIfAbsent(YearMonth.from(v.dataBase()), v));
        var resultados = new TreeMap<YearMonth, Resultado>();
        var emissores = new LinkedHashSet<String>();
        for (var c : competencias) {
            var df = porMes.get(c.mes());
            if (df == null) continue;
            if (df.valorMil() == null) {
                resultados.put(c.mes(), new Resultado(c.mes(), Estado.FORA_DA_CARTEIRA_NA_DF, null, null, 0));
                continue;
            }
            var candidatas = credito(c, vencimento).stream()
                    .filter(p -> mil(p.valor()).compareTo(df.valorMil()) == 0)
                    .toList();
            var r = resultado(c.mes(), Regra.VENCIMENTO_E_VALOR_NA_DATA_BASE_DA_DF, candidatas);
            if (r.estado() == Estado.PROVAVEL && r.posicao().emissorCnpj() != null)
                emissores.add(r.posicao().emissorCnpj());
            resultados.put(c.mes(), r);
        }
        for (var c : competencias) {
            if (resultados.containsKey(c.mes())) continue;
            if (emissores.isEmpty()) {
                resultados.put(c.mes(), new Resultado(c.mes(), Estado.SEM_ANCORA, null, null, 0));
                continue;
            }
            var candidatas = credito(c, vencimento).stream()
                    .filter(p -> emissores.contains(p.emissorCnpj()))
                    .toList();
            resultados.put(c.mes(), resultado(c.mes(), Regra.VENCIMENTO_E_EMISSOR_DA_ANCORA, candidatas));
        }
        return List.copyOf(resultados.values());
    }

    private static List<Posicao> credito(Competencia c, LocalDate vencimento) {
        return c.posicoes().stream()
                .filter(p -> BLOCOS_DE_CREDITO.contains(p.bloco()) && vencimento.equals(p.vencimento()))
                .toList();
    }

    private static Resultado resultado(YearMonth mes, Regra regra, List<Posicao> candidatas) {
        if (candidatas.size() == 1) return new Resultado(mes, Estado.PROVAVEL, regra, candidatas.getFirst(), 1);
        return new Resultado(
                mes, candidatas.isEmpty() ? Estado.SEM_POSICAO : Estado.AMBIGUO, regra, null, candidatas.size());
    }

    /** Reais para R$ mil, arredondando a metade para cima, como a DF imprime. */
    static BigDecimal mil(BigDecimal reais) {
        return reais.divide(BigDecimal.valueOf(1000), 0, RoundingMode.HALF_UP);
    }
}
