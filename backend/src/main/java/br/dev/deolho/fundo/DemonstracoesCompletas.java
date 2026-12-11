package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.Formulario;
import br.dev.deolho.fundo.companhia.demonstracoes.CamadaFunda;
import br.dev.deolho.fundo.companhia.demonstracoes.Coluna;
import br.dev.deolho.fundo.companhia.demonstracoes.Leituras;
import br.dev.deolho.fundo.companhia.demonstracoes.Publicacao;
import br.dev.deolho.fundo.companhia.demonstracoes.Quadro;
import br.dev.deolho.fundo.companhia.demonstracoes.Reapresentacoes;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava e serve as demonstrações completas da camada funda Itaúsa (docs/itausa-demonstracoes.md).
 *
 * <p>Gravação: cada versão do índice entra uma vez (a mesma versão com outra data, documento ou link faz a importação
 * falhar); as contas de uma versão entram uma vez (a mesma versão com outro conteúdo faz a importação falhar, sem
 * sobrescrever); uma versão já com contas não as perde quando um arquivo mais novo da CVM deixa de trazê-las.
 *
 * <p>Consulta: as duas leituras de {@link Leituras} (última versão; como divulgado na data de corte), com a origem de
 * cada conta e, ao lado, o valor das outras publicações do mesmo período quando ele é diferente.
 */
@Service
class DemonstracoesCompletas {
    static final String RECURSO_CAMADA_FUNDA = "/itausa/camada-funda.json";
    static final String UNIDADE = "BRL";

    private final JdbcTemplate banco;
    private final CamadaFunda camada;

    DemonstracoesCompletas(JdbcTemplate banco) {
        this.banco = banco;
        this.camada = carregarCamadaFunda();
    }

    static CamadaFunda carregarCamadaFunda() {
        try (var in = DemonstracoesCompletas.class.getResourceAsStream(RECURSO_CAMADA_FUNDA)) {
            Objects.requireNonNull(in, RECURSO_CAMADA_FUNDA);
            return CamadaFunda.ler(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    CamadaFunda camadaFunda() {
        return camada;
    }

    Set<String> cnpjs() {
        return camada.cnpjsComDemonstracoes();
    }

    // ---------------------------------------------------------------------------------------------------- gravação

    record Resumo(int entregasNovas, int versoesComContasNovas, int contasNovas) {}

    @Transactional
    public Resumo gravar(DemonstracoesCvm.Lote lote) {
        var coleta = lote.coleta().atOffset(ZoneOffset.UTC);
        var fonte = lote.fonte().toString();
        var formulario = lote.formulario().name();
        int entregasNovas = 0;
        for (var e : lote.entregas()) {
            var atual = banco.queryForList(
                    "select id_documento, data_entrega, link_documento from demonstracao_entrega"
                            + " where formulario=? and cnpj=? and data_referencia=? and versao=?",
                    formulario,
                    e.cnpj(),
                    e.dataReferencia(),
                    e.versao());
            if (!atual.isEmpty()) {
                var a = atual.getFirst();
                if (((Number) a.get("id_documento")).longValue() != e.idDocumento()
                        || !e.dataEntrega().equals(data(a.get("data_entrega")))
                        || !e.linkDocumento().equals(a.get("link_documento")))
                    throw new IllegalStateException(
                            "Entrega existente com dados diferentes: " + formulario + " " + e.chave());
                continue;
            }
            banco.update(
                    """
                insert into demonstracao_entrega(formulario,cnpj,data_referencia,versao,denominacao_informada,
                    codigo_cvm,id_documento,data_entrega,link_documento,fonte_url,arquivo_csv,numero_linha,
                    arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    formulario,
                    e.cnpj(),
                    e.dataReferencia(),
                    e.versao(),
                    e.denominacao(),
                    e.codigoCvm(),
                    e.idDocumento(),
                    e.dataEntrega(),
                    e.linkDocumento(),
                    fonte,
                    e.arquivo(),
                    e.linha(),
                    lote.sha256(),
                    coleta);
            entregasNovas++;
        }
        int versoesNovas = 0;
        int contasNovas = 0;
        for (var d : lote.documentos()) {
            var e = d.entrega();
            var atual = banco.queryForList(
                    "select conteudo_sha256 from demonstracao_entrega"
                            + " where formulario=? and cnpj=? and data_referencia=? and versao=?",
                    String.class,
                    formulario,
                    e.cnpj(),
                    e.dataReferencia(),
                    e.versao());
            if (atual.isEmpty()) throw new IllegalStateException("Versão sem entrega gravada: " + e.chave());
            if (atual.getFirst() != null) {
                if (!atual.getFirst().equals(d.conteudoSha256()))
                    throw new IllegalStateException("Versão existente com contas diferentes: " + formulario + " "
                            + e.chave() + " (a versão gravada não é sobrescrita)");
                continue;
            }
            banco.update(
                    """
                update demonstracao_entrega set conteudo_sha256=?, conteudo_fonte_url=?, conteudo_arquivo_sha256=?,
                    conteudo_coletado_em=?, contas=?
                where formulario=? and cnpj=? and data_referencia=? and versao=?
                """,
                    d.conteudoSha256(),
                    fonte,
                    lote.sha256(),
                    coleta,
                    d.contas().size(),
                    formulario,
                    e.cnpj(),
                    e.dataReferencia(),
                    e.versao());
            var linhas = new ArrayList<Object[]>(d.contas().size());
            for (var c : d.contas())
                linhas.add(new Object[] {
                    formulario,
                    c.cnpj(),
                    c.dataReferencia(),
                    c.versao(),
                    c.quadro().name(),
                    c.base().name(),
                    c.coluna().name(),
                    c.inicio(),
                    c.fim(),
                    c.colunaDf(),
                    c.codigo(),
                    c.descricao(),
                    c.contaFixa(),
                    c.valor(),
                    c.escala().name(),
                    c.valorEmReais(),
                    c.arquivo(),
                    c.linha()
                });
            banco.batchUpdate(
                    """
                insert into demonstracao_conta(formulario,cnpj,data_referencia,versao,demonstracao,escopo,coluna,
                    inicio_periodo,fim_periodo,coluna_df,codigo_conta,descricao_conta,conta_fixa,valor_informado,
                    escala,valor_reais,arquivo_csv,numero_linha)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    linhas);
            versoesNovas++;
            contasNovas += linhas.size();
        }
        return new Resumo(entregasNovas, versoesNovas, contasNovas);
    }

    private static LocalDate data(Object valor) {
        return valor instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) valor;
    }

    // ----------------------------------------------------------------------------------------------------- consulta

    /** A sociedade da camada funda, como a lista versionada a descreve. */
    public record Sociedade(
            String cnpj,
            String nome,
            String papel,
            BigDecimal participacaoFre,
            String codigoCvm,
            String registroCvm,
            String lacuna) {}

    /**
     * De onde saiu um número: o CSV e a linha física, a versão e o número do documento na CVM, a data de entrega, o
     * SHA-256 do ZIP lido, o link do documento ({@code url}) e o ZIP de dados abertos ({@code fonteUrl}).
     */
    public record Origem(
            String arquivo,
            int linha,
            int versao,
            long documento,
            LocalDate entregaEm,
            String sha256,
            String url,
            String fonteUrl,
            OffsetDateTime coletadoEm,
            String formulario,
            LocalDate dataReferenciaDocumento,
            String coluna) {}

    /** Uma publicação do período. {@code contas} é nulo quando os dados abertos não trazem as contas da versão. */
    public record Versao(
            String formulario,
            LocalDate dataReferenciaDocumento,
            int versao,
            long documento,
            LocalDate entregaEm,
            String url,
            String coluna,
            boolean conteudoPublicado,
            Integer contas,
            boolean selecionada) {}

    /** O valor de uma outra publicação do período, quando diferente do da versão selecionada. */
    public record OutroValor(BigDecimal valor, String descricao, Origem origem) {}

    public record Conta(
            String codigo,
            String descricao,
            boolean contaFixa,
            String colunaDf,
            LocalDate inicio,
            LocalDate fim,
            BigDecimal valor,
            String unidade,
            BigDecimal valorInformado,
            String escala,
            String estado,
            Origem origem,
            List<OutroValor> outrasVersoes) {}

    public record Resposta(
            Sociedade companhia,
            String demonstracao,
            String nomeDemonstracao,
            String escopo,
            LocalDate periodo,
            LocalDate corte,
            String leitura,
            String criterio,
            String estado,
            String motivo,
            List<LocalDate> periodosDisponiveis,
            List<Versao> versoes,
            List<String> avisos,
            List<Conta> contas) {}

    static final String CRITERIO_ULTIMA = "Última versão: a publicação mais recente do período, por data de entrega na"
            + " CVM (reapresentação incluída: a coluna comparativa de um documento posterior também é publicação do"
            + " período). As outras publicações aparecem em 'versoes' e, quando o valor de uma conta difere, em"
            + " 'outrasVersoes' da conta.";
    static final String CRITERIO_CORTE = "Como divulgado na época: a publicação mais recente do período entre as"
            + " entregues até a data de corte, inclusive. Contam as versões do próprio período (com ou sem contas nos"
            + " dados abertos) e as colunas comparativas com contas de documentos posteriores. Uma versão sem contas de"
            + " um documento posterior, que pelo padrão dos documentos traria o período como comparativo, aparece em"
            + " 'versoes' e em 'avisos', mas não é selecionada: os valores dela não são conhecidos. Documento entregue"
            + " depois do corte não entra na resposta.";

    private record ChavePublicacao(String formulario, LocalDate dataReferencia, int versao) {}

    private record Linha(Conta conta, ChavePublicacao publicacao, Reapresentacoes.ChaveConta chave) {}

    /** Vazio se o CNPJ não é da camada funda; CNPJ inválido: {@code IllegalArgumentException}. */
    public Optional<Resposta> consultar(
            String cnpjInformado, Quadro quadro, Base escopo, LocalDate periodo, LocalDate corte) {
        var entidade = camada.entidade(cnpjInformado);
        if (entidade.isEmpty()) return Optional.empty();
        var e = entidade.get();
        var sociedade = new Sociedade(
                e.cnpj(), e.nome(), e.papel().name(), e.participacaoFre(), e.codigoCvm(), e.registroCvm(), e.lacuna());
        var leitura = corte == null ? "ultima-versao" : "vigente-no-corte";
        var criterio = corte == null ? CRITERIO_ULTIMA : CRITERIO_CORTE;
        var escopoTexto = escopo.sufixo();
        if (!e.temDemonstracoes())
            return Optional.of(new Resposta(
                    sociedade,
                    quadro.name(),
                    quadro.nome(),
                    escopoTexto,
                    periodo,
                    corte,
                    leitura,
                    criterio,
                    "nao-localizado",
                    e.lacuna(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of()));
        var cnpj = e.cnpj();
        var urls = new HashMap<ChavePublicacao, String>();
        // contas de cada publicação em cada período: a mesma versão traz o período dela e o comparativo
        var contagem = new HashMap<Map.Entry<ChavePublicacao, LocalDate>, Integer>();
        var coberturas = banco.query(
                """
            select e.formulario, e.data_referencia, e.versao, e.id_documento, e.data_entrega, e.link_documento,
                c.coluna, c.fim_periodo, count(*) as contas
            from demonstracao_conta c
            join demonstracao_entrega e using (formulario, cnpj, data_referencia, versao)
            where c.cnpj=? and c.demonstracao=? and c.escopo=?
            group by e.formulario, e.data_referencia, e.versao, e.id_documento, e.data_entrega, e.link_documento,
                c.coluna, c.fim_periodo
            """,
                (rs, i) -> {
                    var p = publicacao(rs, Coluna.valueOf(rs.getString("coluna")), true);
                    var k = chave(rs);
                    var fim = rs.getObject("fim_periodo", LocalDate.class);
                    urls.put(k, rs.getString("link_documento"));
                    contagem.put(Map.entry(k, fim), rs.getInt("contas"));
                    return new Leituras.Cobertura(p, fim);
                },
                cnpj,
                quadro.name(),
                escopo.name());
        var semConteudo = banco.query(
                """
            select formulario, data_referencia, versao, id_documento, data_entrega, link_documento
            from demonstracao_entrega where cnpj=? and conteudo_sha256 is null
            """,
                (rs, i) -> {
                    urls.put(chave(rs), rs.getString("link_documento"));
                    return publicacao(rs, Coluna.ULTIMO, false);
                },
                cnpj);
        var consulta = Leituras.consultar(coberturas, semConteudo, periodo, corte);
        var selecionada = consulta.selecionada();
        var versoes = new ArrayList<Versao>();
        for (var p : consulta.versoes()) {
            var k = new ChavePublicacao(p.formulario().name(), p.dataReferenciaDocumento(), p.versao());
            versoes.add(new Versao(
                    p.formulario().name(),
                    p.dataReferenciaDocumento(),
                    p.versao(),
                    p.idDocumento(),
                    p.entrega(),
                    urls.get(k),
                    p.coluna().name(),
                    p.conteudoPublicado(),
                    p.conteudoPublicado() ? contagem.get(Map.entry(k, consulta.periodo())) : null,
                    p.equals(selecionada)));
        }
        var avisos = new ArrayList<String>();
        for (var p : consulta.posterioresSemContas()) {
            var k = new ChavePublicacao(p.formulario().name(), p.dataReferenciaDocumento(), p.versao());
            versoes.add(new Versao(
                    p.formulario().name(),
                    p.dataReferenciaDocumento(),
                    p.versao(),
                    p.idDocumento(),
                    p.entrega(),
                    urls.get(k),
                    Coluna.PENULTIMO.name(),
                    false,
                    null,
                    false));
            var br = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
            avisos.add(
                    "A " + p.formulario() + " de " + p.dataReferenciaDocumento().format(br) + ", versão "
                            + p.versao() + " (documento " + p.idDocumento() + ", entregue em "
                            + p.entrega().format(br)
                            + "), é posterior à versão selecionada e, pelo padrão dos documentos, traria este período como"
                            + " comparativo. As contas dela não estão nos arquivos de dados abertos lidos, por isso não se sabe"
                            + " se o período foi reapresentado nela. A versão selecionada é a mais recente com valores"
                            + " conhecidos.");
        }
        String estado;
        String motivo = null;
        List<Conta> contas = List.of();
        if (selecionada == null) {
            estado = "nao-localizado";
            motivo = consulta.periodo() == null
                    ? "Nenhum documento com esta demonstração neste escopo"
                            + (corte == null ? "." : " entregue até a data de corte.")
                    : "Nenhum documento com esta demonstração neste escopo para o período"
                            + (corte == null ? "." : " entregue até a data de corte.");
        } else if (!selecionada.conteudoPublicado()) {
            estado = "nao-localizado";
            motivo = "A versão vigente (" + selecionada.formulario() + " " + selecionada.dataReferenciaDocumento()
                    + " v" + selecionada.versao() + ", entregue em " + selecionada.entrega()
                    + ") está no índice da CVM, mas as contas dela não estão nos arquivos de dados abertos lidos: a CVM"
                    + " publica nos CSVs só as contas da versão mais recente de cada documento. Nenhum valor de outra"
                    + " versão é posto no lugar.";
        } else {
            estado = "informado";
            contas = contas(cnpj, quadro, escopo, consulta, corte);
        }
        return Optional.of(new Resposta(
                sociedade,
                quadro.name(),
                quadro.nome(),
                escopoTexto,
                consulta.periodo(),
                corte,
                leitura,
                criterio,
                estado,
                motivo,
                consulta.periodosDisponiveis(),
                List.copyOf(versoes),
                List.copyOf(avisos),
                contas));
    }

    private List<Conta> contas(String cnpj, Quadro quadro, Base escopo, Leituras.Consulta consulta, LocalDate corte) {
        var sel = consulta.selecionada();
        var selecionada = new ChavePublicacao(sel.formulario().name(), sel.dataReferenciaDocumento(), sel.versao());
        var porPublicacao = new LinkedHashMap<ChavePublicacao, List<Linha>>();
        banco.query(
                """
            select c.*, e.id_documento, e.data_entrega, e.link_documento, e.conteudo_fonte_url,
                e.conteudo_arquivo_sha256, e.conteudo_coletado_em
            from demonstracao_conta c
            join demonstracao_entrega e using (formulario, cnpj, data_referencia, versao)
            where c.cnpj=? and c.demonstracao=? and c.escopo=? and c.fim_periodo=?
                and (cast(? as date) is null or e.data_entrega <= cast(? as date))
            order by e.data_entrega, e.id_documento, c.versao, c.numero_linha
            """,
                rs -> {
                    var k = chave(rs);
                    var conta = conta(rs);
                    var chaveConta = new Reapresentacoes.ChaveConta(
                            conta.codigo(), conta.colunaDf(), conta.inicio(), conta.fim());
                    porPublicacao.computeIfAbsent(k, x -> new ArrayList<>()).add(new Linha(conta, k, chaveConta));
                },
                cnpj,
                quadro.name(),
                escopo.name(),
                consulta.periodo(),
                corte,
                corte);
        var daSelecionada = porPublicacao.getOrDefault(selecionada, List.of());
        var divergencias = new ArrayList<Linha>();
        for (var p : porPublicacao.entrySet())
            if (!p.getKey().equals(selecionada))
                divergencias.addAll(
                        Reapresentacoes.divergentes(daSelecionada, p.getValue(), Linha::chave, l -> l.conta()
                                .valor()));
        var porConta = Reapresentacoes.porConta(divergencias, Linha::chave);
        var contas = new ArrayList<Conta>(daSelecionada.size());
        for (var l : daSelecionada) {
            var outras = new ArrayList<OutroValor>();
            for (var d : porConta.getOrDefault(l.chave(), List.of()))
                outras.add(new OutroValor(
                        d.conta().valor(), d.conta().descricao(), d.conta().origem()));
            var c = l.conta();
            contas.add(new Conta(
                    c.codigo(),
                    c.descricao(),
                    c.contaFixa(),
                    c.colunaDf(),
                    c.inicio(),
                    c.fim(),
                    c.valor(),
                    c.unidade(),
                    c.valorInformado(),
                    c.escala(),
                    c.estado(),
                    c.origem(),
                    List.copyOf(outras)));
        }
        return List.copyOf(contas);
    }

    private static ChavePublicacao chave(ResultSet rs) throws SQLException {
        return new ChavePublicacao(
                rs.getString("formulario"), rs.getObject("data_referencia", LocalDate.class), rs.getInt("versao"));
    }

    private static Publicacao publicacao(ResultSet rs, Coluna coluna, boolean conteudo) throws SQLException {
        return new Publicacao(
                Formulario.valueOf(rs.getString("formulario")),
                rs.getObject("data_referencia", LocalDate.class),
                rs.getInt("versao"),
                rs.getLong("id_documento"),
                rs.getObject("data_entrega", LocalDate.class),
                coluna,
                conteudo);
    }

    private static Conta conta(ResultSet rs) throws SQLException {
        var origem = new Origem(
                rs.getString("arquivo_csv"),
                rs.getInt("numero_linha"),
                rs.getInt("versao"),
                rs.getLong("id_documento"),
                rs.getObject("data_entrega", LocalDate.class),
                rs.getString("conteudo_arquivo_sha256"),
                rs.getString("link_documento"),
                rs.getString("conteudo_fonte_url"),
                rs.getObject("conteudo_coletado_em", OffsetDateTime.class),
                rs.getString("formulario"),
                rs.getObject("data_referencia", LocalDate.class),
                rs.getString("coluna"));
        return new Conta(
                rs.getString("codigo_conta"),
                rs.getString("descricao_conta"),
                rs.getBoolean("conta_fixa"),
                rs.getString("coluna_df"),
                rs.getObject("inicio_periodo", LocalDate.class),
                rs.getObject("fim_periodo", LocalDate.class),
                Companhias.plano(rs.getBigDecimal("valor_reais")),
                UNIDADE,
                Companhias.plano(rs.getBigDecimal("valor_informado")),
                rs.getString("escala"),
                "informado",
                origem,
                List.of());
    }
}
