package br.dev.deolho.fundo;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

@Service
class DividendosFiiPapel {
    private static final YearMonth INICIO = YearMonth.of(2026, 6);
    private static final YearMonth FIM = YearMonth.of(2026, 9);
    private static final List<String> LACUNAS = List.of(
            "SEM_RESULTADO_CONTABIL_MENSAL",
            "SEM_DECLARACAO_SEPARADA_VERIFICADA",
            "SEM_CAIXA_OPERACIONAL_DFC",
            "SEM_RESERVAS_VERIFICADAS",
            "SEM_ITENS_NAO_RECORRENTES_ISOLADOS");
    private final Map<YearMonth, Declaracao> mxrf;

    record FonteRelatorio(
            long documentoId,
            int versao,
            LocalDate dataEntrega,
            String sha256,
            String url,
            int paginaResultado,
            int paginaCotas) {}

    record FonteCotasCvm(int versao, String sha256, String url, String arquivo) {}

    record Declaracao(
            YearMonth competencia,
            BigDecimal resultadoFinanceiroReais,
            BigDecimal distribuicaoTabelaReais,
            BigDecimal distribuicaoMediaTabelaPorCota,
            BigDecimal pagamentoReportadoPorCota,
            LocalDate dataBaseCotas,
            LocalDate dataPagamentoReportado,
            BigDecimal cotasEncerramento,
            FonteRelatorio fonteRelatorio,
            FonteCotasCvm fonteCotasCvm) {}

    record Mes(
            Declaracao declaradoNoRelatorio,
            BigDecimal resultadoFinanceiroPorCotaEncerramento,
            BigDecimal coberturaFinanceira,
            BigDecimal diferencaFinanceiraReais,
            List<String> lacunas) {}

    record Serie(
            String ticker,
            YearMonth de,
            YearMonth ate,
            String baseResultado,
            List<Mes> meses,
            List<YearMonth> competenciasSemDados) {}

    DividendosFiiPapel(ObjectMapper json) throws IOException {
        try (var entrada = new ClassPathResource("dividendos/mxrf11-2026-jun-set.json").getInputStream()) {
            List<Declaracao> registros = json.readValue(entrada, new TypeReference<>() {});
            mxrf = registros.stream().collect(Collectors.toUnmodifiableMap(Declaracao::competencia, d -> d));
        }
    }

    Serie consultar(String ticker, YearMonth de, YearMonth ate) {
        if (de == null && ate == null) {
            de = INICIO;
            ate = FIM;
        }
        if (de == null || ate == null || ate.isBefore(de) || ChronoUnit.MONTHS.between(de, ate) >= 36)
            throw new IllegalArgumentException("Informe um intervalo cronológico de até 36 meses com de e ate");
        var declaracoes = "MXRF11".equals(ticker) ? mxrf : Map.<YearMonth, Declaracao>of();
        var meses = new ArrayList<Mes>();
        var ausentes = new ArrayList<YearMonth>();
        long intervalo = ChronoUnit.MONTHS.between(de, ate);
        for (long i = 0; i <= intervalo; i++) {
            var mes = de.plusMonths(i);
            var declaracao = declaracoes.get(mes);
            if (declaracao == null) ausentes.add(mes);
            else meses.add(avaliar(declaracao));
        }
        return new Serie(
                ticker, de, ate, "RESULTADO_FINANCEIRO_GERENCIAL_REPORTADO", List.copyOf(meses), List.copyOf(ausentes));
    }

    private static Mes avaliar(Declaracao d) {
        var lacunas = new ArrayList<>(LACUNAS);
        var resultadoPorCota = d.cotasEncerramento().signum() > 0
                ? d.resultadoFinanceiroReais().divide(d.cotasEncerramento(), 8, RoundingMode.HALF_UP)
                : null;
        // Os totais da tabela estão em reais inteiros e podem diferir em até R$ 1 do evento multiplicado pelas cotas.
        boolean basesCompativeis = d.cotasEncerramento().signum() > 0
                && d.distribuicaoMediaTabelaPorCota().compareTo(d.pagamentoReportadoPorCota()) == 0
                && d.pagamentoReportadoPorCota()
                                .multiply(d.cotasEncerramento())
                                .subtract(d.distribuicaoTabelaReais())
                                .abs()
                                .compareTo(BigDecimal.ONE)
                        <= 0;
        BigDecimal cobertura = null;
        BigDecimal diferenca = null;
        if (!basesCompativeis) {
            lacunas.add("BASE_DISTRIBUICAO_DIVERGENTE");
        } else if (d.distribuicaoTabelaReais().signum() <= 0) {
            lacunas.add("SEM_DISTRIBUICAO_POSITIVA");
        } else {
            cobertura = d.resultadoFinanceiroReais().divide(d.distribuicaoTabelaReais(), 8, RoundingMode.HALF_UP);
            diferenca = d.resultadoFinanceiroReais().subtract(d.distribuicaoTabelaReais());
        }
        return new Mes(d, resultadoPorCota, cobertura, diferenca, List.copyOf(lacunas));
    }
}
