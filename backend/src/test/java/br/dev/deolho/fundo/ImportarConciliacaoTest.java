package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

/** O comando termina bem com relatório recusado (motivo gravado) e só falha no que não tem motivo registrado. */
class ImportarConciliacaoTest {
    static final ConciliacoesGravadas.Pulada RECUSADO = new ConciliacoesGravadas.Pulada(
            YearMonth.of(2025, 6), "o Relatório Gerencial vigente (id 943896) foi recusado na extração", true);
    static final ConciliacoesGravadas.Pulada SEM_RELATORIO =
            new ConciliacoesGravadas.Pulada(YearMonth.of(2025, 9), "sem Relatório Gerencial vigente guardado", false);

    @Test
    void relatoriosRecusadosComMotivoGravadoNaoSaoErro() {
        assertThatCode(() -> ImportarConciliacao.exigirMotivoGravado(
                        new ConciliacoesGravadas.Execucao(List.of(), List.of(RECUSADO, RECUSADO))))
                .doesNotThrowAnyException();
        assertThatCode(() -> ImportarConciliacao.exigirMotivoGravado(
                        new ConciliacoesGravadas.Execucao(List.of(), List.of())))
                .doesNotThrowAnyException();
    }

    @Test
    void trimestreSemMotivoGravadoFalhaDizendoQual() {
        assertThatThrownBy(() -> ImportarConciliacao.exigirMotivoGravado(
                        new ConciliacoesGravadas.Execucao(List.of(), List.of(RECUSADO, SEM_RELATORIO))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("1 trimestre(s) com CDA sem conciliação e sem motivo gravado: 2025-09 (sem Relatório "
                        + "Gerencial vigente guardado)");
    }
}
