package br.dev.deolho.fundo.carteira.relatorio;

import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela.Campo;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela.Coluna;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela.PorColunas;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Os limites da leitura por colunas, com palavras posicionadas à mão (sem PDF): cada caso fica exatamente na
 * fronteira que decide, para que uma troca de {@code <} por {@code <=} mude o resultado.
 */
class TabelaPorColunasLimitesTest {
    private static final float FONTE = 6;

    /** Cabeçalho em x: Devedor 10–40, Valor 100–120, "%" 200–206 (oito pontos abaixo). Fronteiras em 70 e 160. */
    private static final List<Coluna> COLUNAS = List.of(
            new Coluna(Campo.DEVEDOR, 1, "Devedor"),
            new Coluna(Campo.VALOR_MILHOES, 1, "Valor"),
            new Coluna(Campo.PERCENTUAL_PL, 1, "%"));

    private static PorColunas perfil(List<Coluna> colunas) {
        return new PorColunas(
                "teste",
                List.of("Devedor"),
                8,
                colunas,
                Optional.of("Total"),
                Map.of(),
                List.of(),
                Set.of(),
                Map.of(),
                List.of());
    }

    /** Uma página de palavras; cada palavra num trecho próprio. */
    private static final class Pagina {
        final List<PalavraPdf> palavras = new ArrayList<>();
        final int numero;

        Pagina(int numero) {
            this.numero = numero;
        }

        Pagina p(String texto, float x0, float x1, float base, float fonte) {
            palavras.add(new PalavraPdf(texto, numero, palavras.size(), x0, x1, base - fonte, base, fonte));
            return this;
        }

        Pagina p(String texto, float x0, float x1, float base) {
            return p(texto, x0, x1, base, FONTE);
        }

        Pagina cabecalho() {
            return p("Devedor", 10, 40, 100).p("Valor", 100, 120, 100).p("%", 200, 206, 108);
        }

        Pagina linha(float base, String devedor, String valor, String pct) {
            return p(devedor, 10, 30, base).p(valor, 100, 115, base).p(pct, 200, 210, base);
        }

        Pagina total(float base, String valor) {
            return p("Total", 10, 30, base).p(valor, 100, 115, base);
        }
    }

    private static RelatorioGerencial ler(PorColunas perfil, Pagina... paginas) {
        return TabelaPorColunas.extrair(
                java.util.Arrays.stream(paginas).map(p -> p.palavras).toList(), "teste", perfil);
    }

    private static RelatorioGerencial ler(Pagina... paginas) {
        return ler(perfil(COLUNAS), paginas);
    }

    private static List<String> devedores(RelatorioGerencial r) {
        return r.linhas().stream().map(l -> l.devedor().orElse("?")).toList();
    }

    @Test
    void tituloNoLimiteDaFaixaEhCabecalhoELinhaNoLimiteNaoEhCorpo() {
        // "%" está a exatamente 8 pt do início do cabeçalho; "Exato" também, e por isso não é linha da tabela
        var r = ler(new Pagina(1)
                .cabecalho()
                .p("Exato", 10, 30, 108)
                .p("9,0", 100, 115, 108)
                .linha(120, "Hohl", "1,0", "1,0%")
                .total(140, "1,0"));
        assertThat(devedores(r)).containsExactly("Hohl");
        assertThat(r.linhasIncompletas()).isEmpty();
        assertThat(r.totalMilhoes()).isEqualByComparingTo("1.0");
    }

    @Test
    void tituloRepetidoNoCorpoNaoMudaAsColunas() {
        // "Valor" no nome de um devedor, mais à esquerda que o título: só o cabeçalho define a coluna
        var r = ler(new Pagina(1)
                .cabecalho()
                .p("Hohl", 10, 30, 120)
                .p("Valor", 38, 58, 120)
                .p("1,0", 100, 115, 120)
                .p("1,0%", 200, 210, 120)
                .total(140, "1,0"));
        assertThat(devedores(r)).containsExactly("Hohl Valor");
    }

    @Test
    void palavraQueTerminaNaMargemFicaDeFora() {
        var r = ler(new Pagina(1)
                .p("767171", -20, 0, 100)
                .cabecalho()
                .linha(120, "Hohl", "1,0", "1,0%")
                .total(140, "1,0"));
        assertThat(devedores(r)).containsExactly("Hohl");
    }

    @Test
    void fonteDeUmaVezEMeiaAindaEhTabela() {
        var r = ler(new Pagina(1)
                .cabecalho()
                .p("Grande", 10, 30, 120, 9)
                .p("2,0", 100, 115, 120, 9)
                .p("2,0%", 200, 210, 120, 9)
                .total(160, "2,0"));
        assertThat(devedores(r)).containsExactly("Grande");
        assertThatThrownBy(() -> ler(new Pagina(1)
                        .cabecalho()
                        .p("Seção", 10, 30, 120, 9.1f)
                        .total(140, "2,0")))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("linha de total não encontrada (perfil teste)");
    }

    @Test
    void continuacaoAUmaLinhaEMeiaExataAindaEntra() {
        var r = ler(new Pagina(1)
                .cabecalho()
                .linha(120, "Hohl", "1,0", "1,0%")
                .p("Jr", 10, 20, 129)
                .total(150, "1,0"));
        assertThat(devedores(r)).containsExactly("Hohl Jr");
    }

    @Test
    void continuacaoVaiParaALinhaMaisProxima() {
        var r = ler(new Pagina(1)
                .cabecalho()
                .linha(120, "Ana", "1,0", "1,0%")
                .p("Jr", 10, 20, 128)
                .linha(132, "Bia", "1,0", "1,0%")
                .total(150, "2,0"));
        assertThat(devedores(r)).containsExactly("Ana", "Jr Bia");
    }

    @Test
    void continuacoesSeJuntamNaOrdemDaPagina() {
        var r = ler(new Pagina(1)
                .cabecalho()
                .p("OPI", 10, 30, 120)
                .linha(126, "Crédito", "1,0", "1,0%")
                .p("FIDC", 10, 30, 132)
                .total(150, "1,0"));
        assertThat(devedores(r)).containsExactly("OPI Crédito FIDC");
        assertThat(r.linhas().getFirst().origem())
                .isEqualTo(new PalavraPdf.Retangulo(1, 10, 114, 210, 132));
    }

    @Test
    void valorComPercentualOuPercentualSemSinalNaoFechamALinha() {
        var r = ler(new Pagina(1)
                .cabecalho()
                .linha(120, "Ana", "5,0%", "1,0%")
                .linha(130, "Bia", "5,0", "9,3")
                .linha(140, "Caio", "1,0", "1,0%")
                .total(160, "1,0"));
        assertThat(devedores(r)).containsExactly("Caio");
        assertThat(r.linhasIncompletas()).containsExactly("p.1: Ana 5,0% 1,0%", "p.1: Bia 5,0 9,3");
    }

    @Test
    void depoisDoTotalAsPaginasSeguintesNaoSaoLidas() {
        var r = ler(
                new Pagina(1).cabecalho().linha(120, "Ana", "1,0", "1,0%").total(140, "1,0"),
                new Pagina(2).cabecalho().linha(120, "Bia", "2,0", "2,0%").total(140, "2,0"));
        assertThat(devedores(r)).containsExactly("Ana");
        assertThat(r.totalMilhoes()).isEqualByComparingTo("1.0");
        assertThat(r.origemTotal().pagina()).isEqualTo(1);
    }

    @Test
    void tituloEmpilhadoNaMesmaColunaEhAceito() {
        var colunas = List.of(
                new Coluna(Campo.DEVEDOR, 1, "Devedor"),
                new Coluna(Campo.VALOR_MILHOES, 1, "Saldo", "MTM"),
                new Coluna(Campo.PERCENTUAL_PL, 1, "%"));
        var r = ler(
                perfil(colunas),
                new Pagina(1)
                        .p("Devedor", 10, 40, 100)
                        .p("Saldo", 100, 120, 100)
                        .p("MTM", 100, 115, 106)
                        .p("%", 200, 206, 106)
                        .linha(120, "Hohl", "1,0", "1,0%")
                        .total(140, "1,0"));
        assertThat(r.linhas()).extracting(Linha::valorMilhoes).containsExactly(new java.math.BigDecimal("1.0"));
    }

    @Test
    void duasColunasQueComecamNoMesmoPontoEstaoForaDeOrdem() {
        var colunas = List.of(
                new Coluna(Campo.DEVEDOR, 1, "Devedor"),
                new Coluna(Campo.OUTRA, 1, "Taxa"),
                new Coluna(Campo.VALOR_MILHOES, 1, "Valor"),
                new Coluna(Campo.PERCENTUAL_PL, 1, "%"));
        assertThatThrownBy(() -> ler(
                        perfil(colunas),
                        new Pagina(1)
                                .p("Devedor", 10, 40, 100)
                                .p("Taxa", 100, 115, 100)
                                .p("Valor", 100, 120, 106)
                                .p("%", 200, 206, 106)
                                .total(140, "1,0")))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("colunas fora de ordem no cabeçalho: Valor (perfil teste)");
    }

    @Test
    void titulosQueSeTocamDividemNoPontoDeContato() {
        // Devedor 10–40 e Valor 40–60: a fronteira é 40 (o meio entre os centros seria 37,5)
        var pagina = new Pagina(1)
                .p("Devedor", 10, 40, 100)
                .p("Valor", 40, 60, 100)
                .p("%", 200, 206, 100)
                .p("Hohl", 10, 30, 120)
                .p("Jr", 37, 40, 120)
                .p("1,0", 80, 95, 120)
                .p("1,0%", 200, 210, 120)
                .total(140, "1,0");
        var r = ler(pagina);
        assertThat(devedores(r)).containsExactly("Hohl Jr");
        assertThat(r.linhas().getFirst().valorMilhoes()).isEqualByComparingTo("1.0");
    }

    @Test
    void titulosSobrepostosDividemNoMeioEntreOsCentros() {
        // Devedor 10–50 e Valor 45–65 se sobrepõem: fronteira = (30 + 55) / 2 = 42,5
        var pagina = new Pagina(1)
                .p("Devedor", 10, 50, 100)
                .p("Valor", 45, 65, 100)
                .p("%", 200, 206, 100)
                .p("Hohl", 10, 30, 120)
                .p("Jr", 38, 44, 120) // centro 41: devedor
                .p("1,0", 52, 58, 120)
                .p("1,0%", 200, 210, 120)
                .p("Ana", 10, 30, 130)
                .p("2,0", 40, 47, 130) // centro 43,5: valor
                .p("2,0%", 200, 210, 130)
                .p("Total", 10, 30, 150)
                .p("3,0", 52, 58, 150);
        var r = ler(pagina);
        assertThat(devedores(r)).containsExactly("Hohl Jr", "Ana");
        assertThat(r.linhas()).extracting(Linha::valorMilhoes)
                .containsExactly(new java.math.BigDecimal("1.0"), new java.math.BigDecimal("2.0"));
    }

    @Test
    void centroNaFronteiraExataVaiParaAColunaDaDireita() {
        // fronteira Devedor|Valor em 70; o bloco "7,0" vai de 65 a 75
        var r = ler(new Pagina(1)
                .cabecalho()
                .p("Hohl", 10, 30, 120)
                .p("7,0", 65, 75, 120)
                .p("1,0%", 200, 210, 120)
                .total(140, "7,0"));
        assertThat(devedores(r)).containsExactly("Hohl");
        assertThat(r.linhas().getFirst().valorMilhoes()).isEqualByComparingTo("7.0");
    }
}
