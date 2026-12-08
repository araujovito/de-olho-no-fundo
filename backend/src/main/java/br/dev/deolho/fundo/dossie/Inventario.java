package br.dev.deolho.fundo.dossie;

import br.dev.deolho.fundo.dossie.Devedor.Atributo;
import br.dev.deolho.fundo.dossie.Devedor.TipoAtributo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Lê o inventário de devedores ({@code inventario.json}): uma entrada por devedor da carta, com as linhas impressas,
 * o tipo, as culturas citadas, os códigos e securitizadoras por fonte e as inconsistências entre fontes. Cada valor
 * do arquivo traz a fonte (documento e página, ou nó do XML da CDA); valor sem fonte não entra.
 *
 * <p>UF e setor saem da coluna "Região" e "Setor" de cada linha da carta (documento e página da linha). "Diversas" é
 * guardado como região impressa, sem UF: não vira UF nenhuma.
 */
public final class Inventario {
    private Inventario() {}

    public static final Set<String> UFS = Set.of(
            "AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA", "PB", "PR", "PE", "PI",
            "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO");

    private static final List<String> MESES =
            List.of("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez");

    public static List<Devedor> ler(byte[] json) {
        JsonNode raiz;
        try {
            raiz = new ObjectMapper().readTree(json);
        } catch (IOException e) {
            throw new UncheckedIOException("inventario.json ilegível", e);
        }
        if (raiz == null || !raiz.isArray()) throw new IllegalArgumentException("inventario.json não é uma lista");
        var devedores = new ArrayList<Devedor>();
        var chaves = new LinkedHashSet<String>();
        for (var no : raiz) {
            // as duas linhas de caixa ("sem devedor") não têm chave
            if (Fonte.texto(no, "chave") == null) continue;
            var d = devedor(no);
            if (!chaves.add(d.chave())) throw new IllegalArgumentException("Chave repetida: " + d.chave());
            devedores.add(d);
        }
        return devedores;
    }

    static Devedor devedor(JsonNode no) {
        var chave = no.get("chave").asText();
        var nome = Fonte.texto(no, "nome_impresso");
        if (nome == null) throw new IllegalArgumentException("Devedor sem nome impresso: " + chave);
        var linhas = new ArrayList<Devedor.Linha>();
        var atributos = new ArrayList<Atributo>();
        for (var l : lista(no, "linhas_out26")) {
            var fonte = Fonte.de(primeira(l.get("fontes"), chave));
            var linha = new Devedor.Linha(
                    l.get("ordem").asInt(),
                    decimal(l, "valor_milhoes"),
                    Fonte.texto(l, "valor_impresso"),
                    decimal(l, "percentual_pl"),
                    Fonte.texto(l, "percentual_pl_impresso"),
                    Fonte.texto(l, "taxa"),
                    Fonte.texto(l, "tipo_instrumento"),
                    Fonte.texto(l, "garantia"),
                    Fonte.texto(l, "setor"),
                    Fonte.texto(l, "regiao"),
                    fonte);
            linhas.add(linha);
            if (linha.regiao() != null) {
                adicionar(atributos, new Atributo(TipoAtributo.REGIAO, linha.regiao(), linha.regiao(), fonte));
                for (var uf : ufs(linha.regiao()))
                    adicionar(atributos, new Atributo(TipoAtributo.UF, uf, linha.regiao(), fonte));
            }
            if (linha.setor() != null)
                adicionar(atributos, new Atributo(TipoAtributo.SETOR, linha.setor(), linha.setor(), fonte));
        }
        if (linhas.isEmpty()) throw new IllegalArgumentException("Devedor sem linha na carta: " + chave);
        for (var c : lista(no, "culturas")) {
            var cultura = Fonte.texto(c, "cultura");
            if (cultura == null) continue;
            adicionar(atributos, new Atributo(TipoAtributo.CULTURA, cultura, cultura, Fonte.de(c.get("fonte"))));
        }
        var nomes = new ArrayList<Devedor.Nome>();
        nomes.add(new Devedor.Nome(nome, "carta do gestor", linhas.getFirst().fonte()));
        for (var t : lista(no, "df_jun26_titulos")) {
            var df = Fonte.texto(t, "devedor_df");
            if (df == null) continue;
            var fonte = Fonte.de(primeira(t.get("fontes"), chave));
            var n = new Devedor.Nome(df, "DF, devedor do título " + Fonte.texto(t, "codigo"), fonte);
            if (nomes.stream().noneMatch(x -> x.nome().equals(df) && x.fonte().equals(fonte))) nomes.add(n);
        }
        var codigos = new ArrayList<String>();
        for (var c : lista(no, "codigos_cra_cri_cpr")) codigos.add(c.asText());
        var securitizadoras = new ArrayList<Devedor.Securitizadora>();
        for (var s : lista(no, "securitizadora_emissor"))
            securitizadoras.add(new Devedor.Securitizadora(
                    Fonte.texto(s, "fonte"),
                    Fonte.texto(s, "codigo"),
                    Fonte.texto(s, "securitizadora"),
                    Fonte.texto(s, "cnpj_emissor"),
                    Fonte.de(s.get("doc"))));
        var divergencias = new ArrayList<Devedor.Divergencia>();
        for (var i : lista(no, "inconsistencias_entre_fontes")) {
            var fontes = new ArrayList<Fonte>();
            for (var f : lista(i, "fontes")) fontes.add(Fonte.de(f));
            divergencias.add(new Devedor.Divergencia(Fonte.texto(i, "tipo"), Fonte.texto(i, "texto"), fontes));
        }
        return new Devedor(
                chave,
                nome,
                Fonte.texto(no, "tipo"),
                Fonte.texto(no, "tipo_base"),
                competencia(no, linhas.getFirst().fonte().documentoId()),
                linhas,
                atributos,
                nomes,
                codigos,
                securitizadoras,
                divergencias);
    }

    /** As UFs de uma região impressa ("PR - SP - MS"); o que não é sigla de UF ("Diversas") fica de fora. */
    public static List<String> ufs(String regiao) {
        var ufs = new ArrayList<String>();
        for (var parte : regiao.split("-")) {
            var uf = parte.strip();
            if (UFS.contains(uf) && !ufs.contains(uf)) ufs.add(uf);
        }
        return ufs;
    }

    /** Mês do histórico ("out/26") cujo relatório é o das linhas; o inventário não imprime a competência à parte. */
    static YearMonth competencia(JsonNode no, long documento) {
        for (var h : lista(no, "historico"))
            if (h.path("documentoId").asLong() == documento)
                return mes(h.get("mes").asText());
        throw new IllegalArgumentException("Sem o mês do relatório " + documento + " no histórico");
    }

    static YearMonth mes(String texto) {
        var partes = texto.split("/");
        int m = MESES.indexOf(partes[0]);
        if (partes.length != 2 || m < 0 || !partes[1].matches("\\d{2}"))
            throw new IllegalArgumentException("Mês fora do formato mmm/aa: " + texto);
        return YearMonth.of(2000 + Integer.parseInt(partes[1]), m + 1);
    }

    private static void adicionar(List<Atributo> atributos, Atributo a) {
        if (atributos.stream().noneMatch(x -> x.tipo() == a.tipo() && x.valor().equals(a.valor()))) atributos.add(a);
    }

    static Iterable<JsonNode> lista(JsonNode no, String campo) {
        var v = no.get(campo);
        return v != null && v.isArray() ? v : List.of();
    }

    private static JsonNode primeira(JsonNode fontes, String chave) {
        if (fontes == null || !fontes.isArray() || fontes.isEmpty())
            throw new IllegalArgumentException("Valor sem fonte em " + chave);
        return fontes.get(0);
    }

    private static BigDecimal decimal(JsonNode no, String campo) {
        var v = no.get(campo);
        return v == null || v.isNull() ? null : v.decimalValue();
    }
}
