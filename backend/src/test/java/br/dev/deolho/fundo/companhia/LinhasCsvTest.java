package br.dev.deolho.fundo.companhia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class LinhasCsvTest {
    private static List<String> ler(String texto, List<String> obrigatorias) {
        var lidas = new ArrayList<String>();
        LinhasCsv.percorrer(texto, "t.csv", obrigatorias, (n, c) -> lidas.add(n + ":" + c.get("B")));
        return lidas;
    }

    @Test
    void aspasSoltasFicamNoCampoENumeroDaLinhaContaOCabecalho() {
        var texto = "A;B\r\n1;Títulos (\"VJORA\")\r\n\r\n2; x \r\n";
        assertThat(ler(texto, List.of("A", "B"))).containsExactly("2:Títulos (\"VJORA\")", "4:x");
    }

    @Test
    void aceitaQuebraDeLinhaSemCarriageReturnESemQuebraFinal() {
        assertThat(ler("A;B\n1;um\n2;dois", List.of("B"))).containsExactly("2:um", "3:dois");
    }

    @Test
    void linhaComOutroNumeroDeColunasRecusaOArquivo() {
        assertThatThrownBy(() -> ler("A;B\n1;2\n1;2;3\n", List.of("A")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Linha 3 de t.csv tem 3 colunas; o cabeçalho tem 2");
        assertThatThrownBy(() -> ler("A;B\n1\n", List.of("A"))).hasMessageContaining("Linha 2");
    }

    @Test
    void cabecalhoSemColunaComColunaRepetidaOuVazio() {
        assertThatThrownBy(() -> ler("A;C\n1;2\n", List.of("A", "B"))).hasMessage("Cabeçalho de t.csv sem a coluna B");
        assertThatThrownBy(() -> ler("B;B\n1;2\n", List.of("B"))).hasMessageContaining("Coluna repetida");
        assertThatThrownBy(() -> ler("", List.of("B"))).hasMessage("CSV vazio: t.csv");
        assertThatThrownBy(() -> ler("  \n1;2", List.of("B"))).hasMessage("CSV vazio: t.csv");
    }

    @Test
    void soCabecalhoNaoTemLinhas() {
        assertThat(ler("A;B\r\n", List.of("A", "B"))).isEmpty();
    }
}
