package br.dev.deolho.fundo;

import br.dev.deolho.fundo.lookthrough.LookThroughGravavel;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava o <i>look-through</i> por competência, em versões, e responde às consultas da API.
 *
 * <p>Gravar a mesma competência com o mesmo conteúdo ({@link LookThroughGravavel#conteudoSha256()}) não grava nada;
 * conteúdo diferente vira a versão seguinte, e a anterior fica como estava. As consultas usam a versão mais recente,
 * ou a pedida.
 */
@Service
class LookThroughGravado {
    static final String CNPJ = InformeCvm.CNPJ;
    static final String FONTE_CDA = "CDA (Composição da Carteira) entregue no Fundos.NET";
    static final String AVISO_EMISSOR = "Emissor declarado é quem a CDA põe como emissor do ativo. Num CRA é a "
            + "securitizadora, não o devedor; esta lista não é exposição por devedor.";

    private final JdbcTemplate banco;
    private final ObjectMapper json = new ObjectMapper();

    LookThroughGravado(JdbcTemplate banco) {
        this.banco = banco;
    }

    // ------------------------------------------------------------------ gravação

    /** @param nova falso quando a competência já tinha uma versão com o mesmo conteúdo */
    record Gravacao(YearMonth competencia, int versao, boolean nova) {}

    @Transactional
    public Gravacao gravar(LookThroughGravavel g, Instant agora) {
        // Duas importações da mesma competência ao mesmo tempo não criam duas versões iguais
        banco.query(
                "select pg_advisory_xact_lock(hashtext(?))",
                (ResultSetExtractor<Void>) rs -> null,
                "lookthrough:" + g.cnpjRaiz() + ":" + g.competencia());
        var sha = g.conteudoSha256();
        var ultima = banco.query(
                """
                select versao, case when apto_publicacao then conteudo_sha256 else '' end from lookthrough_versao
                where cnpj_raiz=? and competencia=? order by versao desc limit 1
                """,
                (rs, i) -> Map.entry(rs.getInt(1), rs.getString(2)),
                g.cnpjRaiz(),
                mes(g.competencia()));
        if (!ultima.isEmpty() && ultima.getFirst().getValue().equals(sha))
            return new Gravacao(g.competencia(), ultima.getFirst().getKey(), false);
        int versao = ultima.isEmpty() ? 1 : ultima.getFirst().getKey() + 1;
        var p = g.parametros();
        long id = banco.queryForObject(
                """
                insert into lookthrough_versao(cnpj_raiz,competencia,versao,regra,niveis_maximos,
                    defasagem_maxima_meses,tolerancia_saldo_pl,documento_raiz,patrimonio_liquido,diferenca_saldo_pl,
                    total_direto,total_indireto_detalhado,total_indireto_nao_detalhado,conteudo_sha256,importado_em,apto_publicacao)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,true) returning id
                """,
                Long.class,
                g.cnpjRaiz(),
                mes(g.competencia()),
                versao,
                g.regra(),
                p.niveisMaximos(),
                p.defasagemMaximaMeses(),
                p.toleranciaSaldoPl(),
                g.documentoRaiz(),
                g.patrimonioLiquido(),
                g.diferencaSaldoPl(),
                g.totalDireto(),
                g.totalIndiretoDetalhado(),
                g.totalIndiretoNaoDetalhado(),
                sha,
                OffsetDateTime.ofInstant(agora, ZoneOffset.UTC));
        banco.batchUpdate(
                """
                insert into lookthrough_documento(versao_id,documento_id,papel,cnpj_fundo,nome_fundo,competencia,
                    versao_documento,gerado_em,data_entrega,arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?)
                """,
                g.documentos().stream()
                        .map(d -> new Object[] {
                            id,
                            d.id(),
                            d.papel().name(),
                            d.cnpjFundo(),
                            d.nomeFundo(),
                            mes(d.competencia()),
                            d.versao(),
                            d.geradoEm(),
                            d.dataEntrega(),
                            d.sha256(),
                            OffsetDateTime.ofInstant(d.coletadoEm(), ZoneOffset.UTC)
                        })
                        .toList());
        banco.batchUpdate(
                """
                insert into lookthrough_exposicao(versao_id,ordem,tipo,caminho,nivel,cnpj_fundo_declarante,
                    nome_fundo_declarante,documento_id,caminho_xml,classe,natureza,codigo,descricao,
                    emissor_declarado_cnpj,emissor_declarado_nome,emissor_declarado_pessoa_fisica,vencimento,
                    valor_declarado,fator,valor)
                values (?,?,?,?::jsonb,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                g.exposicoes().stream()
                        .map(e -> new Object[] {
                            id,
                            e.ordem(),
                            e.tipo().name(),
                            texto(e.caminho()),
                            e.nivel(),
                            e.cnpjFundoDeclarante(),
                            e.nomeFundoDeclarante(),
                            e.documentoId(),
                            e.caminhoXml(),
                            e.classe().name(),
                            e.classe().natureza.name(),
                            e.codigo(),
                            e.descricao(),
                            e.emissorDeclaradoCnpj(),
                            e.emissorDeclaradoNome(),
                            e.emissorDeclaradoPessoaFisica(),
                            e.vencimento(),
                            e.valorDeclarado(),
                            e.fator(),
                            e.valor()
                        })
                        .toList());
        banco.batchUpdate(
                """
                insert into lookthrough_nao_detalhada(versao_id,ordem,caminho,nivel,cnpj_fundo,nome_fundo,motivo,
                    motivo_descricao,detalhe,documento_id,caminho_xml,documento_investido_id,codigo,valor)
                values (?,?,?::jsonb,?,?,?,?,?,?,?,?,?,?,?)
                """,
                g.naoDetalhadas().stream()
                        .map(n -> new Object[] {
                            id,
                            n.ordem(),
                            texto(n.caminho()),
                            n.nivel(),
                            n.cnpjFundo(),
                            n.nomeFundo(),
                            n.motivo().name(),
                            n.motivo().descricao,
                            n.detalhe(),
                            n.documentoId(),
                            n.caminhoXml(),
                            n.documentoInvestido(),
                            n.codigo(),
                            n.valor()
                        })
                        .toList());
        banco.batchUpdate(
                """
                insert into lookthrough_fundo_aberto(versao_id,ordem,caminho,nivel,cnpj_fundo,nome_fundo,
                    competencia_investido,defasagem_meses,documento_id,valor_atribuido,pl_investido,saldo_investido,
                    participacao,avisos)
                values (?,?,?::jsonb,?,?,?,?,?,?,?,?,?,?,?::jsonb)
                """,
                g.fundosAbertos().stream()
                        .map(a -> new Object[] {
                            id,
                            a.ordem(),
                            texto(a.caminho()),
                            a.nivel(),
                            a.cnpjFundo(),
                            a.nomeFundo(),
                            mes(a.competenciaInvestido()),
                            a.defasagemMeses(),
                            a.documentoId(),
                            a.valorAtribuido(),
                            a.plInvestido(),
                            a.saldoInvestido(),
                            a.participacao(),
                            texto(a.avisos())
                        })
                        .toList());
        for (var l : g.ligacoes()) {
            banco.update(
                    """
                    insert into lookthrough_ligacao(versao_id,veiculo_cnpj,veiculo_nome,devedor_no_relatorio,
                        cra_emissor_declarado_cnpj,cra_vencimento,cra_spread,cra_ultima_competencia,
                        cra_ligacao_ao_devedor,primeira_competencia_veiculo,valor_veiculo,situacao_veiculo,lacunas)
                    values (?,?,?,?,?,?,?,?,?,?,?,?,?::jsonb)
                    """,
                    id,
                    l.veiculoCnpj(),
                    l.veiculoNome(),
                    l.devedorNoRelatorio(),
                    l.craEmissorDeclaradoCnpj(),
                    l.craVencimento(),
                    l.craSpread(),
                    mes(l.craUltimaCompetencia()),
                    l.craLigacaoAoDevedor(),
                    mes(l.primeiraCompetenciaVeiculo()),
                    l.valorVeiculo(),
                    l.situacaoVeiculo(),
                    texto(l.lacunas()));
            var ordem = 0;
            var linhas = new ArrayList<Object[]>();
            for (var e : l.evidencias())
                linhas.add(new Object[] {
                    id, l.veiculoCnpj(), ++ordem, e.fonte(), e.documentoId(), e.pagina(), e.trecho(), e.documental()
                });
            banco.batchUpdate(
                    """
                    insert into lookthrough_ligacao_evidencia(versao_id,veiculo_cnpj,ordem,fonte,documento_id,pagina,
                        trecho,documental)
                    values (?,?,?,?,?,?,?,?)
                    """,
                    linhas);
        }
        return new Gravacao(g.competencia(), versao, true);
    }

    // ------------------------------------------------------------------ consultas

    record Versao(int versao, String regra, String conteudoSha256, OffsetDateTime importadoEm) {}

    /**
     * Uma competência com look-through gravado.
     *
     * @param geradoEm   data de geração da CDA do fundo raiz
     * @param coletadoEm quando a CDA do fundo raiz foi baixada do Fundos.NET
     */
    record Competencia(
            YearMonth competencia,
            int versaoVigente,
            long documentoRaiz,
            LocalDate geradoEm,
            OffsetDateTime coletadoEm,
            List<Versao> versoes) {}

    /**
     * De onde vem um número: os documentos (ids no Fundos.NET) e o intervalo das datas em que foram coletados.
     * Quando é um documento só, as duas datas são a mesma.
     */
    record Fonte(String descricao, List<Long> documentos, OffsetDateTime coletadoEmDe, OffsetDateTime coletadoEmAte) {}

    record Parte(BigDecimal valor, BigDecimal percentualDoPl, Fonte fonte) {}

    record PorMotivo(String motivo, String descricao, BigDecimal valor, BigDecimal percentualDoPl, Fonte fonte) {}

    /**
     * @param direta               posições da CDA do raiz que não são cotas de fundos, mais a diferença entre o PL e
     *                             essas posições
     * @param diretaDiferencaSaldoPl a parte da direta que é PL menos a soma das posições (do balanço do próprio fundo)
     * @param foraDoPatrimonio     derivativos na proporção do raiz; não entram na soma
     */
    record Resumo(
            String cnpjRaiz,
            YearMonth competencia,
            Versao versao,
            BigDecimal patrimonioLiquido,
            Fonte fontePatrimonioLiquido,
            Parte direta,
            BigDecimal diretaDiferencaSaldoPl,
            Parte indiretaDetalhada,
            Parte indiretaNaoDetalhada,
            BigDecimal soma,
            boolean somaIgualAoPl,
            List<PorMotivo> naoDetalhadoPorMotivo,
            BigDecimal foraDoPatrimonio) {}

    record ViaFundo(String cnpjFundo, String nomeFundo, BigDecimal valor) {}

    record ExposicaoPorEmissor(
            String emissorDeclaradoCnpj,
            String emissorDeclaradoNome,
            BigDecimal direta,
            BigDecimal indireta,
            BigDecimal total,
            BigDecimal percentualDoPl,
            List<ViaFundo> indiretaPorFundo,
            Fonte fonte) {}

    record Emissores(
            String cnpjRaiz,
            YearMonth competencia,
            Versao versao,
            String aviso,
            String ordenadoPor,
            List<ExposicaoPorEmissor> emissores) {}

    record PassoCaminho(String detentor, String caminhoXml, String investido) {}

    /**
     * @param documentoId          a CDA onde está o nó {@code caminhoXml}
     * @param documentoInvestidoId a CDA do fundo investido, quando os números do detalhe vêm dela
     * @param coletadoEm           coleta do documento {@code documentoId}
     */
    record ParcelaNaoDetalhada(
            int ordem,
            String motivo,
            String motivoDescricao,
            String detalhe,
            BigDecimal valor,
            BigDecimal percentualDoPl,
            String cnpjFundo,
            String nomeFundo,
            int nivel,
            List<PassoCaminho> caminho,
            long documentoId,
            String caminhoXml,
            Long documentoInvestidoId,
            String codigo,
            OffsetDateTime coletadoEm) {}

    record NaoDetalhado(
            String cnpjRaiz, YearMonth competencia, Versao versao, Parte total, List<ParcelaNaoDetalhada> parcelas) {}

    record Evidencia(String fonte, Long documentoId, Integer pagina, String trecho, boolean documental) {}

    record Ligacao(
            String devedorNoRelatorio,
            String veiculoCnpj,
            String veiculoNome,
            String craEmissorDeclaradoCnpj,
            LocalDate craVencimento,
            BigDecimal craSpread,
            YearMonth craUltimaCompetencia,
            String craLigacaoAoDevedor,
            YearMonth primeiraCompetenciaVeiculo,
            BigDecimal valorVeiculoNaCompetencia,
            String situacaoVeiculo,
            Fonte fonteValorVeiculo,
            List<String> lacunas,
            List<Evidencia> evidencias) {}

    record Ligacoes(String cnpjRaiz, YearMonth competencia, Versao versao, List<Ligacao> ligacoes) {}

    /** A linha de lookthrough_versao e os documentos dela, carregados para montar as respostas. */
    private record Gravada(
            long id,
            YearMonth competencia,
            Versao versao,
            long documentoRaiz,
            BigDecimal pl,
            BigDecimal diferenca,
            BigDecimal direto,
            BigDecimal indireto,
            BigDecimal naoDetalhado,
            Map<Long, OffsetDateTime> coletas) {
        Fonte fonte(String descricao, Collection<Long> documentos) {
            var ids = new TreeSet<>(documentos).stream().toList();
            var datas = ids.stream()
                    .map(coletas::get)
                    .filter(Objects::nonNull)
                    .sorted()
                    .toList();
            return new Fonte(
                    descricao,
                    ids,
                    datas.isEmpty() ? null : datas.getFirst(),
                    datas.isEmpty() ? null : datas.getLast());
        }

        BigDecimal pct(BigDecimal valor) {
            return valor.multiply(BigDecimal.valueOf(100)).divide(pl, 2, RoundingMode.HALF_EVEN);
        }
    }

    List<Competencia> competencias() {
        var versoes = new TreeMap<YearMonth, List<Versao>>();
        banco.query(
                """
                select competencia, versao, regra, conteudo_sha256, importado_em from lookthrough_versao
                where cnpj_raiz=? and apto_publicacao order by competencia, versao
                """,
                rs -> {
                    versoes.computeIfAbsent(competencia(rs, "competencia"), k -> new ArrayList<>())
                            .add(versao(rs));
                },
                CNPJ);
        return versoes.entrySet().stream()
                .map(e -> {
                    var vigente = e.getValue().getLast();
                    var g = carregar(e.getKey(), vigente.versao()).orElseThrow();
                    var raiz = banco.queryForMap(
                            "select gerado_em from lookthrough_documento where versao_id=? and documento_id=?",
                            g.id(),
                            g.documentoRaiz());
                    return new Competencia(
                            e.getKey(),
                            vigente.versao(),
                            g.documentoRaiz(),
                            raiz.get("gerado_em") == null ? null : ((Date) raiz.get("gerado_em")).toLocalDate(),
                            g.coletas().get(g.documentoRaiz()),
                            e.getValue());
                })
                .toList();
    }

    Optional<Resumo> resumo(YearMonth competencia, Integer versao) {
        return carregar(competencia, versao).map(g -> {
            var docsIndireta = ids(
                    "select distinct documento_id from lookthrough_exposicao where versao_id=? and tipo='INDIRETA'",
                    g.id());
            var docsNaoDetalhada = ids(
                    """
                    select documento_id from lookthrough_nao_detalhada where versao_id=?
                    union select documento_investido_id from lookthrough_nao_detalhada
                    where versao_id=? and documento_investido_id is not null
                    """,
                    g.id(),
                    g.id());
            var porMotivo = banco.query(
                    """
                    select motivo, min(motivo_descricao) descricao, sum(valor) valor,
                        array_agg(distinct documento_id) documentos,
                        array_remove(array_agg(distinct documento_investido_id), null) investidos
                    from lookthrough_nao_detalhada where versao_id=? group by motivo order by sum(valor) desc, motivo
                    """,
                    (rs, i) -> {
                        var docs = new ArrayList<>(longs(rs, "documentos"));
                        docs.addAll(longs(rs, "investidos"));
                        var valor = rs.getBigDecimal("valor");
                        return new PorMotivo(
                                rs.getString("motivo"),
                                rs.getString("descricao"),
                                valor,
                                g.pct(valor),
                                g.fonte(FONTE_CDA, docs));
                    },
                    g.id());
            var fora = banco.queryForObject(
                    "select coalesce(sum(valor),0) from lookthrough_exposicao where versao_id=? and tipo='FORA_DO_PATRIMONIO'",
                    BigDecimal.class,
                    g.id());
            var soma = g.direto().add(g.indireto()).add(g.naoDetalhado());
            var fonteRaiz = g.fonte(FONTE_CDA + " pelo próprio fundo", List.of(g.documentoRaiz()));
            return new Resumo(
                    CNPJ,
                    g.competencia(),
                    g.versao(),
                    g.pl(),
                    fonteRaiz,
                    new Parte(g.direto(), g.pct(g.direto()), fonteRaiz),
                    g.diferenca(),
                    new Parte(
                            g.indireto(),
                            g.pct(g.indireto()),
                            g.fonte(FONTE_CDA + " pelos fundos investidos abertos", docsIndireta)),
                    new Parte(
                            g.naoDetalhado(),
                            g.pct(g.naoDetalhado()),
                            g.fonte(
                                    FONTE_CDA + " pelo fundo raiz (cotas) e pelos investidos cujo detalhe é citado",
                                    docsNaoDetalhada)),
                    soma,
                    soma.compareTo(g.pl()) == 0,
                    porMotivo,
                    fora);
        });
    }

    /** Ordenação das maiores exposições por emissor declarado. */
    enum Ordem {
        TOTAL("direta + indireta"),
        DIRETA("direta"),
        INDIRETA("indireta");

        final String expressao;

        Ordem(String expressao) {
            this.expressao = expressao;
        }
    }

    Optional<Emissores> emissores(YearMonth competencia, Integer versao, Ordem ordem, int limite) {
        return carregar(competencia, versao).map(g -> {
            var lista = banco.query(
                    """
                    select emissor_declarado_cnpj cnpj, min(emissor_declarado_nome) nome,
                        sum(valor) filter (where tipo='DIRETA') direta_bruta,
                        sum(valor) filter (where tipo='INDIRETA') indireta_bruta,
                        array_agg(distinct documento_id) documentos
                    from lookthrough_exposicao
                    where versao_id=? and tipo in ('DIRETA','INDIRETA') and natureza='ATIVO'
                        and emissor_declarado_cnpj is not null
                    group by emissor_declarado_cnpj
                    """,
                    (rs, i) -> {
                        var direta = Objects.requireNonNullElse(rs.getBigDecimal("direta_bruta"), BigDecimal.ZERO);
                        var indireta = Objects.requireNonNullElse(rs.getBigDecimal("indireta_bruta"), BigDecimal.ZERO);
                        var total = direta.add(indireta);
                        return new ExposicaoPorEmissor(
                                rs.getString("cnpj"),
                                rs.getString("nome"),
                                direta,
                                indireta,
                                total,
                                g.pct(total),
                                List.of(),
                                g.fonte(FONTE_CDA, longs(rs, "documentos")));
                    },
                    g.id());
            Comparator<ExposicaoPorEmissor> chave =
                    switch (ordem) {
                        case TOTAL -> Comparator.comparing(ExposicaoPorEmissor::total);
                        case DIRETA -> Comparator.comparing(ExposicaoPorEmissor::direta);
                        case INDIRETA -> Comparator.comparing(ExposicaoPorEmissor::indireta);
                    };
            var maiores = lista.stream()
                    .sorted(chave.reversed().thenComparing(ExposicaoPorEmissor::emissorDeclaradoCnpj))
                    .limit(limite)
                    .map(e -> new ExposicaoPorEmissor(
                            e.emissorDeclaradoCnpj(),
                            e.emissorDeclaradoNome(),
                            e.direta(),
                            e.indireta(),
                            e.total(),
                            e.percentualDoPl(),
                            viaFundos(g.id(), e.emissorDeclaradoCnpj()),
                            e.fonte()))
                    .toList();
            return new Emissores(CNPJ, g.competencia(), g.versao(), AVISO_EMISSOR, ordem.expressao, maiores);
        });
    }

    private List<ViaFundo> viaFundos(long versaoId, String emissor) {
        return banco.query(
                """
                select cnpj_fundo_declarante, min(nome_fundo_declarante) nome, sum(valor) valor
                from lookthrough_exposicao
                where versao_id=? and tipo='INDIRETA' and natureza='ATIVO' and emissor_declarado_cnpj=?
                group by cnpj_fundo_declarante order by sum(valor) desc, cnpj_fundo_declarante
                """,
                (rs, i) -> new ViaFundo(rs.getString(1), rs.getString(2), rs.getBigDecimal(3)),
                versaoId,
                emissor);
    }

    Optional<NaoDetalhado> naoDetalhado(YearMonth competencia, Integer versao) {
        return carregar(competencia, versao).map(g -> {
            var parcelas = banco.query(
                    """
                    select ordem, motivo, motivo_descricao, detalhe, valor, cnpj_fundo, nome_fundo, nivel,
                        caminho::text caminho, documento_id, caminho_xml, documento_investido_id, codigo
                    from lookthrough_nao_detalhada where versao_id=? order by valor desc, ordem
                    """,
                    (rs, i) -> {
                        var valor = rs.getBigDecimal("valor");
                        var documento = rs.getLong("documento_id");
                        return new ParcelaNaoDetalhada(
                                rs.getInt("ordem"),
                                rs.getString("motivo"),
                                rs.getString("motivo_descricao"),
                                rs.getString("detalhe"),
                                valor,
                                g.pct(valor),
                                rs.getString("cnpj_fundo"),
                                rs.getString("nome_fundo"),
                                rs.getInt("nivel"),
                                caminho(rs.getString("caminho")),
                                documento,
                                rs.getString("caminho_xml"),
                                (Long) rs.getObject("documento_investido_id"),
                                rs.getString("codigo"),
                                g.coletas().get(documento));
                    },
                    g.id());
            var docs = new ArrayList<Long>();
            parcelas.forEach(p -> {
                docs.add(p.documentoId());
                if (p.documentoInvestidoId() != null) docs.add(p.documentoInvestidoId());
            });
            return new NaoDetalhado(
                    CNPJ,
                    g.competencia(),
                    g.versao(),
                    new Parte(g.naoDetalhado(), g.pct(g.naoDetalhado()), g.fonte(FONTE_CDA, docs)),
                    parcelas);
        });
    }

    Optional<Ligacoes> ligacoes(YearMonth competencia, Integer versao) {
        return carregar(competencia, versao).map(g -> {
            var evidencias = new HashMap<String, List<Evidencia>>();
            banco.query(
                    """
                    select veiculo_cnpj, fonte, documento_id, pagina, trecho, documental
                    from lookthrough_ligacao_evidencia where versao_id=? order by veiculo_cnpj, ordem
                    """,
                    rs -> {
                        evidencias
                                .computeIfAbsent(rs.getString(1), k -> new ArrayList<>())
                                .add(new Evidencia(
                                        rs.getString(2),
                                        (Long) rs.getObject(3),
                                        (Integer) rs.getObject(4),
                                        rs.getString(5),
                                        rs.getBoolean(6)));
                    },
                    g.id());
            var fonteRaiz = g.fonte(FONTE_CDA + " pelo próprio fundo", List.of(g.documentoRaiz()));
            var lista = banco.query(
                    """
                    select * from lookthrough_ligacao where versao_id=? order by devedor_no_relatorio
                    """,
                    (rs, i) -> new Ligacao(
                            rs.getString("devedor_no_relatorio"),
                            rs.getString("veiculo_cnpj"),
                            rs.getString("veiculo_nome"),
                            rs.getString("cra_emissor_declarado_cnpj"),
                            rs.getDate("cra_vencimento").toLocalDate(),
                            rs.getBigDecimal("cra_spread"),
                            competencia(rs, "cra_ultima_competencia"),
                            rs.getString("cra_ligacao_ao_devedor"),
                            competencia(rs, "primeira_competencia_veiculo"),
                            rs.getBigDecimal("valor_veiculo"),
                            rs.getString("situacao_veiculo"),
                            fonteRaiz,
                            lista(rs.getString("lacunas")),
                            evidencias.getOrDefault(rs.getString("veiculo_cnpj"), List.of())),
                    g.id());
            return new Ligacoes(CNPJ, g.competencia(), g.versao(), lista);
        });
    }

    /** A versão pedida da competência ou, sem versão, a mais recente. */
    private Optional<Gravada> carregar(YearMonth competencia, Integer versao) {
        var linhas = banco.query(
                """
                select * from lookthrough_versao where cnpj_raiz=? and competencia=? and apto_publicacao
                    and (?::int is null or versao=?)
                order by versao desc limit 1
                """,
                (rs, i) -> new Gravada(
                        rs.getLong("id"),
                        competencia(rs, "competencia"),
                        versao(rs),
                        rs.getLong("documento_raiz"),
                        rs.getBigDecimal("patrimonio_liquido"),
                        rs.getBigDecimal("diferenca_saldo_pl"),
                        rs.getBigDecimal("total_direto"),
                        rs.getBigDecimal("total_indireto_detalhado"),
                        rs.getBigDecimal("total_indireto_nao_detalhado"),
                        new HashMap<>()),
                CNPJ,
                mes(competencia),
                versao,
                versao);
        if (linhas.isEmpty()) return Optional.empty();
        var g = linhas.getFirst();
        banco.query(
                "select documento_id, coletado_em from lookthrough_documento where versao_id=?",
                rs -> {
                    g.coletas().put(rs.getLong(1), rs.getObject(2, OffsetDateTime.class));
                },
                g.id());
        return Optional.of(g);
    }

    private List<Long> ids(String sql, Object... args) {
        return banco.queryForList(sql, Long.class, args);
    }

    private static List<Long> longs(ResultSet rs, String coluna) throws SQLException {
        var array = rs.getArray(coluna);
        if (array == null) return List.of();
        return Arrays.stream((Object[]) array.getArray())
                .map(o -> ((Number) o).longValue())
                .collect(Collectors.toList());
    }

    private static Versao versao(ResultSet rs) throws SQLException {
        return new Versao(
                rs.getInt("versao"),
                rs.getString("regra"),
                rs.getString("conteudo_sha256"),
                rs.getObject("importado_em", OffsetDateTime.class));
    }

    private static YearMonth competencia(ResultSet rs, String coluna) throws SQLException {
        return YearMonth.from(rs.getDate(coluna).toLocalDate());
    }

    private static LocalDate mes(YearMonth competencia) {
        return competencia.atDay(1);
    }

    private String texto(Object valor) {
        try {
            return json.writeValueAsString(valor);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private List<PassoCaminho> caminho(String texto) {
        try {
            return json.readValue(texto, new TypeReference<List<PassoCaminho>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private List<String> lista(String texto) {
        try {
            return json.readValue(texto, new TypeReference<List<String>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
