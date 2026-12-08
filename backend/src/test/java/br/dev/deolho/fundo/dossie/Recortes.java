package br.dev.deolho.fundo.dossie;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Recortes do levantamento de devedores (src/test/resources/devedores/README.md) e a classificação filtrada. */
public final class Recortes {
    private Recortes() {}

    public static final Set<String> CHAVES = Set.of(
            "hohl",
            "dacalda",
            "agronorte",
            "leal",
            "lermen",
            "fiagroquatrogeracoes",
            "copagri",
            "nativa",
            "solinftec",
            "portalagro",
            "terrafortecmaa",
            "morroverde",
            "josedomingoslot",
            "solubio");

    public static final List<Long> XMLS =
            List.of(1395253L, 1394661L, 1394582L, 1396708L, 1392762L, 1392260L, 1395177L, 1391220L);

    public static byte[] bytes(String caminho) {
        try (InputStream in = Recortes.class.getResourceAsStream(caminho)) {
            if (in == null) throw new IllegalArgumentException("Recorte ausente: " + caminho);
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static byte[] devedores(String nome) {
        return bytes("/devedores/" + nome);
    }

    public static Map<Long, byte[]> informes() {
        var mapa = new HashMap<Long, byte[]>();
        for (var id : XMLS) mapa.put(id, devedores(id + ".xml"));
        return mapa;
    }

    /** A classificação versionada (src/main/resources), só com as linhas dos devedores do recorte. */
    public static String classificacao() {
        var texto = new String(bytes("/devedores/classificacao-trechos.csv"), StandardCharsets.UTF_8);
        return texto.lines()
                .filter(l -> l.startsWith("chave;")
                        || l.startsWith("#")
                        || CHAVES.contains(l.substring(0, Math.max(0, l.indexOf(';')))))
                .collect(Collectors.joining("\n"));
    }

    public static List<Devedor> inventario() {
        return Inventario.ler(devedores("inventario.json"));
    }

    public static Documentos.Leitura leitura() {
        var devedores = inventario();
        return Documentos.ler(
                devedores("documentos.json"),
                Documentos.codigos(devedores),
                informes(),
                Classificacao.ler(classificacao()));
    }
}
