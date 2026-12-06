package br.dev.deolho.fundo.carteira.fii;

import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.Classe;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.Deslocamento;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.Grupo;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.LoteSemLinha;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.MotivoLoteSemLinha;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.Reparticao;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.Tranche;
import java.math.BigDecimal;
import java.math.MathContext;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Liga as linhas da tabela de carteira do relatório gerencial aos lotes do informe trimestral de FII pelo código do
 * título, e diz como ler cada diferença de valor. Desenho e evidências em {@code docs/fiis-de-papel.md}.
 *
 * <ol>
 *   <li><b>Ligação pelo código.</b> Um código com uma linha no relatório recebe todos os lotes do informe com o mesmo
 *       código, somados (o fundo compra o mesmo título em momentos diferentes).</li>
 *   <li><b>Tranches de mesmo código.</b> Quando o relatório traz o código em várias linhas (sênior em CDI e outra
 *       tranche em IPCA, por exemplo), os lotes são repartidos: cada lote vai para exatamente uma linha, e fica a
 *       repartição que fecha mais linhas dentro do arredondamento e, empatando, a de menor diferença total (linha sem
 *       lote conta o valor inteiro). Linha que não recebe lote fica marcada; a repartição escolhida é a melhor
 *       disponível, não uma afirmação de que o lote é daquela tranche quando a diferença não fecha. Acima do teto de
 *       combinações, o grupo é comparado só pela soma, com o motivo: sem exceção e sem corte silencioso.</li>
 *   <li><b>Deslocamento comum.</b> Se muitas posições do documento têm a mesma razão relatório ÷ informe (pequena,
 *       perto de 1), a diferença é de data de cálculo entre as fontes; essas posições não viram divergência.</li>
 *   <li><b>Repartição entre códigos.</b> Códigos do mesmo devedor que divergem sozinhos, mas cuja soma bate.</li>
 *   <li>O resto <b>diverge</b>, com os dois valores. Nenhuma etapa escolhe um dos lados.</li>
 * </ol>
 *
 * <p>Tolerância de "igual": meia unidade da última casa impressa no relatório (o informe vem em reais, sem
 * arredondamento relevante). Não é parâmetro: sai do documento.
 */
public final class ConciliacaoPorCodigo {

    /**
     * @param faixaDeslocamento  quanto uma posição pode se afastar da razão mediana, em fração do valor do informe,
     *                           além do arredondamento
     * @param limiteRazao        só razões a no máximo esta distância de 1 entram na medida do deslocamento (uma
     *                           divergência grande não puxa a mediana)
     * @param minimoPosicoes     posições necessárias para afirmar um deslocamento comum
     * @param fracaoMinima       e a fração mínima das tranches com lote que elas representam
     * @param tetoCombinacoes    máximo de repartições testadas por código (linhas ^ lotes)
     */
    public record Parametros(
            BigDecimal faixaDeslocamento,
            BigDecimal limiteRazao,
            int minimoPosicoes,
            BigDecimal fracaoMinima,
            int tetoCombinacoes) {

        /**
         * Faixa de 0,15% e limite de 1%: em set/2026 as razões do KNCR11 ficaram entre 1,0012 e 1,0028 (mediana
         * 1,0017), e em mar e jun/2026 não houve deslocamento. Calibrados num trimestre de um fundo só; a avaliação
         * fora da amostra é critério de aceite da Fase 8.
         */
        public static final Parametros PADRAO =
                new Parametros(new BigDecimal("0.0015"), new BigDecimal("0.01"), 10, new BigDecimal("0.25"), 4096);

        public Parametros {
            if (faixaDeslocamento == null || faixaDeslocamento.signum() < 0)
                throw new IllegalArgumentException("faixa de deslocamento ausente ou negativa");
            if (limiteRazao == null || limiteRazao.signum() <= 0)
                throw new IllegalArgumentException("limite de razão precisa ser positivo");
            if (minimoPosicoes < 1) throw new IllegalArgumentException("mínimo de posições precisa ser positivo");
            if (fracaoMinima == null || fracaoMinima.signum() < 0 || fracaoMinima.compareTo(BigDecimal.ONE) > 0)
                throw new IllegalArgumentException("fração mínima fora de [0, 1]");
            if (tetoCombinacoes < 1) throw new IllegalArgumentException("teto de combinações precisa ser positivo");
        }
    }

    private final Parametros parametros;

    public ConciliacaoPorCodigo() {
        this(Parametros.PADRAO);
    }

    public ConciliacaoPorCodigo(Parametros parametros) {
        this.parametros = Objects.requireNonNull(parametros, "parametros");
    }

    private static final Comparator<LoteInforme> ORDEM_DOS_LOTES =
            Comparator.comparing(LoteInforme::valorReais).reversed().thenComparing(LoteInforme::origem);

    public ResultadoPorCodigo conciliar(List<LinhaRelatorio> linhas, List<LoteInforme> lotes) {
        exigirUnicos(linhas.stream().map(l -> "linha " + l.ordem()).toList(), "linha do relatório repetida");
        exigirUnicos(lotes.stream().map(LoteInforme::origem).toList(), "lote do informe repetido");

        var linhasPorCodigo = new TreeMap<String, List<LinhaRelatorio>>();
        linhas.stream().sorted(Comparator.comparingInt(LinhaRelatorio::ordem)).forEach(l -> linhasPorCodigo
                .computeIfAbsent(l.codigo(), c -> new ArrayList<>())
                .add(l));
        var lotesPorCodigo = new TreeMap<String, List<LoteInforme>>();
        lotes.stream().sorted(ORDEM_DOS_LOTES).forEach(l -> lotesPorCodigo
                .computeIfAbsent(l.codigo(), c -> new ArrayList<>())
                .add(l));

        var grupos = new ArrayList<Grupo>();
        linhasPorCodigo.forEach(
                (codigo, ls) -> grupos.add(repartir(codigo, ls, lotesPorCodigo.getOrDefault(codigo, List.of()))));
        var semLinha = new ArrayList<LoteSemLinha>();
        lotesPorCodigo.forEach((codigo, ls) -> {
            if (!linhasPorCodigo.containsKey(codigo))
                ls.forEach(l -> semLinha.add(new LoteSemLinha(
                        l,
                        l.compromissada()
                                ? MotivoLoteSemLinha.COMPROMISSADA
                                : MotivoLoteSemLinha.CODIGO_FORA_DO_RELATORIO)));
        });

        var deslocamento = medirDeslocamento(grupos);
        var classes = new IdentityHashMap<Tranche, Classe>();
        deslocamento.ifPresent(d -> grupos.forEach(g -> g.tranches().forEach(t -> {
            if (t.classe() == Classe.DIVERGE
                    && cabe(
                            t.linha().valorMilhoes(),
                            t.somaInformeMilhoes(),
                            t.linha().arredondamento(),
                            deslocamento)) classes.put(t, Classe.DESLOCAMENTO_COMUM);
        })));
        reparticaoEntreCodigos(grupos, classes, deslocamento);
        return new ResultadoPorCodigo(reclassificar(grupos, classes), semLinha, deslocamento);
    }

    private static void exigirUnicos(List<String> chaves, String mensagem) {
        var vistas = new HashSet<String>();
        for (var c : chaves) if (!vistas.add(c)) throw new IllegalArgumentException(mensagem + ": " + c);
    }

    private Grupo repartir(String codigo, List<LinhaRelatorio> linhas, List<LoteInforme> lotes) {
        if (lotes.isEmpty())
            return new Grupo(
                    codigo,
                    Reparticao.SEM_LOTE,
                    linhas.stream()
                            .map(l -> new Tranche(l, List.of(), Classe.SEM_LOTE_NO_INFORME))
                            .toList(),
                    List.of());
        if (linhas.size() == 1) {
            var l = linhas.getFirst();
            return new Grupo(
                    codigo,
                    lotes.size() == 1 ? Reparticao.UM_LOTE : Reparticao.LOTES_SOMADOS,
                    List.of(new Tranche(l, lotes, classificar(l, ResultadoPorCodigo.soma(lotes)))),
                    lotes);
        }
        if (!cabeNoTeto(linhas.size(), lotes.size()))
            return new Grupo(
                    codigo,
                    Reparticao.POR_SOMA,
                    linhas.stream()
                            .map(l -> new Tranche(l, List.of(), Classe.NAO_REPARTIDA))
                            .toList(),
                    lotes);
        var melhor = melhorReparticao(linhas, lotes);
        var tranches = new ArrayList<Tranche>();
        for (int t = 0; t < linhas.size(); t++) {
            var dela = new ArrayList<LoteInforme>();
            for (int i = 0; i < lotes.size(); i++) if (melhor[i] == t) dela.add(lotes.get(i));
            var l = linhas.get(t);
            tranches.add(new Tranche(
                    l,
                    dela,
                    dela.isEmpty() ? Classe.SEM_LOTE_NO_INFORME : classificar(l, ResultadoPorCodigo.soma(dela))));
        }
        return new Grupo(codigo, Reparticao.TRANCHES, tranches, lotes);
    }

    private boolean cabeNoTeto(int linhas, int lotes) {
        long combinacoes = 1;
        for (int i = 0; i < lotes; i++) {
            combinacoes *= linhas;
            if (combinacoes > parametros.tetoCombinacoes()) return false;
        }
        return true;
    }

    /**
     * Cada lote numa linha (todas as combinações, em ordem fixa). Fica a que fecha mais linhas e, empatando, a de menor
     * diferença total; a primeira encontrada vence o empate, e a ordem dos lotes é fixa, então o resultado não depende
     * da ordem de entrada.
     */
    private static int[] melhorReparticao(List<LinhaRelatorio> linhas, List<LoteInforme> lotes) {
        int k = linhas.size(), m = lotes.size();
        var atual = new int[m];
        int[] melhor = null;
        int melhorFechadas = -1;
        BigDecimal melhorCusto = null;
        while (true) {
            var somas = new BigDecimal[k];
            var temLote = new boolean[k];
            java.util.Arrays.fill(somas, BigDecimal.ZERO);
            for (int i = 0; i < m; i++) {
                somas[atual[i]] = somas[atual[i]].add(lotes.get(i).valorMilhoes());
                temLote[atual[i]] = true;
            }
            int fechadas = 0;
            var custo = BigDecimal.ZERO;
            for (int t = 0; t < k; t++) {
                var l = linhas.get(t);
                var dif = l.valorMilhoes().subtract(somas[t]).abs();
                custo = custo.add(dif);
                if (temLote[t] && dif.compareTo(l.arredondamento()) <= 0) fechadas++;
            }
            if (fechadas > melhorFechadas || (fechadas == melhorFechadas && custo.compareTo(melhorCusto) < 0)) {
                melhor = atual.clone();
                melhorFechadas = fechadas;
                melhorCusto = custo;
            }
            int i = 0;
            while (i < m && ++atual[i] == k) atual[i++] = 0;
            if (i == m) return melhor;
        }
    }

    private static Classe classificar(LinhaRelatorio linha, BigDecimal somaInforme) {
        return linha.valorMilhoes().subtract(somaInforme).abs().compareTo(linha.arredondamento()) <= 0
                ? Classe.IGUAL
                : Classe.DIVERGE;
    }

    /**
     * Mediana de relatório ÷ informe nas tranches que divergem pouco (até o limite de razão). Só existe se elas são
     * pelo menos o mínimo de posições e a fração mínima das tranches com lote.
     */
    private Optional<Deslocamento> medirDeslocamento(List<Grupo> grupos) {
        var comLote = grupos.stream()
                .flatMap(g -> g.tranches().stream())
                .filter(t -> t.classe() == Classe.IGUAL || t.classe() == Classe.DIVERGE)
                .toList();
        var razoes = comLote.stream()
                .filter(t ->
                        t.classe() == Classe.DIVERGE && t.somaInformeMilhoes().signum() > 0)
                .map(t -> t.linha().valorMilhoes().divide(t.somaInformeMilhoes(), MathContext.DECIMAL64))
                .filter(r -> r.subtract(BigDecimal.ONE).abs().compareTo(parametros.limiteRazao()) <= 0)
                .sorted()
                .toList();
        var minimoPelaFracao = parametros.fracaoMinima().multiply(BigDecimal.valueOf(comLote.size()));
        if (razoes.size() < parametros.minimoPosicoes()
                || BigDecimal.valueOf(razoes.size()).compareTo(minimoPelaFracao) < 0) return Optional.empty();
        int n = razoes.size();
        var mediana = n % 2 == 1
                ? razoes.get(n / 2)
                : razoes.get(n / 2 - 1).add(razoes.get(n / 2)).divide(BigDecimal.TWO, MathContext.DECIMAL64);
        return Optional.of(new Deslocamento(mediana, n, parametros.faixaDeslocamento()));
    }

    /**
     * Se o valor do relatório cabe no do informe: dentro do arredondamento ou, havendo deslocamento comum, dentro do
     * arredondamento mais a faixa em torno da razão mediana.
     */
    private static boolean cabe(
            BigDecimal relatorio, BigDecimal informe, BigDecimal arredondamento, Optional<Deslocamento> deslocamento) {
        if (relatorio.subtract(informe).abs().compareTo(arredondamento) <= 0) return true;
        return deslocamento
                .map(d -> relatorio
                                .subtract(informe.multiply(d.razaoMediana()))
                                .abs()
                                .compareTo(arredondamento.add(d.faixa().multiply(informe)))
                        <= 0)
                .orElse(false);
    }

    /**
     * Códigos de uma linha só que ainda divergem, agrupados pelo devedor (nome normalizado): se o devedor tem dois ou
     * mais e a soma de todos cabe, todos viram repartição entre códigos.
     */
    private static void reparticaoEntreCodigos(
            List<Grupo> grupos, Map<Tranche, Classe> classes, Optional<Deslocamento> deslocamento) {
        var porDevedor = new TreeMap<String, List<Tranche>>();
        for (var g : grupos) {
            if (g.tranches().size() != 1) continue;
            var t = g.tranches().getFirst();
            if (t.classe() == Classe.DIVERGE && !classes.containsKey(t))
                porDevedor
                        .computeIfAbsent(normalizar(t.linha().devedor()), d -> new ArrayList<>())
                        .add(t);
        }
        porDevedor.forEach((devedor, ts) -> {
            if (ts.size() < 2 || devedor.isEmpty()) return;
            var relatorio = ts.stream().map(t -> t.linha().valorMilhoes()).reduce(BigDecimal.ZERO, BigDecimal::add);
            var informe = ts.stream().map(Tranche::somaInformeMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add);
            var arredondamento =
                    ts.stream().map(t -> t.linha().arredondamento()).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (cabe(relatorio, informe, arredondamento, deslocamento))
                ts.forEach(t -> classes.put(t, Classe.REPARTICAO_ENTRE_CODIGOS));
        });
    }

    private static List<Grupo> reclassificar(List<Grupo> grupos, Map<Tranche, Classe> classes) {
        if (classes.isEmpty()) return grupos;
        return grupos.stream()
                .map(g -> new Grupo(
                        g.codigo(),
                        g.reparticao(),
                        g.tranches().stream()
                                .map(t ->
                                        classes.containsKey(t) ? new Tranche(t.linha(), t.lotes(), classes.get(t)) : t)
                                .toList(),
                        g.lotes()))
                .toList();
    }

    /** Sem acento, sem caixa, só letras e dígitos: "Ed. EZ Tower" e "ED EZ-TOWER" são o mesmo devedor. */
    static String normalizar(String nome) {
        return Normalizer.normalize(nome, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }
}
