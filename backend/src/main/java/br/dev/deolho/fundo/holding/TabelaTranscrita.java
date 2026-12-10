package br.dev.deolho.fundo.holding;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Uma tabela de nota explicativa transcrita num recurso versionado ({@code src/main/resources/holding/}), com a
 * página de onde veio. Formato: linhas {@code #} são comentário; {@code #! chave=valor} são metadados (página e
 * unidade, obrigatórios); a primeira linha de dados é o cabeçalho {@code linha;rotulo;<colunas>}; cada linha seguinte
 * tem a chave da linha, o rótulo como impresso e uma célula por coluna, como impressa ({@link NumeroImpresso}).
 *
 * <p>A transcrição não é conferida aqui: quem confere é {@link VerificacoesNota}, contra a própria tabela e contra o
 * CSV da CVM.
 */
public record TabelaTranscrita(String arquivo, int pagina, String unidade, List<String> colunas, List<Linha> linhas) {

    public record Linha(String chave, String rotulo, int numero, Map<String, NumeroImpresso> celulas) {
        public NumeroImpresso celula(String coluna) {
            var c = celulas.get(coluna);
            if (c == null) throw new IllegalArgumentException("Coluna desconhecida: " + coluna);
            return c;
        }
    }

    public TabelaTranscrita {
        colunas = List.copyOf(colunas);
        linhas = List.copyOf(linhas);
    }

    public Optional<Linha> linha(String chave) {
        return linhas.stream().filter(l -> l.chave.equals(chave)).findFirst();
    }

    public Linha exigir(String chave) {
        return linha(chave).orElseThrow(() -> new IllegalArgumentException(arquivo + " sem a linha " + chave));
    }

    public static TabelaTranscrita ler(String arquivo, String texto) {
        var meta = new HashMap<String, String>();
        List<String> colunas = null;
        var linhas = new ArrayList<Linha>();
        var fisicas = texto.split("\r?\n", -1);
        for (int i = 0; i < fisicas.length; i++) {
            var l = fisicas[i];
            if (l.isBlank()) continue;
            if (l.startsWith("#!")) {
                var kv = l.substring(2).strip().split("=", 2);
                if (kv.length != 2) throw new IllegalArgumentException(arquivo + ", linha " + (i + 1) + ": metadado");
                meta.put(kv[0].strip(), kv[1].strip());
                continue;
            }
            if (l.startsWith("#")) continue;
            var campos = l.split(";", -1);
            if (colunas == null) {
                if (campos.length < 3 || !campos[0].equals("linha") || !campos[1].equals("rotulo"))
                    throw new IllegalArgumentException(arquivo + ": cabeçalho deve começar com linha;rotulo");
                colunas = List.of(campos).subList(2, campos.length);
                continue;
            }
            if (campos.length != colunas.size() + 2)
                throw new IllegalArgumentException(arquivo + ", linha " + (i + 1) + ": " + campos.length
                        + " campos; o cabeçalho tem " + (colunas.size() + 2));
            var celulas = new LinkedHashMap<String, NumeroImpresso>();
            for (int c = 0; c < colunas.size(); c++) {
                try {
                    celulas.put(colunas.get(c), NumeroImpresso.ler(campos[c + 2]));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(arquivo + ", linha " + (i + 1) + ": " + e.getMessage(), e);
                }
            }
            if (linhas.stream().anyMatch(x -> x.chave.equals(campos[0])))
                throw new IllegalArgumentException(arquivo + ": linha repetida " + campos[0]);
            linhas.add(new Linha(campos[0], campos[1], i + 1, celulas));
        }
        if (colunas == null) throw new IllegalArgumentException(arquivo + ": sem cabeçalho");
        if (!meta.containsKey("pagina") || !meta.containsKey("unidade"))
            throw new IllegalArgumentException(arquivo + ": metadados pagina e unidade são obrigatórios");
        return new TabelaTranscrita(
                arquivo, Integer.parseInt(meta.get("pagina")), meta.get("unidade"), colunas, linhas);
    }
}
