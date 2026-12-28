package br.dev.deolho.fundo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava os informes do período FII e monta a série patrimonial do RURA11 juntando-os ao informe Fiagro.
 *
 * <p>Regras da série: cada mês mostra o que cada fonte entregou, com versão vigente, arquivo e coleta; um mês
 * sem informe em nenhuma fonte aparece como lacuna, nunca preenchido com o vizinho; se duas fontes cobrirem o
 * mesmo mês, as duas aparecem e nenhuma é escolhida; uma cota declarada incoerente com PL ÷ cotas fica como veio,
 * com a observação ao lado.
 */
@Service
class SerieLonga {
    private static final String CNPJ = InformeCvm.CNPJ;
    /** Tolerância da coerência cota × PL ÷ cotas: o Fiagro publica a cota com duas casas (erro até 0,05%). */
    static final BigDecimal TOLERANCIA_COTA = new BigDecimal("0.001");

    private final JdbcTemplate banco;
    private final InformesMensais fiagro;

    SerieLonga(JdbcTemplate banco, InformesMensais fiagro) {
        this.banco = banco;
        this.fiagro = fiagro;
    }

    public record Ponto(
            String regime,
            String fonteUrl,
            String arquivosCsv,
            int versao,
            LocalDate dataEntrega,
            BigDecimal patrimonioLiquido,
            BigDecimal valorPatrimonialCota,
            int numeroCotistas,
            long cotasEmitidas,
            Boolean cotaCoerente,
            String observacao,
            String arquivoSha256,
            OffsetDateTime coletadoEm) {}

    public record CarteiraFii(
            LocalDate dataReferencia,
            int versao,
            LocalDate dataEntrega,
            int posicoes,
            BigDecimal valorTotal,
            String fonteUrl,
            String arquivosCsv,
            String arquivoSha256,
            OffsetDateTime coletadoEm) {}

    /** {@code situacao}: INFORMADO, LACUNA (nenhuma fonte tem o mês) ou DUAS_FONTES. */
    public record Mes(YearMonth competencia, String situacao, List<Ponto> pontos, List<CarteiraFii> carteirasFii) {}

    public record Serie(
            String cnpjClasse, YearMonth inicio, YearMonth fim, int meses, List<YearMonth> lacunas, List<Mes> serie) {}

    public record AtivoFii(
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
            BigDecimal valor) {}

    public record CarteiraDetalhada(CarteiraFii informe, List<AtivoFii> ativos) {}

    @Transactional
    public int gravarMensal(InformeFiiCvm.LoteMensal lote) {
        exigirRura(lote.cnpjClasse());
        travarFundo(
                lote.meses().getLast().nome(),
                lote.fonte().toString(),
                lote.meses().getLast().competencia());
        int inseridas = 0;
        for (var m : lote.meses()) {
            var atual = banco.queryForList(
                    """
                select data_entrega, isin_informado, patrimonio_liquido, valor_patrimonial_cota, numero_cotistas,
                       cotas_emitidas, valor_ativo, data_informacao_cotistas
                from informe_mensal_fii where cnpj_classe=? and competencia=? and versao=?
                """,
                    CNPJ,
                    m.competencia(),
                    m.versao());
            if (!atual.isEmpty()) {
                var a = atual.getFirst();
                if (!m.entrega().equals(data(a.get("data_entrega")))
                        || !Objects.equals(m.isin(), a.get("isin_informado"))
                        || !igual(m.pl(), a.get("patrimonio_liquido"))
                        || !igual(m.vpc(), a.get("valor_patrimonial_cota"))
                        || m.cotistas() != ((Number) a.get("numero_cotistas")).intValue()
                        || m.cotas() != ((Number) a.get("cotas_emitidas")).longValue()
                        || !igual(m.valorAtivo(), a.get("valor_ativo"))
                        || !Objects.equals(m.dataInformacaoCotistas(), data(a.get("data_informacao_cotistas"))))
                    throw new IllegalStateException(
                            "Versão existente com valores diferentes: " + m.competencia() + " v" + m.versao());
                continue;
            }
            inseridas += banco.update(
                    """
                insert into informe_mensal_fii(cnpj_classe,competencia,versao,data_entrega,nome_informado,
                    isin_informado,patrimonio_liquido,valor_patrimonial_cota,numero_cotistas,cotas_emitidas,
                    valor_ativo,data_informacao_cotistas,fonte_url,arquivos_csv,arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    CNPJ,
                    m.competencia(),
                    m.versao(),
                    m.entrega(),
                    m.nome(),
                    m.isin(),
                    m.pl(),
                    m.vpc(),
                    m.cotistas(),
                    m.cotas(),
                    m.valorAtivo(),
                    m.dataInformacaoCotistas(),
                    lote.fonte().toString(),
                    String.join(" + ", lote.arquivos()),
                    lote.sha256(),
                    lote.coleta().atOffset(ZoneOffset.UTC));
        }
        return inseridas;
    }

    @Transactional
    public int gravarTrimestral(InformeFiiCvm.LoteTrimestral lote) {
        exigirRura(lote.cnpjClasse());
        var ultimo = lote.trimestres().getLast();
        travarFundo(
                ultimo.nome(), lote.fonte().toString(), ultimo.dataReferencia().withDayOfMonth(1));
        int inseridos = 0;
        for (var t : lote.trimestres()) {
            var conteudo = conteudo(t.ativos());
            var atual = banco.queryForList(
                    """
                select data_entrega, conteudo_sha256 from informe_trimestral_fii
                where cnpj_classe=? and data_referencia=? and versao=?
                """,
                    CNPJ,
                    t.dataReferencia(),
                    t.versao());
            if (!atual.isEmpty()) {
                var a = atual.getFirst();
                if (!t.entrega().equals(data(a.get("data_entrega"))) || !conteudo.equals(a.get("conteudo_sha256")))
                    throw new IllegalStateException(
                            "Versão existente com valores diferentes: " + t.dataReferencia() + " v" + t.versao());
                continue;
            }
            banco.update(
                    """
                insert into informe_trimestral_fii(cnpj_classe,data_referencia,versao,data_entrega,nome_informado,
                    posicoes,valor_total,conteudo_sha256,fonte_url,arquivos_csv,arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    CNPJ,
                    t.dataReferencia(),
                    t.versao(),
                    t.entrega(),
                    t.nome(),
                    t.ativos().size(),
                    t.valorTotal(),
                    conteudo,
                    lote.fonte().toString(),
                    String.join(" + ", lote.arquivos()),
                    lote.sha256(),
                    lote.coleta().atOffset(ZoneOffset.UTC));
            banco.batchUpdate(
                    """
                insert into ativo_trimestral_fii(cnpj_classe,data_referencia,versao,ordem,tipo,emissor,
                    cnpj_emissor_informado,cnpj_emissor,emissao,serie,codigo_acao,nome_ativo,data_vencimento,
                    quantidade,valor)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    t.ativos().stream()
                            .map(x -> new Object[] {
                                CNPJ,
                                t.dataReferencia(),
                                t.versao(),
                                x.ordem(),
                                x.tipo(),
                                x.emissor(),
                                x.cnpjEmissorInformado(),
                                x.cnpjEmissor(),
                                x.emissao(),
                                x.serie(),
                                x.codigoAcao(),
                                x.nomeAtivo(),
                                x.vencimento(),
                                x.quantidade(),
                                x.valor()
                            })
                            .toList());
            inseridos++;
        }
        return inseridos;
    }

    public Serie serie() {
        var pontos = new TreeMap<YearMonth, List<Ponto>>();
        for (var p : banco.query(
                """
                select distinct on (competencia) * from informe_mensal_fii where cnpj_classe=?
                order by competencia, versao desc
                """,
                (rs, i) -> Map.entry(
                        YearMonth.from(rs.getObject("competencia", LocalDate.class)),
                        ponto(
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
                                rs.getObject("coletado_em", OffsetDateTime.class))),
                CNPJ))
            pontos.computeIfAbsent(p.getKey(), k -> new ArrayList<>()).add(p.getValue());
        for (var o : fiagro.vigentes()) {
            var mes = YearMonth.from(o.competencia());
            pontos.computeIfAbsent(mes, k -> new ArrayList<>())
                    .add(ponto(
                            "FIAGRO",
                            o.fonteUrl(),
                            "inf_mensal_fiagro_" + InformeCvm.MES.format(mes) + ".csv",
                            o.versao(),
                            o.dataEntrega(),
                            o.patrimonioLiquido(),
                            o.valorPatrimonialCota(),
                            o.numeroCotistas(),
                            o.cotasEmitidas(),
                            o.arquivoSha256(),
                            o.coletadoEm()));
        }
        var carteiras = carteirasVigentes().stream()
                .collect(Collectors.groupingBy(
                        c -> YearMonth.from(c.dataReferencia()), TreeMap::new, Collectors.toList()));
        if (pontos.isEmpty()) return new Serie(CNPJ, null, null, 0, List.of(), List.of());
        var inicio = pontos.firstKey();
        var fim = pontos.lastKey();
        var meses = new ArrayList<Mes>();
        var lacunas = new ArrayList<YearMonth>();
        for (var mes = inicio; !mes.isAfter(fim); mes = mes.plusMonths(1)) {
            var doMes = pontos.getOrDefault(mes, List.of());
            String situacao = doMes.isEmpty() ? "LACUNA" : doMes.size() > 1 ? "DUAS_FONTES" : "INFORMADO";
            if (doMes.isEmpty()) lacunas.add(mes);
            meses.add(new Mes(mes, situacao, List.copyOf(doMes), carteiras.getOrDefault(mes, List.of())));
        }
        return new Serie(CNPJ, inicio, fim, meses.size(), List.copyOf(lacunas), List.copyOf(meses));
    }

    public Optional<CarteiraDetalhada> carteira(LocalDate dataReferencia) {
        var informe = carteirasVigentes().stream()
                .filter(c -> c.dataReferencia().equals(dataReferencia))
                .findFirst();
        return informe.map(c -> new CarteiraDetalhada(
                c,
                banco.query(
                        """
                select * from ativo_trimestral_fii where cnpj_classe=? and data_referencia=? and versao=? order by ordem
                """,
                        (rs, i) -> new AtivoFii(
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
                                rs.getBigDecimal("valor")),
                        CNPJ,
                        c.dataReferencia(),
                        c.versao())));
    }

    private List<CarteiraFii> carteirasVigentes() {
        return banco.query(
                """
            select distinct on (data_referencia) * from informe_trimestral_fii where cnpj_classe=?
            order by data_referencia, versao desc
            """,
                (rs, i) -> new CarteiraFii(
                        rs.getObject("data_referencia", LocalDate.class),
                        rs.getInt("versao"),
                        rs.getObject("data_entrega", LocalDate.class),
                        rs.getInt("posicoes"),
                        rs.getBigDecimal("valor_total"),
                        rs.getString("fonte_url"),
                        rs.getString("arquivos_csv"),
                        rs.getString("arquivo_sha256"),
                        rs.getObject("coletado_em", OffsetDateTime.class)),
                CNPJ);
    }

    static Ponto ponto(
            String regime,
            String url,
            String arquivos,
            int versao,
            LocalDate entrega,
            BigDecimal pl,
            BigDecimal vpc,
            int cotistas,
            long cotas,
            String sha,
            OffsetDateTime coleta) {
        Boolean coerente = null;
        String observacao = null;
        if (cotas > 0) {
            var implicita = pl.divide(BigDecimal.valueOf(cotas), 10, RoundingMode.HALF_EVEN);
            coerente = vpc.subtract(implicita).abs().compareTo(implicita.abs().multiply(TOLERANCIA_COTA)) <= 0;
            if (!coerente)
                observacao = "A fonte informa valor patrimonial da cota de "
                        + vpc.stripTrailingZeros().toPlainString()
                        + "; patrimônio líquido ÷ cotas emitidas dá "
                        + implicita.setScale(4, RoundingMode.HALF_EVEN).toPlainString()
                        + ". O valor da fonte é mantido como veio.";
        }
        return new Ponto(
                regime, url, arquivos, versao, entrega, pl, vpc, cotistas, cotas, coerente, observacao, sha, coleta);
    }

    /** A rota histórica ainda é exclusiva de RURA11; nunca gravar um lote de outro fundo nessa série. */
    private static void exigirRura(String cnpj) {
        if (!CNPJ.equals(cnpj)) throw new IllegalArgumentException("Série RURA11 exige lote da própria classe");
    }

    private void travarFundo(String nome, String url, LocalDate referencia) {
        banco.update(
                """
            insert into fundo(cnpj,nome,categoria,ticker,fonte_url,data_referencia)
            values (?,?,'FIAGRO','RURA11',?,?) on conflict (cnpj) do nothing
            """,
                CNPJ,
                nome,
                url,
                referencia);
        // Mesma trava do informe Fiagro: cargas do RURA11 não se intercalam.
        banco.queryForObject("select cnpj from fundo where cnpj=? for update", String.class, CNPJ);
    }

    static String conteudo(List<InformeFiiCvm.AtivoFii> ativos) {
        var texto = ativos.stream()
                .map(a -> String.join(
                        "\u001f",
                        String.valueOf(a.ordem()),
                        a.tipo(),
                        Objects.toString(a.emissor(), ""),
                        Objects.toString(a.cnpjEmissorInformado(), ""),
                        Objects.toString(a.emissao(), ""),
                        Objects.toString(a.serie(), ""),
                        Objects.toString(a.codigoAcao(), ""),
                        Objects.toString(a.nomeAtivo(), ""),
                        Objects.toString(a.vencimento(), ""),
                        plano(a.quantidade()),
                        plano(a.valor())))
                .collect(Collectors.joining("\n"));
        return CsvCvm.sha256(texto.getBytes(StandardCharsets.UTF_8));
    }

    private static String plano(BigDecimal v) {
        return v == null ? "" : v.stripTrailingZeros().toPlainString();
    }

    private static boolean igual(BigDecimal novo, Object gravado) {
        if (novo == null || gravado == null) return novo == null && gravado == null;
        return novo.compareTo((BigDecimal) gravado) == 0;
    }

    private static LocalDate data(Object valor) {
        return valor == null ? null : valor instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) valor;
    }
}
