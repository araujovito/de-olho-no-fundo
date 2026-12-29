package br.dev.deolho.fundo;

import br.dev.deolho.fundo.InformeCriCvm.Tipo;
import br.dev.deolho.fundo.carteira.CodigoDoTitulo;
import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import java.io.IOException;
import java.math.BigInteger;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class EventosCreditoFiiPapel {
    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final Pattern PREVISAO = Pattern.compile(
            "\\b(previst[oa]s?|programad[oa]s?|deverá|deverão|está em previsão)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final String AVISO =
            "Eventos declarados nas fontes, com classificação documental do operador. Previsão não"
                    + " demonstra execução. Exposição, quando disponível, é a posição trimestral do fundo."
                    + " Ausência de evento no cadastro não indica ausência de risco.";
    private final JdbcTemplate banco;
    private final RadarCreditoFiiPapel radar;

    EventosCreditoFiiPapel(JdbcTemplate banco, RadarCreditoFiiPapel radar) {
        this.banco = banco;
        this.radar = radar;
    }

    enum Categoria {
        ATRASO,
        WAIVER,
        RENEGOCIACAO,
        RECUPERACAO_JUDICIAL,
        RECUPERACAO_EXTRAJUDICIAL,
        VENCIMENTO,
        VENCIMENTO_ANTECIPADO,
        PAGAMENTO,
        AMORTIZACAO,
        RESGATE
    }

    enum Natureza {
        OCORRIDO,
        PREVISTO
    }

    enum Escopo {
        CLASSE,
        EMISSAO,
        LASTRO
    }

    enum Acao {
        REGISTRO,
        RETIFICACAO,
        CANCELAMENTO
    }

    enum Verificabilidade {
        TRECHO_E_IDENTIDADE_CONFERIDOS,
        FONTE_DIVERGENTE
    }

    record Declaracao(Categoria categoria, LocalDate data, Natureza natureza, Escopo escopo, String lastro) {
        Declaracao {
            if (categoria == null || data == null || natureza == null || escopo == null)
                throw new IllegalArgumentException("Categoria, data, natureza e escopo são obrigatórios");
            lastro = EvidenciaEventoCredito.normalizar(lastro);
            if (lastro != null && (lastro.isEmpty() || lastro.length() > 160))
                throw new IllegalArgumentException("Identificação literal do lastro deve ter até 160 caracteres");
        }
    }

    record Trecho(int pagina, String texto) {
        Trecho {
            texto = EvidenciaEventoCredito.normalizar(texto);
            if (pagina < 1
                    || pagina > 1000
                    || texto == null
                    || texto.length() < 15
                    || texto.length() > 350
                    || texto.split(" ").length > 25)
                throw new IllegalArgumentException(
                        "Informe página positiva e trecho literal de 15 a 350 caracteres e até 25 palavras");
        }
    }

    record Identidade(
            String codigo, Tipo tipo, String cnpjEmissora, String certificado, String emissao, String serie) {}

    record ProvaIdentidade(LocalDate competencia, String url, String sha256, int registroGeral, int registroClasse) {}

    record Documento(
            long documentoId, String url, String sha256, OffsetDateTime coletadoEm, int pagina, String trecho) {}

    record Evento(
            long id,
            int versao,
            Acao acao,
            Identidade ativo,
            ProvaIdentidade provaIdentidade,
            Declaracao declaracao,
            Verificabilidade verificabilidade,
            boolean identidadeContestada,
            Documento evidencia,
            OffsetDateTime registradoEm) {}

    record Filtro(String codigo, Categoria categoria, LocalDate de, LocalDate ate, int pagina, int tamanhoPagina) {
        Filtro {
            if (codigo != null && !CodigoDoTitulo.valido(codigo))
                throw new IllegalArgumentException("Código de título inválido");
            if (de != null && ate != null && de.isAfter(ate))
                throw new IllegalArgumentException("Data inicial posterior à final");
            RadarCreditoFiiPapel.Paginacao.validar(pagina, tamanhoPagina);
        }
    }

    record PosicaoTrimestral(int ordem, Integer registroCsv, java.math.BigDecimal valorFii) {}

    record Linha(Evento evento, List<PosicaoTrimestral> posicoesTrimestrais) {}

    record Consulta(
            String ticker,
            RadarCreditoFiiPapel.FonteFii fontePosicoes,
            RadarCreditoFiiPapel.Cobertura cobertura,
            Filtro filtro,
            int totalEventos,
            int totalPaginas,
            List<Linha> eventos,
            List<String> lacunas,
            String aviso) {}

    record Gravacao(long eventoId, int versao, boolean nova) {}

    @Transactional
    public void arquivar(ArquivoBaixado arquivo) {
        EvidenciaEventoCredito.conferirArquivo(arquivo);
        banco.update(
                """
                insert into radar_evento_fonte(documento_id, sha256, url, coletado_em, arquivo)
                values (?,?,?,?,?) on conflict do nothing
                """,
                arquivo.id(),
                arquivo.sha256(),
                arquivo.fonte().toString(),
                arquivo.coletadoEm().atOffset(ZoneOffset.UTC),
                arquivo.conteudo());
    }

    @Transactional(rollbackFor = IOException.class)
    public Gravacao registrar(String codigo, LocalDate competencia, Declaracao d, Trecho trecho, ArquivoBaixado arquivo)
            throws IOException {
        var identidade = confirmarIdentidade(codigo, competencia);
        validar(Acao.REGISTRO, identidade.ativo(), d, trecho, arquivo);
        var a = identidade.ativo();
        var prova = identidade.prova();
        int inseriu = banco.update(
                """
                insert into radar_evento_credito(codigo,tipo,cnpj_emissora,certificado,emissao,serie,
                    competencia_identidade,sha256_identidade,registro_geral,registro_classe,
                    categoria_original,data_original,escopo_original)
                values(?,?,?,?,?,?,?,?,?,?,?,?,?) on conflict do nothing
                """,
                a.codigo(),
                a.tipo().name(),
                a.cnpjEmissora(),
                a.certificado(),
                a.emissao(),
                a.serie(),
                competencia,
                prova.sha256(),
                prova.registroGeral(),
                prova.registroClasse(),
                d.categoria().name(),
                d.data(),
                d.escopo().name());
        long id = banco.queryForObject(
                """
                select id from radar_evento_credito where codigo=? and tipo=? and cnpj_emissora=?
                    and certificado=? and emissao=? and serie=? and categoria_original=?
                    and data_original=? and escopo_original=? for update
                """,
                Long.class,
                a.codigo(),
                a.tipo().name(),
                a.cnpjEmissora(),
                a.certificado(),
                a.emissao(),
                a.serie(),
                d.categoria().name(),
                d.data(),
                d.escopo().name());
        if (inseriu == 0) {
            var vigente = versaoPrivada(id);
            if (!prova.equals(vigente.provaIdentidade()))
                throw new IllegalStateException(
                        "Evento já cadastrado com outra prova da identidade; revisão documental necessária");
            if (mesmaVersao(vigente, Acao.REGISTRO, d, trecho, arquivo)) return new Gravacao(id, 1, false);
            throw new IllegalStateException("Evento já cadastrado: use revisão explícita");
        }
        inserirVersao(id, 1, Acao.REGISTRO, d, trecho, arquivo);
        return new Gravacao(id, 1, true);
    }

    @Transactional(rollbackFor = IOException.class)
    public Gravacao revisar(long id, int esperada, Acao acao, Declaracao d, Trecho trecho, ArquivoBaixado arquivo)
            throws IOException {
        if (esperada < 1 || acao == null || acao == Acao.REGISTRO)
            throw new IllegalArgumentException("Informe a versão esperada e uma ação de revisão");
        if (banco.query("select id from radar_evento_credito where id=? for update", (rs, i) -> rs.getLong(1), id)
                .isEmpty()) throw new IllegalArgumentException("Evento não cadastrado");
        var vigente = versaoPrivada(id);
        // Cancelar conserva a trilha de auditoria; uma nova afirmação exige identidade verificável.
        if (acao != Acao.CANCELAMENTO && identidadeContestada(vigente))
            throw new IllegalStateException("Fonte da identidade do evento contestada");
        var declaracao = acao == Acao.CANCELAMENTO ? vigente.declaracao() : Objects.requireNonNull(d);
        if (mesmaVersao(vigente, acao, declaracao, trecho, arquivo)) return new Gravacao(id, vigente.versao(), false);
        if (vigente.versao() != esperada || vigente.acao() == Acao.CANCELAMENTO)
            throw new IllegalStateException("Versão esperada divergente ou evento cancelado");
        if (vigente.evidencia().sha256().equals(arquivo.sha256())
                && vigente.evidencia().pagina() == trecho.pagina()
                && vigente.evidencia().trecho().equals(trecho.texto()))
            throw new IllegalArgumentException("Revisão exige nova evidência documental");
        validar(acao, vigente.ativo(), declaracao, trecho, arquivo);
        int proxima = esperada + 1;
        inserirVersao(id, proxima, acao, declaracao, trecho, arquivo);
        return new Gravacao(id, proxima, true);
    }

    private void validar(Acao acao, Identidade identidade, Declaracao d, Trecho trecho, ArquivoBaixado arquivo)
            throws IOException {
        EvidenciaEventoCredito.conferirPagina(
                arquivo, trecho.pagina(), identidade.codigo(), identidade.cnpjEmissora(), trecho.texto(), d.lastro());
        if (acao != Acao.CANCELAMENTO
                && d.natureza() == Natureza.OCORRIDO
                && (d.data().isAfter(arquivo.coletadoEm().atZone(BRASILIA).toLocalDate())
                        || PREVISAO.matcher(trecho.texto()).find()))
            throw new IllegalArgumentException("Data futura ou trecho de previsão não confirma ocorrência");
        if (!Boolean.TRUE.equals(banco.queryForObject(
                """
                select exists (select 1 from radar_evento_fonte where documento_id=? and sha256=?)
                    and (select count(*)=1 from radar_evento_fonte where documento_id=?)
                """,
                Boolean.class,
                arquivo.id(),
                arquivo.sha256(),
                arquivo.id())))
            throw new IllegalStateException("Fonte ainda não arquivada ou documento com bytes divergentes");
    }

    private static boolean mesmaVersao(Evento e, Acao acao, Declaracao d, Trecho t, ArquivoBaixado arquivo) {
        var v = e.evidencia();
        return e.acao() == acao
                && e.declaracao().equals(d)
                && v.documentoId() == arquivo.id()
                && v.sha256().equals(arquivo.sha256())
                && v.pagina() == t.pagina()
                && v.trecho().equals(t.texto());
    }

    private void inserirVersao(long id, int versao, Acao acao, Declaracao d, Trecho t, ArquivoBaixado arquivo) {
        int inseridas = banco.update(
                """
                insert into radar_evento_credito_versao(evento_id,codigo,versao,acao,categoria,natureza,escopo,data_evento,
                    lastro,documento_id,fonte_sha256,pagina,trecho,registrado_em)
                select id,codigo,?,?,?,?,?,?,?,?,?,?,?,? from radar_evento_credito where id=?
                on conflict (codigo,documento_id,fonte_sha256,pagina,trecho) do nothing
                """,
                versao,
                acao.name(),
                d.categoria().name(),
                d.natureza().name(),
                d.escopo().name(),
                d.data(),
                d.lastro(),
                arquivo.id(),
                arquivo.sha256(),
                t.pagina(),
                t.texto(),
                arquivo.coletadoEm().atOffset(ZoneOffset.UTC),
                id);
        if (inseridas != 1) throw new IllegalStateException("Evidência já utilizada em evento deste código");
    }

    private record IdentidadeComProva(Identidade ativo, ProvaIdentidade prova) {}

    private record ChaveFonte(Tipo tipo, LocalDate competencia) {}

    private record ChaveIdentidade(String codigo, LocalDate competencia) {}

    private IdentidadeComProva confirmarIdentidade(String codigo, LocalDate competencia) {
        return confirmarIdentidade(codigo, competencia, new HashMap<>());
    }

    private IdentidadeComProva confirmarIdentidade(
            String codigo, LocalDate competencia, Map<ChaveFonte, VigenciaSecuritizacao.Situacao> situacoes) {
        if (!CodigoDoTitulo.valido(codigo) || competencia == null || competencia.getDayOfMonth() != 1)
            throw new IllegalArgumentException("Informe código válido e competência mensal");
        Tipo tipo = codigo.startsWith("CRA") ? Tipo.CRA : Tipo.CRI;
        if (situacoes
                .computeIfAbsent(
                        new ChaveFonte(tipo, competencia),
                        k -> VigenciaSecuritizacao.situacao(banco, k.tipo(), k.competencia()))
                .bloqueada()) throw new IllegalStateException("Fonte mensal da identidade contestada");
        var resultados = banco.query(
                """
                select c.cnpj_emissora,c.certificado,e.emissao,c.serie,l.fonte_url,l.arquivo_sha256,
                       e.registro_geral,c.registro_classe
                from %s c join %s e using(competencia,cnpj_emissora,certificado)
                          join %s l using(competencia)
                where c.competencia=? and c.codigo_cetip=?
                """
                        .formatted(tipo.tabela("classe"), tipo.tabela("emissao"), tipo.tabela("lote")),
                (rs, i) -> new IdentidadeComProva(
                        new Identidade(
                                codigo,
                                tipo,
                                rs.getString("cnpj_emissora"),
                                rs.getString("certificado"),
                                numero(rs.getString("emissao")),
                                numero(rs.getString("serie"))),
                        new ProvaIdentidade(
                                competencia,
                                rs.getString("fonte_url"),
                                rs.getString("arquivo_sha256"),
                                rs.getInt("registro_geral"),
                                rs.getInt("registro_classe"))),
                competencia,
                codigo);
        if (resultados.size() != 1)
            throw new IllegalArgumentException("Cadastro mensal não contém identidade única para o código");
        var identidade = resultados.getFirst();
        if (!tipo.fonte(competencia.getYear())
                .toString()
                .equals(identidade.prova().url())) throw new IllegalStateException("Origem da identidade divergente");
        return identidade;
    }

    private static String numero(String texto) {
        if (texto == null || !texto.matches("[0-9]{1,30}") || new BigInteger(texto).signum() <= 0)
            throw new IllegalArgumentException("Emissão ou série sem identificador positivo");
        return new BigInteger(texto).toString();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<Consulta> consultarFundo(String ticker, LocalDate dataReferencia, Filtro filtro) {
        return radar.consultar(ticker, dataReferencia).map(r -> {
            var posicoes = r.posicoes().stream()
                    .filter(p -> p.evidencia() != null
                            && (filtro.codigo() == null || filtro.codigo().equals(p.codigo())))
                    .toList();
            var porCodigo = posicoes.stream()
                    .collect(java.util.stream.Collectors.groupingBy(
                            RadarCreditoFiiPapel.Posicao::codigo,
                            java.util.LinkedHashMap::new,
                            java.util.stream.Collectors.toList()));
            var codigos = porCodigo.keySet().toArray(String[]::new);
            var cache = new CacheLeituraIdentidade();
            var encontrados = recentes(codigos).stream()
                    .map(e -> new Linha(
                            publicavel(e, cache),
                            porCodigo.getOrDefault(e.ativo().codigo(), List.of()).stream()
                                    .filter(p -> mesmaIdentidade(p, e.ativo()))
                                    .map(p -> new PosicaoTrimestral(p.ordem(), p.registroCsv(), p.valorFii()))
                                    .toList()))
                    .filter(l -> !l.posicoesTrimestrais().isEmpty())
                    .toList();
            // O código e a chave do evento contestado ficam no histórico por código, mas não sustentam
            // uma atribuição ao fundo, mesmo que a posição em outro mês ainda tenha vínculo confirmado.
            var lacunas = new ArrayList<>(r.lacunas());
            if (encontrados.stream().anyMatch(l -> l.evento().identidadeContestada()))
                lacunas.add("EVENTO_COM_FONTE_IDENTIDADE_CONTESTADA");
            var eventos = encontrados.stream()
                    .filter(l -> !l.evento().identidadeContestada())
                    .toList();
            return paginar(r.ticker(), r.fonteFii(), r.cobertura(), filtro, eventos, lacunas);
        });
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Consulta consultarAtivo(Filtro filtro) {
        if (filtro.codigo() == null) throw new IllegalArgumentException("Informe o código");
        var cache = new CacheLeituraIdentidade();
        var linhas = recentes(new String[] {filtro.codigo()}).stream()
                .map(e -> new Linha(publicavel(e, cache), List.of()))
                .toList();
        return paginar(null, null, null, filtro, linhas, List.of());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Evento> historico(long id) {
        var cache = new CacheLeituraIdentidade();
        return banco
                .query(
                        SELECAO
                                + """
                join radar_evento_credito_versao v on v.evento_id=e.id
                join radar_evento_fonte f on f.documento_id=v.documento_id and f.sha256=v.fonte_sha256
                where e.id=? order by v.versao
                """,
                        (rs, i) -> evento(rs),
                        id)
                .stream()
                .map(e -> publicavel(e, cache))
                .toList();
    }

    private List<Evento> recentes(String[] codigos) {
        if (codigos.length == 0) return List.of();
        // Categoria e data só podem filtrar declarações depois de publicavel(), senão o total
        // ou ordenação revela parte de uma declaração suprimida.
        return banco.query(
                SELECAO + VERSAO_VIGENTE + " where e.codigo=any(?) order by e.id desc", (rs, i) -> evento(rs), (Object)
                        codigos);
    }

    private static boolean passaFiltroPublico(Evento e, Filtro f) {
        if (f.categoria() == null && f.de() == null && f.ate() == null) return true;
        var d = e.declaracao();
        return d != null
                && (f.categoria() == null || d.categoria() == f.categoria())
                && (f.de() == null || !d.data().isBefore(f.de()))
                && (f.ate() == null || !d.data().isAfter(f.ate()));
    }

    private Evento versaoPrivada(long id) {
        return banco.queryForObject(SELECAO + VERSAO_VIGENTE + " where e.id=?", (rs, i) -> evento(rs), id);
    }

    private static final String SELECAO =
            """
            select e.*,v.versao,v.acao,v.categoria,v.natureza,v.escopo,v.data_evento,v.lastro,v.pagina,v.trecho,
                v.registrado_em,f.documento_id,f.url,f.sha256,f.coletado_em,
                exists(select 1 from radar_evento_fonte outra where outra.documento_id=f.documento_id
                    and outra.sha256<>f.sha256) as fonte_divergente
            from radar_evento_credito e
            """;

    private static final String VERSAO_VIGENTE =
            """
            join lateral (select v.* from radar_evento_credito_versao v
                 where v.evento_id=e.id order by v.versao desc limit 1) v on true
            join radar_evento_fonte f on f.documento_id=v.documento_id and f.sha256=v.fonte_sha256
            """;

    private static Evento evento(ResultSet rs) throws SQLException {
        var identidade = new Identidade(
                rs.getString("codigo"),
                Tipo.valueOf(rs.getString("tipo")),
                rs.getString("cnpj_emissora"),
                rs.getString("certificado"),
                rs.getString("emissao"),
                rs.getString("serie"));
        var competencia = rs.getObject("competencia_identidade", LocalDate.class);
        var prova = new ProvaIdentidade(
                competencia,
                identidade.tipo().fonte(competencia.getYear()).toString(),
                rs.getString("sha256_identidade"),
                rs.getInt("registro_geral"),
                rs.getInt("registro_classe"));
        var d = new Declaracao(
                Categoria.valueOf(rs.getString("categoria")),
                rs.getObject("data_evento", LocalDate.class),
                Natureza.valueOf(rs.getString("natureza")),
                Escopo.valueOf(rs.getString("escopo")),
                rs.getString("lastro"));
        var documento = new Documento(
                rs.getLong("documento_id"),
                rs.getString("url"),
                rs.getString("sha256"),
                rs.getObject("coletado_em", OffsetDateTime.class),
                rs.getInt("pagina"),
                rs.getString("trecho"));
        return new Evento(
                rs.getLong("id"),
                rs.getInt("versao"),
                Acao.valueOf(rs.getString("acao")),
                identidade,
                prova,
                d,
                rs.getBoolean("fonte_divergente")
                        ? Verificabilidade.FONTE_DIVERGENTE
                        : Verificabilidade.TRECHO_E_IDENTIDADE_CONFERIDOS,
                false,
                documento,
                rs.getObject("registrado_em", OffsetDateTime.class));
    }

    private boolean identidadeContestada(Evento e) {
        return new CacheLeituraIdentidade().contestada(e);
    }

    // Somente durante uma consulta REPEATABLE_READ: o estado do período e a identidade corrente são
    // reutilizados, mas toda prova histórica continua comparada individualmente (SHA, chave e ordinais).
    private final class CacheLeituraIdentidade {
        private final Map<ChaveFonte, VigenciaSecuritizacao.Situacao> situacoes = new HashMap<>();
        private final Map<ChaveIdentidade, Optional<IdentidadeComProva>> atuais = new HashMap<>();

        boolean contestada(Evento e) {
            var chave =
                    new ChaveIdentidade(e.ativo().codigo(), e.provaIdentidade().competencia());
            return atuais.computeIfAbsent(chave, k -> {
                        try {
                            return Optional.of(confirmarIdentidade(k.codigo(), k.competencia(), situacoes));
                        } catch (IllegalArgumentException | IllegalStateException ex) {
                            // Sem registro único, fonte contestada ou origem divergente: não declarar identidade.
                            return Optional.empty();
                        }
                    })
                    .filter(atual ->
                            atual.ativo().equals(e.ativo()) && atual.prova().equals(e.provaIdentidade()))
                    .isEmpty();
        }
    }

    private Evento publicavel(Evento e, CacheLeituraIdentidade cache) {
        boolean identidadeContestada = cache.contestada(e);
        if (!identidadeContestada && e.verificabilidade() == Verificabilidade.TRECHO_E_IDENTIDADE_CONFERIDOS) return e;
        var fonte = e.evidencia();
        var referencia = new Documento(
                fonte.documentoId(), fonte.url(), fonte.sha256(), fonte.coletadoEm(), fonte.pagina(), null);
        return new Evento(
                e.id(),
                e.versao(),
                e.acao(),
                e.ativo(),
                e.provaIdentidade(),
                null,
                Verificabilidade.FONTE_DIVERGENTE,
                identidadeContestada,
                referencia,
                e.registradoEm());
    }

    private static boolean mesmaIdentidade(RadarCreditoFiiPapel.Posicao p, Identidade a) {
        var e = p.evidencia();
        return a.codigo().equals(p.codigo())
                && a.tipo() == p.tipoInforme()
                && a.cnpjEmissora().equals(e.cnpjEmissora())
                && a.certificado().equals(e.certificado())
                && a.emissao().equals(numero(e.emissao()))
                && a.serie().equals(numero(e.serie()));
    }

    private static Consulta paginar(
            String ticker,
            RadarCreditoFiiPapel.FonteFii fonte,
            RadarCreditoFiiPapel.Cobertura cobertura,
            Filtro filtro,
            List<Linha> eventos,
            List<String> lacunasOrigem) {
        var lacunas = new ArrayList<>(lacunasOrigem);
        if (eventos.stream()
                .anyMatch(l -> l.evento().verificabilidade() == Verificabilidade.FONTE_DIVERGENTE
                        && !l.evento().identidadeContestada())) lacunas.add("EVENTO_COM_FONTE_DIVERGENTE");
        if (!lacunas.contains("EVENTO_COM_FONTE_IDENTIDADE_CONTESTADA")
                && eventos.stream().anyMatch(l -> l.evento().identidadeContestada()))
            lacunas.add("EVENTO_COM_FONTE_IDENTIDADE_CONTESTADA");
        // Redação de declaração é anterior a ordenação e filtro.
        eventos = eventos.stream()
                .filter(l -> passaFiltroPublico(l.evento(), filtro))
                .sorted(java.util.Comparator.<Linha, LocalDate>comparing(
                                l -> l.evento().declaracao() == null
                                        ? null
                                        : l.evento().declaracao().data(),
                                java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder()))
                        .thenComparing(java.util.Comparator.comparingLong(
                                        (Linha l) -> l.evento().id())
                                .reversed()))
                .toList();
        if (eventos.stream()
                .noneMatch(l -> l.evento().verificabilidade() == Verificabilidade.TRECHO_E_IDENTIDADE_CONFERIDOS
                        && l.evento().acao() != Acao.CANCELAMENTO))
            lacunas.add("SEM_EVENTO_VIGENTE_VERIFICADO_NO_RECORTE");
        int inicio = (int) Math.min(eventos.size(), (filtro.pagina() - 1L) * filtro.tamanhoPagina());
        int fim = inicio + Math.min(filtro.tamanhoPagina(), eventos.size() - inicio);
        return new Consulta(
                ticker,
                fonte,
                cobertura,
                filtro,
                eventos.size(),
                Math.ceilDiv(eventos.size(), filtro.tamanhoPagina()),
                eventos.subList(inicio, fim),
                List.copyOf(lacunas),
                AVISO);
    }
}
