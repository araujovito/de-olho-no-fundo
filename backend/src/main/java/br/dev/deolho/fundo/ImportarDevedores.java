package br.dev.deolho.fundo;

import br.dev.deolho.fundo.dossie.Classificacao;
import br.dev.deolho.fundo.dossie.Documentos;
import br.dev.deolho.fundo.dossie.Inventario;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Importa o dossiê de devedores de um diretório local ({@code --devedores.dir}) com {@code inventario.json},
 * {@code documentos.json} e o XML de cada Informe Mensal ({@code <id>.xml}, opcional: o que faltar é lido do JSON, com
 * nota). A classificação dos trechos vem do classpath ({@code devedores/classificacao-trechos.csv}), versionada com o
 * código. Rodar de novo com os mesmos arquivos não grava evento nenhum em dobro.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-devedores", havingValue = "true")
class ImportarDevedores implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarDevedores.class);
    static final String CLASSIFICACAO = "devedores/classificacao-trechos.csv";

    private final DossieDevedores dossie;

    ImportarDevedores(DossieDevedores dossie) {
        this.dossie = dossie;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        var dir = args.getOptionValues("devedores.dir");
        if (dir == null || dir.isEmpty()) throw new IllegalArgumentException("Use --devedores.dir=<diretório>");
        var r = importar(dossie, Path.of(dir.getFirst()));
        log.info(
                "Dossiê de devedores: {} devedor(es), {} evento(s) novo(s), {} igual(is) ao já gravado, {} trecho(s)"
                        + " citado(s) novo(s)",
                r.devedores(),
                r.eventosNovos(),
                r.eventosIguais(),
                r.citadosNovos());
    }

    static DossieDevedores.Resultado importar(DossieDevedores dossie, Path dir) throws IOException {
        try (InputStream in = ImportarDevedores.class.getClassLoader().getResourceAsStream(CLASSIFICACAO)) {
            if (in == null) throw new IOException("Classificação ausente: " + CLASSIFICACAO);
            return importar(dossie, dir, in.readAllBytes());
        }
    }

    /** Com a classificação dada (os testes usam um recorte da versionada). */
    static DossieDevedores.Resultado importar(DossieDevedores dossie, Path dir, byte[] csv) throws IOException {
        var inventario = Files.readAllBytes(dir.resolve("inventario.json"));
        var documentos = Files.readAllBytes(dir.resolve("documentos.json"));
        var devedores = Inventario.ler(inventario);
        var xmls = new HashMap<Long, byte[]>();
        try (var arquivos = Files.list(dir)) {
            for (var p : arquivos.toList()) {
                var nome = p.getFileName().toString();
                if (nome.matches("\\d+\\.xml"))
                    xmls.put(Long.parseLong(nome.substring(0, nome.length() - 4)), Files.readAllBytes(p));
            }
        }
        var leitura = Documentos.ler(
                documentos,
                Documentos.codigos(devedores),
                xmls,
                Classificacao.ler(new String(csv, StandardCharsets.UTF_8)));
        for (var fora : leitura.foraDoInventario())
            log.info("Fora do inventário (código sem devedor na carta): {}", fora);
        var geradoEm = new ObjectMapper().readTree(documentos).path("gerado_em").asText(null);
        return dossie.gravar(
                devedores,
                leitura,
                new DossieDevedores.Arquivo("inventario.json", sha256(inventario), null),
                List.of(
                        new DossieDevedores.Arquivo("documentos.json", sha256(documentos), geradoEm),
                        new DossieDevedores.Arquivo("classificacao-trechos.csv", sha256(csv), null)));
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
