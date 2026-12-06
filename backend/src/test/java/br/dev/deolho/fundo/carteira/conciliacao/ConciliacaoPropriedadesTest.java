package br.dev.deolho.fundo.carteira.conciliacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.Etapa;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import net.jqwik.api.*;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.statistics.Statistics;

/**
 * Invariantes da conciliação conferidas em carteiras geradas: cada uma com créditos e cotas de valores, taxas e
 * tamanhos variados, posições que só existem num dos lados, taxas que divergem entre as fontes, cotas avaliadas
 * com diferença de até 4% e linhas abertas em até três tranches. Quando uma invariante falha, o jqwik reduz a
 * carteira até o menor exemplo que ainda falha.
 */
class ConciliacaoPropriedadesTest {
    private final MotorConciliacao motor = new MotorConciliacao();

    enum Presenca {
        AMBOS,
        SO_CDA,
        SO_RELATORIO
    }

    /**
     * Um ativo da carteira gerada.
     *
     * @param valorMil     valor na CDA, em R$ mil
     * @param spread       spread em centésimos de ponto (450 = CDI + 4,50%)
     * @param tranches     em quantas linhas o relatório abre o ativo
     * @param ruidoPorMil  diferença entre o valor do relatório e o da CDA (só cotas)
     * @param taxaDiverge  o relatório informa outra taxa (só créditos)
     */
    record Ativo(
            boolean cota,
            int valorMil,
            int spread,
            int tranches,
            int ruidoPorMil,
            boolean taxaDiverge,
            Presenca presenca) {}

    record Documentos(CarteiraCda cda, RelatorioGerencial relatorio) {}

    @Provide
    Arbitrary<List<Ativo>> carteiras() {
        return Combinators.combine(
                        Arbitraries.of(true, false),
                        Arbitraries.integers().between(500, 90_000),
                        Arbitraries.integers().between(20, 160).map(x -> x * 5),
                        Arbitraries.frequency(Tuple.of(6, 1), Tuple.of(2, 2), Tuple.of(1, 3)),
                        Arbitraries.integers().between(-40, 40),
                        Arbitraries.frequency(Tuple.of(5, false), Tuple.of(1, true)),
                        Arbitraries.frequency(
                                Tuple.of(8, Presenca.AMBOS),
                                Tuple.of(1, Presenca.SO_CDA),
                                Tuple.of(1, Presenca.SO_RELATORIO)))
                .as(Ativo::new)
                .list()
                .ofMinSize(1)
                .ofMaxSize(30)
                .filter(ConciliacaoPropriedadesTest::dentroDoTetoDeCombinacoes);
    }

    /**
     * O motor recusa, de propósito, carteiras com mais de {@link MotorConciliacao#MAX_COMBINACOES} formas de somar as
     * linhas de cota (docs/conciliacao.md): é a pré-condição dele, não um defeito. Nos relatórios reais são algumas
     * dezenas; sem este filtro, o gerador sorteava de vez em quando sete ou mais devedores de cota com três tranches
     * e o teste falhava sem mudança de código. O limite usado aqui é o pior caso (todo subconjunto de duas linhas ou
     * mais conta, mesmo os que o motor descarta por não caberem em cota nenhuma), então nenhuma carteira aceita
     * chega ao teto.
     */
    static boolean dentroDoTetoDeCombinacoes(List<Ativo> ativos) {
        long combinacoes = 1;
        for (var a : ativos) {
            if (!a.cota() || a.presenca() == Presenca.SO_CDA || a.tranches() < 2) continue;
            int n = a.tranches();
            combinacoes *= (1L << n) - n; // nenhuma soma, ou um subconjunto de 2+ linhas
            if (combinacoes > MotorConciliacao.MAX_COMBINACOES) return false;
        }
        return true;
    }

    static Documentos montar(List<Ativo> ativos) {
        return montar(ativos, i -> i, java.time.YearMonth.of(2026, 9));
    }

    /**
     * @param devedor qual índice dá nome ao devedor do ativo {@code i} ("Devedor " + devedor(i)); permutar troca os
     *                nomes entre os ativos, e é assim que se monta um histórico que contradiz a carteira
     */
    static Documentos montar(
            List<Ativo> ativos, java.util.function.IntUnaryOperator devedor, java.time.YearMonth competencia) {
        return montarComNomes(ativos, i -> "Devedor " + devedor.applyAsInt(i), competencia);
    }

    /** Como {@link #montar(List, java.util.function.IntUnaryOperator, java.time.YearMonth)}, com o nome inteiro de cada devedor. */
    static Documentos montarComNomes(
            List<Ativo> ativos, java.util.function.IntFunction<String> devedor, java.time.YearMonth competencia) {
        var c = new Cenario().em(competencia);
        for (int i = 0; i < ativos.size(); i++) {
            var a = ativos.get(i);
            if (a.presenca() == Presenca.SO_RELATORIO) continue;
            var valor = String.valueOf(a.valorMil() * 1000L + i); // + i: nenhum valor exatamente igual a outro
            if (a.cota()) c.cota(String.format("%014d", i + 1), valor);
            else c.cra(taxa(a.spread(), false), valor);
        }
        for (int i = 0; i < ativos.size(); i++) {
            var a = ativos.get(i);
            if (a.presenca() == Presenca.SO_CDA) continue;
            var valor = BigDecimal.valueOf(a.valorMil() * 1000L + i).movePointLeft(6);
            if (a.cota())
                valor = valor.multiply(BigDecimal.valueOf(1000 + a.ruidoPorMil()))
                        .movePointLeft(3);
            for (var parte : tranches(valor, a.tranches()))
                c.linha(
                        devedor.apply(i),
                        a.cota() ? "FIAGRO" : "CRA",
                        taxa(a.spread(), a.taxaDiverge()),
                        parte.toPlainString());
        }
        return new Documentos(c.cda(), c.relatorio());
    }

    /** Divide o valor em partes iguais e arredonda cada uma como o relatório imprime (uma casa). */
    static List<BigDecimal> tranches(BigDecimal valor, int n) {
        var partes = new ArrayList<BigDecimal>();
        var resto = valor;
        for (int k = n; k > 1; k--) {
            var parte = valor.divide(BigDecimal.valueOf(n), 6, RoundingMode.HALF_UP);
            partes.add(parte);
            resto = resto.subtract(parte);
        }
        partes.add(resto);
        return partes.stream().map(p -> p.setScale(1, RoundingMode.HALF_UP)).toList();
    }

    private static String taxa(int spread, boolean diverge) {
        return BigDecimal.valueOf(spread + (diverge ? 50 : 0), 2).toPlainString();
    }

    @Property(tries = 300)
    void permutarLinhasEPosicoesNaoMudaOResultado(@ForAll("carteiras") List<Ativo> ativos, @ForAll Random aleatorio) {
        var d = montar(ativos);
        var linhas = new ArrayList<>(d.relatorio().linhas());
        var posicoes = new ArrayList<>(d.cda().posicoes());
        Collections.shuffle(linhas, aleatorio);
        Collections.shuffle(posicoes, aleatorio);
        var rel = d.relatorio();
        var cda = d.cda();
        var permutado = motor.conciliar(
                new CarteiraCda(cda.cnpjFundo(), cda.competencia(), cda.geradoEm(), cda.patrimonioLiquido(), posicoes),
                new RelatorioGerencial(
                        rel.perfil(), linhas, rel.totalMilhoes(), rel.origemTotal(), rel.linhasIncompletas()));
        assertThat(permutado).isEqualTo(motor.conciliar(cda, rel));
    }

    @Property(tries = 300)
    void nenhumaPosicaoNemLinhaEhUsadaDuasVezes(@ForAll("carteiras") List<Ativo> ativos) {
        var d = montar(ativos);
        var r = motor.conciliar(d.cda(), d.relatorio());
        var posicoes = new HashSet<Integer>();
        var linhas = new HashSet<Integer>();
        for (var p : r.pares()) {
            assertThat(posicoes.add(p.posicao().ordem()))
                    .as("posição %s usada duas vezes", p.posicao().caminho())
                    .isTrue();
            p.linhas().forEach(l -> assertThat(linhas.add(l.ordem()))
                    .as("linha %d usada duas vezes", l.ordem())
                    .isTrue());
        }
        // e tudo aparece em algum lugar: par, sobra ou caixa
        r.sobrasRelatorio()
                .forEach(s -> assertThat(linhas.add(s.linha().ordem())).isTrue());
        r.linhasDeCaixa().forEach(l -> assertThat(linhas.add(l.ordem())).isTrue());
        r.sobrasCda().forEach(s -> assertThat(posicoes.add(s.posicao().ordem())).isTrue());
        assertThat(linhas).hasSize(d.relatorio().linhas().size());
        assertThat(posicoes).hasSize(d.cda().posicoes().size());
    }

    @Property(tries = 300)
    void aSomaConciliadaNuncaPassaDoTotal(@ForAll("carteiras") List<Ativo> ativos) {
        var d = montar(ativos);
        var r = motor.conciliar(d.cda(), d.relatorio());
        var comDevedor = d.relatorio().linhas().stream()
                .filter(l -> l.devedor().isPresent())
                .map(Linha::valorMilhoes)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(r.valorConciliavelMilhoes()).isEqualByComparingTo(comDevedor);
        assertThat(r.valorConciliadoMilhoes()).isLessThanOrEqualTo(r.valorConciliavelMilhoes());
        assertThat(r.fracaoConciliada()).isBetween(BigDecimal.ZERO, BigDecimal.ONE);
        r.pares().forEach(p -> assertThat(p.evidencia().erroNormalizado()).isBetween(0.0, 1.0));
    }

    @Property(tries = 300)
    void dividirUmaPosicaoEmTranchesEhRecompostoPelaEtapa4(
            @ForAll boolean cota,
            @ForAll @IntRange(min = 2, max = 4) int partes,
            @ForAll @IntRange(min = 5_000, max = 60_000) int valorMil,
            @ForAll @IntRange(min = 20, max = 160) int spread,
            @ForAll("fundo") List<Ativo> fundo) {
        // o fundo da carteira fica entre R$ 100 e 300 mi, longe da posição dividida (R$ 5 a 60 mi)
        var ativos = new ArrayList<>(fundo);
        ativos.add(new Ativo(cota, valorMil, spread * 5, partes, 0, false, Presenca.AMBOS));
        var d = montar(ativos);
        var dividida = d.cda().posicoes().getLast();
        var tranchesDaPosicao = d.relatorio().linhas().stream()
                .filter(l -> l.devedor().orElseThrow().equals("Devedor " + (ativos.size() - 1)))
                .toList();

        var r = motor.conciliar(d.cda(), d.relatorio());

        assertThat(r.pares())
                .filteredOn(p -> p.posicao().equals(dividida))
                .singleElement()
                .satisfies(p -> {
                    assertThat(p.etapa()).isEqualTo(Etapa.SOMA_DE_LINHAS);
                    assertThat(p.linhas()).containsExactlyElementsOf(tranchesDaPosicao);
                });
    }

    @Provide
    Arbitrary<List<Ativo>> fundo() {
        return Combinators.combine(
                        Arbitraries.of(true, false),
                        Arbitraries.integers().between(100_000, 300_000),
                        Arbitraries.integers().between(20, 160).map(x -> x * 5),
                        Arbitraries.integers().between(-40, 40))
                .as((cota, valor, spread, ruido) -> new Ativo(cota, valor, spread, 1, ruido, false, Presenca.AMBOS))
                .list()
                .ofMaxSize(15);
    }

    // ------------------------------------------------------------------ ligação entre trimestres

    /** Carteiras apertadas: valores entre R$ 15,0 e 15,4 mi, para que muitas atribuições empatem dentro da tolerância. */
    @Provide
    Arbitrary<List<Ativo>> apertadas() {
        return Combinators.combine(
                        Arbitraries.frequency(Tuple.of(3, true), Tuple.of(1, false)),
                        Arbitraries.integers().between(15_000, 15_400),
                        Arbitraries.integers().between(20, 24).map(x -> x * 5),
                        Arbitraries.frequency(Tuple.of(8, 1), Tuple.of(1, 2)),
                        Arbitraries.integers().between(-10, 10),
                        Arbitraries.of(false),
                        Arbitraries.frequency(
                                Tuple.of(10, Presenca.AMBOS),
                                Tuple.of(1, Presenca.SO_CDA),
                                Tuple.of(1, Presenca.SO_RELATORIO)))
                .as(Ativo::new)
                .list()
                .ofMinSize(2)
                .ofMaxSize(12);
    }

    private static String chave(ResultadoConciliacao.Par p) {
        return p.linhas().stream().map(l -> String.valueOf(l.ordem())).toList() + "→"
                + p.posicao().ordem();
    }

    @Property(tries = 300)
    void comHistoricoVazioOResultadoEhIdenticoAoAtual(@ForAll("carteiras") List<Ativo> ativos) {
        var d = montar(ativos);
        var atual = motor.conciliar(d.cda(), d.relatorio());
        assertThat(motor.conciliar(d.cda(), d.relatorio(), HistoricoDePares.vazio()))
                .isEqualTo(atual);
        assertThat(motor.conciliar(d.cda(), d.relatorio(), Tolerancias.CALIBRADAS, HistoricoDePares.vazio()))
                .isEqualTo(atual);
        assertThat(atual.pares()).allSatisfy(p -> {
            assertThat(p.historico()).isEqualTo(ResultadoConciliacao.ConcordanciaHistorico.SEM_HISTORICO);
            assertThat(p.confianca()).isEqualTo(ResultadoConciliacao.Confianca.deCandidatos(p.candidatos()));
        });
    }

    @Property(tries = 300)
    void historicoSemRelacaoComACarteiraNaoMudaNada(
            @ForAll("carteiras") List<Ativo> ativos, @ForAll("carteiras") List<Ativo> outra) {
        // outro fundo no trimestre anterior: devedores e CNPJs de cota que não existem nesta carteira
        var anterior = montar(outra, i -> 1000 + i, java.time.YearMonth.of(2026, 6));
        var cotasDeOutroFundo = new ArrayList<PosicaoCda>();
        for (var p : anterior.cda().posicoes())
            cotasDeOutroFundo.add(
                    p instanceof PosicaoCda.CotaDeFundo c
                            ? new PosicaoCda.CotaDeFundo(
                                    c.ordem(), c.caminho(), "9" + c.cnpjFundo().substring(1), c.valor(), c.aplicacao())
                            : p);
        var cdaAnterior = anterior.cda();
        var historico = HistoricoDePares.vazio()
                .com(motor.conciliar(
                        new CarteiraCda(
                                cdaAnterior.cnpjFundo(),
                                cdaAnterior.competencia(),
                                cdaAnterior.geradoEm(),
                                cdaAnterior.patrimonioLiquido(),
                                cotasDeOutroFundo),
                        anterior.relatorio()));
        var d = montar(ativos);
        var sem = motor.conciliar(d.cda(), d.relatorio());
        var com = motor.conciliar(d.cda(), d.relatorio(), historico);
        // os créditos sintéticos têm todos o mesmo emissor e vencimento: um título "concorda" com o anterior de outro
        // devedor e pode virar nome trocado; pares, valor e as divergências entre as fontes não mudam
        assertThat(com.pares().stream().map(ConciliacaoPropriedadesTest::chave).toList())
                .isEqualTo(sem.pares().stream()
                        .map(ConciliacaoPropriedadesTest::chave)
                        .toList());
        assertThat(com.divergencias().stream()
                        .filter(x -> x.tipo() != ResultadoConciliacao.TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES)
                        .toList())
                .isEqualTo(sem.divergencias());
    }

    @Property(tries = 500)
    void oHistoricoNuncaReduzOValorConciliado(@ForAll("apertadas") List<Ativo> ativos, @ForAll Random aleatorio) {
        // histórico que embaralha os nomes dos devedores entre os ativos: contradiz a carteira de propósito
        var permutacao = new ArrayList<Integer>();
        for (int i = 0; i < ativos.size(); i++) permutacao.add(i);
        Collections.shuffle(permutacao, aleatorio);
        var anterior = montar(ativos, permutacao::get, java.time.YearMonth.of(2026, 6));
        var historico = HistoricoDePares.vazio().com(motor.conciliar(anterior.cda(), anterior.relatorio()));
        var d = montar(ativos);

        var sem = motor.conciliar(d.cda(), d.relatorio());
        var com = motor.conciliar(d.cda(), d.relatorio(), historico);

        assertThat(com.valorConciliadoMilhoes()).isGreaterThanOrEqualTo(sem.valorConciliadoMilhoes());
        // mais forte: as mesmas linhas e as mesmas posições ficam ligadas, cada par na mesma etapa
        assertThat(com.pares().stream()
                        .map(p -> p.linhas().stream().map(Linha::ordem).toList() + " " + p.etapa())
                        .sorted()
                        .toList())
                .isEqualTo(sem.pares().stream()
                        .map(p -> p.linhas().stream().map(Linha::ordem).toList() + " " + p.etapa())
                        .sorted()
                        .toList());
        assertThat(com.pares().stream().map(p -> p.posicao().ordem()).sorted().toList())
                .isEqualTo(sem.pares().stream()
                        .map(p -> p.posicao().ordem())
                        .sorted()
                        .toList());
        com.pares().forEach(p -> assertThat(p.evidencia().erroNormalizado()).isBetween(0.0, 1.0));
        // todo par que mudou está no livro, para auditoria
        var antes = new HashSet<>(
                sem.pares().stream().map(ConciliacaoPropriedadesTest::chave).toList());
        long mudaram =
                com.pares().stream().filter(p -> !antes.contains(chave(p))).count();
        assertThat(com.divergencias().stream()
                        .filter(x -> x.tipo() == ResultadoConciliacao.TipoDivergencia.PAR_MUDOU_POR_DESEMPATE_HISTORICO)
                        .count())
                .isEqualTo(mudaram);
        Statistics.label("pares mudados pelo histórico").collect(mudaram > 0);
    }

    /** Só cotas, cada uma de um fundo (CNPJ) diferente: o identificador estável de cada posição é único. */
    private static List<Ativo> soCotas(List<Ativo> ativos) {
        return ativos.stream()
                .map(a -> new Ativo(true, a.valorMil(), a.spread(), 1, a.ruidoPorMil(), false, Presenca.AMBOS))
                .toList();
    }

    @Property(tries = 300)
    void renomearDevedoresGeraNomeTrocadoExatamenteOndeAPosicaoMudouDeNome(
            @ForAll("carteiras") List<Ativo> ativos, @ForAll Random aleatorio) {
        var cotas = soCotas(ativos);
        var renomeados = new HashSet<Integer>();
        for (int i = 0; i < cotas.size(); i++) if (aleatorio.nextBoolean()) renomeados.add(i);
        var jun = montarComNomes(cotas, i -> "Devedor " + i, java.time.YearMonth.of(2026, 6));
        var set = montarComNomes(
                cotas, i -> renomeados.contains(i) ? "Novo " + i : "Devedor " + i, java.time.YearMonth.of(2026, 9));
        var anterior = motor.conciliar(jun.cda(), jun.relatorio());

        var r = motor.conciliar(
                set.cda(), set.relatorio(), HistoricoDePares.vazio().com(anterior));

        // oráculo independente do histórico: o par de jun/2026 com o mesmo fundo investido, se houver
        var nomeEmJunho = new HashMap<String, String>();
        anterior.pares()
                .forEach(p -> nomeEmJunho.put(
                        ((PosicaoCda.CotaDeFundo) p.posicao()).cnpjFundo(),
                        p.linhas().getFirst().devedor().orElseThrow()));
        record Troca(String antes, String agora) {}
        var esperadas = new ArrayList<Troca>();
        for (var p : r.pares()) {
            var antes = nomeEmJunho.get(((PosicaoCda.CotaDeFundo) p.posicao()).cnpjFundo());
            var agora = p.linhas().getFirst().devedor().orElseThrow();
            if (antes != null && !antes.equals(agora)) esperadas.add(new Troca(antes, agora));
        }
        var nomesTrocados = r.divergencias().stream()
                .filter(x -> x.tipo() == ResultadoConciliacao.TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES)
                .toList();
        assertThat(nomesTrocados).hasSameSizeAs(esperadas);
        for (var t : esperadas)
            assertThat(nomesTrocados).anySatisfy(d -> assertThat(d.redacao())
                    .startsWith("em jun/2026 o relatório chama de " + t.antes() + " (linha ")
                    .contains("; em set/2026, de " + t.agora() + " (linha "));
        // a divergência só lê o resultado: as mesmas linhas e posições ficam ligadas, com ou sem os nomes trocados
        assertThat(r.pares().stream()
                        .map(p -> p.linhas().stream().map(Linha::ordem).toList() + "→"
                                + p.posicao().ordem())
                        .sorted()
                        .toList())
                .isEqualTo(motor.conciliar(set.cda(), set.relatorio()).pares().stream()
                        .map(p -> p.linhas().stream().map(Linha::ordem).toList() + "→"
                                + p.posicao().ordem())
                        .sorted()
                        .toList());
        Statistics.label("nomes trocados").collect(nomesTrocados.isEmpty() ? "nenhum" : "algum");
    }

    @Property(tries = 200)
    void outraGrafiaDoMesmoNomeNaoEhNomeTrocado(@ForAll("carteiras") List<Ativo> ativos) {
        var cotas = soCotas(ativos);
        var jun = montarComNomes(cotas, i -> "Devedor Agrícola " + i, java.time.YearMonth.of(2026, 6));
        var set = montarComNomes(cotas, i -> "DEVEDOR  AGRICOLA-" + i, java.time.YearMonth.of(2026, 9));
        var r = motor.conciliar(
                set.cda(), set.relatorio(), HistoricoDePares.vazio().com(motor.conciliar(jun.cda(), jun.relatorio())));
        assertThat(r.divergencias())
                .noneMatch(x -> x.tipo() == ResultadoConciliacao.TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES);
    }

    @Example
    void umaCarteiraSemNadaEmComum() {
        var d = montar(List.of(
                new Ativo(false, 10_000, 400, 1, 0, false, Presenca.SO_CDA),
                new Ativo(true, 20_000, 400, 1, 0, false, Presenca.SO_RELATORIO)));
        var r = motor.conciliar(d.cda(), d.relatorio());
        assertThat(r.pares()).isEmpty();
        assertThat(r.sobrasRelatorio()).hasSize(1);
        assertThat(r.sobrasCda()).extracting(s -> s.posicao()).allMatch(PosicaoCda.CreditoPrivado.class::isInstance);
    }
}
