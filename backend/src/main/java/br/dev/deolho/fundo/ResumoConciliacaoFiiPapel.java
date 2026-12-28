package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.CodigoDoTitulo;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.Classe;
import com.fasterxml.jackson.databind.*;
import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Única fronteira de leitura pública: resumo factual revisado, nunca o snapshot cru nem dados de devedor. */
@Service
class ResumoConciliacaoFiiPapel {
    static final String ESCOPO = "RESUMO_COBERTURA_SEM_DEVEDOR_V1";
    private final JdbcTemplate banco;
    private final ConciliacoesFiiPapelGravadas conciliacoes;
    private final ObjectMapper json = new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private static final String AVISO = "Ligação por código não comprova igualdade de valores, titularidade, garantia, "
            + "devedor final, atraso ou risco. Divergências e lacunas permanecem; vigência apenas nas fontes coletadas.";

    ResumoConciliacaoFiiPapel(JdbcTemplate banco, ConciliacoesFiiPapelGravadas conciliacoes) {
        this.banco = banco;
        this.conciliacoes = conciliacoes;
    }

    enum Situacao {
        SEM_INFORME,
        SEM_CONCILIACAO,
        PENDENTE_REVISAO,
        REVOGADO,
        FONTES_DIVERGENTES_OU_DESATUALIZADAS,
        REVISADO
    }

    record FonteInforme(int versao, String url, String sha256, String conteudoSha256, Instant coletadoEm) {}

    record FonteRelatorio(long documentoId, int versao, String url, String sha256, OffsetDateTime coletadoEm) {}

    record Divergencia(String codigo, int ordemRelatorio, BigDecimal relatorioMilhoes, BigDecimal informeReais) {}

    record Resumo(
            String ticker,
            LocalDate dataReferencia,
            int versaoConciliacao,
            String conteudoSha256,
            FonteInforme informe,
            FonteRelatorio relatorio,
            OffsetDateTime revisadoEm,
            BigDecimal totalInformeReais,
            BigDecimal totalRelatorioMilhoes,
            BigDecimal valorInformeLigadoReais,
            BigDecimal valorInformeNaoLigadoReais,
            BigDecimal fracaoInformeLigada,
            int lotesLigados,
            int lotesSemChave,
            int lotesSemLinha,
            int linhasAgrupadas,
            BigDecimal valorLinhasAgrupadasMilhoes,
            Map<String, Integer> tranchesPorClasse,
            List<Divergencia> divergencias,
            String aviso) {}

    record Consulta(String ticker, LocalDate dataReferencia, Situacao situacao, Resumo resumo) {}

    record Revisao(long snapshotId, String conteudoSha256, boolean nova) {}

    private record Snapshot(
            long id,
            int versao,
            String regra,
            int versaoInforme,
            long documentoRelatorio,
            int versaoRelatorio,
            String shaInforme,
            String shaConteudoInforme,
            String shaRelatorio,
            BigDecimal totalInforme,
            BigDecimal totalRelatorio,
            BigDecimal ligado,
            BigDecimal fracao,
            int semChave,
            int semLinha,
            int agrupadas,
            String payload,
            String hash) {}

    private record RevisaoGuardada(OffsetDateTime revisadoEm, OffsetDateTime revogadoEm) {}

    private record Metricas(
            int lotesLigados,
            BigDecimal valorAgrupadas,
            Map<String, Integer> classes,
            List<Divergencia> divergencias) {}

    /**
     * A aprovação exige parecer humano explícito e os três SHA-256 conferidos pelo revisor.
     * O operador deve ter verificado divergências e lacunas; nenhuma coleta ou reprocessamento publica sozinho.
     */
    @Transactional
    public Revisao revisar(
            FundoConciliavel fundo,
            LocalDate data,
            String hashSnapshot,
            String hashInforme,
            String hashRelatorio,
            String parecer,
            Instant agora) {
        exigirHash(hashSnapshot);
        exigirHash(hashInforme);
        exigirHash(hashRelatorio);
        if (parecer == null || parecer.strip().length() < 20 || parecer.strip().length() > 2000)
            throw new IllegalArgumentException(
                    "Parecer explícito da revisão de cobertura (20–2000 caracteres) exigido");
        Objects.requireNonNull(agora, "momento da revisão");
        // Mesma trava que a importação/persistência CVM; não aprova uma fonte que ficou obsoleta durante a revisão.
        travar(fundo);
        if (!Objects.equals(data, ultimaData(fundo)) || data == null)
            throw new IllegalStateException("Revisão exige a maior data trimestral conhecida, sem fallback");
        var s = snapshot(fundo, data).orElseThrow(() -> new IllegalStateException("Sem conciliação para revisão"));
        if (!s.hash().equals(hashSnapshot)
                || !s.shaInforme().equals(hashInforme)
                || !s.shaRelatorio().equals(hashRelatorio))
            throw new IllegalStateException("Hashes não correspondem à versão vigente");
        validarMetricas(fundo, data, s);
        conferirFontes(fundo, data, s);
        var revalidado = conciliacoes.gravar(fundo, data, s.documentoRelatorio(), agora);
        // Reprocessa fontes e regras exatas: se o motor mudou, exige uma nova revisão. A exceção faz rollback.
        if (revalidado.nova()
                || revalidado.id() != s.id()
                || !revalidado.conteudoSha256().equals(hashSnapshot))
            throw new IllegalStateException("Resultado mudou ao reprocessar; gere e revise uma nova versão");
        var revisao = revisao(s.id());
        if (revisao.isPresent()) {
            if (revisao.get().revogadoEm() != null)
                throw new IllegalStateException("Revisão foi revogada; não reative automaticamente");
            return new Revisao(s.id(), s.hash(), false);
        }
        banco.update(
                """
                insert into conciliacao_fii_papel_revisao_resumo(snapshot_id,conteudo_sha256,sha256_informe,
                    sha256_relatorio,escopo,parecer,revisado_em)
                values (?,?,?,?,?,?,?)
                """,
                s.id(),
                s.hash(),
                s.shaInforme(),
                s.shaRelatorio(),
                ESCOPO,
                parecer.strip(),
                agora.atOffset(ZoneOffset.UTC));
        return new Revisao(s.id(), s.hash(), true);
    }

    /** Revogação explícita; mesmo um snapshot que deixou de ser vigente pode ter seu resumo revogado. */
    @Transactional
    public boolean revogar(FundoConciliavel fundo, LocalDate data, String hashSnapshot, Instant agora) {
        exigirHash(hashSnapshot);
        Objects.requireNonNull(data, "data da revisão");
        Objects.requireNonNull(agora, "momento da revogação");
        travar(fundo);
        var ids = banco.queryForList(
                """
                select s.id from conciliacao_fii_papel_versao s join conciliacao_fii_papel_revisao_resumo r
                  on r.snapshot_id=s.id where s.cnpj_classe=? and s.data_referencia=? and s.conteudo_sha256=?
                """,
                Long.class,
                fundo.cnpj,
                data,
                hashSnapshot);
        if (ids.size() != 1) throw new IllegalStateException("Revisão exata ausente ou ambígua");
        return banco.update(
                        """
                update conciliacao_fii_papel_revisao_resumo set revogado_em=? where snapshot_id=? and revogado_em is null
                """,
                        agora.atOffset(ZoneOffset.UTC),
                        ids.getFirst())
                > 0;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Consulta consultar(FundoConciliavel fundo) {
        var data = ultimaData(fundo);
        if (data == null) return vazia(fundo, null, Situacao.SEM_INFORME);
        var opt = snapshot(fundo, data);
        if (opt.isEmpty()) return vazia(fundo, data, Situacao.SEM_CONCILIACAO);
        var s = opt.get();
        var revisao = revisao(s.id());
        if (revisao.isEmpty()) return vazia(fundo, data, Situacao.PENDENTE_REVISAO);
        if (revisao.get().revogadoEm() != null) return vazia(fundo, data, Situacao.REVOGADO);
        try {
            var fontes = conferirFontes(fundo, data, s);
            var m = validarMetricas(fundo, data, s);
            var resumo = new Resumo(
                    fundo.name(),
                    data,
                    s.versao(),
                    s.hash(),
                    new FonteInforme(
                            s.versaoInforme(),
                            InformeFiiCvm.fonteTrimestral(data.getYear()).toString(),
                            s.shaInforme(),
                            s.shaConteudoInforme(),
                            fontes.coletaInforme()),
                    new FonteRelatorio(
                            s.documentoRelatorio(),
                            s.versaoRelatorio(),
                            new ConciliarFiiPapel.FonteRelatorio(s.documentoRelatorio(), data, s.versaoRelatorio())
                                    .url(),
                            s.shaRelatorio(),
                            fontes.coletaRelatorio()),
                    revisao.get().revisadoEm(),
                    s.totalInforme(),
                    s.totalRelatorio(),
                    s.ligado(),
                    s.totalInforme().subtract(s.ligado()),
                    s.fracao(),
                    m.lotesLigados(),
                    s.semChave(),
                    s.semLinha(),
                    s.agrupadas(),
                    m.valorAgrupadas(),
                    m.classes(),
                    m.divergencias(),
                    AVISO);
            return new Consulta(fundo.name(), data, Situacao.REVISADO, resumo);
        } catch (IllegalStateException | IllegalArgumentException e) {
            // Não retorna o JSON, parecer, dados de devedor ou mensagens internas de erro.
            return vazia(fundo, data, Situacao.FONTES_DIVERGENTES_OU_DESATUALIZADAS);
        }
    }

    private static Consulta vazia(FundoConciliavel fundo, LocalDate data, Situacao situacao) {
        return new Consulta(fundo.name(), data, situacao, null);
    }

    private void travar(FundoConciliavel fundo) {
        if (!banco.queryForList("select ticker from fundo where cnpj=? for update", String.class, fundo.cnpj)
                .equals(List.of(fundo.name()))) throw new IllegalStateException("Classe não cadastrada ou divergente");
    }

    private LocalDate ultimaData(FundoConciliavel fundo) {
        return banco.queryForObject(
                "select max(data_referencia) from informe_trimestral_fii where cnpj_classe=?",
                LocalDate.class,
                fundo.cnpj);
    }

    private Optional<Snapshot> snapshot(FundoConciliavel fundo, LocalDate data) {
        return banco
                .query(
                        """
                select id,versao,regra,versao_informe,documento_relatorio,versao_relatorio,sha256_informe,
                    conteudo_informe_sha256,sha256_relatorio,total_cri_informe_reais,total_cri_relatorio_milhoes,
                    valor_informe_ligado_reais,fracao_informe_ligada,lotes_sem_chave,lotes_sem_linha,linhas_agrupadas,
                    resultado_json,conteudo_sha256 from conciliacao_fii_papel_versao
                where cnpj_classe=? and data_referencia=? order by versao desc limit 1
                """,
                        (rs, i) -> new Snapshot(
                                rs.getLong("id"),
                                rs.getInt("versao"),
                                rs.getString("regra"),
                                rs.getInt("versao_informe"),
                                rs.getLong("documento_relatorio"),
                                rs.getInt("versao_relatorio"),
                                rs.getString("sha256_informe"),
                                rs.getString("conteudo_informe_sha256"),
                                rs.getString("sha256_relatorio"),
                                rs.getBigDecimal("total_cri_informe_reais"),
                                rs.getBigDecimal("total_cri_relatorio_milhoes"),
                                rs.getBigDecimal("valor_informe_ligado_reais"),
                                rs.getBigDecimal("fracao_informe_ligada"),
                                rs.getInt("lotes_sem_chave"),
                                rs.getInt("lotes_sem_linha"),
                                rs.getInt("linhas_agrupadas"),
                                rs.getString("resultado_json"),
                                rs.getString("conteudo_sha256")),
                        fundo.cnpj,
                        data)
                .stream()
                .findFirst();
    }

    private Optional<RevisaoGuardada> revisao(long id) {
        return banco
                .query(
                        """
                select revisado_em,revogado_em from conciliacao_fii_papel_revisao_resumo where snapshot_id=? and escopo=?
                """,
                        (rs, i) -> new RevisaoGuardada(
                                rs.getObject("revisado_em", OffsetDateTime.class),
                                rs.getObject("revogado_em", OffsetDateTime.class)),
                        id,
                        ESCOPO)
                .stream()
                .findFirst();
    }

    private ConciliacoesFiiPapelGravadas.FontesAtuais conferirFontes(
            FundoConciliavel fundo, LocalDate data, Snapshot s) {
        var f = conciliacoes.validarFontes(fundo, data, s.documentoRelatorio());
        if (s.versaoInforme() != f.versaoInforme()
                || s.versaoRelatorio() != f.versaoRelatorio()
                || s.documentoRelatorio() != f.documentoRelatorio()
                || !s.shaInforme().equals(f.shaInforme())
                || !s.shaRelatorio().equals(f.shaRelatorio())
                || !s.shaConteudoInforme().equals(f.shaConteudoInforme())
                || !fundo.regra.equals(s.regra()))
            throw new IllegalStateException("Fontes ou regra mudaram desde a conciliação");
        return f;
    }

    private Metricas validarMetricas(FundoConciliavel fundo, LocalDate data, Snapshot s) {
        if (!CsvCvm.sha256(s.payload().getBytes(StandardCharsets.UTF_8)).equals(s.hash()))
            throw new IllegalStateException("Hash do snapshot divergente");
        try {
            var raiz = json.readTree(s.payload());
            var r = raiz.path("resultado");
            var fonte = r.path("relatorio");
            exigir(fundo.cnpj.equals(r.path("cnpj").asText())
                    && data.toString().equals(r.path("dataReferencia").asText())
                    && s.versaoInforme() == r.path("versaoInforme").asInt(-1)
                    && s.documentoRelatorio() == fonte.path("idFundosNet").asLong(-1)
                    && s.versaoRelatorio() == fonte.path("versao").asInt(-1)
                    && data.toString().equals(fonte.path("dataReferencia").asText())
                    && s.shaInforme().equals(r.path("sha256Informe").asText())
                    && s.shaRelatorio().equals(r.path("sha256Relatorio").asText())
                    && s.shaConteudoInforme()
                            .equals(raiz.path("conteudoInformeSha256").asText())
                    && s.regra().equals(raiz.path("regra").asText()));
            var verificacoes = array(r, "verificacoes");
            var aprovadas = new HashSet<String>();
            for (var v : verificacoes)
                if ("BLOQUEANTE".equals(v.path("gravidade").asText())) {
                    exigir(v.path("aprovada").asBoolean(false));
                    aprovadas.add(v.path("regra").asText());
                }
            exigir(aprovadas.containsAll(Set.of(
                    "tabela-encontrada",
                    "linhas-completas",
                    "ordem-continua",
                    "codigo-nas-linhas-de-titulo",
                    "soma-contra-total",
                    "escala-em-milhoes")));

            var conciliacao = r.path("conciliacao");
            var grupos = array(conciliacao, "grupos");
            var semLinha = array(conciliacao, "lotesSemLinha");
            var semChave = array(r, "lotesSemChave");
            var agrupadas = array(r, "linhasAgrupadas");
            var origens = new HashSet<String>();
            var codigos = new HashSet<String>();
            var ordens = new HashSet<Integer>();
            var classes = new TreeMap<String, Integer>();
            var divergencias = new ArrayList<Divergencia>();
            BigDecimal ligado = BigDecimal.ZERO, relatorio = BigDecimal.ZERO, naoLigado = BigDecimal.ZERO;
            int lotesLigados = 0;
            for (var g : grupos) {
                var codigo = g.path("codigo").asText();
                exigir(CodigoDoTitulo.valido(codigo) && codigos.add(codigo));
                var lotesGrupo = new HashMap<String, JsonNode>();
                for (var l : array(g, "lotes")) {
                    exigir(codigo.equals(l.path("codigo").asText()) && origens.add(origem(l)));
                    lotesGrupo.put(origem(l), l);
                    ligado = ligado.add(valor(l, "valorReais"));
                    lotesLigados++;
                }
                var alocados = new HashSet<String>();
                var tranches = array(g, "tranches");
                exigir(!tranches.isEmpty());
                for (var t : tranches) {
                    var linha = t.path("linha");
                    exigir(codigo.equals(linha.path("codigo").asText())
                            && ordens.add(linha.path("ordem").asInt(-1)));
                    var vRel = valor(linha, "valorMilhoes");
                    relatorio = relatorio.add(vRel);
                    var classe = Classe.valueOf(t.path("classe").asText());
                    classes.merge(classe.name(), 1, Integer::sum);
                    var vInf = BigDecimal.ZERO;
                    var lotes = array(t, "lotes");
                    for (var l : lotes) {
                        exigir(l.equals(lotesGrupo.get(origem(l))) && alocados.add(origem(l)));
                        vInf = vInf.add(valor(l, "valorReais"));
                    }
                    if (classe == Classe.DIVERGE) {
                        exigir(!lotes.isEmpty());
                        divergencias.add(
                                new Divergencia(codigo, linha.path("ordem").asInt(), vRel, vInf));
                    }
                }
                exigir(
                        "POR_SOMA".equals(g.path("reparticao").asText())
                                ? alocados.isEmpty()
                                : alocados.equals(lotesGrupo.keySet()));
            }
            for (var linha : semLinha) {
                var l = linha.path("lote");
                var codigo = l.path("codigo").asText();
                exigir(CodigoDoTitulo.valido(codigo) && !codigos.contains(codigo) && origens.add(origem(l)));
                naoLigado = naoLigado.add(valor(l, "valorReais"));
            }
            for (var l : semChave) {
                var a = l.path("ativo");
                // registro CSV único, mesma origem usada pelos lotes individuais
                int registro = a.path("registroCsv").asInt(-1);
                exigir(registro >= 2
                        && origens.add("inf_trimestral_fii_ativo_" + data.getYear() + ".csv registro " + registro)
                        && !l.path("motivo").asText().isBlank());
                naoLigado = naoLigado.add(valor(a, "valor"));
            }
            var vAgrupadas = BigDecimal.ZERO;
            for (var l : agrupadas) {
                exigir(ordens.add(l.path("ordem").asInt(-1))
                        && l.path("codigoInformado").asText().matches("(?iu)Múltiplos[¹²³⁴⁵⁶⁷⁸⁹⁰]?"));
                vAgrupadas = vAgrupadas.add(valor(l, "valorMilhoes"));
            }
            exigir(ordens.stream().allMatch(n -> n > 0)
                    && !codigos.isEmpty()
                    && s.semLinha() == semLinha.size()
                    && s.semChave() == semChave.size()
                    && s.agrupadas() == agrupadas.size()
                    && s.totalInforme().signum() > 0
                    && igual(ligado, s.ligado())
                    && igual(ligado.add(naoLigado), s.totalInforme())
                    && igual(relatorio.add(vAgrupadas), s.totalRelatorio())
                    && igual(ligado.divide(s.totalInforme(), MathContext.DECIMAL64), s.fracao())
                    && igual(s.ligado(), valor(r, "valorInformeLigadoReais"))
                    && igual(s.totalInforme(), valor(r, "totalCriInformeReais"))
                    && igual(s.totalRelatorio(), valor(r, "totalCriRelatorioMilhoes"))
                    && igual(s.fracao(), valor(r, "fracaoInformeLigada")));
            return new Metricas(lotesLigados, vAgrupadas, Map.copyOf(classes), List.copyOf(divergencias));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Snapshot ilegível", e);
        }
    }

    private static JsonNode array(JsonNode raiz, String campo) {
        var n = raiz.path(campo);
        exigir(n.isArray());
        return n;
    }

    private static String origem(JsonNode l) {
        var origem = l.path("origem").asText();
        exigir(!origem.isBlank());
        return origem;
    }

    private static BigDecimal valor(JsonNode raiz, String campo) {
        var n = raiz.path(campo);
        exigir(n.isNumber() && n.decimalValue().signum() >= 0);
        return n.decimalValue();
    }

    private static boolean igual(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) == 0;
    }

    private static void exigir(boolean ok) {
        if (!ok)
            throw new IllegalStateException(
                    "Snapshot não comprova cobertura, códigos, lacunas ou verificação completa");
    }

    private static void exigirHash(String hash) {
        if (hash == null || !hash.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("SHA-256 exato exigido");
    }
}
