package br.dev.deolho.fundo;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Leitura declaratória da posição trimestral por classe, data e versão importadas. */
@Service
class HistoricoCarteiraFiiPapel {
    private static final String MOEDA = "BRL";
    private static final Set<String> TIPOS_CREDITO = Set.of("CRI", "CRA", "CRI/CRA");
    private static final String INFORMES =
            """
            select data_referencia,versao,data_entrega,nome_informado,posicoes,valor_total,
                   fonte_url,arquivos_csv,arquivo_sha256,coletado_em,conteudo_sha256
            from informe_trimestral_fii where cnpj_classe=?
            """;
    private static final String ATIVOS =
            """
            from ativo_trimestral_fii where cnpj_classe=? and data_referencia=? and versao=?
            """;

    private final JdbcTemplate banco;

    HistoricoCarteiraFiiPapel(JdbcTemplate banco) {
        this.banco = banco;
    }

    enum Lacuna {
        SEM_INFORMES_TRIMESTRAIS,
        SEM_INFORME_TRIMESTRAL_NO_RECORTE,
        INFORME_TRIMESTRAL_SEM_POSICOES,
        POSICOES_DIVERGENTES_DO_INFORME,
        CRI_CRA_SEM_CODIGO_IDENTIFICADO,
        POSICOES_SEM_REGISTRO_CSV,
        FONTE_TRIMESTRAL_CONTESTADA
    }

    record Pagina(int pagina, int tamanho) {
        long deslocamento() {
            return (long) pagina * tamanho;
        }

        <T> ResultadoPagina<T> resultado(long total, List<T> itens) {
            return new ResultadoPagina<>(pagina, tamanho, total, deslocamento() + itens.size() < total, itens);
        }
    }

    record ResultadoPagina<T>(int pagina, int tamanho, long totalItens, boolean temProxima, List<T> itens) {}

    record Competencias(
            String ticker,
            String cnpjClasse,
            ResultadoPagina<CatalogoFiiPapel.Trimestral> informes,
            List<Lacuna> lacunas) {}

    record TotalTipo(String tipo, long posicoes, BigDecimal valorReais) {}

    record CoberturaCriCra(
            long posicoes,
            long posicoesComCodigo,
            long posicoesSemCodigo,
            BigDecimal valorReais,
            BigDecimal valorComCodigoReais,
            BigDecimal valorSemCodigoReais) {}

    record Carteira(
            String ticker,
            String cnpjClasse,
            LocalDate dataReferenciaSolicitada,
            Integer versaoSolicitada,
            String tipoSolicitado,
            String moeda,
            CatalogoFiiPapel.Trimestral informe,
            List<TotalTipo> totaisPorTipo,
            CoberturaCriCra coberturaCriCra,
            ResultadoPagina<CatalogoFiiPapel.Ativo> ativos,
            List<Lacuna> lacunas) {}

    record MetricasComparacao(
            long posicoesDeclaradas,
            BigDecimal valorDeclaradoReais,
            List<TotalTipo> totaisPorTipo,
            CoberturaCriCra coberturaCriCra) {}

    record LinhaComparacao(
            String ticker,
            String cnpjClasse,
            CatalogoFiiPapel.Trimestral informe,
            MetricasComparacao metricas,
            List<Lacuna> lacunas) {}

    record Comparacao(
            LocalDate dataReferencia,
            String moeda,
            boolean comparacaoDisponivel,
            int fundosComparaveis,
            List<LinhaComparacao> fundos) {}

    private record Recorte(
            CatalogoFiiPapel.Trimestral informe,
            long posicoes,
            List<TotalTipo> totaisPorTipo,
            CoberturaCriCra cobertura,
            List<Lacuna> lacunas) {
        MetricasComparacao metricasComparaveis() {
            if (informe == null
                    || posicoes == 0
                    || informe.fonteContestada()
                    || lacunas.contains(Lacuna.POSICOES_DIVERGENTES_DO_INFORME)) return null;
            return new MetricasComparacao(posicoes, informe.valorTotal(), totaisPorTipo, cobertura);
        }
    }

    private record Grupo(TotalTipo total, long comCodigo, BigDecimal valorComCodigo, long semRegistro) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<Competencias> competencias(String ticker, Pagina pagina) {
        String normalizado = ticker.toUpperCase(Locale.ROOT);
        String cnpj = InformesFiiPapel.CLASSES.get(normalizado);
        if (cnpj == null) return Optional.empty();
        long total = banco.queryForObject(
                "select count(*) from informe_trimestral_fii where cnpj_classe=?", Long.class, cnpj);
        var informes = banco.query(
                INFORMES + " order by data_referencia desc,versao desc limit ? offset ?",
                (rs, i) -> CatalogoFiiPapel.lerTrimestral(rs),
                cnpj,
                pagina.tamanho(),
                pagina.deslocamento());
        return Optional.of(new Competencias(
                normalizado,
                cnpj,
                pagina.resultado(total, CatalogoFiiPapel.verificarTrimestrais(banco, cnpj, informes)),
                total == 0 ? List.of(Lacuna.SEM_INFORMES_TRIMESTRAIS) : List.of()));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<Carteira> consultar(
            String ticker, LocalDate referencia, Integer versao, String tipo, Pagina pagina) {
        String normalizado = ticker.toUpperCase(Locale.ROOT);
        String cnpj = InformesFiiPapel.CLASSES.get(normalizado);
        if (cnpj == null) return Optional.empty();
        var recorte = recorte(cnpj, referencia, versao);
        long totalFiltrado = tipo == null
                ? recorte.posicoes()
                : recorte.totaisPorTipo().stream()
                        .filter(total -> tipo.equals(total.tipo()))
                        .mapToLong(TotalTipo::posicoes)
                        .sum();
        var ativos = pagina.deslocamento() >= totalFiltrado
                ? List.<CatalogoFiiPapel.Ativo>of()
                : listarAtivos(cnpj, recorte.informe(), tipo, pagina);
        return Optional.of(new Carteira(
                normalizado,
                cnpj,
                referencia,
                versao,
                tipo,
                MOEDA,
                recorte.informe(),
                recorte.totaisPorTipo(),
                recorte.cobertura(),
                pagina.resultado(totalFiltrado, ativos),
                recorte.lacunas()));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Comparacao comparar(List<String> tickers, LocalDate referencia) {
        // O comparador agrega até nove classes à mesma data. Buscar informes e
        // grupos em lote evita duas viagens por fundo, sem usar dados de outra
        // competência/versão nem cache fora da transação.
        var cnpjs = tickers.stream().map(InformesFiiPapel.CLASSES::get).toArray(String[]::new);
        var informes = banco
                .query(
                        """
                select distinct on (cnpj_classe) cnpj_classe,data_referencia,versao,data_entrega,nome_informado,
                       posicoes,valor_total,fonte_url,arquivos_csv,arquivo_sha256,coletado_em,conteudo_sha256
                from informe_trimestral_fii where cnpj_classe=any(?) and data_referencia=?
                order by cnpj_classe,versao desc
                """,
                        (rs, i) -> Map.entry(rs.getString("cnpj_classe"), CatalogoFiiPapel.lerTrimestral(rs)),
                        cnpjs,
                        referencia)
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        var grupos = banco
                .query(
                        """
                with vigentes as (
                    select distinct on (cnpj_classe) cnpj_classe,data_referencia,versao
                    from informe_trimestral_fii where cnpj_classe=any(?) and data_referencia=?
                    order by cnpj_classe,versao desc
                )
                select a.cnpj_classe,a.tipo,count(*) as posicoes,sum(a.valor) as valor,
                       count(a.codigo_titulo) as com_codigo,
                       coalesce(sum(a.valor) filter (where a.codigo_titulo is not null),0) as valor_com_codigo,
                       count(*) filter (where a.registro_csv is null) as sem_registro
                from ativo_trimestral_fii a join vigentes v using(cnpj_classe,data_referencia,versao)
                group by a.cnpj_classe,a.tipo order by a.cnpj_classe,a.tipo collate "C"
                """,
                        (rs, i) -> Map.entry(rs.getString("cnpj_classe"), lerGrupo(rs)),
                        cnpjs,
                        referencia)
                .stream()
                .collect(Collectors.groupingBy(
                        Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
        var fundos = tickers.stream()
                .sorted()
                .map(ticker -> {
                    String cnpj = InformesFiiPapel.CLASSES.get(ticker);
                    var informe = CatalogoFiiPapel.verificarTrimestral(banco, cnpj, informes.get(cnpj), false);
                    var recorte = recorte(informe, grupos.getOrDefault(cnpj, List.of()));
                    return new LinhaComparacao(
                            ticker, cnpj, recorte.informe(), recorte.metricasComparaveis(), recorte.lacunas());
                })
                .toList();
        int comparaveis =
                (int) fundos.stream().filter(fundo -> fundo.metricas() != null).count();
        return new Comparacao(referencia, MOEDA, comparaveis >= 2, comparaveis, fundos);
    }

    private Recorte recorte(String cnpj, LocalDate referencia, Integer versao) {
        var informe = banco
                .query(
                        INFORMES + " and data_referencia=?" + (versao == null ? "" : " and versao=?")
                                + " order by versao desc limit 1",
                        (rs, i) -> CatalogoFiiPapel.lerTrimestral(rs),
                        versao == null ? new Object[] {cnpj, referencia} : new Object[] {cnpj, referencia, versao})
                .stream()
                .findFirst()
                .orElse(null);
        if (informe == null)
            return new Recorte(null, 0, List.of(), null, List.of(Lacuna.SEM_INFORME_TRIMESTRAL_NO_RECORTE));
        informe = CatalogoFiiPapel.verificarTrimestral(banco, cnpj, informe, false);
        return recorte(informe, grupos(cnpj, informe));
    }

    private static Recorte recorte(CatalogoFiiPapel.Trimestral informe, List<Grupo> grupos) {
        if (informe == null)
            return new Recorte(null, 0, List.of(), null, List.of(Lacuna.SEM_INFORME_TRIMESTRAL_NO_RECORTE));
        var cobertura = cobertura(grupos);
        long posicoes = grupos.stream().mapToLong(g -> g.total().posicoes()).sum();
        return new Recorte(
                informe,
                posicoes,
                grupos.stream().map(Grupo::total).toList(),
                cobertura,
                lacunas(informe, grupos, posicoes, cobertura));
    }

    private List<Grupo> grupos(String cnpj, CatalogoFiiPapel.Trimestral informe) {
        return banco.query(
                """
                select tipo,count(*) as posicoes,sum(valor) as valor,
                       count(codigo_titulo) as com_codigo,
                       coalesce(sum(valor) filter (where codigo_titulo is not null),0) as valor_com_codigo,
                       count(*) filter (where registro_csv is null) as sem_registro
                """
                        + ATIVOS + " group by tipo order by tipo collate \"C\"",
                (rs, i) -> lerGrupo(rs),
                cnpj,
                informe.dataReferencia(),
                informe.versao());
    }

    private static Grupo lerGrupo(ResultSet rs) throws SQLException {
        return new Grupo(
                new TotalTipo(rs.getString("tipo"), rs.getLong("posicoes"), rs.getBigDecimal("valor")),
                rs.getLong("com_codigo"),
                rs.getBigDecimal("valor_com_codigo"),
                rs.getLong("sem_registro"));
    }

    private List<CatalogoFiiPapel.Ativo> listarAtivos(
            String cnpj, CatalogoFiiPapel.Trimestral informe, String tipo, Pagina pagina) {
        Object[] parametros = tipo == null
                ? new Object[] {
                    cnpj, informe.dataReferencia(), informe.versao(), pagina.tamanho(), pagina.deslocamento()
                }
                : new Object[] {
                    cnpj, informe.dataReferencia(), informe.versao(), tipo, pagina.tamanho(), pagina.deslocamento()
                };
        return banco.query(
                """
                select ordem,tipo,emissor,cnpj_emissor_informado,cnpj_emissor,emissao,serie,codigo_acao,
                       nome_ativo,data_vencimento,quantidade,valor,codigo_titulo,registro_csv
                """
                        + ATIVOS + (tipo == null ? "" : " and tipo=?") + " order by ordem limit ? offset ?",
                (rs, i) -> CatalogoFiiPapel.lerAtivo(rs),
                parametros);
    }

    private static CoberturaCriCra cobertura(List<Grupo> grupos) {
        long posicoes = 0;
        long comCodigo = 0;
        BigDecimal valor = BigDecimal.ZERO;
        BigDecimal valorComCodigo = BigDecimal.ZERO;
        for (var grupo : grupos) {
            var total = grupo.total();
            if (!TIPOS_CREDITO.contains(total.tipo().toUpperCase(Locale.ROOT))) continue;
            posicoes += total.posicoes();
            comCodigo += grupo.comCodigo();
            valor = valor.add(total.valorReais());
            valorComCodigo = valorComCodigo.add(grupo.valorComCodigo());
        }
        return new CoberturaCriCra(
                posicoes, comCodigo, posicoes - comCodigo, valor, valorComCodigo, valor.subtract(valorComCodigo));
    }

    private static List<Lacuna> lacunas(
            CatalogoFiiPapel.Trimestral informe, List<Grupo> grupos, long posicoes, CoberturaCriCra cobertura) {
        var lacunas = new ArrayList<Lacuna>();
        if (informe.posicoes() == 0) lacunas.add(Lacuna.INFORME_TRIMESTRAL_SEM_POSICOES);
        var valor = grupos.stream().map(g -> g.total().valorReais()).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (informe.posicoes() != posicoes || informe.valorTotal().compareTo(valor) != 0)
            lacunas.add(Lacuna.POSICOES_DIVERGENTES_DO_INFORME);
        if (cobertura.posicoesSemCodigo() > 0) lacunas.add(Lacuna.CRI_CRA_SEM_CODIGO_IDENTIFICADO);
        if (grupos.stream().anyMatch(g -> g.semRegistro() > 0)) lacunas.add(Lacuna.POSICOES_SEM_REGISTRO_CSV);
        if (informe.fonteContestada()) lacunas.add(Lacuna.FONTE_TRIMESTRAL_CONTESTADA);
        return List.copyOf(lacunas);
    }
}
