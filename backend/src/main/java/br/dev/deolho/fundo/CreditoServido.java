package br.dev.deolho.fundo;

import br.dev.deolho.fundo.ConciliacaoServida.EmissorNaCda;
import br.dev.deolho.fundo.ConciliacaoServida.LinhaServida;
import br.dev.deolho.fundo.ConciliacaoServida.PosicaoServida;
import br.dev.deolho.fundo.DocumentosDeOrigem.Fonte;
import br.dev.deolho.fundo.DocumentosDeOrigem.Trecho;
import br.dev.deolho.fundo.carteira.demonstracao.LigacaoDfCda;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoPorDevedor;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * A ficha de um título de crédito por código, com o vínculo de cada fonte dito em cada linha:
 *
 * <ul>
 *   <li><b>Demonstração Financeira</b>: imprime o código. O que vem dela é <b>confirmado</b> pelo código.</li>
 *   <li><b>CDA</b>: não imprime o código. A posição é ligada pela regra de {@link LigacaoDfCda} e é <b>provável</b>;
 *       só entram posições de conciliações liberadas para publicação (V12, {@code docs/sigilo-conciliacao.md}).</li>
 *   <li><b>Relatório Gerencial</b>: não imprime o código. A linha é a que o motor de conciliação ligou à posição
 *       provável, e a série do devedor segue pelo nome dessa linha. Também <b>provável</b>.</li>
 * </ul>
 *
 * <p>Nada é somado nem trocado entre fontes. Campo que a fonte não traz fica nulo ("não informado"). A provisão é a do
 * item da nota que cita o código, com o montante agregado e todos os códigos citados; não há valor por código quando a
 * nota não o imprime.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class CreditoServido {
    static final String AVISO = "Demonstração Financeira (DF): confirmado pelo código impresso. CDA e Relatório "
            + "Gerencial não imprimem o código: a posição da CDA é provável (mesmo vencimento e mesmo valor ao R$ mil da "
            + "DF na data-base; nos outros meses, mesmo vencimento e mesmo emissor), e a linha do relatório é a que a "
            + "conciliação ligou a essa posição. Valores da DF em R$ mil, como impressos; nulo é \"não informado\".";
    static final String AVISO_PROVISAO = "Montante agregado do item, como impresso. Quando a nota não individualiza, "
            + "o valor deste título não é informado: não é zero e não é uma fração do total.";

    private final JdbcTemplate banco;
    private final DocumentosDeOrigem documentos;
    private final ConciliacaoServida conciliacoes;
    private final DevedoresServidos devedores;
    private final ObjectMapper json = new ObjectMapper();

    CreditoServido(
            JdbcTemplate banco,
            DocumentosDeOrigem documentos,
            ConciliacaoServida conciliacoes,
            DevedoresServidos devedores) {
        this.banco = banco;
        this.documentos = documentos;
        this.conciliacoes = conciliacoes;
        this.devedores = devedores;
    }

    // ------------------------------------------------------------------ respostas

    /** Página de um documento, quando o retângulo não foi guardado (notas de texto corrido). */
    record Pagina(long documentoId, String url, int pagina) {}

    /** Uma DF importada: o documento e a data-base. */
    record Demonstracao(LocalDate dataBase, LocalDate exercicioAnterior, Fonte documento) {}

    /**
     * Um título na lista: os dados da DF mais recente em que o código aparece.
     *
     * @param valorMil valor na data-base dessa DF, em R$ mil; nulo se a DF imprime traço
     */
    record TituloResumo(
            String codigo,
            String tipo,
            String emissor,
            String devedor,
            LocalDate vencimento,
            LocalDate dataBase,
            BigDecimal valorMil,
            String valorImpresso,
            boolean citadoEmProvisao,
            long documentoId) {}

    record Lista(String aviso, List<Demonstracao> demonstracoes, List<TituloResumo> titulos) {}

    /** @param valor em reais (valorMil × 1000), para comparar com a CDA; nulo se a DF imprime traço */
    record ValorServido(LocalDate exercicio, BigDecimal valorMil, BigDecimal valor, String impresso) {}

    /**
     * A nota do título pelo número. Só existe quando a DF tem nota com esse número; sem ela, {@link NaDf#nota()} é
     * nulo (o estado NOTA_NAO_LOCALIZADA da importação).
     *
     * @param garantia DESCRITA, SEM_DETALHE, SEM_GARANTIA_DECLARADA ou NAO_RECONHECIDA
     */
    record NotaServida(
            Integer numero,
            Pagina origem,
            String texto,
            String garantia,
            List<String> garantias,
            LocalDate emitidoEm,
            String taxaAquisicao) {}

    /** O título como uma DF o registra. */
    record NaDf(
            LocalDate dataBase,
            Fonte documento,
            String vinculo,
            String tipo,
            String secao,
            int numero,
            String emissor,
            String devedor,
            LocalDate vencimento,
            String vencimentoImpresso,
            List<ValorServido> valores,
            Trecho origem,
            NotaServida nota) {}

    /** O subitem da nota de provisão que começa pelo código; percentual só quando impresso. */
    record SubitemServido(
            String rotulo, String texto, BigDecimal percentual, String percentualImpresso, Pagina origem) {}

    /**
     * Um item da nota de provisões que cita o código.
     *
     * @param totalMil       montante agregado do item, como impresso (positivo)
     * @param codigosCitados todos os códigos que o item cita, na ordem
     * @param subitem        o subitem do código, se houver
     */
    record ProvisaoServida(
            LocalDate dataBase,
            long documentoId,
            int nota,
            String item,
            Pagina origem,
            BigDecimal totalMil,
            String texto,
            List<String> codigosCitados,
            BigDecimal percentualDoItem,
            String percentualDoItemImpresso,
            SubitemServido subitem,
            String aviso) {}

    /** O par do motor de conciliação em que a posição provável está, com as linhas do relatório. */
    /**
     * @param concordanciaHistorico o que o histórico da conciliação diz da continuidade do par (V17)
     * @param motivoHistorico por que o histórico não confirmou, quando os atributos do título mudaram; nulo nos outros
     */
    record ParDoMotor(
            int ordem,
            int etapa,
            String etapaDescricao,
            String confianca,
            String concordanciaHistorico,
            String motivoHistorico,
            List<LinhaServida> linhas) {}

    /**
     * A posição da CDA de uma competência ligada ao código.
     *
     * @param estado PROVAVEL, AMBIGUO, SEM_POSICAO, FORA_DA_CARTEIRA_NA_DF ou SEM_ANCORA
     */
    record NaCda(
            YearMonth competencia,
            String vinculo,
            String estado,
            String regra,
            int candidatos,
            int versaoConciliacao,
            Fonte cda,
            PosicaoServida posicao,
            EmissorNaCda emissorDeclarado,
            ParDoMotor par) {}

    /** A série do devedor no Relatório Gerencial, pelo nome da linha que o motor ligou à posição provável. */
    record NoRelatorio(String vinculo, String chave, String nome, List<DevedoresServidos.PontoServido> pontos) {}

    record Ficha(
            String codigo,
            String tipo,
            String aviso,
            List<NaDf> demonstracoes,
            List<ProvisaoServida> provisoes,
            List<NaCda> cda,
            List<NoRelatorio> relatorio) {}

    // ------------------------------------------------------------------ consultas

    record Linha(
            long documentoId,
            LocalDate dataBase,
            LocalDate exercicioAnterior,
            String tipo,
            int numero,
            String secao,
            String codigo,
            String emissor,
            String devedor,
            LocalDate vencimento,
            String vencimentoImpresso,
            int pagina,
            float x0,
            float y0,
            float x1,
            float y1,
            String garantiaEstado,
            String garantias,
            Integer notaPagina,
            String notaTexto,
            LocalDate emitidoEm,
            String taxaAquisicao) {}

    /** A DF vigente de cada data-base: entre as do mesmo dia, a de maior versão e entrega mais recente. */
    private static final String VIGENTES =
            """
            select distinct on (d.data_base) d.documento_id
            from demonstracao_financeira d join documento_fundosnet f on f.id = d.documento_id
            where d.cnpj_fundo = ? and f.status = 'AC'
            order by d.data_base, f.versao desc, f.data_entrega desc, d.documento_id desc
            """;

    public Lista lista(String cnpj) {
        var linhas = linhas(cnpj, null);
        var citados = new HashSet<String>();
        banco.query(
                "select codigos::text from df_provisao where documento_id in (" + VIGENTES + ")",
                rs -> {
                    citados.addAll(textos(rs.getString(1)));
                },
                cnpj);
        var ultima = new LinkedHashMap<String, Linha>();
        linhas.stream().sorted(Comparator.comparing(Linha::dataBase)).forEach(l -> ultima.put(l.codigo(), l));
        var valores = valores(linhas);
        var titulos = ultima.values().stream()
                .map(
                        l -> {
                            var v = valores
                                    .getOrDefault(l.documentoId() + "#" + l.tipo() + "#" + l.numero(), List.of())
                                    .stream()
                                    .filter(x -> x.exercicio().equals(l.dataBase()))
                                    .findFirst();
                            return new TituloResumo(
                                    l.codigo(),
                                    l.tipo(),
                                    l.emissor(),
                                    l.devedor(),
                                    l.vencimento(),
                                    l.dataBase(),
                                    v.map(ValorServido::valorMil).orElse(null),
                                    v.map(ValorServido::impresso).orElse(null),
                                    citados.contains(l.codigo()),
                                    l.documentoId());
                        })
                .sorted(Comparator.comparing(TituloResumo::tipo).thenComparing(TituloResumo::codigo))
                .toList();
        return new Lista(AVISO, demonstracoes(cnpj), titulos);
    }

    public Optional<Ficha> ficha(String cnpj, String codigo) {
        var linhas = linhas(cnpj, codigo);
        if (linhas.isEmpty()) return Optional.empty();
        var fontes = documentos.fontes(
                linhas.stream().map(Linha::documentoId).distinct().toList());
        var valores = valores(linhas);
        var naDf = linhas.stream()
                .sorted(Comparator.comparing(Linha::dataBase).reversed())
                .map(l -> naDf(l, fontes.get(l.documentoId()), valores))
                .toList();
        var maisRecente = naDf.getFirst();
        var provisoes = provisoes(cnpj, codigo);
        var cda = cda(cnpj, maisRecente.vencimento(), naDf);
        return Optional.of(new Ficha(codigo, maisRecente.tipo(), AVISO, naDf, provisoes, cda, relatorio(cnpj, cda)));
    }

    private List<Demonstracao> demonstracoes(String cnpj) {
        var lidas = banco.query(
                "select documento_id, data_base, exercicio_anterior from demonstracao_financeira where documento_id in ("
                        + VIGENTES + ") order by data_base desc",
                (rs, i) ->
                        new Object[] {rs.getLong(1), rs.getObject(2, LocalDate.class), rs.getObject(3, LocalDate.class)
                        },
                cnpj);
        var fontes = documentos.fontes(lidas.stream().map(o -> (Long) o[0]).toList());
        return lidas.stream()
                .map(o -> new Demonstracao((LocalDate) o[1], (LocalDate) o[2], fontes.get((Long) o[0])))
                .toList();
    }

    private List<Linha> linhas(String cnpj, String codigo) {
        return banco.query(
                """
                select t.*, d.data_base, d.exercicio_anterior from df_titulo t
                join demonstracao_financeira d on d.documento_id = t.documento_id
                where t.documento_id in (%s) and (cast(? as text) is null or t.codigo = ?)
                order by d.data_base, t.tipo, t.numero
                """
                        .formatted(VIGENTES),
                (rs, i) -> new Linha(
                        rs.getLong("documento_id"),
                        rs.getObject("data_base", LocalDate.class),
                        rs.getObject("exercicio_anterior", LocalDate.class),
                        rs.getString("tipo"),
                        rs.getInt("numero"),
                        rs.getString("secao"),
                        rs.getString("codigo"),
                        rs.getString("emissor"),
                        rs.getString("devedor"),
                        rs.getObject("vencimento", LocalDate.class),
                        rs.getString("vencimento_impresso"),
                        rs.getInt("pagina"),
                        rs.getFloat("x0"),
                        rs.getFloat("y0"),
                        rs.getFloat("x1"),
                        rs.getFloat("y1"),
                        rs.getString("garantia_estado"),
                        rs.getString("garantias"),
                        rs.getObject("nota_pagina", Integer.class),
                        rs.getString("nota_texto"),
                        rs.getObject("emitido_em", LocalDate.class),
                        rs.getString("taxa_aquisicao")),
                cnpj,
                codigo,
                codigo);
    }

    /** Valores por "documento#tipo#numero", do exercício mais recente ao mais antigo. */
    private Map<String, List<ValorServido>> valores(List<Linha> linhas) {
        var ids = linhas.stream().map(Linha::documentoId).distinct().toArray(Long[]::new);
        var mapa = new HashMap<String, List<ValorServido>>();
        if (ids.length == 0) return mapa;
        banco.query(
                """
                select documento_id, tipo, numero, exercicio, valor_mil, impresso from df_titulo_valor
                where documento_id = any (?) order by exercicio desc
                """,
                rs -> {
                    var mil = rs.getBigDecimal("valor_mil");
                    mapa.computeIfAbsent(
                                    rs.getLong("documento_id") + "#" + rs.getString("tipo") + "#" + rs.getInt("numero"),
                                    k -> new ArrayList<>())
                            .add(new ValorServido(
                                    rs.getObject("exercicio", LocalDate.class),
                                    mil,
                                    mil == null ? null : mil.movePointRight(3),
                                    rs.getString("impresso")));
                },
                (Object) ids);
        return mapa;
    }

    private NaDf naDf(Linha l, Fonte fonte, Map<String, List<ValorServido>> valores) {
        // Sem nota com o número (NOTA_NAO_LOCALIZADA), a ficha leva nota nula: um objeto com tudo nulo pareceria uma
        // nota lida sem conteúdo. O banco garante que texto e página andam juntos.
        var nota = l.notaTexto() == null
                ? null
                : new NotaServida(
                        l.numero(),
                        pagina(l.documentoId(), l.notaPagina()),
                        l.notaTexto(),
                        l.garantiaEstado(),
                        textos(l.garantias()),
                        l.emitidoEm(),
                        l.taxaAquisicao());
        return new NaDf(
                l.dataBase(),
                fonte,
                "CONFIRMADO_POR_CODIGO",
                l.tipo(),
                l.secao(),
                l.numero(),
                l.emissor(),
                l.devedor(),
                l.vencimento(),
                l.vencimentoImpresso(),
                valores.getOrDefault(l.documentoId() + "#" + l.tipo() + "#" + l.numero(), List.of()),
                DocumentosDeOrigem.trecho(l.documentoId(), l.pagina(), l.x0(), l.y0(), l.x1(), l.y1()),
                nota);
    }

    private static Pagina pagina(long documentoId, int pagina) {
        return new Pagina(documentoId, CarteirasImportadas.VISUALIZAR + documentoId, pagina);
    }

    private List<ProvisaoServida> provisoes(String cnpj, String codigo) {
        var subitens = new HashMap<String, SubitemServido>();
        banco.query(
                """
                select documento_id, nota, item, rotulo, texto, percentual, percentual_impresso, pagina
                from df_provisao_subitem where codigo = ? and documento_id in (%s) order by ordem
                """
                        .formatted(VIGENTES),
                rs -> {
                    subitens.putIfAbsent(
                            rs.getLong("documento_id") + "#" + rs.getInt("nota") + "#" + rs.getString("item"),
                            new SubitemServido(
                                    rs.getString("rotulo"),
                                    rs.getString("texto"),
                                    rs.getBigDecimal("percentual"),
                                    rs.getString("percentual_impresso"),
                                    pagina(rs.getLong("documento_id"), rs.getInt("pagina"))));
                },
                codigo,
                cnpj);
        return banco.query(
                """
                select p.*, d.data_base from df_provisao p join demonstracao_financeira d on d.documento_id = p.documento_id
                where p.codigos @> to_jsonb(array[cast(? as text)]) and p.documento_id in (%s)
                order by d.data_base desc, p.nota, p.item
                """
                        .formatted(VIGENTES),
                (rs, i) -> {
                    long id = rs.getLong("documento_id");
                    return new ProvisaoServida(
                            rs.getObject("data_base", LocalDate.class),
                            id,
                            rs.getInt("nota"),
                            rs.getString("item"),
                            pagina(id, rs.getInt("pagina")),
                            rs.getBigDecimal("total_mil"),
                            rs.getString("texto"),
                            textos(rs.getString("codigos")),
                            rs.getBigDecimal("percentual"),
                            rs.getString("percentual_impresso"),
                            subitens.get(id + "#" + rs.getInt("nota") + "#" + rs.getString("item")),
                            AVISO_PROVISAO);
                },
                codigo,
                cnpj);
    }

    /** A posição provável em cada competência com conciliação liberada, com o par do motor. */
    private List<NaCda> cda(String cnpj, LocalDate vencimento, List<NaDf> naDf) {
        var meses = banco.queryForList(
                "select distinct competencia from conciliacao_versao where cnpj_fundo=? and apto_publicacao "
                        + "order by competencia",
                LocalDate.class,
                cnpj);
        var carregadas = new LinkedHashMap<YearMonth, ConciliacaoServida.Carregada>();
        for (var m : meses)
            conciliacoes.carregar(cnpj, YearMonth.from(m), null).ifPresent(c -> carregadas.put(YearMonth.from(m), c));
        var competencias = carregadas.entrySet().stream()
                .map(e -> new LigacaoDfCda.Competencia(
                        e.getKey(),
                        e.getValue().plana().posicoes().stream()
                                .map(p -> new LigacaoDfCda.Posicao(
                                        p.ordem(), p.bloco(), p.emissorCnpj(), p.vencimento(), p.valor()))
                                .toList()))
                .toList();
        var naDfValores = naDf.stream()
                .map(d -> new LigacaoDfCda.ValorNaDf(
                        d.dataBase(),
                        d.valores().stream()
                                .filter(v -> v.exercicio().equals(d.dataBase()))
                                .findFirst()
                                .map(ValorServido::valorMil)
                                .orElse(null)))
                .toList();
        var fontes = documentos.fontes(
                carregadas.values().stream().map(c -> c.plana().documentoCda()).toList());
        var lista = new ArrayList<NaCda>();
        for (var r : LigacaoDfCda.ligar(vencimento, naDfValores, competencias)) {
            var c = carregadas.get(r.competencia());
            var p = c.plana();
            PosicaoServida posicao = null;
            EmissorNaCda emissor = null;
            ParDoMotor par = null;
            if (r.posicao() != null) {
                var plana = p.posicao(r.posicao().ordem()).orElseThrow();
                posicao = ConciliacaoServida.posicao(p.documentoCda(), plana);
                emissor = posicao.emissorDeclarado();
                par = p.pares().stream()
                        .filter(x -> x.posicao() == plana.ordem())
                        .findFirst()
                        .map(x -> new ParDoMotor(
                                x.ordem(),
                                x.etapa(),
                                x.etapaDescricao(),
                                x.confianca(),
                                x.concordanciaHistorico(),
                                x.motivoHistorico(),
                                p.linhasDoPar(x.ordem()).stream()
                                        .map(l -> ConciliacaoServida.linha(p.documentoRelatorio(), l))
                                        .toList()))
                        .orElse(null);
            }
            lista.add(new NaCda(
                    r.competencia(),
                    r.estado() == LigacaoDfCda.Estado.PROVAVEL ? "PROVAVEL" : "SEM_VINCULO",
                    r.estado().name(),
                    r.regra() == null ? null : r.regra().name(),
                    r.candidatos(),
                    c.versao().versao(),
                    fontes.get(p.documentoCda()),
                    posicao,
                    emissor,
                    par));
        }
        return lista;
    }

    /** A série do relatório de cada devedor que o motor ligou a uma posição provável. */
    private List<NoRelatorio> relatorio(String cnpj, List<NaCda> cda) {
        var chaves = new LinkedHashMap<String, String>();
        for (var c : cda) {
            if (c.par() == null) continue;
            for (var l : c.par().linhas())
                if (l.devedor() != null) chaves.putIfAbsent(ExposicaoPorDevedor.chave(l.devedor()), l.devedor());
        }
        var lista = new ArrayList<NoRelatorio>();
        chaves.forEach((chave, nome) -> devedores
                .linhaDoTempo(cnpj, chave)
                .ifPresent(t -> lista.add(new NoRelatorio("PROVAVEL", chave, t.nome(), t.pontos()))));
        return lista;
    }

    private List<String> textos(String jsonArray) {
        try {
            return json.readValue(jsonArray, new TypeReference<List<String>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
