package br.dev.deolho.fundo;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Importa o universo de companhias (cadastro da CVM) e, para ele, a camada larga da DFP e do ITR e os fatos relevantes
 * e comunicados do IPE, um ZIP anual por vez, com pausa entre downloads.
 *
 * <ul>
 *   <li>{@code --companhias.conjuntos=dfp,itr,ipe}: quais importar (padrão: os três). O cadastro é lido sempre.
 *   <li>{@code --companhias.ano=AAAA} (repetível): os anos, para todos os conjuntos pedidos. Sem ele, cada conjunto
 *       usa os seus anos padrão: DFP de 2023 a 2025, ITR de 2023 a 2026 e IPE de 2024 a 2026.
 *   <li>{@code --companhias.dir}: lê os arquivos de um diretório local com os mesmos nomes da CVM
 *       ({@code cad_cia_aberta.csv}, {@code dfp_cia_aberta_AAAA.zip}, {@code itr_...}, {@code ipe_...}); a
 *       proveniência continua sendo a URL da CVM, o SHA-256 é o dos bytes lidos e a coleta é a data do arquivo.
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-companhias", havingValue = "true")
class ImportarCompanhias implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarCompanhias.class);
    static final List<Integer> ANOS = List.of(2023, 2024, 2025);
    static final Map<String, List<Integer>> ANOS_PADRAO = Map.of(
            "dfp", ANOS,
            "itr", List.of(2023, 2024, 2025, 2026),
            "ipe", List.of(2024, 2025, 2026));
    static final List<String> CONJUNTOS = List.of("dfp", "itr", "ipe");
    private static final Duration PAUSA = Duration.ofMillis(1500);
    private final CompanhiasCvm leitor;
    private final Companhias banco;
    private final CompanhiasTrimestrais trimestrais;
    private final FatosRelevantes fatos;
    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12)).build();

    ImportarCompanhias(
            CompanhiasCvm leitor, Companhias banco, CompanhiasTrimestrais trimestrais, FatosRelevantes fatos) {
        this.leitor = leitor;
        this.banco = banco;
        this.trimestrais = trimestrais;
        this.fatos = fatos;
    }

    private record Arquivo(byte[] bytes, Instant coleta) {}

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var dir = args.getOptionValues("companhias.dir");
        var local = dir == null ? null : Path.of(dir.getFirst());
        var raw = args.getOptionValues("companhias.ano");
        List<Integer> anosPedidos = null;
        if (raw != null) {
            anosPedidos = new ArrayList<>();
            for (var a : raw) anosPedidos.add(Integer.parseInt(a));
        }
        var conjuntos = new ArrayList<String>();
        var pedidos = args.getOptionValues("companhias.conjuntos");
        if (pedidos == null) conjuntos.addAll(CONJUNTOS);
        else
            for (var p : pedidos)
                for (var c : p.split(",")) {
                    var conjunto = c.strip().toLowerCase();
                    if (!CONJUNTOS.contains(conjunto))
                        throw new IllegalArgumentException("Conjunto desconhecido: " + c + " (use dfp, itr ou ipe)");
                    if (!conjuntos.contains(conjunto)) conjuntos.add(conjunto);
                }

        var cadastro = obter(local, "cad_cia_aberta.csv", CompanhiasCvm.FONTE_CADASTRO, CompanhiasCvm.LIMITE_CADASTRO);
        var lote = leitor.lerCadastro(cadastro.bytes(), cadastro.coleta());
        log.info(
                "Universo de companhias: {} de {} linhas do cadastro satisfazem o critério",
                banco.gravarUniverso(lote),
                lote.linhasNoCadastro());
        var universo = banco.universo();
        int falhas = 0;
        for (var conjunto : conjuntos)
            for (var ano : anosPedidos == null ? ANOS_PADRAO.get(conjunto) : anosPedidos) {
                try {
                    falhas += importar(conjunto, ano, local, universo);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw e;
                } catch (Exception e) {
                    log.error("{} {} não aplicado: {}", conjunto.toUpperCase(), ano, e.getMessage());
                    falhas++;
                }
            }
        if (falhas > 0) throw new IllegalStateException(falhas + " arquivo(s) ou documento(s) falharam");
    }

    /** Importa um ZIP anual; devolve quantos documentos foram recusados. */
    private int importar(String conjunto, int ano, Path local, Set<String> universo) throws Exception {
        switch (conjunto) {
            case "dfp" -> {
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
                for (var r : dfp.recusas()) log.warn("DFP {} recusada: {} {}", ano, r.chave(), r.motivo());
                return dfp.recusas().size();
            }
            case "itr" -> {
                var zip = obter(
                        local, "itr_cia_aberta_" + ano + ".zip", CompanhiasCvm.fonteItr(ano), CompanhiasCvm.LIMITE_ZIP);
                var itr = leitor.lerItr(zip.bytes(), ano, universo, zip.coleta());
                int novas = trimestrais.gravarItr(itr);
                log.info(
                        "ITR {}: {} entregas no índice, {} documentos lidos, {} versões novas",
                        ano,
                        itr.entregas().size(),
                        itr.camadas().size(),
                        novas);
                for (var r : itr.recusas()) log.warn("ITR {} recusado: {} {}", ano, r.chave(), r.motivo());
                return itr.recusas().size();
            }
            default -> {
                var zip = obter(
                        local, "ipe_cia_aberta_" + ano + ".zip", CompanhiasCvm.fonteIpe(ano), CompanhiasCvm.LIMITE_ZIP);
                var ipe = leitor.lerIpe(zip.bytes(), ano, universo, zip.coleta());
                log.info(
                        "IPE {}: {} fatos relevantes e comunicados do universo, {} novos",
                        ano,
                        ipe.documentos().size(),
                        fatos.gravarIpe(ipe));
                return 0;
            }
        }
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
