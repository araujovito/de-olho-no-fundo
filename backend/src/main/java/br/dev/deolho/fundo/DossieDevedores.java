package br.dev.deolho.fundo;

import br.dev.deolho.fundo.dossie.Devedor;
import br.dev.deolho.fundo.dossie.Documentos;
import br.dev.deolho.fundo.dossie.Fonte;
import br.dev.deolho.fundo.dossie.Matriz;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava e serve o dossiê de devedores (docs/matriz-exposicao.md). A identidade, as linhas, os atributos e as
 * divergências de cada devedor são o retrato do inventário importado por último; eventos e trechos citados se
 * acumulam e não duplicam. A matriz de exposição é calculada na leitura, pelas regras de {@link Matriz}, com os
 * valores mais recentes de cada série de /api/fatores.
 */
@Service
class DossieDevedores {
    static final String AVISO =
            "Exposição não é impacto: a matriz diz só que um documento declara uma cultura, um setor"
                    + " ou uma UF que a regra liga ao fator; não mede efeito nem estima perda. Atributo ausente aparece como"
                    + " \"não dá para saber\", nunca como \"não exposto\". \"Em atraso\" e \"Adimplente\" são o campo Situacao"
                    + " do Informe Mensal na data-base, não perda nem quitação.";
    static final String FUNDOSNET = "https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=";
    static final String NOTA_CONAB = "Valores como a Conab imprime (CC BY-ND 3.0), sem conta sobre eles.";

    private final JdbcTemplate banco;
    private final ObjectMapper json;

    DossieDevedores(JdbcTemplate banco, ObjectMapper json) {
        this.banco = banco;
        this.json = json;
    }

    /** Um arquivo lido: nome, SHA-256 e a data de geração que o próprio arquivo declara, quando declara. */
    record Arquivo(String nome, String sha256, String geradoEm) {}

    record Resultado(int devedores, int eventosNovos, int eventosIguais, int citadosNovos) {}

    // ---------------------------------------------------------------- gravação

    @Transactional
    public Resultado gravar(
            List<Devedor> devedores, Documentos.Leitura leitura, Arquivo inventario, List<Arquivo> outros) {
        var agora = Timestamp.from(Instant.now());
        long importacao = importacao(inventario, agora);
        for (var o : outros) importacao(o, agora);
        for (var d : devedores) gravarDevedor(d, leitura, importacao, agora);
        int novos = 0;
        int iguais = 0;
        for (var e : leitura.eventos()) {
            int n = banco.update(
                    """
                    insert into devedor_evento(chave,codigo,tipo,data_fato,data_documento,data_base,documento_id,
                        rotulo_documento,link,trecho,observacao,informe,importacao_id,gravado_em)
                    values (?,?,?,?,?,?,?,?,?,?,?,cast(? as jsonb),?,?)
                    on conflict do nothing
                    """,
                    e.chave(),
                    e.codigo(),
                    e.tipo().codigo(),
                    e.dataFato(),
                    e.dataDocumento(),
                    e.dataBase(),
                    e.documentoId(),
                    e.rotuloDocumento(),
                    e.link(),
                    e.trecho(),
                    e.observacao(),
                    e.informe() == null ? null : texto(e.informe()),
                    importacao,
                    agora);
            if (n == 1) novos++;
            else iguais++;
        }
        int citados = 0;
        for (var c : leitura.citados())
            citados += banco.update(
                    """
                    insert into devedor_citado(chave,documento_id,rotulo_documento,data_documento,link,trecho,motivo,
                        gravado_em)
                    values (?,?,?,?,?,?,?,?) on conflict do nothing
                    """,
                    c.chave(),
                    c.documentoId(),
                    c.rotuloDocumento(),
                    c.dataDocumento(),
                    c.link(),
                    c.trecho(),
                    c.motivo(),
                    agora);
        return new Resultado(devedores.size(), novos, iguais, citados);
    }

    private long importacao(Arquivo a, Timestamp agora) {
        var existente = banco.queryForList(
                "select id from devedor_importacao where arquivo=? and arquivo_sha256=?",
                Long.class,
                a.nome(),
                a.sha256());
        if (!existente.isEmpty()) return existente.getFirst();
        return banco.queryForObject(
                "insert into devedor_importacao(arquivo,arquivo_sha256,gerado_em,importado_em) values (?,?,?,?)"
                        + " returning id",
                Long.class,
                a.nome(),
                a.sha256(),
                a.geradoEm(),
                agora);
    }

    private void gravarDevedor(Devedor d, Documentos.Leitura leitura, long importacao, Timestamp agora) {
        var busca = leitura.buscas().getOrDefault(d.chave(), Documentos.semEntrada(d));
        banco.update(
                """
                insert into devedor(chave,nome,tipo,tipo_base,competencia,busca_fundosnet,busca_nota,importacao_id,
                    atualizado_em)
                values (?,?,?,?,?,?,?,?,?)
                on conflict (chave) do update set nome=excluded.nome, tipo=excluded.tipo, tipo_base=excluded.tipo_base,
                    competencia=excluded.competencia, busca_fundosnet=excluded.busca_fundosnet,
                    busca_nota=excluded.busca_nota, importacao_id=excluded.importacao_id,
                    atualizado_em=excluded.atualizado_em
                """,
                d.chave(),
                d.nome(),
                d.tipo(),
                d.tipoBase(),
                d.competencia().atDay(1),
                busca.situacao().rotulo(),
                busca.nota(),
                importacao,
                agora);
        for (var tabela : List.of(
                "devedor_linha",
                "devedor_atributo",
                "devedor_nome",
                "devedor_emissao",
                "devedor_codigo",
                "devedor_securitizadora",
                "devedor_divergencia")) banco.update("delete from " + tabela + " where chave=?", d.chave());
        for (var l : d.linhas())
            banco.update(
                    """
                    insert into devedor_linha(chave,ordem,valor_milhoes,valor_impresso,percentual_pl,
                        percentual_pl_impresso,taxa,instrumento,garantia,setor,regiao,documento_id,pagina)
                    values (?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """,
                    d.chave(),
                    l.ordem(),
                    l.valorMilhoes(),
                    l.valorImpresso(),
                    l.percentualPl(),
                    l.percentualPlImpresso(),
                    l.taxa(),
                    l.instrumento(),
                    l.garantia(),
                    l.setor(),
                    l.regiao(),
                    l.fonte().documentoId(),
                    l.fonte().pagina());
        for (var a : d.atributos())
            banco.update(
                    """
                    insert into devedor_atributo(chave,atributo,valor,impresso,documento_id,pagina,no_xml,observacao)
                    values (?,?,?,?,?,?,?,?)
                    """,
                    d.chave(),
                    a.tipo().name().toLowerCase(),
                    a.valor(),
                    a.impresso(),
                    a.fonte().documentoId(),
                    a.fonte().pagina(),
                    a.fonte().noXml(),
                    a.fonte().obs());
        int ordem = 0;
        for (var n : d.nomes())
            banco.update(
                    "insert into devedor_nome(chave,ordem,nome,origem,documento_id,pagina) values (?,?,?,?,?,?)",
                    d.chave(),
                    ++ordem,
                    n.nome(),
                    n.origem(),
                    n.fonte().documentoId(),
                    n.fonte().pagina());
        for (var e : leitura.emissoes())
            if (e.chave().equals(d.chave()))
                banco.update(
                        "insert into devedor_emissao(chave,id_fundo,descricao) values (?,?,?) on conflict do nothing",
                        d.chave(),
                        e.idFundo(),
                        e.descricao());
        for (var c : d.codigos())
            banco.update("insert into devedor_codigo(chave,codigo) values (?,?) on conflict do nothing", d.chave(), c);
        ordem = 0;
        for (var s : d.securitizadoras())
            banco.update(
                    """
                    insert into devedor_securitizadora(chave,ordem,origem,codigo,nome,cnpj,documento_id,pagina,no_xml)
                    values (?,?,?,?,?,?,?,?,?)
                    """,
                    d.chave(),
                    ++ordem,
                    s.origem(),
                    s.codigo(),
                    s.nome(),
                    s.cnpj(),
                    s.fonte().documentoId(),
                    s.fonte().pagina(),
                    s.fonte().noXml());
        ordem = 0;
        for (var v : d.divergencias())
            banco.update(
                    "insert into devedor_divergencia(chave,ordem,tipo,texto,fontes) values (?,?,?,?,cast(? as jsonb))",
                    d.chave(),
                    ++ordem,
                    v.tipo(),
                    v.texto(),
                    texto(v.fontes()));
    }

    private String texto(Object valor) {
        try {
            return json.writeValueAsString(valor);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------------------------------------------------------------- leitura

    record FonteResposta(long documentoId, Integer pagina, String noXml, String url) {
        static FonteResposta de(long documentoId, Integer pagina, String noXml) {
            return new FonteResposta(
                    documentoId, pagina, noXml, FUNDOSNET + documentoId + (pagina == null ? "" : "#page=" + pagina));
        }
    }

    record ArquivoResposta(String arquivo, String sha256, String geradoEm, OffsetDateTime importadoEm) {}

    record Contagens(
            int devedores,
            int comEventos,
            int celulasExposto,
            int celulasNaoExposto,
            int celulasNaoDaParaSaber,
            Map<String, Integer> buscaFundosNet) {}

    record ExposicaoResumo(
            String competencia,
            int linhas,
            BigDecimal valorMilhoesSoma,
            BigDecimal percentualPlSoma,
            List<FonteResposta> fontes,
            String nota) {}

    record SituacaoInformada(String codigo, String situacao, LocalDate dataBase, FonteResposta documento) {}

    record EventoResumo(String tipo, String rotulo, LocalDate dataBase, FonteResposta documento) {}

    record Resumo(
            String chave,
            String nome,
            String tipo,
            ExposicaoResumo exposicao,
            String buscaFundosNet,
            List<SituacaoInformada> situacaoInformada,
            EventoResumo ultimoEvento,
            int eventos,
            Map<String, String> fatores) {}

    record Lista(
            String aviso,
            List<ArquivoResposta> arquivos,
            List<Matriz.Fator> fatores,
            List<Matriz.Regra> regras,
            Contagens contagens,
            List<Resumo> devedores) {}

    record NomeResposta(String nome, String origem, FonteResposta fonte) {}

    record SecuritizadoraResposta(String origem, String codigo, String nome, String cnpj, FonteResposta fonte) {}

    record EmissaoResposta(long idFundo, String descricao) {}

    record BuscaResposta(String situacao, String nota) {}

    record LinhaResposta(
            int ordem,
            BigDecimal valorMilhoes,
            String valorImpresso,
            BigDecimal percentualPl,
            String percentualPlImpresso,
            String taxa,
            String instrumento,
            String garantia,
            String setor,
            String regiao,
            FonteResposta fonte) {}

    record AtributoResposta(String atributo, String valor, String impresso, String observacao, FonteResposta fonte) {}

    record EventoResposta(
            String tipo,
            String rotulo,
            String codigo,
            LocalDate dataBase,
            LocalDate dataFato,
            LocalDate dataDocumento,
            String documento,
            FonteResposta fonte,
            String link,
            String trecho,
            String observacao,
            JsonNode informe) {}

    record CitadoResposta(
            String documento,
            FonteResposta fonte,
            LocalDate dataDocumento,
            String link,
            String trecho,
            String motivo) {}

    record DocumentoFator(String url, OffsetDateTime coletadoEm, String sha256, String licenca) {}

    record ValorFator(
            String serie,
            String nome,
            String unidade,
            String recorte,
            String periodo,
            LocalDate referencia,
            BigDecimal valor,
            String rotulo,
            Integer observacoes,
            int versao,
            DocumentoFator documento) {}

    record CelulaResposta(
            String fator,
            String nome,
            String estado,
            String estadoRotulo,
            String regra,
            String motivo,
            List<String> falta,
            List<FonteResposta> fontes,
            List<ValorFator> valores,
            String nota) {}

    record DivergenciaResposta(String tipo, String texto, List<FonteResposta> fontes) {}

    record Dossie(
            String aviso,
            String chave,
            String nome,
            String tipo,
            String tipoBase,
            List<NomeResposta> nomes,
            List<String> codigos,
            List<SecuritizadoraResposta> securitizadoras,
            List<EmissaoResposta> emissoes,
            BuscaResposta fundosNet,
            ExposicaoResumo exposicao,
            List<LinhaResposta> linhas,
            List<AtributoResposta> atributos,
            List<EventoResposta> eventos,
            List<CitadoResposta> documentosSemEvento,
            List<CelulaResposta> fatores,
            List<Matriz.Regra> regras,
            List<DivergenciaResposta> divergencias) {}

    /** Os devedores do inventário importado por último. */
    Lista lista() {
        var chaves = banco.queryForList(
                """
                select d.chave from devedor d
                where d.importacao_id = (select max(importacao_id) from devedor)
                order by (select coalesce(sum(valor_milhoes),0) from devedor_linha l where l.chave=d.chave) desc,
                    d.chave
                """,
                String.class);
        var resumos = new ArrayList<Resumo>();
        int comEventos = 0;
        int exposto = 0;
        int naoExposto = 0;
        int semDado = 0;
        var buscas = new LinkedHashMap<String, Integer>();
        for (var chave : chaves) {
            var d = devedor(chave).orElseThrow();
            var cab = banco.queryForMap("select nome, tipo, busca_fundosnet from devedor where chave=?", chave);
            var eventos = eventos(chave);
            if (!eventos.isEmpty()) comEventos++;
            var fatores = new LinkedHashMap<String, String>();
            for (var c : Matriz.celulas(d)) {
                fatores.put(c.fator(), c.estado().rotulo());
                switch (c.estado()) {
                    case EXPOSTO -> exposto++;
                    case NAO_EXPOSTO -> naoExposto++;
                    default -> semDado++;
                }
            }
            buscas.merge((String) cab.get("busca_fundosnet"), 1, Integer::sum);
            var informados = new LinkedHashMap<String, SituacaoInformada>();
            eventos.stream()
                    .filter(e -> e.informe() != null)
                    .sorted((a, b) -> b.dataBase().compareTo(a.dataBase()))
                    .forEach(e -> informados.putIfAbsent(
                            e.codigo(),
                            new SituacaoInformada(
                                    e.codigo(), e.informe().path("situacao").asText(), e.dataBase(), e.fonte())));
            var ultimo = eventos.stream()
                    .filter(e -> e.informe() == null)
                    .findFirst()
                    .map(e -> new EventoResumo(e.tipo(), e.rotulo(), e.dataBase(), e.fonte()))
                    .orElse(null);
            resumos.add(new Resumo(
                    chave,
                    (String) cab.get("nome"),
                    (String) cab.get("tipo"),
                    exposicao(d),
                    (String) cab.get("busca_fundosnet"),
                    List.copyOf(informados.values()),
                    ultimo,
                    eventos.size(),
                    fatores));
        }
        return new Lista(
                AVISO,
                arquivos(),
                Matriz.FATORES,
                Matriz.REGRAS,
                new Contagens(resumos.size(), comEventos, exposto, naoExposto, semDado, buscas),
                resumos);
    }

    Optional<Dossie> dossie(String chave) {
        var linhas = banco.queryForList("select * from devedor where chave=?", chave);
        if (linhas.isEmpty()) return Optional.empty();
        var cab = linhas.getFirst();
        var d = devedor(chave).orElseThrow();
        var nomes = banco.query(
                "select nome, origem, documento_id, pagina from devedor_nome where chave=? order by ordem",
                (rs, i) -> new NomeResposta(
                        rs.getString("nome"),
                        rs.getString("origem"),
                        FonteResposta.de(rs.getLong("documento_id"), rs.getObject("pagina", Integer.class), null)),
                chave);
        var securitizadoras = d.securitizadoras().stream()
                .map(s -> new SecuritizadoraResposta(s.origem(), s.codigo(), s.nome(), s.cnpj(), fonte(s.fonte())))
                .toList();
        var emissoes = banco.query(
                "select id_fundo, descricao from devedor_emissao where chave=? order by id_fundo",
                (rs, i) -> new EmissaoResposta(rs.getLong("id_fundo"), rs.getString("descricao")),
                chave);
        var linhasCarta = d.linhas().stream()
                .map(l -> new LinhaResposta(
                        l.ordem(),
                        l.valorMilhoes(),
                        l.valorImpresso(),
                        l.percentualPl(),
                        l.percentualPlImpresso(),
                        l.taxa(),
                        l.instrumento(),
                        l.garantia(),
                        l.setor(),
                        l.regiao(),
                        fonte(l.fonte())))
                .toList();
        var atributos = d.atributos().stream()
                .map(a -> new AtributoResposta(
                        a.tipo().name().toLowerCase(),
                        a.valor(),
                        a.impresso(),
                        a.fonte().obs(),
                        fonte(a.fonte())))
                .toList();
        var citados = banco.query(
                """
                select documento_id, rotulo_documento, data_documento, link, trecho, motivo from devedor_citado
                where chave=? order by data_documento desc nulls last, id
                """,
                (rs, i) -> new CitadoResposta(
                        rs.getString("rotulo_documento"),
                        FonteResposta.de(rs.getLong("documento_id"), null, null),
                        rs.getObject("data_documento", LocalDate.class),
                        rs.getString("link"),
                        rs.getString("trecho"),
                        rs.getString("motivo")),
                chave);
        var celulas = new ArrayList<CelulaResposta>();
        var nomesFator = new LinkedHashMap<String, Matriz.Fator>();
        for (var f : Matriz.FATORES) nomesFator.put(f.codigo(), f);
        for (var c : Matriz.celulas(d)) {
            var f = nomesFator.get(c.fator());
            celulas.add(new CelulaResposta(
                    c.fator(),
                    f.nome(),
                    c.estado().name().toLowerCase(),
                    c.estado().rotulo(),
                    c.regra(),
                    c.motivo(),
                    c.falta(),
                    c.fontes().stream().map(DossieDevedores::fonte).toList(),
                    c.estado() == Matriz.Estado.EXPOSTO ? valores(f, c) : List.of(),
                    c.fator().equals("safra") && c.estado() == Matriz.Estado.EXPOSTO ? NOTA_CONAB : null));
        }
        var divergencias = d.divergencias().stream()
                .map(v -> new DivergenciaResposta(
                        v.tipo(),
                        v.texto(),
                        v.fontes().stream().map(DossieDevedores::fonte).toList()))
                .toList();
        return Optional.of(new Dossie(
                AVISO,
                chave,
                d.nome(),
                d.tipo(),
                d.tipoBase(),
                nomes,
                d.codigos(),
                securitizadoras,
                emissoes,
                new BuscaResposta((String) cab.get("busca_fundosnet"), (String) cab.get("busca_nota")),
                exposicao(d),
                linhasCarta,
                atributos,
                eventos(chave),
                citados,
                celulas,
                Matriz.REGRAS,
                divergencias));
    }

    static FonteResposta fonte(Fonte f) {
        return FonteResposta.de(f.documentoId(), f.pagina(), f.noXml());
    }

    static ExposicaoResumo exposicao(Devedor d) {
        var valor = BigDecimal.ZERO;
        var pl = BigDecimal.ZERO;
        var fontes = new ArrayList<FonteResposta>();
        for (var l : d.linhas()) {
            if (l.valorMilhoes() != null) valor = valor.add(l.valorMilhoes());
            if (l.percentualPl() != null) pl = pl.add(l.percentualPl());
            var f = fonte(l.fonte());
            if (!fontes.contains(f)) fontes.add(f);
        }
        return new ExposicaoResumo(
                d.competencia().toString(),
                d.linhas().size(),
                valor,
                pl,
                fontes,
                d.linhas().size() > 1
                        ? "Soma das " + d.linhas().size() + " linhas impressas, feita aqui; a carta não imprime o total"
                                + " por devedor."
                        : "Linha como impressa na carta.");
    }

    /** O devedor como gravado, remontado para as regras da matriz. */
    Optional<Devedor> devedor(String chave) {
        var cab = banco.queryForList("select * from devedor where chave=?", chave);
        if (cab.isEmpty()) return Optional.empty();
        var c = cab.getFirst();
        var linhas = banco.query(
                "select * from devedor_linha where chave=? order by ordem",
                (rs, i) -> new Devedor.Linha(
                        rs.getInt("ordem"),
                        rs.getBigDecimal("valor_milhoes"),
                        rs.getString("valor_impresso"),
                        rs.getBigDecimal("percentual_pl"),
                        rs.getString("percentual_pl_impresso"),
                        rs.getString("taxa"),
                        rs.getString("instrumento"),
                        rs.getString("garantia"),
                        rs.getString("setor"),
                        rs.getString("regiao"),
                        new Fonte(rs.getLong("documento_id"), rs.getObject("pagina", Integer.class), null, null)),
                chave);
        var atributos = banco.query(
                "select * from devedor_atributo where chave=? order by atributo, valor",
                (rs, i) -> new Devedor.Atributo(
                        Devedor.TipoAtributo.valueOf(rs.getString("atributo").toUpperCase()),
                        rs.getString("valor"),
                        rs.getString("impresso"),
                        new Fonte(
                                rs.getLong("documento_id"),
                                rs.getObject("pagina", Integer.class),
                                rs.getString("no_xml"),
                                rs.getString("observacao"))),
                chave);
        var codigos = banco.queryForList(
                "select codigo from devedor_codigo where chave=? order by codigo", String.class, chave);
        var securitizadoras = banco.query(
                "select * from devedor_securitizadora where chave=? order by ordem",
                (rs, i) -> new Devedor.Securitizadora(
                        rs.getString("origem"),
                        rs.getString("codigo"),
                        rs.getString("nome"),
                        rs.getString("cnpj"),
                        new Fonte(
                                rs.getLong("documento_id"),
                                rs.getObject("pagina", Integer.class),
                                rs.getString("no_xml"),
                                null)),
                chave);
        var divergencias = banco.query(
                "select tipo, texto, fontes from devedor_divergencia where chave=? order by ordem",
                (rs, i) -> new Devedor.Divergencia(
                        rs.getString("tipo"), rs.getString("texto"), fontes(rs.getString("fontes"))),
                chave);
        return Optional.of(new Devedor(
                chave,
                (String) c.get("nome"),
                (String) c.get("tipo"),
                (String) c.get("tipo_base"),
                java.time.YearMonth.from(((java.sql.Date) c.get("competencia")).toLocalDate()),
                linhas,
                atributos,
                List.of(),
                codigos,
                securitizadoras,
                divergencias));
    }

    private List<Fonte> fontes(String texto) {
        try {
            return List.of(json.readValue(texto, Fonte[].class));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Eventos do devedor, do mais recente (pela data-base) para o mais antigo. */
    List<EventoResposta> eventos(String chave) {
        return banco.query(
                """
                select * from devedor_evento where chave=?
                order by data_base desc, coalesce(data_fato, data_base) desc, documento_id desc, id
                """,
                (rs, i) -> {
                    var tipo = br.dev.deolho.fundo.dossie.TipoEvento.de(rs.getString("tipo"));
                    var informe = rs.getString("informe");
                    return new EventoResposta(
                            tipo.codigo(),
                            tipo.rotulo(),
                            rs.getString("codigo"),
                            rs.getObject("data_base", LocalDate.class),
                            rs.getObject("data_fato", LocalDate.class),
                            rs.getObject("data_documento", LocalDate.class),
                            rs.getString("rotulo_documento"),
                            FonteResposta.de(rs.getLong("documento_id"), null, null),
                            rs.getString("link"),
                            rs.getString("trecho"),
                            rs.getString("observacao"),
                            informe == null ? null : arvore(informe));
                },
                chave);
    }

    private JsonNode arvore(String texto) {
        try {
            return json.readTree(texto);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private List<ArquivoResposta> arquivos() {
        return banco.query(
                """
                select distinct on (arquivo) arquivo, arquivo_sha256, gerado_em, importado_em from devedor_importacao
                order by arquivo, id desc
                """,
                (rs, i) -> new ArquivoResposta(
                        rs.getString("arquivo"),
                        rs.getString("arquivo_sha256"),
                        rs.getString("gerado_em"),
                        rs.getObject("importado_em", OffsetDateTime.class).withOffsetSameInstant(ZoneOffset.UTC)));
    }

    /**
     * Os valores mais recentes das séries do fator, nos recortes da célula: a última versão de cada ponto, o último
     * período de cada recorte (e o anterior, na Pink Sheet). Série ainda não importada: nenhum valor.
     */
    List<ValorFator> valores(Matriz.Fator fator, Matriz.Celula celula) {
        var valores = new ArrayList<ValorFator>();
        for (var serie : fator.series()) {
            if (serie.startsWith("enso-prob-")) valores.addAll(probabilidade(serie));
            else if (serie.startsWith("anp-"))
                for (var uf : celula.recortes()) valores.addAll(ultimos(serie, uf, false, 1));
            else if (serie.startsWith("conab-"))
                for (var prefixo : celula.recortes()) valores.addAll(ultimos(serie, prefixo + "%", true, 1));
            else valores.addAll(ultimos(serie, "", false, serie.startsWith("pink-") ? 2 : 1));
        }
        return valores;
    }

    private static final String PONTOS =
            """
            select p.serie, s.nome, s.unidade, p.recorte, p.periodo, p.referencia, p.valor, p.rotulo, p.observacoes,
                p.versao, d.fonte_url, d.coletado_em, d.arquivo_sha256, d.licenca
            from (select *, row_number() over (partition by recorte order by referencia desc) as n
                  from (select distinct on (referencia, recorte) * from fator_ponto where serie=? and %s
                        order by referencia, recorte, versao desc) u) p
            join fator_documento d on d.id=p.documento_id
            join fator_serie s on s.codigo=p.serie
            where p.n <= ?
            order by p.recorte, p.referencia desc
            """;

    private List<ValorFator> ultimos(String serie, String recorte, boolean prefixo, int quantos) {
        return banco.query(
                PONTOS.formatted(prefixo ? "recorte like ?" : "recorte = ?"),
                (rs, i) -> valor(rs),
                serie,
                recorte,
                quantos);
    }

    /** A previsão emitida por último, só o primeiro trimestre dela. */
    private List<ValorFator> probabilidade(String serie) {
        var emitida = banco.queryForList("select max(recorte) from fator_ponto where serie=?", String.class, serie);
        if (emitida.isEmpty() || emitida.getFirst() == null) return List.of();
        var pontos = banco.query(
                PONTOS.formatted("recorte = ?")
                        .replace("order by p.recorte, p.referencia desc", "order by p.referencia"),
                (rs, i) -> valor(rs),
                serie,
                emitida.getFirst(),
                Integer.MAX_VALUE);
        return pontos.isEmpty() ? List.of() : List.of(pontos.getFirst());
    }

    private static ValorFator valor(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new ValorFator(
                rs.getString("serie"),
                rs.getString("nome"),
                rs.getString("unidade"),
                rs.getString("recorte"),
                rs.getString("periodo"),
                rs.getObject("referencia", LocalDate.class),
                FatoresExternos.valor(rs.getBigDecimal("valor")),
                rs.getString("rotulo"),
                rs.getObject("observacoes", Integer.class),
                rs.getInt("versao"),
                new DocumentoFator(
                        rs.getString("fonte_url"),
                        rs.getObject("coletado_em", OffsetDateTime.class).withOffsetSameInstant(ZoneOffset.UTC),
                        rs.getString("arquivo_sha256"),
                        rs.getString("licenca")));
    }
}
