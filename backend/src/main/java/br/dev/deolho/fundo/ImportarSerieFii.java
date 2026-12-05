package br.dev.deolho.fundo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Importa os informes mensal e trimestral do período FII, um ZIP anual por vez e com pausa entre downloads.
 * Sem {@code --fundo.ano}, importa 2022 a 2025, os anos em que o RURA11 consta nesses arquivos.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-serie-fii", havingValue = "true")
class ImportarSerieFii implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarSerieFii.class);
    static final List<Integer> ANOS_FII = List.of(2022, 2023, 2024, 2025);
    private static final Duration PAUSA = Duration.ofMillis(1500);
    private final InformeFiiCvm parser;
    private final SerieLonga banco;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12)).build();

    ImportarSerieFii(InformeFiiCvm parser, SerieLonga banco) {
        this.parser = parser;
        this.banco = banco;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var raw = args.getOptionValues("fundo.ano");
        List<Integer> anos = new ArrayList<>();
        if (raw == null) anos.addAll(ANOS_FII);
        else for (var a : raw) anos.add(Integer.parseInt(a));
        int falhas = 0;
        for (var ano : anos) {
            try {
                int meses = banco.gravarMensal(parser.lerMensal(baixar(InformeFiiCvm.fonteMensal(ano)), ano, Instant.now()));
                log.info("Informe mensal FII RURA11: ano={}, novas versões={}", ano, meses);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw e;
            } catch (Exception e) {
                log.error("Informe mensal FII {} não aplicado: {}", ano, e.getMessage());
                falhas++;
            }
            try {
                int tri = banco.gravarTrimestral(parser.lerTrimestral(baixar(InformeFiiCvm.fonteTrimestral(ano)), ano,
                        Instant.now()));
                log.info("Informe trimestral FII RURA11: ano={}, novas versões={}", ano, tri);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw e;
            } catch (Exception e) {
                log.error("Informe trimestral FII {} não aplicado: {}", ano, e.getMessage());
                falhas++;
            }
        }
        if (falhas > 0) throw new IllegalStateException(falhas + " arquivo(s) falharam");
    }

    private byte[] baixar(URI url) throws Exception {
        Thread.sleep(PAUSA);
        var req = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(90))
                .header("User-Agent", "de-olho-no-fundo").GET().build();
        var resp = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
        try (var corpo = resp.body()) {
            if (resp.statusCode() != 200) throw new IOException("CVM HTTP " + resp.statusCode() + " em " + url);
            var bytes = corpo.readNBytes(InformeFiiCvm.LIMITE_ZIP + 1);
            if (bytes.length > InformeFiiCvm.LIMITE_ZIP) throw new IOException("Arquivo acima do limite: " + url);
            return bytes;
        }
    }
}
