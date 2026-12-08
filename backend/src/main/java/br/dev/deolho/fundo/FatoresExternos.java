package br.dev.deolho.fundo;

import br.dev.deolho.fundo.fator.Catalogo;
import br.dev.deolho.fundo.fator.Lote;
import br.dev.deolho.fundo.fator.Ponto;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava e serve as séries de fatores externos (docs/fatores-externos.md). Reimportar o mesmo arquivo não grava nada:
 * o documento é achado pela URL e pelo SHA-256, e um ponto com o mesmo valor do último gravado é ignorado. Um valor
 * diferente (a fonte revisou) vira a versão seguinte do ponto, apontando o documento novo; a anterior fica guardada.
 */
@Service
class FatoresExternos {
    static final String AVISO = "Séries que descrevem o ambiente (clima, preços internacionais, diesel, safra). Não"
            + " medem nem presumem impacto sobre um devedor ou sobre o fundo.";

    private final JdbcTemplate banco;

    FatoresExternos(JdbcTemplate banco) {
        this.banco = banco;
    }

    record Resultado(int novos, int revisados, int iguais) {
        Resultado mais(Resultado outro) {
            return new Resultado(novos + outro.novos, revisados + outro.revisados, iguais + outro.iguais);
        }
    }

    record FonteResposta(String nome, String pagina) {}

    record LicencaResposta(String nome, String url) {}

    record SerieResumo(
            String codigo,
            String nome,
            String grupo,
            FonteResposta fonte,
            LicencaResposta licenca,
            String frequencia,
            String unidade,
            String especificacao,
            String metodo,
            int pontos,
            int recortes,
            LocalDate primeiraReferencia,
            LocalDate ultimaReferencia,
            String ultimoPeriodo,
            OffsetDateTime ultimaColeta) {}

    record CatalogoResposta(String aviso, List<SerieResumo> series, List<Catalogo.Lacuna> lacunas) {}

    record DocumentoResposta(String url, OffsetDateTime coletadoEm, String sha256, String licenca) {}

    record PontoResposta(
            String periodo,
            LocalDate referencia,
            String recorte,
            BigDecimal valor,
            String rotulo,
            Integer observacoes,
            int versao,
            DocumentoResposta documento) {}

    record PontosResposta(
            String aviso, SerieResumo serie, LocalDate desde, String recorte, List<PontoResposta> pontos) {}

    private record Ultimo(int versao, String periodo, BigDecimal valor, String rotulo, Integer observacoes) {
        boolean igual(Ponto p) {
            return periodo.equals(p.periodo())
                    && valor.compareTo(p.valor()) == 0
                    && Objects.equals(rotulo, p.rotulo())
                    && Objects.equals(observacoes, p.observacoes());
        }
    }

    @Transactional
    public Resultado gravar(Lote lote) {
        long documento = documento(lote);
        var agora = Timestamp.from(Instant.now());
        var total = new Resultado(0, 0, 0);
        var definicoes = Catalogo.porCodigo();
        for (var serie : lote.series()) {
            var d = definicoes.get(serie.codigo());
            banco.update(
                    """
                    insert into fator_serie(codigo,nome,grupo,fonte,fonte_pagina,licenca,licenca_url,frequencia,unidade,
                        especificacao,metodo,atualizada_em)
                    values (?,?,?,?,?,?,?,?,?,?,?,?)
                    on conflict (codigo) do update set nome=excluded.nome, grupo=excluded.grupo, fonte=excluded.fonte,
                        fonte_pagina=excluded.fonte_pagina, licenca=excluded.licenca, licenca_url=excluded.licenca_url,
                        frequencia=excluded.frequencia, unidade=excluded.unidade, especificacao=excluded.especificacao,
                        metodo=excluded.metodo, atualizada_em=excluded.atualizada_em
                    """,
                    d.codigo(),
                    d.nome(),
                    d.grupo(),
                    d.fonte().nome(),
                    d.fonte().pagina(),
                    d.fonte().licenca(),
                    d.fonte().licencaUrl(),
                    d.frequencia(),
                    serie.unidade() == null ? d.unidade() : serie.unidade(),
                    serie.especificacao() == null ? d.especificacao() : serie.especificacao(),
                    d.metodo(),
                    agora);
            total = total.mais(gravarPontos(serie, documento, agora));
        }
        return total;
    }

    private long documento(Lote lote) {
        var d = lote.documento();
        var existente = banco.queryForList(
                "select id from fator_documento where fonte_url=? and arquivo_sha256=?",
                Long.class,
                d.url(),
                d.sha256());
        if (!existente.isEmpty()) return existente.getFirst();
        return banco.queryForObject(
                """
                insert into fator_documento(fonte_url,arquivo_sha256,tamanho_bytes,coletado_em,licenca)
                values (?,?,?,?,?) returning id
                """,
                Long.class,
                d.url(),
                d.sha256(),
                d.tamanho(),
                Timestamp.from(d.coletadoEm()),
                d.licenca());
    }

    private Resultado gravarPontos(Lote.SerieLida serie, long documento, Timestamp agora) {
        var ultimos = new HashMap<String, Ultimo>();
        banco.query(
                """
                select distinct on (referencia, recorte) referencia, recorte, versao, periodo, valor, rotulo, observacoes
                from fator_ponto where serie=? order by referencia, recorte, versao desc
                """,
                rs -> {
                    ultimos.put(
                            rs.getObject("referencia", LocalDate.class) + "|" + rs.getString("recorte"),
                            new Ultimo(
                                    rs.getInt("versao"),
                                    rs.getString("periodo"),
                                    rs.getBigDecimal("valor"),
                                    rs.getString("rotulo"),
                                    rs.getObject("observacoes", Integer.class)));
                },
                serie.codigo());
        int novos = 0;
        int revisados = 0;
        int iguais = 0;
        var inserir = new ArrayList<Object[]>();
        for (var p : serie.pontos()) {
            var ultimo = ultimos.get(p.referencia() + "|" + p.recorte());
            int versao;
            if (ultimo == null) {
                versao = 1;
                novos++;
            } else if (ultimo.igual(p)) {
                iguais++;
                continue;
            } else {
                versao = ultimo.versao() + 1;
                revisados++;
            }
            inserir.add(new Object[] {
                serie.codigo(),
                p.referencia(),
                p.recorte(),
                versao,
                p.periodo(),
                p.valor(),
                p.rotulo(),
                p.observacoes(),
                documento,
                agora
            });
        }
        banco.batchUpdate(
                """
                insert into fator_ponto(serie,referencia,recorte,versao,periodo,valor,rotulo,observacoes,documento_id,
                    gravado_em)
                values (?,?,?,?,?,?,?,?,?,?)
                """,
                inserir);
        return new Resultado(novos, revisados, iguais);
    }

    CatalogoResposta catalogo() {
        var series = new ArrayList<SerieResumo>();
        for (var d : Catalogo.SERIES) series.add(resumo(d));
        return new CatalogoResposta(AVISO, series, Catalogo.LACUNAS);
    }

    /** Vazio quando o código não está no catálogo. Série do catálogo ainda não importada: lista vazia. */
    Optional<PontosResposta> pontos(String codigo, LocalDate desde, String recorte) {
        var d = Catalogo.porCodigo().get(codigo);
        if (d == null) return Optional.empty();
        var pontos = banco.query(
                """
                select p.periodo, p.referencia, p.recorte, p.valor, p.rotulo, p.observacoes, p.versao,
                    d.fonte_url, d.coletado_em, d.arquivo_sha256, d.licenca
                from (select distinct on (referencia, recorte) * from fator_ponto where serie=?
                      order by referencia, recorte, versao desc) p
                join fator_documento d on d.id = p.documento_id
                where (cast(? as date) is null or p.referencia >= ?) and (cast(? as text) is null or p.recorte = ?)
                order by p.referencia, p.recorte
                """,
                (rs, i) -> new PontoResposta(
                        rs.getString("periodo"),
                        rs.getObject("referencia", LocalDate.class),
                        rs.getString("recorte"),
                        valor(rs.getBigDecimal("valor")),
                        rs.getString("rotulo"),
                        rs.getObject("observacoes", Integer.class),
                        rs.getInt("versao"),
                        new DocumentoResposta(
                                rs.getString("fonte_url"),
                                rs.getObject("coletado_em", OffsetDateTime.class)
                                        .withOffsetSameInstant(ZoneOffset.UTC),
                                rs.getString("arquivo_sha256"),
                                rs.getString("licenca"))),
                codigo,
                desde,
                desde,
                recorte,
                recorte);
        return Optional.of(new PontosResposta(AVISO, resumo(d), desde, recorte, pontos));
    }

    private SerieResumo resumo(Catalogo.Definicao d) {
        var linha = banco.queryForList(
                """
                select s.unidade, s.especificacao,
                    (select count(*) from (select distinct referencia, recorte from fator_ponto where serie=s.codigo) x)
                        as pontos,
                    (select count(distinct recorte) from fator_ponto where serie=s.codigo) as recortes,
                    (select min(referencia) from fator_ponto where serie=s.codigo) as primeira,
                    (select max(referencia) from fator_ponto where serie=s.codigo) as ultima,
                    (select p.periodo from fator_ponto p where p.serie=s.codigo
                        order by p.referencia desc, p.versao desc, p.recorte limit 1) as ultimo_periodo,
                    (select max(d.coletado_em) from fator_ponto p join fator_documento d on d.id=p.documento_id
                        where p.serie=s.codigo) as ultima_coleta
                from fator_serie s where s.codigo=?
                """,
                d.codigo());
        var fonte = new FonteResposta(d.fonte().nome(), d.fonte().pagina());
        var licenca = new LicencaResposta(d.fonte().licenca(), d.fonte().licencaUrl());
        if (linha.isEmpty())
            return new SerieResumo(
                    d.codigo(),
                    d.nome(),
                    d.grupo(),
                    fonte,
                    licenca,
                    d.frequencia(),
                    d.unidade(),
                    d.especificacao(),
                    d.metodo(),
                    0,
                    0,
                    null,
                    null,
                    null,
                    null);
        var r = linha.getFirst();
        var coleta = (Timestamp) r.get("ultima_coleta");
        return new SerieResumo(
                d.codigo(),
                d.nome(),
                d.grupo(),
                fonte,
                licenca,
                d.frequencia(),
                (String) r.get("unidade"),
                (String) r.get("especificacao"),
                d.metodo(),
                ((Number) r.get("pontos")).intValue(),
                ((Number) r.get("recortes")).intValue(),
                data(r.get("primeira")),
                data(r.get("ultima")),
                (String) r.get("ultimo_periodo"),
                coleta == null ? null : coleta.toInstant().atOffset(ZoneOffset.UTC));
    }

    /** Sem os zeros da coluna numeric(20,6) e sem notação científica: 80,000000 sai 80, não 8E+1. */
    static BigDecimal valor(BigDecimal gravado) {
        var semZeros = gravado.stripTrailingZeros();
        return semZeros.scale() < 0 ? semZeros.setScale(0) : semZeros;
    }

    private static LocalDate data(Object valor) {
        return valor == null ? null : ((java.sql.Date) valor).toLocalDate();
    }
}
