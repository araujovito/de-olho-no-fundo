package br.dev.deolho.fundo;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.springframework.jdbc.core.JdbcTemplate;

/** Inventário agregado dos registros locais. Não mede a cobertura das fontes externas. */
final class EvidenciasOperacionaisLocais {
    private EvidenciasOperacionaisLocais() {}

    enum Estado {
        SEM_REGISTRO_LOCAL,
        EVIDENCIA_LOCAL_PARCIAL,
        INCONSISTENTE_LOCAL,
        FONTE_CONTESTADA
    }

    record Radar(
            Estado estado,
            LocalDate competencia,
            VigenciaSecuritizacao.Situacao vigenciaFonte,
            Long emissoesDeclaradasNoLote,
            Long emissoesPersistidas,
            Long emissoesSemRegistroAtivoPassivo,
            Long emissoesSemRegistroCreditos,
            Long classesDeclaradasNoLote,
            Long classesPersistidas,
            Long classesSemCodigoCetip,
            Boolean hashSemanticoRegistrado) {}

    record Eventos(
            Estado estado,
            long eventosRegistrados,
            long eventosSemVersao,
            long eventosUltimaVersaoCancelada,
            long eventosSemMesmoArquivoDeIdentidade,
            long eventosComFonteMensalBloqueada,
            long eventosComPdfFonteDivergente,
            long arquivosFonteVersionados,
            long documentosFonteComMultiplosHashes,
            OffsetDateTime ultimoRegistroEm) {}

    record PdfsAlertas(
            Estado estado,
            long pdfsAtivosGuardados,
            long pdfsAtivosIlegiveis,
            long pdfsAtivosSemTextoExtraido,
            long pdfsAtivosSemNenhumaVerificacao,
            OffsetDateTime ultimoDownloadEm) {}

    record Inventario(
            boolean coberturaExternaNaoVerificada,
            boolean falhasAntesDeRegistroNaoMedidas,
            Radar cri,
            Radar cra,
            Eventos eventos,
            PdfsAlertas pdfsAlertas) {}

    static Radar radar(
            JdbcTemplate banco,
            InformeCriCvm.Tipo tipo,
            LocalDate competencia,
            VigenciaSecuritizacao.Situacao vigencia) {
        if (competencia == null) {
            return new Radar(Estado.SEM_REGISTRO_LOCAL, null, vigencia, null, null, null, null, null, null, null, null);
        }
        return banco.queryForObject(
                """
                with emissoes as (
                    select count(*) as total,
                           count(*) filter(where registro_ativo_passivo is null) as sem_ap,
                           count(*) filter(where registro_creditos is null) as sem_creditos
                    from %s where competencia=?
                ), classes as (
                    select count(*) as total,
                           count(*) filter(where codigo_cetip is null or btrim(codigo_cetip)='') as sem_cetip
                    from %s where competencia=?
                )
                select l.emissoes, e.total, e.sem_ap, e.sem_creditos, l.classes, c.total, c.sem_cetip,
                       l.sha_recorte is not null
                from %s l cross join emissoes e cross join classes c where l.competencia=?
                """
                        .formatted(tipo.tabela("emissao"), tipo.tabela("classe"), tipo.tabela("lote")),
                (r, i) -> new Radar(
                        estadoRadar(vigencia, r.getLong(1), r.getLong(2), r.getLong(5), r.getLong(6)),
                        competencia,
                        vigencia,
                        r.getLong(1),
                        r.getLong(2),
                        r.getLong(3),
                        r.getLong(4),
                        r.getLong(5),
                        r.getLong(6),
                        r.getLong(7),
                        r.getBoolean(8)),
                competencia,
                competencia,
                competencia);
    }

    static Estado estadoRadar(
            VigenciaSecuritizacao.Situacao vigencia,
            long emissoes,
            long persistidas,
            long classes,
            long persistidasClasses) {
        if (vigencia.bloqueada()) return Estado.FONTE_CONTESTADA;
        if (emissoes != persistidas || classes != persistidasClasses) return Estado.INCONSISTENTE_LOCAL;
        return Estado.EVIDENCIA_LOCAL_PARCIAL;
    }

    static Eventos eventos(JdbcTemplate banco) {
        return banco.queryForObject(
                """
                with lotes as (
                    select 'CRI' as tipo, competencia, arquivo_sha256 from radar_cri_lote
                    union all
                    select 'CRA' as tipo, competencia, arquivo_sha256 from radar_cra_lote
                ), identidades as (
                    select distinct e.tipo,e.competencia_identidade
                    from radar_evento_credito e
                ), vigencias as (
                    select i.tipo,i.competencia_identidade,
                        exists(select 1 from radar_fonte_observacao o
                               where o.tipo=i.tipo and o.competencia=i.competencia_identidade
                                 and o.estado in ('RECORTE_DIVERGENTE','PENDENTE_LEITURA')
                                 and o.id > coalesce((select max(r.observacao_id)
                                    from radar_fonte_revisao r where r.tipo=i.tipo
                                      and r.competencia=i.competencia_identidade
                                      and r.sha_novo=l.arquivo_sha256),0))
                                 and l.arquivo_sha256 is not null as bloqueada
                    from identidades i
                    left join lotes l on l.tipo=i.tipo and l.competencia=i.competencia_identidade
                ), ultimas as (
                    select distinct on (evento_id) evento_id, acao, registrado_em, documento_id, fonte_sha256
                    from radar_evento_credito_versao order by evento_id,versao desc
                )
                select count(*) as eventos,
                    count(*) filter(where u.evento_id is null) as sem_versao,
                    count(*) filter(where u.acao='CANCELAMENTO') as cancelado,
                    count(*) filter(where l.arquivo_sha256 is null
                         or l.arquivo_sha256<>e.sha256_identidade) as sem_mesmo_arquivo,
                    count(*) filter(where v.bloqueada) as fonte_bloqueada,
                    count(*) filter(where exists(select 1 from radar_evento_fonte f
                        where f.documento_id=u.documento_id and f.sha256<>u.fonte_sha256)) as pdf_divergente,
                    (select count(*) from radar_evento_fonte) as fontes,
                    (select count(*) from (select documento_id from radar_evento_fonte
                        group by documento_id having count(*)>1) ids) as documentos_multiplos_hashes,
                    (select max(registrado_em) from radar_evento_credito_versao) as ultimo_registro
                from radar_evento_credito e
                left join ultimas u on u.evento_id=e.id
                left join lotes l on l.tipo=e.tipo and l.competencia=e.competencia_identidade
                left join vigencias v on v.tipo=e.tipo and v.competencia_identidade=e.competencia_identidade
                """,
                (r, i) -> {
                    long eventos = r.getLong(1);
                    long semVersao = r.getLong(2);
                    long semArquivo = r.getLong(4);
                    long fonteBloqueada = r.getLong(5);
                    long pdfDivergente = r.getLong(6);
                    long fontes = r.getLong(7);
                    long documentosMultiplosHashes = r.getLong(8);
                    Estado estado = fonteBloqueada > 0 || semArquivo > 0 || documentosMultiplosHashes > 0
                            ? Estado.FONTE_CONTESTADA
                            : semVersao > 0
                                    ? Estado.INCONSISTENTE_LOCAL
                                    : eventos == 0 && fontes == 0
                                            ? Estado.SEM_REGISTRO_LOCAL
                                            : Estado.EVIDENCIA_LOCAL_PARCIAL;
                    return new Eventos(
                            estado,
                            eventos,
                            semVersao,
                            r.getLong(3),
                            semArquivo,
                            fonteBloqueada,
                            pdfDivergente,
                            fontes,
                            documentosMultiplosHashes,
                            r.getObject(9, OffsetDateTime.class));
                });
    }

    static PdfsAlertas pdfsAlertas(JdbcTemplate banco) {
        return banco.queryForObject(
                """
                select count(*), count(*) filter(where d.texto is null),
                    count(*) filter(where d.texto is not null and octet_length(d.texto)=0),
                    count(*) filter(where not exists(select 1 from alerta_verificacao v
                        where v.documento_id=d.documento_id)), max(d.baixado_em)
                from alerta_documento d where d.formato='PDF' and d.status='AC'
                """,
                (r, i) -> new PdfsAlertas(
                        r.getLong(1) == 0 ? Estado.SEM_REGISTRO_LOCAL : Estado.EVIDENCIA_LOCAL_PARCIAL,
                        r.getLong(1),
                        r.getLong(2),
                        r.getLong(3),
                        r.getLong(4),
                        r.getObject(5, OffsetDateTime.class)));
    }
}
