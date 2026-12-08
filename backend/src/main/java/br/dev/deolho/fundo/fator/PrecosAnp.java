package br.dev.deolho.fundo.fator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Série histórica de preços de combustíveis da ANP (dados abertos, "dados semanais agrupados mensalmente", arquivo
 * de óleo diesel e GNV): cada linha é um preço de venda coletado num posto revendedor numa data.
 *
 * <p>O valor gravado é a <b>média aritmética simples</b> dos preços de venda do produto {@code DIESEL S10} coletados
 * no mês, por UF, com o número de coletas. Não é ponderada por volume nem por posto (um posto pesquisado duas vezes no
 * mês conta duas vezes), e não é a média que a ANP publica no levantamento semanal: é calculada aqui, a partir das
 * coletas publicadas. O produto {@code DIESEL} (o S500) fica de fora: só entra a linha cujo produto é exatamente
 * {@code DIESEL S10}. Uma coleta com unidade diferente de {@code R$ / litro} recusa o arquivo.
 */
public final class PrecosAnp {
    public static final String PRODUTO = "DIESEL S10";
    static final String UNIDADE = "R$ / litro";
    static final List<String> COLUNAS =
            List.of("Estado - Sigla", "Produto", "Data da Coleta", "Valor de Venda", "Unidade de Medida");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Pattern UF = Pattern.compile("[A-Z]{2}");
    private static final Pattern LINK = Pattern.compile("href=\"([^\"]*/shpc/dsan/(\\d{4})/[^\"]*)\"");

    private PrecosAnp() {}

    public static List<Ponto> mediasMensais(String csv) {
        var linhas = csv.split("\r?\n");
        if (linhas.length == 0 || linhas[0].isBlank()) throw new IllegalArgumentException("CSV vazio");
        var cabecalho = campos(semBom(linhas[0]));
        var indice = new HashMap<String, Integer>();
        for (int i = 0; i < cabecalho.size(); i++) indice.put(cabecalho.get(i).strip(), i);
        for (var c : COLUNAS)
            if (!indice.containsKey(c)) throw new IllegalArgumentException("CSV da ANP sem a coluna " + c);

        record Chave(YearMonth mes, String uf) implements Comparable<Chave> {
            public int compareTo(Chave o) {
                int c = mes.compareTo(o.mes);
                return c != 0 ? c : uf.compareTo(o.uf);
            }
        }
        var somas = new TreeMap<Chave, BigDecimal>();
        var contagens = new HashMap<Chave, Integer>();
        for (int i = 1; i < linhas.length; i++) {
            if (linhas[i].isBlank()) continue;
            var valores = campos(linhas[i]);
            if (valores.size() != cabecalho.size())
                throw new IllegalArgumentException("Linha " + (i + 1) + " tem " + valores.size()
                        + " colunas; o cabeçalho tem " + cabecalho.size());
            if (!valores.get(indice.get("Produto")).strip().equals(PRODUTO)) continue;
            var unidade = valores.get(indice.get("Unidade de Medida")).strip();
            if (!unidade.equals(UNIDADE))
                throw new IllegalArgumentException("Linha " + (i + 1) + " com unidade " + unidade);
            var uf = valores.get(indice.get("Estado - Sigla")).strip();
            if (!UF.matcher(uf).matches()) throw new IllegalArgumentException("Linha " + (i + 1) + " com UF " + uf);
            var chave = new Chave(YearMonth.from(data(valores.get(indice.get("Data da Coleta")), i + 1)), uf);
            var preco = preco(valores.get(indice.get("Valor de Venda")), i + 1);
            somas.merge(chave, preco, BigDecimal::add);
            contagens.merge(chave, 1, Integer::sum);
        }
        var pontos = new ArrayList<Ponto>();
        for (var e : somas.entrySet()) {
            int n = contagens.get(e.getKey());
            var media = e.getValue().divide(BigDecimal.valueOf(n), 3, RoundingMode.HALF_EVEN);
            var mes = e.getKey().mes();
            pontos.add(new Ponto(mes.toString(), mes.atDay(1), e.getKey().uf(), media, null, n));
        }
        if (pontos.isEmpty()) throw new IllegalArgumentException("Nenhuma coleta de " + PRODUTO + " no arquivo");
        return pontos;
    }

    /**
     * Os links dos arquivos mensais de diesel e GNV na página da série histórica, a partir do ano pedido (pela pasta
     * do ano no endereço). Os nomes dos arquivos não seguem um padrão só (há {@code precos-diesel-gnv-01.csv},
     * {@code 06-dados-abertos-precos-2026-06-diesel-gnv.csv}, {@code 11-diesel-gnv.csv} e um sem extensão), então
     * o mês não é tirado do nome: vem das datas de coleta dentro do arquivo.
     */
    public static List<URI> linksDiesel(String html, URI pagina, int desdeAno) {
        var links = new TreeSet<URI>();
        var m = LINK.matcher(html);
        while (m.find()) {
            var href = m.group(1);
            if (!href.toLowerCase().contains("diesel")) continue;
            if (Integer.parseInt(m.group(2)) < desdeAno) continue;
            links.add(pagina.resolve(href));
        }
        return new ArrayList<>(links);
    }

    private static LocalDate data(String texto, int linha) {
        try {
            return LocalDate.parse(texto.strip(), DATA);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Linha " + linha + " com data " + texto, e);
        }
    }

    private static BigDecimal preco(String texto, int linha) {
        try {
            var valor = new BigDecimal(texto.strip().replace(',', '.'));
            if (valor.signum() <= 0) throw new NumberFormatException();
            return valor;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Linha " + linha + " com preço " + texto);
        }
    }

    private static String semBom(String linha) {
        return linha.startsWith("﻿") ? linha.substring(1) : linha;
    }

    /** Separa por ponto e vírgula respeitando campo entre aspas ({@code "LOTE: 21 QD A;"}) e aspas dobradas. */
    static List<String> campos(String linha) {
        var campos = new ArrayList<String>();
        var atual = new StringBuilder();
        boolean aspas = false;
        for (int i = 0; i < linha.length(); i++) {
            char c = linha.charAt(i);
            if (aspas) {
                if (c != '"') atual.append(c);
                else if (i + 1 < linha.length() && linha.charAt(i + 1) == '"') {
                    atual.append('"');
                    i++;
                } else aspas = false;
            } else if (c == '"') aspas = true;
            else if (c == ';') {
                campos.add(atual.toString());
                atual.setLength(0);
            } else atual.append(c);
        }
        if (aspas) throw new IllegalArgumentException("Aspas sem fechamento: " + linha);
        campos.add(atual.toString());
        return campos;
    }

    /** Para o teste: médias por "mês UF". */
    static Map<String, Ponto> porChave(List<Ponto> pontos) {
        var mapa = new HashMap<String, Ponto>();
        for (var p : pontos) mapa.put(p.periodo() + " " + p.recorte(), p);
        return mapa;
    }
}
