package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.LeitorCda;
import br.dev.deolho.fundo.carteira.conciliacao.MotorConciliacao;
import br.dev.deolho.fundo.carteira.rastreabilidade.Comparacao;
import br.dev.deolho.fundo.carteira.rastreabilidade.FundoComparado;
import br.dev.deolho.fundo.carteira.rastreabilidade.Rastreabilidade;
import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import br.dev.deolho.fundo.fundosnet.TipoColetado;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Calcula e guarda a rastreabilidade de cada fundo do comparador, trimestre a trimestre, a partir dos documentos já
 * guardados em {@code documento_fundosnet}; não vai ao Fundos.NET. Para cada competência com CDA ativa, usa o
 * Relatório Gerencial ativo do mesmo mês (status AC, maior versão).
 */
@Service
class RastreabilidadeTrimestral {
    private final JdbcTemplate banco;
    private final ArquivosFundosNet arquivos;
    private final LeitorCda leitor;
    private final ExtratorRelatorioGerencial extrator;

    RastreabilidadeTrimestral(
            JdbcTemplate banco, ArquivosFundosNet arquivos, LeitorCda leitor, ExtratorRelatorioGerencial extrator) {
        this.banco = banco;
        this.arquivos = arquivos;
        this.leitor = leitor;
        this.extrator = extrator;
    }

    /** Uma medida com os documentos de onde saiu. */
    record Registro(
            FundoComparado fundo,
            Rastreabilidade medida,
            Optional<Long> documentoCda,
            Optional<Long> documentoRelatorio) {}

    /** A comparação e, por fundo e competência, os documentos usados. */
    record Resultado(Comparacao comparacao, Map<String, Map<YearMonth, Registro>> registros) {}

    @Transactional
    public List<Registro> calcular(FundoComparado fundo) {
        var cdas = ativos(fundo.cnpj(), TipoColetado.CDA);
        var relatorios = ativos(fundo.cnpj(), TipoColetado.RELATORIO_GERENCIAL);
        var registros = new ArrayList<Registro>();
        for (var e : cdas.entrySet()) {
            var registro = medir(fundo, e.getKey(), e.getValue(), Optional.ofNullable(relatorios.get(e.getKey())));
            gravar(registro);
            registros.add(registro);
        }
        return registros;
    }

    private Registro medir(FundoComparado fundo, YearMonth mes, long idCda, Optional<Long> idRelatorio) {
        var documentoCda = arquivos.carregar(idCda);
        CarteiraCda cda;
        try {
            cda = leitor.ler(documentoCda.conteudo(), "Fundos.NET id " + idCda);
        } catch (DocumentoRecusado e) {
            return new Registro(
                    fundo,
                    Rastreabilidade.ausente(mes, Optional.empty(), "CDA recusada na leitura: " + e.getMessage()),
                    Optional.of(idCda),
                    idRelatorio);
        }
        var falhas = cda.verificar(fundo.cnpj()).stream()
                .filter(v -> v.gravidade() == Verificacao.Gravidade.BLOQUEANTE && !v.aprovada())
                .map(v -> v.regra() + ": " + v.detalhe())
                .toList();
        if (!falhas.isEmpty())
            return new Registro(
                    fundo,
                    Rastreabilidade.ausente(
                            mes, Optional.empty(), "CDA reprovada na verificação: " + String.join("; ", falhas)),
                    Optional.of(idCda),
                    idRelatorio);
        if (!cda.permiteConciliacaoPublica())
            return new Registro(
                    fundo,
                    Rastreabilidade.ausente(mes, Optional.empty(), "CDA com posição sob confidencialidade"),
                    Optional.of(idCda),
                    idRelatorio);
        if (idRelatorio.isEmpty())
            return new Registro(
                    fundo,
                    Rastreabilidade.ausente(
                            mes,
                            Optional.of(cda.patrimonioLiquido()),
                            "sem Relatório Gerencial ativo de " + mes + " no Fundos.NET"),
                    Optional.of(idCda),
                    idRelatorio);
        var documentoRelatorio = arquivos.carregar(idRelatorio.get());
        try {
            var relatorio = extrator.extrair(
                    documentoRelatorio.conteudo(), "Fundos.NET id " + idRelatorio.get(), fundo.perfil());
            var conciliacao = new MotorConciliacao().conciliar(cda, relatorio);
            return new Registro(
                    fundo, Rastreabilidade.medir(cda, relatorio, conciliacao), Optional.of(idCda), idRelatorio);
        } catch (DocumentoRecusado e) {
            return new Registro(
                    fundo,
                    Rastreabilidade.recusada(mes, cda.patrimonioLiquido(), e.getMessage()),
                    Optional.of(idCda),
                    idRelatorio);
        }
    }

    /** O documento ativo de cada competência: status AC, maior versão, entrega mais recente. */
    private SortedMap<YearMonth, Long> ativos(String cnpj, TipoColetado tipo) {
        var ativos = new TreeMap<YearMonth, Long>();
        banco.query(
                """
                select id, competencia from documento_fundosnet
                where cnpj_fundo=? and tipo=? and status='AC' and competencia is not null
                order by competencia, versao desc, data_entrega desc, id desc
                """,
                rs -> {
                    ativos.putIfAbsent(YearMonth.from(rs.getObject("competencia", LocalDate.class)), rs.getLong("id"));
                },
                cnpj,
                tipo.rotulo());
        return ativos;
    }

    private void gravar(Registro r) {
        var m = r.medida();
        banco.update(
                """
                insert into rastreabilidade_trimestral(cnpj_fundo,competencia,situacao,pl_cda,valor_conciliado,
                    valor_credito,valor_cotas,pares,linhas_relatorio,motivo,perfil,documento_cda_id,
                    documento_relatorio_id,calculado_em,apto_publicacao)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,true)
                on conflict (cnpj_fundo, competencia) do update set situacao=excluded.situacao,
                    pl_cda=excluded.pl_cda, valor_conciliado=excluded.valor_conciliado,
                    valor_credito=excluded.valor_credito, valor_cotas=excluded.valor_cotas, pares=excluded.pares,
                    linhas_relatorio=excluded.linhas_relatorio, motivo=excluded.motivo, perfil=excluded.perfil,
                    documento_cda_id=excluded.documento_cda_id,
                    documento_relatorio_id=excluded.documento_relatorio_id, calculado_em=excluded.calculado_em,
                    apto_publicacao=excluded.apto_publicacao
                """,
                r.fundo().cnpj(),
                m.competencia().atDay(1),
                m.situacao().name(),
                m.plCda().orElse(null),
                m.valorConciliado(),
                m.valorCredito(),
                m.valorCotas(),
                m.pares(),
                m.linhasRelatorio(),
                m.motivo() == null || m.motivo().isBlank() ? null : m.motivo(),
                r.fundo().perfil().nome(),
                r.documentoCda().orElse(null),
                r.documentoRelatorio().orElse(null),
                Instant.now().atOffset(ZoneOffset.UTC));
    }

    /** Tudo o que está guardado, para os fundos do comparador. */
    @Transactional(readOnly = true)
    public Resultado comparacao() {
        var porCnpj = new HashMap<String, FundoComparado>();
        FundoComparado.TODOS.forEach(f -> porCnpj.put(f.cnpj(), f));
        var medidas = new HashMap<String, List<Rastreabilidade>>();
        var registros = new HashMap<String, Map<YearMonth, Registro>>();
        banco.query(
                "select * from rastreabilidade_trimestral where apto_publicacao order by cnpj_fundo, competencia",
                rs -> {
                    var fundo = porCnpj.get(rs.getString("cnpj_fundo"));
                    if (fundo == null) return; // fundo que saiu do comparador: o registro fica, mas não é mostrado
                    var medida = new Rastreabilidade(
                            YearMonth.from(rs.getObject("competencia", LocalDate.class)),
                            Rastreabilidade.Situacao.valueOf(rs.getString("situacao")),
                            Optional.ofNullable(rs.getBigDecimal("pl_cda")),
                            rs.getBigDecimal("valor_conciliado"),
                            rs.getBigDecimal("valor_credito"),
                            rs.getBigDecimal("valor_cotas"),
                            rs.getInt("pares"),
                            rs.getInt("linhas_relatorio"),
                            Objects.requireNonNullElse(rs.getString("motivo"), ""));
                    medidas.computeIfAbsent(fundo.ticker(), k -> new ArrayList<>())
                            .add(medida);
                    registros
                            .computeIfAbsent(fundo.ticker(), k -> new HashMap<>())
                            .put(
                                    medida.competencia(),
                                    new Registro(
                                            fundo,
                                            medida,
                                            id(rs.getObject("documento_cda_id")),
                                            id(rs.getObject("documento_relatorio_id"))));
                });
        return new Resultado(Comparacao.de(FundoComparado.TODOS, medidas), registros);
    }

    private static Optional<Long> id(Object valor) {
        return Optional.ofNullable(valor).map(v -> ((Number) v).longValue());
    }
}
