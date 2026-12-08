package br.dev.deolho.fundo;

import br.dev.deolho.fundo.fator.Catalogo;
import br.dev.deolho.fundo.fator.Documento;
import br.dev.deolho.fundo.fator.Lote;
import br.dev.deolho.fundo.fator.PrecosAnp;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Importa as séries de fatores externos (docs/fatores-externos.md), um arquivo por vez, com pausa entre downloads.
 *
 * <ul>
 *   <li>{@code --fatores.fontes=enso,pinksheet,anp,conab}: quais importar (padrão: todas).
 *   <li>{@code --fatores.anp-desde=AAAA}: primeiro ano dos arquivos mensais de diesel da ANP (padrão: 2023, o
 *       primeiro com arquivo mensal).
 *   <li>{@code --fatores.dir}: lê de um diretório local, com o nome do arquivo no endereço oficial ({@code
 *       oni.ascii.txt}, {@code RONI.ascii.txt}, {@code LevantamentoGraos.txt}, {@code
 *       CMO-Historical-Data-Monthly.xlsx}, cada CSV mensal da ANP numa pasta com o ano, como no endereço: {@code
 *       2026/11-diesel-gnv.csv}) e as páginas de onde os links são tirados ({@code
 *       enso-probabilidades.html}, {@code commodity-markets.html}, {@code anp-serie-historica.html}). A proveniência
 *       continua sendo a URL oficial; a coleta é a data do arquivo.
 * </ul>
 *
 * Um arquivo que falha não impede os outros; no fim, a execução falha se algum falhou.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-fatores", havingValue = "true")
class ImportarFatores implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarFatores.class);
    static final List<String> FONTES = List.of("enso", "pinksheet", "anp", "conab");
    static final URI ONI = URI.create("https://www.cpc.ncep.noaa.gov/data/indices/oni.ascii.txt");
    static final URI RONI = URI.create("https://www.cpc.ncep.noaa.gov/data/indices/RONI.ascii.txt");
    static final URI PROBABILIDADES =
            URI.create("https://www.cpc.ncep.noaa.gov/products/analysis_monitoring/enso/roni/probabilities/");
    static final URI COMMODITY_MARKETS = URI.create("https://www.worldbank.org/en/research/commodity-markets");
    static final URI ANP = URI.create(Catalogo.ANP.pagina());
    static final URI CONAB =
            URI.create("https://portaldeinformacoes.conab.gov.br/downloads/arquivos/LevantamentoGraos.txt");
    private static final Pattern PLANILHA_MENSAL =
            Pattern.compile("href=\"([^\"]*/CMO-Historical-Data-Monthly\\.xlsx)\"");
    private static final int LIMITE = 64 * 1024 * 1024;
    private static final Duration PAUSA = Duration.ofMillis(1500);

    private final FatoresExternos fatores;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private Path local;
    private int falhas;

    ImportarFatores(FatoresExternos fatores) {
        this.fatores = fatores;
    }

    private record Arquivo(URI url, byte[] bytes, Instant coleta) {
        Documento documento(String licenca) {
            return Documento.de(url.toString(), bytes, coleta, licenca);
        }

        String texto() {
            return CsvCvm.texto(bytes);
        }
    }

    private interface Passo {
        Lote lote() throws Exception;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var dir = args.getOptionValues("fatores.dir");
        local = dir == null ? null : Path.of(dir.getFirst());
        var fontes = new ArrayList<String>();
        var pedidas = args.getOptionValues("fatores.fontes");
        if (pedidas == null) fontes.addAll(FONTES);
        else
            for (var p : pedidas)
                for (var f : p.split(",")) {
                    var fonte = f.strip().toLowerCase();
                    if (!FONTES.contains(fonte))
                        throw new IllegalArgumentException("Fonte desconhecida: " + f + " (use " + FONTES + ")");
                    if (!fontes.contains(fonte)) fontes.add(fonte);
                }
        var anpDesde = args.getOptionValues("fatores.anp-desde");
        int desde = anpDesde == null ? 2023 : Integer.parseInt(anpDesde.getFirst());

        for (var fonte : fontes)
            switch (fonte) {
                case "enso" -> {
                    var licenca = Catalogo.CPC.licenca();
                    importar("ONI", () -> {
                        var a = obter(ONI, "oni.ascii.txt");
                        return Lote.enso(a.documento(licenca), "enso-oni", a.texto());
                    });
                    importar("RONI", () -> {
                        var a = obter(RONI, "RONI.ascii.txt");
                        return Lote.enso(a.documento(licenca), "enso-roni", a.texto());
                    });
                    importar("probabilidades do ENSO", () -> {
                        var a = obter(PROBABILIDADES, "enso-probabilidades.html");
                        return Lote.probabilidades(a.documento(licenca), a.texto());
                    });
                }
                case "pinksheet" ->
                    importar("Pink Sheet", () -> {
                        var pagina = obter(COMMODITY_MARKETS, "commodity-markets.html");
                        var m = PLANILHA_MENSAL.matcher(pagina.texto());
                        if (!m.find()) throw new IOException("Página do Banco Mundial sem o link da planilha mensal");
                        var url = COMMODITY_MARKETS.resolve(m.group(1));
                        var a = obter(url, "CMO-Historical-Data-Monthly.xlsx");
                        return Lote.pinkSheet(a.documento(Catalogo.BANCO_MUNDIAL.licenca()), a.bytes());
                    });
                case "anp" -> {
                    List<URI> links;
                    try {
                        var pagina = obter(ANP, "anp-serie-historica.html");
                        links = PrecosAnp.linksDiesel(pagina.texto(), ANP, desde);
                    } catch (IOException e) {
                        log.error("Página da ANP não lida: {}", e.getMessage());
                        falhas++;
                        continue;
                    }
                    log.info("ANP: {} arquivo(s) mensais de diesel desde {}", links.size(), desde);
                    for (var link : links)
                        // o nome do arquivo se repete entre anos (precos-diesel-gnv-01.csv em 2023 e 2024)
                        importar("ANP " + link.getPath().replaceAll(".*/dsan/", ""), () -> {
                            var a = obter(link, link.getPath().replaceAll(".*/dsan/", ""));
                            return Lote.dieselAnp(a.documento(Catalogo.ANP.licenca()), a.texto());
                        });
                }
                default ->
                    importar("Conab", () -> {
                        var a = obter(CONAB, "LevantamentoGraos.txt");
                        return Lote.conab(a.documento(Catalogo.CONAB.licenca()), a.texto());
                    });
            }
        if (falhas > 0) throw new IllegalStateException(falhas + " arquivo(s) de fatores externos falharam");
    }

    private void importar(String descricao, Passo passo) throws InterruptedException {
        try {
            var lote = passo.lote();
            var r = fatores.gravar(lote);
            log.info(
                    "{}: {} ponto(s) novo(s), {} revisado(s), {} igual(is) ao já gravado ({})",
                    descricao,
                    r.novos(),
                    r.revisados(),
                    r.iguais(),
                    lote.documento().url());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (Exception e) {
            log.error("{} não importado: {}", descricao, e.getMessage());
            falhas++;
        }
    }

    private Arquivo obter(URI url, String nomeLocal) throws IOException, InterruptedException {
        if (local != null) {
            var caminho = local.resolve(nomeLocal);
            if (Files.size(caminho) > LIMITE) throw new IOException("Arquivo acima do limite: " + caminho);
            return new Arquivo(
                    url,
                    Files.readAllBytes(caminho),
                    Files.getLastModifiedTime(caminho).toInstant());
        }
        Thread.sleep(PAUSA);
        var req = HttpRequest.newBuilder(url)
                .timeout(Duration.ofSeconds(180))
                .header("User-Agent", "Mozilla/5.0 (compatible; de-olho-no-fundo)")
                .GET()
                .build();
        var resp = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
        try (var corpo = resp.body()) {
            if (resp.statusCode() != 200) throw new IOException("HTTP " + resp.statusCode() + " em " + url);
            var bytes = corpo.readNBytes(LIMITE + 1);
            if (bytes.length > LIMITE) throw new IOException("Arquivo acima do limite: " + url);
            if (bytes.length == 0) throw new IOException("Arquivo vazio: " + url);
            return new Arquivo(url, bytes, Instant.now());
        }
    }
}
