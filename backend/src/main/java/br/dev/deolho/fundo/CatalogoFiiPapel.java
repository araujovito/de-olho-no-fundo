package br.dev.deolho.fundo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serve somente os informes oficiais já importados dos pilotos. O registro mensal e o trimestral têm calendários
 * independentes. "Mais recente" significa a maior data importada e, nela, a maior versão importada.
 */
@Service
class CatalogoFiiPapel {
    private final JdbcTemplate banco;

    CatalogoFiiPapel(JdbcTemplate banco) {
        this.banco = banco;
    }

    public record Mensal(
            LocalDate competencia,
            int versao,
            LocalDate dataEntrega,
            String nomeInformado,
            String isinInformado,
            BigDecimal patrimonioLiquido,
            BigDecimal valorPatrimonialCota,
            int numeroCotistas,
            long cotasEmitidas,
            BigDecimal valorAtivo,
            LocalDate dataInformacaoCotistas,
            String fonteUrl,
            String arquivosCsv,
            String arquivoSha256,
            OffsetDateTime coletadoEm,
            Boolean cotaCoerente,
            String observacao) {}

    public record Trimestral(
            LocalDate dataReferencia,
            int versao,
            LocalDate dataEntrega,
            String nomeInformado,
            int posicoes,
            BigDecimal valorTotal,
            String fonteUrl,
            String arquivosCsv,
            String arquivoSha256,
            OffsetDateTime coletadoEm,
            String conteudoSha256) {}

    public record Ativo(
            int ordem,
            String tipo,
            String emissor,
            String cnpjEmissorInformado,
            String cnpjEmissor,
            String emissao,
            String serie,
            String codigoAcao,
            String nomeAtivo,
            LocalDate dataVencimento,
            BigDecimal quantidade,
            BigDecimal valor,
            String codigoTitulo,
            Integer registroCsv) {}

    public enum Lacuna {
        SEM_INFORME_MENSAL_IMPORTADO,
        SEM_INFORME_TRIMESTRAL_IMPORTADO,
        INFORME_TRIMESTRAL_SEM_POSICOES
    }

    public record Resumo(
            String ticker,
            String cnpjClasse,
            String nome,
            Mensal mensal,
            Trimestral trimestral,
            List<Lacuna> lacunas) {}

    public record Ficha(
            String ticker,
            String cnpjClasse,
            String nome,
            Mensal mensal,
            Trimestral trimestral,
            List<Lacuna> lacunas,
            List<Ativo> ativos) {
        Ficha(Resumo resumo, List<Ativo> ativos) {
            this(
                    resumo.ticker(),
                    resumo.cnpjClasse(),
                    resumo.nome(),
                    resumo.mensal(),
                    resumo.trimestral(),
                    resumo.lacunas(),
                    List.copyOf(ativos));
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Resumo> listar() {
        return InformesFiiPapel.CLASSES.keySet().stream()
                .sorted()
                .map(this::resumo)
                .toList();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<Ficha> ficha(String ticker) {
        String normalizado = ticker == null ? "" : ticker.toUpperCase(Locale.ROOT);
        if (!InformesFiiPapel.CLASSES.containsKey(normalizado)) return Optional.empty();

        var resumo = resumo(normalizado);
        var trimestre = resumo.trimestral();
        // Lê os ativos pela mesma chave da versão exibida, nunca pelo ticker ou por data aproximada.
        var ativos = trimestre == null
                ? List.<Ativo>of()
                : banco.query(
                        """
                select ordem,tipo,emissor,cnpj_emissor_informado,cnpj_emissor,emissao,serie,codigo_acao,
                       nome_ativo,data_vencimento,quantidade,valor,codigo_titulo,registro_csv
                from ativo_trimestral_fii
                where cnpj_classe=? and data_referencia=? and versao=? order by ordem
                """,
                        (rs, i) -> new Ativo(
                                rs.getInt("ordem"),
                                rs.getString("tipo"),
                                rs.getString("emissor"),
                                rs.getString("cnpj_emissor_informado"),
                                rs.getString("cnpj_emissor"),
                                rs.getString("emissao"),
                                rs.getString("serie"),
                                rs.getString("codigo_acao"),
                                rs.getString("nome_ativo"),
                                rs.getObject("data_vencimento", LocalDate.class),
                                rs.getBigDecimal("quantidade"),
                                rs.getBigDecimal("valor"),
                                rs.getString("codigo_titulo"),
                                rs.getObject("registro_csv", Integer.class)),
                        resumo.cnpjClasse(),
                        trimestre.dataReferencia(),
                        trimestre.versao());
        return Optional.of(new Ficha(resumo, ativos));
    }

    private Resumo resumo(String ticker) {
        String cnpj = InformesFiiPapel.CLASSES.get(ticker);
        var mensal = ultimoMensal(cnpj);
        var trimestre = ultimoTrimestral(cnpj);
        var lacunas = new ArrayList<Lacuna>();
        if (mensal == null) lacunas.add(Lacuna.SEM_INFORME_MENSAL_IMPORTADO);
        if (trimestre == null) lacunas.add(Lacuna.SEM_INFORME_TRIMESTRAL_IMPORTADO);
        else if (trimestre.posicoes() == 0) lacunas.add(Lacuna.INFORME_TRIMESTRAL_SEM_POSICOES);
        // O nome usado no catálogo é conveniência: ambos os nomes declarados ficam disponíveis nos informes.
        String nome = mensal != null ? mensal.nomeInformado() : trimestre != null ? trimestre.nomeInformado() : null;
        return new Resumo(ticker, cnpj, nome, mensal, trimestre, List.copyOf(lacunas));
    }

    private Mensal ultimoMensal(String cnpj) {
        return banco
                .query(
                        """
                select competencia,versao,data_entrega,nome_informado,isin_informado,patrimonio_liquido,
                       valor_patrimonial_cota,numero_cotistas,cotas_emitidas,valor_ativo,data_informacao_cotistas,
                       fonte_url,arquivos_csv,arquivo_sha256,coletado_em
                from informe_mensal_fii where cnpj_classe=?
                order by competencia desc, versao desc limit 1
                """,
                        (rs, i) -> {
                            var ponto = SerieLonga.ponto(
                                    "FII",
                                    rs.getString("fonte_url"),
                                    rs.getString("arquivos_csv"),
                                    rs.getInt("versao"),
                                    rs.getObject("data_entrega", LocalDate.class),
                                    rs.getBigDecimal("patrimonio_liquido"),
                                    rs.getBigDecimal("valor_patrimonial_cota"),
                                    rs.getInt("numero_cotistas"),
                                    rs.getLong("cotas_emitidas"),
                                    rs.getString("arquivo_sha256"),
                                    rs.getObject("coletado_em", OffsetDateTime.class));
                            return new Mensal(
                                    rs.getObject("competencia", LocalDate.class),
                                    ponto.versao(),
                                    ponto.dataEntrega(),
                                    rs.getString("nome_informado"),
                                    rs.getString("isin_informado"),
                                    ponto.patrimonioLiquido(),
                                    ponto.valorPatrimonialCota(),
                                    ponto.numeroCotistas(),
                                    ponto.cotasEmitidas(),
                                    rs.getBigDecimal("valor_ativo"),
                                    rs.getObject("data_informacao_cotistas", LocalDate.class),
                                    ponto.fonteUrl(),
                                    ponto.arquivosCsv(),
                                    ponto.arquivoSha256(),
                                    ponto.coletadoEm(),
                                    ponto.cotaCoerente(),
                                    ponto.observacao());
                        },
                        cnpj)
                .stream()
                .findFirst()
                .orElse(null);
    }

    private Trimestral ultimoTrimestral(String cnpj) {
        return banco
                .query(
                        """
                select data_referencia,versao,data_entrega,nome_informado,posicoes,valor_total,
                       fonte_url,arquivos_csv,arquivo_sha256,coletado_em,conteudo_sha256
                from informe_trimestral_fii where cnpj_classe=?
                order by data_referencia desc, versao desc limit 1
                """,
                        (rs, i) -> new Trimestral(
                                rs.getObject("data_referencia", LocalDate.class),
                                rs.getInt("versao"),
                                rs.getObject("data_entrega", LocalDate.class),
                                rs.getString("nome_informado"),
                                rs.getInt("posicoes"),
                                rs.getBigDecimal("valor_total"),
                                rs.getString("fonte_url"),
                                rs.getString("arquivos_csv"),
                                rs.getString("arquivo_sha256"),
                                rs.getObject("coletado_em", OffsetDateTime.class),
                                rs.getString("conteudo_sha256")),
                        cnpj)
                .stream()
                .findFirst()
                .orElse(null);
    }
}
