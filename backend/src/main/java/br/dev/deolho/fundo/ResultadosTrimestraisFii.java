package br.dev.deolho.fundo;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class ResultadosTrimestraisFii {
    private final JdbcTemplate banco;
    private final InformesFiiPapel informes;

    ResultadosTrimestraisFii(JdbcTemplate banco, InformesFiiPapel informes) {
        this.banco = banco;
        this.informes = informes;
    }

    record Fonte(String url, String arquivo, String sha256, int registro, OffsetDateTime coletadoEm) {}

    record Trimestre(
            LocalDate dataReferencia, Integer versao, String situacao, ResultadoFiiCvm.Valores valores, Fonte fonte) {}

    record Serie(String ticker, String unidade, List<Trimestre> trimestres) {}

    @Transactional
    public int gravar(String ticker, InformeFiiCvm.LoteTrimestral informe, ResultadoFiiCvm.Lote lote) {
        var cnpj = InformesFiiPapel.CLASSES.get(ticker);
        if (cnpj == null
                || !cnpj.equals(informe.cnpjClasse())
                || !informe.sha256().equals(lote.sha256())
                || !informe.fonte().equals(lote.url()))
            throw new IllegalArgumentException("Identidades de fonte divergentes");
        var chaves = informe.trimestres().stream()
                .map(t -> new ResultadoFiiCvm.Chave(cnpj, t.dataReferencia(), t.versao()))
                .collect(Collectors.toSet());
        var resultados = lote.classes().getOrDefault(cnpj, List.of());
        if (resultados.stream().anyMatch(r -> !chaves.contains(r.chave())))
            throw new IllegalArgumentException("Resultado sem informe geral com mesma competência e versão");
        informes.gravarTrimestral(ticker, informe);
        int novos = 0;
        for (var linha : resultados) novos += gravarLinha(linha, lote);
        return novos;
    }

    /** Chamado pelo runner após rollback. Compara apenas linhas realmente lidas sob a trava da classe. */
    @Transactional
    public void registrarFalha(
            ManifestoColetaFii.Resultado manifesto, ResultadoFiiCvm.Lote lote, String estado, String erro) {
        var coleta = manifesto.coleta();
        var cnpj = InformesFiiPapel.CLASSES.get(coleta.ticker());
        if (cnpj == null
                || (lote != null
                        && (!lote.sha256().equals(coleta.trimestral().sha256())
                                || !lote.url()
                                        .toString()
                                        .equals(coleta.trimestral().url()))))
            throw new IllegalArgumentException("Fonte de resultados divergente");
        var conflitos = new ArrayList<ManifestoColetaFii.ConflitoResultado>();
        if (lote != null
                && !banco.queryForList("select ticker from fundo where cnpj=? for update", String.class, cnpj)
                        .isEmpty()) {
            for (var linha : lote.classes().getOrDefault(cnpj, List.of())) {
                var chave = linha.chave();
                var atuais = banco.query(
                        "select * from resultado_trimestral_fii where cnpj_classe=? "
                                + "and data_referencia=? and versao=?",
                        (r, n) -> new ResultadoGuardado(valores(r), r.getString("arquivo_sha256")),
                        cnpj,
                        chave.dataReferencia(),
                        chave.versao());
                if (!atuais.isEmpty()
                        && !linha.valores().equals(atuais.getFirst().valores())) {
                    conflitos.add(new ManifestoColetaFii.ConflitoResultado(
                            chave.dataReferencia().toString(),
                            chave.versao(),
                            atuais.getFirst().sha(),
                            "RESULTADO_FINANCEIRO_DIVERGENTE"));
                }
            }
        }
        // Mesmo manifesto de cobertura e de conflitos da carteira. Conflito apenas de resultado não invalida radar.
        informes.registrarColeta(manifesto.comConflitosResultados(conflitos), estado, erro, null);
    }

    private record ResultadoGuardado(ResultadoFiiCvm.Valores valores, String sha) {}

    private int gravarLinha(ResultadoFiiCvm.Linha linha, ResultadoFiiCvm.Lote lote) {
        var chave = linha.chave();
        var valor = linha.valores();
        int novos = banco.update(
                """
                insert into resultado_trimestral_fii(cnpj_classe,data_referencia,versao,resultado_contabil_reais,
                    resultado_financeiro_reais,financeiro_acumulado_reais,parcela_rendimento_retido_reais,
                    rendimentos_declarados_reais,rendimentos_pagos_antecipadamente_reais,rendimento_liquido_a_pagar_reais,
                    fonte_url,arquivo_csv,arquivo_sha256,registro_csv,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) on conflict do nothing
                """,
                chave.cnpj(),
                chave.dataReferencia(),
                chave.versao(),
                valor.resultadoContabilTrimestralReais(),
                valor.resultadoFinanceiroTrimestralReais(),
                valor.resultadoFinanceiroAcumuladoReais(),
                valor.parcelaRendimentoRetidoReais(),
                valor.rendimentosDeclaradosReais(),
                valor.rendimentosPagosAntecipadamenteReais(),
                valor.rendimentoLiquidoAPagarReais(),
                lote.url().toString(),
                lote.nomeCsv(),
                lote.sha256(),
                linha.registro(),
                lote.coleta().atOffset(ZoneOffset.UTC));
        if (novos == 0) {
            var atual = banco.queryForObject(
                    """
                    select * from resultado_trimestral_fii where cnpj_classe=? and data_referencia=? and versao=?
                    """,
                    (rs, n) -> valores(rs),
                    chave.cnpj(),
                    chave.dataReferencia(),
                    chave.versao());
            if (!valor.equals(atual))
                throw new IllegalStateException("Resultado financeiro divergente na mesma versão");
        }
        return novos;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Serie consultar(String ticker, YearMonth de, YearMonth ate) {
        long meses = ChronoUnit.MONTHS.between(de, ate);
        if (de.getMonthValue() % 3 != 0 || ate.getMonthValue() % 3 != 0 || meses < 0 || meses >= 36)
            throw new IllegalArgumentException("Use um intervalo de até 12 trimestres fechados");
        var cnpj = InformesFiiPapel.CLASSES.get(ticker);
        var linhas = banco.query(
                """
                with vigentes as (
                    select distinct on (data_referencia) data_referencia,versao
                    from informe_trimestral_fii where cnpj_classe=? and data_referencia between ? and ?
                    order by data_referencia,versao desc
                )
                select v.data_referencia,v.versao,d.*
                from vigentes v left join resultado_trimestral_fii d
                    on d.cnpj_classe=? and d.data_referencia=v.data_referencia and d.versao=v.versao
                order by v.data_referencia
                """,
                (rs, n) -> new Trimestre(
                        rs.getObject(1, LocalDate.class),
                        rs.getInt(2),
                        rs.getString("fonte_url") == null ? "SEM_RESULTADO_NA_VERSAO_VIGENTE" : "DECLARADO",
                        rs.getString("fonte_url") == null ? null : valores(rs),
                        rs.getString("fonte_url") == null
                                ? null
                                : new Fonte(
                                        rs.getString("fonte_url"),
                                        rs.getString("arquivo_csv"),
                                        rs.getString("arquivo_sha256"),
                                        rs.getInt("registro_csv"),
                                        rs.getObject("coletado_em", OffsetDateTime.class))),
                cnpj,
                de.atDay(1),
                ate.atEndOfMonth(),
                cnpj);
        // A CVM publicou referências em dias úteis anteriores ao último dia civil.
        // A chave de retificação continua sendo a data literal (e a versão); o
        // calendário só organiza a resposta. Datas distintas não são retificações
        // uma da outra, mesmo quando pertencem ao mesmo mês.
        var periodos = linhas.stream().collect(Collectors.groupingBy(l -> YearMonth.from(l.dataReferencia())));
        var resultado = java.util.stream.LongStream.rangeClosed(0, meses / 3)
                .mapToObj(i -> de.plusMonths(i * 3))
                .map(mes -> {
                    var candidatos = periodos.getOrDefault(mes, List.of());
                    if (candidatos.size() == 1) {
                        var t = candidatos.getFirst();
                        // Contradição da fonte do informe já observada: não publicar resultados antigos como vigentes.
                        // Outra competência não revoga esta, e a nova versão sem resultado continua uma lacuna.
                        if (VigenciaInformeFii.evidenciaDivergente(banco, cnpj, t.dataReferencia(), t.versao(), false)
                                || VigenciaInformeFii.evidenciaResultadoDivergente(
                                        banco, cnpj, t.dataReferencia(), t.versao()))
                            return new Trimestre(
                                    t.dataReferencia(), t.versao(), "FONTE_TRIMESTRAL_CONTESTADA", null, null);
                        return t;
                    }
                    var situacao = candidatos.isEmpty() ? "SEM_INFORME" : "DATAS_DIVERGENTES_NO_MES";
                    // Data civil é só o marcador do mês da lacuna, não uma data oficial.
                    return new Trimestre(mes.atEndOfMonth(), null, situacao, null, null);
                })
                .toList();
        return new Serie(ticker, "BRL", resultado);
    }

    private static ResultadoFiiCvm.Valores valores(ResultSet r) throws SQLException {
        return new ResultadoFiiCvm.Valores(
                r.getBigDecimal("resultado_contabil_reais"),
                r.getBigDecimal("resultado_financeiro_reais"),
                r.getBigDecimal("financeiro_acumulado_reais"),
                r.getBigDecimal("parcela_rendimento_retido_reais"),
                r.getBigDecimal("rendimentos_declarados_reais"),
                r.getBigDecimal("rendimentos_pagos_antecipadamente_reais"),
                r.getBigDecimal("rendimento_liquido_a_pagar_reais"));
    }
}
