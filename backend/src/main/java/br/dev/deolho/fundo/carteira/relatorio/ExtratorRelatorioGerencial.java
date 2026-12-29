package br.dev.deolho.fundo.carteira.relatorio;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Remonta a tabela de devedores do Relatório Gerencial pela posição das palavras na página.
 *
 * <ul>
 *   <li>Linha = palavras com a mesma linha de base (tolerância de 2,5 pt). Uma garantia longa impressa em fonte
 *       menor continua na mesma linha, porque a base não muda.</li>
 *   <li>Notas de rodapé (¹ ²) são impressas por cima da tabela, na mesma linha de base de linhas de devedores e
 *       no mesmo tamanho de fonte delas (6 pt em set/2026), então nem a altura nem a fonte as separam. O que as
 *       separa é a forma como foram desenhadas: cada nota é um trecho único de texto que começa pelo marcador
 *       sobrescrito ("¹ As operações em USD+..."), enquanto nas células o marcador vem no fim ("USD+¹",
 *       "% CDI ²"). O trecho inteiro sai.</li>
 *   <li>Colunas de texto: as duas primeiras pela fronteira do cabeçalho; as centralizadas pelo centro do texto
 *       da célula inteira, que transborda para a esquerda quando é longo. Do tipo em diante, pelo formato do valor, porque o cabeçalho nem sempre traz todas as colunas.</li>
 *   <li>O tamanho da fonte não separa célula de não célula: uma garantia longa sai em fonte menor que a da
 *       linha (dez/2025), e as linhas podem ser menores que o cabeçalho (set/2026).</li>
 *   <li>A tabela termina na linha de total ou num título em fonte bem maior (a seção seguinte).</li>
 * </ul>
 */
@Component
public class ExtratorRelatorioGerencial {
    static final int LIMITE_BYTES = 30 * 1024 * 1024;
    private static final float TOLERANCIA_LINHA = 2.5f;
    /** Algarismo sobrescrito, como as gestoras marcam as notas de rodapé. */
    private static final Pattern MARCADOR_NOTA = Pattern.compile("^[¹²³⁴⁵⁶⁷⁸⁹⁰]");

    static final Pattern NUMERO = Pattern.compile("-?\\d{1,3}(\\.\\d{3})*(,\\d+)?%?|-?\\d+(,\\d+)?%?");

    public RelatorioGerencial extrair(byte[] pdf, String documento, PerfilTabela perfil) {
        if (pdf.length > LIMITE_BYTES) throw new DocumentoRecusado(documento, "PDF acima do limite");
        List<List<PalavraPdf>> paginas;
        try {
            paginas = LeitorPalavrasPdf.porPagina(pdf);
        } catch (IOException e) {
            throw new DocumentoRecusado(documento, "PDF ilegível", e);
        }
        return switch (perfil) {
            case PerfilTabela.PorFormato f -> porFormato(paginas, documento, f);
            case PerfilTabela.PorColunas c -> TabelaPorColunas.extrair(paginas, documento, c);
        };
    }

    private static RelatorioGerencial porFormato(
            List<List<PalavraPdf>> paginas, String documento, PerfilTabela.PorFormato perfil) {
        var linhas = new ArrayList<RelatorioGerencial.Linha>();
        var incompletas = new ArrayList<String>();
        BigDecimal total = null;
        Retangulo origemTotal = null;
        paginas:
        for (var palavras : paginas) {
            var cabecalho = agrupar(palavras).stream()
                    .filter(l -> comeca(l, perfil.inicioCabecalho()))
                    .findFirst();
            if (cabecalho.isEmpty()) continue;
            var colunas = Colunas.de(cabecalho.get(), perfil, documento);
            float fonteCabecalho = mediana(
                    cabecalho.get().stream().map(PalavraPdf::tamanhoFonte).toList());
            float fimCabecalho = (float) cabecalho.get().stream()
                    .mapToDouble(PalavraPdf::linhaBase)
                    .max()
                    .orElseThrow();
            var corpo = semNotasDeRodape(palavras).stream()
                    .filter(p -> p.linhaBase() > fimCabecalho + 1)
                    .toList();
            for (var linha : agrupar(corpo)) {
                if (linha.stream().anyMatch(p -> p.tamanhoFonte() > 1.5f * fonteCabecalho)) break paginas;
                var texto = juntar(linha);
                if (linha.getFirst().texto().equals(perfil.marcadorTotal())) {
                    total = linha.stream()
                            .map(PalavraPdf::texto)
                            .filter(t -> NUMERO.matcher(t).matches() && !t.endsWith("%"))
                            .findFirst()
                            .map(ExtratorRelatorioGerencial::numero)
                            .orElseThrow(() -> new DocumentoRecusado(documento, "linha de total sem valor: " + texto));
                    origemTotal = retangulo(linha);
                    break paginas;
                }
                var celulas = colunas.distribuir(linha, perfil);
                boolean temValor = celulas.containsKey("R$"), temPercentual = celulas.containsKey("%PL");
                if (!temValor && !temPercentual) continue; // continuação de célula em outra linha ("REPO")
                boolean temDescricao =
                        perfil.colunasTexto().stream().anyMatch(celulas::containsKey) || celulas.containsKey("Tipo");
                if (!temDescricao) continue; // número solto fora da tabela (paginação, "RURA1" / "1" do rodapé)
                if (!temValor || !temPercentual) {
                    incompletas.add("p." + linha.getFirst().pagina() + ": " + texto);
                    continue;
                }
                linhas.add(linha(linhas.size() + 1, celulas, perfil, retangulo(linha)));
            }
        }
        if (total == null)
            throw new DocumentoRecusado(documento, "linha de total não encontrada (perfil " + perfil.nome() + ")");
        return new RelatorioGerencial(perfil.nome(), linhas, total, origemTotal, incompletas);
    }

    private static RelatorioGerencial.Linha linha(
            int ordem, Map<String, String> c, PerfilTabela.PorFormato perfil, Retangulo origem) {
        var tipoInformado = c.getOrDefault("Tipo", "");
        var devedor = Optional.ofNullable(c.get("Devedor")).filter(s -> !s.isBlank());
        return new RelatorioGerencial.Linha(
                ordem,
                devedor,
                c.getOrDefault("Setor", ""),
                c.getOrDefault("Região", ""),
                c.getOrDefault("Garantia", ""),
                Optional.of(tipoInformado).filter(perfil.tipos()::contains),
                tipoInformado,
                c.getOrDefault("Index", "").replaceAll("[\\s¹²³]", ""),
                Optional.ofNullable(c.get("Taxa"))
                        .map(ExtratorRelatorioGerencial::numero)
                        .orElse(null),
                numero(c.get("R$")),
                numero(c.get("%PL")),
                origem);
    }

    /** Posição das colunas tirada do cabeçalho daquela página: o layout muda entre páginas e entre meses. */
    private record Colunas(Map<String, Float> inicio, Map<String, Float> centro, float inicioNumericas) {
        static Colunas de(List<PalavraPdf> cabecalho, PerfilTabela.PorFormato perfil, String documento) {
            var inicio = new HashMap<String, Float>();
            var centro = new HashMap<String, Float>();
            for (var p : cabecalho) {
                inicio.putIfAbsent(p.texto(), p.x0());
                centro.putIfAbsent(p.texto(), p.centro());
            }
            for (var c : perfil.colunasTexto())
                if (!inicio.containsKey(c)) throw new DocumentoRecusado(documento, "cabeçalho sem a coluna " + c);
            if (!inicio.containsKey(perfil.primeiraNumerica()))
                throw new DocumentoRecusado(documento, "cabeçalho sem a coluna " + perfil.primeiraNumerica());
            return new Colunas(inicio, centro, inicio.get(perfil.primeiraNumerica()) - 12);
        }

        Map<String, String> distribuir(List<PalavraPdf> linha, PerfilTabela.PorFormato perfil) {
            var cel = new LinkedHashMap<String, List<String>>();
            var texto = perfil.colunasTexto();
            float inicioCentralizadas = inicio.get(texto.get(2)) - 5;
            var centroDoBloco = centrosDosBlocos(
                    linha.stream().filter(p -> p.x0() < inicioNumericas).toList());
            for (var p : linha) {
                String coluna;
                if (p.x0() >= inicioNumericas) {
                    coluna = numerica(p.texto(), perfil, cel);
                } else if (centroDoBloco.get(p) < inicioCentralizadas) {
                    coluna = p.x0() >= inicio.get(texto.get(1)) - 3 ? texto.get(1) : texto.get(0);
                } else {
                    float c0 = centroDoBloco.get(p);
                    coluna = texto.subList(2, texto.size()).stream()
                            .min(Comparator.comparingDouble(c -> Math.abs(centro.get(c) - c0)))
                            .orElseThrow();
                }
                cel.computeIfAbsent(coluna, k -> new ArrayList<>()).add(p.texto());
            }
            var resultado = new LinkedHashMap<String, String>();
            cel.forEach((k, v) -> resultado.put(k, String.join(" ", v)));
            return resultado;
        }

        /** Tipo, indexador, taxa, R$ e %PL aparecem sempre nessa ordem; o formato decide qual é qual. */
        private static String numerica(String t, PerfilTabela.PorFormato perfil, Map<String, List<String>> ate) {
            if (perfil.tipos().contains(t)) return "Tipo";
            if (NUMERO.matcher(t).matches()) {
                if (!t.endsWith("%")) return "R$";
                return ate.containsKey("R$") ? "%PL" : "Taxa";
            }
            return "Index"; // CDI+, %CDI, "% CDI", Pré, IPCA+, USD+
        }
    }

    /**
     * Nas colunas centralizadas, quem decide a coluna é o centro do texto da célula, não o de cada palavra:
     * um texto longo centralizado transborda para a esquerda. Na Packem de dez/2025, "CF Contrato ToP + AF
     * Máquinas + AF Ações" começa perto do cabeçalho "Região", e as primeiras palavras, sozinhas, cairiam
     * lá; em "GO - MT - TO" (Comber), o "GO" começa antes da coluna Região e caía no setor. As palavras de
     * uma célula estão a menos de um espaço e meio umas das outras (vão de até ~5 pt em fonte de 6 pt);
     * entre células vizinhas o vão é bem maior.
     */
    static Map<PalavraPdf, Float> centrosDosBlocos(List<PalavraPdf> palavras) {
        return centrosDosBlocos(palavras, 1.5f);
    }

    /** @param vaoEmFontes vão, em tamanhos de fonte, acima do qual a palavra seguinte abre outro bloco */
    static Map<PalavraPdf, Float> centrosDosBlocos(List<PalavraPdf> palavras, float vaoEmFontes) {
        var centros = new IdentityHashMap<PalavraPdf, Float>();
        var bloco = new ArrayList<PalavraPdf>();
        for (var p : palavras) {
            if (!bloco.isEmpty() && p.x0() - bloco.getLast().x1() > vaoEmFontes * p.tamanhoFonte())
                fecharBloco(bloco, centros);
            bloco.add(p);
        }
        fecharBloco(bloco, centros);
        return centros;
    }

    static void fecharBloco(List<PalavraPdf> bloco, Map<PalavraPdf, Float> centros) {
        if (bloco.isEmpty()) return;
        float centro = (bloco.getFirst().x0() + bloco.getLast().x1()) / 2;
        bloco.forEach(p -> centros.put(p, centro));
        bloco.clear();
    }

    /**
     * Tira da página os trechos que começam por um marcador de nota. As palavras chegam na ordem do conteúdo,
     * então a primeira palavra de cada trecho é o começo dele. Nas células, o marcador vem depois do valor
     * e o trecho começa pelo valor: a célula fica.
     */
    static List<PalavraPdf> semNotasDeRodape(List<PalavraPdf> palavras) {
        var vistos = new HashSet<Integer>();
        var notas = new HashSet<Integer>();
        for (var p : palavras)
            if (vistos.add(p.trecho()) && MARCADOR_NOTA.matcher(p.texto()).find()) notas.add(p.trecho());
        return palavras.stream().filter(p -> !notas.contains(p.trecho())).toList();
    }

    static List<List<PalavraPdf>> agrupar(List<PalavraPdf> palavras) {
        var ordenadas = new ArrayList<>(palavras);
        ordenadas.sort(Comparator.comparingDouble(PalavraPdf::linhaBase).thenComparingDouble(PalavraPdf::x0));
        var linhas = new ArrayList<List<PalavraPdf>>();
        float base = Float.NaN;
        for (var p : ordenadas) {
            if (linhas.isEmpty() || Math.abs(p.linhaBase() - base) > TOLERANCIA_LINHA) {
                linhas.add(new ArrayList<>());
                base = p.linhaBase();
            }
            linhas.getLast().add(p);
        }
        linhas.forEach(l -> l.sort(Comparator.comparingDouble(PalavraPdf::x0)));
        return linhas;
    }

    static boolean comeca(List<PalavraPdf> linha, List<String> inicio) {
        if (linha.size() < inicio.size()) return false;
        for (int i = 0; i < inicio.size(); i++) if (!linha.get(i).texto().equals(inicio.get(i))) return false;
        return true;
    }

    static String juntar(List<PalavraPdf> linha) {
        return String.join(" ", linha.stream().map(PalavraPdf::texto).toList());
    }

    static Retangulo retangulo(List<PalavraPdf> linha) {
        return linha.stream().map(PalavraPdf::retangulo).reduce(Retangulo::unir).orElseThrow();
    }

    static float mediana(List<Float> valores) {
        var ordenados = new ArrayList<>(valores);
        Collections.sort(ordenados);
        return ordenados.get(ordenados.size() / 2);
    }

    /** "1.645,1" → 1645.1; "4,75%" → 4.75; "91%" → 91. */
    static BigDecimal numero(String texto) {
        return new BigDecimal(texto.replace("%", "").replace(".", "").replace(',', '.'));
    }
}
