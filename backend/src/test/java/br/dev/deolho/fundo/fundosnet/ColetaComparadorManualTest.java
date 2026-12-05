package br.dev.deolho.fundo.fundosnet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

/**
 * Coleta manual dos documentos do comparador de rastreabilidade ({@code docs/comparador.md}), com o mesmo cliente
 * e o mesmo ritmo do coletor ({@code docs/fontes.md}): uma chamada por vez, intervalo mínimo entre elas, espera
 * crescente, e nunca baixar de novo um arquivo que já está na pasta.
 *
 * <p>Só roda com {@code COMPARADOR_COLETAR=<pasta>}; os arquivos são do administrador e da gestora de cada fundo e
 * ficam fora do Git. Para cada fundo e trimestre, baixa a CDA ativa e o Relatório Gerencial ativo do mesmo mês e
 * grava {@code <pasta>/<fundo>/cda-AAAA-MM.xml}, {@code relatorio-AAAA-MM.pdf} e uma linha em
 * {@code manifesto.tsv} (id, versão, entrega, SHA-256).
 */
@Tag("documentos-oficiais")
class ColetaComparadorManualTest {
    private static final Map<String, String> FUNDOS = Map.of(
            "rura11", "42479593000160",
            "knca11", "41745701000137",
            "xpag11", "43741189000186");
    private static final List<YearMonth> TRIMESTRES =
            List.of(YearMonth.of(2025, 12), YearMonth.of(2026, 3), YearMonth.of(2026, 6), YearMonth.of(2026, 9));

    @Test
    void coletar() throws IOException, InterruptedException {
        var destino = System.getenv("COMPARADOR_COLETAR");
        assumeTrue(destino != null && !destino.isBlank(), "coleta real só com COMPARADOR_COLETAR");
        var config = new PropriedadesFundosNet(
                URI.create("https://fnet.bmfbovespa.com.br/fnet"),
                Duration.ofMillis(2500),
                4,
                Duration.ofSeconds(2),
                100,
                Duration.ofSeconds(60),
                DataSize.ofMegabytes(20));
        var http = HttpClient.newBuilder()
                .connectTimeout(config.timeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        var cliente = new ClienteFundosNet(config, http, Tempo.SISTEMA);
        var manifesto = Path.of(destino, "manifesto.tsv");
        Files.createDirectories(manifesto.getParent());

        for (var fundo :
                FUNDOS.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            var pasta = Files.createDirectories(Path.of(destino, fundo.getKey()));
            var listados = cliente.listar(fundo.getValue());
            for (var mes : TRIMESTRES) {
                for (var tipo : TipoColetado.values()) {
                    var nome = (tipo == TipoColetado.CDA ? "cda-" : "relatorio-")
                            + mes
                            + (tipo.formato() == Formato.XML ? ".xml" : ".pdf");
                    var arquivo = pasta.resolve(nome);
                    if (Files.exists(arquivo)) continue;
                    var ativo = listados.stream()
                            .filter(d -> tipo.rotulo().equals(d.tipo())
                                    && mes.equals(d.competencia())
                                    && "AC".equals(d.status()))
                            .max(Comparator.comparingInt(DocumentoListado::versao)
                                    .thenComparing(DocumentoListado::dataEntrega));
                    if (ativo.isEmpty()) {
                        Files.writeString(
                                manifesto,
                                String.join("\t", fundo.getKey(), tipo.name(), mes.toString(), "AUSENTE") + "\n",
                                StandardOpenOption.CREATE,
                                StandardOpenOption.APPEND);
                        continue;
                    }
                    var d = ativo.get();
                    var baixado = cliente.baixar(d.id());
                    assertThat(baixado.formato()).as("formato do id %s", d.id()).isEqualTo(tipo.formato());
                    Files.write(arquivo, baixado.conteudo());
                    Files.writeString(
                            manifesto,
                            String.join(
                                            "\t",
                                            fundo.getKey(),
                                            tipo.name(),
                                            mes.toString(),
                                            String.valueOf(d.id()),
                                            String.valueOf(d.versao()),
                                            d.dataEntrega().toString(),
                                            baixado.sha256(),
                                            baixado.coletadoEm().toString(),
                                            baixado.fonte().toString())
                                    + "\n",
                            StandardOpenOption.CREATE,
                            StandardOpenOption.APPEND);
                }
            }
        }
    }
}
