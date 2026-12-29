package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.LeitorCda;
import br.dev.deolho.fundo.carteira.conciliacao.HistoricoDePares;
import br.dev.deolho.fundo.carteira.conciliacao.MotorConciliacao;
import br.dev.deolho.fundo.carteira.devedor.ConciliacaoPlana;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import br.dev.deolho.fundo.fundosnet.TipoColetado;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Concilia cada competência trimestral (CDA × Relatório Gerencial da mesma data, os dois vigentes e aceitos), em
 * ordem, com o histórico dos trimestres anteriores, e grava o resultado em versões.
 *
 * <p>O histórico é montado nesta mesma passada, do primeiro trimestre conciliável ao último; não é lido do banco.
 * Assim um trimestre antigo que ganha documento (ou uma regra que muda) refaz a cadeia inteira, e cada trimestre cuja
 * conciliação mudou ganha versão nova. O mesmo conteúdo não grava nada.
 */
@Service
class ConciliacoesGravadas {
    private final JdbcTemplate banco;
    private final ArquivosFundosNet arquivos;
    private final LeitorCda leitor;
    private final RelatoriosGerenciaisImportados relatorios;
    private final ObjectMapper json = new ObjectMapper();

    ConciliacoesGravadas(
            JdbcTemplate banco,
            ArquivosFundosNet arquivos,
            LeitorCda leitor,
            RelatoriosGerenciaisImportados relatorios) {
        this.banco = banco;
        this.arquivos = arquivos;
        this.leitor = leitor;
        this.relatorios = relatorios;
    }

    /** @param nova falso quando a competência já tinha uma versão com o mesmo conteúdo */
    record Gravacao(YearMonth competencia, int versao, boolean nova, ConciliacaoPlana plana) {}

    /** Competência com CDA que não pôde ser conciliada, e por quê. */
    /**
     * Uma competência com CDA que ficou sem conciliação.
     *
     * @param motivoGravado verdadeiro quando o motivo já está registrado nas verificações do documento (relatório ou
     *                      CDA recusados na leitura): é resultado da regra, não falha da importação
     */
    record Pulada(YearMonth competencia, String motivo, boolean motivoGravado) {}

    record Execucao(List<Gravacao> gravadas, List<Pulada> puladas) {}

    /** Concilia todas as competências com CDA vigente e aceita, da mais antiga à mais recente. */
    @Transactional
    public Execucao conciliar(String cnpj, Instant agora) {
        banco.query(
                "select pg_advisory_xact_lock(hashtext(?))",
                (ResultSetExtractor<Void>) rs -> null,
                "conciliacao-publicacao:" + cnpj);
        var cdas = relatorios.vigentes(cnpj, TipoColetado.CDA);
        var doRelatorio = relatorios.vigentes(cnpj, TipoColetado.RELATORIO_GERENCIAL);
        var motor = new MotorConciliacao();
        var historico = HistoricoDePares.vazio();
        var competencias = new ArrayList<YearMonth>();
        var gravadas = new ArrayList<Gravacao>();
        var puladas = new ArrayList<Pulada>();
        for (var e : cdas.entrySet()) {
            var mes = e.getKey();
            long idCda = e.getValue();
            // Revoga versões de outra CDA quando a origem vigente muda, ainda que a nova seja recusada.
            banco.update(
                    """
                    update conciliacao_versao set apto_publicacao=false
                    where cnpj_fundo=? and competencia=? and documento_cda<>? and apto_publicacao
                    """,
                    cnpj,
                    mes.atDay(1),
                    idCda);
            // A aptidão da CDA é independente da existência ou qualidade do relatório gerencial.
            // Revogar também os trimestres que usaram essa competência como evidência histórica.
            if (!aceita(idCda)) {
                revogarCompetenciaEHistorico(cnpj, mes);
                puladas.add(new Pulada(mes, "a CDA vigente (id " + idCda + ") não foi aceita na importação", true));
                continue;
            }
            CarteiraCda cda;
            try {
                cda = leitor.ler(arquivos.carregar(idCda).conteudo(), "Fundos.NET id " + idCda);
            } catch (DocumentoRecusado ex) {
                // A CDA foi aceita na importação, mas já não é lida: manter a publicação fechada.
                revogarCompetenciaEHistorico(cnpj, mes);
                puladas.add(
                        new Pulada(mes, "a CDA vigente não é mais lida pelo leitor atual: " + ex.getMessage(), false));
                continue;
            }
            if (!cda.permiteConciliacaoPublica()) {
                revogarCompetenciaEHistorico(cnpj, mes);
                puladas.add(new Pulada(mes, "CDA com posição sob confidencialidade; conciliação não publicada", false));
                continue;
            }
            var idRelatorio = doRelatorio.get(mes);
            if (idRelatorio == null) {
                puladas.add(new Pulada(mes, "sem Relatório Gerencial vigente de " + mes + " guardado", false));
                continue;
            }
            var relatorio = relatorios.lido(idRelatorio);
            if (relatorio.isEmpty()) {
                puladas.add(new Pulada(
                        mes, "o Relatório Gerencial vigente (id " + idRelatorio + ") foi recusado na extração", true));
                continue;
            }
            var resultado = motor.conciliar(cda, relatorio.get(), historico);
            var plana = ConciliacaoPlana.de(cnpj, idCda, idRelatorio, cda, relatorio.get(), resultado, competencias);
            gravadas.add(gravar(plana, agora));
            historico = historico.com(resultado);
            competencias.add(mes);
        }
        return new Execucao(gravadas, puladas);
    }

    private void revogarCompetenciaEHistorico(String cnpj, YearMonth mes) {
        banco.update(
                """
                update conciliacao_versao set apto_publicacao=false
                where cnpj_fundo=? and (competencia=? or jsonb_exists(historico, ?)) and apto_publicacao
                """,
                cnpj,
                mes.atDay(1),
                mes.toString());
    }

    private boolean aceita(long idCda) {
        return Boolean.TRUE.equals(banco.queryForObject(
                "select exists(select 1 from carteira_cda where documento_id=?)", Boolean.class, idCda));
    }

    Gravacao gravar(ConciliacaoPlana c, Instant agora) {
        // Duas execuções ao mesmo tempo não criam duas versões iguais da mesma competência
        banco.query(
                "select pg_advisory_xact_lock(hashtext(?))",
                (ResultSetExtractor<Void>) rs -> null,
                "conciliacao:" + c.cnpjFundo() + ":" + c.competencia());
        var sha = c.conteudoSha256();
        var ultima = banco.query(
                """
                select versao, case when apto_publicacao then conteudo_sha256 else '' end from conciliacao_versao
                where cnpj_fundo=? and competencia=? order by versao desc limit 1
                """,
                (rs, i) -> Map.entry(rs.getInt(1), rs.getString(2)),
                c.cnpjFundo(),
                c.competencia().atDay(1));
        if (!ultima.isEmpty() && ultima.getFirst().getValue().equals(sha))
            return new Gravacao(c.competencia(), ultima.getFirst().getKey(), false, c);
        int versao = ultima.isEmpty() ? 1 : ultima.getFirst().getKey() + 1;
        long id = banco.queryForObject(
                """
                insert into conciliacao_versao(cnpj_fundo,competencia,versao,regra,tolerancia_so_valor_milhoes,
                    tolerancia_cota_relativa,historico,documento_cda,documento_relatorio,patrimonio_liquido_cda,
                    total_relatorio_milhoes,valor_conciliavel_milhoes,valor_conciliado_milhoes,fracao_conciliada,
                    conteudo_sha256,importado_em,apto_publicacao)
                values (?,?,?,?,?,?,?::jsonb,?,?,?,?,?,?,?,?,?,true) returning id
                """,
                Long.class,
                c.cnpjFundo(),
                c.competencia().atDay(1),
                versao,
                c.regra(),
                c.tolerancias().soValorMilhoes(),
                c.tolerancias().cotaRelativa(),
                texto(c.historico().stream().map(YearMonth::toString).toList()),
                c.documentoCda(),
                c.documentoRelatorio(),
                c.patrimonioLiquidoCda(),
                c.totalRelatorioMilhoes(),
                c.valorConciliavelMilhoes(),
                c.valorConciliadoMilhoes(),
                c.fracaoConciliada(),
                sha,
                OffsetDateTime.ofInstant(agora, ZoneOffset.UTC));
        banco.batchUpdate(
                """
                insert into conciliacao_par(versao_id,ordem,etapa,etapa_descricao,confianca,candidatos,
                    concordancia_historico,motivo_historico,regra,erro_normalizado,valor_relatorio_milhoes,
                    valor_cda_milhoes,percentual_pl_relatorio,percentual_pl_cda,taxa_relatorio,taxa_cda,posicao)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                c.pares().stream()
                        .map(p -> new Object[] {
                            id,
                            p.ordem(),
                            p.etapa(),
                            p.etapaDescricao(),
                            p.confianca(),
                            p.candidatos(),
                            p.concordanciaHistorico(),
                            p.motivoHistorico(),
                            p.regra(),
                            p.erroNormalizado(),
                            p.valorRelatorioMilhoes(),
                            p.valorCdaMilhoes(),
                            p.percentualPlRelatorio(),
                            p.percentualPlCda(),
                            p.taxaRelatorio(),
                            p.taxaCda(),
                            p.posicao()
                        })
                        .toList());
        banco.batchUpdate(
                """
                insert into conciliacao_posicao(versao_id,ordem,caminho_xml,bloco,descricao,emissor_cnpj,emissor_nome,
                    cnpj_fundo_investido,vencimento,remuneracao,valor,percentual_pl,situacao,par,motivo_sobra,
                    detalhe_sobra)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                c.posicoes().stream()
                        .map(p -> new Object[] {
                            id,
                            p.ordem(),
                            p.caminhoXml(),
                            p.bloco(),
                            p.descricao(),
                            p.emissorCnpj(),
                            p.emissorNome(),
                            p.cnpjFundoInvestido(),
                            p.vencimento(),
                            p.remuneracao(),
                            p.valor(),
                            p.percentualPl(),
                            p.situacao().name(),
                            p.par(),
                            p.motivoSobra(),
                            p.detalheSobra()
                        })
                        .toList());
        banco.batchUpdate(
                """
                insert into conciliacao_linha(versao_id,ordem,devedor,setor,regiao,garantia,tipo,tipo_informado,
                    indexador,taxa,valor_milhoes,percentual_pl,pagina,x0,y0,x1,y1,situacao,par,motivo_sobra,
                    detalhe_sobra)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                c.linhas().stream()
                        .map(l -> new Object[] {
                            id,
                            l.ordem(),
                            l.devedor(),
                            l.setor(),
                            l.regiao(),
                            l.garantia(),
                            l.tipo(),
                            l.tipoInformado(),
                            l.indexador(),
                            l.taxa(),
                            l.valorMilhoes(),
                            l.percentualPl(),
                            l.pagina(),
                            l.x0(),
                            l.y0(),
                            l.x1(),
                            l.y1(),
                            l.situacao().name(),
                            l.par(),
                            l.motivoSobra(),
                            l.detalheSobra()
                        })
                        .toList());
        banco.batchUpdate(
                """
                insert into conciliacao_divergencia(versao_id,ordem,tipo,relatorio_informa,cda_informa,redacao,linhas,
                    posicao)
                values (?,?,?,?,?,?,?::jsonb,?)
                """,
                c.divergencias().stream()
                        .map(d -> new Object[] {
                            id,
                            d.ordem(),
                            d.tipo(),
                            d.relatorioInforma(),
                            d.cdaInforma(),
                            d.redacao(),
                            texto(d.linhas()),
                            d.posicao()
                        })
                        .toList());
        return new Gravacao(c.competencia(), versao, true, c);
    }

    private String texto(Object valor) {
        try {
            return json.writeValueAsString(valor);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
