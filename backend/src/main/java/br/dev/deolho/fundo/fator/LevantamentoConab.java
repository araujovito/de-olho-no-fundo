package br.dev.deolho.fundo.fator;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Lê o arquivo {@code LevantamentoGraos.txt} do Portal de Informações da Conab: área plantada, produção e
 * produtividade por ano agrícola, safra (1ª, 2ª, 3ª ou única), UF e produto, em cada levantamento mensal.
 *
 * <p>De cada ano agrícola fica só o levantamento mais recente do arquivo (o 12º, o final, para os anos fechados; o
 * último publicado, para o ano corrente). Os números são os impressos, sem conta. Uma linha com área e produção
 * zeradas (a UF não tem estimativa para aquele produto naquela safra) fica de fora; a produtividade fica de fora quando
 * a área é zero.
 */
public final class LevantamentoConab {
    public static final String AREA = "conab-area";
    public static final String PRODUCAO = "conab-producao";
    public static final String PRODUTIVIDADE = "conab-produtividade";
    static final List<String> COLUNAS = List.of(
            "ano_agricola",
            "safra",
            "uf",
            "produto",
            "id_produto",
            "id_levantamento",
            "dsc_levantamento",
            "area_plantada_mil_ha",
            "producao_mil_t",
            "produtividade_mil_ha_mil_t");
    private static final Pattern ANO_SAFRA = Pattern.compile("(\\d{4})/(\\d{2})");
    private static final Pattern ANO = Pattern.compile("\\d{4}");
    private static final Pattern UF = Pattern.compile("[A-Z]{2}");

    private LevantamentoConab() {}

    private record Linha(
            String ano,
            String safra,
            String uf,
            String produto,
            int levantamento,
            String descricao,
            BigDecimal area,
            BigDecimal producao,
            BigDecimal produtividade) {}

    /** Os pontos de cada uma das três séries, pelo código da série. */
    public static Map<String, List<Ponto>> ler(String texto) {
        var linhas = texto.split("\r?\n");
        var cabecalho = List.of(linhas[0].strip().split(";", -1));
        if (!cabecalho.equals(COLUNAS))
            throw new IllegalArgumentException("Cabeçalho da Conab diferente do esperado: " + cabecalho);
        var ultimo = new HashMap<String, Integer>();
        var lidas = new ArrayList<Linha>();
        for (int i = 1; i < linhas.length; i++) {
            if (linhas[i].isBlank()) continue;
            var c = linhas[i].split(";", -1);
            if (c.length != COLUNAS.size())
                throw new IllegalArgumentException("Linha " + (i + 1) + " com " + c.length + " colunas");
            var uf = c[2].strip();
            if (!UF.matcher(uf).matches()) throw new IllegalArgumentException("Linha " + (i + 1) + " com UF " + uf);
            var linha = new Linha(
                    c[0].strip(),
                    c[1].strip(),
                    uf,
                    c[3].strip(),
                    Integer.parseInt(c[5].strip()),
                    c[6].strip(),
                    numero(c[7], i + 1),
                    numero(c[8], i + 1),
                    numero(c[9], i + 1));
            referencia(linha.ano());
            lidas.add(linha);
            ultimo.merge(linha.ano(), linha.levantamento(), Math::max);
        }
        var series = new TreeMap<String, List<Ponto>>();
        for (var serie : List.of(AREA, PRODUCAO, PRODUTIVIDADE)) series.put(serie, new ArrayList<>());
        for (var l : lidas) {
            if (l.levantamento() != ultimo.get(l.ano())) continue;
            if (l.area().signum() == 0 && l.producao().signum() == 0) continue;
            var periodo = l.ano() + " · " + l.descricao().replaceAll("\\s+", " ");
            var recorte = l.uf() + " · " + l.produto() + " · " + l.safra();
            var referencia = referencia(l.ano());
            series.get(AREA).add(Ponto.publicado(periodo, referencia, recorte, l.area(), null));
            series.get(PRODUCAO).add(Ponto.publicado(periodo, referencia, recorte, l.producao(), null));
            if (l.area().signum() != 0)
                series.get(PRODUTIVIDADE).add(Ponto.publicado(periodo, referencia, recorte, l.produtividade(), null));
        }
        if (series.get(PRODUCAO).isEmpty()) throw new IllegalArgumentException("Levantamento sem nenhuma estimativa");
        return series;
    }

    /**
     * Data só para ordenar e filtrar: 1º de julho do primeiro ano para o ano agrícola "2025/26" (o ano-safra da Conab
     * vai de julho a junho) e 1º de janeiro para o ano único das culturas de inverno ("2025").
     */
    static LocalDate referencia(String ano) {
        var m = ANO_SAFRA.matcher(ano);
        if (m.matches()) {
            int inicio = Integer.parseInt(m.group(1));
            if ((inicio + 1) % 100 != Integer.parseInt(m.group(2)))
                throw new IllegalArgumentException("Ano agrícola incoerente: " + ano);
            return LocalDate.of(inicio, 7, 1);
        }
        if (ANO.matcher(ano).matches()) return LocalDate.of(Integer.parseInt(ano), 1, 1);
        throw new IllegalArgumentException("Ano agrícola ilegível: " + ano);
    }

    private static BigDecimal numero(String texto, int linha) {
        try {
            var valor = new BigDecimal(texto.strip());
            if (valor.signum() < 0) throw new NumberFormatException();
            return valor;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Linha " + linha + " com número " + texto);
        }
    }
}
