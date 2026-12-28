package br.dev.deolho.fundo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Leitura declaratória da posição trimestral por classe, data e versão importadas. */
@Service
class HistoricoCarteiraFiiPapel {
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
        POSICOES_SEM_REGISTRO_CSV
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
                pagina.resultado(total, informes),
                total == 0 ? List.of(Lacuna.SEM_INFORMES_TRIMESTRAIS) : List.of()));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<Carteira> consultar(
            String ticker, LocalDate referencia, Integer versao, String tipo, Pagina pagina) {
        String normalizado = ticker.toUpperCase(Locale.ROOT);
        String cnpj = InformesFiiPapel.CLASSES.get(normalizado);
        if (cnpj == null) return Optional.empty();
        var informe = banco
                .query(
                        INFORMES + " and data_referencia=?" + (versao == null ? "" : " and versao=?")
                                + " order by versao desc limit 1",
                        (rs, i) -> CatalogoFiiPapel.lerTrimestral(rs),
                        versao == null ? new Object[] {cnpj, referencia} : new Object[] {cnpj, referencia, versao})
                .stream()
                .findFirst()
                .orElse(null);
        if (informe == null) {
            return Optional.of(new Carteira(
                    normalizado,
                    cnpj,
                    referencia,
                    versao,
                    tipo,
                    "BRL",
                    null,
                    List.of(),
                    null,
                    pagina.resultado(0, List.of()),
                    List.of(Lacuna.SEM_INFORME_TRIMESTRAL_NO_RECORTE)));
        }

        var grupos = grupos(cnpj, informe);
        var cobertura = cobertura(grupos);
        long declaradas = grupos.stream().mapToLong(g -> g.total().posicoes()).sum();
        long totalFiltrado = tipo == null
                ? declaradas
                : grupos.stream()
                        .filter(g -> tipo.equals(g.total().tipo()))
                        .mapToLong(g -> g.total().posicoes())
                        .sum();
        var lacunas = lacunas(informe, grupos, declaradas, cobertura);
        var ativos = pagina.deslocamento() >= totalFiltrado
                ? List.<CatalogoFiiPapel.Ativo>of()
                : listarAtivos(cnpj, informe, tipo, pagina);
        return Optional.of(new Carteira(
                normalizado,
                cnpj,
                referencia,
                versao,
                tipo,
                "BRL",
                informe,
                grupos.stream().map(Grupo::total).toList(),
                cobertura,
                pagina.resultado(totalFiltrado, ativos),
                lacunas));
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
                (rs, i) -> new Grupo(
                        new TotalTipo(rs.getString("tipo"), rs.getLong("posicoes"), rs.getBigDecimal("valor")),
                        rs.getLong("com_codigo"),
                        rs.getBigDecimal("valor_com_codigo"),
                        rs.getLong("sem_registro")),
                cnpj,
                informe.dataReferencia(),
                informe.versao());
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
        return List.copyOf(lacunas);
    }
}
