package br.dev.deolho.fundo.carteira.rastreabilidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.cda.LeitorCda;
import br.dev.deolho.fundo.carteira.conciliacao.MotorConciliacao;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao;
import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.*;
import org.junit.jupiter.api.Test;

/**
 * O comparador nos documentos oficiais dos três fundos, lidos de {@code COMPARADOR_FIXTURES} (uma pasta por fundo,
 * em minúsculas, com {@code cda-AAAA-MM.xml} e {@code relatorio-AAAA-MM.pdf}; ver {@code ColetaComparadorManualTest}).
 * Tolerâncias calibradas no RURA11 e aplicadas sem reajuste. O detalhe vai para {@code target/comparador-oficial.md}.
 */
class ComparadorDocumentosOficiaisTest {
    static final List<YearMonth> TRIMESTRES =
            List.of(YearMonth.of(2025, 12), YearMonth.of(2026, 3), YearMonth.of(2026, 6), YearMonth.of(2026, 9));

    static Optional<Path> diretorio() {
        var dir = System.getenv("COMPARADOR_FIXTURES");
        return dir == null || dir.isBlank() ? Optional.empty() : Optional.of(Path.of(dir));
    }

    /** % do PL rastreável, conferido em 05/12/2026 (docs/comparador.md). Uma linha perdida na leitura muda o número. */
    static final Map<String, List<String>> ESPERADO = Map.of(
            "RURA11", List.of("86.29", "85.82", "79.10", "80.56"),
            "KNCA11", List.of("96.80", "90.81", "83.12", "85.98"),
            "XPAG11", List.of("79.33", "82.12", "76.92", "79.91"));

    record Trimestre(FundoComparado fundo, YearMonth mes, Rastreabilidade medida, ResultadoConciliacao conciliacao) {}

    static Trimestre medir(Path dir, FundoComparado fundo, YearMonth mes) throws IOException {
        var pasta = dir.resolve(fundo.ticker().toLowerCase(Locale.ROOT));
        var xml = pasta.resolve("cda-" + mes + ".xml");
        var pdf = pasta.resolve("relatorio-" + mes + ".pdf");
        if (!Files.exists(xml) || !Files.exists(pdf))
            return new Trimestre(fundo, mes, Rastreabilidade.ausente(mes, Optional.empty(), "arquivo ausente"), null);
        var cda = new LeitorCda().ler(Files.readAllBytes(xml), xml.toString());
        try {
            var relatorio =
                    new ExtratorRelatorioGerencial().extrair(Files.readAllBytes(pdf), pdf.toString(), fundo.perfil());
            var r = new MotorConciliacao().conciliar(cda, relatorio);
            return new Trimestre(fundo, mes, Rastreabilidade.medir(cda, relatorio, r), r);
        } catch (DocumentoRecusado e) {
            return new Trimestre(
                    fundo, mes, Rastreabilidade.recusada(mes, cda.patrimonioLiquido(), e.getMessage()), null);
        }
    }

    @Test
    void tresFundosNosQuatroTrimestres() throws IOException {
        var dir = diretorio();
        assumeTrue(dir.isPresent(), "documentos oficiais do comparador são opcionais");
        var md = new StringBuilder(
                "| Fundo | Trimestre | Situação | PL CDA (R$ mi) | Conciliado (R$ mi) | % PL | % PL só crédito | Pares | Linhas |\n|---|---|---|---|---|---|---|---|---|\n");
        var detalhe = new StringBuilder();
        var medidas = new HashMap<String, List<Rastreabilidade>>();
        for (var fundo : FundoComparado.TODOS)
            for (var mes : TRIMESTRES) {
                var t = medir(dir.get(), fundo, mes);
                var m = t.medida();
                medidas.computeIfAbsent(fundo.ticker(), k -> new ArrayList<>()).add(m);
                md.append("| ")
                        .append(fundo.ticker())
                        .append(" | ")
                        .append(mes)
                        .append(" | ")
                        .append(m.situacao())
                        .append(" | ")
                        .append(m.plCda()
                                .map(ComparadorDocumentosOficiaisTest::mi)
                                .orElse("-"))
                        .append(" | ")
                        .append(mi(m.valorConciliado()))
                        .append(" | ")
                        .append(m.percentualDoPl()
                                .map(BigDecimal::toPlainString)
                                .orElse("-"))
                        .append(" | ")
                        .append(m.percentualCreditoDoPl()
                                .map(BigDecimal::toPlainString)
                                .orElse("-"))
                        .append(" | ")
                        .append(m.pares())
                        .append(" | ")
                        .append(m.linhasRelatorio())
                        .append(" |\n");
                detalhe.append("\n### ")
                        .append(fundo.ticker())
                        .append(' ')
                        .append(mes)
                        .append("\n\n");
                if (!m.motivo().isBlank())
                    detalhe.append("Motivo: ").append(m.motivo()).append("\n\n");
                if (t.conciliacao() != null) {
                    var r = t.conciliacao();
                    detalhe.append("Fração conciliada (lado do relatório): ")
                            .append(r.fracaoConciliada())
                            .append("; por etapa: ");
                    r.porEtapa().forEach(e -> detalhe.append(e.etapa().numero)
                            .append("=")
                            .append(e.pares())
                            .append("/")
                            .append(e.valorMilhoes())
                            .append(" "));
                    detalhe.append("\n\nSobras do relatório:\n\n");
                    r.sobrasRelatorio().forEach(s -> detalhe.append("- ")
                            .append(s.linha().devedor().orElse("?"))
                            .append(" [")
                            .append(s.linha().tipoInformado())
                            .append(" ")
                            .append(s.linha().indexador())
                            .append(" ")
                            .append(s.linha().taxa())
                            .append("] R$ ")
                            .append(s.linha().valorMilhoes())
                            .append(": ")
                            .append(s.motivo())
                            .append(" — ")
                            .append(s.detalhe())
                            .append('\n'));
                    detalhe.append("\nCaixa: ");
                    r.linhasDeCaixa().forEach(l -> detalhe.append(l.tipoInformado())
                            .append(" ")
                            .append(l.valorMilhoes())
                            .append("; "));
                    detalhe.append("\n\nSobras da CDA (fora caixa):\n\n");
                    r.sobrasCda().stream()
                            .filter(s -> s.motivo() != ResultadoConciliacao.MotivoSobraCda.CAIXA_E_EQUIVALENTES)
                            .forEach(s -> detalhe.append("- ")
                                    .append(s.posicao().caminho())
                                    .append(" R$ ")
                                    .append(mi(s.posicao().valor()))
                                    .append(": ")
                                    .append(s.motivo())
                                    .append('\n'));
                }
            }
        var comparacao = Comparacao.de(FundoComparado.TODOS, medidas);
        md.append("\nComparáveis: ")
                .append(comparacao.comparaveis().stream()
                        .map(c -> c.competencia().toString())
                        .toList())
                .append('\n');
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target", "comparador-oficial.md"), md.append(detalhe));

        for (var c : comparacao.competencias())
            for (var celula : c.celulas()) {
                var m = celula.medida();
                assertThat(m.situacao())
                        .as("%s %s: %s", celula.fundo().ticker(), c.competencia(), m.motivo())
                        .isEqualTo(Rastreabilidade.Situacao.MEDIDA);
                assertThat(m.valorConciliado()).isLessThanOrEqualTo(m.plCda().orElseThrow());
                assertThat(m.percentualDoPl())
                        .as("%s %s", celula.fundo().ticker(), c.competencia())
                        .contains(new BigDecimal(
                                ESPERADO.get(celula.fundo().ticker()).get(TRIMESTRES.indexOf(c.competencia()))));
            }
    }

    private static String mi(BigDecimal reais) {
        return reais.movePointLeft(6).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
