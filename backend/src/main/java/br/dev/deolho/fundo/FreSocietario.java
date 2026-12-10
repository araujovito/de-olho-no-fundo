package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.societario.DocumentoFre;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava o FRE lido por {@link FreCvm}: as entregas do índice e, de cada documento com conteúdo, as cinco tabelas da
 * cadeia societária. Mesmas regras das outras séries da CVM: uma entrega ou um documento já gravado com o mesmo
 * conteúdo não é gravado de novo; com conteúdo diferente, a importação falha sem sobrescrever (docs/itausa-fre.md).
 */
@Service
class FreSocietario {
    private final JdbcTemplate banco;

    FreSocietario(JdbcTemplate banco) {
        this.banco = banco;
    }

    record Gravacao(int entregasNovas, int documentosNovos) {}

    @Transactional
    public Gravacao gravar(FreCvm.LoteFre lote) {
        var coleta = lote.coleta().atOffset(ZoneOffset.UTC);
        var fonte = lote.fonte().toString();
        int entregasNovas = 0;
        for (var e : lote.entregas()) {
            var atual = banco.queryForList(
                    "select cnpj, data_referencia, versao, data_entrega, link_documento from fre_entrega"
                            + " where id_documento=?",
                    e.idDocumento());
            if (!atual.isEmpty()) {
                var a = atual.getFirst();
                if (!e.cnpj().equals(a.get("cnpj"))
                        || !e.dataReferencia().equals(data(a.get("data_referencia")))
                        || e.versao() != ((Number) a.get("versao")).intValue()
                        || !e.dataEntrega().equals(data(a.get("data_entrega")))
                        || !e.link().equals(a.get("link_documento")))
                    throw new IllegalStateException(
                            "Entrega do FRE existente com dados diferentes: " + e.idDocumento());
                continue;
            }
            banco.update(
                    """
                insert into fre_entrega(id_documento,cnpj,data_referencia,versao,denominacao_informada,codigo_cvm,
                    categoria_documento,data_entrega,link_documento,fonte_url,arquivo_csv,numero_linha,arquivo_sha256,
                    coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    e.idDocumento(),
                    e.cnpj(),
                    e.dataReferencia(),
                    e.versao(),
                    e.denominacao(),
                    e.codigoCvm(),
                    e.categoria(),
                    e.dataEntrega(),
                    e.link(),
                    fonte,
                    e.arquivo(),
                    e.linha(),
                    lote.sha256(),
                    coleta);
            entregasNovas++;
        }
        int documentosNovos = 0;
        for (var d : lote.documentos()) {
            var id = d.entrega().idDocumento();
            var conteudo = CsvCvm.sha256(d.conteudo().getBytes(StandardCharsets.UTF_8));
            var atual = banco.queryForList(
                    "select conteudo_sha256 from fre_documento where id_documento=?", String.class, id);
            if (!atual.isEmpty()) {
                if (!atual.getFirst().equals(conteudo))
                    throw new IllegalStateException("Documento do FRE existente com conteúdo diferente: " + id);
                continue;
            }
            var cnpj = d.entrega().cnpj();
            var noUniverso = lote.universo().contains(cnpj);
            var naCamada = lote.camadaFunda().contains(cnpj);
            var camada = noUniverso && naCamada
                    ? "UNIVERSO_E_CAMADA_FUNDA_ITAUSA"
                    : noUniverso ? "UNIVERSO" : "CAMADA_FUNDA_ITAUSA";
            banco.update(
                    """
                insert into fre_documento(id_documento,camada,conteudo_sha256,linhas_abaixo_de_pessoa_fisica,
                    fonte_url,arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?)
                """,
                    id,
                    camada,
                    conteudo,
                    d.linhasAbaixoDePessoaFisica(),
                    fonte,
                    lote.sha256(),
                    coleta);
            gravarConteudo(d);
            documentosNovos++;
        }
        return new Gravacao(entregasNovas, documentosNovos);
    }

    private void gravarConteudo(DocumentoFre d) {
        var participacoes = new ArrayList<Object[]>();
        for (var p : d.participacoes())
            participacoes.add(new Object[] {
                p.idDocumento(),
                p.idSociedade(),
                p.razaoSocial(),
                p.cnpjSociedade(),
                p.documentoInformado(),
                p.tipoSociedade(),
                p.paisSede(),
                p.ufSede(),
                p.municipioSede(),
                p.percentual(),
                p.possuiRegistroCvm(),
                p.codigoCvm(),
                p.dataValorMercado(),
                p.valorMercado(),
                p.dataValorContabil(),
                p.valorContabil(),
                p.arquivo(),
                p.linha()
            });
        banco.batchUpdate(
                """
            insert into fre_participacao(id_documento,id_sociedade,razao_social,cnpj_sociedade,documento_informado,
                tipo_sociedade,pais_sede,uf_sede,municipio_sede,percentual,possui_registro_cvm,codigo_cvm,
                data_valor_mercado,valor_mercado,data_valor_contabil,valor_contabil,arquivo_csv,numero_linha)
            values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,
                participacoes);
        var posicoes = new ArrayList<Object[]>();
        for (var p : d.posicoes())
            posicoes.add(new Object[] {
                p.idDocumento(),
                p.chave(),
                p.idAcionista(),
                p.idPai(),
                p.tipo().name(),
                p.nome(),
                p.cnpj(),
                p.pessoas(),
                p.quantidadeOrdinarias(),
                p.percentualOrdinarias(),
                p.quantidadePreferenciais(),
                p.percentualPreferenciais(),
                p.quantidadeTotal(),
                p.percentualTotal(),
                p.controladores(),
                p.participantesAcordo(),
                p.dataComposicaoCapital(),
                p.dataUltimaAlteracao(),
                p.arquivo(),
                p.linhas().stream().map(String::valueOf).collect(Collectors.joining(",", "{", "}"))
            });
        banco.batchUpdate(
                """
            insert into fre_posicao_acionaria(id_documento,chave,id_acionista,id_acionista_pai,tipo,nome,cnpj,pessoas,
                quantidade_ordinarias,percentual_ordinarias,quantidade_preferenciais,percentual_preferenciais,
                quantidade_total,percentual_total,controladores,participantes_acordo,data_composicao_capital,
                data_ultima_alteracao,arquivo_csv,linhas)
            values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?::integer[])
            """,
                posicoes);
        var capitais = new ArrayList<Object[]>();
        for (var c : d.capitais())
            capitais.add(new Object[] {
                c.idDocumento(),
                c.idCapitalSocial(),
                c.tipoCapital(),
                c.dataAutorizacao(),
                c.valor(),
                c.prazoIntegralizacao(),
                c.quantidadeOrdinarias(),
                c.quantidadePreferenciais(),
                c.quantidadeTotal(),
                c.arquivo(),
                c.linha()
            });
        banco.batchUpdate(
                """
            insert into fre_capital_social(id_documento,id_capital_social,tipo_capital,data_autorizacao,valor,
                prazo_integralizacao,quantidade_ordinarias,quantidade_preferenciais,quantidade_total,arquivo_csv,
                numero_linha)
            values (?,?,?,?,?,?,?,?,?,?,?)
            """,
                capitais);
        var classes = new ArrayList<Object[]>();
        for (var c : d.classes())
            classes.add(new Object[] {
                c.idDocumento(), c.idCapitalSocial(), c.classe(), c.quantidade(), c.arquivo(), c.linha()
            });
        banco.batchUpdate(
                """
            insert into fre_capital_social_classe(id_documento,id_capital_social,classe,quantidade,arquivo_csv,
                numero_linha)
            values (?,?,?,?,?,?)
            """,
                classes);
        var x = d.distribuicao();
        if (x != null)
            banco.update(
                    """
                insert into fre_distribuicao_capital(id_documento,acionistas_pessoa_fisica,acionistas_pessoa_juridica,
                    investidores_institucionais,ordinarias_circulacao,percentual_ordinarias_circulacao,
                    preferenciais_circulacao,percentual_preferenciais_circulacao,total_circulacao,
                    percentual_total_circulacao,data_ultima_assembleia,arquivo_csv,numero_linha)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    x.idDocumento(),
                    x.acionistasPessoaFisica(),
                    x.acionistasPessoaJuridica(),
                    x.investidoresInstitucionais(),
                    x.ordinariasCirculacao(),
                    x.percentualOrdinariasCirculacao(),
                    x.preferenciaisCirculacao(),
                    x.percentualPreferenciaisCirculacao(),
                    x.totalCirculacao(),
                    x.percentualTotalCirculacao(),
                    x.dataUltimaAssembleia(),
                    x.arquivo(),
                    x.linha());
    }

    private static LocalDate data(Object valor) {
        return valor instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) valor;
    }
}
