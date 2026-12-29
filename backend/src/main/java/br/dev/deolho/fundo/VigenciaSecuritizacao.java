package br.dev.deolho.fundo;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Evidência de fonte mensal observada; nunca substitui o lote nem reativa por replay. */
final class VigenciaSecuritizacao {
    enum Situacao {
        SEM_LOTE,
        VIGENTE,
        FONTE_DIVERGENTE,
        FONTE_PENDENTE;

        boolean bloqueada() {
            return this == FONTE_DIVERGENTE || this == FONTE_PENDENTE;
        }
    }

    private VigenciaSecuritizacao() {}

    static Situacao situacao(JdbcTemplate banco, InformeCriCvm.Tipo tipo, LocalDate competencia) {
        if (competencia == null || competencia.getDayOfMonth() != 1)
            throw new IllegalArgumentException("Competência mensal obrigatória");
        return Situacao.valueOf(banco.queryForObject(
                """
                with lote as (select arquivo_sha256 from %s where competencia=?),
                limite as (select coalesce(max(r.observacao_id),0) as id
                    from radar_fonte_revisao r join lote l on l.arquivo_sha256=r.sha_novo
                    where r.tipo=? and r.competencia=?),
                pendencias as (select o.estado from radar_fonte_observacao o cross join limite
                    where o.tipo=? and o.competencia=? and o.id>limite.id)
                select case
                    when not exists(select 1 from lote) then 'SEM_LOTE'
                    when exists(select 1 from pendencias where estado='RECORTE_DIVERGENTE') then 'FONTE_DIVERGENTE'
                    when exists(select 1 from pendencias where estado='PENDENTE_LEITURA') then 'FONTE_PENDENTE'
                    else 'VIGENTE' end
                """
                        .formatted(tipo.tabela("lote")),
                String.class,
                competencia,
                tipo.name(),
                competencia,
                tipo.name(),
                competencia));
    }

    /** Ordem: lote (se necessário), depois exclusão mútua por tipo/mês, também usada pelo observador. */
    static void travarObservacao(JdbcTemplate banco, InformeCriCvm.Tipo tipo, LocalDate competencia) {
        int periodo = Math.toIntExact(competencia.getYear() * 12L + competencia.getMonthValue());
        banco.queryForObject(
                "select pg_advisory_xact_lock(?,?)",
                (r, i) -> true,
                tipo == InformeCriCvm.Tipo.CRI ? 6023501 : 6023502,
                periodo);
    }

    static boolean evidenciaDivergente(JdbcTemplate banco, InformeCriCvm.Tipo tipo, LocalDate competencia) {
        return situacao(banco, tipo, competencia).bloqueada();
    }

    static void observar(JdbcTemplate banco, InformeCriCvm.Lote lote) {
        observar(
                banco,
                lote.tipo(),
                lote.competencia(),
                lote.fonte(),
                lote.sha256(),
                lote.coleta(),
                RecorteSecuritizacao.hash(lote));
    }

    static void observarFalha(
            JdbcTemplate banco, InformeCriCvm.Tipo tipo, LocalDate competencia, URI fonte, String sha, Instant coleta) {
        observar(banco, tipo, competencia, fonte, sha, coleta, null);
    }

    private static void observar(
            JdbcTemplate banco,
            InformeCriCvm.Tipo tipo,
            LocalDate mes,
            URI fonte,
            String sha,
            Instant coleta,
            String observado) {
        if (mes == null
                || mes.getDayOfMonth() != 1
                || !tipo.fonte(mes.getYear()).equals(fonte)
                || sha == null
                || !sha.matches("[0-9a-f]{64}")
                || coleta == null) throw new IllegalArgumentException("Fonte observada inválida");
        // Nova transação, sem travar lote (o chamador pode mantê-lo bloqueado). Somente dados comprometidos
        // são usados. Não há FK à linha bloqueada, mas sua identidade é conferida na mesma leitura.
        var tx = new TransactionTemplate(
                new DataSourceTransactionManager(Objects.requireNonNull(banco.getDataSource())));
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        tx.executeWithoutResult(s -> {
            // Leia o lote comprometido somente depois da trava de observação. A troca explícita
            // usa a mesma trava após obter o lote; o observador não espera um lock de linha.
            travarObservacao(banco, tipo, mes);
            var aceitos = banco.query(
                    """
                    select arquivo_sha256,fonte_url,emissoes,classes,sha_recorte from %s where competencia=?
                    """
                            .formatted(tipo.tabela("lote")),
                    (r, i) -> new Aceito(
                            r.getString("arquivo_sha256"),
                            r.getString("fonte_url"),
                            r.getInt("emissoes"),
                            r.getInt("classes"),
                            r.getString("sha_recorte")),
                    mes);
            if (aceitos.isEmpty()) return; // não inventar conflito para mês sem lote comprometido
            var aceito = aceitos.getFirst();
            if (sha.equals(aceito.sha())) return;
            String hashAceito = null;
            String estado = "PENDENTE_LEITURA";
            if (observado != null && fonte.toString().equals(aceito.fonte())) {
                try {
                    hashAceito =
                            RecorteSecuritizacao.hashGuardado(banco, tipo, mes, aceito.emissoes(), aceito.classes());
                    if (aceito.hashRecorte() == null || aceito.hashRecorte().equals(hashAceito))
                        estado = hashAceito.equals(observado) ? "RECORTE_IDENTICO" : "RECORTE_DIVERGENTE";
                } catch (IllegalStateException | org.springframework.dao.IncorrectResultSizeDataAccessException e) {
                    // recorte aceito incompleto, não concluir diferença sem evidência integral
                }
            }
            banco.update(
                    """
                    insert into radar_fonte_observacao(tipo,competencia,sha_aceito,sha_observado,coletado_em,
                       fonte_url,estado,sha_recorte_aceito,sha_recorte_observado)
                    values (?,?,?,?,?,?,?,?,?)
                    """,
                    tipo.name(),
                    mes,
                    aceito.sha(),
                    sha,
                    coleta.atOffset(ZoneOffset.UTC),
                    fonte.toString(),
                    estado,
                    hashAceito,
                    "PENDENTE_LEITURA".equals(estado) ? null : observado);
        });
    }

    private record Aceito(String sha, String fonte, int emissoes, int classes, String hashRecorte) {}
}
