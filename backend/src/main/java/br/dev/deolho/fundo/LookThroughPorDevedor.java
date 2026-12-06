package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.Fonte;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.Ligacoes;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.LinhaDevedor;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.PosicaoDireta;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.PosicaoIndireta;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoPorDevedor;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.BiFunction;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A exposição por devedor do RURA11 somando direta e indireta ({@link ExposicaoConsolidada}), calculada sobre as
 * versões vigentes do look-through e da conciliação do RURA11 já gravadas, gravada em versões e servida pela API.
 */
@Service
class LookThroughPorDevedor {
    static final String CNPJ = InformeCvm.CNPJ;
    static final String REGRA = "direta: posição da CDA do RURA11 ligada pela conciliação dele a uma linha do "
            + "Relatório Gerencial; indireta: participação × posição do investido ligada pela conciliação do próprio "
            + "investido (CDA × relatório dele, mesmo motor e tolerâncias); posição ligada a várias linhas repartida "
            + "pelo valor impresso; devedor de gestoras diferentes somado só com nome normalizado igual";
    static final String AVISO =
            "Devedor é o que o Relatório Gerencial da gestora informa, ligado à posição da CDA pela "
                    + "conciliação. O que não chega a um devedor aparece separado, com o motivo: nada é atribuído a devedor sem "
                    + "linha de relatório conciliada.";

    private final JdbcTemplate banco;

    LookThroughPorDevedor(JdbcTemplate banco) {
        this.banco = banco;
    }

    // ------------------------------------------------------------------ gravação

    /**
     * @param versao nula quando a competência foi pulada
     * @param pulada por que não houve cálculo (sem look-through, sem conciliação, CDAs diferentes)
     */
    record Gravacao(
            YearMonth competencia,
            Integer versao,
            boolean nova,
            String pulada,
            ExposicaoConsolidada.Resultado resultado) {}

    private record Base(long id, int versao, long documento, long relatorio) {}

    /**
     * Calcula e grava a competência.
     *
     * @param fontes (CNPJ do investido, id da CDA dele) → o que se sabe dos devedores dele
     */
    @Transactional
    public Gravacao gravar(YearMonth competencia, BiFunction<String, Long, Fonte> fontes, Instant agora) {
        banco.query(
                "select pg_advisory_xact_lock(hashtext(?))",
                (ResultSetExtractor<Void>) rs -> null,
                "lookthrough-devedor:" + CNPJ + ":" + competencia);
        var lt = banco.query(
                """
                select id, versao, documento_raiz, patrimonio_liquido, diferenca_saldo_pl, total_indireto_nao_detalhado
                from lookthrough_versao where cnpj_raiz=? and competencia=? and apto_publicacao
                order by versao desc limit 1
                """,
                (rs, i) -> new Object[] {
                    new Base(rs.getLong(1), rs.getInt(2), rs.getLong(3), 0),
                    rs.getBigDecimal(4),
                    rs.getBigDecimal(5),
                    rs.getBigDecimal(6)
                },
                CNPJ,
                competencia.atDay(1));
        if (lt.isEmpty()) return pulada(competencia, "sem look-through apto à publicação");
        var look = (Base) lt.getFirst()[0];
        var conc = banco.query(
                """
                select id, versao, documento_cda, documento_relatorio from conciliacao_versao
                where cnpj_fundo=? and competencia=? and apto_publicacao order by versao desc limit 1
                """,
                (rs, i) -> new Base(rs.getLong(1), rs.getInt(2), rs.getLong(3), rs.getLong(4)),
                CNPJ,
                competencia.atDay(1));
        if (conc.isEmpty())
            return pulada(competencia, "sem conciliação do RURA11 gravada (rode a importação da conciliação antes)");
        var c = conc.getFirst();
        if (c.documento() != look.documento())
            return pulada(
                    competencia,
                    "a conciliação vigente é da CDA " + c.documento() + " e o look-through, da " + look.documento());

        var diretas = banco.query(
                """
                select caminho_xml, emissor_declarado_cnpj, emissor_declarado_nome, valor from lookthrough_exposicao
                where versao_id=? and tipo='DIRETA' order by ordem
                """,
                (rs, i) -> new PosicaoDireta(rs.getString(1), rs.getString(2), rs.getString(3), rs.getBigDecimal(4)),
                look.id());
        var indiretas = banco.query(
                """
                select cnpj_fundo_declarante, nome_fundo_declarante, nivel, documento_id, caminho_xml,
                    caminho->0->>'caminhoXml' cota, fator, emissor_declarado_cnpj, emissor_declarado_nome, valor
                from lookthrough_exposicao where versao_id=? and tipo='INDIRETA' order by ordem
                """,
                (rs, i) -> new PosicaoIndireta(
                        rs.getString(1),
                        rs.getString(2),
                        rs.getInt(3),
                        rs.getLong(4),
                        rs.getString(5),
                        rs.getString(6),
                        rs.getBigDecimal(7),
                        rs.getString(8),
                        rs.getString(9),
                        rs.getBigDecimal(10)),
                look.id());
        var pares = new LinkedHashMap<String, List<LinhaDevedor>>();
        banco.query(
                """
                select p.caminho_xml, l.ordem, l.devedor, l.valor_milhoes, l.pagina
                from conciliacao_posicao p join conciliacao_linha l on l.versao_id=p.versao_id and l.par=p.par
                where p.versao_id=? and p.situacao='PAR' and l.devedor is not null order by p.ordem, l.ordem
                """,
                rs -> {
                    pares.computeIfAbsent(rs.getString(1), k -> new ArrayList<>())
                            .add(new LinhaDevedor(rs.getInt(2), rs.getString(3), rs.getBigDecimal(4), rs.getInt(5)));
                },
                c.id());
        var sobras = new HashMap<String, String>();
        banco.query(
                """
                select caminho_xml, motivo_sobra || ': ' || detalhe_sobra from conciliacao_posicao
                where versao_id=? and situacao='SOBRA'
                """,
                rs -> {
                    sobras.put(rs.getString(1), rs.getString(2));
                },
                c.id());
        var perfil = banco.query(
                "select perfil from relatorio_gerencial where documento_id=?",
                (rs, i) -> rs.getString(1),
                c.relatorio());
        var raiz = new Ligacoes(
                CNPJ,
                c.documento(),
                c.relatorio(),
                perfil.isEmpty() ? "não registrado" : perfil.getFirst(),
                pares,
                sobras);
        var investidos = new HashMap<Long, Fonte>();
        for (var i : indiretas) investidos.computeIfAbsent(i.documentoCda(), doc -> fontes.apply(i.cnpjFundo(), doc));
        var linha = lt.getFirst();
        var resultado = ExposicaoConsolidada.calcular(new ExposicaoConsolidada.Entrada(
                CNPJ,
                competencia,
                (BigDecimal) linha[1],
                look.documento(),
                diretas,
                (BigDecimal) linha[2],
                indiretas,
                (BigDecimal) linha[3],
                raiz,
                investidos));
        if (resultado.total().compareTo(resultado.patrimonioLiquido()) != 0)
            throw new IllegalStateException("exposição por devedor de " + competencia + " soma " + resultado.total()
                    + " e o PL é " + resultado.patrimonioLiquido());

        var sha = sha256(REGRA + "|" + look.id() + "|" + c.id() + "|" + resultado);
        var ultima = banco.query(
                """
                select versao, case when apto_publicacao then conteudo_sha256 else '' end from lookthrough_devedor_versao
                where cnpj_raiz=? and competencia=? order by versao desc limit 1
                """,
                (rs, i) -> Map.entry(rs.getInt(1), rs.getString(2)),
                CNPJ,
                competencia.atDay(1));
        if (!ultima.isEmpty() && ultima.getFirst().getValue().equals(sha))
            return new Gravacao(competencia, ultima.getFirst().getKey(), false, null, resultado);
        int versao = ultima.isEmpty() ? 1 : ultima.getFirst().getKey() + 1;
        long id = banco.queryForObject(
                """
                insert into lookthrough_devedor_versao(cnpj_raiz,competencia,versao,regra,lookthrough_versao_id,
                    conciliacao_versao_id,documento_raiz,documento_relatorio_raiz,patrimonio_liquido,
                    direta_por_devedor,indireta_por_devedor,direta_sem_devedor,indireta_ate_emissor,nao_detalhada,
                    conteudo_sha256,importado_em,apto_publicacao)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,true) returning id
                """,
                Long.class,
                CNPJ,
                competencia.atDay(1),
                versao,
                REGRA,
                look.id(),
                c.id(),
                look.documento(),
                c.relatorio(),
                resultado.patrimonioLiquido(),
                resultado.diretaPorDevedor(),
                resultado.indiretaPorDevedor(),
                resultado.diretaSemDevedor(),
                resultado.indiretaAteEmissor(),
                resultado.totalNaoDetalhado(),
                sha,
                OffsetDateTime.ofInstant(agora, ZoneOffset.UTC));
        banco.batchUpdate(
                """
                insert into lookthrough_devedor_investido(versao_id,documento_cda,cnpj_fundo,nome_fundo,conciliado,
                    motivo,motivo_descricao,detalhe,documento_relatorio,perfil)
                values (?,?,?,?,?,?,?,?,?,?)
                """,
                resultado.investidos().stream()
                        .map(i -> new Object[] {
                            id,
                            i.documentoCda(),
                            i.cnpjFundo(),
                            i.nomeFundo(),
                            i.conciliado(),
                            i.motivo() == null ? null : i.motivo().name(),
                            i.motivo() == null ? null : i.motivo().descricao,
                            i.detalhe(),
                            i.documentoRelatorio(),
                            i.perfil()
                        })
                        .toList());
        var parcelas = new ArrayList<Object[]>();
        for (var d : resultado.devedores())
            for (var p : d.parcelas())
                parcelas.add(new Object[] {
                    id,
                    parcelas.size() + 1,
                    p.tipo().name(),
                    d.chave(),
                    p.devedorImpresso(),
                    p.cnpjFundo(),
                    p.nomeFundo(),
                    p.nivel(),
                    p.documentoCda(),
                    p.caminhoXml(),
                    p.cotaNaRaiz(),
                    p.fator(),
                    p.documentoRelatorio(),
                    p.perfil(),
                    p.linhaRelatorio(),
                    p.pagina(),
                    p.valor()
                });
        banco.batchUpdate(
                """
                insert into lookthrough_devedor_parcela(versao_id,ordem,tipo,devedor_chave,devedor_impresso,cnpj_fundo,
                    nome_fundo,nivel,documento_cda,caminho_xml,cota_na_raiz,fator,documento_relatorio,perfil,
                    linha_relatorio,pagina,valor)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                parcelas);
        var sem = new ArrayList<Object[]>();
        for (var s : resultado.semDevedor())
            sem.add(new Object[] {
                id,
                sem.size() + 1,
                s.categoria().name(),
                s.motivo().name(),
                s.motivo().descricao,
                s.detalhe(),
                s.cnpjFundo(),
                s.nomeFundo(),
                s.nivel(),
                s.documentoCda(),
                s.caminhoXml(),
                s.documentoRelatorio(),
                s.emissorCnpj(),
                s.emissorNome(),
                s.valor()
            });
        banco.batchUpdate(
                """
                insert into lookthrough_devedor_sem_devedor(versao_id,ordem,categoria,motivo,motivo_descricao,detalhe,
                    cnpj_fundo,nome_fundo,nivel,documento_cda,caminho_xml,documento_relatorio,emissor_declarado_cnpj,
                    emissor_declarado_nome,valor)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                sem);
        var ambiguos = new ArrayList<Object[]>();
        for (var a : resultado.ambiguos())
            ambiguos.add(new Object[] {
                id,
                ambiguos.size() + 1,
                a.chaveA(),
                a.nomeA(),
                a.cnpjFonteA(),
                a.chaveB(),
                a.nomeB(),
                a.cnpjFonteB(),
                a.motivo()
            });
        banco.batchUpdate(
                """
                insert into lookthrough_devedor_ambiguo(versao_id,ordem,chave_a,nome_a,cnpj_fonte_a,chave_b,nome_b,
                    cnpj_fonte_b,motivo)
                values (?,?,?,?,?,?,?,?,?)
                """,
                ambiguos);
        return new Gravacao(competencia, versao, true, null, resultado);
    }

    private static Gravacao pulada(YearMonth competencia, String motivo) {
        return new Gravacao(competencia, null, false, motivo, null);
    }

    // ------------------------------------------------------------------ consulta

    record Versao(
            int versao,
            String regra,
            String conteudoSha256,
            OffsetDateTime importadoEm,
            int versaoLookThrough,
            int versaoConciliacao) {}

    record Parte(BigDecimal valor, BigDecimal percentualDoPl) {}

    /**
     * @param coletadoEm coleta da CDA de onde saiu a posição
     */
    record ParcelaDireta(
            String devedorImpresso,
            BigDecimal valor,
            long documentoCda,
            String caminhoXml,
            long documentoRelatorio,
            int pagina,
            int linhaRelatorio,
            OffsetDateTime coletadoEm) {}

    /**
     * @param documentoCda       a CDA do fundo investido
     * @param cotaNaRaiz         o nó da cota na CDA do RURA11
     * @param documentoRelatorio o Relatório Gerencial do fundo investido
     */
    record ParcelaIndireta(
            String devedorImpresso,
            BigDecimal valor,
            int nivel,
            long documentoCda,
            String caminhoXml,
            String cotaNaRaiz,
            BigDecimal fator,
            long documentoRelatorio,
            String perfil,
            int pagina,
            int linhaRelatorio,
            OffsetDateTime coletadoEm) {}

    record ViaFundo(String cnpjFundo, String nomeFundo, BigDecimal valor, List<ParcelaIndireta> parcelas) {}

    record Devedor(
            int posicao,
            String chave,
            String nome,
            List<String> grafias,
            BigDecimal direta,
            BigDecimal indireta,
            BigDecimal total,
            BigDecimal percentualDoPl,
            List<ParcelaDireta> diretaDetalhe,
            List<ViaFundo> indiretaPorFundo) {}

    /**
     * O que não chega a devedor, agregado por categoria, motivo e fundo (as posições estão em {@code posicoes}).
     *
     * @param detalhes os textos de detalhe distintos, em ordem
     */
    record SemDevedor(
            String categoria,
            String motivo,
            String motivoDescricao,
            String cnpjFundo,
            String nomeFundo,
            BigDecimal valor,
            BigDecimal percentualDoPl,
            int posicoes,
            List<Long> documentosCda,
            Long documentoRelatorio,
            List<String> detalhes) {}

    record NaoDetalhadoPorMotivo(String motivo, String descricao, BigDecimal valor, BigDecimal percentualDoPl) {}

    record Investido(
            String cnpjFundo,
            String nomeFundo,
            long documentoCda,
            boolean conciliado,
            String motivo,
            String motivoDescricao,
            String detalhe,
            Long documentoRelatorio,
            String perfil) {}

    record Ambiguo(
            String chaveA,
            String nomeA,
            String cnpjFonteA,
            String chaveB,
            String nomeB,
            String cnpjFonteB,
            String motivo) {}

    record Resposta(
            String cnpjRaiz,
            YearMonth competencia,
            Versao versao,
            String aviso,
            BigDecimal patrimonioLiquido,
            long documentoCdaRaiz,
            long documentoRelatorioRaiz,
            OffsetDateTime coletadoEmCdaRaiz,
            Parte diretaPorDevedor,
            Parte indiretaPorDevedor,
            Parte diretaSemDevedor,
            Parte indiretaAteEmissor,
            Parte naoDetalhada,
            BigDecimal soma,
            boolean somaIgualAoPl,
            int numeroDeDevedores,
            List<Devedor> devedores,
            List<SemDevedor> semDevedor,
            List<NaoDetalhadoPorMotivo> naoDetalhadoPorMotivo,
            List<Investido> investidos,
            List<Ambiguo> ambiguos) {}

    @Transactional(readOnly = true)
    public Optional<Resposta> consultar(YearMonth competencia, Integer versao, Integer limite) {
        var linhas = banco.query(
                """
                select d.*, l.versao versao_lt, c.versao versao_conc from lookthrough_devedor_versao d
                join lookthrough_versao l on l.id=d.lookthrough_versao_id
                join conciliacao_versao c on c.id=d.conciliacao_versao_id
                where d.cnpj_raiz=? and d.competencia=? and d.apto_publicacao and l.apto_publicacao and c.apto_publicacao
                    and (?::int is null or d.versao=?)
                order by d.versao desc limit 1
                """,
                (rs, i) -> rs.getLong("id"),
                CNPJ,
                competencia.atDay(1),
                versao,
                versao);
        if (linhas.isEmpty()) return Optional.empty();
        long id = linhas.getFirst();
        var v = banco.queryForMap(
                """
                select d.*, l.versao versao_lt, c.versao versao_conc from lookthrough_devedor_versao d
                join lookthrough_versao l on l.id=d.lookthrough_versao_id
                join conciliacao_versao c on c.id=d.conciliacao_versao_id where d.id=?
                """,
                id);
        var pl = (BigDecimal) v.get("patrimonio_liquido");
        long lookId = ((Number) v.get("lookthrough_versao_id")).longValue();
        var coletas = new HashMap<Long, OffsetDateTime>();
        banco.query(
                "select documento_id, coletado_em from lookthrough_documento where versao_id=?",
                rs -> {
                    coletas.put(rs.getLong(1), rs.getObject(2, OffsetDateTime.class));
                },
                lookId);

        var porChave = new LinkedHashMap<String, List<ResultSetRow>>();
        banco.query(
                "select * from lookthrough_devedor_parcela where versao_id=? order by ordem",
                rs -> {
                    porChave.computeIfAbsent(rs.getString("devedor_chave"), k -> new ArrayList<>())
                            .add(ResultSetRow.de(rs));
                },
                id);
        var devedores = new ArrayList<Devedor>();
        porChave.forEach((chave, ps) -> devedores.add(devedor(chave, ps, pl, coletas)));
        devedores.sort(Comparator.comparing(Devedor::total).reversed().thenComparing(Devedor::chave));
        var numerados = new ArrayList<Devedor>();
        for (var d : devedores.subList(0, limite == null ? devedores.size() : Math.min(limite, devedores.size())))
            numerados.add(new Devedor(
                    numerados.size() + 1,
                    d.chave(),
                    d.nome(),
                    d.grafias(),
                    d.direta(),
                    d.indireta(),
                    d.total(),
                    d.percentualDoPl(),
                    d.diretaDetalhe(),
                    d.indiretaPorFundo()));

        var semDevedor = banco.query(
                """
                select categoria, motivo, min(motivo_descricao) descricao, cnpj_fundo, min(nome_fundo) nome,
                    sum(valor) valor, count(*) posicoes, array_agg(distinct documento_cda) cdas,
                    min(documento_relatorio) relatorio, array_agg(distinct detalhe) detalhes
                from lookthrough_devedor_sem_devedor where versao_id=?
                group by categoria, motivo, cnpj_fundo order by categoria, sum(valor) desc, motivo, cnpj_fundo
                """,
                (rs, i) -> new SemDevedor(
                        rs.getString("categoria"),
                        rs.getString("motivo"),
                        rs.getString("descricao"),
                        rs.getString("cnpj_fundo"),
                        rs.getString("nome"),
                        rs.getBigDecimal("valor"),
                        pct(rs.getBigDecimal("valor"), pl),
                        rs.getInt("posicoes"),
                        longs(rs, "cdas"),
                        (Long) rs.getObject("relatorio"),
                        textos(rs, "detalhes")),
                id);
        var naoDetalhado = banco.query(
                """
                select motivo, min(motivo_descricao), sum(valor) from lookthrough_nao_detalhada where versao_id=?
                group by motivo order by sum(valor) desc, motivo
                """,
                (rs, i) -> new NaoDetalhadoPorMotivo(
                        rs.getString(1), rs.getString(2), rs.getBigDecimal(3), pct(rs.getBigDecimal(3), pl)),
                lookId);
        var investidos = banco.query(
                """
                select * from lookthrough_devedor_investido where versao_id=? order by conciliado desc, cnpj_fundo,
                    documento_cda
                """,
                (rs, i) -> new Investido(
                        rs.getString("cnpj_fundo"),
                        rs.getString("nome_fundo"),
                        rs.getLong("documento_cda"),
                        rs.getBoolean("conciliado"),
                        rs.getString("motivo"),
                        rs.getString("motivo_descricao"),
                        rs.getString("detalhe"),
                        (Long) rs.getObject("documento_relatorio"),
                        rs.getString("perfil")),
                id);
        var ambiguos = banco.query(
                "select * from lookthrough_devedor_ambiguo where versao_id=? order by ordem",
                (rs, i) -> new Ambiguo(
                        rs.getString("chave_a"),
                        rs.getString("nome_a"),
                        rs.getString("cnpj_fonte_a"),
                        rs.getString("chave_b"),
                        rs.getString("nome_b"),
                        rs.getString("cnpj_fonte_b"),
                        rs.getString("motivo")),
                id);
        var dpd = (BigDecimal) v.get("direta_por_devedor");
        var ipd = (BigDecimal) v.get("indireta_por_devedor");
        var dsd = (BigDecimal) v.get("direta_sem_devedor");
        var iae = (BigDecimal) v.get("indireta_ate_emissor");
        var nd = (BigDecimal) v.get("nao_detalhada");
        var soma = dpd.add(ipd).add(dsd).add(iae).add(nd);
        long documentoRaiz = ((Number) v.get("documento_raiz")).longValue();
        return Optional.of(new Resposta(
                CNPJ,
                competencia,
                new Versao(
                        ((Number) v.get("versao")).intValue(),
                        (String) v.get("regra"),
                        (String) v.get("conteudo_sha256"),
                        ((java.sql.Timestamp) v.get("importado_em")).toInstant().atOffset(ZoneOffset.UTC),
                        ((Number) v.get("versao_lt")).intValue(),
                        ((Number) v.get("versao_conc")).intValue()),
                AVISO,
                pl,
                documentoRaiz,
                ((Number) v.get("documento_relatorio_raiz")).longValue(),
                coletas.get(documentoRaiz),
                new Parte(dpd, pct(dpd, pl)),
                new Parte(ipd, pct(ipd, pl)),
                new Parte(dsd, pct(dsd, pl)),
                new Parte(iae, pct(iae, pl)),
                new Parte(nd, pct(nd, pl)),
                soma,
                soma.compareTo(pl) == 0,
                devedores.size(),
                numerados,
                semDevedor,
                naoDetalhado,
                investidos,
                ambiguos));
    }

    /** Uma linha de lookthrough_devedor_parcela já lida. */
    private record ResultSetRow(
            String tipo,
            String impresso,
            String cnpjFundo,
            String nomeFundo,
            int nivel,
            long documentoCda,
            String caminhoXml,
            String cotaNaRaiz,
            BigDecimal fator,
            long documentoRelatorio,
            String perfil,
            int linha,
            int pagina,
            BigDecimal valor) {
        static ResultSetRow de(ResultSet rs) throws SQLException {
            return new ResultSetRow(
                    rs.getString("tipo"),
                    rs.getString("devedor_impresso"),
                    rs.getString("cnpj_fundo"),
                    rs.getString("nome_fundo"),
                    rs.getInt("nivel"),
                    rs.getLong("documento_cda"),
                    rs.getString("caminho_xml"),
                    rs.getString("cota_na_raiz"),
                    rs.getBigDecimal("fator"),
                    rs.getLong("documento_relatorio"),
                    rs.getString("perfil"),
                    rs.getInt("linha_relatorio"),
                    rs.getInt("pagina"),
                    rs.getBigDecimal("valor"));
        }
    }

    private static Devedor devedor(
            String chave, List<ResultSetRow> ps, BigDecimal pl, Map<Long, OffsetDateTime> coletas) {
        var diretas = new ArrayList<ParcelaDireta>();
        var porFundo = new LinkedHashMap<String, List<ParcelaIndireta>>();
        var nomes = new HashMap<String, String>();
        var direta = BigDecimal.ZERO;
        var indireta = BigDecimal.ZERO;
        for (var p : ps) {
            if (p.tipo().equals("DIRETA")) {
                direta = direta.add(p.valor());
                diretas.add(new ParcelaDireta(
                        p.impresso(),
                        p.valor(),
                        p.documentoCda(),
                        p.caminhoXml(),
                        p.documentoRelatorio(),
                        p.pagina(),
                        p.linha(),
                        coletas.get(p.documentoCda())));
            } else {
                indireta = indireta.add(p.valor());
                nomes.putIfAbsent(p.cnpjFundo(), p.nomeFundo());
                porFundo.computeIfAbsent(p.cnpjFundo(), k -> new ArrayList<>())
                        .add(new ParcelaIndireta(
                                p.impresso(),
                                p.valor(),
                                p.nivel(),
                                p.documentoCda(),
                                p.caminhoXml(),
                                p.cotaNaRaiz(),
                                p.fator(),
                                p.documentoRelatorio(),
                                p.perfil(),
                                p.pagina(),
                                p.linha(),
                                coletas.get(p.documentoCda())));
            }
        }
        var vias = new ArrayList<ViaFundo>();
        porFundo.forEach((cnpj, lista) -> vias.add(new ViaFundo(
                cnpj,
                nomes.get(cnpj),
                lista.stream().map(ParcelaIndireta::valor).reduce(BigDecimal.ZERO, BigDecimal::add),
                lista)));
        vias.sort(Comparator.comparing(ViaFundo::valor).reversed().thenComparing(ViaFundo::cnpjFundo));
        var grafias =
                ps.stream().map(ResultSetRow::impresso).distinct().sorted().toList();
        var nome = ps.stream()
                .filter(p -> p.tipo().equals("DIRETA"))
                .map(ResultSetRow::impresso)
                .findFirst()
                .orElse(grafias.getFirst());
        var total = direta.add(indireta);
        // a chave gravada é a do cálculo; conferir aqui pega uma linha gravada à mão com outra grafia
        if (!ExposicaoPorDevedor.chave(nome).equals(chave))
            throw new IllegalStateException("parcela de " + nome + " gravada com a chave " + chave);
        return new Devedor(0, chave, nome, grafias, direta, indireta, total, pct(total, pl), diretas, vias);
    }

    private static BigDecimal pct(BigDecimal valor, BigDecimal pl) {
        return valor.multiply(BigDecimal.valueOf(100)).divide(pl, 2, RoundingMode.HALF_EVEN);
    }

    private static List<Long> longs(ResultSet rs, String coluna) throws SQLException {
        var array = rs.getArray(coluna);
        if (array == null) return List.of();
        return Arrays.stream((Object[]) array.getArray())
                .map(o -> ((Number) o).longValue())
                .sorted()
                .toList();
    }

    private static List<String> textos(ResultSet rs, String coluna) throws SQLException {
        var array = rs.getArray(coluna);
        if (array == null) return List.of();
        return Arrays.stream((Object[]) array.getArray())
                .map(String.class::cast)
                .sorted()
                .toList();
    }

    private static String sha256(String texto) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
