package br.dev.deolho.fundo;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class ConciliacaoMxrf11 {
    private final JdbcTemplate banco;
    private final ObjectMapper json;

    ConciliacaoMxrf11(JdbcTemplate banco, ObjectMapper json) {
        this.banco = banco;
        this.json = json;
    }

    record Consulta(String ticker, LocalDate dataReferencia, String situacao, Resumo resumo) {}

    record Historico(String ticker, Consulta de, Consulta ate, ComparacaoCarteiraMxrf11.Comparacao comparacao) {}

    record Fonte(String url, String sha256, Long documentoId, Integer versao, LocalDate competencia) {}

    record Resumo(
            String conteudoSha256,
            OffsetDateTime revisadoEm,
            Fonte informe,
            Fonte relatorio,
            Fonte cadastroCri,
            int lotesInforme,
            int lotesLigados,
            int lotesSemVinculo,
            int linhasRelatorio,
            int linhasRelatorioSemVinculo,
            BigDecimal totalInformeReais,
            BigDecimal valorInformeLigadoReais,
            BigDecimal valorInformeSemVinculoReais,
            BigDecimal fracaoInformeLigada,
            BigDecimal totalRelatorioMilhoes,
            Map<String, Integer> lotesPorEstado,
            Map<String, BigDecimal> valorInformePorEstadoReais) {}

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
    public long importar(ConciliacaoMxrfAmostra amostra, byte[] resultado, Instant agora) {
        if (!amostra.shaSnapshot().equals(CsvCvm.sha256(resultado)))
            throw new IllegalArgumentException("JSON diferente do resultado auditado desta competência");
        banco.update(
                """
                insert into conciliacao_mxrf_snapshot(data_referencia,competencia_cri,versao_informe,sha256_informe,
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
                ConciliacaoMxrfAmostra.CNPJ,
                amostra.referencia(),
                ConciliacaoMxrfAmostra.SHA_FII,
                ConciliacaoMxrfAmostra.SHA_CRI,
                amostra.idRelatorio(),
                amostra.shaRelatorio());
        var s = vigente(amostra.referencia());
        if (s == null || !s.sha().equals(amostra.shaSnapshot()) || !conferido(amostra, s))
            throw new IllegalStateException("Fontes locais ausentes, divergentes ou substituídas");
        return s.id();
    }

    @Transactional
    public void revisar(
            ConciliacaoMxrfAmostra a,
            String snapshot,
            String fii,
            String pdf,
            String cri,
            String parecer,
            Instant agora) {
        if (!a.shaSnapshot().equals(snapshot)
                || !ConciliacaoMxrfAmostra.SHA_FII.equals(fii)
                || !a.shaRelatorio().equals(pdf)
                || !ConciliacaoMxrfAmostra.SHA_CRI.equals(cri)
                || parecer == null
                || parecer.strip().length() < 20
                || parecer.strip().length() > 2000)
            throw new IllegalArgumentException(
                    "Informe os quatro hashes conferidos e um parecer de 20 a 2000 caracteres");
        var s = vigente(a.referencia());
        if (s == null || !conferido(a, s) || s.revogadoEm() != null)
            throw new IllegalStateException("Snapshot ausente, revogado ou com fontes divergentes");
        banco.update(
                """
                insert into conciliacao_mxrf_revisao(snapshot_id,conteudo_sha256,parecer,revisado_em)
                values (?,?,?,?) on conflict (snapshot_id) do nothing
                """,
                s.id(),
                snapshot,
                parecer.strip(),
                utc(agora));
    }

    @Transactional
    public boolean revogar(ConciliacaoMxrfAmostra a, String hash, Instant agora) {
        var s = vigente(a.referencia());
        if (s == null || !s.sha().equals(hash)) throw new IllegalArgumentException("Snapshot não localizado");
        return banco.update(
                        """
                update conciliacao_mxrf_revisao set revogado_em=?
                where snapshot_id=? and revogado_em is null
                """,
                        utc(agora),
                        s.id())
                == 1;
    }

    public void invalidarRelatorio(ConciliacaoMxrfAmostra amostra, Instant agora) {
        banco.update(
                """
                update conciliacao_mxrf_snapshot set invalidado_em=?
                where data_referencia=? and documento_relatorio=? and invalidado_em is null
                """,
                utc(agora),
                amostra.referencia(),
                amostra.idRelatorio());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Consulta consultar(ConciliacaoMxrfAmostra a) {
        var s = vigente(a.referencia());
        return consultar(a, s);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Historico comparar(ConciliacaoMxrfAmostra de, ConciliacaoMxrfAmostra ate) {
        if (!de.referencia().isBefore(ate.referencia()))
            throw new IllegalArgumentException("A competência inicial deve anteceder a final");
        var snapshotDe = vigente(de.referencia());
        var snapshotAte = vigente(ate.referencia());
        var consultaDe = consultar(de, snapshotDe);
        var consultaAte = consultar(ate, snapshotAte);
        var comparacao = consultaDe.resumo() == null || consultaAte.resumo() == null
                ? null
                : ComparacaoCarteiraMxrf11.comparar(
                        dados(snapshotDe),
                        dados(snapshotAte),
                        consultaDe.resumo().totalInformeReais(),
                        consultaAte.resumo().totalInformeReais());
        return new Historico("MXRF11", consultaDe, consultaAte, comparacao);
    }

    record CodigoRevisado(
            String codigo,
            String snapshotSha256,
            String relatorioUrl,
            int pagina,
            int linha,
            List<Integer> registrosClasseCri) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<Integer, CodigoRevisado> codigosParaRadar(LocalDate referencia, int versao, String shaFii) {
        if (versao != 1 || !ConciliacaoMxrfAmostra.SHA_FII.equals(shaFii)) return Map.of();
        ConciliacaoMxrfAmostra amostra;
        try {
            amostra = ConciliacaoMxrfAmostra.exigir(YearMonth.from(referencia));
        } catch (IllegalArgumentException e) {
            return Map.of();
        }
        if (!amostra.referencia().equals(referencia)) return Map.of();
        var snapshot = vigente(referencia);
        if (snapshot == null
                || snapshot.revisadoEm() == null
                || snapshot.revogadoEm() != null
                || !conferido(amostra, snapshot)) return Map.of();
        var codigos = new LinkedHashMap<Integer, CodigoRevisado>();
        for (var posicao : dados(snapshot).required("posicoes")) {
            if (!"associacao_inequivoca".equals(posicao.required("estado").asText())) continue;
            var linha = posicao.required("linhas_relatorio").required(0);
            var registros = new ArrayList<Integer>();
            for (var prova : posicao.required("provas_registro"))
                registros.add(prova.required("registro_classe").intValue());
            int pagina = linha.required("pagina").intValue();
            codigos.put(
                    posicao.required("registro_fii").intValue(),
                    new CodigoRevisado(
                            posicao.required("codigo_associado").asText(),
                            snapshot.sha(),
                            amostra.fonteRelatorio() + "#page=" + pagina,
                            pagina,
                            linha.required("linha").intValue(),
                            List.copyOf(registros)));
        }
        return Map.copyOf(codigos);
    }

    private Consulta consultar(ConciliacaoMxrfAmostra a, Snapshot s) {
        if (s == null) return consulta(a, "SEM_CONCILIACAO", null);
        if (!conferido(a, s)) return consulta(a, "FONTES_DIVERGENTES_OU_DESATUALIZADAS", null);
        if (s.revogadoEm() != null) return consulta(a, "REVOGADO", null);
        if (s.revisadoEm() == null) return consulta(a, "PENDENTE_REVISAO", null);
        return consulta(a, "REVISADO", resumo(a, s));
    }

    private static Consulta consulta(ConciliacaoMxrfAmostra a, String situacao, Resumo resumo) {
        return new Consulta("MXRF11", a.referencia(), situacao, resumo);
    }

    private boolean conferido(ConciliacaoMxrfAmostra a, Snapshot s) {
        if (!s.fontesValidas()
                || !a.shaSnapshot().equals(s.sha())
                || !s.sha().equals(CsvCvm.sha256(s.resultado().getBytes(StandardCharsets.UTF_8)))
                || !a.shaRelatorio().equals(CsvCvm.sha256(s.pdf()))
                || VigenciaSecuritizacao.situacao(
                                banco, InformeCriCvm.Tipo.CRI, a.referencia().withDayOfMonth(1))
                        .bloqueada()
                || VigenciaInformeFii.evidenciaDivergente(
                        banco, ConciliacaoMxrfAmostra.CNPJ, a.referencia(), s.versaoInforme(), false)) return false;
        return IntegridadeMxrf11.conferir(banco, a.referencia(), s.versaoInforme(), s.conteudoInformeSha(), dados(s));
    }

    private Snapshot vigente(LocalDate ref) {
        return banco
                .query(
                        """
                select s.id,s.conteudo_sha256,s.resultado_json,r.revisado_em,r.revogado_em,
                       s.versao_informe,s.conteudo_informe_sha256,d.arquivo,
                       (s.invalidado_em is null and c.arquivo_sha256=s.sha256_cri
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
                from conciliacao_mxrf_snapshot s
                join documento_fundosnet d on d.id=s.documento_relatorio
                join radar_cri_lote c on c.competencia=s.competencia_cri
                left join conciliacao_mxrf_revisao r on r.snapshot_id=s.id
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
                        ref)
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

    private Resumo resumo(ConciliacaoMxrfAmostra a, Snapshot s) {
        var dados = dados(s);
        var contagens = new LinkedHashMap<String, Integer>();
        var valores = new LinkedHashMap<String, BigDecimal>();
        dados.required("contagem")
                .fields()
                .forEachRemaining(e -> contagens.put(e.getKey(), e.getValue().intValue()));
        dados.required("valores_reais")
                .fields()
                .forEachRemaining(
                        e -> valores.put(e.getKey(), new BigDecimal(e.getValue().asText())));
        var total = valores.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        var ligado = valores.getOrDefault("associacao_inequivoca", BigDecimal.ZERO);
        int lotes = dados.required("lotes").intValue();
        int ligados = contagens.getOrDefault("associacao_inequivoca", 0);
        return new Resumo(
                s.sha(),
                s.revisadoEm(),
                new Fonte(
                        InformeFiiCvm.fonteTrimestral(a.competencia().getYear()).toString(),
                        ConciliacaoMxrfAmostra.SHA_FII,
                        null,
                        1,
                        a.referencia()),
                new Fonte(a.fonteRelatorio(), a.shaRelatorio(), a.idRelatorio(), 1, a.referencia()),
                new Fonte(
                        InformeCriCvm.fonte(a.competencia().getYear()).toString(),
                        ConciliacaoMxrfAmostra.SHA_CRI,
                        null,
                        null,
                        a.competencia().atDay(1)),
                lotes,
                ligados,
                lotes - ligados,
                dados.required("linhas_relatorio").intValue(),
                dados.required("codigos_relatorio_sem_ligacao").size(),
                total,
                ligado,
                total.subtract(ligado),
                new BigDecimal(dados.required("fracao_valor_fii_ligado").asText()),
                new BigDecimal(
                        dados.required("total_impresso_relatorio_milhoes").asText()),
                contagens,
                valores);
    }

    private static OffsetDateTime utc(Instant agora) {
        return agora.atOffset(ZoneOffset.UTC);
    }
}
