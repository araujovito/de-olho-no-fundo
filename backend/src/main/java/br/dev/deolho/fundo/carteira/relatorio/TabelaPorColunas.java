package br.dev.deolho.fundo.carteira.relatorio;

import static br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial.*;

import br.dev.deolho.fundo.carteira.CodigoDoTitulo;
import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela.Campo;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela.PorColunas;
import java.math.BigDecimal;
import java.util.*;

/**
 * Lê uma tabela de devedores pelo perfil {@link PorColunas}: cada palavra vai para a coluna de título mais próximo.
 *
 * <ul>
 *   <li>O cabeçalho é a linha que começa pelas palavras do perfil e as linhas a até {@code faixaCabecalho} pontos
 *       dela (títulos de duas ou três linhas). O centro de cada coluna sai do título <b>naquela página</b>: na XP,
 *       a mesma tabela tem as colunas 20 pt mais à esquerda na segunda página.</li>
 *   <li>Como no perfil por formato, quem decide a coluna é o centro do bloco de palavras próximas (a célula
 *       inteira), não o de cada palavra: "Títulos Públicos Federais" é uma célula, não três.</li>
 *   <li>Linha com valor ou %PL é uma linha da tabela. Linha só com texto é continuação de uma célula que quebrou
 *       (na XP, "OPI Crédito Agrícola" acima e "FIDC" abaixo da linha dos valores) e vai para a linha da tabela
 *       mais próxima na vertical, se estiver a menos de uma linha e meia dela; mais longe que isso, é descartada.</li>
 *   <li>A tabela termina na linha de total. Sem rótulo de total no perfil, total é a linha com valor e sem %PL,
 *       devedor, código e tipo.</li>
 * </ul>
 */
final class TabelaPorColunas {
    private static final Set<Campo> TEXTO = EnumSet.of(Campo.DEVEDOR, Campo.CODIGO, Campo.TIPO);

    private TabelaPorColunas() {}

    /** Uma linha da página já repartida nas colunas. */
    private record Lida(List<PalavraPdf> palavras, Map<Campo, String> celulas) {
        float base() {
            return palavras.getFirst().linhaBase();
        }

        float fonte() {
            return mediana(palavras.stream().map(PalavraPdf::tamanhoFonte).toList());
        }

        Optional<String> celula(Campo campo) {
            return Optional.ofNullable(celulas.get(campo)).filter(t -> !vazio(t));
        }

        boolean valor() {
            return celula(Campo.VALOR_MILHOES)
                    .filter(TabelaPorColunas::numeroSemPercentual)
                    .isPresent();
        }

        boolean percentual() {
            return celula(Campo.PERCENTUAL_PL)
                    .filter(TabelaPorColunas::percentual)
                    .isPresent();
        }

        boolean texto() {
            return TEXTO.stream().anyMatch(c -> celula(c).isPresent());
        }
    }

    static RelatorioGerencial extrair(List<List<PalavraPdf>> paginas, String documento, PorColunas perfil) {
        var linhas = new ArrayList<RelatorioGerencial.Linha>();
        var incompletas = new ArrayList<String>();
        BigDecimal total = null;
        Retangulo origemTotal = null;
        for (var pagina : paginas) {
            var palavras = semRodape(semNotasDeRodape(naPagina(pagina)), perfil);
            var cabecalho =
                    agrupar(palavras).stream().filter(l -> cabecalho(l, perfil)).findFirst();
            if (cabecalho.isEmpty()) continue;
            float base = cabecalho.get().getFirst().linhaBase();
            var faixa = palavras.stream()
                    .filter(p -> Math.abs(p.linhaBase() - base) <= perfil.faixaCabecalho())
                    .sorted(Comparator.comparingDouble(PalavraPdf::x0))
                    .toList();
            var fronteiras = fronteiras(faixa, perfil, documento);
            float fonteCabecalho = mediana(
                    cabecalho.get().stream().map(PalavraPdf::tamanhoFonte).toList());
            var corpo = palavras.stream()
                    .filter(p -> p.linhaBase() > base + perfil.faixaCabecalho())
                    .toList();

            var daTabela = new ArrayList<List<Lida>>();
            var continuacoes = new ArrayList<Lida>();
            for (var linha : agrupar(corpo)) {
                if (linha.stream().anyMatch(p -> p.tamanhoFonte() > 1.5f * fonteCabecalho)) break; // seção seguinte
                var lida = new Lida(linha, distribuir(linha, fronteiras, perfil));
                if (total(lida, perfil)) {
                    total = numero(lida.celula(Campo.VALOR_MILHOES)
                            .filter(TabelaPorColunas::numeroSemPercentual)
                            .orElseThrow(() ->
                                    new DocumentoRecusado(documento, "linha de total sem valor: " + juntar(linha))));
                    origemTotal = retangulo(linha);
                    break;
                }
                if (lida.valor() || lida.percentual()) daTabela.add(new ArrayList<>(List.of(lida)));
                else if (lida.texto()) continuacoes.add(lida);
            }
            for (var c : continuacoes) maisProxima(daTabela, c).ifPresent(l -> l.add(c));
            for (var partes : daTabela) {
                partes.sort(Comparator.comparingDouble(Lida::base));
                var valores = partes.stream()
                        .filter(l -> l.valor() || l.percentual())
                        .findFirst()
                        .orElseThrow();
                if (!valores.valor() || !valores.percentual()) {
                    incompletas.add("p." + valores.palavras().getFirst().pagina() + ": " + juntar(valores.palavras()));
                    continue;
                }
                linhas.add(linha(linhas.size() + 1, partes, valores, perfil));
            }
            if (total != null) break;
        }
        if (total == null)
            throw new DocumentoRecusado(documento, "linha de total não encontrada (perfil " + perfil.nome() + ")");
        return new RelatorioGerencial(perfil.nome(), linhas, total, origemTotal, incompletas);
    }

    private static boolean cabecalho(List<PalavraPdf> linha, PorColunas perfil) {
        if (comeca(linha, perfil.inicioCabecalho())) return true;
        // KNSC 31/03/2026, segunda página da carteira: "CÓDIGO DO ATIVO" fica em uma única linha
        // entre ATIVO e DEVEDOR IMOBILIÁRIO. As mesmas colunas/ordem e verificações continuam obrigatórias.
        return (perfil.nome().equals(PerfilTabela.KINEA_CRI.nome()) || perfil == PerfilTabela.KINEA_UNIQUE_CRI)
                && comeca(linha, List.of("ATIVO", "CÓDIGO", "DO", "ATIVO", "DEVEDOR", "IMOBILIÁRIO"));
    }

    private static boolean total(Lida lida, PorColunas perfil) {
        if (perfil.marcadorTotal().isPresent())
            return lida.palavras()
                    .getFirst()
                    .texto()
                    .equals(perfil.marcadorTotal().get());
        return lida.valor() && !lida.percentual() && !lida.texto();
    }

    /** A linha da tabela mais próxima na vertical, se estiver a menos de uma linha e meia. */
    private static Optional<List<Lida>> maisProxima(List<List<Lida>> daTabela, Lida continuacao) {
        float alcance = 1.5f * continuacao.fonte();
        return daTabela.stream()
                .filter(l -> Math.abs(l.getFirst().base() - continuacao.base()) <= alcance)
                .min(Comparator.comparingDouble(l -> Math.abs(l.getFirst().base() - continuacao.base())));
    }

    private static RelatorioGerencial.Linha linha(int ordem, List<Lida> partes, Lida valores, PorColunas perfil) {
        var texto = new EnumMap<Campo, String>(Campo.class);
        for (var campo : TEXTO) {
            var juntas = partes.stream()
                    .map(p -> p.celula(campo))
                    .flatMap(Optional::stream)
                    .toList();
            if (!juntas.isEmpty()) texto.put(campo, String.join(" ", juntas));
        }
        var codigo = texto.getOrDefault(Campo.CODIGO, "");
        String tipoInformado;
        Optional<String> tipo;
        if (perfil.colunas().stream().anyMatch(c -> c.campo() == Campo.TIPO)) {
            tipoInformado = texto.getOrDefault(Campo.TIPO, "");
            if (perfil.ordemImpressa()) {
                var partesTipo = tipoInformado.split("\\s+", 2);
                if (partesTipo.length == 2 && partesTipo[0].matches("[0-9]{1,6}")) {
                    ordem = Integer.parseInt(partesTipo[0]);
                    tipoInformado = partesTipo[1];
                } else {
                    ordem = -1; // ausente ou ilegível, verificação bloqueante
                }
            }
            tipo = Optional.ofNullable(perfil.tipos().get(tipoInformado));
        } else {
            tipo = perfil.tiposPeloCodigo().stream()
                    .filter(r -> r.padrao().matcher(codigo).matches())
                    .map(PerfilTabela.TipoPeloCodigo::tipo)
                    .findFirst();
            tipoInformado = tipo.orElse(codigo);
        }
        var devedor = perfil.semDevedor().contains(tipoInformado)
                ? Optional.<String>empty()
                : Optional.ofNullable(texto.get(Campo.DEVEDOR))
                        .filter(d -> !perfil.semDevedor().contains(d));
        var indexador = valores.celula(Campo.INDEXADOR)
                .map(i -> i.replaceAll("[\\s¹²³]", ""))
                .orElse("");
        var taxa = valores.celula(Campo.TAXA)
                .filter(TabelaPorColunas::percentual)
                .map(ExtratorRelatorioGerencial::numero)
                .orElse(null);
        var origem = partes.stream()
                .map(p -> retangulo(p.palavras()))
                .reduce(Retangulo::unir)
                .orElseThrow();
        return new RelatorioGerencial.Linha(
                ordem,
                devedor,
                "",
                "",
                "",
                tipo,
                tipoInformado,
                perfil.indexadores().getOrDefault(indexador, indexador),
                taxa,
                numero(valores.celula(Campo.VALOR_MILHOES).orElseThrow()),
                numero(valores.celula(Campo.PERCENTUAL_PL).orElseThrow()),
                origem,
                perfil.ordemImpressa() ? codigo : "");
    }

    /**
     * Onde termina cada coluna, na ordem do perfil (que é a da página, da esquerda para a direita). O título de cada
     * coluna ocupa um trecho do cabeçalho; a fronteira entre duas colunas vizinhas é o meio do vão entre os dois
     * títulos (ou o meio entre os centros, se os títulos se tocam). A última coluna vai até o fim da página.
     *
     * <p>Fronteira, e não centro mais próximo: em dez/2025 a Kinea alinhou o código e o devedor à esquerda, e o "-"
     * curto da coluna de código, colado no início dela, ficava mais perto do centro da coluna de tipo.
     */
    private static float[] fronteiras(List<PalavraPdf> faixa, PorColunas perfil, String documento) {
        int n = perfil.colunas().size();
        var inicio = new float[n];
        var fim = new float[n];
        for (int i = 0; i < n; i++) {
            var coluna = perfil.colunas().get(i);
            var titulo = coluna.cabecalho();
            var primeiras = faixa.stream()
                    .filter(p -> p.texto().equals(titulo.getFirst()))
                    .toList();
            if (primeiras.size() < coluna.ocorrencia()) throw semColuna(documento, perfil, titulo);
            var primeira = primeiras.get(coluna.ocorrencia() - 1);
            var ultima = primeira;
            for (var palavra : titulo.subList(1, titulo.size())) {
                var anterior = ultima;
                ultima = faixa.stream()
                        .filter(p -> p.texto().equals(palavra) && p.x0() >= anterior.x0())
                        .findFirst()
                        .orElseThrow(() -> semColuna(documento, perfil, titulo));
            }
            inicio[i] = primeira.x0();
            fim[i] = Math.max(primeira.x1(), ultima.x1());
        }
        var fronteiras = new float[n];
        for (int i = 0; i < n - 1; i++) {
            if (inicio[i + 1] <= inicio[i])
                throw new DocumentoRecusado(
                        documento,
                        "colunas fora de ordem no cabeçalho: "
                                + String.join(" ", perfil.colunas().get(i + 1).cabecalho()) + " (perfil "
                                + perfil.nome() + ")");
            fronteiras[i] = fim[i] <= inicio[i + 1]
                    ? (fim[i] + inicio[i + 1]) / 2
                    : ((inicio[i] + fim[i]) / 2 + (inicio[i + 1] + fim[i + 1]) / 2) / 2;
        }
        fronteiras[n - 1] = Float.MAX_VALUE;
        return fronteiras;
    }

    private static DocumentoRecusado semColuna(String documento, PorColunas perfil, List<String> titulo) {
        return new DocumentoRecusado(
                documento, "cabeçalho sem a coluna " + String.join(" ", titulo) + " (perfil " + perfil.nome() + ")");
    }

    /**
     * Reparte a linha nas colunas pelo centro de cada bloco de palavras próximas. Aqui o bloco fecha num vão maior
     * que o tamanho da fonte (no perfil por formato, uma vez e meia): na Kinea de dez/2025, código e devedor estão
     * a 9 pt um do outro em fonte de 7 pt, e com uma vez e meia viravam uma célula só.
     */
    private static Map<Campo, String> distribuir(List<PalavraPdf> linha, float[] fronteiras, PorColunas perfil) {
        // No KNUQ o código pode sair no mesmo trecho do PDF que o devedor. Use o centro da
        // palavra inteira somente quando ela estiver na coluna impressa de código.
        var ancoras = perfil == PerfilTabela.KINEA_UNIQUE_CRI
                ? linha.stream()
                        .filter(p -> CodigoDoTitulo.valido(p.texto())
                                && campo(p.centro(), fronteiras, perfil) == Campo.CODIGO)
                        .toList()
                : List.<PalavraPdf>of();
        var restantes = ancoras.isEmpty()
                ? linha
                : linha.stream().filter(p -> !ancoras.contains(p)).toList();
        var blocos = centrosDosBlocos(restantes, 1.0f);
        var celulas = new EnumMap<Campo, List<String>>(Campo.class);
        if (!ancoras.isEmpty())
            celulas.put(Campo.CODIGO, ancoras.stream().map(PalavraPdf::texto).toList());
        for (var p : restantes) {
            var campo = campo(blocos.get(p), fronteiras, perfil);
            if (campo == Campo.CODIGO && !ancoras.isEmpty()) campo = Campo.DEVEDOR;
            if (campo != Campo.OUTRA)
                celulas.computeIfAbsent(campo, k -> new ArrayList<>()).add(p.texto());
        }
        var resultado = new EnumMap<Campo, String>(Campo.class);
        celulas.forEach((k, v) -> resultado.put(k, String.join(" ", v)));
        return resultado;
    }

    private static Campo campo(float centro, float[] fronteiras, PorColunas perfil) {
        int coluna = 0;
        while (centro >= fronteiras[coluna]) coluna++;
        return perfil.colunas().get(coluna).campo();
    }

    /**
     * Só o que está dentro da página. O PDF da XP traz, em cada linha, um código de seis caracteres desenhado à
     * esquerda da margem (x negativo), invisível na tela; na linha do cabeçalho, ele vinha antes de "Código".
     */
    static List<PalavraPdf> naPagina(List<PalavraPdf> palavras) {
        return palavras.stream().filter(p -> p.x1() > 0).toList();
    }

    /** Tira os trechos que começam por um texto de rodapé do perfil, como as notas de rodapé. */
    static List<PalavraPdf> semRodape(List<PalavraPdf> palavras, PorColunas perfil) {
        var vistos = new HashSet<Integer>();
        var rodape = new HashSet<Integer>();
        for (var p : palavras)
            if (vistos.add(p.trecho()) && perfil.rodape().stream().anyMatch(p.texto()::startsWith))
                rodape.add(p.trecho());
        return palavras.stream().filter(p -> !rodape.contains(p.trecho())).toList();
    }

    private static boolean vazio(String texto) {
        return texto.isBlank() || texto.equals("-");
    }

    private static boolean numeroSemPercentual(String texto) {
        return NUMERO.matcher(texto).matches() && !texto.endsWith("%");
    }

    private static boolean percentual(String texto) {
        return NUMERO.matcher(texto).matches() && texto.endsWith("%");
    }
}
