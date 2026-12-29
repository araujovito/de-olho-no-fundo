package br.dev.deolho.fundo;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Revisão humana de uma competência, não acionada pela importação ou pelas consultas. */
@Service
class RevisaoFonteSecuritizacao {
    enum Acao {
        REVALIDAR,
        SUBSTITUIR
    }

    record Pedido(
            Acao acao,
            InformeCriCvm.Tipo tipo,
            LocalDate competencia,
            long observacao,
            String shaAnterior,
            String shaNovo,
            String parecer) {
        Pedido {
            Objects.requireNonNull(acao);
            Objects.requireNonNull(tipo);
            if (competencia == null
                    || competencia.getDayOfMonth() != 1
                    || observacao <= 0
                    || shaAnterior == null
                    || !shaAnterior.matches("[0-9a-f]{64}")
                    || shaNovo == null
                    || !shaNovo.matches("[0-9a-f]{64}")
                    || parecer == null
                    || parecer.trim().length() < 15
                    || parecer.trim().length() > 1000
                    || (acao == Acao.REVALIDAR) != shaAnterior.equals(shaNovo))
                throw new IllegalArgumentException(
                        "Revisão exige ação, competência, observação, hashes e parecer válidos");
        }
    }

    record Aceito(String sha, String fonte, int emissoes, int classes, String recorte) {}

    record Observacao(
            long id, String anterior, String novo, String fonte, String estado, String aceita, String observada) {}

    private final JdbcTemplate banco;
    private final InformesCriGuardados gravador;

    RevisaoFonteSecuritizacao(JdbcTemplate banco, InformesCriGuardados gravador) {
        this.banco = banco;
        this.gravador = gravador;
    }

    /** Consulta interna para o operador determinar a observação exata antes de emitir o parecer. */
    Observacao ultima(InformeCriCvm.Tipo tipo, LocalDate mes) {
        var itens = banco.query(
                """
                select id,sha_aceito,sha_observado,fonte_url,estado,sha_recorte_aceito,sha_recorte_observado
                from radar_fonte_observacao where tipo=? and competencia=? order by id desc limit 1
                """,
                (rs, i) -> new Observacao(
                        rs.getLong("id"),
                        rs.getString("sha_aceito"),
                        rs.getString("sha_observado"),
                        rs.getString("fonte_url"),
                        rs.getString("estado"),
                        rs.getString("sha_recorte_aceito"),
                        rs.getString("sha_recorte_observado")),
                tipo.name(),
                mes);
        if (itens.isEmpty()) throw new IllegalStateException("Competência sem observação");
        return itens.getFirst();
    }

    VigenciaSecuritizacao.Situacao situacao(InformeCriCvm.Tipo tipo, LocalDate mes) {
        return VigenciaSecuritizacao.situacao(banco, tipo, mes);
    }

    /** Lê bytes novamente; exigir hash esperado permite detectar nova alteração entre revisão e execução. */
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = java.io.IOException.class)
    public long aplicar(Pedido p, byte[] zip, java.time.Instant coleta) throws java.io.IOException {
        var tipo = p.tipo();
        var mes = p.competencia();
        if (zip == null
                || zip.length == 0
                || zip.length > InformeCriCvm.LIMITE_ZIP
                || !CsvCvm.sha256(zip).equals(p.shaNovo()))
            throw new IllegalArgumentException("Bytes oficiais diferem do SHA-256 revisado");
        var lote = new InformeCriCvm().ler(tipo, zip, mes, coleta);
        var fonte = tipo.fonte(mes.getYear()).toString();
        var aceitos = banco.query(
                """
                select arquivo_sha256,fonte_url,emissoes,classes,sha_recorte
                from %s where competencia=? for update
                """
                        .formatted(tipo.tabela("lote")),
                (rs, i) -> new Aceito(
                        rs.getString("arquivo_sha256"),
                        rs.getString("fonte_url"),
                        rs.getInt("emissoes"),
                        rs.getInt("classes"),
                        rs.getString("sha_recorte")),
                mes);
        if (aceitos.isEmpty()) throw new IllegalStateException("Competência sem lote aceito");
        var aceito = aceitos.getFirst();
        VigenciaSecuritizacao.travarObservacao(banco, tipo, mes);
        if (!aceito.sha().equals(p.shaAnterior()) || !fonte.equals(aceito.fonte()))
            throw new IllegalStateException("Lote aceito mudou ou tem origem incompatível");
        var obs = ultima(tipo, mes);
        if (obs.id() != p.observacao()
                || !obs.anterior().equals(aceito.sha())
                || !obs.fonte().equals(fonte)) throw new IllegalStateException("Observação mudou; refaça a revisão");
        if (!VigenciaSecuritizacao.situacao(banco, tipo, mes).bloqueada())
            throw new IllegalStateException("Competência sem contestação pendente");
        var recorteAnterior = RecorteSecuritizacao.hashGuardado(banco, tipo, mes, aceito.emissoes(), aceito.classes());
        var recorteNovo = RecorteSecuritizacao.hash(lote);
        if (aceito.recorte() != null && !aceito.recorte().equals(recorteAnterior))
            throw new IllegalStateException("Integridade do lote anterior não confirmada");

        String arquivoLogico = null;
        if (p.acao() == Acao.REVALIDAR) {
            if (!recorteAnterior.equals(recorteNovo))
                throw new IllegalStateException("Bytes do lote aceito não reproduzem seu recorte");
            // Ordinais sustentam provas. Revalidação deve reproduzir também as linhas físicas.
            if (!ordinaisIguais(lote))
                throw new IllegalStateException("Bytes do lote aceito não reproduzem os ordinais guardados");
        } else {
            if (!p.shaNovo().equals(obs.novo())
                    || "PENDENTE_LEITURA".equals(obs.estado())
                    || !recorteNovo.equals(obs.observada())
                    || !recorteAnterior.equals(obs.aceita()))
                throw new IllegalStateException("Versão substituta não coincide com a última observação legível");
            // Mesmo SHA de versão arquivada não pode restaurar provas antigas de eventos/gates.
            if (Boolean.TRUE.equals(banco.queryForObject(
                    """
                    select exists(select 1 from radar_fonte_revisao where tipo=? and competencia=?
                       and acao='SUBSTITUIR' and sha_anterior=?)
                    """,
                    Boolean.class,
                    tipo.name(),
                    mes,
                    p.shaNovo())))
                throw new IllegalStateException("SHA já substituído: restauração exigiria nova política de provas");
            arquivoLogico = arquivar(tipo, mes);
        }

        banco.update(
                """
                insert into radar_fonte_zip_revisado(sha256,arquivo) values (?,?) on conflict do nothing
                """,
                p.shaNovo(),
                zip);
        if (!Boolean.TRUE.equals(banco.queryForObject(
                """
                select arquivo=? from radar_fonte_zip_revisado where sha256=?
                """,
                Boolean.class,
                zip,
                p.shaNovo())))
            throw new IllegalStateException("Arquivo da revisão não corresponde aos bytes já arquivados");
        var id = banco.queryForObject(
                """
                insert into radar_fonte_revisao(tipo,competencia,observacao_id,acao,sha_anterior,sha_novo,
                    recorte_anterior,recorte_novo,fonte_url,coletado_em,parecer,lote_anterior)
                values (?,?,?,?,?,?,?,?,?,?,?,?::jsonb) returning id
                """,
                Long.class,
                tipo.name(),
                mes,
                obs.id(),
                p.acao().name(),
                p.shaAnterior(),
                p.shaNovo(),
                recorteAnterior,
                recorteNovo,
                fonte,
                coleta.atOffset(ZoneOffset.UTC),
                p.parecer().trim(),
                arquivoLogico);
        if (p.acao() == Acao.SUBSTITUIR) gravador.substituirRevisado(lote, p.shaAnterior());
        if (!recorteNovo.equals(RecorteSecuritizacao.hashGuardado(
                        banco, tipo, mes, lote.emissoes().size(), lote.classes().size()))
                || !ordinaisIguais(lote)
                || VigenciaSecuritizacao.situacao(banco, tipo, mes) != VigenciaSecuritizacao.Situacao.VIGENTE)
            throw new IllegalStateException("Resultado da revisão não conferido");
        return Objects.requireNonNull(id);
    }

    private boolean ordinaisIguais(InformeCriCvm.Lote lote) {
        var tipo = lote.tipo();
        var mes = lote.competencia();
        record Ordinal(String cnpj, String certificado, int geral, Integer ativo, Integer creditos) {}
        var originais = new java.util.HashSet<>(banco.query(
                """
                select cnpj_emissora, certificado, registro_geral,registro_ativo_passivo,registro_creditos
                from %s where competencia=?
                """
                        .formatted(tipo.tabela("emissao")),
                (r, i) -> new Ordinal(
                        r.getString(1),
                        r.getString(2),
                        r.getInt(3),
                        r.getObject(4, Integer.class),
                        r.getObject(5, Integer.class)),
                mes));
        var novos = lote.emissoes().stream()
                .map(e -> new Ordinal(
                        e.geral().chave().cnpj(),
                        e.geral().chave().certificado(),
                        e.geral().registro(),
                        e.ativoPassivo() == null ? null : e.ativoPassivo().registro(),
                        e.creditos() == null ? null : e.creditos().registro()))
                .collect(java.util.stream.Collectors.toSet());
        // A posição de uma classe é relevante para uma prova, mesmo que o multiconjunto seja igual.
        var classes = new java.util.HashSet<>(banco.query(
                """
                select cnpj_emissora, certificado, registro_classe,codigo_cetip,codigo_isin,serie,classe,situacao
                from %s where competencia=?
                """
                        .formatted(tipo.tabela("classe")),
                (r, i) -> new InformeCriCvm.Classe(
                        new InformeCriCvm.Chave(r.getString(1), r.getString(2)),
                        r.getInt(3),
                        r.getString(4),
                        r.getString(5),
                        r.getString(6),
                        r.getString(7),
                        r.getString(8)),
                mes));
        return originais.equals(novos) && classes.equals(new java.util.HashSet<>(lote.classes()));
    }

    private String arquivar(InformeCriCvm.Tipo tipo, LocalDate mes) {
        return banco.queryForObject(
                """
                select jsonb_build_object('lote',to_jsonb(l),
                    'emissoes',(select jsonb_agg(to_jsonb(e) order by e.cnpj_emissora,e.certificado)
                       from %s e where e.competencia=l.competencia),
                    'classes',(select jsonb_agg(to_jsonb(c) order by c.registro_classe)
                       from %s c where c.competencia=l.competencia))::text
                from %s l where l.competencia=?
                """
                        .formatted(tipo.tabela("emissao"), tipo.tabela("classe"), tipo.tabela("lote")),
                String.class,
                mes);
    }
}
