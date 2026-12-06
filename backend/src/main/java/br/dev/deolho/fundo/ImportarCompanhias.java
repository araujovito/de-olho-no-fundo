package br.dev.deolho.fundo;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Importa o universo de companhias (cadastro da CVM) e a camada larga da DFP, um ZIP anual por vez, com pausa entre
 * downloads. Sem {@code --companhias.ano}, importa 2023 a 2025. Com {@code --companhias.dir}, lê os arquivos de um
 * diretório local com os mesmos nomes da CVM ({@code cad_cia_aberta.csv}, {@code dfp_cia_aberta_AAAA.zip}); a
 * proveniência continua sendo a URL da CVM, o SHA-256 é o dos bytes lidos e a coleta é a data do arquivo.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-companhias", havingValue = "true")
class ImportarCompanhias implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarCompanhias.class);
    static final List<Integer> ANOS = List.of(2023, 2024, 2025);
    private static final Duration PAUSA = Duration.ofMillis(1500);
    private final CompanhiasCvm leitor;
    private final Companhias banco;
    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12)).build();

    ImportarCompanhias(CompanhiasCvm leitor, Companhias banco) {
        this.leitor = leitor;
        this.banco = banco;
    }

    private record Arquivo(byte[] bytes, Instant coleta) {}

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var dir = args.getOptionValues("companhias.dir");
        var local = dir == null ? null : Path.of(dir.getFirst());
        var raw = args.getOptionValues("companhias.ano");
        List<Integer> anos = new ArrayList<>();
        if (raw == null) anos.addAll(ANOS);
        else for (var a : raw) anos.add(Integer.parseInt(a));

        var cadastro = obter(local, "cad_cia_aberta.csv", CompanhiasCvm.FONTE_CADASTRO, CompanhiasCvm.LIMITE_CADASTRO);
        var lote = leitor.lerCadastro(cadastro.bytes(), cadastro.coleta());
        log.info(
                "Universo de companhias: {} de {} linhas do cadastro satisfazem o critério",
                banco.gravarUniverso(lote),
                lote.linhasNoCadastro());
        var universo = banco.universo();
        int falhas = 0;
        for (var ano : anos) {
            try {
                var zip = obter(
                        local, "dfp_cia_aberta_" + ano + ".zip", CompanhiasCvm.fonteDfp(ano), CompanhiasCvm.LIMITE_ZIP);
                var dfp = leitor.lerDfp(zip.bytes(), ano, universo, zip.coleta());
                int novas = banco.gravarDfp(dfp);
                log.info(
                        "DFP {}: {} entregas no índice, {} documentos lidos, {} versões novas",
                        ano,
                        dfp.entregas().size(),
                        dfp.camadas().size(),
                        novas);
                for (var r : dfp.recusas()) {
                    log.warn("DFP {} recusada: {} {}", ano, r.chave(), r.motivo());
                    falhas++;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw e;
            } catch (Exception e) {
                log.error("DFP {} não aplicada: {}", ano, e.getMessage());
                falhas++;
            }
        }
        if (falhas > 0) throw new IllegalStateException(falhas + " arquivo(s) ou documento(s) falharam");
    }

    private Arquivo obter(Path local, String nome, URI url, int limite) throws Exception {
        if (local != null) {
            var caminho = local.resolve(nome);
            if (Files.size(caminho) > limite) throw new IOException("Arquivo acima do limite: " + caminho);
            return new Arquivo(
                    Files.readAllBytes(caminho),
                    Files.getLastModifiedTime(caminho).toInstant());
        }
        Thread.sleep(PAUSA);
        var req = HttpRequest.newBuilder(url)
                .timeout(Duration.ofSeconds(180))
                .header("User-Agent", "de-olho-no-fundo")
                .GET()
                .build();
        var resp = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
        try (var corpo = resp.body()) {
            if (resp.statusCode() != 200) throw new IOException("CVM HTTP " + resp.statusCode() + " em " + url);
            var bytes = corpo.readNBytes(limite + 1);
            if (bytes.length > limite) throw new IOException("Arquivo acima do limite: " + url);
            return new Arquivo(bytes, Instant.now());
        }
    }
}
