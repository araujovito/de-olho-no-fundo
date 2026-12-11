package br.dev.deolho.fundo;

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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Importa a cadeia societária do FRE (docs/itausa-fre.md): um ZIP anual por vez, para as companhias do universo já
 * importado ({@code ./scripts/importar-companhias.sh}) e para a camada funda Itaúsa.
 *
 * <ul>
 *   <li>{@code --fre.ano=AAAA} (repetível): os anos; padrão de 2023 a 2026.
 *   <li>{@code --fre.dir}: lê {@code fre_cia_aberta_AAAA.zip} de um diretório local; a proveniência continua sendo a
 *       URL da CVM, o SHA-256 é o dos bytes lidos e a coleta é a data do arquivo.
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-fre", havingValue = "true")
class ImportarFreSocietario implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarFreSocietario.class);
    static final List<Integer> ANOS = List.of(2023, 2024, 2025, 2026);
    private static final Duration PAUSA = Duration.ofMillis(1500);
    private final FreCvm leitor;
    private final FreSocietario banco;
    private final Companhias companhias;
    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12)).build();

    ImportarFreSocietario(FreCvm leitor, FreSocietario banco, Companhias companhias) {
        this.leitor = leitor;
        this.banco = banco;
        this.companhias = companhias;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var dir = args.getOptionValues("fre.dir");
        var local = dir == null ? null : Path.of(dir.getFirst());
        var anos = new ArrayList<Integer>();
        var raw = args.getOptionValues("fre.ano");
        if (raw == null) anos.addAll(ANOS);
        else for (var a : raw) anos.add(Integer.parseInt(a));
        var universo = companhias.universo();
        if (universo.isEmpty())
            log.warn("Universo de companhias vazio: só a camada funda Itaúsa será importada"
                    + " (rode antes ./scripts/importar-companhias.sh)");
        int falhas = 0;
        for (var ano : anos) {
            try {
                var nome = "fre_cia_aberta_" + ano + ".zip";
                byte[] bytes;
                Instant coleta;
                if (local != null) {
                    var caminho = local.resolve(nome);
                    if (Files.size(caminho) > FreCvm.LIMITE_ZIP) throw new IOException("Arquivo acima do limite");
                    bytes = Files.readAllBytes(caminho);
                    coleta = Files.getLastModifiedTime(caminho).toInstant();
                } else {
                    bytes = baixar(FreCvm.fonte(ano));
                    coleta = Instant.now();
                }
                var lote = leitor.ler(bytes, ano, universo, coleta);
                var g = banco.gravar(lote);
                log.info(
                        "FRE {}: sha256={} {} entregas ({} novas), {} documentos com conteúdo ({} novos), camada funda"
                                + " Itaúsa com {} CNPJs",
                        ano,
                        lote.sha256(),
                        lote.entregas().size(),
                        g.entregasNovas(),
                        lote.documentos().size(),
                        g.documentosNovos(),
                        lote.camadaFunda().size());
                for (var r : lote.recusas())
                    log.warn("FRE {} documento {} recusado: {}", ano, r.idDocumento(), r.motivo());
                falhas += lote.recusas().size();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw e;
            } catch (Exception e) {
                log.error("FRE {} não aplicado: {}", ano, e.getMessage());
                falhas++;
            }
        }
        if (falhas > 0) throw new IllegalStateException(falhas + " arquivo(s) ou documento(s) falharam");
    }

    private byte[] baixar(URI url) throws Exception {
        Thread.sleep(PAUSA);
        var req = HttpRequest.newBuilder(url)
                .timeout(Duration.ofSeconds(180))
                .header("User-Agent", "de-olho-no-fundo")
                .GET()
                .build();
        var resp = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
        try (var corpo = resp.body()) {
            if (resp.statusCode() != 200) throw new IOException("CVM HTTP " + resp.statusCode() + " em " + url);
            var bytes = corpo.readNBytes(FreCvm.LIMITE_ZIP + 1);
            if (bytes.length > FreCvm.LIMITE_ZIP) throw new IOException("Arquivo acima do limite: " + url);
            return bytes;
        }
    }
}
