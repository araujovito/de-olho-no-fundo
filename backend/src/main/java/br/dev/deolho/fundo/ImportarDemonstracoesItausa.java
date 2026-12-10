package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.Formulario;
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
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Importa todas as contas da DFP e do ITR das companhias da camada funda Itaúsa ({@code itausa/camada-funda.json}),
 * um ZIP anual por vez, com pausa entre downloads. Importador próprio, separado do {@code ImportarCompanhias}: a
 * camada funda não depende do universo de bolsa nem do cadastro.
 *
 * <ul>
 *   <li>{@code --demonstracoes.conjuntos=dfp,itr}: quais importar (padrão: os dois).
 *   <li>{@code --demonstracoes.ano=AAAA} (repetível): os anos. Sem ele: DFP de 2021 a 2025 e ITR de 2021 a 2026 (a
 *       DFP de 2026 só sai em 2027).
 *   <li>{@code --demonstracoes.dir}: lê de um diretório local com os nomes da CVM ({@code dfp_cia_aberta_AAAA.zip},
 *       {@code itr_cia_aberta_AAAA.zip}); a proveniência continua sendo a URL da CVM, o SHA-256 é o dos bytes lidos e a
 *       coleta é a data do arquivo.
 * </ul>
 *
 * <p>Rodar de novo não grava nada em dobro. Um documento recusado não impede os outros, mas a importação termina
 * com falha para ninguém tomar a base como completa.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-itausa-demonstracoes", havingValue = "true")
class ImportarDemonstracoesItausa implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarDemonstracoesItausa.class);
    static final Map<String, List<Integer>> ANOS_PADRAO = Map.of(
            "dfp", List.of(2021, 2022, 2023, 2024, 2025),
            "itr", List.of(2021, 2022, 2023, 2024, 2025, 2026));
    static final List<String> CONJUNTOS = List.of("dfp", "itr");
    private static final Duration PAUSA = Duration.ofMillis(1500);
    private final DemonstracoesCvm leitor;
    private final DemonstracoesCompletas banco;
    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12)).build();

    ImportarDemonstracoesItausa(DemonstracoesCvm leitor, DemonstracoesCompletas banco) {
        this.leitor = leitor;
        this.banco = banco;
    }

    private record Arquivo(byte[] bytes, Instant coleta) {}

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var dir = args.getOptionValues("demonstracoes.dir");
        var local = dir == null ? null : Path.of(dir.getFirst());
        var raw = args.getOptionValues("demonstracoes.ano");
        List<Integer> anosPedidos = null;
        if (raw != null) {
            anosPedidos = new ArrayList<>();
            for (var a : raw) anosPedidos.add(Integer.parseInt(a));
        }
        var conjuntos = new ArrayList<String>();
        var pedidos = args.getOptionValues("demonstracoes.conjuntos");
        if (pedidos == null) conjuntos.addAll(CONJUNTOS);
        else
            for (var p : pedidos)
                for (var c : p.split(",")) {
                    var conjunto = c.strip().toLowerCase();
                    if (!CONJUNTOS.contains(conjunto))
                        throw new IllegalArgumentException("Conjunto desconhecido: " + c + " (use dfp ou itr)");
                    if (!conjuntos.contains(conjunto)) conjuntos.add(conjunto);
                }
        var cnpjs = banco.cnpjs();
        log.info("Camada funda Itaúsa: {} companhias com demonstrações na CVM", cnpjs.size());
        int falhas = 0;
        for (var conjunto : conjuntos)
            for (var ano : anosPedidos == null ? ANOS_PADRAO.get(conjunto) : anosPedidos) {
                var formulario = Formulario.valueOf(conjunto.toUpperCase());
                try {
                    var zip = obter(local, formulario.zip(ano), DemonstracoesCvm.fonte(formulario, ano));
                    var lote = leitor.ler(formulario, zip.bytes(), ano, cnpjs, zip.coleta());
                    var r = banco.gravar(lote);
                    log.info(
                            "{} {}: {} entregas no índice ({} novas), {} versões com contas ({} novas, {} contas)",
                            formulario,
                            ano,
                            lote.entregas().size(),
                            r.entregasNovas(),
                            lote.documentos().size(),
                            r.versoesComContasNovas(),
                            r.contasNovas());
                    for (var x : lote.recusas())
                        log.warn("{} {} recusado: {} {}", formulario, ano, x.chave(), x.motivo());
                    falhas += lote.recusas().size();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw e;
                } catch (Exception e) {
                    log.error("{} {} não aplicado: {}", formulario, ano, e.getMessage());
                    falhas++;
                }
            }
        if (falhas > 0) throw new IllegalStateException(falhas + " arquivo(s) ou documento(s) falharam");
    }

    private Arquivo obter(Path local, String nome, URI url) throws Exception {
        if (local != null) {
            var caminho = local.resolve(nome);
            if (Files.size(caminho) > CompanhiasCvm.LIMITE_ZIP)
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
            var bytes = corpo.readNBytes(CompanhiasCvm.LIMITE_ZIP + 1);
            if (bytes.length > CompanhiasCvm.LIMITE_ZIP) throw new IOException("Arquivo acima do limite: " + url);
            return new Arquivo(bytes, Instant.now());
        }
    }
}
