package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.governanca.Formulario;
import br.dev.deolho.fundo.companhia.governanca.LeitorRecompra;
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
 * Importa a governança da camada funda da Itaúsa: FRE, FCA, CGVN e VLMO de 2023 a 2026 e o arquivo de recompras.
 *
 * <ul>
 *   <li>{@code --governanca.ano=AAAA} (repetível): os anos dos formulários (padrão: 2023 a 2026).
 *   <li>{@code --governanca.dir}: lê os arquivos de um diretório local com os nomes da CVM; a proveniência continua a
 *       URL da CVM, o SHA-256 é o dos bytes lidos e a coleta é a data do arquivo.
 * </ul>
 *
 * A ordem dos formulários não importa: a consulta junta o FCA (códigos de negociação) e o VLMO na hora de servir.
 * Rodar de novo não grava nada em dobro. Uma entrega duplicada no índice é recusada e fica no log, sem parar o resto.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-itausa-governanca", havingValue = "true")
class ImportarGovernanca implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarGovernanca.class);
    static final List<Integer> ANOS = List.of(2023, 2024, 2025, 2026);
    private static final Duration PAUSA = Duration.ofMillis(1500);
    private final GovernancaCvm leitor;
    private final Governanca banco;
    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12)).build();

    ImportarGovernanca(GovernancaCvm leitor, Governanca banco) {
        this.leitor = leitor;
        this.banco = banco;
    }

    private record Arquivo(byte[] bytes, Instant coleta) {}

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var dir = args.getOptionValues("governanca.dir");
        var local = dir == null ? null : Path.of(dir.getFirst());
        var anos = new ArrayList<Integer>();
        var pedidos = args.getOptionValues("governanca.ano");
        if (pedidos == null) anos.addAll(ANOS);
        else for (var a : pedidos) anos.add(Integer.parseInt(a));
        var cnpjs = banco.escopo().cnpjs();
        int recusas = 0;
        for (var ano : anos)
            for (var f : List.of(Formulario.FRE, Formulario.FCA, Formulario.CGVN, Formulario.VLMO)) {
                var zip = obter(local, f.zip(ano), GovernancaCvm.fonte(f, ano));
                var r =
                        switch (f) {
                            case FRE -> banco.gravarFre(leitor.lerFre(zip.bytes(), ano, cnpjs, zip.coleta()));
                            case FCA -> banco.gravarFca(leitor.lerFca(zip.bytes(), ano, cnpjs, zip.coleta()));
                            case CGVN -> banco.gravarCgvn(leitor.lerCgvn(zip.bytes(), ano, cnpjs, zip.coleta()));
                            case VLMO -> banco.gravarVlmo(leitor.lerVlmo(zip.bytes(), ano, cnpjs, zip.coleta()));
                        };
                log.info(
                        "{} {}: {} entregas novas no índice, {} documentos com detalhe novo",
                        f,
                        ano,
                        r.entregasNovas(),
                        r.detalhesNovos());
                for (var m : r.recusas()) log.warn("{} {} recusado: {}", f, ano, m);
                recusas += r.recusas().size();
            }
        var zip = obter(local, LeitorRecompra.ZIP, GovernancaCvm.FONTE_RECOMPRA);
        var lote = leitor.lerRecompra(zip.bytes(), cnpjs, zip.coleta());
        log.info(
                "Recompras: {} programas da camada funda, {} leituras novas",
                lote.programas().size(),
                banco.gravarRecompras(lote));
        // recusa de entrega duplicada no índice não para a importação; fica no log
        if (recusas > 0) log.warn("{} entrega(s) ou detalhe(s) recusados", recusas);
    }

    private Arquivo obter(Path local, String nome, URI url) throws Exception {
        if (local != null) {
            var caminho = local.resolve(nome);
            if (Files.size(caminho) > GovernancaCvm.LIMITE_ZIP)
                throw new IOException("Arquivo acima do limite: " + caminho);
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
            var bytes = corpo.readNBytes(GovernancaCvm.LIMITE_ZIP + 1);
            if (bytes.length > GovernancaCvm.LIMITE_ZIP) throw new IOException("Arquivo acima do limite: " + url);
            return new Arquivo(bytes, Instant.now());
        }
    }
}
