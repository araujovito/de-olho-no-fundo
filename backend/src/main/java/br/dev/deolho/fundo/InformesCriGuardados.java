package br.dev.deolho.fundo;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class InformesCriGuardados {
    private final JdbcTemplate banco;

    InformesCriGuardados(JdbcTemplate banco) {
        this.banco = banco;
    }

    void observarFalha(
            InformeCriCvm.Tipo tipo,
            java.time.LocalDate competencia,
            java.net.URI fonte,
            String sha,
            java.time.Instant coleta) {
        VigenciaSecuritizacao.observarFalha(banco, tipo, competencia, fonte, sha, coleta);
    }

    /** Snapshot integral de uma competência; a troca silenciosa de uma versão do ZIP é barrada. */
    @Transactional
    public boolean gravar(InformeCriCvm.Lote lote) {
        int novas = banco.update(
                """
                insert into %s(competencia,fonte_url,arquivo_sha256,coletado_em,emissoes,classes,sha_recorte)
                values (?,?,?,?,?,?,?) on conflict (competencia) do nothing
                """
                        .formatted(lote.tipo().tabela("lote")),
                lote.competencia(),
                lote.fonte().toString(),
                lote.sha256(),
                OffsetDateTime.ofInstant(lote.coleta(), ZoneOffset.UTC),
                lote.emissoes().size(),
                lote.classes().size(),
                RecorteSecuritizacao.hash(lote));
        if (novas == 0) {
            String sha = banco.queryForObject(
                    "select arquivo_sha256 from " + lote.tipo().tabela("lote") + " where competencia=? for update",
                    String.class,
                    lote.competencia());
            if (!lote.sha256().equals(sha)) {
                VigenciaSecuritizacao.observar(banco, lote);
                throw new IllegalStateException(
                        "Competência " + lote.tipo() + " já carregada com outro ZIP: revisão explícita necessária");
            }
            return false;
        }
        inserirDetalhes(lote);
        return true;
    }

    /** Exclusivamente para a revisão já validada e arquivada, dentro da mesma transação. */
    void substituirRevisado(InformeCriCvm.Lote lote, String shaAnterior) {
        if (!org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("Substituição exige transação de revisão");
        // Preserve a PK da competência: snapshots PCIP/MXRF têm FK para o lote, mas conservam o SHA anterior.
        int alteradas = banco.update(
                """
                update %s set fonte_url=?,arquivo_sha256=?,coletado_em=?,emissoes=?,classes=?,sha_recorte=?
                where competencia=? and arquivo_sha256=?
                """
                        .formatted(lote.tipo().tabela("lote")),
                lote.fonte().toString(),
                lote.sha256(),
                OffsetDateTime.ofInstant(lote.coleta(), ZoneOffset.UTC),
                lote.emissoes().size(),
                lote.classes().size(),
                RecorteSecuritizacao.hash(lote),
                lote.competencia(),
                shaAnterior);
        if (alteradas != 1) throw new IllegalStateException("Versão anterior mudou durante revisão");
        for (var parte : java.util.List.of("classe", "emissao"))
            banco.update("delete from " + lote.tipo().tabela(parte) + " where competencia=?", lote.competencia());
        inserirDetalhes(lote);
    }

    private void inserirDetalhes(InformeCriCvm.Lote lote) {
        banco.batchUpdate(
                """
                insert into %s(competencia,cnpj_emissora,certificado,versao,data_entrega,emissao,
                    registro_geral,registro_ativo_passivo,registro_creditos,creditos,creditos_a_vencer_sem_atraso,
                    creditos_a_vencer_com_atraso,creditos_vencidos,reducao_valor_recuperacao,parcelas_atraso,nao_pagos)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """
                        .formatted(lote.tipo().tabela("emissao")),
                lote.emissoes(),
                500,
                (ps, e) -> {
                    var g = e.geral();
                    var a = e.ativoPassivo();
                    var c = e.creditos();
                    ps.setObject(1, lote.competencia());
                    ps.setString(2, g.chave().cnpj());
                    ps.setString(3, g.chave().certificado());
                    ps.setInt(4, g.versao());
                    ps.setObject(5, g.entrega());
                    ps.setString(6, g.emissao());
                    ps.setInt(7, g.registro());
                    ps.setObject(8, a == null ? null : a.registro());
                    ps.setObject(9, c == null ? null : c.registro());
                    ps.setBigDecimal(10, a == null ? null : a.creditos());
                    ps.setBigDecimal(11, a == null ? null : a.semAtraso());
                    ps.setBigDecimal(12, a == null ? null : a.comAtraso());
                    ps.setBigDecimal(13, a == null ? null : a.vencidos());
                    ps.setBigDecimal(14, a == null ? null : a.reducao());
                    ps.setBigDecimal(15, c == null ? null : c.parcelasAtraso());
                    ps.setBigDecimal(16, c == null ? null : c.naoPagos());
                });
        banco.batchUpdate(
                """
                insert into %s(competencia,cnpj_emissora,certificado,registro_classe,codigo_cetip,
                    codigo_isin,serie,classe,situacao) values (?,?,?,?,?,?,?,?,?)
                """
                        .formatted(lote.tipo().tabela("classe")),
                lote.classes(),
                500,
                (ps, c) -> {
                    ps.setObject(1, lote.competencia());
                    ps.setString(2, c.chave().cnpj());
                    ps.setString(3, c.chave().certificado());
                    ps.setInt(4, c.registro());
                    ps.setString(5, c.codigo());
                    ps.setString(6, c.isin());
                    ps.setString(7, c.serie());
                    ps.setString(8, c.classe());
                    ps.setString(9, c.situacao());
                });
    }
}
