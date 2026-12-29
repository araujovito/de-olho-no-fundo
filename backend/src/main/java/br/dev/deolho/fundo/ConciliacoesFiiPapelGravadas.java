package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.fii.LoteInforme;
import br.dev.deolho.fundo.fundosnet.TipoColetado;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.math.BigDecimal;
import java.math.MathContext;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registro interno, append-only, dos pilotos KNCR11/KNSC11. Lê unicamente as fontes já guardadas e verificadas, na data
 * idêntica; não aceita resultado pronto nem monta códigos a partir de documentos de outra classe. Gaps declarados
 * são preservados (não confundidos com leitura incompleta). Nenhum snapshot deste piloto é servido publicamente.
 */
@Service
class ConciliacoesFiiPapelGravadas {
    private static final Set<String> TIPOS_CRI = Set.of("CRI", "CRA", "CRI/CRA");
    private static final DateTimeFormatter DATA_FNET = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    private final JdbcTemplate banco;
    private final ConciliarFiiPapel conciliador;
    private final JsonMapper json = JsonMapper.builder()
            .addModule(new Jdk8Module())
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    ConciliacoesFiiPapelGravadas(JdbcTemplate banco, ConciliarFiiPapel conciliador) {
        this.banco = banco;
        this.conciliador = conciliador;
    }

    record Gravacao(long id, int versao, boolean nova, String conteudoSha256) {}

    private record InformeGuardado(
            int versao,
            LocalDate entrega,
            String nome,
            int posicoes,
            BigDecimal valorTotal,
            String fonte,
            String arquivos,
            String sha256,
            String conteudoSha256,
            Instant coletadoEm) {}

    private record RelatorioGuardado(
            long id,
            int versao,
            String sha256,
            String fonte,
            OffsetDateTime entrega,
            OffsetDateTime coletadoEm,
            byte[] pdf) {}

    private record Snapshot(
            String regra,
            String conteudoInformeSha256,
            LocalDate entregaInforme,
            Instant coletaInforme,
            String urlRelatorio,
            String urlColetaRelatorio,
            OffsetDateTime entregaRelatorio,
            OffsetDateTime coletaRelatorio,
            ConciliarFiiPapel.Resultado resultado) {}

    /** Somente a versão vigente conhecida de cada fonte. Não recua para versão antiga se a vigente for incompleta. */
    @Transactional
    public Gravacao gravarKncr(LocalDate dataReferencia, long documentoId, Instant agora) {
        return gravar(FundoConciliavel.KNCR11, dataReferencia, documentoId, agora);
    }

    @Transactional
    public Gravacao gravar(FundoConciliavel fundo, LocalDate dataReferencia, long documentoId, Instant agora) {
        Objects.requireNonNull(fundo, "fundo conciliável");
        exigirDataTrimestral(dataReferencia);
        Objects.requireNonNull(agora, "momento da gravação");
        if (documentoId <= 0) throw new IllegalArgumentException("Documento do relatório inválido");

        // A mesma trava da importação FII serializa versões e impede mistura com retificações concorrentes.
        var ticker = banco.queryForList("select ticker from fundo where cnpj=? for update", String.class, fundo.cnpj);
        if (!ticker.equals(List.of(fundo.name())))
            throw new IllegalStateException("Identidade " + fundo.name() + " não cadastrada ou divergente");
        var informe = informeVigente(fundo, dataReferencia);
        var ativos = ativos(fundo, dataReferencia, informe);
        var trimestre = new InformeFiiCvm.TrimestreFii(
                dataReferencia, informe.versao(), informe.entrega(), informe.nome(), ativos);
        var lote = new InformeFiiCvm.LoteTrimestral(
                fundo.cnpj,
                List.of(trimestre),
                URI.create(informe.fonte()),
                List.of(informe.arquivos().split(" \\+ ")),
                informe.sha256(),
                informe.coletadoEm());
        var relatorio = relatorioVigente(fundo, documentoId, dataReferencia);
        var fonte = new ConciliarFiiPapel.FonteRelatorio(relatorio.id(), dataReferencia, relatorio.versao());
        var r =
                switch (fundo) {
                    case KNCR11 -> conciliador.conciliarKncr(lote, fonte, relatorio.pdf());
                    case KNSC11 -> conciliador.conciliarKnsc(lote, fonte, relatorio.pdf());
                    case KNUQ11 -> conciliador.conciliarKnuq(lote, fonte, relatorio.pdf());
                };
        if (!r.sha256Relatorio().equals(relatorio.sha256()))
            throw new IllegalStateException("Hash do relatório não corresponde ao documento guardado");
        conferirResultado(r, ativos, lote.arquivos());
        var snapshot = new Snapshot(
                fundo.regra,
                informe.conteudoSha256(),
                informe.entrega(),
                informe.coletadoEm(),
                fonte.url(),
                relatorio.fonte(),
                relatorio.entrega(),
                relatorio.coletadoEm(),
                r);
        var serializado = serializar(snapshot);
        var hash = CsvCvm.sha256(serializado.getBytes(StandardCharsets.UTF_8));

        var anteriores = banco.query(
                """
                select id, versao, conteudo_sha256 from conciliacao_fii_papel_versao
                where cnpj_classe=? and data_referencia=? order by versao desc limit 1
                """,
                (rs, i) -> new Gravacao(rs.getLong("id"), rs.getInt("versao"), false, rs.getString("conteudo_sha256")),
                fundo.cnpj,
                dataReferencia);
        if (!anteriores.isEmpty() && anteriores.getFirst().conteudoSha256().equals(hash)) return anteriores.getFirst();
        int versao =
                anteriores.isEmpty() ? 1 : Math.addExact(anteriores.getFirst().versao(), 1);
        var id = banco.queryForObject(
                """
                insert into conciliacao_fii_papel_versao(cnpj_classe,data_referencia,versao,regra,versao_informe,
                    documento_relatorio,versao_relatorio,sha256_informe,conteudo_informe_sha256,sha256_relatorio,
                    total_cri_informe_reais,total_cri_relatorio_milhoes,valor_informe_ligado_reais,
                    fracao_informe_ligada,lotes_sem_chave,lotes_sem_linha,linhas_agrupadas,resultado_json,
                    conteudo_sha256,importado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) returning id
                """,
                Long.class,
                fundo.cnpj,
                dataReferencia,
                versao,
                fundo.regra,
                r.versaoInforme(),
                relatorio.id(),
                relatorio.versao(),
                r.sha256Informe(),
                informe.conteudoSha256(),
                r.sha256Relatorio(),
                r.totalCriInformeReais(),
                r.totalCriRelatorioMilhoes(),
                r.valorInformeLigadoReais(),
                r.fracaoInformeLigada().orElseThrow(),
                r.lotesSemChave().size(),
                r.conciliacao().lotesSemLinha().size(),
                r.linhasAgrupadas().size(),
                serializado,
                hash,
                agora.atOffset(ZoneOffset.UTC));
        return new Gravacao(id, versao, true, hash);
    }

    /** As mesmas guardas de fonte da gravação, para revisão/consulta sem efeitos nem fallback. */
    record FontesAtuais(
            int versaoInforme,
            String shaInforme,
            String shaConteudoInforme,
            Instant coletaInforme,
            long documentoRelatorio,
            int versaoRelatorio,
            String shaRelatorio,
            OffsetDateTime coletaRelatorio) {}

    @Transactional(readOnly = true)
    public FontesAtuais validarFontes(FundoConciliavel fundo, LocalDate data, long documentoId) {
        exigirDataTrimestral(data);
        var ticker = banco.queryForList("select ticker from fundo where cnpj=?", String.class, fundo.cnpj);
        if (!ticker.equals(List.of(fundo.name())))
            throw new IllegalStateException("Identidade não cadastrada ou divergente");
        var informe = informeVigente(fundo, data);
        if (VigenciaInformeFii.evidenciaDivergente(banco, fundo.cnpj, data, informe.versao(), true))
            throw new IllegalStateException("Fonte CVM posterior ou conflitante observada na coleta");
        ativos(fundo, data, informe);
        var relatorio = relatorioVigente(fundo, documentoId, data);
        return new FontesAtuais(
                informe.versao(),
                informe.sha256(),
                informe.conteudoSha256(),
                informe.coletadoEm(),
                relatorio.id(),
                relatorio.versao(),
                relatorio.sha256(),
                relatorio.coletadoEm());
    }

    private static void exigirDataTrimestral(LocalDate data) {
        if (data == null || data.getMonthValue() % 3 != 0 || data.getDayOfMonth() != data.lengthOfMonth())
            throw new IllegalArgumentException("Data exata de encerramento trimestral exigida");
    }

    private InformeGuardado informeVigente(FundoConciliavel fundo, LocalDate data) {
        var informes = banco.query(
                """
                select versao,data_entrega,nome_informado,posicoes,valor_total,fonte_url,arquivos_csv,
                    arquivo_sha256,conteudo_sha256,coletado_em from informe_trimestral_fii
                where cnpj_classe=? and data_referencia=? order by versao desc limit 1
                """,
                (rs, i) -> new InformeGuardado(
                        rs.getInt("versao"),
                        rs.getObject("data_entrega", LocalDate.class),
                        rs.getString("nome_informado"),
                        rs.getInt("posicoes"),
                        rs.getBigDecimal("valor_total"),
                        rs.getString("fonte_url"),
                        rs.getString("arquivos_csv"),
                        rs.getString("arquivo_sha256"),
                        rs.getString("conteudo_sha256"),
                        rs.getObject("coletado_em", OffsetDateTime.class).toInstant()),
                fundo.cnpj,
                data);
        if (informes.isEmpty()) throw new IllegalStateException("Sem informe trimestral " + fundo.name() + " na data");
        var informe = informes.getFirst();
        var ano = data.getYear();
        var arquivosEsperados =
                Set.of("inf_trimestral_fii_geral_" + ano + ".csv", "inf_trimestral_fii_ativo_" + ano + ".csv");
        if (!informe.fonte().equals(InformeFiiCvm.fonteTrimestral(ano).toString())
                || !Set.of(informe.arquivos().split(" \\+ ")).equals(arquivosEsperados))
            throw new IllegalStateException("Origem do informe trimestral não corresponde à CVM");
        if (VigenciaInformeFii.evidenciaDivergente(banco, fundo.cnpj, data, informe.versao(), false))
            throw new IllegalStateException("Versão CVM conflitante ou posterior observada na coleta");
        return informe;
    }

    private List<InformeFiiCvm.AtivoFii> ativos(FundoConciliavel fundo, LocalDate data, InformeGuardado informe) {
        var ativos = banco.query(
                """
                select ordem,tipo,emissor,cnpj_emissor_informado,cnpj_emissor,emissao,serie,codigo_acao,nome_ativo,
                    data_vencimento,quantidade,valor,codigo_titulo,registro_csv
                from ativo_trimestral_fii where cnpj_classe=? and data_referencia=? and versao=? order by ordem
                """,
                (rs, i) -> {
                    var registro = rs.getObject("registro_csv", Integer.class);
                    if (registro == null || registro < 2)
                        throw new IllegalStateException("Informe sem proveniência por posição; não há conciliação");
                    var a = new InformeFiiCvm.AtivoFii(
                            rs.getInt("ordem"),
                            rs.getString("tipo"),
                            rs.getString("emissor"),
                            rs.getString("cnpj_emissor_informado"),
                            rs.getString("cnpj_emissor"),
                            rs.getString("emissao"),
                            rs.getString("serie"),
                            rs.getString("codigo_acao"),
                            rs.getString("nome_ativo"),
                            rs.getObject("data_vencimento", LocalDate.class),
                            rs.getBigDecimal("quantidade"),
                            rs.getBigDecimal("valor"),
                            registro);
                    if (a.ordem() != i + 1
                            || !Objects.equals(
                                    rs.getString("codigo_titulo"),
                                    a.codigoTitulo().orElse(null)))
                        throw new IllegalStateException("Ordem ou código do informe inconsistente");
                    return a;
                },
                fundo.cnpj,
                data,
                informe.versao());
        var soma = ativos.stream().map(InformeFiiCvm.AtivoFii::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (ativos.isEmpty()
                || ativos.size() != informe.posicoes()
                || ativos.stream()
                                .map(InformeFiiCvm.AtivoFii::registroCsv)
                                .distinct()
                                .count()
                        != ativos.size()
                || soma.compareTo(informe.valorTotal()) != 0
                || !GravadorInformeFii.conteudo(ativos).equals(informe.conteudoSha256()))
            throw new IllegalStateException("Informe trimestral incompleto ou divergente de seu conteúdo guardado");
        return List.copyOf(ativos);
    }

    private RelatorioGuardado relatorioVigente(FundoConciliavel fundo, long documentoId, LocalDate data) {
        var referencia = data.format(DATA_FNET);
        // Não inventa referência a partir da competência mensal; exige a data impressa na listagem.
        var candidatos = banco.query(
                """
                select id,versao,arquivo_sha256,fonte_url,data_entrega,coletado_em,arquivo from documento_fundosnet
                where cnpj_fundo=? and tipo=? and formato='PDF' and status='AC' and data_referencia_texto=?
                    and competencia=? order by versao desc,id desc limit 2
                """,
                (rs, i) -> new RelatorioGuardado(
                        rs.getLong("id"),
                        rs.getInt("versao"),
                        rs.getString("arquivo_sha256"),
                        rs.getString("fonte_url"),
                        rs.getObject("data_entrega", OffsetDateTime.class),
                        rs.getObject("coletado_em", OffsetDateTime.class),
                        rs.getBytes("arquivo")),
                fundo.cnpj,
                TipoColetado.RELATORIO_GERENCIAL.rotulo(),
                referencia,
                data.withDayOfMonth(1));
        if (candidatos.isEmpty()
                || candidatos.getFirst().id() != documentoId
                || candidatos.size() == 2
                        && candidatos.get(1).versao() == candidatos.getFirst().versao())
            throw new IllegalStateException(
                    "Relatório vigente " + fundo.name() + " na data exata ausente, ambíguo ou de outro fundo");
        var relatorio = candidatos.getFirst();
        if (!relatorio
                .fonte()
                .equals("https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=" + documentoId))
            throw new IllegalStateException("Origem do relatório não corresponde ao Fundos.NET");
        if (!CsvCvm.sha256(relatorio.pdf()).equals(relatorio.sha256())
                || Boolean.TRUE.equals(banco.queryForObject(
                        """
                        select exists(select 1 from documento_fundosnet_divergente where documento_id=?)
                        """,
                        Boolean.class,
                        documentoId))) throw new IllegalStateException("Relatório guardado com divergência de arquivo");
        return relatorio;
    }

    /**
     * O motor não pode omitir um lote: inclusive sem código/quantidade ele entra no denominador e no snapshot.
     * Vínculo por código não comprova igualdade de valor/tranche.
     */
    private static void conferirResultado(
            ConciliarFiiPapel.Resultado r, List<InformeFiiCvm.AtivoFii> ativos, List<String> arquivos) {
        Verificacao.exigir(r.relatorio().url(), r.verificacoes());
        var csv =
                arquivos.stream().filter(a -> a.contains("_ativo_")).findFirst().orElseThrow();
        var esperado = new HashMap<String, BigDecimal>();
        for (var a : ativos)
            if (TIPOS_CRI.contains(a.tipo())) esperado.put(csv + " registro " + a.registroCsv(), a.valor());
        var total = esperado.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        var apurado = new HashMap<String, BigDecimal>();
        for (var g : r.conciliacao().grupos()) for (var l : g.lotes()) incluir(apurado, l.origem(), l.valorReais());
        for (var sobra : r.conciliacao().lotesSemLinha())
            incluir(apurado, sobra.lote().origem(), sobra.lote().valorReais());
        for (var semChave : r.lotesSemChave())
            incluir(
                    apurado,
                    csv + " registro " + semChave.ativo().registroCsv(),
                    semChave.ativo().valor());
        var ligado = r.conciliacao().grupos().stream()
                .flatMap(g -> g.lotes().stream())
                .map(LoteInforme::valorReais)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        var valorRelatorio = r.conciliacao()
                .tranches()
                .map(t -> t.linha().valorMilhoes())
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .add(r.linhasAgrupadas().stream().map(l -> l.valorMilhoes()).reduce(BigDecimal.ZERO, BigDecimal::add));
        if (total.signum() <= 0
                || valorRelatorio.signum() <= 0
                || !esperado.keySet().equals(apurado.keySet())
                || esperado.entrySet().stream().anyMatch(e -> e.getValue().compareTo(apurado.get(e.getKey())) != 0)
                || total.compareTo(r.totalCriInformeReais()) != 0
                || ligado.compareTo(r.valorInformeLigadoReais()) != 0
                || valorRelatorio.compareTo(r.totalCriRelatorioMilhoes()) != 0
                || r.fracaoInformeLigada().isEmpty()
                || total.signum() > 0
                        && ligado.divide(total, MathContext.DECIMAL64)
                                        .compareTo(r.fracaoInformeLigada().orElseThrow())
                                != 0)
            throw new IllegalStateException("Conciliação incompleta ou totais inconsistentes");
    }

    private static void incluir(Map<String, BigDecimal> lotes, String origem, BigDecimal valor) {
        if (lotes.putIfAbsent(origem, valor) != null)
            throw new IllegalStateException("Lote do informe duplicado na conciliação: " + origem);
    }

    private String serializar(Snapshot snapshot) {
        try {
            return json.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Resultado da conciliação não serializável", e);
        }
    }
}
