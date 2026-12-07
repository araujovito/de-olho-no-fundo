package br.dev.deolho.fundo;

import br.dev.deolho.fundo.ConciliacaoServida.*;
import br.dev.deolho.fundo.DocumentosDeOrigem.Fonte;
import br.dev.deolho.fundo.carteira.devedor.ConciliacaoPlana.LinhaPlana;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoPorDevedor;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoPorDevedor.Concentracao;
import br.dev.deolho.fundo.carteira.devedor.LinhaDoTempo;
import br.dev.deolho.fundo.fundosnet.TipoColetado;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exposição por devedor, linha do tempo de cada devedor e situação dos Relatórios Gerenciais, a partir do que foi
 * extraído ({@link RelatoriosGerenciaisImportados}) e conciliado ({@link ConciliacoesGravadas}).
 *
 * <p>Mês com CDA: as linhas são as da conciliação vigente daquele mês, e cada uma diz a que posição da CDA foi ligada.
 * Mês sem CDA: as linhas são as do relatório do mês, e a ligação ao ativo é a da conciliação vigente do último
 * trimestre com CDA, com a competência dela explícita e um aviso. Nenhum número do relatório é trocado por um da CDA.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class DevedoresServidos {
    static final String AVISO_SEM_CDA = "Neste mês não há CDA. R$, %%PL, setor, região, garantia e instrumento são do "
            + "Relatório Gerencial de %s; a ligação ao ativo (posição da CDA, securitizadora, etapa e confiança) vem da "
            + "conciliação de %s, o último trimestre com CDA, e não acompanha o que mudou depois dele.";
    static final String AVISO_MESMO_MES = "Mês com CDA: cada linha do relatório traz o par da conciliação do mesmo mês "
            + "(etapa e confiança); a ligação é pela combinação de taxa, valor e %PL, não por um identificador comum.";
    static final String AVISO_SEM_CONCILIACAO =
            "Não há conciliação com CDA até este mês: o relatório é mostrado sem ligação ao ativo.";
    static final String AVISO_PERCENTUAL = "R$ e %PL como impressos no Relatório Gerencial (R$ milhões, uma casa). "
            + "percentualDoTotal é a conta R$ ÷ TOTAL da tabela, para conferência.";
    static final String PENDENCIA_PROVISAO = "O texto de provisão do Relatório Gerencial ainda não é extraído: o "
            + "extrator lê só a tabela de devedores. Até lá, a linha do tempo não diz quando o devedor passou a ter "
            + "provisão; ver o documento de cada mês.";

    private final JdbcTemplate banco;
    private final DocumentosDeOrigem documentos;
    private final ConciliacaoServida conciliacoes;
    private final RelatoriosGerenciaisImportados relatorios;

    DevedoresServidos(
            JdbcTemplate banco,
            DocumentosDeOrigem documentos,
            ConciliacaoServida conciliacoes,
            RelatoriosGerenciaisImportados relatorios) {
        this.banco = banco;
        this.documentos = documentos;
        this.conciliacoes = conciliacoes;
        this.relatorios = relatorios;
    }

    // ------------------------------------------------------------------ respostas

    /**
     * De onde vem a ligação ao ativo.
     *
     * @param competenciaCda competência da CDA da conciliação usada
     * @param mesmoMes       verdadeiro quando a CDA é do próprio mês
     */
    record Ligacao(YearMonth competenciaCda, boolean mesmoMes, int versaoConciliacao, Fonte cda, String aviso) {}

    /** Uma posição da CDA a que o devedor foi ligado, com a etapa e a confiança do par. */
    record AtivoLigado(
            YearMonth competenciaCda,
            int par,
            int etapa,
            String etapaDescricao,
            String confianca,
            String concordanciaHistorico,
            String motivoHistorico,
            List<String> instrumentos,
            EmissorNaCda securitizadora,
            PosicaoServida posicao) {}

    record Devedor(
            String chave,
            String nome,
            BigDecimal valorMilhoes,
            BigDecimal percentualPl,
            BigDecimal percentualDoTotal,
            List<String> setores,
            List<String> regioes,
            List<String> garantias,
            List<String> instrumentos,
            List<LinhaServida> linhas,
            List<AtivoLigado> ativosNaCda) {}

    record Exposicao(
            String cnpjFundo,
            YearMonth competencia,
            Fonte relatorio,
            BigDecimal totalRelatorioMilhoes,
            String aviso,
            Ligacao ligacao,
            Concentracao top5,
            Concentracao top10,
            List<Devedor> devedores,
            List<LinhaServida> linhasSemDevedor) {}

    record Verificacao(String regra, String gravidade, boolean aprovada, String detalhe) {}

    /**
     * Um mês com Relatório Gerencial guardado.
     *
     * @param situacao ACEITO, RECUSADO (com as verificações que barraram) ou NAO_PROCESSADO
     * @param outrasVersoes ids das outras versões do mesmo mês (substituídas, inativas)
     */
    record RelatorioDoMes(
            YearMonth competencia,
            Fonte documento,
            String situacao,
            Integer linhas,
            BigDecimal totalMilhoes,
            boolean temCda,
            List<Verificacao> verificacoes,
            List<Long> outrasVersoes) {}

    record DevedorResumo(String chave, String nome, YearMonth primeiraAparicao, YearMonth ultimaAparicao, int meses) {}

    record PontoServido(
            YearMonth competencia,
            String situacao,
            BigDecimal valorMilhoes,
            BigDecimal percentualPl,
            List<LinhaServida> linhas,
            Fonte relatorio,
            String motivo) {}

    record Periodo(
            YearMonth entrada,
            boolean entradaObservada,
            YearMonth ausenteAntesEm,
            YearMonth ultimaPresenca,
            YearMonth saida) {}

    record LinhaDoTempoServida(
            String cnpjFundo,
            String chave,
            String nome,
            List<String> nomesNoRelatorio,
            List<PontoServido> pontos,
            List<Periodo> periodos,
            String provisao,
            List<String> pendencias) {}

    // ------------------------------------------------------------------ consultas

    public Optional<Exposicao> exposicao(String cnpj, YearMonth mes) {
        var doMes = conciliacoes.carregar(cnpj, mes, null);
        List<LinhaPlana> linhas;
        long documentoRelatorio;
        BigDecimal total;
        Optional<ConciliacaoServida.Carregada> ligada;
        if (doMes.isPresent()) {
            var p = doMes.get().plana();
            linhas = p.linhas();
            documentoRelatorio = p.documentoRelatorio();
            total = p.totalRelatorioMilhoes();
            ligada = doMes;
        } else {
            var id = relatorios.vigentes(cnpj, TipoColetado.RELATORIO_GERENCIAL).get(mes);
            if (id == null) return Optional.empty();
            var lido = relatorios.lido(id);
            if (lido.isEmpty()) return Optional.empty();
            linhas = lido.get().linhas().stream().map(DevedoresServidos::plana).toList();
            documentoRelatorio = id;
            total = lido.get().totalMilhoes();
            // Uma CDA presente mas não liberada não deve virar um vínculo de outro trimestre.
            ligada = relatorios.vigentes(cnpj, TipoColetado.CDA).containsKey(mes)
                    ? Optional.empty()
                    : conciliacoes.ultimaAte(cnpj, mes);
        }
        var fontes = documentos.fontes(
                ligada.isPresent()
                        ? List.of(documentoRelatorio, ligada.get().plana().documentoCda())
                        : List.of(documentoRelatorio));
        Ligacao ligacao = ligada.map(c -> new Ligacao(
                        c.plana().competencia(),
                        doMes.isPresent(),
                        c.versao().versao(),
                        fontes.get(c.plana().documentoCda()),
                        doMes.isPresent()
                                ? AVISO_MESMO_MES
                                : AVISO_SEM_CDA.formatted(mes, c.plana().competencia())))
                .orElse(new Ligacao(null, false, 0, null, AVISO_SEM_CONCILIACAO));
        var grupos = ExposicaoPorDevedor.agrupar(
                linhas, l -> Optional.ofNullable(l.devedor()), LinhaPlana::valorMilhoes, LinhaPlana::percentualPl);
        var devedores = grupos.stream()
                .map(g -> new Devedor(
                        g.chave(),
                        g.nome(),
                        g.valorMilhoes(),
                        g.percentualPl(),
                        total.signum() == 0
                                ? null
                                : g.valorMilhoes().movePointRight(2).divide(total, 2, RoundingMode.HALF_UP),
                        distintos(g.linhas(), LinhaPlana::setor),
                        distintos(g.linhas(), LinhaPlana::regiao),
                        distintos(g.linhas(), LinhaPlana::garantia),
                        distintos(g.linhas(), l -> l.tipo() == null ? l.tipoInformado() : l.tipo()),
                        g.linhas().stream()
                                .map(l -> ConciliacaoServida.linha(documentoRelatorio, l))
                                .toList(),
                        ligada.map(c -> ativos(c, g.chave())).orElse(List.of())))
                .toList();
        var semDevedor = linhas.stream()
                .filter(l -> l.devedor() == null)
                .map(l -> ConciliacaoServida.linha(documentoRelatorio, l))
                .toList();
        return Optional.of(new Exposicao(
                cnpj,
                mes,
                fontes.get(documentoRelatorio),
                total,
                AVISO_PERCENTUAL + " " + ConciliacaoServida.AVISO_EMISSOR,
                ligacao,
                ExposicaoPorDevedor.concentracao(grupos, 5, total),
                ExposicaoPorDevedor.concentracao(grupos, 10, total),
                devedores,
                semDevedor));
    }

    /** Os pares da conciliação {@code c} cujas linhas são do devedor de chave {@code chave}. */
    private List<AtivoLigado> ativos(ConciliacaoServida.Carregada c, String chave) {
        var p = c.plana();
        var ativos = new ArrayList<AtivoLigado>();
        for (var par : p.pares()) {
            var linhas = p.linhasDoPar(par.ordem());
            if (linhas.stream()
                    .noneMatch(l -> l.devedor() != null
                            && ExposicaoPorDevedor.chave(l.devedor()).equals(chave))) continue;
            var posicao = p.posicao(par.posicao()).orElseThrow();
            ativos.add(new AtivoLigado(
                    p.competencia(),
                    par.ordem(),
                    par.etapa(),
                    par.etapaDescricao(),
                    par.confianca(),
                    par.concordanciaHistorico(),
                    par.motivoHistorico(),
                    distintos(linhas, l -> l.tipo() == null ? l.tipoInformado() : l.tipo()),
                    ConciliacaoServida.securitizadora(linhas, posicao),
                    ConciliacaoServida.posicao(p.documentoCda(), posicao)));
        }
        return ativos;
    }

    /** Relatórios Gerenciais guardados, um por competência (o vigente), do mais recente ao mais antigo. */
    public List<RelatorioDoMes> relatorios(String cnpj) {
        var vigentes = relatorios.vigentes(cnpj, TipoColetado.RELATORIO_GERENCIAL);
        var cdas = relatorios.vigentes(cnpj, TipoColetado.CDA);
        var fontes = documentos.fontes(vigentes.values());
        var lista = new ArrayList<RelatorioDoMes>();
        for (var e : vigentes.entrySet()) {
            long id = e.getValue();
            var verificacoes = banco.query(
                    "select regra,gravidade,aprovada,detalhe from verificacao_documento where documento_id=? "
                            + "order by gravidade, regra",
                    (rs, i) -> new Verificacao(rs.getString(1), rs.getString(2), rs.getBoolean(3), rs.getString(4)),
                    id);
            var cabecalho = banco.query(
                    "select total_milhoes, (select count(*) from linha_relatorio l where l.documento_id=r.documento_id) "
                            + "from relatorio_gerencial r where documento_id=?",
                    (rs, i) -> Map.entry(rs.getBigDecimal(1), rs.getInt(2)),
                    id);
            var situacao = !cabecalho.isEmpty() ? "ACEITO" : verificacoes.isEmpty() ? "NAO_PROCESSADO" : "RECUSADO";
            var outras = banco.queryForList(
                    "select id from documento_fundosnet where cnpj_fundo=? and tipo=? and competencia=? and id<>? "
                            + "order by id",
                    Long.class,
                    cnpj,
                    TipoColetado.RELATORIO_GERENCIAL.rotulo(),
                    e.getKey().atDay(1),
                    id);
            lista.add(new RelatorioDoMes(
                    e.getKey(),
                    fontes.get(id),
                    situacao,
                    cabecalho.isEmpty() ? null : cabecalho.getFirst().getValue(),
                    cabecalho.isEmpty() ? null : cabecalho.getFirst().getKey(),
                    cdas.containsKey(e.getKey()),
                    verificacoes,
                    outras));
        }
        Collections.reverse(lista);
        return lista;
    }

    /** Todo devedor que aparece em algum relatório aceito, do maior intervalo de presença ao menor. */
    public List<DevedorResumo> devedores(String cnpj) {
        var porChave = new TreeMap<String, List<Map.Entry<YearMonth, String>>>();
        mesesLidos(cnpj).forEach((mes, linhas) -> linhas.stream()
                .filter(l -> l.devedor() != null)
                .forEach(l -> porChave.computeIfAbsent(ExposicaoPorDevedor.chave(l.devedor()), k -> new ArrayList<>())
                        .add(Map.entry(mes, l.devedor()))));
        var lista = new ArrayList<DevedorResumo>();
        porChave.forEach((chave, aparicoes) -> {
            var meses = aparicoes.stream().map(Map.Entry::getKey).collect(Collectors.toCollection(TreeSet::new));
            lista.add(new DevedorResumo(
                    chave, aparicoes.getLast().getValue(), meses.first(), meses.last(), meses.size()));
        });
        lista.sort(
                Comparator.comparing(DevedorResumo::ultimaAparicao).reversed().thenComparing(DevedorResumo::chave));
        return lista;
    }

    public Optional<LinhaDoTempoServida> linhaDoTempo(String cnpj, String chave) {
        var vigentes = relatorios.vigentes(cnpj, TipoColetado.RELATORIO_GERENCIAL);
        var lidos = mesesLidos(cnpj);
        var serie = new TreeMap<YearMonth, Optional<List<LinhaPlana>>>();
        lidos.forEach((mes, linhas) -> {
            var doDevedor = linhas.stream()
                    .filter(l -> l.devedor() != null
                            && ExposicaoPorDevedor.chave(l.devedor()).equals(chave))
                    .toList();
            serie.put(mes, doDevedor.isEmpty() ? Optional.empty() : Optional.of(doDevedor));
        });
        if (serie.values().stream().allMatch(Optional::isEmpty)) return Optional.empty();
        var tempo = LinhaDoTempo.de(serie);
        var fontes = documentos.fontes(vigentes.values());
        var nomes = new LinkedHashSet<String>();
        var pontos = new ArrayList<PontoServido>();
        for (var p : tempo.pontos()) {
            var id = vigentes.get(p.competencia());
            var fonte = id == null ? null : fontes.get(id);
            switch (p.situacao()) {
                case PRESENTE -> {
                    p.dado().forEach(l -> nomes.add(l.devedor()));
                    pontos.add(new PontoServido(
                            p.competencia(),
                            p.situacao().name(),
                            p.dado().stream().map(LinhaPlana::valorMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add),
                            p.dado().stream().map(LinhaPlana::percentualPl).reduce(BigDecimal.ZERO, BigDecimal::add),
                            p.dado().stream()
                                    .map(l -> ConciliacaoServida.linha(id, l))
                                    .toList(),
                            fonte,
                            null));
                }
                case AUSENTE ->
                    pontos.add(new PontoServido(
                            p.competencia(),
                            p.situacao().name(),
                            null,
                            null,
                            List.of(),
                            fonte,
                            "o devedor não está na tabela de devedores do relatório deste mês"));
                case SEM_RELATORIO ->
                    pontos.add(new PontoServido(
                            p.competencia(),
                            p.situacao().name(),
                            null,
                            null,
                            List.of(),
                            fonte,
                            id == null
                                    ? "sem Relatório Gerencial vigente guardado deste mês"
                                    : "o Relatório Gerencial vigente deste mês foi recusado na extração"));
            }
        }
        var periodos = tempo.periodos().stream()
                .map(x -> new Periodo(
                        x.entrada(), x.entradaObservada(), x.ausenteAntesEm(), x.ultimaPresenca(), x.saida()))
                .toList();
        var nomesLista = List.copyOf(nomes);
        return Optional.of(new LinhaDoTempoServida(
                cnpj, chave, nomesLista.getLast(), nomesLista, pontos, periodos, null, List.of(PENDENCIA_PROVISAO)));
    }

    /** As linhas de cada mês com Relatório Gerencial vigente e aceito. */
    private SortedMap<YearMonth, List<LinhaPlana>> mesesLidos(String cnpj) {
        var lidos = new TreeMap<YearMonth, List<LinhaPlana>>();
        relatorios.vigentes(cnpj, TipoColetado.RELATORIO_GERENCIAL).forEach((mes, id) -> relatorios
                .lido(id)
                .ifPresent(r -> lidos.put(
                        mes, r.linhas().stream().map(DevedoresServidos::plana).toList())));
        return lidos;
    }

    private static LinhaPlana plana(br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha l) {
        var o = l.origem();
        return new LinhaPlana(
                l.ordem(),
                l.devedor().orElse(null),
                l.setor(),
                l.regiao(),
                l.garantia(),
                l.tipo().orElse(null),
                l.tipoInformado(),
                l.indexador(),
                l.taxa(),
                l.valorMilhoes(),
                l.percentualPl(),
                o.pagina(),
                o.x0(),
                o.y0(),
                o.x1(),
                o.y1(),
                null,
                null,
                null,
                null);
    }

    private static <T> List<String> distintos(List<T> linhas, java.util.function.Function<T, String> campo) {
        return linhas.stream()
                .map(campo)
                .filter(s -> s != null && !s.isBlank())
                .distinct()
                .toList();
    }
}
