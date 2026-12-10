package br.dev.deolho.fundo.companhia.governanca;

import br.dev.deolho.fundo.companhia.Cnpj;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/**
 * A camada funda da Itaúsa para a governança: a holding e as investidas com registro na CVM (docs/ROTEIRO-itausa.md,
 * seção 0). A lista fica num recurso versionado ({@code itausa/escopo-governanca.csv}), com o motivo de cada entrada e
 * de cada ausência, e não depende do universo de companhias de bolsa: Aegea (balcão) e NTS (categoria B) entram.
 */
public record Escopo(List<Entidade> entidades) {
    public static final String RECURSO = "itausa/escopo-governanca.csv";

    public record Entidade(String cnpj, String nome, String papel, String motivo) {}

    /** Linhas {@code cnpj;nome;papel;motivo}; o cabeçalho e as linhas começadas por {@code #} são ignorados. */
    public static Escopo ler(String texto) {
        var entidades = new ArrayList<Entidade>();
        var vistos = new HashSet<String>();
        var linhas = texto.split("\r?\n");
        for (int i = 0; i < linhas.length; i++) {
            var l = linhas[i].strip();
            if (l.isEmpty() || l.startsWith("#") || l.startsWith("cnpj;")) continue;
            var c = l.split(";", -1);
            if (c.length != 4) throw new IllegalArgumentException("Linha " + (i + 1) + " do escopo sem 4 campos");
            var cnpj = Cnpj.normalizar(c[0]);
            if (cnpj == null) throw new IllegalArgumentException("Linha " + (i + 1) + " do escopo com CNPJ inválido");
            if (!vistos.add(cnpj)) throw new IllegalArgumentException("CNPJ repetido no escopo: " + cnpj);
            entidades.add(new Entidade(cnpj, c[1].strip(), c[2].strip(), c[3].strip()));
        }
        if (entidades.isEmpty()) throw new IllegalArgumentException("Escopo vazio");
        return new Escopo(List.copyOf(entidades));
    }

    public java.util.Set<String> cnpjs() {
        var s = new java.util.LinkedHashSet<String>();
        for (var e : entidades) s.add(e.cnpj());
        return s;
    }

    /** A entidade pelo CNPJ informado (com ou sem pontuação); CNPJ inválido lança {@link IllegalArgumentException}. */
    public Optional<Entidade> entidade(String informado) {
        var cnpj = Cnpj.normalizar(informado);
        if (cnpj == null) throw new IllegalArgumentException("CNPJ inválido");
        return entidades.stream().filter(e -> e.cnpj().equals(cnpj)).findFirst();
    }
}
