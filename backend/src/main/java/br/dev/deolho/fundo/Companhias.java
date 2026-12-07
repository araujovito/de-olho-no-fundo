package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.Calculo;
import br.dev.deolho.fundo.companhia.Calculos;
import br.dev.deolho.fundo.companhia.CamadaLarga;
import br.dev.deolho.fundo.companhia.Cnpj;
import br.dev.deolho.fundo.companhia.EntregaDfp;
import br.dev.deolho.fundo.companhia.Indicador;
import br.dev.deolho.fundo.companhia.LeitorCadastro;
import br.dev.deolho.fundo.companhia.Numero;
import br.dev.deolho.fundo.companhia.Plano;
import br.dev.deolho.fundo.companhia.Universo;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava o universo de companhias e a camada larga da DFP, e serve os dois com a proveniência de cada número.
 *
 * <p>Regras de gravação, as mesmas das séries de fundos: uma versão já gravada com o mesmo conteúdo não é gravada de
 * novo (arquivo, linha e SHA-256 ficam os da primeira coleta); com conteúdo diferente, a importação falha sem
 * sobrescrever nada; uma versão nova entra ao lado da antiga e passa a ser a vigente.
 */
@Service
class Companhias {
    static final String CRITERIO = "Cadastro de companhias abertas da CVM: situação \"" + Universo.SITUACAO
            + "\", categoria de registro \"" + Universo.CATEGORIA + "\" e tipo de mercado \"" + Universo.MERCADO
            + "\", contado por CNPJ.";

    private final JdbcTemplate banco;

    Companhias(JdbcTemplate banco) {
        this.banco = banco;
    }

    public record Origem(String fonteUrl, String arquivo, int linha, String arquivoSha256, OffsetDateTime coletadoEm) {}

    public record Companhia(
            String cnpj,
            String codigoCvm,
            String denominacaoSocial,
            String setorAtividade,
            String situacao,
            String categoriaRegistro,
            String tipoMercado,
            Origem cadastro) {}

    /** Um número como a companhia informou, com a linha do CSV; sem valor quando não se aplica ou não foi localizado. */
    public record NumeroServido(
            String indicador,
            String rotulo,
            String situacao,
            BigDecimal valorReais,
            BigDecimal valorInformado,
            String escala,
            String demonstracao,
            String codigoConta,
            String descricaoConta,
            String arquivo,
            Integer linha,
            List<Integer> linhasRepetidas,
            String motivo) {}

    /** Um número calculado, rotulado como cálculo; não está em nenhuma linha da DFP. */
    public record CalculoServido(
            String indicador,
            String rotulo,
            boolean calculo,
            String situacao,
            BigDecimal valorReais,
            String formula,
            String motivo) {}

    public record VersaoEntregue(int versao, LocalDate dataEntrega, long idDocumento, String linkDocumento) {}

    public record Exercicio(
            LocalDate dataReferencia,
            int versao,
            LocalDate dataEntrega,
            long idDocumento,
            String linkDocumento,
            String base,
            String motivoBase,
            String plano,
            String fonteUrl,
            String arquivoSha256,
            OffsetDateTime coletadoEm,
            List<NumeroServido> numeros,
            List<CalculoServido> calculos,
            List<VersaoEntregue> versoesEntregues) {}

    public record ItemUniverso(Companhia companhia, Exercicio ultimoExercicio) {}

    public record ListaUniverso(String criterio, int total, int comDfp, List<ItemUniverso> companhias) {}

    public record EntregaIndexada(
            LocalDate dataReferencia, int versao, LocalDate dataEntrega, long idDocumento, String linkDocumento) {}

    public record Detalhe(Companhia companhia, List<Exercicio> exercicios, EntregaIndexada ultimaEntregaIndexada) {}

    @Transactional
    public int gravarUniverso(CompanhiasCvm.LoteCadastro lote) {
        var coleta = lote.coleta().atOffset(ZoneOffset.UTC);
        for (var r : lote.universo())
            banco.update(
                    """
                insert into companhia(cnpj,codigo_cvm,denominacao_social,setor_atividade,situacao,categoria_registro,
                    tipo_mercado,no_universo,fonte_url,arquivo_csv,numero_linha,arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,true,?,?,?,?,?)
                on conflict (cnpj) do update set codigo_cvm=excluded.codigo_cvm,
                    denominacao_social=excluded.denominacao_social, setor_atividade=excluded.setor_atividade,
                    situacao=excluded.situacao, categoria_registro=excluded.categoria_registro,
                    tipo_mercado=excluded.tipo_mercado, no_universo=true, fonte_url=excluded.fonte_url,
                    arquivo_csv=excluded.arquivo_csv, numero_linha=excluded.numero_linha,
                    arquivo_sha256=excluded.arquivo_sha256, coletado_em=excluded.coletado_em
                """,
                    r.cnpj(),
                    r.codigoCvm(),
                    r.denominacaoSocial(),
                    r.setorAtividade(),
                    r.situacao(),
                    r.categoriaRegistro(),
                    r.tipoMercado(),
                    lote.fonte().toString(),
                    LeitorCadastro.ARQUIVO,
                    r.linha(),
                    lote.sha256(),
                    coleta);
        var cnpjs = lote.universo().stream().map(r -> r.cnpj()).toArray(String[]::new);
        banco.update(
                "update companhia set no_universo=false where no_universo and not (cnpj = any(?))", (Object) cnpjs);
        return lote.universo().size();
    }

    public Set<String> universo() {
        return new HashSet<>(banco.queryForList("select cnpj from companhia where no_universo", String.class));
    }

    /**
     * As versões entregues do índice da DFP ou do ITR ({@code dfp_entrega} ou {@code itr_entrega}, mesmas colunas). Uma
     * versão já gravada fica como está; com documento, data ou link diferentes, a importação falha.
     */
    void gravarEntregas(String tabela, List<EntregaDfp> entregas, String fonte, String sha256, OffsetDateTime coleta) {
        if (!tabela.equals("dfp_entrega") && !tabela.equals("itr_entrega"))
            throw new IllegalArgumentException("Tabela de entregas desconhecida: " + tabela);
        for (var e : entregas) {
            var atual = banco.queryForList(
                    "select id_documento, data_entrega, link_documento from " + tabela
                            + " where cnpj=? and data_referencia=? and versao=?",
                    e.cnpj(),
                    e.dataReferencia(),
                    e.versao());
            if (!atual.isEmpty()) {
                var a = atual.getFirst();
                if (((Number) a.get("id_documento")).longValue() != e.idDocumento()
                        || !e.dataEntrega().equals(data(a.get("data_entrega")))
                        || !e.linkDocumento().equals(a.get("link_documento")))
                    throw new IllegalStateException("Entrega existente com dados diferentes: " + e.chave());
                continue;
            }
            banco.update(
                    "insert into " + tabela
                            + """
                (cnpj,data_referencia,versao,denominacao_informada,id_documento,data_entrega,
                    link_documento,fonte_url,arquivo_csv,numero_linha,arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    e.cnpj(),
                    e.dataReferencia(),
                    e.versao(),
                    e.denominacao(),
                    e.idDocumento(),
                    e.dataEntrega(),
                    e.linkDocumento(),
                    fonte,
                    e.arquivo(),
                    e.linha(),
                    sha256,
                    coleta);
        }
    }

    /** A companhia pelo CNPJ (com ou sem pontuação); vazio se nunca entrou no universo. CNPJ inválido: exceção. */
    public Optional<Companhia> companhia(String cnpjInformado) {
        var cnpj = Cnpj.normalizar(cnpjInformado);
        if (cnpj == null) throw new IllegalArgumentException("CNPJ inválido");
        return banco.query("select * from companhia where cnpj=?", (rs, i) -> companhia(rs), cnpj).stream()
                .findFirst();
    }

    /** Devolve quantas versões novas de camada larga foram gravadas. */
    @Transactional
    public int gravarDfp(CompanhiasCvm.LoteDfp lote) {
        var coleta = lote.coleta().atOffset(ZoneOffset.UTC);
        var fonte = lote.fonte().toString();
        gravarEntregas("dfp_entrega", lote.entregas(), fonte, lote.sha256(), coleta);
        int novas = 0;
        for (var c : lote.camadas()) {
            var conteudo = CsvCvm.sha256(c.conteudo().getBytes(StandardCharsets.UTF_8));
            var atual = banco.queryForList(
                    "select conteudo_sha256 from dfp_camada_larga where cnpj=? and data_referencia=? and versao=?",
                    String.class,
                    c.cnpj(),
                    c.dataReferencia(),
                    c.versao());
            if (!atual.isEmpty()) {
                if (!atual.getFirst().equals(conteudo))
                    throw new IllegalStateException("Versão existente com valores diferentes: " + c.cnpj() + " "
                            + c.dataReferencia() + " v" + c.versao());
                continue;
            }
            banco.update(
                    """
                insert into dfp_camada_larga(cnpj,data_referencia,versao,base,motivo_base,plano,conteudo_sha256,
                    fonte_url,arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?)
                """,
                    c.cnpj(),
                    c.dataReferencia(),
                    c.versao(),
                    c.base().name(),
                    c.motivoBase(),
                    c.plano().name(),
                    conteudo,
                    fonte,
                    lote.sha256(),
                    coleta);
            banco.batchUpdate(
                    """
                insert into dfp_numero(cnpj,data_referencia,versao,indicador,situacao,codigo_conta,descricao_conta,
                    valor_informado,escala,valor_reais,arquivo_csv,numero_linha,linhas_repetidas,motivo)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    c.numeros().entrySet().stream()
                            .map(n -> linhaNumero(c, n.getKey(), n.getValue()))
                            .toList());
            novas++;
        }
        return novas;
    }

    Object[] linhaNumero(CamadaLarga c, Indicador indicador, Numero numero) {
        return switch (numero) {
            case Numero.Informado i ->
                new Object[] {
                    c.cnpj(),
                    c.dataReferencia(),
                    c.versao(),
                    indicador.name(),
                    i.situacao().name(),
                    i.origem().codigoConta(),
                    i.origem().descricaoConta(),
                    i.origem().valor(),
                    i.origem().escala().name(),
                    i.valorEmReais(),
                    i.origem().arquivo(),
                    i.origem().linha(),
                    inteiros(i.linhasRepetidas()),
                    null
                };
            case Numero.NaoSeAplica n -> semValor(c, indicador, n.situacao(), n.motivo());
            case Numero.NaoLocalizado n -> semValor(c, indicador, n.situacao(), n.motivo());
        };
    }

    private Object[] semValor(CamadaLarga c, Indicador indicador, Numero.Situacao situacao, String motivo) {
        return new Object[] {
            c.cnpj(),
            c.dataReferencia(),
            c.versao(),
            indicador.name(),
            situacao.name(),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            inteiros(List.of()),
            motivo
        };
    }

    private Array inteiros(List<Integer> valores) {
        return banco.execute((java.sql.Connection con) -> con.createArrayOf("integer", valores.toArray()));
    }

    /** O universo, cada companhia com a versão vigente da DFP mais recente (ou sem exercício, se não houver DFP). */
    public ListaUniverso lista() {
        var companhias = banco.query(
                "select * from companhia where no_universo order by denominacao_social, cnpj",
                (rs, i) -> companhia(rs));
        var ultimos = exercicios(
                """
            select distinct on (cl.cnpj) cl.* from dfp_camada_larga cl join companhia c using (cnpj)
            where c.no_universo order by cl.cnpj, cl.data_referencia desc, cl.versao desc
            """);
        var itens = companhias.stream()
                .map(c -> new ItemUniverso(
                        c,
                        ultimos.getOrDefault(c.cnpj(), List.of()).stream()
                                .findFirst()
                                .orElse(null)))
                .toList();
        int comDfp =
                (int) itens.stream().filter(i -> i.ultimoExercicio() != null).count();
        return new ListaUniverso(CRITERIO, itens.size(), comDfp, itens);
    }

    /** Série anual da companhia: por data de referência, a versão vigente, com as versões entregues ao lado. */
    public Optional<Detalhe> detalhe(String cnpjInformado) {
        var cnpj = Cnpj.normalizar(cnpjInformado);
        if (cnpj == null) throw new IllegalArgumentException("CNPJ inválido");
        var companhia = banco.query("select * from companhia where cnpj=?", (rs, i) -> companhia(rs), cnpj);
        if (companhia.isEmpty()) return Optional.empty();
        var exercicios = exercicios(
                """
            select distinct on (data_referencia) * from dfp_camada_larga where cnpj=?
            order by data_referencia, versao desc
            """,
                cnpj);
        // O índice pode trazer uma DFP de exercício ou versão ainda sem camada numérica aceita.
        var entregas = banco.query(
                """
            select data_referencia, versao, data_entrega, id_documento, link_documento
            from dfp_entrega where cnpj=? order by data_referencia desc, versao desc limit 1
            """,
                (rs, i) -> new EntregaIndexada(
                        rs.getObject("data_referencia", LocalDate.class),
                        rs.getInt("versao"),
                        rs.getObject("data_entrega", LocalDate.class),
                        rs.getLong("id_documento"),
                        rs.getString("link_documento")),
                cnpj);
        return Optional.of(new Detalhe(
                companhia.getFirst(),
                exercicios.getOrDefault(cnpj, List.of()),
                entregas.isEmpty() ? null : entregas.getFirst()));
    }

    /** As camadas devolvidas pela consulta, com números, cálculos e versões entregues, por CNPJ. */
    private Map<String, List<Exercicio>> exercicios(String consulta, Object... parametros) {
        record Camada(
                String cnpj,
                LocalDate referencia,
                int versao,
                String base,
                String motivoBase,
                String plano,
                String fonteUrl,
                String sha,
                OffsetDateTime coleta) {}
        var camadas = banco.query(
                consulta,
                (rs, i) -> new Camada(
                        rs.getString("cnpj"),
                        rs.getObject("data_referencia", LocalDate.class),
                        rs.getInt("versao"),
                        rs.getString("base"),
                        rs.getString("motivo_base"),
                        rs.getString("plano"),
                        rs.getString("fonte_url"),
                        rs.getString("arquivo_sha256"),
                        rs.getObject("coletado_em", OffsetDateTime.class)),
                parametros);
        if (camadas.isEmpty()) return Map.of();
        var cnpjs = camadas.stream().map(Camada::cnpj).distinct().toArray(String[]::new);
        var numeros = new HashMap<String, List<NumeroServido>>();
        banco.query(
                "select * from dfp_numero where cnpj = any(?) order by cnpj, data_referencia, versao",
                rs -> {
                    var chave = rs.getString("cnpj") + "|" + rs.getObject("data_referencia", LocalDate.class) + "|"
                            + rs.getInt("versao");
                    numeros.computeIfAbsent(chave, k -> new ArrayList<>()).add(numero(rs));
                },
                (Object) cnpjs);
        var entregas = new HashMap<String, List<VersaoEntregue>>();
        banco.query(
                "select * from dfp_entrega where cnpj = any(?) order by cnpj, data_referencia, versao",
                rs -> {
                    var chave = rs.getString("cnpj") + "|" + rs.getObject("data_referencia", LocalDate.class);
                    entregas.computeIfAbsent(chave, k -> new ArrayList<>())
                            .add(new VersaoEntregue(
                                    rs.getInt("versao"),
                                    rs.getObject("data_entrega", LocalDate.class),
                                    rs.getLong("id_documento"),
                                    rs.getString("link_documento")));
                },
                (Object) cnpjs);
        var resultado = new LinkedHashMap<String, List<Exercicio>>();
        for (var c : camadas) {
            var lista = new ArrayList<>(
                    numeros.getOrDefault(c.cnpj() + "|" + c.referencia() + "|" + c.versao(), List.of()));
            lista.sort(Comparator.comparing(n -> Indicador.valueOf(n.indicador())));
            var versoes = entregas.getOrDefault(c.cnpj() + "|" + c.referencia(), List.of());
            var vigente = versoes.stream()
                    .filter(v -> v.versao() == c.versao())
                    .findFirst()
                    .orElseThrow();
            resultado
                    .computeIfAbsent(c.cnpj(), k -> new ArrayList<>())
                    .add(new Exercicio(
                            c.referencia(),
                            c.versao(),
                            vigente.dataEntrega(),
                            vigente.idDocumento(),
                            vigente.linkDocumento(),
                            c.base(),
                            c.motivoBase(),
                            c.plano(),
                            c.fonteUrl(),
                            c.sha(),
                            c.coleta(),
                            List.copyOf(lista),
                            calculos(Plano.valueOf(c.plano()), lista),
                            versoes));
        }
        return resultado;
    }

    static List<CalculoServido> calculos(Plano plano, List<NumeroServido> numeros) {
        var valores = new EnumMap<Indicador, BigDecimal>(Indicador.class);
        for (var n : numeros) if (n.valorReais() != null) valores.put(Indicador.valueOf(n.indicador()), n.valorReais());
        var circulante = valores.get(Indicador.EMPRESTIMOS_CIRCULANTE);
        var naoCirculante = valores.get(Indicador.EMPRESTIMOS_NAO_CIRCULANTE);
        return List.of(
                servido(
                        "DIVIDA_BRUTA",
                        "Dívida bruta (cálculo)",
                        Calculos.dividaBruta(plano, circulante, naoCirculante)),
                servido(
                        "DIVIDA_LIQUIDA",
                        "Dívida líquida (cálculo)",
                        Calculos.dividaLiquida(
                                plano, circulante, naoCirculante, valores.get(Indicador.CAIXA_E_EQUIVALENTES))));
    }

    private static CalculoServido servido(String indicador, String rotulo, Calculo c) {
        return new CalculoServido(
                indicador, rotulo, true, c.situacao().name(), plano(c.valor()), c.formula(), c.motivo());
    }

    static NumeroServido numero(ResultSet rs) throws SQLException {
        var indicador = Indicador.valueOf(rs.getString("indicador"));
        var linha = rs.getInt("numero_linha");
        Integer linhaOuNulo = rs.wasNull() ? null : linha;
        var repetidas = (Integer[]) rs.getArray("linhas_repetidas").getArray();
        return new NumeroServido(
                indicador.name(),
                indicador.rotulo(),
                rs.getString("situacao"),
                plano(rs.getBigDecimal("valor_reais")),
                plano(rs.getBigDecimal("valor_informado")),
                rs.getString("escala"),
                indicador.demonstracao().nome(),
                rs.getString("codigo_conta"),
                rs.getString("descricao_conta"),
                rs.getString("arquivo_csv"),
                linhaOuNulo,
                List.of(repetidas),
                rs.getString("motivo"));
    }

    static Companhia companhia(ResultSet rs) throws SQLException {
        return new Companhia(
                rs.getString("cnpj"),
                rs.getString("codigo_cvm"),
                rs.getString("denominacao_social"),
                rs.getString("setor_atividade"),
                rs.getString("situacao"),
                rs.getString("categoria_registro"),
                rs.getString("tipo_mercado"),
                new Origem(
                        rs.getString("fonte_url"),
                        rs.getString("arquivo_csv"),
                        rs.getInt("numero_linha"),
                        rs.getString("arquivo_sha256"),
                        rs.getObject("coletado_em", OffsetDateTime.class)));
    }

    /** Sem zeros à direita e sem notação científica: 1223389000000, não 1.223389E+12 nem 1223389000000.0000000000. */
    static BigDecimal plano(BigDecimal v) {
        if (v == null) return null;
        var s = v.stripTrailingZeros();
        return s.scale() < 0 ? s.setScale(0) : s;
    }

    private static LocalDate data(Object valor) {
        return valor == null ? null : valor instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) valor;
    }
}
