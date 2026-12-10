package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.governanca.Adocao;
import br.dev.deolho.fundo.companhia.governanca.AgregadorVlmo;
import br.dev.deolho.fundo.companhia.governanca.Chave;
import br.dev.deolho.fundo.companhia.governanca.Classes;
import br.dev.deolho.fundo.companhia.governanca.ConferenciaRemuneracao;
import br.dev.deolho.fundo.companhia.governanca.Escopo;
import br.dev.deolho.fundo.companhia.governanca.Formulario;
import br.dev.deolho.fundo.companhia.governanca.GrupoVlmo;
import br.dev.deolho.fundo.companhia.governanca.MovimentoVlmo;
import br.dev.deolho.fundo.companhia.governanca.PraticaCgvn;
import br.dev.deolho.fundo.companhia.governanca.RemuneracaoOrgao;
import br.dev.deolho.fundo.companhia.governanca.ResumoCgvn;
import br.dev.deolho.fundo.companhia.governanca.ValorMobiliario;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Monta a resposta de {@code GET /api/companhias/{cnpj}/governanca} a partir do que {@link Governanca} gravou.
 *
 * <p>Cada número segue o contrato do roteiro (docs/ROTEIRO-itausa.md, seção 3): {@code valor}, {@code unidade},
 * {@code estado} ({@code informado}, {@code calculado}, {@code nao-se-aplica} ou {@code nao-localizado}) e
 * {@code origem} (arquivo, linha, versão, documento, data de entrega, SHA-256 do ZIP e link do documento na CVM).
 * Ausente nunca vira zero: sem valor, o número vem com {@code valor} nulo, o estado e o motivo.
 */
@Service
class GovernancaServida {
    static final String CRITERIO_ESCOPO = "Camada funda da Itaúsa: a holding e as investidas em que ela declara"
            + " participação no FRE (versão 2, documento 159348, entregue em 03/07/2026) que têm registro na CVM."
            + " A lista e o motivo de cada entrada estão em backend/src/main/resources/" + Escopo.RECURSO + ".";
    static final String CRITERIO_PARTES = "Transações com partes relacionadas do FRE mais recente com detalhe nos dados"
            + " abertos. O nome da parte aparece só quando tem marca de pessoa jurídica (S.A., Ltda., Fundação, Banco,"
            + " Fundo e outras) e não veio marcado como pessoa física; senão fica omitido, com os textos livres da"
            + " linha. Pessoa física nunca aparece pelo nome; CPF não é lido.";
    static final String CRITERIO_VLMO = "VLMO consolidado (valores mobiliários detidos e negociados por controladores,"
            + " conselhos, diretoria e órgãos estatutários), somado por mês, tipo de cargo, empresa e classe. O arquivo"
            + " da CVM já vem por tipo de cargo, sem nome de pessoa; descrição, intermediário, data e preço de cada"
            + " linha são descartados na leitura. Saldo final é cálculo: saldo inicial + créditos − débitos."
            + " Os meses mais recentes (padrão 3; parâmetro meses, de 1 a 24), na versão mais recente de cada mês."
            + " A comparação entre um mês e o seguinte usa todos os meses importados.";
    static final String CRITERIO_RECOMPRAS = "Programas de recompra de ações como a CVM os lista"
            + " (cia_aberta_recompra_acoes), do mais recente para o mais antigo pela data de deliberação. O arquivo não"
            + " tem versão nem link de documento; a origem é o arquivo, a linha e o SHA-256 do ZIP lido.";
    static final int MESES_VLMO_PADRAO = 3;
    static final int MESES_VLMO_MAXIMO = 24;

    private final JdbcTemplate banco;
    private final Governanca governanca;

    GovernancaServida(JdbcTemplate banco, Governanca governanca) {
        this.banco = banco;
        this.governanca = governanca;
    }

    // ---- contrato dos números ----

    /**
     * De onde o número saiu. {@code url} é o link do documento na CVM; no arquivo de recompras, que não tem documento,
     * é a URL do ZIP. {@code linhas} só aparece em soma ou cálculo de várias linhas. Campos sem valor não vão no JSON.
     * A URL do ZIP e a data da coleta de cada documento estão uma vez em {@code documentos}.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Origem(
            String arquivo,
            Integer linha,
            List<Integer> linhas,
            Integer versao,
            String documento,
            LocalDate entregaEm,
            String sha256,
            String url) {}

    /** {@code valor} nulo vai no JSON (ausente não some); {@code informado} e {@code motivo} só quando existem. */
    record Numero(
            BigDecimal valor,
            String unidade,
            String estado,
            Origem origem,
            @JsonInclude(JsonInclude.Include.NON_NULL) String informado,
            @JsonInclude(JsonInclude.Include.NON_NULL) String motivo) {
        static Numero informado(BigDecimal valor, String unidade, Origem origem) {
            return valor == null
                    ? new Numero(null, unidade, "nao-localizado", origem, null, "Campo vazio no arquivo da CVM.")
                    : new Numero(valor, unidade, "informado", origem, null, null);
        }

        static Numero deTexto(BigDecimal valor, String texto, String unidade, Origem origem) {
            if (texto == null)
                return new Numero(null, unidade, "nao-localizado", origem, null, "Campo vazio no arquivo da CVM.");
            if (valor == null)
                return new Numero(
                        null,
                        unidade,
                        "nao-localizado",
                        origem,
                        texto,
                        "Texto livre da companhia sem valor numérico inequívoco; o texto vai como veio.");
            return new Numero(valor, unidade, "informado", origem, texto, null);
        }

        static Numero calculado(BigDecimal valor, String unidade, Origem origem, String formula) {
            return valor == null
                    ? new Numero(null, unidade, "nao-localizado", origem, null, "Falta um dos termos: " + formula)
                    : new Numero(valor, unidade, "calculado", origem, null, formula);
        }
    }

    // ---- resposta ----

    record DocumentoServido(
            String formulario,
            LocalDate dataReferencia,
            int versao,
            String idDocumento,
            LocalDate dataEntrega,
            String link,
            String tipoApresentacao,
            boolean detalheImportado,
            String fonteUrl,
            OffsetDateTime coletadoEm,
            Origem origem) {}

    record Resposta(
            Escopo.Entidade companhia,
            String criterio,
            List<Classe> classes,
            PartesRelacionadas partesRelacionadas,
            Remuneracao remuneracao,
            Auditores auditores,
            Cgvn cgvn,
            Vlmo vlmo,
            Recompras recompras,
            List<DocumentoServido> documentos,
            List<String> lacunas) {}

    record Classe(
            String classe,
            String especie,
            String codigoNegociacao,
            String mercado,
            String segmento,
            LocalDate inicioNegociacao,
            Origem origem) {}

    record PartesRelacionadas(
            String criterio, DocumentoServido documento, int total, int nomesOmitidos, List<Transacao> transacoes) {}

    record Transacao(
            String parte,
            boolean parteOmitida,
            String relacao,
            LocalDate dataTransacao,
            String objeto,
            Numero montante,
            Numero saldo,
            Numero montanteInteresse,
            String garantia,
            String duracao,
            String emprestimo,
            String rescisao,
            String natureza,
            String taxaJuros,
            String posicao,
            String especificacaoPosicao) {}

    record Remuneracao(DocumentoServido documento, List<ExercicioRemuneracao> exercicios) {}

    record ExercicioRemuneracao(
            LocalDate inicio,
            LocalDate fim,
            boolean previsao,
            Numero totalDeclarado,
            Numero somaOrgaos,
            String conferencia,
            String motivo,
            List<Orgao> orgaos) {}

    record Orgao(
            String orgao,
            Numero numeroMembros,
            Numero numeroMembrosRemunerados,
            Numero total,
            Map<String, Numero> componentes,
            String observacao) {}

    record Auditores(DocumentoServido documento, List<AuditorServido> auditores) {}

    record AuditorServido(
            String nome,
            boolean nomeOmitido,
            String cnpj,
            String codigoCvm,
            String tipoOrigem,
            LocalDate inicioContratacao,
            LocalDate fimContratacao,
            LocalDate inicioPrestacao,
            String servico,
            String remuneracao,
            String justificativaSubstituicao,
            String razaoApresentada,
            Origem origem) {}

    record Cgvn(
            DocumentoServido documento,
            Map<Adocao, Integer> resumo,
            List<HistoricoCgvn> historico,
            List<Pratica> praticas) {}

    record HistoricoCgvn(DocumentoServido documento, Map<Adocao, Integer> resumo) {}

    record Pratica(
            String item,
            String capitulo,
            String principio,
            String praticaRecomendada,
            String adotadaInformada,
            Adocao adocao,
            String explicacao,
            Origem origem) {}

    record Vlmo(
            String criterio,
            List<LocalDate> mesesImportados,
            List<MesVlmo> meses,
            List<Descontinuidade> descontinuidades) {}

    record MesVlmo(LocalDate mes, DocumentoServido documento, int versoesEntregues, List<GrupoServido> grupos) {}

    record GrupoServido(
            String tipoEmpresa,
            String empresa,
            String tipoCargo,
            String tipoAtivo,
            String classe,
            String codigoNegociacao,
            Numero saldoInicial,
            List<MovimentoServido> movimentos,
            Numero saldoFinalCalculado) {}

    record MovimentoServido(String tipoMovimentacao, String operacao, Numero quantidade, Numero volume) {}

    record Descontinuidade(
            String tipoEmpresa,
            String empresa,
            String tipoCargo,
            String tipoAtivo,
            String classe,
            LocalDate mes,
            BigDecimal saldoFinalCalculado,
            LocalDate mesSeguinte,
            BigDecimal saldoInicialSeguinte,
            BigDecimal diferenca) {}

    record Recompras(String criterio, List<ProgramaServido> programas) {}

    record ProgramaServido(
            int idPrograma,
            LocalDate dataDeliberacao,
            LocalDate dataFinalPrazo,
            String situacao,
            String tipoOperacao,
            String motivo,
            String finalidade,
            Numero quantidadeOrdinarias,
            Numero quantidadePreferenciais,
            List<QuantidadeServida> quantidades,
            OffsetDateTime coletadoEm,
            int leiturasAnteriores) {}

    record QuantidadeServida(
            String especie,
            String classeInformada,
            String classe,
            String codigoNegociacao,
            Numero emCirculacao,
            Numero programa) {}

    // ---- consulta ----

    /** Vazio quando o CNPJ é válido mas está fora do escopo; CNPJ inválido lança {@link IllegalArgumentException}. */
    Optional<Resposta> governanca(String cnpjInformado, int mesesVlmo) {
        if (mesesVlmo < 1 || mesesVlmo > MESES_VLMO_MAXIMO)
            throw new IllegalArgumentException("meses entre 1 e " + MESES_VLMO_MAXIMO);
        var entidade = governanca.escopo().entidade(cnpjInformado);
        if (entidade.isEmpty()) return Optional.empty();
        var cnpj = entidade.get().cnpj();
        var documentos = documentos(cnpj);
        var lacunas = new ArrayList<String>();

        var fca = maisRecenteComDetalhe(documentos, Formulario.FCA);
        var valores = fca.map(d -> valoresMobiliarios(d)).orElse(List.of());
        if (fca.isEmpty())
            lacunas.add("Nenhum FCA com valores mobiliários importado: classes sem código de negociação.");
        var classes = new ArrayList<Classe>();
        for (var v : valores) {
            if (v.valor().classe() == null) continue;
            classes.add(new Classe(
                    v.valor().classe(),
                    v.valor().especie(),
                    v.valor().codigoNegociacao(),
                    v.valor().mercado(),
                    v.valor().segmento(),
                    v.valor().inicioNegociacao(),
                    v.origem()));
        }
        var vms = valores.stream().map(ComOrigem::valor).toList();

        var fre = maisRecenteComDetalhe(documentos, Formulario.FRE);
        PartesRelacionadas partes = null;
        Remuneracao remuneracao = null;
        Auditores auditores = null;
        if (fre.isEmpty()) lacunas.add("Nenhum FRE com detalhe importado.");
        else {
            var d = fre.get();
            partes = partes(d);
            remuneracao = remuneracao(d);
            auditores = auditores(d);
            var maisNovo = maisRecente(documentos, Formulario.FRE);
            if (maisNovo.isPresent() && maisNovo.get() != d)
                lacunas.add("O FRE mais recente (versão "
                        + maisNovo.get().documento().versao() + " de "
                        + maisNovo.get().documento().dataReferencia() + ") não tem detalhe nos dados abertos"
                        + " importados; a governança usa a versão "
                        + d.documento().versao() + ".");
        }

        var cgvn = cgvn(documentos);
        if (cgvn == null) lacunas.add("A companhia não tem Informe do Código de Governança (CGVN) importado.");

        var vlmo = vlmo(documentos, vms, mesesVlmo);
        if (vlmo.meses().isEmpty()) lacunas.add("Nenhum VLMO consolidado importado para a companhia.");

        var recompras = recompras(cnpj, vms);
        if (recompras.programas().isEmpty())
            lacunas.add("Nenhum programa de recompra da companhia no arquivo de recompras da CVM.");

        return Optional.of(new Resposta(
                entidade.get(),
                CRITERIO_ESCOPO,
                List.copyOf(classes),
                partes,
                remuneracao,
                auditores,
                cgvn,
                vlmo,
                recompras,
                documentos.stream()
                        .filter(d -> !d.documento().formulario().equals("VLMO"))
                        .map(Gravado::documento)
                        .toList(),
                List.copyOf(lacunas)));
    }

    /** Uma entrega gravada: o id interno e o que a API mostra. */
    private record Gravado(long id, DocumentoServido documento, String sha256, String fonteUrl, OffsetDateTime coleta) {
        Origem origem(String arquivo, Integer linha, List<Integer> linhas) {
            return new Origem(
                    arquivo,
                    linha,
                    linhas,
                    documento.versao(),
                    documento.idDocumento(),
                    documento.dataEntrega(),
                    sha256,
                    documento.link());
        }
    }

    private record ComOrigem<T>(T valor, Origem origem) {}

    private List<Gravado> documentos(String cnpj) {
        return banco.query(
                """
            select * from gov_documento where cnpj=?
            order by formulario, data_referencia desc, versao desc
            """,
                (rs, i) -> {
                    var link = rs.getString("link_documento");
                    var sha = rs.getString("arquivo_sha256");
                    var fonte = rs.getString("fonte_url");
                    var coleta = rs.getObject("coletado_em", OffsetDateTime.class);
                    var arquivo = rs.getString("arquivo_csv");
                    var linha = rs.getInt("numero_linha");
                    var versao = rs.getInt("versao");
                    var id = rs.getString("id_documento");
                    var entrega = rs.getObject("data_entrega", LocalDate.class);
                    return new Gravado(
                            rs.getLong("id"),
                            new DocumentoServido(
                                    rs.getString("formulario"),
                                    rs.getObject("data_referencia", LocalDate.class),
                                    versao,
                                    id,
                                    entrega,
                                    link,
                                    rs.getString("tipo_apresentacao"),
                                    rs.getString("detalhe_sha256") != null,
                                    fonte,
                                    coleta,
                                    new Origem(arquivo, linha, null, versao, id, entrega, sha, link)),
                            sha,
                            fonte,
                            coleta);
                },
                cnpj);
    }

    private static Optional<Gravado> maisRecente(List<Gravado> docs, Formulario f) {
        return docs.stream()
                .filter(d -> d.documento().formulario().equals(f.name()))
                .findFirst();
    }

    private static Optional<Gravado> maisRecenteComDetalhe(List<Gravado> docs, Formulario f) {
        return docs.stream()
                .filter(d -> d.documento().formulario().equals(f.name())
                        && d.documento().detalheImportado())
                .findFirst();
    }

    private List<ComOrigem<ValorMobiliario>> valoresMobiliarios(Gravado d) {
        return banco.query(
                "select * from gov_valor_mobiliario where documento_id=? order by numero_linha",
                (rs, i) -> new ComOrigem<>(
                        new ValorMobiliario(
                                chave(d),
                                rs.getString("especie"),
                                rs.getString("sigla_classe_preferencial"),
                                rs.getString("codigo_negociacao"),
                                rs.getString("mercado"),
                                rs.getString("segmento"),
                                rs.getObject("inicio_negociacao", LocalDate.class),
                                rs.getObject("fim_negociacao", LocalDate.class),
                                rs.getString("arquivo_csv"),
                                rs.getInt("numero_linha")),
                        d.origem(rs.getString("arquivo_csv"), rs.getInt("numero_linha"), null)),
                d.id());
    }

    private static Chave chave(Gravado d) {
        return new Chave(
                Formulario.valueOf(d.documento().formulario()),
                null,
                d.documento().dataReferencia(),
                d.documento().versao());
    }

    private PartesRelacionadas partes(Gravado d) {
        var transacoes = banco.query(
                "select * from gov_parte_relacionada where documento_id=? order by numero_linha",
                (rs, i) -> {
                    var o = d.origem(rs.getString("arquivo_csv"), rs.getInt("numero_linha"), null);
                    return new Transacao(
                            rs.getString("parte"),
                            rs.getBoolean("parte_omitida"),
                            rs.getString("relacao"),
                            rs.getObject("data_transacao", LocalDate.class),
                            rs.getString("objeto"),
                            Numero.informado(rs.getBigDecimal("montante"), "BRL", o),
                            Numero.deTexto(rs.getBigDecimal("saldo"), rs.getString("saldo_informado"), "BRL", o),
                            Numero.deTexto(
                                    rs.getBigDecimal("interesse"), rs.getString("interesse_informado"), "BRL", o),
                            rs.getString("garantia"),
                            rs.getString("duracao"),
                            rs.getString("emprestimo"),
                            rs.getString("rescisao"),
                            rs.getString("natureza"),
                            rs.getString("taxa_juros"),
                            rs.getString("posicao"),
                            rs.getString("especificacao_posicao"));
                },
                d.id());
        int omitidos = (int) transacoes.stream().filter(Transacao::parteOmitida).count();
        return new PartesRelacionadas(CRITERIO_PARTES, d.documento(), transacoes.size(), omitidos, transacoes);
    }

    private Remuneracao remuneracao(Gravado d) {
        var origens = new LinkedHashMap<Integer, Origem>();
        var linhas = banco.query(
                "select * from gov_remuneracao where documento_id=? order by numero_linha",
                (rs, i) -> {
                    origens.put(
                            rs.getInt("numero_linha"),
                            d.origem(rs.getString("arquivo_csv"), rs.getInt("numero_linha"), null));
                    return new RemuneracaoOrgao(
                            chave(d),
                            rs.getObject("inicio_exercicio", LocalDate.class),
                            rs.getObject("fim_exercicio", LocalDate.class),
                            rs.getString("orgao"),
                            rs.getBigDecimal("numero_membros"),
                            rs.getBigDecimal("numero_membros_remunerados"),
                            rs.getBigDecimal("total_orgao"),
                            rs.getBigDecimal("total_companhia"),
                            rs.getBigDecimal("salario"),
                            rs.getBigDecimal("beneficios"),
                            rs.getBigDecimal("participacao_comites"),
                            rs.getBigDecimal("outros_fixos"),
                            rs.getBigDecimal("bonus"),
                            rs.getBigDecimal("participacao_resultados"),
                            rs.getBigDecimal("participacao_reunioes"),
                            rs.getBigDecimal("comissoes"),
                            rs.getBigDecimal("outros_variaveis"),
                            rs.getBigDecimal("pos_emprego"),
                            rs.getBigDecimal("cessacao_cargo"),
                            rs.getBigDecimal("baseada_em_acoes"),
                            rs.getString("observacao"),
                            rs.getString("arquivo_csv"),
                            rs.getInt("numero_linha"));
                },
                d.id());
        var exercicios = new ArrayList<ExercicioRemuneracao>();
        for (var e : ConferenciaRemuneracao.conferir(linhas, d.documento().dataEntrega())) {
            var todas = e.orgaos().stream().map(RemuneracaoOrgao::linha).toList();
            var origemSoma = d.origem(e.orgaos().getFirst().arquivo(), null, todas);
            var orgaos = new ArrayList<Orgao>();
            for (var o : e.orgaos()) {
                var origem = origens.get(o.linha());
                var componentes = new LinkedHashMap<String, Numero>();
                componentes.put("salario", Numero.informado(o.salario(), "BRL", origem));
                componentes.put("beneficios", Numero.informado(o.beneficios(), "BRL", origem));
                componentes.put("participacaoComites", Numero.informado(o.participacaoComites(), "BRL", origem));
                componentes.put("outrosFixos", Numero.informado(o.outrosFixos(), "BRL", origem));
                componentes.put("bonus", Numero.informado(o.bonus(), "BRL", origem));
                componentes.put("participacaoResultados", Numero.informado(o.participacaoResultados(), "BRL", origem));
                componentes.put("participacaoReunioes", Numero.informado(o.participacaoReunioes(), "BRL", origem));
                componentes.put("comissoes", Numero.informado(o.comissoes(), "BRL", origem));
                componentes.put("outrosVariaveis", Numero.informado(o.outrosVariaveis(), "BRL", origem));
                componentes.put("posEmprego", Numero.informado(o.posEmprego(), "BRL", origem));
                componentes.put("cessacaoCargo", Numero.informado(o.cessacaoCargo(), "BRL", origem));
                componentes.put("baseadaEmAcoes", Numero.informado(o.baseadaEmAcoes(), "BRL", origem));
                orgaos.add(new Orgao(
                        o.orgao(),
                        Numero.informado(o.numeroMembros(), "pessoas (média anual)", origem),
                        Numero.informado(o.numeroMembrosRemunerados(), "pessoas (média anual)", origem),
                        Numero.informado(o.totalOrgao(), "BRL", origem),
                        componentes,
                        o.observacao()));
            }
            var primeira = origens.get(e.orgaos().getFirst().linha());
            exercicios.add(new ExercicioRemuneracao(
                    e.inicio(),
                    e.fim(),
                    e.previsao(),
                    e.totalDeclarado() == null
                            ? new Numero(null, "BRL", "nao-localizado", origemSoma, null, e.motivo())
                            : Numero.informado(e.totalDeclarado(), "BRL", primeira),
                    Numero.calculado(e.somaOrgaos(), "BRL", origemSoma, "soma da remuneração total dos órgãos"),
                    e.estado().name(),
                    e.motivo(),
                    List.copyOf(orgaos)));
        }
        return new Remuneracao(d.documento(), List.copyOf(exercicios));
    }

    private Auditores auditores(Gravado d) {
        var auditores = banco.query(
                "select * from gov_auditor where documento_id=? order by numero_linha",
                (rs, i) -> new AuditorServido(
                        rs.getString("nome"),
                        rs.getBoolean("nome_omitido"),
                        rs.getString("cnpj_auditor"),
                        rs.getString("codigo_cvm"),
                        rs.getString("tipo_origem"),
                        rs.getObject("inicio_contratacao", LocalDate.class),
                        rs.getObject("fim_contratacao", LocalDate.class),
                        rs.getObject("inicio_prestacao", LocalDate.class),
                        rs.getString("servico"),
                        rs.getString("remuneracao"),
                        rs.getString("justificativa_substituicao"),
                        rs.getString("razao_apresentada"),
                        d.origem(rs.getString("arquivo_csv"), rs.getInt("numero_linha"), null)),
                d.id());
        return new Auditores(d.documento(), auditores);
    }

    private List<PraticaCgvn> praticasCgvn(Gravado d, Map<Integer, Origem> origens) {
        return banco.query(
                "select * from gov_pratica_cgvn where documento_id=? order by numero_linha",
                (rs, i) -> {
                    if (origens != null)
                        origens.put(
                                rs.getInt("numero_linha"),
                                d.origem(rs.getString("arquivo_csv"), rs.getInt("numero_linha"), null));
                    return new PraticaCgvn(
                            chave(d),
                            rs.getString("item"),
                            rs.getString("capitulo"),
                            rs.getString("principio"),
                            rs.getString("pratica_recomendada"),
                            rs.getString("adotada_informada"),
                            Adocao.valueOf(rs.getString("adocao")),
                            rs.getString("explicacao"),
                            rs.getString("arquivo_csv"),
                            rs.getInt("numero_linha"));
                },
                d.id());
    }

    private Cgvn cgvn(List<Gravado> documentos) {
        var docs = documentos.stream()
                .filter(d -> d.documento().formulario().equals("CGVN")
                        && d.documento().detalheImportado())
                .toList();
        if (docs.isEmpty()) return null;
        var historico = new ArrayList<HistoricoCgvn>();
        for (var d : docs) historico.add(new HistoricoCgvn(d.documento(), ResumoCgvn.contar(praticasCgvn(d, null))));
        var atual = docs.getFirst();
        var origens = new LinkedHashMap<Integer, Origem>();
        var praticas = praticasCgvn(atual, origens);
        return new Cgvn(
                atual.documento(),
                ResumoCgvn.contar(praticas),
                List.copyOf(historico),
                praticas.stream()
                        .map(p -> new Pratica(
                                p.item(),
                                p.capitulo(),
                                p.principio(),
                                p.praticaRecomendada(),
                                p.adotadaInformada(),
                                p.adocao(),
                                p.explicacao(),
                                origens.get(p.linha())))
                        .toList());
    }

    private Vlmo vlmo(List<Gravado> documentos, List<ValorMobiliario> valores, int limite) {
        var porMes = new LinkedHashMap<LocalDate, List<Gravado>>();
        documentos.stream()
                .filter(d -> d.documento().formulario().equals("VLMO"))
                .forEach(d -> porMes.computeIfAbsent(d.documento().dataReferencia(), k -> new ArrayList<>())
                        .add(d));
        var meses = new ArrayList<MesVlmo>();
        var vigentes = new ArrayList<GrupoVlmo>();
        for (var e : porMes.entrySet()) {
            var vigente = e.getValue().stream()
                    .filter(d -> d.documento().detalheImportado())
                    .findFirst();
            if (vigente.isEmpty()) continue;
            var d = vigente.get();
            var grupos = gruposVlmo(d);
            vigentes.addAll(grupos.stream().map(ComOrigem::valor).toList());
            if (meses.size() >= limite) continue;
            var servidos = new ArrayList<GrupoServido>();
            for (var g : grupos) servidos.add(servir(g, valores));
            meses.add(new MesVlmo(e.getKey(), d.documento(), e.getValue().size(), List.copyOf(servidos)));
        }
        var desc = new ArrayList<Descontinuidade>();
        for (var x : AgregadorVlmo.continuidade(vigentes)) {
            var p = x.posicao();
            desc.add(new Descontinuidade(
                    p.tipoEmpresa(),
                    p.empresa(),
                    p.tipoCargo(),
                    p.tipoAtivo(),
                    p.caracteristica(),
                    x.mes(),
                    x.saldoFinalCalculado(),
                    x.mesSeguinte(),
                    x.saldoInicialSeguinte(),
                    x.diferenca()));
        }
        desc.sort((a, b) -> b.mes().compareTo(a.mes()));
        return new Vlmo(CRITERIO_VLMO, List.copyOf(porMes.keySet()), List.copyOf(meses), List.copyOf(desc));
    }

    private List<ComOrigem<GrupoVlmo>> gruposVlmo(Gravado d) {
        var movimentos = new LinkedHashMap<Long, List<GrupoVlmo.Movimento>>();
        banco.query(
                "select m.* from gov_vlmo_movimento m join gov_vlmo_grupo g on g.id=m.grupo_id"
                        + " where g.documento_id=? order by m.grupo_id, m.linhas[1]",
                rs -> {
                    movimentos
                            .computeIfAbsent(rs.getLong("grupo_id"), k -> new ArrayList<>())
                            .add(new GrupoVlmo.Movimento(
                                    rs.getString("tipo_movimentacao"),
                                    MovimentoVlmo.Operacao.valueOf(rs.getString("operacao")),
                                    rs.getBigDecimal("quantidade"),
                                    rs.getBigDecimal("volume"),
                                    rs.getInt("linhas_sem_volume"),
                                    inteiros(rs, "linhas")));
                },
                d.id());
        return banco.query(
                "select * from gov_vlmo_grupo where documento_id=? order by id",
                (rs, i) -> {
                    var linhasSaldo = inteiros(rs, "linhas_saldo_inicial");
                    var g = new GrupoVlmo(
                            new Chave(
                                    Formulario.VLMO,
                                    null,
                                    d.documento().dataReferencia(),
                                    d.documento().versao()),
                            new GrupoVlmo.Posicao(
                                    rs.getString("tipo_empresa"),
                                    rs.getString("empresa"),
                                    rs.getString("tipo_cargo"),
                                    rs.getString("tipo_ativo"),
                                    rs.getString("caracteristica")),
                            rs.getBigDecimal("saldo_inicial"),
                            linhasSaldo,
                            List.copyOf(movimentos.getOrDefault(rs.getLong("id"), List.of())),
                            rs.getBigDecimal("creditos"),
                            rs.getBigDecimal("debitos"),
                            rs.getBigDecimal("saldo_final_calculado"),
                            rs.getString("arquivo_csv"));
                    return new ComOrigem<>(g, d.origem(g.arquivo(), null, null));
                },
                d.id());
    }

    private GrupoServido servir(ComOrigem<GrupoVlmo> c, List<ValorMobiliario> valores) {
        var g = c.valor();
        var base = c.origem();
        var todas = new ArrayList<Integer>(g.linhasSaldoInicial());
        var movimentos = new ArrayList<MovimentoServido>();
        for (var m : g.movimentos()) {
            todas.addAll(m.linhas());
            var o = comLinhas(base, m.linhas());
            movimentos.add(new MovimentoServido(
                    m.tipoMovimentacao(),
                    m.operacao().name(),
                    new Numero(m.quantidade(), "unidades", "calculado", o, null, "soma das linhas do mês"),
                    m.volume() == null
                            ? new Numero(
                                    null,
                                    "BRL",
                                    "nao-localizado",
                                    o,
                                    null,
                                    m.linhasSemVolume() + " linha(s) sem volume no arquivo da CVM.")
                            : new Numero(m.volume(), "BRL", "calculado", o, null, "soma das linhas do mês")));
        }
        todas.sort(null);
        var p = g.posicao();
        // o código do FCA é o das ações da própria companhia; ações de controlada ou controladora ficam sem código
        var codigo = "Ações".equals(p.tipoAtivo()) && "Companhia".equals(p.tipoEmpresa())
                ? Classes.daClasse(p.caracteristica(), valores)
                        .map(ValorMobiliario::codigoNegociacao)
                        .orElse(null)
                : null;
        var origemSaldo = comLinhas(base, g.linhasSaldoInicial());
        var origemTodas = comLinhas(base, todas);
        return new GrupoServido(
                p.tipoEmpresa(),
                p.empresa(),
                p.tipoCargo(),
                p.tipoAtivo(),
                p.caracteristica(),
                codigo,
                g.saldoInicial() == null
                        ? new Numero(
                                null,
                                "unidades",
                                "nao-localizado",
                                origemSaldo,
                                null,
                                "O mês não tem a linha \"Saldo Inicial\" para esta posição.")
                        : new Numero(g.saldoInicial(), "unidades", "informado", origemSaldo, null, null),
                List.copyOf(movimentos),
                Numero.calculado(
                        g.saldoFinalCalculado(), "unidades", origemTodas, "saldo inicial + créditos − débitos"));
    }

    private static Origem comLinhas(Origem o, List<Integer> linhas) {
        return new Origem(
                o.arquivo(),
                linhas.isEmpty() ? null : linhas.getFirst(),
                List.copyOf(linhas),
                o.versao(),
                o.documento(),
                o.entregaEm(),
                o.sha256(),
                o.url());
    }

    private Recompras recompras(String cnpj, List<ValorMobiliario> valores) {
        var programas = banco.query(
                """
            select r.*, (select count(*) from gov_recompra a where a.id_programa=r.id_programa) - 1 as anteriores
            from gov_recompra r
            where r.cnpj=? and r.coletado_em = (
                select max(b.coletado_em) from gov_recompra b where b.id_programa=r.id_programa)
            order by r.data_deliberacao desc nulls last, r.id_programa desc
            """,
                (rs, i) -> {
                    var id = rs.getLong("id");
                    var o = new Origem(
                            rs.getString("arquivo_csv"),
                            rs.getInt("numero_linha"),
                            null,
                            null,
                            null,
                            null,
                            rs.getString("arquivo_sha256"),
                            rs.getString("fonte_url"));
                    return Map.entry(
                            id,
                            new ProgramaServido(
                                    rs.getInt("id_programa"),
                                    rs.getObject("data_deliberacao", LocalDate.class),
                                    rs.getObject("data_final_prazo", LocalDate.class),
                                    rs.getString("situacao"),
                                    rs.getString("tipo_operacao"),
                                    rs.getString("motivo"),
                                    rs.getString("finalidade"),
                                    Numero.informado(rs.getBigDecimal("quantidade_ordinarias"), "ações", o),
                                    Numero.informado(rs.getBigDecimal("quantidade_preferenciais"), "ações", o),
                                    List.of(),
                                    rs.getObject("coletado_em", OffsetDateTime.class),
                                    rs.getInt("anteriores")));
                },
                cnpj);
        var lista = new ArrayList<ProgramaServido>();
        for (var e : programas) {
            var p = e.getValue();
            var quantidades = banco.query(
                    """
                select q.*, r.arquivo_sha256, r.fonte_url
                from gov_recompra_quantidade q join gov_recompra r on r.id=q.recompra_id
                where q.recompra_id=? order by q.numero_linha
                """,
                    (rs, i) -> {
                        var o = new Origem(
                                rs.getString("arquivo_csv"),
                                rs.getInt("numero_linha"),
                                null,
                                null,
                                null,
                                null,
                                rs.getString("arquivo_sha256"),
                                rs.getString("fonte_url"));
                        var classe = Classes.daRecompra(rs.getString("especie"), rs.getString("classe"));
                        return new QuantidadeServida(
                                rs.getString("especie"),
                                rs.getString("classe"),
                                classe,
                                Classes.daClasse(classe, valores)
                                        .map(ValorMobiliario::codigoNegociacao)
                                        .orElse(null),
                                Numero.informado(rs.getBigDecimal("em_circulacao"), "ações", o),
                                Numero.informado(rs.getBigDecimal("programa"), "ações", o));
                    },
                    e.getKey());
            lista.add(new ProgramaServido(
                    p.idPrograma(),
                    p.dataDeliberacao(),
                    p.dataFinalPrazo(),
                    p.situacao(),
                    p.tipoOperacao(),
                    p.motivo(),
                    p.finalidade(),
                    p.quantidadeOrdinarias(),
                    p.quantidadePreferenciais(),
                    quantidades,
                    p.coletadoEm(),
                    p.leiturasAnteriores()));
        }
        return new Recompras(CRITERIO_RECOMPRAS, List.copyOf(lista));
    }

    private static List<Integer> inteiros(ResultSet rs, String coluna) throws SQLException {
        var a = rs.getArray(coluna);
        if (a == null) return List.of();
        var lista = new ArrayList<Integer>();
        for (var o : (Object[]) a.getArray()) lista.add(((Number) o).intValue());
        return List.copyOf(lista);
    }
}
