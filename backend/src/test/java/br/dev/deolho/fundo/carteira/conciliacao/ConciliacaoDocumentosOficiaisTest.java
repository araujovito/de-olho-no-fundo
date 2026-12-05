package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.*;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Aceite da Fase 3 nos quatro trimestres reais, com as tolerâncias calibradas em set/2026 e sem reajuste. Roda só
 * se os documentos estiverem em {@code FUNDO_FIXTURES}; o resultado detalhado vai para
 * {@code target/conciliacao-oficial.md}.
 */
class ConciliacaoDocumentosOficiaisTest {
    private static final BigDecimal PATAMAR = new BigDecimal("0.94");

    @Test
    void aceiteNosQuatroTrimestres() throws IOException {
        var dir = DocumentosOficiais.diretorio();
        assumeTrue(dir.isPresent(), "Documentos oficiais locais são opcionais");
        var md = new StringBuilder();
        var todos = DocumentosOficiais.todos(dir.get());
        for (var t : todos.values())
            md.append(DocumentosOficiais.emMarkdown(t.mes(), new MotorConciliacao().conciliar(t.cda(), t.relatorio())));
        Files.writeString(Path.of("target", "conciliacao-oficial.md"), md);
        for (var t : todos.values()) {
            var r = new MotorConciliacao().conciliar(t.cda(), t.relatorio());

            assertThat(r.fracaoConciliada()).as("valor conciliado em %s", t.mes()).isGreaterThanOrEqualTo(PATAMAR);

            var usadas = new HashSet<Integer>();
            r.pares().forEach(p -> assertThat(usadas.add(p.posicao().ordem()))
                    .as("posição %s usada duas vezes em %s", p.posicao().caminho(), t.mes()).isTrue());
            var linhas = new HashSet<Integer>();
            r.pares().forEach(p -> p.linhas().forEach(l -> assertThat(linhas.add(l.ordem())).isTrue()));

            // toda linha e toda posição aparece uma vez: em par, em sobra ou no caixa
            int linhasVistas = linhas.size() + r.sobrasRelatorio().size() + r.linhasDeCaixa().size();
            assertThat(linhasVistas).as(t.mes()).isEqualTo(t.relatorio().linhas().size());
            assertThat(usadas.size() + r.sobrasCda().size()).as(t.mes()).isEqualTo(t.cda().posicoes().size());
            r.sobrasRelatorio().forEach(s -> assertThat(s.detalhe()).isNotBlank());
            r.sobrasCda().forEach(s -> assertThat(s.detalhe()).isNotBlank());
        }
    }

    private static String devedor(Par p) {
        return String.join(" + ", p.linhas().stream().map(l -> l.devedor().orElseThrow() + " " + l.valorMilhoes()).toList());
    }

    private static String chave(Par p) {
        return p.linhas().stream().map(l -> String.valueOf(l.ordem())).toList() + "→" + p.posicao().caminho();
    }

    /**
     * Encadeia dez → mar → jun → set, cada um com o histórico dos anteriores, e compara com a conciliação de cada
     * trimestre sozinho. Mudam exatamente dois pares de cotas trocados entre si em dois trimestres, e em ambos o par
     * novo é o fundo que o devedor tem nos outros três trimestres:
     * <ul>
     *   <li>set/2026: Biotrop ↔ 52908543000105 e Ponto Rural ↔ 57131490000182 (a troca apontada na auditoria);</li>
     *   <li>mar/2026: TerraMagna ↔ 43616501000100 e Goplan ↔ 51550112000157 (não tinha sido notada).</li>
     * </ul>
     * Diferenças, cotas por trimestre, confiança e divergências novas vão para {@code target/ligacao-trimestres.md}.
     */
    @Test
    void ligacaoEntreTrimestres() throws IOException {
        var dir = DocumentosOficiais.diretorio();
        assumeTrue(dir.isPresent(), "Documentos oficiais locais são opcionais");
        var motor = new MotorConciliacao();
        var historico = HistoricoDePares.vazio();
        var md = new StringBuilder("# Ligação entre trimestres (dez → mar → jun → set)\n\n");
        var mudancas = new java.util.ArrayList<String>();
        var fundoPorDevedor = new java.util.TreeMap<String, java.util.Map<String, java.util.Set<String>>>();
        var secoes = new StringBuilder();
        for (var t : DocumentosOficiais.todos(dir.get()).values()) {
            var sem = motor.conciliar(t.cda(), t.relatorio());
            var com = motor.conciliar(t.cda(), t.relatorio(), historico);
            secoes.append("## ").append(t.mes()).append("\n\nHistórico: ").append(historico).append("\n\n");

            assertThat(com.valorConciliadoMilhoes()).as(t.mes()).isEqualByComparingTo(sem.valorConciliadoMilhoes());
            assertThat(com.pares()).as("mesmo número de pares em %s", t.mes()).hasSameSizeAs(sem.pares());
            var depois = new java.util.HashSet<>(com.pares().stream().map(ConciliacaoDocumentosOficiaisTest::chave).toList());
            secoes.append("Pares que mudaram:\n\n");
            for (var p : sem.pares())
                if (!depois.contains(chave(p))) {
                    var novo = com.pares().stream().filter(x -> x.linhas().equals(p.linhas())).findFirst().orElseThrow();
                    var linha = t.mes() + ": " + devedor(p) + ": " + MotorConciliacao.descrever(p.posicao()) + " → "
                            + MotorConciliacao.descrever(novo.posicao());
                    mudancas.add(linha);
                    secoes.append("- ").append(linha).append('\n');
                }
            for (var p : com.pares())
                if (p.posicao() instanceof PosicaoCda.CotaDeFundo c)
                    fundoPorDevedor.computeIfAbsent(p.linhas().getFirst().devedor().orElseThrow(), k -> new java.util.TreeMap<>())
                            .computeIfAbsent(t.mes(), k -> new java.util.TreeSet<>()).add(c.cnpjFundo());
            secoes.append("\nConcordância com o histórico e confiança (sem → com histórico):\n\n");
            var contagem = new java.util.TreeMap<String, Integer>();
            com.pares().forEach(p -> contagem.merge(p.historico().name(), 1, Integer::sum));
            secoes.append("- ").append(contagem).append("; confiança baixa: ").append(sem.paresDeConfiancaBaixa().size())
                    .append(" sem histórico, ").append(com.paresDeConfiancaBaixa().size()).append(" com\n");
            com.paresDeConfiancaBaixa().forEach(p -> secoes.append("  - baixa: ").append(devedor(p)).append(" ↔ ")
                    .append(MotorConciliacao.descrever(p.posicao())).append(" (").append(p.historico()).append(", ")
                    .append(p.candidatos()).append(" cand.)\n"));
            for (var p : com.pares()) {
                var original = sem.pares().stream().filter(x -> x.linhas().equals(p.linhas())).findFirst().orElseThrow();
                if (original.confianca() != p.confianca() || p.historico() == ConcordanciaHistorico.CONTRARIA)
                    secoes.append("- ").append(devedor(p)).append(" ↔ ").append(MotorConciliacao.descrever(p.posicao()))
                            .append(": ").append(original.confianca()).append(" → ").append(p.confianca()).append(" (")
                            .append(p.historico()).append(", ").append(p.candidatos()).append(" cand.)\n");
                if (p.historico() == ConcordanciaHistorico.CONTRARIA) {
                    var chaveDevedor = HistoricoDePares.normalizar(p.linhas().getFirst().devedor().orElseThrow());
                    var idPar = IdentificadorEstavel.de(p.posicao()).orElseThrow().chave();
                    historico.registros().stream().filter(r -> HistoricoDePares.normalizar(r.devedor()).equals(chaveDevedor)
                                    || r.identificador().chave().equals(idPar))
                            .forEach(r -> secoes.append("  - histórico: ").append(r.competencia()).append(" ").append(r.devedor())
                                    .append(" ↔ ").append(r.identificador().descricao()).append(" (").append(r.caminho()).append(")\n"));
                }
            }
            secoes.append("\nDivergências novas:\n\n");
            com.divergencias().stream().filter(d -> d.tipo() == TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES
                            || d.tipo() == TipoDivergencia.PAR_MUDOU_POR_DESEMPATE_HISTORICO)
                    .forEach(d -> secoes.append("- ").append(d.tipo()).append(": ").append(d.redacao()).append('\n'));
            secoes.append('\n');
            // as divergências entre as fontes continuam as mesmas em tipo e quantidade (num par trocado, a redação
            // passa a citar a posição nova)
            var tiposComHistorico = new java.util.TreeMap<TipoDivergencia, Integer>();
            com.divergencias().stream().filter(d -> d.tipo() != TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES
                            && d.tipo() != TipoDivergencia.PAR_MUDOU_POR_DESEMPATE_HISTORICO)
                    .forEach(d -> tiposComHistorico.merge(d.tipo(), 1, Integer::sum));
            var tiposSem = new java.util.TreeMap<TipoDivergencia, Integer>();
            sem.divergencias().forEach(d -> tiposSem.merge(d.tipo(), 1, Integer::sum));
            assertThat(tiposComHistorico).as(t.mes()).isEqualTo(tiposSem);
            historico = historico.com(com);
        }
        md.append("Fundo investido de cada devedor de cota, com histórico:\n\n| Devedor | ")
                .append(String.join(" | ", DocumentosOficiais.TRIMESTRES)).append(" |\n|---|---|---|---|---|\n");
        fundoPorDevedor.forEach((d, porMes) -> md.append("| ").append(d).append(" | ").append(String.join(" | ",
                DocumentosOficiais.TRIMESTRES.stream().map(m -> String.join(", ", porMes.getOrDefault(m, java.util.Set.of()))).toList()))
                .append(" |\n"));
        md.append('\n').append(secoes);
        Files.writeString(Path.of("target", "ligacao-trimestres.md"), md);

        assertThat(mudancas).as("pares que o histórico muda nos quatro trimestres").hasSize(4).satisfiesExactlyInAnyOrder(
                m -> assertThat(m).startsWith("2026-03: TerraMagna").endsWith("CNPJ 43616501000100)"),
                m -> assertThat(m).startsWith("2026-03: Fiagro Goplan").endsWith("CNPJ 51550112000157)"),
                m -> assertThat(m).startsWith("2026-09: FIAGRO Ponto Rural").endsWith("CNPJ 57131490000182)"),
                m -> assertThat(m).startsWith("2026-09: Fiagro Biotrop").endsWith("CNPJ 52908543000105)"));
        // com o histórico, cada um desses devedores fica com um fundo só nos quatro trimestres
        assertThat(fundoPorDevedor.get("Fiagro Biotrop").values()).allMatch(s -> s.equals(java.util.Set.of("52908543000105")));
        assertThat(fundoPorDevedor.get("FIAGRO Ponto Rural").values()).allMatch(s -> s.equals(java.util.Set.of("57131490000182")));
        assertThat(fundoPorDevedor.get("Fiagro Goplan").values()).allMatch(s -> s.equals(java.util.Set.of("51550112000157")));
    }
}
