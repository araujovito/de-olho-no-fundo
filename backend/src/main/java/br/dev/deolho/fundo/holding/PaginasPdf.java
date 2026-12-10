package br.dev.deolho.fundo.holding;

import br.dev.deolho.fundo.carteira.relatorio.LeitorPalavrasPdf;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * As páginas de um PDF de ITR gerado pela CVM, lidas palavra a palavra com a posição ({@link LeitorPalavrasPdf}) e
 * identificadas pelo rodapé que a CVM imprime ("PÁGINA: 59 de 90"). A página física é a impressa mais um, porque a
 * capa não tem rodapé. Identificar pelo rodapé, e não pela ordem no arquivo, faz o mesmo código ler o PDF inteiro e o
 * recorte de páginas guardado nos testes.
 *
 * <p>O texto de cada página é remontado pela geometria: palavras na mesma linha de base (até meio corpo de
 * diferença), da esquerda para a direita, e as linhas de cima para baixo, unidas por um espaço. A busca de trechos
 * normaliza os espaços, para uma frase quebrada em duas linhas continuar sendo encontrada.
 */
public final class PaginasPdf {
    static final Pattern RODAPE = Pattern.compile("PÁGINA: (\\d+) de (\\d+)");
    private static final Pattern NUMERO = Pattern.compile("\\(?\\d{1,3}(\\.\\d{3})+\\)?|\\(?\\d{1,3}\\)?");

    public record Pagina(int fisica, int noArquivo, List<PalavraPdf> palavras, String texto) {}

    private final Map<Integer, Pagina> paginas;

    private PaginasPdf(Map<Integer, Pagina> paginas) {
        this.paginas = paginas;
    }

    public static PaginasPdf ler(byte[] pdf) throws IOException {
        return de(LeitorPalavrasPdf.porPagina(pdf));
    }

    /** As páginas a partir das palavras de cada página do arquivo, na ordem do arquivo. */
    static PaginasPdf de(List<List<PalavraPdf>> porPagina) {
        var mapa = new TreeMap<Integer, Pagina>();
        for (int i = 0; i < porPagina.size(); i++) {
            var palavras = porPagina.get(i);
            var texto = texto(palavras);
            var rodape = RODAPE.matcher(texto);
            Integer impressa = null;
            while (rodape.find()) impressa = Integer.parseInt(rodape.group(1));
            if (impressa == null) continue;
            var fisica = impressa + 1;
            if (mapa.put(fisica, new Pagina(fisica, i + 1, palavras, texto)) != null)
                throw new IllegalArgumentException("Duas páginas com o rodapé " + impressa);
        }
        return new PaginasPdf(mapa);
    }

    static String texto(List<PalavraPdf> palavras) {
        var ordenadas = new ArrayList<>(palavras);
        ordenadas.sort(Comparator.comparingDouble(PalavraPdf::linhaBase));
        var linhas = new ArrayList<List<PalavraPdf>>();
        for (var p : ordenadas) {
            var ultima = linhas.isEmpty() ? null : linhas.getLast();
            if (ultima != null && Math.abs(ultima.getFirst().linhaBase() - p.linhaBase()) <= 0.5 * p.tamanhoFonte())
                ultima.add(p);
            else linhas.add(new ArrayList<>(List.of(p)));
        }
        var sb = new StringBuilder();
        for (var l : linhas) {
            l.sort(Comparator.comparingDouble(PalavraPdf::x0));
            for (var p : l) sb.append(p.texto()).append(' ');
        }
        return normalizar(sb.toString());
    }

    static String normalizar(String s) {
        return s.replace(' ', ' ').replaceAll("\\s+", " ").strip();
    }

    public Optional<Pagina> pagina(int fisica) {
        return Optional.ofNullable(paginas.get(fisica));
    }

    public List<Integer> fisicas() {
        return List.copyOf(paginas.keySet());
    }

    public boolean contem(int fisica, String trecho) {
        return pagina(fisica).map(p -> p.texto().contains(normalizar(trecho))).orElse(false);
    }

    /** Todas as ocorrências do padrão na página, na ordem do texto remontado. */
    public List<Matcher> procurar(int fisica, Pattern padrao) {
        var achados = new ArrayList<Matcher>();
        pagina(fisica).ifPresent(p -> {
            var m = padrao.matcher(p.texto());
            while (m.find()) {
                var copia = padrao.matcher(p.texto());
                if (copia.find(m.start())) achados.add(copia);
            }
        });
        return achados;
    }

    /**
     * Quantas palavras com forma de número da tabela ("2.583", "(46)") estão entre o topo dado e o rodapé da CVM
     * ("PÁGINA: 59 de 90", cujos números não contam). Uma tabela desenhada como vetor não tem nenhuma: é o que obriga a
     * transcrição.
     */
    public int numerosAbaixoDe(int fisica, float topo) {
        return pagina(fisica)
                .map(p -> {
                    var rodape = p.palavras().stream()
                            .filter(w -> w.texto().equals("PÁGINA:"))
                            .map(PalavraPdf::topo)
                            .min(Float::compare)
                            .orElse(Float.MAX_VALUE);
                    return (int) p.palavras().stream()
                            .filter(w -> w.topo() > topo && w.topo() < rodape - 1)
                            .filter(w -> NUMERO.matcher(w.texto()).matches())
                            .count();
                })
                .orElse(0);
    }
}
