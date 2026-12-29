package br.dev.deolho.fundo;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Indicadores operacionais de leitura. Não consultam a rede nem aprovam fontes ou associações. */
@Service
class OperacaoLeitura {
    private final JdbcTemplate banco;
    private final CatalogoFiiPapel catalogo;
    private final Clock relogio;
    private final int atrasoMensal;
    private final int atrasoTrimestral;

    @Autowired
    OperacaoLeitura(
            JdbcTemplate banco,
            CatalogoFiiPapel catalogo,
            @Value("${fundo.operacao.atraso-mensal-meses:2}") int atrasoMensal,
            @Value("${fundo.operacao.atraso-trimestral-meses:2}") int atrasoTrimestral) {
        this(banco, catalogo, Clock.system(ZoneId.of("America/Sao_Paulo")), atrasoMensal, atrasoTrimestral);
    }

    OperacaoLeitura(
            JdbcTemplate banco, CatalogoFiiPapel catalogo, Clock relogio, int atrasoMensal, int atrasoTrimestral) {
        if (atrasoMensal < 1 || atrasoMensal > 12 || atrasoTrimestral < 1 || atrasoTrimestral > 12)
            throw new IllegalArgumentException("Margens operacionais devem estar entre 1 e 12 meses");
        this.banco = banco;
        this.catalogo = catalogo;
        this.relogio = relogio;
        this.atrasoMensal = atrasoMensal;
        this.atrasoTrimestral = atrasoTrimestral;
    }

    /**
     * Probe barato e sem leitura de linhas: verifica acesso às tabelas/colunas das superfícies FII,
     * resultado, radar, eventos e conciliação. Não exige uma carga para manter a API disponível.
     * Não é um substituto do smoke de consultas com dados reais.
     */
    @Transactional(readOnly = true, timeout = 3)
    public void verificarProntidao() {
        banco.queryForList(
                """
            select competencia::text from informe_mensal_fii where false
            union all select data_referencia::text from informe_trimestral_fii where false
            union all select codigo_titulo from ativo_trimestral_fii where false
            union all select detalhe::text from manifesto_coleta_fii where false
            union all select data_referencia::text from resultado_trimestral_fii where false
            union all select sha_recorte::text from radar_cri_lote where false
            union all select sha_recorte::text from radar_cra_lote where false
            union all select competencia::text from radar_cri_emissao where false
            union all select competencia::text from radar_cri_classe where false
            union all select competencia::text from radar_cra_emissao where false
            union all select competencia::text from radar_cra_classe where false
            union all select estado from radar_fonte_observacao where false
            union all select acao from radar_fonte_revisao where false
            union all select sha256::text from radar_fonte_zip_revisado where false
            union all select 1::text from radar_evento_credito where false
            union all select 1::text from radar_evento_credito_versao where false
            union all select 1::text from radar_evento_fonte where false
            union all select formato from alerta_documento where false
            union all select 1::text from alerta_verificacao where false
            union all select 1::text from conciliacao_fii_papel_versao where false
            union all select 1::text from conciliacao_fii_papel_revisao_resumo where false
            union all select 1::text from conciliacao_mxrf_snapshot where false
            union all select 1::text from conciliacao_mxrf_revisao where false
            union all select 1::text from conciliacao_pcip_snapshot where false
            union all select 1::text from conciliacao_pcip_revisao where false
            """,
                String.class);
    }

    enum Fonte {
        CVM_INFORME_FII_MENSAL,
        CVM_INFORME_FII_TRIMESTRAL,
        CVM_RESULTADO_FII_TRIMESTRAL,
        CVM_INFORME_CRI_MENSAL,
        CVM_INFORME_CRA_MENSAL
    }

    enum Estado {
        SEM_DADOS,
        SEM_POSICOES,
        DATA_FUTURA,
        FONTE_CONTESTADA,
        DEFASADO,
        NA_META
    }

    record Indicador(
            Fonte fonte,
            Estado estado,
            LocalDate dataReferencia,
            OffsetDateTime coletadoEm,
            String competenciaAlvo,
            boolean fonteContestada,
            Boolean defasado) {}

    record Fundo(String ticker, Indicador mensal, Indicador trimestral, Indicador resultadoTrimestral) {}

    record Qualidade(
            LocalDate avaliadoEm,
            int atrasoMensalMeses,
            int atrasoTrimestralMeses,
            String situacao,
            boolean coberturaIntegralNaoVerificada,
            List<Fundo> fundos,
            Indicador cri,
            Indicador cra,
            String coberturaEventos,
            String coberturaDividendosGerenciais,
            EvidenciasOperacionaisLocais.Inventario evidenciasLocais) {}

    /** Um snapshot coerente, restrito a metadados; nunca devolve valores da carteira, URLs, hashes ou erros. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, timeout = 5)
    public Qualidade qualidade() {
        var hoje = LocalDate.now(relogio);
        var mes = YearMonth.from(hoje);
        var mensalAlvo = mes.minusMonths(atrasoMensal);
        var limiteTrimestre = mes.minusMonths(atrasoTrimestral);
        var trimestreAlvo = fechamentoAnteriorOuIgual(limiteTrimestre);

        var fundos = catalogo.listar().stream()
                .map(f -> fundo(f, hoje, mensalAlvo, trimestreAlvo))
                .toList();
        var leituraCri = radar(InformeCriCvm.Tipo.CRI, Fonte.CVM_INFORME_CRI_MENSAL, hoje, mensalAlvo);
        var cri = leituraCri.indicador();
        var leituraCra = radar(InformeCriCvm.Tipo.CRA, Fonte.CVM_INFORME_CRA_MENSAL, hoje, mensalAlvo);
        var cra = leituraCra.indicador();
        var indicadores = new java.util.ArrayList<Indicador>();
        fundos.forEach(f -> indicadores.addAll(List.of(f.mensal(), f.trimestral(), f.resultadoTrimestral())));
        indicadores.addAll(List.of(cri, cra));
        String situacao = indicadores.stream().allMatch(i -> i.estado() == Estado.SEM_DADOS)
                ? "SEM_DADOS"
                : indicadores.stream().allMatch(i -> i.estado() == Estado.NA_META) ? "RECORTES_NA_META" : "ATENCAO";
        var evidencias = new EvidenciasOperacionaisLocais.Inventario(
                true,
                true,
                EvidenciasOperacionaisLocais.radar(
                        banco, InformeCriCvm.Tipo.CRI, cri.dataReferencia(), leituraCri.vigencia()),
                EvidenciasOperacionaisLocais.radar(
                        banco, InformeCriCvm.Tipo.CRA, cra.dataReferencia(), leituraCra.vigencia()),
                EvidenciasOperacionaisLocais.eventos(banco),
                EvidenciasOperacionaisLocais.pdfsAlertas(banco));
        return new Qualidade(
                hoje,
                atrasoMensal,
                atrasoTrimestral,
                situacao,
                true,
                fundos,
                cri,
                cra,
                "NAO_MEDIDA",
                "NAO_MEDIDA",
                evidencias);
    }

    static YearMonth fechamentoAnteriorOuIgual(YearMonth limite) {
        // Ex.: fevereiro -> dezembro anterior; setembro -> setembro. Não inventar data de referência civil.
        return limite.minusMonths(limite.getMonthValue() % 3);
    }

    private Fundo fundo(CatalogoFiiPapel.Resumo f, LocalDate hoje, YearMonth alvoMensal, YearMonth alvoTrimestral) {
        var m = f.mensal();
        var t = f.trimestral();
        var mensal = indicador(
                Fonte.CVM_INFORME_FII_MENSAL,
                m == null ? null : m.competencia(),
                m == null ? null : m.coletadoEm(),
                f.lacunas().contains(CatalogoFiiPapel.Lacuna.FONTE_MENSAL_CONTESTADA),
                false,
                hoje,
                alvoMensal);
        boolean contestada = f.lacunas().contains(CatalogoFiiPapel.Lacuna.FONTE_TRIMESTRAL_CONTESTADA);
        var trimestral = indicador(
                Fonte.CVM_INFORME_FII_TRIMESTRAL,
                t == null ? null : t.dataReferencia(),
                t == null ? null : t.coletadoEm(),
                contestada,
                t != null && t.posicoes() == 0,
                hoje,
                alvoTrimestral);
        OffsetDateTime coletaResultado = null;
        boolean resultadoContestada = contestada;
        if (t != null) {
            // Somente a versão da composição selecionada; não recorrer a resultado de outra competência.
            coletaResultado = banco
                    .query(
                            """
                    select coletado_em from resultado_trimestral_fii
                    where cnpj_classe=? and data_referencia=? and versao=?
                    """,
                            (r, i) -> r.getObject(1, OffsetDateTime.class),
                            f.cnpjClasse(),
                            t.dataReferencia(),
                            t.versao())
                    .stream()
                    .findFirst()
                    .orElse(null);
            resultadoContestada |= VigenciaInformeFii.evidenciaResultadoDivergente(
                    banco, f.cnpjClasse(), t.dataReferencia(), t.versao());
        }
        var resultado = indicador(
                Fonte.CVM_RESULTADO_FII_TRIMESTRAL,
                coletaResultado == null ? null : t.dataReferencia(),
                coletaResultado,
                resultadoContestada,
                false,
                hoje,
                alvoTrimestral);
        return new Fundo(f.ticker(), mensal, trimestral, resultado);
    }

    private record Lote(LocalDate data, OffsetDateTime coleta) {}

    private record LeituraRadar(Indicador indicador, VigenciaSecuritizacao.Situacao vigencia) {}

    private LeituraRadar radar(InformeCriCvm.Tipo tipo, Fonte fonte, LocalDate hoje, YearMonth alvo) {
        var lote = banco
                .query(
                        "select competencia,coletado_em from " + tipo.tabela("lote")
                                + " order by competencia desc limit 1",
                        (r, i) -> new Lote(r.getObject(1, LocalDate.class), r.getObject(2, OffsetDateTime.class)))
                .stream()
                .findFirst()
                .orElse(null);
        var vigencia = lote == null
                ? VigenciaSecuritizacao.Situacao.SEM_LOTE
                : VigenciaSecuritizacao.situacao(banco, tipo, lote.data());
        return new LeituraRadar(
                indicador(
                        fonte,
                        lote == null ? null : lote.data(),
                        lote == null ? null : lote.coleta(),
                        vigencia.bloqueada(),
                        false,
                        hoje,
                        alvo),
                vigencia);
    }

    static Indicador indicador(
            Fonte fonte,
            LocalDate data,
            OffsetDateTime coleta,
            boolean contestada,
            boolean semPosicoes,
            LocalDate hoje,
            YearMonth alvo) {
        Boolean defasado = data == null ? null : YearMonth.from(data).isBefore(alvo);
        Estado estado = contestada
                ? Estado.FONTE_CONTESTADA
                : data == null
                        ? Estado.SEM_DADOS
                        : data.isAfter(hoje)
                                ? Estado.DATA_FUTURA
                                : semPosicoes
                                        ? Estado.SEM_POSICOES
                                        : Boolean.TRUE.equals(defasado) ? Estado.DEFASADO : Estado.NA_META;
        return new Indicador(fonte, estado, data, coleta, alvo.toString(), contestada, defasado);
    }
}
