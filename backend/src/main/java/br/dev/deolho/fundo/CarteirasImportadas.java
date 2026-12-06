package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.cda.TipoDeAtivo;
import br.dev.deolho.fundo.fundosnet.TipoColetado;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Leitura das carteiras (CDA) já importadas do Fundos.NET, no formato que a ficha do fundo mostra.
 *
 * <p>Três regras herdadas da conferência do Raio-X Patrimonial: todo número sai com o documento de onde veio
 * (id, link e SHA-256 do arquivo guardado); a competência da carteira é a da CDA e nunca se mistura com a do
 * informe mensal; o que o documento não traz sai {@code null}, não zero.
 *
 * <p>Uma competência pode ter mais de uma CDA aceita (reapresentação). Só a versão mais recente conhecida pode ser servida,
 * se ativa no Fundos.NET ({@code status = AC}) e aceita pelo importador. As outras aparecem em
 * {@link Resumo#outrasVersoes()}, para que a escolha fique visível em vez de silenciosa.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class CarteirasImportadas {
    /** Página de visualização do Fundos.NET; o arquivo guardado não é redistribuído (docs/fontes.md). */
    static final String VISUALIZAR = "https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=";

    private static final String DOCUMENTOS =
            """
            select id, competencia, data_entrega, versao, status, arquivo_sha256,
                   row_number() over (partition by competencia order by versao desc, data_entrega desc, id desc) as ordem
              from documento_fundosnet
             where cnpj_fundo = ? and tipo = ? and competencia is not null
            """;

    private static final String VIGENTES =
            """
            select d.*, c.gerado_em, c.patrimonio_liquido,
                   (select count(*) from posicao_cda p where p.documento_id = d.id
                       and p.dias_confidencialidade = 0) as posicoes,
                   exists(select 1 from posicao_cda p where p.documento_id = d.id
                       and p.dias_confidencialidade > 0) as tem_restritas
              from (%s) d join carteira_cda c
                on c.documento_id = d.id and c.competencia = d.competencia and c.cnpj_fundo = ?
             where d.ordem = 1 and d.status = 'AC'
            """
                    .formatted(DOCUMENTOS);

    private final JdbcTemplate banco;

    CarteirasImportadas(JdbcTemplate banco) {
        this.banco = banco;
    }

    public record Documento(
            long id,
            YearMonth competencia,
            LocalDate geradoEm,
            OffsetDateTime entregueEm,
            int versao,
            String status,
            String fonteUrl,
            String arquivoSha256) {}

    public record Resumo(
            Documento documento,
            BigDecimal patrimonioLiquido,
            int posicoes,
            List<Long> outrasVersoes,
            boolean temRestricoes) {}

    public record Verificacao(String regra, String gravidade, boolean aprovada, String detalhe) {}

    public record Parte(String cnpj, String nome) {}

    /** Campos do documento; nulos quando ele não os traz. {@code spread} nulo é cupom não informado, não zero. */
    public record Remuneracao(
            String tipo, String indexador, BigDecimal percentualIndexador, BigDecimal spread, BigDecimal taxa) {}

    /**
     * {@code COD_TP_ATIV} da CDA e o nome pela Tabela C da CVM ({@link TipoDeAtivo}); {@code nome} nulo quando o código
     * não está na tabela (quem mostra escreve o código, sem palpite).
     */
    public record TipoAtivo(int codigo, String nome) {}

    public record Posicao(
            int ordem,
            String bloco,
            TipoAtivo tipoAtivo,
            String caminhoXml,
            String descricao,
            Parte emissor,
            String cnpjFundoInvestido,
            LocalDate vencimento,
            Remuneracao remuneracao,
            BigDecimal quantidade,
            BigDecimal valor,
            String natureza,
            Integer diasConfidencialidade) {}

    public record Carteira(Resumo resumo, List<Verificacao> verificacoes, List<Posicao> posicoes) {}

    /** Uma carteira vigente por competência, da mais recente para a mais antiga. */
    public List<Resumo> vigentes(String cnpj) {
        return banco.query(
                VIGENTES + " order by d.competencia desc",
                (rs, n) -> resumo(rs, cnpj),
                cnpj,
                TipoColetado.CDA.rotulo(),
                cnpj);
    }

    /** Não troca a competência mais recente conhecida por uma anterior quando a atual está indisponível. */
    public Optional<Carteira> atual(String cnpj) {
        var datas = banco.queryForList(
                "select distinct competencia from (" + DOCUMENTOS + ") d order by competencia desc limit 1",
                LocalDate.class,
                cnpj,
                TipoColetado.CDA.rotulo());
        return datas.isEmpty() ? Optional.empty() : vigente(cnpj, YearMonth.from(datas.getFirst()));
    }

    public Optional<Carteira> vigente(String cnpj, YearMonth competencia) {
        var resumos = banco.query(
                VIGENTES + " and d.competencia = ?",
                (rs, n) -> resumo(rs, cnpj),
                cnpj,
                TipoColetado.CDA.rotulo(),
                cnpj,
                competencia.atDay(1));
        if (resumos.isEmpty()) return Optional.empty();
        var resumo = resumos.getFirst();
        long id = resumo.documento().id();
        var verificacoes = banco.query(
                """
                select regra, gravidade, aprovada, detalhe from verificacao_documento
                 where documento_id = ? order by gravidade, regra
                """,
                (rs, n) -> new Verificacao(rs.getString(1), rs.getString(2), rs.getBoolean(3), rs.getString(4)),
                id);
        var posicoes = banco.query(
                """
                select * from posicao_cda where documento_id = ? and dias_confidencialidade = 0 order by ordem
                """,
                (rs, n) -> posicao(rs),
                id);
        return Optional.of(new Carteira(resumo, verificacoes, posicoes));
    }

    private Resumo resumo(ResultSet rs, String cnpj) throws SQLException {
        var competencia = YearMonth.from(rs.getObject("competencia", LocalDate.class));
        long id = rs.getLong("id");
        var documento = new Documento(
                id,
                competencia,
                rs.getObject("gerado_em", LocalDate.class),
                rs.getObject("data_entrega", OffsetDateTime.class),
                rs.getInt("versao"),
                rs.getString("status"),
                VISUALIZAR + id,
                rs.getString("arquivo_sha256"));
        var outras = banco.queryForList(
                "select id from (" + DOCUMENTOS + ") v where competencia = ? and id <> ? order by id",
                Long.class,
                cnpj,
                TipoColetado.CDA.rotulo(),
                competencia.atDay(1),
                id);
        return new Resumo(
                documento,
                rs.getBigDecimal("patrimonio_liquido"),
                rs.getInt("posicoes"),
                outras,
                rs.getBoolean("tem_restritas"));
    }

    private static Posicao posicao(ResultSet rs) throws SQLException {
        var emissorCnpj = rs.getString("emissor_cnpj");
        var tipo = rs.getString("remuneracao");
        var codigoTipoAtivo = rs.getObject("codigo_tipo_ativo", Integer.class);
        return new Posicao(
                rs.getInt("ordem"),
                rs.getString("bloco"),
                codigoTipoAtivo == null
                        ? null
                        : new TipoAtivo(
                                codigoTipoAtivo,
                                TipoDeAtivo.nome(codigoTipoAtivo).orElse(null)),
                rs.getString("caminho_xml"),
                rs.getString("descricao"),
                emissorCnpj == null && rs.getString("emissor_nome") == null
                        ? null
                        : new Parte(emissorCnpj, rs.getString("emissor_nome")),
                rs.getString("cnpj_fundo_investido"),
                rs.getObject("vencimento", LocalDate.class),
                tipo == null
                        ? null
                        : new Remuneracao(
                                tipo,
                                rs.getString("indexador"),
                                rs.getBigDecimal("percentual_indexador"),
                                rs.getBigDecimal("spread"),
                                rs.getBigDecimal("taxa_pre")),
                rs.getBigDecimal("quantidade"),
                rs.getBigDecimal("valor"),
                rs.getString("natureza"),
                rs.getObject("dias_confidencialidade", Integer.class));
    }
}
