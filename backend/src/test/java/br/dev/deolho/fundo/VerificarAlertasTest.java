package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.dev.deolho.fundo.alerta.VerificadorDeAlertas;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class VerificarAlertasTest {
    @Test
    void comandoExplicaCoberturaParcialMesmoSemFalhaNova(CapturedOutput saida) throws Exception {
        var verificador = mock(VerificadorDeAlertas.class);
        when(verificador.verificar()).thenReturn(new VerificadorDeAlertas.Resumo(3, 2, 1, 0, 0, 0, 1, 0, 0, 0, 0, 3));
        new VerificarAlertas(verificador).run(new DefaultApplicationArguments());
        assertThat(saida.getOut())
                .contains("cobertura PARCIAL", "pendências conhecidas=1")
                .doesNotContain("sem pendências conhecidas na janela");
    }

    @Test
    void falhaNovaAindaTerminaComErroEExplicaOrigemNaoListada(CapturedOutput saida) throws Exception {
        var verificador = mock(VerificadorDeAlertas.class);
        when(verificador.verificar()).thenReturn(new VerificadorDeAlertas.Resumo(3, 2, 0, 0, 0, 0, 0, 1, 0, 0, 0, 2));
        assertThatThrownBy(() -> new VerificarAlertas(verificador).run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(saida.getOut())
                .contains("cobertura PARCIAL", "origens não listadas=1")
                .doesNotContain("sem pendências conhecidas na janela");
    }

    @Test
    void comandoLimitaConclusaoAJanelaConfigurada(CapturedOutput saida) throws Exception {
        var verificador = mock(VerificadorDeAlertas.class);
        when(verificador.verificar()).thenReturn(new VerificadorDeAlertas.Resumo(3, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 3));
        new VerificarAlertas(verificador).run(new DefaultApplicationArguments());
        assertThat(saida.getOut())
                .contains("sem pendências conhecidas na janela e origens configuradas", "não prova ausência de menções")
                .doesNotContain("cobertura PARCIAL");
    }
}
