package br.dev.deolho.fundo;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class ConciliacaoPcip11 {
    private final JdbcTemplate banco;
    private final ObjectMapper json;

    ConciliacaoPcip11(JdbcTemplate banco, ObjectMapper json) {
        this.banco = banco;
        this.json = json;
    }

    record Consulta(String ticker, LocalDate dataReferencia, String situacao, String snapshotSha256) {}

    private record Snapshot(
            long id,
            String sha,
            String resultado,
            boolean fontesValidas,
            int versaoInforme,
            String conteudoInformeSha,
            byte[] pdf,
            OffsetDateTime revisadoEm,
            OffsetDateTime revogadoEm) {}

    @Transactional
    public long importar(ConciliacaoPcipAmostra amostra, byte[] resultado, Instant agora) {
        amostra.exigirRegistrada();
        if (!amostra.shaSnapshot().equals(CsvCvm.sha256(resultado)))
            throw new IllegalArgumentException("JSON diferente do resultado auditado desta competência");
        travar();
        banco.update(
                """
                insert into conciliacao_pcip_snapshot(data_referencia,competencia_cri,versao_informe,sha256_informe,
                    conteudo_informe_sha256,documento_relatorio,versao_relatorio,sha256_relatorio,sha256_cri,
                    conteudo_sha256,resultado_json,importado_em)
                select i.data_referencia,c.competencia,i.versao,i.arquivo_sha256,i.conteudo_sha256,
                       d.id,d.versao,d.arquivo_sha256,c.arquivo_sha256,?,?,?
                from informe_trimestral_fii i
                join radar_cri_lote c on c.competencia=date_trunc('month',i.data_referencia)::date
                join documento_fundosnet d on d.cnpj_fundo=i.cnpj_classe and d.competencia=c.competencia
                where i.cnpj_classe=? and i.data_referencia=? and i.versao=1 and i.arquivo_sha256=?
                  and c.arquivo_sha256=? and d.id=? and d.versao=1 and d.arquivo_sha256=?
                on conflict (data_referencia,conteudo_sha256) do nothing
                """,
                amostra.shaSnapshot(),
                new String(resultado, StandardCharsets.UTF_8),
                utc(agora),
                ConciliacaoPcipAmostra.CNPJ,
                amostra.referencia(),
                ConciliacaoPcipAmostra.SHA_FII,
                ConciliacaoPcipAmostra.SHA_CRI,
                amostra.idRelatorio(),
                amostra.shaRelatorio());
        var s = vigente(amostra);
        if (s == null || !s.sha().equals(amostra.shaSnapshot()) || !conferido(amostra, s))
            throw new IllegalStateException("Fontes locais ausentes, divergentes ou substituídas");
        return s.id();
    }

    @Transactional
    public void revisar(
            ConciliacaoPcipAmostra a,
            String snapshot,
            String fii,
            String pdf,
            String cri,
            String parecer,
            Instant agora) {
        exigirRevisao(a, snapshot, fii, pdf, cri, parecer);
        travar();
        var s = vigente(a);
        if (s == null || !conferido(a, s) || s.revogadoEm() != null)
            throw new IllegalStateException("Snapshot ausente, revogado ou com fontes divergentes");
        banco.update(
                """
                insert into conciliacao_pcip_revisao(snapshot_id,conteudo_sha256,parecer,revisado_em)
                values (?,?,?,?) on conflict (snapshot_id) do nothing
                """,
                s.id(),
                snapshot,
                parecer.strip(),
                utc(agora));
    }

    static void exigirRevisao(
            ConciliacaoPcipAmostra a, String snapshot, String fii, String pdf, String cri, String parecer) {
        a.exigirRegistrada();
        if (!a.shaSnapshot().equals(snapshot)
                || !ConciliacaoPcipAmostra.SHA_FII.equals(fii)
                || !a.shaRelatorio().equals(pdf)
                || !ConciliacaoPcipAmostra.SHA_CRI.equals(cri)
                || parecer == null
                || parecer.strip().length() < 20
                || parecer.strip().length() > 2000)
            throw new IllegalArgumentException(
                    "Informe os quatro hashes conferidos e um parecer de 20 a 2000 caracteres");
    }

    @Transactional
    public boolean revogar(ConciliacaoPcipAmostra a, String hash, Instant agora) {
        a.exigirRegistrada();
        travar();
        var s = vigente(a);
        if (s == null || !s.sha().equals(hash)) throw new IllegalArgumentException("Snapshot não localizado");
        return banco.update(
                        """
                update conciliacao_pcip_revisao set revogado_em=?
                where snapshot_id=? and revogado_em is null
                """,
                        utc(agora),
                        s.id())
                == 1;
    }

    @Transactional
    public void invalidarRelatorio(ConciliacaoPcipAmostra amostra, Instant agora) {
        amostra.exigirRegistrada();
        // Não há fundo/snapshot se a primeira coleta falhar; não registrar revisão nem invalidar outra
        // classe.
        var ticker = banco.queryForList(
                "select ticker from fundo where cnpj=? for update", String.class, ConciliacaoPcipAmostra.CNPJ);
        if (ticker.isEmpty()) return;
        if (!ticker.equals(List.of("PCIP11"))) throw new IllegalStateException("Identidade PCIP11 divergente");
        banco.update(
                """
                update conciliacao_pcip_snapshot set invalidado_em=?
                where data_referencia=? and documento_relatorio=? and invalidado_em is null
                """,
                utc(agora),
                amostra.referencia(),
                amostra.idRelatorio());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Consulta consultar(ConciliacaoPcipAmostra a) {
        a.exigirRegistrada();
        var s = vigente(a);
        return consultar(a, s);
    }

    private Consulta consultar(ConciliacaoPcipAmostra a, Snapshot s) {
        String estado = s == null
                ? "SEM_CONCILIACAO"
                : !conferido(a, s)
                        ? "FONTES_DIVERGENTES_OU_DESATUALIZADAS"
                        : s.revogadoEm() != null
                                ? "REVOGADO"
                                : s.revisadoEm() == null ? "PENDENTE_REVISAO" : "REVISADO";
        return new Consulta("PCIP11", a.referencia(), estado, s == null ? null : s.sha());
    }

    private boolean conferido(ConciliacaoPcipAmostra a, Snapshot s) {
        if (!s.fontesValidas()
                || !a.shaSnapshot().equals(s.sha())
                || !s.sha().equals(CsvCvm.sha256(s.resultado().getBytes(StandardCharsets.UTF_8)))
                || !a.shaRelatorio().equals(CsvCvm.sha256(s.pdf()))
                || VigenciaSecuritizacao.situacao(
                                banco, InformeCriCvm.Tipo.CRI, a.referencia().withDayOfMonth(1))
                        .bloqueada()
                || VigenciaInformeFii.evidenciaDivergente(
                        banco, ConciliacaoPcipAmostra.CNPJ, a.referencia(), s.versaoInforme(), false)) return false;
        return IntegridadePcip11.conferir(banco, a.referencia(), s.versaoInforme(), s.conteudoInformeSha(), dados(s));
    }

    private Snapshot vigente(ConciliacaoPcipAmostra a) {
        return banco
                .query(
                        """
                select s.id,s.conteudo_sha256,s.resultado_json,r.revisado_em,r.revogado_em,
                       s.versao_informe,s.conteudo_informe_sha256,d.arquivo,
                       (s.invalidado_em is null and s.regra='pcip-codigo-chave-classe-mtm-v2'
                        and s.versao_informe=1 and s.versao_relatorio=1
                        and c.arquivo_sha256=s.sha256_cri and s.sha256_cri=?
                        and s.sha256_informe=? and s.sha256_relatorio=? and s.documento_relatorio=?
                        and d.status='AC' and d.formato='PDF' and d.tipo='Relatório Gerencial'
                        and d.competencia=s.competencia_cri
                        and d.data_referencia_texto=to_char(s.data_referencia,'DD/MM/YYYY') and
                        d.fonte_url=('https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=' || d.id)
                        and not exists (select 1 from documento_fundosnet_divergente v where v.documento_id=d.id)
                        and not exists (select 1 from documento_fundosnet novo
                            where novo.cnpj_fundo=d.cnpj_fundo and novo.competencia=d.competencia and novo.tipo=d.tipo
                            and (novo.versao>d.versao or (novo.id<>d.id and novo.status='AC')))
                        and not exists (select 1 from informe_trimestral_fii novo
                            where novo.cnpj_classe=s.cnpj_classe and novo.data_referencia=s.data_referencia
                            and novo.versao>s.versao_informe)) as fontes_validas
                from conciliacao_pcip_snapshot s
                join documento_fundosnet d on d.id=s.documento_relatorio
                join radar_cri_lote c on c.competencia=s.competencia_cri
                left join conciliacao_pcip_revisao r on r.snapshot_id=s.id
                where s.data_referencia=? order by s.id desc limit 1
                """,
                        (rs, n) -> new Snapshot(
                                rs.getLong("id"),
                                rs.getString("conteudo_sha256"),
                                rs.getString("resultado_json"),
                                rs.getBoolean("fontes_validas"),
                                rs.getInt("versao_informe"),
                                rs.getString("conteudo_informe_sha256"),
                                rs.getBytes("arquivo"),
                                rs.getObject("revisado_em", OffsetDateTime.class),
                                rs.getObject("revogado_em", OffsetDateTime.class)),
                        ConciliacaoPcipAmostra.SHA_CRI,
                        ConciliacaoPcipAmostra.SHA_FII,
                        a.shaRelatorio(),
                        a.idRelatorio(),
                        a.referencia())
                .stream()
                .findFirst()
                .orElse(null);
    }

    private JsonNode dados(Snapshot s) {
        try {
            return json.readTree(s.resultado());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Snapshot auditado inválido", e);
        }
    }

    private void travar() {
        if (!banco.queryForList(
                        "select ticker from fundo where cnpj=? for update", String.class, ConciliacaoPcipAmostra.CNPJ)
                .equals(List.of("PCIP11"))) throw new IllegalStateException("Identidade PCIP11 divergente");
    }

    private static OffsetDateTime utc(Instant agora) {
        return agora.atOffset(ZoneOffset.UTC);
    }
}
