package br.dev.deolho.fundo.fator;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Lê a planilha mensal da Pink Sheet do Banco Mundial ({@code CMO-Historical-Data-Monthly.xlsx}, aba "Monthly
 * Prices"): preços mensais em dólares correntes desde 1960.
 *
 * <p>Cada produto é achado pelo nome da coluna como a planilha imprime, e a especificação vem da aba "Description",
 * pelo começo do texto do produto (a especificação muda ao longo do tempo, e o próprio texto diz desde quando). A
 * unidade é a da linha logo abaixo dos nomes, sem os parênteses. Célula com reticências ("…" ou "...") é mês sem
 * preço publicado e fica de fora; qualquer outro texto não numérico recusa a planilha.
 */
public final class PinkSheet {
    public static final String ABA_PRECOS = "Monthly Prices";
    public static final String ABA_DESCRICAO = "Description";
    private static final Pattern MES = Pattern.compile("(\\d{4})M(\\d{2})");
    private static final Pattern ATUALIZADA = Pattern.compile("Updated on (.+)");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH);

    /**
     * Um produto lido: o código da série no projeto, o nome da coluna na planilha e o começo do texto da descrição.
     */
    public record Produto(String serie, String coluna, String descricao) {}

    public static final List<Produto> PRODUTOS = List.of(
            new Produto("pink-ureia", "Urea", "Urea,"),
            new Produto("pink-dap", "DAP", "DAP (diammonium phosphate)"),
            new Produto("pink-cloreto-potassio", "Potassium chloride **", "Potassium chloride (muriate of potash)"),
            new Produto("pink-brent", "Crude oil, Brent", "Crude oil, UK Brent"),
            new Produto("pink-soja", "Soybeans", "Soybeans,"),
            new Produto("pink-milho", "Maize", "Maize (U.S.)"),
            new Produto("pink-algodao", "Cotton, A Index", "Cotton (Cotton Outlook"),
            new Produto("pink-acucar", "Sugar, world", "Sugar (World)"));

    public record Serie(Produto produto, String unidade, String especificacao, List<Ponto> pontos) {}

    /** @param atualizadaEm a data "Updated on" do topo da aba de preços */
    public record Leitura(LocalDate atualizadaEm, List<Serie> series) {}

    private PinkSheet() {}

    public static Leitura ler(byte[] xlsx) {
        var planilha = Xlsx.abrir(xlsx);
        var precos = planilha.aba(ABA_PRECOS);
        var descricoes = planilha.aba(ABA_DESCRICAO);

        LocalDate atualizada = null;
        Xlsx.Linha nomes = null;
        Xlsx.Linha unidades = null;
        for (int i = 0; i < precos.size() && nomes == null; i++) {
            var linha = precos.get(i);
            var a = linha.get("A");
            if (a != null) {
                var m = ATUALIZADA.matcher(a.strip());
                if (m.matches()) atualizada = data(m.group(1));
            }
            if (linha.celulas().containsValue("Crude oil, Brent")) {
                nomes = linha;
                unidades = i + 1 < precos.size() ? precos.get(i + 1) : null;
            }
        }
        if (atualizada == null) throw new IllegalArgumentException("Aba de preços sem a linha \"Updated on\"");
        if (nomes == null || unidades == null)
            throw new IllegalArgumentException("Aba de preços sem a linha dos nomes e a das unidades");

        var colunas = new HashMap<String, String>();
        for (var celula : nomes.celulas().entrySet()) {
            var coluna = celula.getKey().replaceAll("\\d", "");
            if (colunas.put(celula.getValue().strip(), coluna) != null)
                throw new IllegalArgumentException(
                        "Coluna repetida na planilha: " + celula.getValue().strip());
        }

        var series = new ArrayList<Serie>();
        for (var produto : PRODUTOS) {
            var coluna = colunas.get(produto.coluna());
            if (coluna == null)
                throw new IllegalArgumentException("Planilha sem a coluna \"" + produto.coluna() + "\"");
            var unidade = unidades.get(coluna);
            if (unidade == null || !unidade.strip().matches("\\(.+\\)"))
                throw new IllegalArgumentException("Unidade ausente ou fora do formato em " + produto.coluna());
            series.add(new Serie(
                    produto,
                    unidade.strip().substring(1, unidade.strip().length() - 1),
                    especificacao(descricoes, produto),
                    pontos(precos, produto, coluna)));
        }
        return new Leitura(atualizada, series);
    }

    private static List<Ponto> pontos(List<Xlsx.Linha> precos, Produto produto, String coluna) {
        var pontos = new ArrayList<Ponto>();
        for (var linha : precos) {
            var a = linha.get("A");
            if (a == null) continue;
            var m = MES.matcher(a.strip());
            if (!m.matches()) continue;
            var mes = YearMonth.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
            var texto = linha.get(coluna);
            if (texto == null || semPreco(texto)) continue;
            BigDecimal valor;
            try {
                valor = new BigDecimal(texto.strip());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(
                        "Valor não numérico em " + coluna + linha.numero() + " (" + produto.coluna() + "): " + texto);
            }
            pontos.add(Ponto.publicado(a.strip(), mes.atDay(1), "", arredondar(valor), null));
        }
        if (pontos.isEmpty()) throw new IllegalArgumentException("Nenhum preço em \"" + produto.coluna() + "\"");
        return pontos;
    }

    /**
     * O XML da planilha guarda o binário do número (0.14000000000000001 para 0,14). Seis casas decimais bastam para
     * todos os preços da Pink Sheet, que imprime no máximo duas ou três.
     */
    static BigDecimal arredondar(BigDecimal valor) {
        return valor.setScale(6, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros();
    }

    static boolean semPreco(String texto) {
        var t = texto.strip();
        return t.equals("…") || t.equals("...");
    }

    private static String especificacao(List<Xlsx.Linha> descricoes, Produto produto) {
        var achadas = new ArrayList<String>();
        for (var linha : descricoes) {
            var b = linha.get("B");
            if (b != null && b.strip().startsWith(produto.descricao())) achadas.add(b.strip());
        }
        if (achadas.size() != 1)
            throw new IllegalArgumentException(
                    "Esperada uma descrição começando com \"" + produto.descricao() + "\"; achadas " + achadas.size());
        return achadas.getFirst().replaceAll("\\s+", " ");
    }

    private static LocalDate data(String texto) {
        try {
            return LocalDate.parse(texto.strip(), DATA);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Data de atualização ilegível: " + texto, e);
        }
    }

    /** Para o teste: as séries pelo código. */
    static Map<String, Serie> porSerie(Leitura leitura) {
        var mapa = new HashMap<String, Serie>();
        for (var s : leitura.series()) mapa.put(s.produto().serie(), s);
        return mapa;
    }
}
