package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.*;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;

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
}
