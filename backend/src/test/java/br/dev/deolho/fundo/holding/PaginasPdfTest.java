package br.dev.deolho.fundo.holding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Remontagem do texto pela geometria e identificação das páginas pelo rodapé, com palavras sintéticas. */
class PaginasPdfTest {
    /** Palavra de corpo 10 na linha de base dada, começando em x. */
    static PalavraPdf p(String texto, float x, float base) {
        return new PalavraPdf(texto, 1, 0, x, x + 5 * texto.length(), base - 8, base, 10);
    }

    static List<PalavraPdf> rodape(int impressa, float base) {
        return List.of(p("PÁGINA:", 10, base), p(impressa + "", 60, base), p("de", 80, base), p("90", 100, base));
    }

    static List<PalavraPdf> pagina(int impressa, PalavraPdf... corpo) {
        var lista = new ArrayList<>(List.of(corpo));
        lista.addAll(rodape(impressa, 800));
        return lista;
    }

    @Test
    void textoPorLinhaDeBaseEDaEsquerdaParaADireita() {
        var palavras = List.of(
                p("linha", 50, 200),
                p("segunda", 10, 200.4f),
                p("mundo", 60, 100),
                p("olá", 10, 104.9f), // até meio corpo (5) de diferença: mesma linha
                p("abaixo", 10, 110.1f)); // mais de meio corpo: outra linha
        assertThat(PaginasPdf.texto(palavras)).isEqualTo("olá mundo abaixo segunda linha");
        assertThat(PaginasPdf.texto(List.of(p("b", 10, 100), p("a", 10, 105.2f))))
                .isEqualTo("b a");
    }

    @Test
    void normalizaEspacosRigidosEQuebras() {
        assertThat(PaginasPdf.normalizar(" a  b\n\tc ")).isEqualTo("a b c");
    }

    @Test
    void paginaFisicaEhARodapeMaisUmESemRodapeFicaDeFora() {
        var pdf = PaginasPdf.de(List.of(
                List.of(p("capa", 10, 100)),
                pagina(59, p("12.2.", 10, 100), p("Movimentação", 40, 100)),
                pagina(61, p("texto", 10, 100))));
        assertThat(pdf.fisicas()).containsExactly(60, 62);
        assertThat(pdf.pagina(60).orElseThrow().noArquivo()).isEqualTo(2);
        assertThat(pdf.pagina(62).orElseThrow().noArquivo()).isEqualTo(3);
        assertThat(pdf.pagina(1)).isEmpty();
        assertThat(pdf.contem(60, "12.2.\nMovimentação")).isTrue();
        assertThat(pdf.contem(62, "12.2.")).isFalse();
        assertThat(pdf.contem(99, "texto")).isFalse();
    }

    @Test
    void valeOUltimoRodapeDaPaginaERodapeRepetidoEhRecusado() {
        var dois = new ArrayList<>(rodape(10, 50));
        dois.addAll(rodape(20, 800));
        assertThat(PaginasPdf.de(List.of(dois)).fisicas()).containsExactly(21);
        assertThatThrownBy(() -> PaginasPdf.de(List.of(pagina(5), pagina(5))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("rodapé 5");
    }

    @Test
    void procurarDevolveTodasAsOcorrenciasEmOrdem() {
        var pdf = PaginasPdf.de(List.of(pagina(1, p("12,5%", 10, 100), p("e", 50, 100), p("7,0%", 70, 100))));
        var achados = PaginasPdf.de(List.of(pagina(1))).procurar(2, Pattern.compile("x"));
        assertThat(achados).isEmpty();
        assertThat(pdf.procurar(2, Pattern.compile("([\\d,]+)%")).stream()
                        .map(m -> m.group(1))
                        .toList())
                .containsExactly("12,5", "7,0");
        assertThat(pdf.procurar(9, Pattern.compile("."))).isEmpty();
    }

    @Test
    void numerosAbaixoDoTopoEAcimaDoRodape() {
        var pdf = PaginasPdf.de(List.of(pagina(
                59,
                p("1.991", 10, 90), // acima do topo
                p("2.583", 10, 120),
                p("(46)", 60, 130),
                p("Dexco", 90, 130), // não é número
                p("1.234,5", 120, 130), // não é forma de tabela
                p("7", 10, 799.5f)))); // topo 791,5: a menos de um ponto do topo do rodapé (792)
        assertThat(pdf.numerosAbaixoDe(60, 100)).isEqualTo(2);
        assertThat(pdf.numerosAbaixoDe(60, 120 - 8)).isEqualTo(1); // topo exatamente na palavra não conta
        assertThat(pdf.numerosAbaixoDe(60, 0)).isEqualTo(3);
        assertThat(pdf.numerosAbaixoDe(61, 0)).isZero();
        var semRodape = PaginasPdf.de(List.of(List.of(p("PÁGINA: 3 de 9", 10, 50), p("12", 10, 900))));
        assertThat(semRodape.fisicas()).containsExactly(4);
    }
}
