package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.*;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.*;

/**
 * Liga as linhas da tabela de devedores do Relatório Gerencial às posições da CDA da mesma data.
 *
 * <p>As fontes não têm chave em comum: o relatório traz o devedor e nenhum CNPJ; a CDA traz o CNPJ da
 * securitizadora (nunca o do devedor) e nenhum nome de devedor. O que as liga é a combinação de taxa, valor e %PL,
 * em cinco etapas, da regra mais estrita à mais frouxa. Uma linha ou posição casada numa etapa sai das seguintes.
 * Dentro de cada etapa a atribuição é ótima ({@link AlgoritmoHungaro}), com custo = erro da regra ÷ tolerância.
 *
 * <ol>
 *   <li>Crédito: mesma taxa e valor dentro do arredondamento do relatório (meia unidade da última casa impressa).</li>
 *   <li>Crédito: só valor, até {@link Tolerancias#soValorMilhoes()} (taxa ausente na CDA ou diferente entre as
 *       fontes).</li>
 *   <li>Cota de Fiagro: valor relativo, até {@link Tolerancias#cotaRelativa()}.</li>
 *   <li>Linhas que sobraram com o mesmo devedor, tipo e taxa, somadas contra uma posição: séries de um CRA
 *       (tolerância = arredondamento de cada linha) ou tranches de uma cota (tolerância relativa da etapa 3).</li>
 *   <li>Crédito: mesma taxa e o %PL impresso batendo com valor da CDA ÷ PL, dentro do arredondamento do %PL. É o
 *       caso de o relatório imprimir o R$ por um critério e o %PL por outro.</li>
 * </ol>
 *
 * <p>Linhas sem devedor (caixa) ficam fora. O que não fecha em nenhuma etapa fica como sobra, com o motivo e a
 * posição mais próxima como informação, nunca como par. Nada é adivinhado.
 *
 * <p>O resultado não depende da ordem em que linhas e posições chegam: as duas listas são ordenadas pela ordem
 * no documento antes de qualquer etapa.
 *
 * <h2>Ligação entre trimestres</h2>
 *
 * <p>Um trimestre isolado não decide entre duas posições de valor quase igual (Biotrop e Ponto Rural em set/2026).
 * O {@link HistoricoDePares} dos trimestres anteriores entra como <b>evidência</b>, em duas coisas:
 *
 * <ol>
 *   <li><b>Desempate.</b> Depois da atribuição ótima de cada etapa (que não muda), o motor procura trocas entre
 *       dois pares da própria solução: a linha A, ligada à posição X, passa para Y, e a linha B, ligada a Y, passa
 *       para X. A troca só acontece se (a) os dois pares novos cabem na regra da etapa; (b) mais pares passam a
 *       concordar com o histórico; e (c) o erro total aumenta no máximo o que o arredondamento do relatório
 *       explica: meia unidade da última casa impressa, na escala de erro da etapa, a menor das duas linhas. É um
 *       critério lexicográfico: primeiro o erro, como sem histórico; o histórico só escolhe entre alternativas que
 *       o valor impresso não distingue. Cada linha troca no máximo uma vez, sempre a partir do par que o valor
 *       escolheu. Como a troca é entre pares que já existiam, as mesmas linhas e as mesmas posições continuam
 *       ligadas: o valor conciliado e a entrada das etapas seguintes não mudam.</li>
 *   <li><b>Confiança.</b> O par que o histórico confirma sobe um nível; o que ele contraria fica baixa; o de
 *       título de crédito que mudou de quantidade ou taxa além de {@link Tolerancias.Continuidade} desce um nível,
 *       com o motivo no par ({@link ResultadoConciliacao.Confianca}).</li>
 * </ol>
 *
 * <p>Com histórico vazio, nada disso age e o resultado é o da conciliação de um trimestre só. O livro de
 * divergências ganha "nome trocado entre trimestres" e, para auditoria, "par mudou por desempate histórico".
 */
public class MotorConciliacao {
    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final Set<String> TIPOS_DE_CREDITO = Set.of("CRA", "CRI", "CPR");
    /** {@code COD_TP_APLIC} de título de crédito fora do bloco TIT_AGRO_CRED_PRIV (ver {@link PosicaoCda.Natureza}). */
    private static final Set<Integer> CODIGOS_DE_CREDITO_FORA_DO_BLOCO = Set.of(48, 152);
    /**
     * Cotas de fundo, como as gestoras as rotulam: o Itaú escreve "FIAGRO"; a Kinea e a XP, "FIDC" (classes de
     * Fiagro ou FIDC de direitos creditórios). Na CDA as duas são {@code COTAS} com o CNPJ do fundo.
     */
    private static final Set<String> TIPOS_DE_COTA = Set.of("FIAGRO", "FIDC");
    /** Até 6 linhas de cota do mesmo devedor (57 formas de somar). Nos relatórios reais, o máximo é 3. */
    static final int MAX_LINHAS_POR_DEVEDOR = 6;
    /**
     * Teto de combinações de somas de cotas testadas. Nos quatro trimestres reais, depois de descartar as somas que
     * não cabem em cota nenhuma, são algumas dezenas; cada uma é uma atribuição de cerca de 20 × 20.
     */
    static final long MAX_COMBINACOES = 1 << 16;

    /** Um trimestre sozinho, sem histórico. */
    public ResultadoConciliacao conciliar(CarteiraCda cda, RelatorioGerencial relatorio) {
        return conciliar(cda, relatorio, Tolerancias.CALIBRADAS, HistoricoDePares.vazio());
    }

    public ResultadoConciliacao conciliar(CarteiraCda cda, RelatorioGerencial relatorio, Tolerancias tolerancias) {
        return conciliar(cda, relatorio, tolerancias, HistoricoDePares.vazio());
    }

    /**
     * Um trimestre, com os pares dos trimestres anteriores como evidência. Para encadear: conciliar o mais antigo
     * com histórico vazio e cada um dos seguintes com {@code historico.com(resultadoDoAnterior)}.
     *
     * @throws IllegalArgumentException se o histórico tiver trimestre igual ou posterior ao da CDA
     */
    public ResultadoConciliacao conciliar(CarteiraCda cda, RelatorioGerencial relatorio, HistoricoDePares historico) {
        return conciliar(cda, relatorio, Tolerancias.CALIBRADAS, historico);
    }

    public ResultadoConciliacao conciliar(
            CarteiraCda cda, RelatorioGerencial relatorio, Tolerancias tolerancias, HistoricoDePares historico) {
        historico.ultimaCompetencia().ifPresent(ultima -> {
            if (!ultima.isBefore(cda.competencia()))
                throw new IllegalArgumentException("o histórico vai até " + ultima + " e a CDA é de "
                        + cda.competencia() + ": só trimestres anteriores servem de evidência");
        });
        return new Execucao(cda, relatorio, tolerancias, historico).executar();
    }

    /** A posição com o caminho no XML, para o leitor conferir no documento. */
    static String descrever(PosicaoCda p) {
        return switch (p) {
            case PosicaoCda.CreditoPrivado c ->
                c.caminho() + " (emissor CNPJ " + c.emissor().cnpj()
                        + (c.emissor().nome() == null ? "" : ", " + c.emissor().nome()) + ", vencimento "
                        + c.vencimento() + ")";
            case PosicaoCda.CotaDeFundo c -> c.caminho() + " (cotas do fundo CNPJ " + c.cnpjFundo() + ")";
            case PosicaoCda.OutroAtivo o -> o.caminho() + " (" + o.descricao() + ")";
            case PosicaoCda.TituloPublico tp -> tp.caminho() + " (título público " + tp.codigoSelic() + ")";
        };
    }

    /** Uma regra de etapa: erro normalizado (0 a 1) do par, ou NaN se o par não é permitido. */
    private interface Regra {
        double erro(List<Linha> linhas, PosicaoCda posicao);
    }

    /**
     * Quanto do erro normalizado de uma etapa o arredondamento das linhas explica: meia unidade da última casa
     * impressa, na escala da regra. Abaixo disso, o valor impresso não distingue duas alternativas.
     */
    private interface Margem {
        double de(List<Linha> linhas);
    }

    private static final class Execucao {
        private final CarteiraCda cda;
        private final RelatorioGerencial relatorio;
        private final Tolerancias t;
        private final List<Linha> caixa = new ArrayList<>();
        private final List<Linha> livresRel = new ArrayList<>();
        private final List<PosicaoCda> livresCda = new ArrayList<>();
        private final List<PosicaoCda> foraDoEscopo = new ArrayList<>();
        private final List<Par> pares = new ArrayList<>();
        private final HistoricoDePares historico;
        /** Pares que o desempate pelo histórico mudou, para o livro de divergências. */
        private final List<Troca> trocas = new ArrayList<>();

        Execucao(CarteiraCda cda, RelatorioGerencial relatorio, Tolerancias tolerancias, HistoricoDePares historico) {
            this.cda = cda;
            this.relatorio = relatorio;
            this.t = tolerancias;
            this.historico = historico;
            var linhas = new ArrayList<>(relatorio.linhas());
            linhas.sort(Comparator.comparingInt(Linha::ordem));
            for (var l : linhas) (l.devedor().isPresent() ? livresRel : caixa).add(l);
            var posicoes = new ArrayList<>(cda.posicoes());
            posicoes.sort(Comparator.comparingInt(PosicaoCda::ordem));
            for (var p : posicoes) (credito(p) || cota(p) ? livresCda : foraDoEscopo).add(p);
        }

        ResultadoConciliacao executar() {
            casar(
                    Etapa.TAXA_E_VALOR,
                    unitarias(this::credito),
                    filtrar(this::credito),
                    (ls, p) -> {
                        var l = ls.getFirst();
                        if (!mesmaTaxa(l, p)) return Double.NaN;
                        return dentro(diferenca(l.valorMilhoes(), p).abs(), meiaUnidade(l.valorMilhoes()));
                    },
                    ls -> 1.0,
                    "mesma taxa e |R$ relatório − R$ CDA| ≤ meia unidade da última casa impressa");

            casar(
                    Etapa.SO_VALOR,
                    unitarias(this::credito),
                    filtrar(this::credito),
                    (ls, p) -> dentro(diferenca(ls.getFirst().valorMilhoes(), p).abs(), t.soValorMilhoes()),
                    ls -> razao(meiaUnidade(ls.getFirst().valorMilhoes()), t.soValorMilhoes()),
                    "|R$ relatório − R$ CDA| ≤ " + Formato.milhoes(t.soValorMilhoes()));

            cotas();

            casar(
                    Etapa.SOMA_DE_LINHAS,
                    gruposDeCredito(),
                    filtrar(this::credito),
                    (ls, p) -> {
                        var taxaCda = Taxa.daCda(p);
                        if (taxaCda.isPresent()
                                && !Taxa.doRelatorio(ls.getFirst())
                                        .map(taxaCda.get()::mesma)
                                        .orElse(false)) return Double.NaN;
                        var tolerancia = ls.stream()
                                .map(l -> meiaUnidade(l.valorMilhoes()))
                                .reduce(BigDecimal.ZERO, BigDecimal::add);
                        return dentro(diferenca(soma(ls), p).abs(), tolerancia);
                    },
                    ls -> 1.0,
                    "mesmo devedor, tipo e taxa; |soma das linhas − R$ CDA| ≤ soma do arredondamento das linhas");

            casar(
                    Etapa.TAXA_E_PERCENTUAL_PL,
                    unitarias(this::credito),
                    filtrar(this::credito),
                    (ls, p) -> {
                        var l = ls.getFirst();
                        if (!mesmaTaxa(l, p)) return Double.NaN;
                        return dentro(
                                percentualDoPl(p).subtract(l.percentualPl()).abs(), meiaUnidade(l.percentualPl()));
                    },
                    ls -> 1.0,
                    "mesma taxa e |%PL impresso − R$ CDA ÷ PL| ≤ meia unidade da última casa do %PL");

            pares.sort(Comparator.comparingInt((Par p) -> p.linhas().getFirst().ordem()));
            return new ResultadoConciliacao(
                    cda.competencia(), t, pares, sobrasDoRelatorio(), sobrasDaCda(), caixa, divergencias());
        }

        // ------------------------------------------------------------------ etapas

        /** Linhas (uma, ou várias somadas) que disputam as posições numa mesma atribuição. */
        private record Unidade(Etapa etapa, List<Linha> linhas, String regra) {}

        /** Uma atribuição ótima já resolvida, antes de virar pares. */
        private record Solucao(
                List<Unidade> unidades,
                List<PosicaoCda> posicoes,
                double[][] custo,
                int[] atribuicao,
                BigDecimal valor,
                double custoTotal) {}

        private Solucao resolver(List<Unidade> unidades, List<PosicaoCda> posicoes, Regra regra) {
            var candidatas = List.copyOf(posicoes);
            int n = unidades.size(), m = candidatas.size();
            var custo = new double[n][m];
            for (int i = 0; i < n; i++)
                for (int j = 0; j < m; j++) {
                    double e = regra.erro(unidades.get(i).linhas(), candidatas.get(j));
                    custo[i][j] = Double.isNaN(e) ? AlgoritmoHungaro.PROIBIDO : e;
                }
            int[] atribuicao = AlgoritmoHungaro.resolver(custo);
            var valor = BigDecimal.ZERO;
            double total = 0;
            for (int i = 0; i < n; i++) {
                if (atribuicao[i] < 0) continue;
                valor = valor.add(soma(unidades.get(i).linhas()));
                total += custo[i][atribuicao[i]];
            }
            return new Solucao(List.copyOf(unidades), candidatas, custo, atribuicao, valor, total);
        }

        /**
         * Registra os pares da solução. {@code candidatos} é o maior entre quantas posições cabiam à unidade e
         * quantas unidades de {@code disputa} cabiam à posição.
         */
        private void registrar(Solucao s, List<Unidade> disputa, Regra regra) {
            for (int i = 0; i < s.unidades().size(); i++) {
                int j = s.atribuicao()[i];
                if (j < 0) continue;
                var unidade = s.unidades().get(i);
                var posicao = s.posicoes().get(j);
                long porUnidade = s.posicoes().stream()
                        .filter(p -> !Double.isNaN(regra.erro(unidade.linhas(), p)))
                        .count();
                long porPosicao = disputa.stream()
                        .filter(u -> !Double.isNaN(regra.erro(u.linhas(), posicao)))
                        .count();
                int candidatos = (int) Math.max(porUnidade, porPosicao);
                var avaliacao = avaliar(unidade, posicao);
                var concordancia = avaliacao.concordancia();
                pares.add(new Par(
                        unidade.etapa(),
                        unidade.linhas(),
                        posicao,
                        evidencia(unidade.linhas(), posicao, s.custo()[i][j], unidade.regra()),
                        candidatos,
                        concordancia,
                        Confianca.de(candidatos, concordancia),
                        avaliacao.motivo()));
                livresRel.removeAll(unidade.linhas());
                livresCda.remove(posicao);
            }
        }

        private void casar(
                Etapa etapa,
                List<List<Linha>> grupos,
                List<PosicaoCda> posicoes,
                Regra regra,
                Margem margem,
                String descricao) {
            var unidades =
                    grupos.stream().map(g -> new Unidade(etapa, g, descricao)).toList();
            registrar(desempatar(resolver(unidades, posicoes, regra), margem), unidades, regra);
        }

        // ------------------------------------------------------------------ desempate pelo histórico

        /**
         * Um par que o desempate mudou: a unidade ia para {@code antes} pelo menor erro e foi para {@code depois},
         * trocando com {@code outra}. Custos são a soma dos dois pares envolvidos, antes e depois da troca.
         */
        private record Troca(
                Unidade unidade,
                PosicaoCda antes,
                PosicaoCda depois,
                Unidade outra,
                double custoAntes,
                double custoDepois,
                double margem,
                List<HistoricoDePares.Registro> registros) {}

        private HistoricoDePares.Avaliacao avaliar(Unidade unidade, PosicaoCda posicao) {
            return historico.avaliar(
                    cda.competencia(),
                    unidade.linhas().getFirst().devedor().orElseThrow(),
                    IdentificadorEstavel.de(posicao),
                    IdentificadorEstavel.Atributos.de(posicao));
        }

        /**
         * Trocas entre dois pares da solução que põem mais pares de acordo com o histórico sem aumentar o erro
         * total além do arredondamento do relatório (ver a documentação da classe). A cada rodada aplica a troca que
         * mais ganha concordância e, empatando, a de menor aumento de erro (e, persistindo o empate, a primeira na
         * ordem do documento). Cada unidade troca no máximo uma vez. Com histórico vazio, devolve a própria solução.
         */
        private Solucao desempatar(Solucao s, Margem margem) {
            if (historico.estaVazio()) return s;
            int n = s.unidades().size();
            var at = s.atribuicao().clone();
            var custo = s.custo();
            var travada = new boolean[n];
            var cache = new HashMap<Long, HistoricoDePares.Avaliacao>();
            java.util.function.BiFunction<Integer, Integer, HistoricoDePares.Avaliacao> av =
                    (i, j) -> cache.computeIfAbsent(
                            (long) i * 1_000_003L + j,
                            k -> avaliar(s.unidades().get(i), s.posicoes().get(j)));
            while (true) {
                int melhorA = -1, melhorB = -1, melhorGanho = 0;
                double melhorDelta = 0, melhorLimite = 0;
                for (int a = 0; a < n; a++) {
                    if (at[a] < 0 || travada[a]) continue;
                    for (int b = a + 1; b < n; b++) {
                        if (at[b] < 0 || travada[b]) continue;
                        int ja = at[a], jb = at[b];
                        if (custo[a][jb] == AlgoritmoHungaro.PROIBIDO || custo[b][ja] == AlgoritmoHungaro.PROIBIDO)
                            continue;
                        int ganho = av.apply(a, jb).pontos()
                                + av.apply(b, ja).pontos()
                                - av.apply(a, ja).pontos()
                                - av.apply(b, jb).pontos();
                        if (ganho <= 0) continue;
                        double delta = custo[a][jb] + custo[b][ja] - custo[a][ja] - custo[b][jb];
                        double limite = Math.min(
                                margem.de(s.unidades().get(a).linhas()),
                                margem.de(s.unidades().get(b).linhas()));
                        if (delta > limite + 1e-12) continue;
                        if (ganho > melhorGanho || (ganho == melhorGanho && delta < melhorDelta - 1e-12)) {
                            melhorA = a;
                            melhorB = b;
                            melhorGanho = ganho;
                            melhorDelta = delta;
                            melhorLimite = limite;
                        }
                    }
                }
                if (melhorA < 0) break;
                int a = melhorA, b = melhorB, ja = at[a], jb = at[b];
                double antes = custo[a][ja] + custo[b][jb], depois = custo[a][jb] + custo[b][ja];
                var ua = s.unidades().get(a);
                var ub = s.unidades().get(b);
                trocas.add(new Troca(
                        ua,
                        s.posicoes().get(ja),
                        s.posicoes().get(jb),
                        ub,
                        antes,
                        depois,
                        melhorLimite,
                        av.apply(a, jb).registros()));
                trocas.add(new Troca(
                        ub,
                        s.posicoes().get(jb),
                        s.posicoes().get(ja),
                        ua,
                        antes,
                        depois,
                        melhorLimite,
                        av.apply(b, ja).registros()));
                at[a] = jb;
                at[b] = ja;
                travada[a] = travada[b] = true;
            }
            double total = 0;
            for (int i = 0; i < n; i++) if (at[i] >= 0) total += custo[i][at[i]];
            return new Solucao(s.unidades(), s.posicoes(), custo, at, s.valor(), total);
        }

        /**
         * Etapas 3 e 4 das cotas, resolvidas juntas.
         *
         * <p>Em sequência (a 3 inteira, depois a 4 com o que sobrou), a etapa 3 toma uma tranche sozinha e quebra a
         * soma que fecharia na etapa 4: em mar/2026, "Portal Agro R$ 16,1 mi" e "Fiagro Biotrop R$ 16,1 mi" disputam
         * a mesma cota, e só a Portal Agro tem outra tranche (R$ 5,3 mi) que, somada, fecha com outra cota
         * (R$ 21,40 mi). Por isso, para cada devedor com mais de uma linha de cota, todas as formas de juntar as
         * linhas são testadas (cada uma sozinha, ou um subconjunto de duas ou mais somado e o resto sozinho), e fica
         * a combinação que concilia mais valor e, empatando, a de menor erro total. Cada combinação é uma
         * atribuição ótima pelo algoritmo húngaro. Cada par continua marcado com a sua etapa (3 se a linha casou
         * sozinha, 4 se casou somada).
         */
        private void cotas() {
            var linhas = livresRel.stream().filter(this::cota).toList();
            var posicoes = filtrar(this::cota);
            var porDevedor = new LinkedHashMap<String, List<Linha>>();
            linhas.forEach(l -> porDevedor
                    .computeIfAbsent(l.devedor().orElseThrow(), k -> new ArrayList<>())
                    .add(l));

            var individual = "|R$ relatório − R$ CDA| ≤ " + percentualDe(t.cotaRelativa()) + " do valor do relatório";
            var somada = "mesmo devedor; |soma das linhas − R$ CDA| ≤ " + percentualDe(t.cotaRelativa()) + " da soma";
            Regra regra = (ls, p) -> dentro(relativa(soma(ls), p), t.cotaRelativa());
            // arredondamento da soma impressa (meia unidade de cada linha), relativo à soma, na escala da tolerância
            Margem margem = ls -> soma(ls).signum() <= 0
                    ? 0
                    : razao(
                            ls.stream()
                                    .map(l -> meiaUnidade(l.valorMilhoes()))
                                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                                    .divide(soma(ls), MathContext.DECIMAL64),
                            t.cotaRelativa());

            // opções de cada devedor com 2+ linhas: nenhuma soma, ou um subconjunto de 2+ linhas somado. Um
            // subconjunto cuja soma não cabe em nenhuma cota não entra: só deixaria as linhas dele sem par.
            var opcoes = new ArrayList<List<List<Linha>>>();
            long combinacoes = 1;
            for (var doDevedor : porDevedor.values()) {
                if (doDevedor.size() < 2) continue;
                if (doDevedor.size() > MAX_LINHAS_POR_DEVEDOR)
                    throw new IllegalStateException(doDevedor.size() + " linhas de cota para "
                            + doDevedor.getFirst().devedor().orElseThrow() + ": acima de " + MAX_LINHAS_POR_DEVEDOR
                            + ", as somas não são enumeradas");
                var deste = new ArrayList<List<Linha>>();
                deste.add(List.of());
                for (int mascara = 1; mascara < (1 << doDevedor.size()); mascara++) {
                    if (Integer.bitCount(mascara) < 2) continue;
                    var subconjunto = new ArrayList<Linha>();
                    for (int b = 0; b < doDevedor.size(); b++)
                        if ((mascara & (1 << b)) != 0) subconjunto.add(doDevedor.get(b));
                    if (posicoes.stream().anyMatch(p -> !Double.isNaN(regra.erro(subconjunto, p))))
                        deste.add(List.copyOf(subconjunto));
                }
                if (deste.size() == 1) continue;
                opcoes.add(deste);
                combinacoes *= deste.size();
                if (combinacoes > MAX_COMBINACOES)
                    throw new IllegalStateException(
                            "mais de " + MAX_COMBINACOES + " formas de somar as linhas de cota");
            }

            var disputa = new ArrayList<Unidade>(); // toda unidade possível, para medir a ambiguidade
            linhas.forEach(l -> disputa.add(new Unidade(Etapa.COTA_VALOR_RELATIVO, List.of(l), individual)));
            opcoes.forEach(o -> o.stream()
                    .filter(g -> !g.isEmpty())
                    .forEach(g -> disputa.add(new Unidade(Etapa.SOMA_DE_LINHAS, g, somada))));

            Solucao melhor = null;
            var escolha = new int[opcoes.size()];
            while (true) {
                var somadas = new ArrayList<List<Linha>>();
                for (int k = 0; k < opcoes.size(); k++)
                    if (!opcoes.get(k).get(escolha[k]).isEmpty())
                        somadas.add(opcoes.get(k).get(escolha[k]));
                var unidades = new ArrayList<Unidade>();
                for (var l : linhas)
                    if (somadas.stream().noneMatch(g -> g.contains(l)))
                        unidades.add(new Unidade(Etapa.COTA_VALOR_RELATIVO, List.of(l), individual));
                somadas.forEach(g -> unidades.add(new Unidade(Etapa.SOMA_DE_LINHAS, g, somada)));
                var s = resolver(unidades, posicoes, regra);
                if (melhor == null
                        || s.valor().compareTo(melhor.valor()) > 0
                        || (s.valor().compareTo(melhor.valor()) == 0 && s.custoTotal() < melhor.custoTotal() - 1e-9))
                    melhor = s;
                int k = 0; // próxima combinação (contador de base variável)
                while (k < opcoes.size() && ++escolha[k] == opcoes.get(k).size()) escolha[k++] = 0;
                if (k == opcoes.size()) break;
            }
            registrar(desempatar(melhor, margem), disputa, regra);
        }

        private List<List<Linha>> unitarias(java.util.function.Predicate<Linha> filtro) {
            return livresRel.stream().filter(filtro).map(List::of).toList();
        }

        private List<PosicaoCda> filtrar(java.util.function.Predicate<PosicaoCda> filtro) {
            return livresCda.stream().filter(filtro).toList();
        }

        /** Sobras de crédito com o mesmo devedor, tipo e taxa, em grupos de duas linhas ou mais. */
        private List<List<Linha>> gruposDeCredito() {
            var grupos = new LinkedHashMap<String, List<Linha>>();
            for (var l : livresRel) {
                if (!credito(l)) continue;
                var chave = l.devedor().orElseThrow() + "|" + l.tipo().orElseThrow() + "|"
                        + Taxa.doRelatorio(l).map(Taxa::chave).orElse("sem taxa");
                grupos.computeIfAbsent(chave, k -> new ArrayList<>()).add(l);
            }
            return grupos.values().stream()
                    .filter(g -> g.size() >= 2)
                    .map(List::copyOf)
                    .toList();
        }

        // ------------------------------------------------------------------ regras

        private boolean credito(Linha l) {
            return l.tipo().filter(TIPOS_DE_CREDITO::contains).isPresent();
        }

        private boolean cota(Linha l) {
            return l.tipo().filter(TIPOS_DE_COTA::contains).isPresent();
        }

        /**
         * Título de crédito: codificado em TIT_AGRO_CRED_PRIV, ou um título de crédito fora dele, pelo código de
         * aplicação (48 e 152: CRA pré e CRI com descrição livre, ou CRI só com o código). O emissor não decide: uma
         * operação compromissada e um depósito a prazo também têm emissor e não são crédito a um devedor do agro.
         */
        private boolean credito(PosicaoCda p) {
            return p instanceof PosicaoCda.CreditoPrivado
                    || (p instanceof PosicaoCda.OutroAtivo o
                            && o.natureza() == PosicaoCda.Natureza.ATIVO
                            && o.aplicacao().tipoAplicacao() != null
                            && CODIGOS_DE_CREDITO_FORA_DO_BLOCO.contains(
                                    o.aplicacao().tipoAplicacao()));
        }

        private boolean cota(PosicaoCda p) {
            return p instanceof PosicaoCda.CotaDeFundo;
        }

        private static boolean mesmaTaxa(Linha l, PosicaoCda p) {
            var r = Taxa.doRelatorio(l);
            var c = Taxa.daCda(p);
            return r.isPresent() && c.isPresent() && r.get().mesma(c.get());
        }

        /** a ÷ b; infinito se b for zero (tolerância zero: todo par permitido tem erro zero e o valor não desempata). */
        private static double razao(BigDecimal a, BigDecimal b) {
            return b.signum() == 0
                    ? Double.POSITIVE_INFINITY
                    : a.divide(b, MathContext.DECIMAL64).doubleValue();
        }

        /** Erro ÷ tolerância se couber; NaN se não couber. */
        private static double dentro(BigDecimal erro, BigDecimal tolerancia) {
            if (erro.compareTo(tolerancia) > 0) return Double.NaN;
            return tolerancia.signum() == 0
                    ? 0
                    : erro.divide(tolerancia, MathContext.DECIMAL64).doubleValue();
        }

        /** Meia unidade da última casa impressa: 62,3 → 0,05; 254,01 → 0,005; 91 → 0,5. */
        static BigDecimal meiaUnidade(BigDecimal impresso) {
            return BigDecimal.valueOf(5, impresso.scale() + 1);
        }

        private static BigDecimal milhoes(PosicaoCda p) {
            return p.valor().movePointLeft(6);
        }

        private static BigDecimal diferenca(BigDecimal relatorioMilhoes, PosicaoCda p) {
            return milhoes(p).subtract(relatorioMilhoes);
        }

        private static BigDecimal relativa(BigDecimal relatorioMilhoes, PosicaoCda p) {
            if (relatorioMilhoes.signum() <= 0) return BigDecimal.valueOf(Long.MAX_VALUE);
            return diferenca(relatorioMilhoes, p).abs().divide(relatorioMilhoes, MathContext.DECIMAL64);
        }

        private BigDecimal percentualDoPl(PosicaoCda p) {
            return p.valor().multiply(CEM).divide(cda.patrimonioLiquido(), MathContext.DECIMAL64);
        }

        private static BigDecimal soma(List<Linha> linhas) {
            return linhas.stream().map(Linha::valorMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        private static String percentualDe(BigDecimal fracao) {
            return Formato.percentual(fracao.multiply(CEM).stripTrailingZeros().max(BigDecimal.ZERO), 1);
        }

        private Evidencia evidencia(List<Linha> linhas, PosicaoCda p, double erro, String regra) {
            var pct = linhas.stream().map(Linha::percentualPl).reduce(BigDecimal.ZERO, BigDecimal::add);
            return new Evidencia(
                    soma(linhas),
                    milhoes(p),
                    pct,
                    percentualDoPl(p).setScale(4, RoundingMode.HALF_UP),
                    Taxa.doRelatorio(linhas.getFirst()),
                    Taxa.daCda(p),
                    erro,
                    regra);
        }

        // ------------------------------------------------------------------ sobras

        private List<SobraRelatorio> sobrasDoRelatorio() {
            var sobras = new ArrayList<SobraRelatorio>();
            for (var l : livresRel) {
                if (!credito(l) && !cota(l)) {
                    sobras.add(new SobraRelatorio(
                            l,
                            MotivoSobraRelatorio.TIPO_NAO_RECONHECIDO,
                            "tipo informado \"" + l.tipoInformado()
                                    + "\" fora dos tipos conhecidos; não há regra para ligá-lo"));
                    continue;
                }
                sobras.add(new SobraRelatorio(
                        l,
                        MotivoSobraRelatorio.SEM_POSICAO_NAS_TOLERANCIAS,
                        "nenhuma posição da CDA coube nas regras das cinco etapas; " + maisProxima(l)));
            }
            return sobras;
        }

        /** Só informação para quem audita: a posição mais próxima, de mesma taxa se houver. Não vira par. */
        private String maisProxima(Linha l) {
            var mesmaClasse = cda.posicoes().stream()
                    .filter(p -> cota(l) ? cota(p) : credito(p))
                    .toList();
            var deMesmaTaxa = mesmaClasse.stream().filter(p -> mesmaTaxa(l, p)).toList();
            var base = deMesmaTaxa.isEmpty() ? mesmaClasse : deMesmaTaxa;
            return base.stream()
                    .min(Comparator.comparing((PosicaoCda p) ->
                                    diferenca(l.valorMilhoes(), p).abs())
                            .thenComparingInt(PosicaoCda::ordem))
                    .map(p -> "a posição " + (deMesmaTaxa.isEmpty() ? "" : "de mesma taxa ")
                            + "mais próxima em valor é "
                            + descrever(p) + " (diferença de "
                            + Formato.milhoes(diferenca(l.valorMilhoes(), p).setScale(2, RoundingMode.HALF_UP)) + "; "
                            + situacao(p) + ")")
                    .orElse("a CDA não tem posição dessa classe");
        }

        private String situacao(PosicaoCda p) {
            return pares.stream()
                    .filter(par -> par.posicao() == p)
                    .findFirst()
                    .map(par -> "já ligada na etapa " + par.etapa().numero + " a " + nomes(par.linhas()))
                    .orElse("livre");
        }

        private List<SobraCda> sobrasDaCda() {
            var sobras = new ArrayList<SobraCda>();
            for (var p : foraDoEscopo)
                sobras.add(new SobraCda(
                        p,
                        MotivoSobraCda.CAIXA_E_EQUIVALENTES,
                        "título público, saldo ou derivativo: o relatório agrega esses itens nas linhas de caixa"));
            for (var p : livresCda) {
                var caixaIgual = caixa.stream()
                        .filter(l -> diferenca(l.valorMilhoes(), p).abs().compareTo(meiaUnidade(l.valorMilhoes())) <= 0)
                        .findFirst();
                if (caixaIgual.isPresent()) {
                    var l = caixaIgual.get();
                    sobras.add(new SobraCda(
                            p,
                            MotivoSobraCda.CORRESPONDE_A_LINHA_DE_CAIXA,
                            "o valor bate com a linha de caixa \"" + l.setor() + "\" ("
                                    + Formato.milhoes(l.valorMilhoes()) + "), que fica fora da conciliação"));
                } else {
                    sobras.add(new SobraCda(
                            p,
                            MotivoSobraCda.SEM_LINHA_NAS_TOLERANCIAS,
                            "nenhuma linha do relatório coube nas regras das cinco etapas"));
                }
            }
            sobras.sort(Comparator.comparingInt(s -> s.posicao().ordem()));
            return sobras;
        }

        // ------------------------------------------------------------------ livro de divergências

        private List<Divergencia> divergencias() {
            var livro = new ArrayList<Divergencia>();
            for (var par : pares) {
                var e = par.evidencia();
                var p = par.posicao();
                if (e.taxaRelatorio().isPresent()
                        && e.taxaCda().isPresent()
                        && !e.taxaRelatorio().get().mesma(e.taxaCda().get()))
                    livro.add(new Divergencia(
                            TipoDivergencia.TAXA_DIVERGE,
                            par.linhas(),
                            Optional.of(p),
                            "taxa " + e.taxaRelatorio().get().informado() + " para " + nomes(par.linhas()),
                            "taxa " + e.taxaCda().get().informado() + " em " + descrever(p)));
                if (par.etapa() == Etapa.SOMA_DE_LINHAS)
                    livro.add(new Divergencia(
                            TipoDivergencia.LINHAS_SOMADAS,
                            par.linhas(),
                            Optional.of(p),
                            nomes(par.linhas()) + " em " + par.linhas().size() + " linhas ("
                                    + String.join(
                                            " + ",
                                            par.linhas().stream()
                                                    .map(l -> Formato.milhoes(l.valorMilhoes()))
                                                    .toList())
                                    + " = " + Formato.milhoes(e.valorRelatorioMilhoes()) + ")",
                            "uma posição, " + descrever(p) + ", de " + Formato.reaisEmMilhoes(p.valor())));
                var arredondamento = par.linhas().stream()
                        .map(l -> meiaUnidade(l.valorMilhoes()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                if (e.diferencaMilhoes().abs().compareTo(arredondamento) > 0)
                    livro.add(new Divergencia(
                            TipoDivergencia.VALOR_DIVERGE,
                            par.linhas(),
                            Optional.of(p),
                            Formato.milhoes(e.valorRelatorioMilhoes()) + " para " + nomes(par.linhas()),
                            Formato.reaisEmMilhoes(p.valor()) + " em " + descrever(p) + " (diferença de "
                                    + Formato.milhoes(e.diferencaMilhoes().setScale(2, RoundingMode.HALF_UP)) + ")"));
            }
            var total = relatorio.totalMilhoes();
            if (total.signum() > 0) {
                // só linhas com devedor: o caixa fica fora da conciliação também aqui (a própria extração já confere
                // o %PL de todas as linhas, em RelatorioGerencial.verificar)
                var linhas = relatorio.linhas().stream()
                        .filter(l -> l.devedor().isPresent())
                        .sorted(Comparator.comparingInt(Linha::ordem))
                        .toList();
                for (var l : linhas) {
                    var calculado = l.valorMilhoes().multiply(CEM).divide(total, MathContext.DECIMAL64);
                    var tolerancia = meiaUnidade(l.percentualPl())
                            .add(meiaUnidade(l.valorMilhoes()).multiply(CEM).divide(total, MathContext.DECIMAL64));
                    if (calculado.subtract(l.percentualPl()).abs().compareTo(tolerancia) <= 0) continue;
                    var par = pares.stream().filter(x -> x.linhas().contains(l)).findFirst();
                    livro.add(new Divergencia(
                            TipoDivergencia.PERCENTUAL_INCOERENTE,
                            List.of(l),
                            par.map(Par::posicao),
                            Formato.milhoes(l.valorMilhoes()) + " e " + Formato.percentual(l.percentualPl())
                                    + " do PL para "
                                    + l.devedor().orElse(l.setor()) + " (" + Formato.milhoes(l.valorMilhoes()) + " são "
                                    + Formato.percentual(calculado, 2) + " do total de " + Formato.milhoes(total) + ")",
                            par.map(x -> Formato.reaisEmMilhoes(x.posicao().valor()) + ", "
                                            + Formato.percentual(percentualDoPl(x.posicao()), 2) + " do PL, em "
                                            + descrever(x.posicao()))
                                    .orElse("nenhuma posição ligada a esta linha")));
                }
            }
            livro.addAll(nomesTrocados());
            livro.addAll(paresMudados());
            return livro;
        }

        /**
         * A mesma posição (mesmo identificador estável) ligada, no trimestre anterior do histórico, a outro devedor.
         * Não diz qual nome está certo: pode ser troca de nome do devedor, par errado num dos trimestres ou duas
         * posições que dividem o identificador.
         */
        private List<Divergencia> nomesTrocados() {
            var livro = new ArrayList<Divergencia>();
            for (var par : pares) {
                var id = IdentificadorEstavel.de(par.posicao());
                if (id.isEmpty()) continue;
                var anteriores = historico.noTrimestreAnterior(cda.competencia(), id.get());
                if (anteriores.isEmpty()) continue;
                var devedores = par.linhas().stream()
                        .map(l -> HistoricoDePares.normalizar(l.devedor().orElseThrow()))
                        .collect(java.util.stream.Collectors.toSet());
                if (anteriores.stream().anyMatch(r -> devedores.contains(HistoricoDePares.normalizar(r.devedor()))))
                    continue;
                var antes = Formato.competencia(anteriores.getFirst().competencia());
                var agora = Formato.competencia(cda.competencia());
                var linhasAntes = anteriores.stream()
                        .flatMap(r -> historico.linhasDe(r).stream())
                        .sorted(Comparator.comparingInt(Linha::ordem))
                        .toList();
                livro.add(new Divergencia(
                        TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES,
                        par.linhas(),
                        Optional.of(par.posicao()),
                        "em " + antes + " o relatório chama de " + nomesComPagina(linhasAntes) + "; em " + agora
                                + ", de " + nomesComPagina(par.linhas()),
                        "a mesma posição nos dois trimestres: " + id.get().descricao() + " (" + antes + ": "
                                + caminhosDe(anteriores) + "; " + agora + ": "
                                + par.posicao().caminho() + ")"));
            }
            return livro;
        }

        /** Para auditoria: cada par que não é o de menor erro porque o histórico desempatou. */
        private List<Divergencia> paresMudados() {
            var livro = new ArrayList<Divergencia>();
            for (var x : trocas) {
                var registros = x.registros();
                var historicoLido = registros.isEmpty()
                        ? "sem registro do par escolhido no histórico"
                        : "no histórico, " + descrever(x.depois()) + " estava ligada a " + devedoresDe(registros)
                                + " em " + registros.getFirst().competencia() + " (" + caminhosDe(registros) + ")";
                livro.add(new Divergencia(
                        TipoDivergencia.PAR_MUDOU_POR_DESEMPATE_HISTORICO,
                        x.unidade().linhas(),
                        Optional.of(x.depois()),
                        nomes(x.unidade().linhas()) + ", "
                                + Formato.milhoes(soma(x.unidade().linhas()))
                                + "; pelo menor erro ficaria com " + x.antes().caminho() + " ("
                                + Formato.reaisEmMilhoes(x.antes().valor()) + ") e "
                                + nomes(x.outra().linhas()) + " com "
                                + x.depois().caminho(),
                        descrever(x.depois()) + ", "
                                + Formato.reaisEmMilhoes(x.depois().valor()) + "; " + historicoLido
                                + ". Trocar os dois pares muda o erro normalizado total de "
                                + String.format(Locale.ROOT, "%.4f", x.custoAntes()) + " para "
                                + String.format(Locale.ROOT, "%.4f", x.custoDepois())
                                + ", dentro do arredondamento do relatório ("
                                + String.format(Locale.ROOT, "%.4f", x.margem()) + ")"));
            }
            return livro;
        }

        private static String devedoresDe(List<HistoricoDePares.Registro> registros) {
            return String.join(
                    " / ",
                    registros.stream()
                            .map(HistoricoDePares.Registro::devedor)
                            .distinct()
                            .toList());
        }

        private static String caminhosDe(List<HistoricoDePares.Registro> registros) {
            return String.join(
                    ", ",
                    registros.stream()
                            .map(HistoricoDePares.Registro::caminho)
                            .distinct()
                            .toList());
        }

        // ------------------------------------------------------------------ redação

        /** "Fiagro Biotrop (linha 2, p. 3)": o nome e onde está no PDF. */
        private static String nomesComPagina(List<Linha> linhas) {
            var nomes = nomes(linhas);
            return nomes.substring(0, nomes.length() - 1) + ", p. "
                    + String.join(
                            ", ",
                            linhas.stream()
                                    .map(l -> String.valueOf(l.origem().pagina()))
                                    .distinct()
                                    .toList())
                    + ")";
        }

        private static String nomes(List<Linha> linhas) {
            return linhas.stream()
                            .map(l -> l.devedor().orElse(l.setor()))
                            .distinct()
                            .reduce((a, b) -> a + " / " + b)
                            .orElse("")
                    + " (linha "
                    + String.join(
                            ", ",
                            linhas.stream().map(l -> String.valueOf(l.ordem())).toList()) + ")";
        }
    }
}
