package br.dev.deolho.fundo.fator;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Lê a previsão oficial de probabilidades do ENSO do CPC/NOAA (página "Official NOAA CPC ENSO Probabilities"): para
 * nove trimestres móveis à frente, a chance (%) de La Niña, Neutro e El Niño, verificada pelo RONI com o limiar de
 * ±0,5 °C.
 *
 * <p>O CPC não publica essa tabela em arquivo de dados (CSV, JSON ou texto); ela só existe como tabela HTML na
 * página, com arquivo mensal desde abril de 2026. A leitura é estrita de propósito: a tabela precisa ter o id
 * {@code probabilities-table}, a legenda com o mês de emissão, as quatro colunas na ordem conhecida, trimestres em
 * sequência e as três chances de cada linha somando 100 (±1, arredondamento). Qualquer diferença recusa a página.
 */
public final class ProbabilidadesEnso {
    static final List<String> COLUNAS = List.of("Season", "La Niña", "Neutral", "El Niño");
    private static final Pattern TABELA =
            Pattern.compile("<table id=\"probabilities-table\">(.*?)</table>", Pattern.DOTALL);
    private static final Pattern LEGENDA =
            Pattern.compile("<caption>\\s*ENSO Probabilities data for ([A-Za-z]+ \\d{4})\\s*</caption>");
    private static final Pattern LINHA = Pattern.compile("<tr[^>]*>(.*?)</tr>", Pattern.DOTALL);
    private static final Pattern TH = Pattern.compile("<th[^>]*>(.*?)</th>", Pattern.DOTALL);
    private static final Pattern TD = Pattern.compile("<td[^>]*>(.*?)</td>", Pattern.DOTALL);
    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

    private ProbabilidadesEnso() {}

    /** Chances de um trimestre móvel, em pontos percentuais. */
    public record Linha(String estacao, YearMonth centro, int laNina, int neutro, int elNino) {}

    public record Previsao(YearMonth emissao, List<Linha> linhas) {
        /** Recorte dos pontos: o mês de emissão, para previsões de meses diferentes não se misturarem. */
        public String recorte() {
            return "emitida em " + emissao;
        }

        public List<Ponto> pontos(Fase fase) {
            var pontos = new ArrayList<Ponto>();
            for (var l : linhas) {
                int chance =
                        switch (fase) {
                            case LA_NINA -> l.laNina();
                            case NEUTRO -> l.neutro();
                            case EL_NINO -> l.elNino();
                        };
                pontos.add(Ponto.publicado(
                        l.estacao() + " " + l.centro().getYear(),
                        l.centro().atDay(1),
                        recorte(),
                        BigDecimal.valueOf(chance),
                        null));
            }
            return pontos;
        }
    }

    public static Previsao ler(String html) {
        var tabela = TABELA.matcher(html);
        if (!tabela.find()) throw new IllegalArgumentException("Página sem a tabela probabilities-table");
        var conteudo = tabela.group(1);
        var legenda = LEGENDA.matcher(conteudo);
        if (!legenda.find()) throw new IllegalArgumentException("Tabela sem a legenda com o mês de emissão");
        YearMonth emissao;
        try {
            emissao = YearMonth.parse(legenda.group(1), MES);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Mês de emissão ilegível: " + legenda.group(1), e);
        }
        var linhas = new ArrayList<Linha>();
        boolean cabecalho = false;
        YearMonth anterior = null;
        var tr = LINHA.matcher(conteudo);
        while (tr.find()) {
            var ths = textos(TH, tr.group(1));
            var tds = textos(TD, tr.group(1));
            if (!cabecalho) {
                if (!ths.equals(COLUNAS) || !tds.isEmpty())
                    throw new IllegalArgumentException("Colunas inesperadas: " + ths + " (esperado " + COLUNAS + ")");
                cabecalho = true;
                continue;
            }
            if (ths.size() != 1 || tds.size() != 3)
                throw new IllegalArgumentException(
                        "Linha com " + ths.size() + " rótulo(s) e " + tds.size() + " valores");
            var codigo = ths.getFirst().split("\\s+")[0];
            int mes = Estacao.mesDoMeio(codigo);
            YearMonth centro = anterior == null ? primeiroCentro(emissao, mes) : anterior.plusMonths(1);
            if (centro.getMonthValue() != mes)
                throw new IllegalArgumentException(
                        "Trimestre fora de sequência: " + codigo + " depois de " + Estacao.codigo(anterior));
            int laNina = Integer.parseInt(tds.get(0));
            int neutro = Integer.parseInt(tds.get(1));
            int elNino = Integer.parseInt(tds.get(2));
            int soma = laNina + neutro + elNino;
            if (Math.abs(soma - 100) > 1)
                throw new IllegalArgumentException("Chances de " + codigo + " somam " + soma + ", não 100");
            linhas.add(new Linha(codigo, centro, laNina, neutro, elNino));
            anterior = centro;
        }
        if (linhas.isEmpty()) throw new IllegalArgumentException("Tabela sem trimestres");
        return new Previsao(emissao, linhas);
    }

    /** O primeiro trimestre da tabela é o que contém o mês de emissão ou um vizinho dele. */
    private static YearMonth primeiroCentro(YearMonth emissao, int mes) {
        for (int d = -1; d <= 1; d++) {
            var candidato = emissao.plusMonths(d);
            if (candidato.getMonthValue() == mes) return candidato;
        }
        throw new IllegalArgumentException("Primeiro trimestre longe do mês de emissão " + emissao);
    }

    private static List<String> textos(Pattern celula, String linha) {
        var textos = new ArrayList<String>();
        var m = celula.matcher(linha);
        while (m.find()) textos.add(texto(m.group(1)));
        return textos;
    }

    /** Tira as marcas, a dica (tooltip) e as entidades que a página usa. */
    static String texto(String html) {
        var semDica = html.replaceAll("(?s)<span[^>]*>.*?</span>", "");
        return semDica.replaceAll("<[^>]+>", "")
                .replace("&ntilde;", "ñ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .strip();
    }
}
