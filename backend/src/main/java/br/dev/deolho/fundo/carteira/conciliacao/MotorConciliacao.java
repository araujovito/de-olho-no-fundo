package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.*;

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
 */
public class MotorConciliacao {
    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final Set<String> TIPOS_DE_CREDITO = Set.of("CRA", "CRI", "CPR");
    private static final String TIPO_COTA = "FIAGRO";
    /** Até 6 linhas de cota do mesmo devedor (57 formas de somar). Nos relatórios reais, o máximo é 3. */
    static final int MAX_LINHAS_POR_DEVEDOR = 6;
    /**
     * Teto de combinações de somas de cotas testadas. Nos quatro trimestres reais, depois de descartar as somas que
     * não cabem em cota nenhuma, são algumas dezenas; cada uma é uma atribuição de cerca de 20 × 20.
     */
    static final long MAX_COMBINACOES = 1 << 16;

    public ResultadoConciliacao conciliar(CarteiraCda cda, RelatorioGerencial relatorio) {
        return conciliar(cda, relatorio, Tolerancias.CALIBRADAS);
    }

    public ResultadoConciliacao conciliar(CarteiraCda cda, RelatorioGerencial relatorio, Tolerancias tolerancias) {
        return new Execucao(cda, relatorio, tolerancias).executar();
    }

    /** A posição com o caminho no XML, para o leitor conferir no documento. */
    static String descrever(PosicaoCda p) {
        return switch (p) {
            case PosicaoCda.CreditoPrivado c -> c.caminho() + " (emissor CNPJ " + c.emissor().cnpj()
                    + (c.emissor().nome() == null ? "" : ", " + c.emissor().nome()) + ", vencimento " + c.vencimento() + ")";
            case PosicaoCda.CotaDeFundo c -> c.caminho() + " (cotas do fundo CNPJ " + c.cnpjFundo() + ")";
            case PosicaoCda.OutroAtivo o -> o.caminho() + " (" + o.descricao() + ")";
            case PosicaoCda.TituloPublico tp -> tp.caminho() + " (título público " + tp.codigoSelic() + ")";
        };
    }

    /** Uma regra de etapa: erro normalizado (0 a 1) do par, ou NaN se o par não é permitido. */
    private interface Regra {
        double erro(List<Linha> linhas, PosicaoCda posicao);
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

        Execucao(CarteiraCda cda, RelatorioGerencial relatorio, Tolerancias tolerancias) {
            this.cda = cda;
            this.relatorio = relatorio;
            this.t = tolerancias;
            var linhas = new ArrayList<>(relatorio.linhas());
            linhas.sort(Comparator.comparingInt(Linha::ordem));
            for (var l : linhas) (l.devedor().isPresent() ? livresRel : caixa).add(l);
            var posicoes = new ArrayList<>(cda.posicoes());
            posicoes.sort(Comparator.comparingInt(PosicaoCda::ordem));
            for (var p : posicoes) (credito(p) || cota(p) ? livresCda : foraDoEscopo).add(p);
        }

        ResultadoConciliacao executar() {
            casar(Etapa.TAXA_E_VALOR, unitarias(this::credito), filtrar(this::credito), (ls, p) -> {
                var l = ls.getFirst();
                if (!mesmaTaxa(l, p)) return Double.NaN;
                return dentro(diferenca(l.valorMilhoes(), p).abs(), meiaUnidade(l.valorMilhoes()));
            }, "mesma taxa e |R$ relatório − R$ CDA| ≤ meia unidade da última casa impressa");

            casar(Etapa.SO_VALOR, unitarias(this::credito), filtrar(this::credito),
                    (ls, p) -> dentro(diferenca(ls.getFirst().valorMilhoes(), p).abs(), t.soValorMilhoes()),
                    "|R$ relatório − R$ CDA| ≤ " + Formato.milhoes(t.soValorMilhoes()));

            cotas();

            casar(Etapa.SOMA_DE_LINHAS, gruposDeCredito(), filtrar(this::credito), (ls, p) -> {
                var taxaCda = Taxa.daCda(p);
                if (taxaCda.isPresent() && !Taxa.doRelatorio(ls.getFirst()).map(taxaCda.get()::mesma).orElse(false))
                    return Double.NaN;
                var tolerancia = ls.stream().map(l -> meiaUnidade(l.valorMilhoes())).reduce(BigDecimal.ZERO, BigDecimal::add);
                return dentro(diferenca(soma(ls), p).abs(), tolerancia);
            }, "mesmo devedor, tipo e taxa; |soma das linhas − R$ CDA| ≤ soma do arredondamento das linhas");

            casar(Etapa.TAXA_E_PERCENTUAL_PL, unitarias(this::credito), filtrar(this::credito), (ls, p) -> {
                var l = ls.getFirst();
                if (!mesmaTaxa(l, p)) return Double.NaN;
                return dentro(percentualDoPl(p).subtract(l.percentualPl()).abs(), meiaUnidade(l.percentualPl()));
            }, "mesma taxa e |%PL impresso − R$ CDA ÷ PL| ≤ meia unidade da última casa do %PL");

            pares.sort(Comparator.comparingInt((Par p) -> p.linhas().getFirst().ordem()));
            return new ResultadoConciliacao(cda.competencia(), t, pares, sobrasDoRelatorio(), sobrasDaCda(), caixa,
                    divergencias());
        }

        // ------------------------------------------------------------------ etapas

        /** Linhas (uma, ou várias somadas) que disputam as posições numa mesma atribuição. */
        private record Unidade(Etapa etapa, List<Linha> linhas, String regra) {}

        /** Uma atribuição ótima já resolvida, antes de virar pares. */
        private record Solucao(List<Unidade> unidades, List<PosicaoCda> posicoes, double[][] custo, int[] atribuicao,
                               BigDecimal valor, double custoTotal) {}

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
                long porUnidade = s.posicoes().stream().filter(p -> !Double.isNaN(regra.erro(unidade.linhas(), p))).count();
                long porPosicao = disputa.stream().filter(u -> !Double.isNaN(regra.erro(u.linhas(), posicao))).count();
                int candidatos = (int) Math.max(porUnidade, porPosicao);
                pares.add(new Par(unidade.etapa(), unidade.linhas(), posicao,
                        evidencia(unidade.linhas(), posicao, s.custo()[i][j], unidade.regra()), candidatos,
                        Confianca.deCandidatos(candidatos)));
                livresRel.removeAll(unidade.linhas());
                livresCda.remove(posicao);
            }
        }

        private void casar(Etapa etapa, List<List<Linha>> grupos, List<PosicaoCda> posicoes, Regra regra, String descricao) {
            var unidades = grupos.stream().map(g -> new Unidade(etapa, g, descricao)).toList();
            registrar(resolver(unidades, posicoes, regra), unidades, regra);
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
            linhas.forEach(l -> porDevedor.computeIfAbsent(l.devedor().orElseThrow(), k -> new ArrayList<>()).add(l));

            var individual = "|R$ relatório − R$ CDA| ≤ " + percentualDe(t.cotaRelativa()) + " do valor do relatório";
            var somada = "mesmo devedor; |soma das linhas − R$ CDA| ≤ " + percentualDe(t.cotaRelativa()) + " da soma";
            Regra regra = (ls, p) -> dentro(relativa(soma(ls), p), t.cotaRelativa());

            // opções de cada devedor com 2+ linhas: nenhuma soma, ou um subconjunto de 2+ linhas somado. Um
            // subconjunto cuja soma não cabe em nenhuma cota não entra: só deixaria as linhas dele sem par.
            var opcoes = new ArrayList<List<List<Linha>>>();
            long combinacoes = 1;
            for (var doDevedor : porDevedor.values()) {
                if (doDevedor.size() < 2) continue;
                if (doDevedor.size() > MAX_LINHAS_POR_DEVEDOR)
                    throw new IllegalStateException(doDevedor.size() + " linhas de cota para " + doDevedor.getFirst().devedor()
                            .orElseThrow() + ": acima de " + MAX_LINHAS_POR_DEVEDOR + ", as somas não são enumeradas");
                var deste = new ArrayList<List<Linha>>();
                deste.add(List.of());
                for (int mascara = 1; mascara < (1 << doDevedor.size()); mascara++) {
                    if (Integer.bitCount(mascara) < 2) continue;
                    var subconjunto = new ArrayList<Linha>();
                    for (int b = 0; b < doDevedor.size(); b++) if ((mascara & (1 << b)) != 0) subconjunto.add(doDevedor.get(b));
                    if (posicoes.stream().anyMatch(p -> !Double.isNaN(regra.erro(subconjunto, p))))
                        deste.add(List.copyOf(subconjunto));
                }
                if (deste.size() == 1) continue;
                opcoes.add(deste);
                combinacoes *= deste.size();
                if (combinacoes > MAX_COMBINACOES)
                    throw new IllegalStateException("mais de " + MAX_COMBINACOES + " formas de somar as linhas de cota");
            }

            var disputa = new ArrayList<Unidade>(); // toda unidade possível, para medir a ambiguidade
            linhas.forEach(l -> disputa.add(new Unidade(Etapa.COTA_VALOR_RELATIVO, List.of(l), individual)));
            opcoes.forEach(o -> o.stream().filter(g -> !g.isEmpty())
                    .forEach(g -> disputa.add(new Unidade(Etapa.SOMA_DE_LINHAS, g, somada))));

            Solucao melhor = null;
            var escolha = new int[opcoes.size()];
            while (true) {
                var somadas = new ArrayList<List<Linha>>();
                for (int k = 0; k < opcoes.size(); k++)
                    if (!opcoes.get(k).get(escolha[k]).isEmpty()) somadas.add(opcoes.get(k).get(escolha[k]));
                var unidades = new ArrayList<Unidade>();
                for (var l : linhas)
                    if (somadas.stream().noneMatch(g -> g.contains(l)))
                        unidades.add(new Unidade(Etapa.COTA_VALOR_RELATIVO, List.of(l), individual));
                somadas.forEach(g -> unidades.add(new Unidade(Etapa.SOMA_DE_LINHAS, g, somada)));
                var s = resolver(unidades, posicoes, regra);
                if (melhor == null || s.valor().compareTo(melhor.valor()) > 0
                        || (s.valor().compareTo(melhor.valor()) == 0 && s.custoTotal() < melhor.custoTotal() - 1e-9))
                    melhor = s;
                int k = 0; // próxima combinação (contador de base variável)
                while (k < opcoes.size() && ++escolha[k] == opcoes.get(k).size()) escolha[k++] = 0;
                if (k == opcoes.size()) break;
            }
            registrar(melhor, disputa, regra);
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
            return grupos.values().stream().filter(g -> g.size() >= 2).map(List::copyOf).toList();
        }

        // ------------------------------------------------------------------ regras

        private boolean credito(Linha l) {
            return l.tipo().filter(TIPOS_DE_CREDITO::contains).isPresent();
        }

        private boolean cota(Linha l) {
            return l.tipo().filter(TIPO_COTA::equals).isPresent();
        }

        /** Título de crédito: codificado, ou com descrição livre e emissor declarado (CRA pré, CRI isento). */
        private boolean credito(PosicaoCda p) {
            return p instanceof PosicaoCda.CreditoPrivado
                    || (p instanceof PosicaoCda.OutroAtivo o && o.natureza() == PosicaoCda.Natureza.ATIVO
                    && o.emissor().isPresent());
        }

        private boolean cota(PosicaoCda p) {
            return p instanceof PosicaoCda.CotaDeFundo;
        }

        private static boolean mesmaTaxa(Linha l, PosicaoCda p) {
            var r = Taxa.doRelatorio(l);
            var c = Taxa.daCda(p);
            return r.isPresent() && c.isPresent() && r.get().mesma(c.get());
        }

        /** Erro ÷ tolerância se couber; NaN se não couber. */
        private static double dentro(BigDecimal erro, BigDecimal tolerancia) {
            if (erro.compareTo(tolerancia) > 0) return Double.NaN;
            return tolerancia.signum() == 0 ? 0 : erro.divide(tolerancia, MathContext.DECIMAL64).doubleValue();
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
            return new Evidencia(soma(linhas), milhoes(p), pct, percentualDoPl(p).setScale(4, RoundingMode.HALF_UP),
                    Taxa.doRelatorio(linhas.getFirst()), Taxa.daCda(p), erro, regra);
        }

        // ------------------------------------------------------------------ sobras

        private List<SobraRelatorio> sobrasDoRelatorio() {
            var sobras = new ArrayList<SobraRelatorio>();
            for (var l : livresRel) {
                if (!credito(l) && !cota(l)) {
                    sobras.add(new SobraRelatorio(l, MotivoSobraRelatorio.TIPO_NAO_RECONHECIDO,
                            "tipo informado \"" + l.tipoInformado() + "\" fora dos tipos conhecidos; não há regra para ligá-lo"));
                    continue;
                }
                sobras.add(new SobraRelatorio(l, MotivoSobraRelatorio.SEM_POSICAO_NAS_TOLERANCIAS,
                        "nenhuma posição da CDA coube nas regras das cinco etapas; " + maisProxima(l)));
            }
            return sobras;
        }

        /** Só informação para quem audita: a posição mais próxima, de mesma taxa se houver. Não vira par. */
        private String maisProxima(Linha l) {
            var mesmaClasse = cda.posicoes().stream().filter(p -> cota(l) ? cota(p) : credito(p)).toList();
            var deMesmaTaxa = mesmaClasse.stream().filter(p -> mesmaTaxa(l, p)).toList();
            var base = deMesmaTaxa.isEmpty() ? mesmaClasse : deMesmaTaxa;
            return base.stream().min(Comparator.comparing((PosicaoCda p) -> diferenca(l.valorMilhoes(), p).abs())
                            .thenComparingInt(PosicaoCda::ordem))
                    .map(p -> "a posição " + (deMesmaTaxa.isEmpty() ? "" : "de mesma taxa ") + "mais próxima em valor é "
                            + descrever(p) + " (diferença de " + Formato.milhoes(diferenca(l.valorMilhoes(), p)
                            .setScale(2, RoundingMode.HALF_UP)) + "; " + situacao(p) + ")")
                    .orElse("a CDA não tem posição dessa classe");
        }

        private String situacao(PosicaoCda p) {
            return pares.stream().filter(par -> par.posicao() == p).findFirst()
                    .map(par -> "já ligada na etapa " + par.etapa().numero + " a " + nomes(par.linhas()))
                    .orElse("livre");
        }

        private List<SobraCda> sobrasDaCda() {
            var sobras = new ArrayList<SobraCda>();
            for (var p : foraDoEscopo)
                sobras.add(new SobraCda(p, MotivoSobraCda.CAIXA_E_EQUIVALENTES,
                        "título público, saldo ou derivativo: o relatório agrega esses itens nas linhas de caixa"));
            for (var p : livresCda) {
                var caixaIgual = caixa.stream()
                        .filter(l -> diferenca(l.valorMilhoes(), p).abs().compareTo(meiaUnidade(l.valorMilhoes())) <= 0)
                        .findFirst();
                if (caixaIgual.isPresent()) {
                    var l = caixaIgual.get();
                    sobras.add(new SobraCda(p, MotivoSobraCda.CORRESPONDE_A_LINHA_DE_CAIXA,
                            "o valor bate com a linha de caixa \"" + l.setor() + "\" (" + Formato.milhoes(l.valorMilhoes())
                                    + "), que fica fora da conciliação"));
                } else {
                    sobras.add(new SobraCda(p, MotivoSobraCda.SEM_LINHA_NAS_TOLERANCIAS,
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
                if (e.taxaRelatorio().isPresent() && e.taxaCda().isPresent() && !e.taxaRelatorio().get().mesma(e.taxaCda().get()))
                    livro.add(new Divergencia(TipoDivergencia.TAXA_DIVERGE, par.linhas(), Optional.of(p),
                            "taxa " + e.taxaRelatorio().get().informado() + " para " + nomes(par.linhas()),
                            "taxa " + e.taxaCda().get().informado() + " em " + descrever(p)));
                if (par.etapa() == Etapa.SOMA_DE_LINHAS)
                    livro.add(new Divergencia(TipoDivergencia.LINHAS_SOMADAS, par.linhas(), Optional.of(p),
                            nomes(par.linhas()) + " em " + par.linhas().size() + " linhas ("
                                    + String.join(" + ", par.linhas().stream().map(l -> Formato.milhoes(l.valorMilhoes())).toList())
                                    + " = " + Formato.milhoes(e.valorRelatorioMilhoes()) + ")",
                            "uma posição, " + descrever(p) + ", de " + Formato.reaisEmMilhoes(p.valor())));
                var arredondamento = par.linhas().stream().map(l -> meiaUnidade(l.valorMilhoes()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                if (e.diferencaMilhoes().abs().compareTo(arredondamento) > 0)
                    livro.add(new Divergencia(TipoDivergencia.VALOR_DIVERGE, par.linhas(), Optional.of(p),
                            Formato.milhoes(e.valorRelatorioMilhoes()) + " para " + nomes(par.linhas()),
                            Formato.reaisEmMilhoes(p.valor()) + " em " + descrever(p) + " (diferença de "
                                    + Formato.milhoes(e.diferencaMilhoes().setScale(2, RoundingMode.HALF_UP)) + ")"));
            }
            var total = relatorio.totalMilhoes();
            if (total.signum() > 0) {
                // só linhas com devedor: o caixa fica fora da conciliação também aqui (a própria extração já confere
                // o %PL de todas as linhas, em RelatorioGerencial.verificar)
                var linhas = relatorio.linhas().stream().filter(l -> l.devedor().isPresent())
                        .sorted(Comparator.comparingInt(Linha::ordem)).toList();
                for (var l : linhas) {
                    var calculado = l.valorMilhoes().multiply(CEM).divide(total, MathContext.DECIMAL64);
                    var tolerancia = meiaUnidade(l.percentualPl())
                            .add(meiaUnidade(l.valorMilhoes()).multiply(CEM).divide(total, MathContext.DECIMAL64));
                    if (calculado.subtract(l.percentualPl()).abs().compareTo(tolerancia) <= 0) continue;
                    var par = pares.stream().filter(x -> x.linhas().contains(l)).findFirst();
                    livro.add(new Divergencia(TipoDivergencia.PERCENTUAL_INCOERENTE, List.of(l), par.map(Par::posicao),
                            Formato.milhoes(l.valorMilhoes()) + " e " + Formato.percentual(l.percentualPl()) + " do PL para "
                                    + l.devedor().orElse(l.setor()) + " (" + Formato.milhoes(l.valorMilhoes()) + " são "
                                    + Formato.percentual(calculado, 2) + " do total de " + Formato.milhoes(total) + ")",
                            par.map(x -> Formato.reaisEmMilhoes(x.posicao().valor()) + ", "
                                            + Formato.percentual(percentualDoPl(x.posicao()), 2) + " do PL, em "
                                            + descrever(x.posicao()))
                                    .orElse("nenhuma posição ligada a esta linha")));
                }
            }
            return livro;
        }

        // ------------------------------------------------------------------ redação

        private static String nomes(List<Linha> linhas) {
            return linhas.stream().map(l -> l.devedor().orElse(l.setor())).distinct()
                    .reduce((a, b) -> a + " / " + b).orElse("") + " (linha " + String.join(", ",
                    linhas.stream().map(l -> String.valueOf(l.ordem())).toList()) + ")";
        }

    }
}
