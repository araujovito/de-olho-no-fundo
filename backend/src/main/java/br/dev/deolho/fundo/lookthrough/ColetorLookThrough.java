package br.dev.deolho.fundo.lookthrough;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.lookthrough.Carteira;
import br.dev.deolho.fundo.carteira.lookthrough.Item;
import br.dev.deolho.fundo.carteira.lookthrough.LeitorCarteiraInvestida;
import br.dev.deolho.fundo.carteira.lookthrough.LookThrough;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.file.Files;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Consumer;

/**
 * Coleta, nível a nível, as CDAs do fundo raiz e dos fundos em que ele tem cotas, nas competências pedidas.
 *
 * <p>Ordem: um nível por vez e, dentro do nível, do fundo de maior valor atribuído à raiz para o menor (o valor
 * da cota na carteira de quem a detém, na proporção que cabe à raiz). Um fundo já visto em qualquer nível não é
 * listado de novo; abaixo de {@code valorMinimo} o fundo não é coletado e a parcela fica "não detalhada" no
 * cálculo, como a de um fundo que não divulga carteira.
 */
public final class ColetorLookThrough {
    private static final MathContext CONTEXTO = MathContext.DECIMAL64;

    private final ArquivoLocalFundosNet arquivo;
    private final LeitorCarteiraInvestida leitor;
    private final Consumer<String> log;

    public ColetorLookThrough(ArquivoLocalFundosNet arquivo, LeitorCarteiraInvestida leitor, Consumer<String> log) {
        this.arquivo = arquivo;
        this.leitor = leitor;
        this.log = log;
    }

    /**
     * @param cdas        por fundo, o id da CDA guardada em cada competência
     * @param semCda      por fundo, as competências pedidas sem CDA ativa na listagem
     * @param abaixoDoMinimo fundos não coletados por terem valor atribuído abaixo do mínimo, com o valor
     * @param downloads   arquivos baixados nesta execução
     * @param listagens   listagens pedidas ao Fundos.NET nesta execução
     */
    public record Resumo(
            Map<String, SortedMap<YearMonth, Long>> cdas,
            Map<String, SortedSet<YearMonth>> semCda,
            Map<String, BigDecimal> abaixoDoMinimo,
            int downloads,
            int listagens) {}

    public Resumo coletar(
            String cnpjRaiz, List<YearMonth> competencias, int niveis, BigDecimal valorMinimo, BigDecimal tolerancia)
            throws IOException, InterruptedException {
        if (niveis < 0) throw new IllegalArgumentException("níveis negativos: " + niveis);
        var cdas = new LinkedHashMap<String, SortedMap<YearMonth, Long>>();
        var semCda = new LinkedHashMap<String, SortedSet<YearMonth>>();
        var abaixo = new LinkedHashMap<String, BigDecimal>();
        var vistos = new HashSet<String>();
        // valor atribuído à raiz, por fundo e competência: a raiz vale o próprio PL
        var nivelAtual = new LinkedHashMap<String, Map<YearMonth, BigDecimal>>();
        nivelAtual.put(cnpjRaiz, Map.of());
        vistos.add(cnpjRaiz);
        for (int nivel = 0; nivel <= niveis && !nivelAtual.isEmpty(); nivel++) {
            var proximo = new HashMap<String, Map<YearMonth, BigDecimal>>();
            for (var fundo : emOrdemDeValor(nivelAtual)) {
                var valorDoFundo = nivelAtual.get(fundo);
                if (nivel > 0 && maior(valorDoFundo).compareTo(valorMinimo) < 0) {
                    abaixo.put(fundo, maior(valorDoFundo));
                    log.accept("nível " + nivel + ": " + fundo + " abaixo do mínimo (R$ " + maior(valorDoFundo) + ")");
                    continue;
                }
                var documentos = arquivo.documentos(fundo);
                for (var competencia : competencias) {
                    if (nivel > 0 && !valorDoFundo.containsKey(competencia)) continue;
                    var cda = ArquivoLocalFundosNet.cdaAtiva(documentos, competencia);
                    if (cda.isEmpty()) {
                        semCda.computeIfAbsent(fundo, k -> new TreeSet<>()).add(competencia);
                        log.accept("nível " + nivel + ": " + fundo + " sem CDA ativa em " + competencia);
                        continue;
                    }
                    var registro = arquivo.guardar(fundo, cda.get());
                    cdas.computeIfAbsent(fundo, k -> new TreeMap<>()).put(competencia, registro.id());
                    log.accept("nível " + nivel + ": " + fundo + " " + competencia + " CDA id " + registro.id());
                    if (nivel == niveis) continue;
                    Carteira carteira;
                    try {
                        carteira = leitor.ler(Files.readAllBytes(arquivo.caminho(registro)), registro.arquivo());
                    } catch (DocumentoRecusado e) {
                        log.accept("nível " + nivel + ": " + fundo + " " + competencia + " CDA recusada: "
                                + e.getMessage());
                        continue;
                    }
                    var atribuido = nivel == 0 ? carteira.patrimonioLiquido() : valorDoFundo.get(competencia);
                    // filhos de um fundo cujo PL não sustenta a divisão não serão abertos: não há o que coletar
                    if (carteira.patrimonioLiquido().signum() <= 0
                            || nivel > 0
                                    && LookThrough.incoerencia(carteira, atribuido, tolerancia)
                                            .isPresent()) continue;
                    var fator = atribuido.divide(carteira.patrimonioLiquido(), CONTEXTO);
                    for (var item : carteira.itens()) {
                        if (item.restrito()
                                || item.classe() != Item.Classe.COTA_DE_FUNDO
                                || vistos.contains(item.cnpjFundoInvestido())) continue;
                        proximo.computeIfAbsent(item.cnpjFundoInvestido(), k -> new TreeMap<>())
                                .merge(competencia, item.valorDeclarado().multiply(fator, CONTEXTO), BigDecimal::add);
                    }
                }
            }
            vistos.addAll(proximo.keySet());
            nivelAtual = new LinkedHashMap<>(proximo);
        }
        return new Resumo(cdas, semCda, abaixo, arquivo.downloads(), arquivo.listagens());
    }

    /** Do maior valor atribuído para o menor; empate pelo CNPJ, para a ordem não depender de hash. */
    static List<String> emOrdemDeValor(Map<String, Map<YearMonth, BigDecimal>> fundos) {
        return fundos.keySet().stream()
                .sorted(Comparator.comparing((String f) -> maior(fundos.get(f)))
                        .reversed()
                        .thenComparing(Comparator.naturalOrder()))
                .toList();
    }

    private static BigDecimal maior(Map<YearMonth, BigDecimal> valores) {
        return valores.values().stream().max(Comparator.naturalOrder()).orElse(BigDecimal.ZERO);
    }
}
