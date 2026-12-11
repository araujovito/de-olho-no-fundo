package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.Cnpj;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * O que as três rotas do FRE têm em comum: a companhia, as versões entregues, a versão vigente e o formato de cada
 * número ({@code valor, unidade, estado, origem}), o mesmo da camada larga e do contrato de docs/ROTEIRO-itausa.md.
 */
@Component
class FreServido {
    static final String ESTADO_INFORMADO = "informado";
    static final String ESTADO_CALCULADO = "calculado";
    static final String ESTADO_NAO_LOCALIZADO = "nao-localizado";

    private final JdbcTemplate banco;

    FreServido(JdbcTemplate banco) {
        this.banco = banco;
    }

    /**
     * De onde saiu um número: o CSV e a linha, a versão e o documento do FRE, a data de entrega, o SHA-256 do ZIP anual
     * da CVM e o link do documento na CVM ({@code url}). Numa soma de pessoas físicas, {@code linhas} lista todas as
     * linhas somadas ({@code linha} é a primeira); fora disso é nulo. O endereço do ZIP e a data da coleta estão na
     * {@link Versao} do documento.
     */
    public record Origem(
            String arquivo,
            int linha,
            @JsonInclude(JsonInclude.Include.NON_NULL) List<Integer> linhas,
            int versao,
            long documento,
            LocalDate entregaEm,
            String sha256,
            String url) {}

    /**
     * Um número. Informado: como veio no CSV (com as casas decimais do arquivo), com origem. Calculado: com a fórmula,
     * sem origem própria (a origem está em cada parcela). Ausente: valor nulo e estado {@code nao-localizado}.
     */
    public record Numero(BigDecimal valor, String unidade, String estado, Origem origem, String formula) {}

    public record Companhia(
            String cnpj, String nome, String codigoCvm, boolean noUniverso, boolean camadaFundaItausa) {}

    /**
     * Uma versão entregue do FRE; {@code comConteudo} diz se as tabelas dela foram importadas. {@code fonte} é o ZIP
     * anual da CVM de onde ela foi lida, e {@code coletadoEm}, quando.
     */
    public record Versao(
            LocalDate dataReferencia,
            int versao,
            long documento,
            LocalDate entregaEm,
            String url,
            boolean comConteudo,
            String fonte,
            OffsetDateTime coletadoEm) {}

    /** Dados de um documento com conteúdo, para montar a origem dos números dele. */
    record Documento(
            long id,
            String cnpj,
            String denominacao,
            LocalDate dataReferencia,
            int versao,
            LocalDate entregaEm,
            String link,
            String fonte,
            String sha256,
            OffsetDateTime coletadoEm) {

        Origem origem(String arquivo, int linha) {
            return new Origem(arquivo, linha, null, versao, id, entregaEm, sha256, link);
        }

        /** Origem de uma soma: todas as linhas; com uma linha só, igual à de uma linha. */
        Origem origem(String arquivo, List<Integer> linhas) {
            if (linhas.size() == 1) return origem(arquivo, linhas.getFirst());
            return new Origem(arquivo, linhas.getFirst(), List.copyOf(linhas), versao, id, entregaEm, sha256, link);
        }

        Versao comoVersao() {
            return new Versao(dataReferencia, versao, id, entregaEm, link, true, fonte, coletadoEm);
        }
    }

    static Numero informado(BigDecimal valor, String unidade, Origem origem) {
        if (valor == null) return new Numero(null, unidade, ESTADO_NAO_LOCALIZADO, origem, null);
        return new Numero(valor, unidade, ESTADO_INFORMADO, origem, null);
    }

    static Numero calculado(BigDecimal valor, String unidade, String formula) {
        return calculado(valor, unidade, formula, null);
    }

    /** Valor derivado que ainda aponta para as linhas de onde saiu (uma soma de linhas do mesmo arquivo, por exemplo). */
    static Numero calculado(BigDecimal valor, String unidade, String formula, Origem origem) {
        return new Numero(
                valor == null ? null : limpo(valor),
                unidade,
                valor == null ? ESTADO_NAO_LOCALIZADO : ESTADO_CALCULADO,
                origem,
                formula);
    }

    /** Sem zeros à direita e sem notação científica (100, e não 1E+2). */
    static BigDecimal limpo(BigDecimal v) {
        var s = v.stripTrailingZeros();
        return s.scale() < 0 ? s.setScale(0) : s;
    }

    /** Percentual escrito como no texto em português: vírgula decimal, sem zeros à direita. */
    static String texto(BigDecimal v) {
        return v == null ? "ausente" : limpo(v).toPlainString().replace('.', ',') + "%";
    }

    /** CNPJ com ou sem pontuação; inválido: exceção (a API responde 400). */
    static String cnpj(String informado) {
        var cnpj = Cnpj.normalizar(informado);
        if (cnpj == null) throw new IllegalArgumentException("CNPJ inválido");
        return cnpj;
    }

    /** A companhia, se ela tem ao menos uma entrega do FRE importada. */
    Optional<Companhia> companhia(String cnpj) {
        var linhas = banco.query(
                """
            select e.cnpj, e.denominacao_informada, e.codigo_cvm,
                coalesce((select c.no_universo from companhia c where c.cnpj = e.cnpj), false) as no_universo,
                exists (select 1 from fre_documento d join fre_entrega x using (id_documento)
                    where x.cnpj = e.cnpj and d.camada <> 'UNIVERSO') as camada_funda
            from fre_entrega e where e.cnpj=?
            order by e.data_referencia desc, e.versao desc, e.data_entrega desc, e.id_documento desc limit 1
            """,
                (rs, i) -> new Companhia(
                        rs.getString("cnpj"),
                        rs.getString("denominacao_informada"),
                        rs.getString("codigo_cvm"),
                        rs.getBoolean("no_universo"),
                        rs.getBoolean("camada_funda")),
                cnpj);
        return linhas.stream().findFirst();
    }

    /** Todas as versões entregues da companhia, da mais antiga para a mais recente. */
    List<Versao> versoes(String cnpj) {
        return banco.query(
                """
            select e.*, (d.id_documento is not null) as com_conteudo
            from fre_entrega e left join fre_documento d using (id_documento)
            where e.cnpj=? order by e.data_referencia, e.versao, e.data_entrega, e.id_documento
            """,
                (rs, i) -> new Versao(
                        rs.getObject("data_referencia", LocalDate.class),
                        rs.getInt("versao"),
                        rs.getLong("id_documento"),
                        rs.getObject("data_entrega", LocalDate.class),
                        rs.getString("link_documento"),
                        rs.getBoolean("com_conteudo"),
                        rs.getString("fonte_url"),
                        rs.getObject("coletado_em", OffsetDateTime.class)),
                cnpj);
    }

    /**
     * Os documentos com conteúdo da companhia, do mais antigo para o mais recente: data de referência, versão, data
     * de entrega e documento, nessa ordem. O último é o vigente.
     */
    List<Documento> documentos(String cnpj) {
        return banco.query(
                """
            select e.*, d.fonte_url as doc_fonte, d.arquivo_sha256 as doc_sha256, d.coletado_em as doc_coleta
            from fre_documento d join fre_entrega e using (id_documento)
            where e.cnpj=? order by e.data_referencia, e.versao, e.data_entrega, e.id_documento
            """,
                (rs, i) -> documento(rs),
                cnpj);
    }

    /** O documento vigente de cada companhia pedida (o último na ordem de {@link #documentos}). */
    Map<String, Documento> vigentes(List<String> cnpjs) {
        if (cnpjs.isEmpty()) return Map.of();
        var lista = banco.query(
                """
            select distinct on (e.cnpj) e.*, d.fonte_url as doc_fonte, d.arquivo_sha256 as doc_sha256,
                d.coletado_em as doc_coleta
            from fre_documento d join fre_entrega e using (id_documento)
            where e.cnpj = any(?)
            order by e.cnpj, e.data_referencia desc, e.versao desc, e.data_entrega desc, e.id_documento desc
            """,
                (rs, i) -> documento(rs),
                (Object) cnpjs.toArray(String[]::new));
        var mapa = new LinkedHashMap<String, Documento>();
        for (var d : lista) mapa.put(d.cnpj(), d);
        return mapa;
    }

    static Documento documento(ResultSet rs) throws SQLException {
        return new Documento(
                rs.getLong("id_documento"),
                rs.getString("cnpj"),
                rs.getString("denominacao_informada"),
                rs.getObject("data_referencia", LocalDate.class),
                rs.getInt("versao"),
                rs.getObject("data_entrega", LocalDate.class),
                rs.getString("link_documento"),
                rs.getString("doc_fonte"),
                rs.getString("doc_sha256"),
                rs.getObject("doc_coleta", OffsetDateTime.class));
    }
}
