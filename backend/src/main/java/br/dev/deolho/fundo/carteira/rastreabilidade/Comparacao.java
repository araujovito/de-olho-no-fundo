package br.dev.deolho.fundo.carteira.rastreabilidade;

import java.time.YearMonth;
import java.util.*;

/**
 * A rastreabilidade de vários fundos lado a lado, por competência. Uma competência só é <b>comparável</b> quando
 * todos os fundos têm número nela (medida, ou 0% por falta de tabela por devedor); senão a linha aparece, com a
 * falta dita fundo a fundo, mas não entra em nenhuma comparação. Nunca se compara o trimestre de um fundo com
 * outro trimestre de outro.
 */
public record Comparacao(String metodo, List<FundoComparado> fundos, List<Competencia> competencias) {

    /** O método, como a página e o endpoint o descrevem. */
    public static final String METODO = "Valor das posições da CDA ligadas a uma linha do Relatório Gerencial pela "
            + "conciliação (cinco etapas, tolerâncias calibradas no RURA11 em set/2026 e aplicadas sem reajuste) "
            + "÷ PL declarado na mesma CDA. Mesma competência trimestral para todos os fundos.";

    public record Celula(FundoComparado fundo, Rastreabilidade medida) {}

    /**
     * @param faltas um texto por fundo sem número nesta competência; vazio quando comparável
     */
    public record Competencia(YearMonth competencia, boolean comparavel, List<Celula> celulas, List<String> faltas) {
        public Competencia {
            celulas = List.copyOf(celulas);
            faltas = List.copyOf(faltas);
        }
    }

    public Comparacao {
        fundos = List.copyOf(fundos);
        competencias = List.copyOf(competencias);
    }

    /**
     * Monta a comparação. Toda competência em que algum fundo tem registro entra; o fundo sem registro nela aparece
     * como documento ausente.
     *
     * @param medidas por ticker; um fundo sem entrada é tratado como sem nenhum registro
     */
    public static Comparacao de(List<FundoComparado> fundos, Map<String, List<Rastreabilidade>> medidas) {
        var porFundo = new HashMap<String, Map<YearMonth, Rastreabilidade>>();
        var meses = new TreeSet<YearMonth>();
        for (var f : fundos) {
            var doFundo = new HashMap<YearMonth, Rastreabilidade>();
            for (var m : medidas.getOrDefault(f.ticker(), List.of())) {
                if (doFundo.put(m.competencia(), m) != null)
                    throw new IllegalArgumentException(f.ticker() + " com duas medidas em " + m.competencia());
                meses.add(m.competencia());
            }
            porFundo.put(f.ticker(), doFundo);
        }
        var competencias = new ArrayList<Competencia>();
        for (var mes : meses) {
            var celulas = new ArrayList<Celula>();
            var faltas = new ArrayList<String>();
            for (var f : fundos) {
                var m = porFundo.get(f.ticker()).get(mes);
                if (m == null)
                    m = Rastreabilidade.ausente(
                            mes, Optional.empty(), "sem CDA e Relatório Gerencial desta competência");
                celulas.add(new Celula(f, m));
                if (!m.comparavel()) faltas.add(f.ticker() + ": " + m.motivo());
            }
            competencias.add(new Competencia(mes, faltas.isEmpty(), celulas, faltas));
        }
        return new Comparacao(METODO, fundos, competencias);
    }

    /** Só as competências em que todos os fundos têm número. */
    public List<Competencia> comparaveis() {
        return competencias.stream().filter(Competencia::comparavel).toList();
    }
}
