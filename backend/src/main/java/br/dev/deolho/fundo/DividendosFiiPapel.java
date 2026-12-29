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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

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
    private final Map<String, EdicaoKinea> kinea;
    private final Map<String, PerfilGestor> multigestor;
    private final JdbcTemplate banco;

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

    record FonteTabelaKinea(
            long documentoId, int versao, LocalDate dataEntrega, String sha256, int pagina, String url) {}

    record PorCotaKinea(
            YearMonth competencia,
            BigDecimal resultadoPublicadoPorCota,
            BigDecimal distribuicaoPublicadaPorCota,
            boolean distribuicaoRestritaAoGrupoDaNota,
            BigDecimal reservaAcumuladaPublicadaPorCota) {}

    record EdicaoKinea(FonteTabelaKinea fonte, List<PorCotaKinea> meses) {}

    record AvaliacaoKinea(
            PorCotaKinea publicado,
            FonteTabelaKinea fonte,
            BigDecimal coberturaPorCotaPublicada,
            BigDecimal diferencaPorCotaPublicada) {}

    record FonteGestor(
            long documentoId,
            int versao,
            LocalDate dataEntrega,
            LocalDate dataReferenciaDocumento,
            String sha256,
            int pagina,
            int paginaContexto,
            String url,
            String urlContexto) {}

    record DemonstrativoGestor(
            YearMonth competencia,
            BigDecimal resultado,
            BigDecimal distribuicao,
            String situacaoDistribuicao,
            BigDecimal saldoResultadoPublicadoPorCota,
            LocalDate pagamentoReportadoEm,
            BigDecimal pagamentoReportadoPorCota,
            BigDecimal receitaExtraordinariaReais,
            BigDecimal ganhoCapitalCreditoReais,
            BigDecimal ganhoCapitalFiiReais,
            String contexto,
            FonteGestor fonte) {}

    record PerfilGestor(String baseResultado, List<DemonstrativoGestor> meses) {}

    record AvaliacaoGestor(DemonstrativoGestor publicado, BigDecimal cobertura, BigDecimal diferenca) {}

    record Mes(
            YearMonth competencia,
            Declaracao declaradoNoRelatorio,
            BigDecimal resultadoFinanceiroPorCotaEncerramento,
            BigDecimal coberturaFinanceira,
            BigDecimal diferencaFinanceiraReais,
            AvaliacaoKinea porCotaKinea,
            AvaliacaoGestor demonstrativoGestor,
            List<String> lacunas) {}

    record Serie(
            String ticker,
            YearMonth de,
            YearMonth ate,
            String baseResultado,
            List<Mes> meses,
            List<YearMonth> competenciasSemDados) {}

    record FundoComparado(String ticker, String baseResultado, Mes mes) {}

    record Comparacao(YearMonth competencia, String situacao, String baseComum, List<FundoComparado> fundos) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Comparacao comparar(List<String> tickers, YearMonth competencia) {
        var fundos = tickers.stream()
                .map(ticker -> {
                    var serie = consultar(ticker, competencia, competencia);
                    return new FundoComparado(
                            ticker,
                            serie.baseResultado(),
                            serie.meses().stream().findFirst().orElse(null));
                })
                .toList();
        var bases = fundos.stream()
                .filter(f -> f.mes() != null)
                .map(FundoComparado::baseResultado)
                .distinct()
                .toList();
        if (bases.size() > 1) return new Comparacao(competencia, "BASES_INCOMPATIVEIS", null, fundos);
        String base = bases.isEmpty() ? null : bases.getFirst();
        boolean completo = fundos.stream()
                .allMatch(f -> f.mes() != null
                        && (f.mes().coberturaFinanceira() != null
                                || f.mes().porCotaKinea() != null
                                        && f.mes().porCotaKinea().coberturaPorCotaPublicada() != null
                                || f.mes().demonstrativoGestor() != null
                                        && f.mes().demonstrativoGestor().cobertura() != null));
        return new Comparacao(competencia, completo ? "COMPARAVEL" : "DADOS_INSUFICIENTES", base, fundos);
    }

    DividendosFiiPapel(ObjectMapper json) throws IOException {
        this(json, null); // perfil editorial fixado; uso unitário sem observações de banco
    }

    @Autowired
    DividendosFiiPapel(ObjectMapper json, JdbcTemplate banco) throws IOException {
        this.banco = banco;
        try (var entrada = new ClassPathResource("dividendos/mxrf11-2026-jun-set.json").getInputStream()) {
            List<Declaracao> registros = json.readValue(entrada, new TypeReference<>() {});
            mxrf = registros.stream().collect(Collectors.toUnmodifiableMap(Declaracao::competencia, d -> d));
        }
        try (var entrada = new ClassPathResource("dividendos/kinea-2026-set.json").getInputStream()) {
            kinea = Map.copyOf(json.readValue(entrada, new TypeReference<Map<String, EdicaoKinea>>() {}));
        }
        try (var entrada = new ClassPathResource("dividendos/multigestor-2026.json").getInputStream()) {
            multigestor = Map.copyOf(json.readValue(entrada, new TypeReference<Map<String, PerfilGestor>>() {}));
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Serie consultar(String ticker, YearMonth de, YearMonth ate) {
        if (de == null && ate == null) {
            de = INICIO;
            ate = FIM;
        }
        if (de == null || ate == null || ate.isBefore(de) || ChronoUnit.MONTHS.between(de, ate) >= 36)
            throw new IllegalArgumentException("Informe um intervalo cronológico de até 36 meses com de e ate");
        var declaracoes = "MXRF11".equals(ticker) ? mxrf : Map.<YearMonth, Declaracao>of();
        var edicao = kinea.get(ticker);
        var declaracoesKinea = edicao == null
                ? Map.<YearMonth, PorCotaKinea>of()
                : edicao.meses().stream().collect(Collectors.toMap(PorCotaKinea::competencia, d -> d));
        var perfilGestor = multigestor.get(ticker);
        var demonstrativos = perfilGestor == null
                ? Map.<YearMonth, DemonstrativoGestor>of()
                : perfilGestor.meses().stream().collect(Collectors.toMap(DemonstrativoGestor::competencia, d -> d));
        var meses = new ArrayList<Mes>();
        var ausentes = new ArrayList<YearMonth>();
        long intervalo = ChronoUnit.MONTHS.between(de, ate);
        for (long i = 0; i <= intervalo; i++) {
            var mes = de.plusMonths(i);
            var declaracao = declaracoes.get(mes);
            var declaracaoKinea = declaracoesKinea.get(mes);
            if (declaracao != null) meses.add(avaliar(declaracao, cotasContestadas(declaracao)));
            else if (declaracaoKinea != null) meses.add(avaliarKinea(declaracaoKinea, edicao.fonte()));
            else if (demonstrativos.containsKey(mes))
                meses.add(avaliarGestor(demonstrativos.get(mes), perfilGestor.baseResultado()));
            else ausentes.add(mes);
        }
        String base = "MXRF11".equals(ticker)
                ? "RESULTADO_FINANCEIRO_GERENCIAL_REPORTADO"
                : edicao != null
                        ? "RESULTADO_GERENCIAL_KINEA_POR_COTA"
                        : perfilGestor == null ? null : perfilGestor.baseResultado();
        return new Serie(ticker, de, ate, base, List.copyOf(meses), List.copyOf(ausentes));
    }

    private boolean cotasContestadas(Declaracao d) {
        if (banco == null) return false;
        var cnpj = InformesFiiPapel.CLASSES.get("MXRF11");
        var mes = d.competencia().atDay(1);
        int versaoFixada = d.fonteCotasCvm().versao();
        // Consulta a versão da prova editorial, não a versão máxima do banco: permite detectar sucessora
        // observada, mas não aplicada, mesmo quando ainda não existe linha no banco.
        if (VigenciaInformeFii.evidenciaMensalDivergente(banco, cnpj, mes, versaoFixada)) return true;
        return Boolean.TRUE.equals(banco.queryForObject(
                """
                select exists (
                    select 1 from informe_mensal_fii
                    where cnpj_classe=? and competencia=?
                      and (versao>? or (versao=? and cotas_emitidas<>?))
                )
                """,
                Boolean.class,
                cnpj,
                mes,
                versaoFixada,
                versaoFixada,
                d.cotasEncerramento()));
        // Não comparamos SHA de ZIP anual: uma alteração de outro mês não revoga as cotas deste mês.
        // Ausência de linha no banco não invalida a prova editorial histórica do PDF + CSV já revisados.
    }

    private static Mes avaliar(Declaracao d, boolean fonteContestada) {
        var lacunas = new ArrayList<>(LACUNAS);
        var resultadoPorCota = !fonteContestada && d.cotasEncerramento().signum() > 0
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
        if (fonteContestada) {
            lacunas.add("FONTE_COTAS_CVM_CONTESTADA");
        }
        if (!basesCompativeis) {
            lacunas.add("BASE_DISTRIBUICAO_DIVERGENTE");
        } else if (d.distribuicaoTabelaReais().signum() <= 0) {
            lacunas.add("SEM_DISTRIBUICAO_POSITIVA");
        } else if (!fonteContestada) {
            cobertura = d.resultadoFinanceiroReais().divide(d.distribuicaoTabelaReais(), 8, RoundingMode.HALF_UP);
            diferenca = d.resultadoFinanceiroReais().subtract(d.distribuicaoTabelaReais());
        }
        return new Mes(d.competencia(), d, resultadoPorCota, cobertura, diferenca, null, null, List.copyOf(lacunas));
    }

    private static Mes avaliarKinea(PorCotaKinea d, FonteTabelaKinea fonte) {
        var lacunas = new ArrayList<>(LACUNAS);
        lacunas.add("SEM_EVENTO_DE_PAGAMENTO_VERIFICADO");
        if (d.reservaAcumuladaPublicadaPorCota() != null) lacunas.remove("SEM_RESERVAS_VERIFICADAS");
        BigDecimal cobertura = null;
        BigDecimal diferenca = null;
        if (d.distribuicaoRestritaAoGrupoDaNota()) {
            lacunas.add("DISTRIBUICAO_COM_GRUPO_DE_COTISTAS_ESPECIFICO");
        } else if (d.distribuicaoPublicadaPorCota().signum() <= 0) {
            lacunas.add("SEM_DISTRIBUICAO_POSITIVA");
        } else {
            cobertura = d.resultadoPublicadoPorCota().divide(d.distribuicaoPublicadaPorCota(), 8, RoundingMode.HALF_UP);
            diferenca = d.resultadoPublicadoPorCota().subtract(d.distribuicaoPublicadaPorCota());
        }
        return new Mes(
                d.competencia(),
                null,
                null,
                null,
                null,
                new AvaliacaoKinea(d, fonte, cobertura, diferenca),
                null,
                List.copyOf(lacunas));
    }

    private static Mes avaliarGestor(DemonstrativoGestor d, String base) {
        var lacunas = new ArrayList<>(LACUNAS);
        // A observação da página gerencial não substitui aviso de rendimento, DFC ou saldo bancário.
        lacunas.add("SEM_EVENTO_DE_PAGAMENTO_VERIFICADO");
        // Apenas a tabela Pátria identifica a rubrica como reserva acumulada. O saldo de resultado do
        // semestre ou resultado caixa não distribuído das outras gestoras não comprova reserva constituída.
        if ("RESULTADO_DISTRIBUIVEL_PATRIA_REAIS".equals(base) && d.saldoResultadoPublicadoPorCota() != null)
            lacunas.remove("SEM_RESERVAS_VERIFICADAS");
        BigDecimal cobertura = null;
        BigDecimal diferenca = null;
        if (d.resultado() == null || "DISTRIBUICAO_PREVISTA".equals(d.situacaoDistribuicao())) {
            lacunas.add("SEM_RESULTADO_GERENCIAL_COMPARAVEL");
        } else if (d.distribuicao() == null || d.distribuicao().signum() <= 0) {
            lacunas.add("SEM_DISTRIBUICAO_POSITIVA");
        } else {
            cobertura = d.resultado().divide(d.distribuicao(), 8, RoundingMode.HALF_UP);
            diferenca = d.resultado().subtract(d.distribuicao());
        }
        return new Mes(
                d.competencia(),
                null,
                null,
                null,
                null,
                null,
                new AvaliacaoGestor(d, cobertura, diferenca),
                List.copyOf(lacunas));
    }
}
