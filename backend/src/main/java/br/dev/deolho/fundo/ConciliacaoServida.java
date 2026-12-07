package br.dev.deolho.fundo;

import br.dev.deolho.fundo.DocumentosDeOrigem.Fonte;
import br.dev.deolho.fundo.DocumentosDeOrigem.Trecho;
import br.dev.deolho.fundo.carteira.conciliacao.Tolerancias;
import br.dev.deolho.fundo.carteira.devedor.ConciliacaoPlana;
import br.dev.deolho.fundo.carteira.devedor.ConciliacaoPlana.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lê as conciliações gravadas ({@link ConciliacoesGravadas}) e monta as respostas da API: resumo por competência,
 * pares com etapa, confiança e evidência, sobras e o livro de divergências com os dois lados. Cada lado leva a fonte
 * (documento do Fundos.NET, competência, entrega e data de coleta) e o ponto exato: página e retângulo no PDF do
 * relatório; nó do XML na CDA. Sem {@code versao}, a mais recente.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class ConciliacaoServida {
    static final String AVISO_DIVERGENCIAS = "Cada entrada diz o que o Relatório Gerencial informa e o que a CDA "
            + "informa, sem escolher um lado. Divergência entre as fontes não é erro de nenhuma delas nem indício de "
            + "inadimplência.";
    static final String AVISO_EMISSOR = "Emissor declarado é quem a CDA põe como emissor do ativo. Num CRA ou CRI é a "
            + "securitizadora, não o devedor; o devedor é o nome que o Relatório Gerencial dá à linha.";
    private static final Set<String> SECURITIZACAO = Set.of("CRA", "CRI");

    private final JdbcTemplate banco;
    private final DocumentosDeOrigem documentos;
    private final ObjectMapper json = new ObjectMapper();

    ConciliacaoServida(JdbcTemplate banco, DocumentosDeOrigem documentos) {
        this.banco = banco;
        this.documentos = documentos;
    }

    // ------------------------------------------------------------------ respostas

    record Versao(
            int versao, String regra, List<YearMonth> historico, String conteudoSha256, OffsetDateTime importadoEm) {}

    record EmissorNaCda(String cnpj, String nome) {}

    /**
     * Uma linha do relatório. {@code instrumento} é o tipo que o perfil reconhece (CRA, CRI, CPR, FIAGRO);
     * {@code tipoInformado}, o texto impresso.
     *
     * @param par ordem do par da conciliação do mesmo mês; nulo fora de par ou em mês sem CDA
     */
    record LinhaServida(
            int ordem,
            String devedor,
            String setor,
            String regiao,
            String garantia,
            String instrumento,
            String tipoInformado,
            String indexador,
            BigDecimal taxa,
            BigDecimal valorMilhoes,
            BigDecimal percentualPl,
            Trecho origem,
            String situacao,
            Integer par,
            String motivoSobra,
            String detalheSobra) {}

    /**
     * Uma posição da CDA, com o nó do XML. {@code emissorDeclarado} não é devedor (ver {@link #AVISO_EMISSOR}).
     *
     * @param percentualPl valor ÷ PL da CDA, em %
     */
    record PosicaoServida(
            int ordem,
            String caminhoXml,
            String bloco,
            String descricao,
            EmissorNaCda emissorDeclarado,
            String cnpjFundoInvestido,
            LocalDate vencimento,
            String remuneracao,
            BigDecimal valor,
            BigDecimal percentualPl,
            long documentoId,
            String url,
            String situacao,
            Integer par,
            String motivoSobra,
            String detalheSobra) {}

    record Evidencia(
            String regra,
            double erroNormalizado,
            BigDecimal valorRelatorioMilhoes,
            BigDecimal valorCdaMilhoes,
            BigDecimal percentualPlRelatorio,
            BigDecimal percentualPlCda,
            String taxaRelatorio,
            String taxaCda) {}

    /**
     * @param securitizadora o emissor declarado na CDA quando o instrumento das linhas é CRA ou CRI; nulo nos outros
     *                       (numa cota de Fiagro, o ativo é o fundo investido)
     */
    record ParServido(
            int ordem,
            int etapa,
            String etapaDescricao,
            String confianca,
            int candidatos,
            String concordanciaHistorico,
            String motivoHistorico,
            Evidencia evidencia,
            EmissorNaCda securitizadora,
            List<LinhaServida> linhas,
            PosicaoServida posicao) {}

    /** @param percentualConciliado valor conciliado ÷ soma das linhas com devedor, em % */
    record Resumo(
            String cnpjFundo,
            YearMonth competencia,
            Versao versao,
            List<Versao> versoes,
            Fonte cda,
            Fonte relatorio,
            BigDecimal patrimonioLiquidoCda,
            BigDecimal totalRelatorioMilhoes,
            BigDecimal valorConciliavelMilhoes,
            BigDecimal valorConciliadoMilhoes,
            BigDecimal percentualConciliado,
            int pares,
            Map<String, Long> paresPorEtapa,
            Map<String, Long> paresPorConfianca,
            int sobrasRelatorio,
            int sobrasCda,
            Map<String, Long> divergenciasPorTipo) {}

    record Conciliacao(
            Resumo resumo,
            String aviso,
            List<ParServido> pares,
            List<LinhaServida> sobrasRelatorio,
            List<PosicaoServida> sobrasCda,
            List<LinhaServida> linhasDeCaixa) {}

    record LadoRelatorio(String informa, List<LinhaServida> linhas, Fonte fonte) {}

    record LadoCda(String informa, PosicaoServida posicao, Fonte fonte) {}

    record DivergenciaServida(int ordem, String tipo, String redacao, LadoRelatorio relatorio, LadoCda cda) {}

    record Divergencias(
            String cnpjFundo,
            YearMonth competencia,
            Versao versao,
            String aviso,
            Map<String, Long> porTipo,
            List<DivergenciaServida> divergencias) {}

    // ------------------------------------------------------------------ consultas

    /** Competências conciliadas, da mais recente para a mais antiga, cada uma com a versão vigente. */
    public List<Resumo> competencias(String cnpj) {
        var meses = banco.queryForList(
                "select distinct competencia from conciliacao_versao where cnpj_fundo=? order by competencia desc",
                LocalDate.class,
                cnpj);
        return meses.stream()
                .map(m -> carregar(cnpj, YearMonth.from(m), null).map(this::resumo))
                .flatMap(Optional::stream)
                .toList();
    }

    public Optional<Conciliacao> conciliacao(String cnpj, YearMonth competencia, Integer versao) {
        return carregar(cnpj, competencia, versao).map(c -> {
            var p = c.plana();
            var pares = p.pares().stream().map(par -> par(c, par)).toList();
            var sobrasRelatorio = p.linhas().stream()
                    .filter(l -> l.situacao() == Situacao.SOBRA)
                    .map(l -> linha(p.documentoRelatorio(), l))
                    .toList();
            var sobrasCda = p.posicoes().stream()
                    .filter(x -> x.situacao() == Situacao.SOBRA)
                    .map(x -> posicao(p.documentoCda(), x))
                    .toList();
            var caixa = p.linhas().stream()
                    .filter(l -> l.situacao() == Situacao.CAIXA)
                    .map(l -> linha(p.documentoRelatorio(), l))
                    .toList();
            return new Conciliacao(resumo(c), AVISO_EMISSOR, pares, sobrasRelatorio, sobrasCda, caixa);
        });
    }

    public Optional<Divergencias> divergencias(String cnpj, YearMonth competencia, Integer versao) {
        return carregar(cnpj, competencia, versao).map(c -> {
            var p = c.plana();
            var fontes = documentos.fontes(List.of(p.documentoCda(), p.documentoRelatorio()));
            var porOrdem = new HashMap<Integer, LinhaPlana>();
            p.linhas().forEach(l -> porOrdem.put(l.ordem(), l));
            var lista = p.divergencias().stream()
                    .map(d -> new DivergenciaServida(
                            d.ordem(),
                            d.tipo(),
                            d.redacao(),
                            new LadoRelatorio(
                                    d.relatorioInforma(),
                                    d.linhas().stream()
                                            .map(o -> linha(p.documentoRelatorio(), porOrdem.get(o)))
                                            .toList(),
                                    fontes.get(p.documentoRelatorio())),
                            new LadoCda(
                                    d.cdaInforma(),
                                    d.posicao() == null
                                            ? null
                                            : p.posicao(d.posicao())
                                                    .map(x -> posicao(p.documentoCda(), x))
                                                    .orElse(null),
                                    fontes.get(p.documentoCda()))))
                    .toList();
            return new Divergencias(
                    p.cnpjFundo(), p.competencia(), c.versao(), AVISO_DIVERGENCIAS, contar(p.divergencias()), lista);
        });
    }

    // ------------------------------------------------------------------ montagem

    /** Uma versão gravada, lida de volta. */
    record Carregada(long id, Versao versao, List<Versao> versoes, ConciliacaoPlana plana) {}

    /** A conciliação vigente mais recente com competência até {@code ate}, para os meses sem CDA. */
    Optional<Carregada> ultimaAte(String cnpj, YearMonth ate) {
        var meses = banco.queryForList(
                """
                select max(competencia) from conciliacao_versao where cnpj_fundo=? and competencia <= ?
                """,
                LocalDate.class,
                cnpj,
                ate.atDay(1));
        if (meses.isEmpty() || meses.getFirst() == null) return Optional.empty();
        return carregar(cnpj, YearMonth.from(meses.getFirst()), null);
    }

    Optional<Carregada> carregar(String cnpj, YearMonth competencia, Integer versao) {
        var versoes = banco.query(
                """
                select id, versao, regra, historico::text, conteudo_sha256, importado_em from conciliacao_versao
                where cnpj_fundo=? and competencia=? and apto_publicacao order by versao
                """,
                (rs, i) -> Map.entry(
                        rs.getLong("id"),
                        new Versao(
                                rs.getInt("versao"),
                                rs.getString("regra"),
                                meses(rs.getString("historico")),
                                rs.getString("conteudo_sha256"),
                                rs.getObject("importado_em", OffsetDateTime.class))),
                cnpj,
                competencia.atDay(1));
        if (versoes.isEmpty()) return Optional.empty();
        var escolhida = versao == null
                ? Optional.of(versoes.getLast())
                : versoes.stream().filter(v -> v.getValue().versao() == versao).findFirst();
        return escolhida.map(e -> new Carregada(
                e.getKey(),
                e.getValue(),
                versoes.stream().map(Map.Entry::getValue).toList(),
                plana(e.getKey())));
    }

    private ConciliacaoPlana plana(long id) {
        var linhas = banco.query(
                "select * from conciliacao_linha where versao_id=? order by ordem",
                (rs, i) -> new LinhaPlana(
                        rs.getInt("ordem"),
                        rs.getString("devedor"),
                        rs.getString("setor"),
                        rs.getString("regiao"),
                        rs.getString("garantia"),
                        rs.getString("tipo"),
                        rs.getString("tipo_informado"),
                        rs.getString("indexador"),
                        rs.getBigDecimal("taxa"),
                        rs.getBigDecimal("valor_milhoes"),
                        rs.getBigDecimal("percentual_pl"),
                        rs.getInt("pagina"),
                        rs.getFloat("x0"),
                        rs.getFloat("y0"),
                        rs.getFloat("x1"),
                        rs.getFloat("y1"),
                        Situacao.valueOf(rs.getString("situacao")),
                        rs.getObject("par", Integer.class),
                        rs.getString("motivo_sobra"),
                        rs.getString("detalhe_sobra")),
                id);
        var posicoes = banco.query(
                "select * from conciliacao_posicao where versao_id=? order by ordem",
                (rs, i) -> new PosicaoPlana(
                        rs.getInt("ordem"),
                        rs.getString("caminho_xml"),
                        rs.getString("bloco"),
                        rs.getString("descricao"),
                        rs.getString("emissor_cnpj"),
                        rs.getString("emissor_nome"),
                        rs.getString("cnpj_fundo_investido"),
                        rs.getObject("vencimento", LocalDate.class),
                        rs.getString("remuneracao"),
                        rs.getBigDecimal("valor"),
                        rs.getBigDecimal("percentual_pl"),
                        Situacao.valueOf(rs.getString("situacao")),
                        rs.getObject("par", Integer.class),
                        rs.getString("motivo_sobra"),
                        rs.getString("detalhe_sobra")),
                id);
        var pares = banco.query(
                "select * from conciliacao_par where versao_id=? order by ordem",
                (rs, i) -> {
                    int ordem = rs.getInt("ordem");
                    return new ParPlano(
                            ordem,
                            rs.getInt("etapa"),
                            rs.getString("etapa_descricao"),
                            rs.getString("confianca"),
                            rs.getInt("candidatos"),
                            rs.getString("concordancia_historico"),
                            rs.getString("motivo_historico"),
                            rs.getString("regra"),
                            rs.getDouble("erro_normalizado"),
                            rs.getBigDecimal("valor_relatorio_milhoes"),
                            rs.getBigDecimal("valor_cda_milhoes"),
                            rs.getBigDecimal("percentual_pl_relatorio"),
                            rs.getBigDecimal("percentual_pl_cda"),
                            rs.getString("taxa_relatorio"),
                            rs.getString("taxa_cda"),
                            linhas.stream()
                                    .filter(l -> Objects.equals(l.par(), ordem))
                                    .map(LinhaPlana::ordem)
                                    .toList(),
                            rs.getInt("posicao"));
                },
                id);
        var divergencias = banco.query(
                "select ordem,tipo,relatorio_informa,cda_informa,redacao,linhas::text,posicao "
                        + "from conciliacao_divergencia where versao_id=? order by ordem",
                (rs, i) -> new DivergenciaPlana(
                        rs.getInt("ordem"),
                        rs.getString("tipo"),
                        rs.getString("relatorio_informa"),
                        rs.getString("cda_informa"),
                        rs.getString("redacao"),
                        inteiros(rs.getString("linhas")),
                        rs.getObject("posicao", Integer.class)),
                id);
        return banco.queryForObject(
                "select * from conciliacao_versao where id=?",
                (rs, i) -> new ConciliacaoPlana(
                        rs.getString("cnpj_fundo"),
                        YearMonth.from(rs.getObject("competencia", LocalDate.class)),
                        rs.getString("regra"),
                        new Tolerancias(
                                rs.getBigDecimal("tolerancia_so_valor_milhoes"),
                                rs.getBigDecimal("tolerancia_cota_relativa")),
                        meses(rs.getString("historico")),
                        rs.getLong("documento_cda"),
                        rs.getLong("documento_relatorio"),
                        rs.getBigDecimal("patrimonio_liquido_cda"),
                        rs.getBigDecimal("total_relatorio_milhoes"),
                        rs.getBigDecimal("valor_conciliavel_milhoes"),
                        rs.getBigDecimal("valor_conciliado_milhoes"),
                        rs.getBigDecimal("fracao_conciliada"),
                        linhas,
                        posicoes,
                        pares,
                        divergencias),
                id);
    }

    Resumo resumo(Carregada c) {
        var p = c.plana();
        var fontes = documentos.fontes(List.of(p.documentoCda(), p.documentoRelatorio()));
        var porEtapa = new TreeMap<String, Long>();
        var porConfianca = new TreeMap<String, Long>();
        p.pares().forEach(x -> {
            porEtapa.merge(String.valueOf(x.etapa()), 1L, Long::sum);
            porConfianca.merge(x.confianca(), 1L, Long::sum);
        });
        return new Resumo(
                p.cnpjFundo(),
                p.competencia(),
                c.versao(),
                c.versoes(),
                fontes.get(p.documentoCda()),
                fontes.get(p.documentoRelatorio()),
                p.patrimonioLiquidoCda(),
                p.totalRelatorioMilhoes(),
                p.valorConciliavelMilhoes(),
                p.valorConciliadoMilhoes(),
                p.fracaoConciliada().movePointRight(2).setScale(2, java.math.RoundingMode.HALF_UP),
                p.pares().size(),
                porEtapa,
                porConfianca,
                (int) p.linhas().stream()
                        .filter(l -> l.situacao() == Situacao.SOBRA)
                        .count(),
                (int) p.posicoes().stream()
                        .filter(l -> l.situacao() == Situacao.SOBRA)
                        .count(),
                contar(p.divergencias()));
    }

    ParServido par(Carregada c, ParPlano par) {
        var p = c.plana();
        var linhas = p.linhasDoPar(par.ordem());
        var posicao = p.posicao(par.posicao()).orElseThrow();
        return new ParServido(
                par.ordem(),
                par.etapa(),
                par.etapaDescricao(),
                par.confianca(),
                par.candidatos(),
                par.concordanciaHistorico(),
                par.motivoHistorico(),
                new Evidencia(
                        par.regra(),
                        par.erroNormalizado(),
                        par.valorRelatorioMilhoes(),
                        par.valorCdaMilhoes(),
                        par.percentualPlRelatorio(),
                        par.percentualPlCda(),
                        par.taxaRelatorio(),
                        par.taxaCda()),
                securitizadora(linhas, posicao),
                linhas.stream().map(l -> linha(p.documentoRelatorio(), l)).toList(),
                posicao(p.documentoCda(), posicao));
    }

    /** O emissor declarado só é chamado de securitizadora quando o instrumento é CRA ou CRI. */
    static EmissorNaCda securitizadora(List<LinhaPlana> linhas, PosicaoPlana posicao) {
        boolean securitizacao = !linhas.isEmpty()
                && linhas.stream().allMatch(l -> l.tipo() != null && SECURITIZACAO.contains(l.tipo()));
        return securitizacao && posicao.emissorCnpj() != null
                ? new EmissorNaCda(posicao.emissorCnpj(), posicao.emissorNome())
                : null;
    }

    static LinhaServida linha(long documento, LinhaPlana l) {
        return new LinhaServida(
                l.ordem(),
                l.devedor(),
                l.setor(),
                l.regiao(),
                l.garantia(),
                l.tipo(),
                l.tipoInformado(),
                l.indexador(),
                l.taxa(),
                l.valorMilhoes(),
                l.percentualPl(),
                DocumentosDeOrigem.trecho(documento, l.pagina(), l.x0(), l.y0(), l.x1(), l.y1()),
                l.situacao() == null ? null : l.situacao().name(),
                l.par(),
                l.motivoSobra(),
                l.detalheSobra());
    }

    static PosicaoServida posicao(long documento, PosicaoPlana p) {
        return new PosicaoServida(
                p.ordem(),
                p.caminhoXml(),
                p.bloco(),
                p.descricao(),
                p.emissorCnpj() == null ? null : new EmissorNaCda(p.emissorCnpj(), p.emissorNome()),
                p.cnpjFundoInvestido(),
                p.vencimento(),
                p.remuneracao(),
                p.valor(),
                p.percentualPl(),
                documento,
                CarteirasImportadas.VISUALIZAR + documento,
                p.situacao().name(),
                p.par(),
                p.motivoSobra(),
                p.detalheSobra());
    }

    private static Map<String, Long> contar(List<DivergenciaPlana> divergencias) {
        var porTipo = new TreeMap<String, Long>();
        divergencias.forEach(d -> porTipo.merge(d.tipo(), 1L, Long::sum));
        return porTipo;
    }

    private List<YearMonth> meses(String texto) {
        try {
            return json.readValue(texto, new TypeReference<List<String>>() {}).stream()
                    .map(YearMonth::parse)
                    .toList();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private List<Integer> inteiros(String texto) {
        try {
            return json.readValue(texto, new TypeReference<List<Integer>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
