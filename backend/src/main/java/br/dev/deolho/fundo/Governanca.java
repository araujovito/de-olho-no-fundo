package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.governanca.Chave;
import br.dev.deolho.fundo.companhia.governanca.Escopo;
import br.dev.deolho.fundo.companhia.governanca.Indice;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.Array;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava a governança da camada funda da Itaúsa (FRE, FCA, CGVN, VLMO e recompras). A consulta que monta a resposta da
 * API está em {@link GovernancaServida}.
 *
 * <p>Regras de gravação, as mesmas das outras séries: uma entrega do índice entra uma vez (mesma versão com outro
 * conteúdo falha a importação); o detalhe de um documento é gravado uma vez, com o SHA-256 do conteúdo; a mesma
 * leitura não grava de novo; conteúdo diferente para a mesma versão falha sem sobrescrever. Detalhe sem entrega no
 * índice é recusado (sem a entrega não há data nem link a citar) e contado no retorno.
 */
@Service
class Governanca {
    private final JdbcTemplate banco;
    private final Escopo escopo;

    Governanca(JdbcTemplate banco) throws java.io.IOException {
        this.banco = banco;
        try (var in = new ClassPathResource(Escopo.RECURSO).getInputStream()) {
            this.escopo = Escopo.ler(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    Escopo escopo() {
        return escopo;
    }

    /** O que uma importação fez: entregas novas no índice, documentos com detalhe novo e recusas (com o motivo). */
    record Resultado(int entregasNovas, int detalhesNovos, List<String> recusas) {}

    @Transactional
    public Resultado gravarFre(GovernancaCvm.LoteFre lote) {
        var ids = gravarIndice(lote.indice(), lote.fonte(), lote.sha256(), lote.coleta());
        var porDocumento = new LinkedHashMap<Chave, List<Insercao>>();
        var conteudos = new HashMap<Chave, List<String>>();
        for (var t : lote.transacoes()) {
            adicionar(
                    porDocumento,
                    conteudos,
                    t.chave(),
                    "T|" + t.conteudo(),
                    id -> banco.update(
                            """
                insert into gov_parte_relacionada(documento_id,numero_linha,arquivo_csv,parte,parte_omitida,relacao,
                    data_transacao,objeto,montante,saldo_informado,saldo,interesse_informado,interesse,garantia,duracao,
                    emprestimo,rescisao,natureza,taxa_juros,posicao,especificacao_posicao)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                            id,
                            t.linha(),
                            t.arquivo(),
                            t.parte(),
                            t.parteOmitida(),
                            t.relacao(),
                            t.dataTransacao(),
                            t.objeto(),
                            t.montante(),
                            t.saldoInformado(),
                            t.saldo(),
                            t.interesseInformado(),
                            t.interesse(),
                            t.garantia(),
                            t.duracao(),
                            t.emprestimo(),
                            t.rescisao(),
                            t.natureza(),
                            t.taxaJuros(),
                            t.posicao(),
                            t.especificacaoPosicao()));
        }
        for (var r : lote.remuneracoes()) {
            adicionar(
                    porDocumento,
                    conteudos,
                    r.chave(),
                    "R|" + r.conteudo(),
                    id -> banco.update(
                            """
                insert into gov_remuneracao(documento_id,numero_linha,arquivo_csv,inicio_exercicio,fim_exercicio,orgao,
                    numero_membros,numero_membros_remunerados,total_orgao,total_companhia,salario,beneficios,
                    participacao_comites,outros_fixos,bonus,participacao_resultados,participacao_reunioes,comissoes,
                    outros_variaveis,pos_emprego,cessacao_cargo,baseada_em_acoes,observacao)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                            id,
                            r.linha(),
                            r.arquivo(),
                            r.inicioExercicio(),
                            r.fimExercicio(),
                            r.orgao(),
                            r.numeroMembros(),
                            r.numeroMembrosRemunerados(),
                            r.totalOrgao(),
                            r.totalCompanhia(),
                            r.salario(),
                            r.beneficios(),
                            r.participacaoComites(),
                            r.outrosFixos(),
                            r.bonus(),
                            r.participacaoResultados(),
                            r.participacaoReunioes(),
                            r.comissoes(),
                            r.outrosVariaveis(),
                            r.posEmprego(),
                            r.cessacaoCargo(),
                            r.baseadaEmAcoes(),
                            r.observacao()));
        }
        for (var a : lote.auditores()) {
            adicionar(
                    porDocumento,
                    conteudos,
                    a.chave(),
                    "A|" + a.conteudo(),
                    id -> banco.update(
                            """
                insert into gov_auditor(documento_id,numero_linha,arquivo_csv,nome,nome_omitido,cnpj_auditor,codigo_cvm,
                    tipo_origem,inicio_contratacao,fim_contratacao,inicio_prestacao,servico,remuneracao,
                    justificativa_substituicao,razao_apresentada)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                            id,
                            a.linha(),
                            a.arquivo(),
                            a.nome(),
                            a.nomeOmitido(),
                            a.cnpjAuditor(),
                            a.codigoCvm(),
                            a.tipoOrigem(),
                            a.inicioContratacao(),
                            a.fimContratacao(),
                            a.inicioPrestacao(),
                            a.servico(),
                            a.remuneracao(),
                            a.justificativaSubstituicao(),
                            a.razaoApresentada()));
        }
        return gravarDetalhes(lote.indice(), ids, porDocumento, conteudos);
    }

    @Transactional
    public Resultado gravarFca(GovernancaCvm.LoteFca lote) {
        var ids = gravarIndice(lote.indice(), lote.fonte(), lote.sha256(), lote.coleta());
        var porDocumento = new LinkedHashMap<Chave, List<Insercao>>();
        var conteudos = new HashMap<Chave, List<String>>();
        for (var v : lote.valores())
            adicionar(
                    porDocumento,
                    conteudos,
                    v.chave(),
                    v.conteudo(),
                    id -> banco.update(
                            """
                insert into gov_valor_mobiliario(documento_id,numero_linha,arquivo_csv,especie,sigla_classe_preferencial,
                    codigo_negociacao,mercado,segmento,inicio_negociacao,fim_negociacao)
                values (?,?,?,?,?,?,?,?,?,?)
                """,
                            id,
                            v.linha(),
                            v.arquivo(),
                            v.especie(),
                            v.siglaClassePreferencial(),
                            v.codigoNegociacao(),
                            v.mercado(),
                            v.segmento(),
                            v.inicioNegociacao(),
                            v.fimNegociacao()));
        return gravarDetalhes(lote.indice(), ids, porDocumento, conteudos);
    }

    @Transactional
    public Resultado gravarCgvn(GovernancaCvm.LoteCgvn lote) {
        var ids = gravarIndice(lote.indice(), lote.fonte(), lote.sha256(), lote.coleta());
        var porDocumento = new LinkedHashMap<Chave, List<Insercao>>();
        var conteudos = new HashMap<Chave, List<String>>();
        for (var p : lote.praticas())
            adicionar(
                    porDocumento,
                    conteudos,
                    p.chave(),
                    p.conteudo(),
                    id -> banco.update(
                            """
                insert into gov_pratica_cgvn(documento_id,numero_linha,arquivo_csv,item,capitulo,principio,
                    pratica_recomendada,adotada_informada,adocao,explicacao)
                values (?,?,?,?,?,?,?,?,?,?)
                """,
                            id,
                            p.linha(),
                            p.arquivo(),
                            p.item(),
                            p.capitulo(),
                            p.principio(),
                            p.praticaRecomendada(),
                            p.adotadaInformada(),
                            p.adocao().name(),
                            p.explicacao()));
        return gravarDetalhes(lote.indice(), ids, porDocumento, conteudos);
    }

    @Transactional
    public Resultado gravarVlmo(GovernancaCvm.LoteVlmo lote) {
        var ids = gravarIndice(lote.indice(), lote.fonte(), lote.sha256(), lote.coleta());
        var porDocumento = new LinkedHashMap<Chave, List<Insercao>>();
        var conteudos = new HashMap<Chave, List<String>>();
        for (var g : lote.grupos())
            adicionar(porDocumento, conteudos, g.chave(), g.conteudo(), id -> {
                var p = g.posicao();
                var grupo = banco.queryForObject(
                        """
                    insert into gov_vlmo_grupo(documento_id,arquivo_csv,tipo_empresa,empresa,tipo_cargo,tipo_ativo,
                        caracteristica,saldo_inicial,linhas_saldo_inicial,creditos,debitos,saldo_final_calculado)
                    values (?,?,?,?,?,?,?,?,?,?,?,?) returning id
                    """,
                        Long.class,
                        id,
                        g.arquivo(),
                        p.tipoEmpresa(),
                        p.empresa(),
                        p.tipoCargo(),
                        p.tipoAtivo(),
                        p.caracteristica(),
                        g.saldoInicial(),
                        inteiros(g.linhasSaldoInicial()),
                        g.creditos(),
                        g.debitos(),
                        g.saldoFinalCalculado());
                for (var m : g.movimentos())
                    banco.update(
                            """
                        insert into gov_vlmo_movimento(grupo_id,tipo_movimentacao,operacao,quantidade,volume,
                            linhas_sem_volume,linhas)
                        values (?,?,?,?,?,?,?)
                        """,
                            grupo,
                            m.tipoMovimentacao(),
                            m.operacao().name(),
                            m.quantidade(),
                            m.volume(),
                            m.linhasSemVolume(),
                            inteiros(m.linhas()));
            });
        return gravarDetalhes(lote.indice(), ids, porDocumento, conteudos);
    }

    /** Devolve quantas leituras novas de programas foram gravadas. */
    @Transactional
    public int gravarRecompras(GovernancaCvm.LoteRecompra lote) {
        var coleta = lote.coleta().atOffset(ZoneOffset.UTC);
        int novas = 0;
        for (var p : lote.programas()) {
            var conteudo = CsvCvm.sha256(p.conteudo().getBytes(StandardCharsets.UTF_8));
            var existe = banco.queryForObject(
                    "select count(*) from gov_recompra where id_programa=? and conteudo_sha256=?",
                    Integer.class,
                    p.idPrograma(),
                    conteudo);
            if (existe > 0) continue;
            var id = banco.queryForObject(
                    """
                insert into gov_recompra(id_programa,cnpj,data_deliberacao,data_final_prazo,situacao,tipo_operacao,
                    motivo,finalidade,quantidade_ordinarias,quantidade_preferenciais,conteudo_sha256,fonte_url,
                    arquivo_csv,numero_linha,arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) returning id
                """,
                    Long.class,
                    p.idPrograma(),
                    p.cnpj(),
                    p.dataDeliberacao(),
                    p.dataFinalPrazo(),
                    p.situacao(),
                    p.tipoOperacao(),
                    p.motivo(),
                    p.finalidade(),
                    p.quantidadeOrdinarias(),
                    p.quantidadePreferenciais(),
                    conteudo,
                    lote.fonte().toString(),
                    p.arquivo(),
                    p.linha(),
                    lote.sha256(),
                    coleta);
            for (var q : p.quantidades())
                banco.update(
                        """
                    insert into gov_recompra_quantidade(recompra_id,numero_linha,arquivo_csv,especie,classe,
                        em_circulacao,programa)
                    values (?,?,?,?,?,?,?)
                    """,
                        id,
                        q.linha(),
                        q.arquivo(),
                        q.especie(),
                        q.classe(),
                        q.emCirculacao(),
                        q.programa());
            novas++;
        }
        return novas;
    }

    private interface Insercao {
        void inserir(long documentoId);
    }

    private static void adicionar(
            Map<Chave, List<Insercao>> porDocumento,
            Map<Chave, List<String>> conteudos,
            Chave chave,
            String conteudo,
            Insercao insercao) {
        conteudos.computeIfAbsent(chave, k -> new ArrayList<>()).add(conteudo);
        porDocumento.computeIfAbsent(chave, k -> new ArrayList<>()).add(insercao);
    }

    private record IndiceGravado(Map<Chave, Long> ids, int novas) {}

    private IndiceGravado gravarIndice(Indice indice, URI fonte, String sha256, Instant coletaInstante) {
        var coleta = coletaInstante.atOffset(ZoneOffset.UTC);
        var ids = new HashMap<Chave, Long>();
        int novas = 0;
        for (var d : indice.documentos()) {
            var c = d.chave();
            var conteudo = CsvCvm.sha256(d.conteudo().getBytes(StandardCharsets.UTF_8));
            var atual = banco.query(
                    """
                select id, conteudo_sha256 from gov_documento
                where formulario=? and cnpj=? and data_referencia=? and versao=?
                """,
                    (rs, i) -> Map.entry(rs.getLong(1), rs.getString(2)),
                    c.formulario().name(),
                    c.cnpj(),
                    c.dataReferencia(),
                    c.versao());
            if (!atual.isEmpty()) {
                if (!atual.getFirst().getValue().equals(conteudo))
                    throw new IllegalStateException("Entrega existente com dados diferentes: " + c);
                ids.put(c, atual.getFirst().getKey());
                continue;
            }
            var id = banco.queryForObject(
                    """
                insert into gov_documento(formulario,cnpj,data_referencia,versao,denominacao_informada,id_documento,
                    data_entrega,link_documento,tipo_apresentacao,conteudo_sha256,fonte_url,arquivo_csv,numero_linha,
                    arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) returning id
                """,
                    Long.class,
                    c.formulario().name(),
                    c.cnpj(),
                    c.dataReferencia(),
                    c.versao(),
                    d.nome(),
                    d.idDocumento(),
                    d.dataEntrega(),
                    d.link(),
                    d.tipoApresentacao(),
                    conteudo,
                    fonte.toString(),
                    d.arquivo(),
                    d.linha(),
                    sha256,
                    coleta);
            ids.put(c, id);
            novas++;
        }
        return new IndiceGravado(ids, novas);
    }

    private Resultado gravarDetalhes(
            Indice indice,
            IndiceGravado gravado,
            Map<Chave, List<Insercao>> porDocumento,
            Map<Chave, List<String>> conteudos) {
        var recusas = new ArrayList<String>();
        for (var r : indice.recusas()) recusas.add(r.chave() + ": " + r.motivo());
        int novos = 0;
        for (var e : porDocumento.entrySet()) {
            var chave = e.getKey();
            var id = gravado.ids().get(chave);
            if (id == null) id = idGravado(chave);
            if (id == null) {
                recusas.add(chave + ": detalhe sem entrega correspondente no índice.");
                continue;
            }
            var ordenados = new ArrayList<>(conteudos.get(chave));
            ordenados.sort(null);
            var sha = CsvCvm.sha256(String.join("\n", ordenados).getBytes(StandardCharsets.UTF_8));
            var atual = banco.queryForObject("select detalhe_sha256 from gov_documento where id=?", String.class, id);
            if (atual != null) {
                if (!atual.equals(sha))
                    throw new IllegalStateException("Detalhe existente com dados diferentes: " + chave);
                continue;
            }
            for (var insercao : e.getValue()) insercao.inserir(id);
            banco.update("update gov_documento set detalhe_sha256=? where id=?", sha, id);
            novos++;
        }
        return new Resultado(gravado.novas(), novos, List.copyOf(recusas));
    }

    private Long idGravado(Chave c) {
        var ids = banco.queryForList(
                "select id from gov_documento where formulario=? and cnpj=? and data_referencia=? and versao=?",
                Long.class,
                c.formulario().name(),
                c.cnpj(),
                c.dataReferencia(),
                c.versao());
        return ids.isEmpty() ? null : ids.getFirst();
    }

    private Array inteiros(Collection<Integer> valores) {
        return banco.execute((java.sql.Connection c) -> c.createArrayOf("integer", valores.toArray()));
    }
}
