package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.LeitorCda;
import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Os quatro trimestres com CDA e Relatório Gerencial do mesmo mês, lidos de {@code FUNDO_FIXTURES} quando o
 * diretório existe. Os documentos são do administrador e da gestora do fundo e não ficam no repositório.
 */
final class DocumentosOficiais {
    static final List<String> TRIMESTRES = List.of("2025-12", "2026-03", "2026-06", "2026-09");

    record Trimestre(String mes, CarteiraCda cda, RelatorioGerencial relatorio) {}

    private DocumentosOficiais() {}

    static Optional<Path> diretorio() {
        var dir = System.getenv("FUNDO_FIXTURES");
        return dir == null || dir.isBlank() ? Optional.empty() : Optional.of(Path.of(dir));
    }

    static Trimestre ler(Path dir, String mes) {
        try {
            var pdf = dir.resolve("relatorio-" + mes + ".pdf");
            var xml = dir.resolve("cda-" + mes + ".xml");
            return new Trimestre(mes, new LeitorCda().ler(Files.readAllBytes(xml), xml.toString()),
                    new ExtratorRelatorioGerencial().extrair(Files.readAllBytes(pdf), pdf.toString(),
                            PerfilTabela.ITAU_ASSET_RURAL));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Map<String, Trimestre> todos(Path dir) {
        var mapa = new LinkedHashMap<String, Trimestre>();
        TRIMESTRES.forEach(m -> mapa.put(m, ler(dir, m)));
        return mapa;
    }

    /** Resultado em Markdown, para conferência e para docs/conciliacao.md. */
    static String emMarkdown(String mes, ResultadoConciliacao r) {
        var sb = new StringBuilder("### " + mes + "\n\n");
        sb.append("| Etapa | Linhas | Pares | R$ mi |\n|---|---|---|---|\n");
        for (var e : r.porEtapa())
            sb.append("| ").append(e.etapa().numero).append(". ").append(e.etapa().descricao).append(" | ").append(e.linhas())
                    .append(" | ").append(e.pares()).append(" | ").append(e.valorMilhoes()).append(" |\n");
        sb.append("\nConciliado: R$ ").append(r.valorConciliadoMilhoes()).append(" mi de R$ ")
                .append(r.valorConciliavelMilhoes()).append(" mi = ")
                .append(r.fracaoConciliada().multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP)).append("%\n\n");
        var motivos = new TreeMap<String, Integer>();
        r.sobrasCda().forEach(s -> motivos.merge(s.motivo().name(), 1, Integer::sum));
        sb.append("Sobras da CDA por motivo: ").append(motivos).append("; linhas de caixa: ").append(r.linhasDeCaixa().size())
                .append("; pares de confiança baixa: ").append(r.paresDeConfiancaBaixa().size()).append("\n\n");
        sb.append("Pares fora da etapa 1 ou com confiança abaixo de alta:\n\n");
        for (var p : r.pares()) {
            if (p.etapa() == ResultadoConciliacao.Etapa.TAXA_E_VALOR && p.confianca() == ResultadoConciliacao.Confianca.ALTA) continue;
            sb.append("- [etapa ").append(p.etapa().numero).append(", ").append(p.confianca()).append(", ")
                    .append(p.candidatos()).append(" cand.] ")
                    .append(String.join(" + ", p.linhas().stream().map(l -> l.devedor().orElse("?") + " " + l.valorMilhoes()).toList()))
                    .append(" ↔ ").append(p.posicao().caminho()).append(" ").append(p.evidencia().valorCdaMilhoes().setScale(2, RoundingMode.HALF_UP))
                    .append(" (erro ").append(String.format(Locale.ROOT, "%.2f", p.evidencia().erroNormalizado())).append(")\n");
        }
        sb.append("\nSobras do relatório:\n\n");
        r.sobrasRelatorio().forEach(s -> sb.append("- ").append(s.linha().devedor().orElse("?")).append(" ")
                .append(s.linha().tipoInformado()).append(" ").append(s.linha().indexador()).append(" ").append(s.linha().taxa())
                .append(" R$ ").append(s.linha().valorMilhoes()).append(": ").append(s.motivo()).append(" — ").append(s.detalhe()).append('\n'));
        sb.append("\nSobras da CDA (fora caixa e equivalentes):\n\n");
        r.sobrasCda().stream().filter(s -> s.motivo() != ResultadoConciliacao.MotivoSobraCda.CAIXA_E_EQUIVALENTES)
                .forEach(s -> sb.append("- ").append(MotorConciliacao.descrever(s.posicao())).append(" R$ ")
                        .append(s.posicao().valor().movePointLeft(6).setScale(2, RoundingMode.HALF_UP)).append(": ")
                        .append(s.motivo()).append(" — ").append(s.detalhe()).append('\n'));
        sb.append("\nDivergências:\n\n");
        r.divergencias().forEach(d -> sb.append("- ").append(d.tipo()).append(": ").append(d.redacao()).append('\n'));
        return sb.append('\n').toString();
    }
}
