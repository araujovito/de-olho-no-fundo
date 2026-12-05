package br.dev.deolho.fundo.carteira.conciliacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.Divergencia;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.TipoDivergencia;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * O livro de divergências quando a mesma posição da CDA (mesmo {@link IdentificadorEstavel}) aparece no relatório com
 * outro nome no trimestre seguinte. A divergência traz os dois trimestres, com a linha e a página de cada lado e o nó
 * do XML de cada CDA, e não diz qual nome está certo.
 */
class NomeTrocadoEntreTrimestresTest {
    private static final YearMonth DEZ = YearMonth.of(2025, 12);
    private static final YearMonth MAR = YearMonth.of(2026, 3);
    private static final YearMonth JUN = YearMonth.of(2026, 6);
    private static final String FUNDO = "11111111000111";
    private static final String OUTRO = "22222222000122";

    private static List<Divergencia> nomesTrocados(ResultadoConciliacao r) {
        return r.divergencias().stream()
                .filter(d -> d.tipo() == TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES)
                .toList();
    }

    @Test
    void redacaoTrazOsDoisTrimestresComLinhaPaginaENoDoXml() {
        // mar/2026: a cota aberta em duas linhas (páginas 3 e 4); set/2026: uma linha só, com outro nome, e a posição
        // em outro lugar do XML
        var marco = new Cenario()
                .em(MAR)
                .cota(FUNDO, "20000000")
                .naPagina(3)
                .linha("Fiagro Verde", "FIAGRO", "3.00", "12.0")
                .naPagina(4)
                .linha("Fiagro Verde", "FIAGRO", "3.00", "8.0")
                .conciliar();
        var setembro = new Cenario()
                .cota(OUTRO, "5000000")
                .cota(FUNDO, "20000000")
                .naPagina(2)
                .linha("Outro fundo", "FIAGRO", "3.00", "5.0")
                .linha("Fiagro Azul", "FIAGRO", "3.00", "20.0");
        var linhaAtual = setembro.relatorio().linhas().get(1);

        var r = setembro.conciliar(HistoricoDePares.vazio().com(marco));

        assertThat(nomesTrocados(r)).singleElement().satisfies(d -> {
            assertThat(d.redacao())
                    .isEqualTo(
                            "em mar/2026 o relatório chama de Fiagro Verde (linha 1, 2, p. 3, 4); "
                                    + "em set/2026, de Fiagro Azul (linha 2, p. 2); a CDA informa a mesma posição nos dois trimestres: "
                                    + "cotas do fundo CNPJ 11111111000111 (mar/2026: LISTA_ATIV/COTAS[1]; set/2026: LISTA_ATIV/COTAS[2])");
            assertThat(d.relatorioInforma()).startsWith("em mar/2026 o relatório chama de ");
            assertThat(d.linhas()).containsExactly(linhaAtual);
            assertThat(d.posicao())
                    .hasValueSatisfying(p -> assertThat(p.caminho()).isEqualTo("LISTA_ATIV/COTAS[2]"));
        });
    }

    @Test
    void oHistoricoGuardaAsLinhasDoLadoAntigo() {
        var marco = new Cenario()
                .em(MAR)
                .cota(FUNDO, "20000000")
                .naPagina(3)
                .linha("Fiagro Verde", "FIAGRO", "3.00", "12.0")
                .naPagina(4)
                .linha("Fiagro Verde", "FIAGRO", "3.00", "8.0");
        var linhas = marco.relatorio().linhas();

        var historico = HistoricoDePares.vazio().com(marco.conciliar());

        assertThat(historico.registros()).singleElement().satisfies(reg -> {
            assertThat(reg.devedor()).isEqualTo("Fiagro Verde");
            assertThat(reg.caminho()).isEqualTo("LISTA_ATIV/COTAS[1]");
            assertThat(historico.linhasDe(reg)).containsExactlyElementsOf(linhas);
            assertThat(historico.linhasDe(reg))
                    .extracting(l -> l.origem().pagina())
                    .containsExactly(3, 4);
        });
    }

    @Test
    void registroDeForaDoHistoricoNaoTemLinhas() {
        var marco = new Cenario().em(MAR).cota(FUNDO, "20000000");
        var linha = marco.linha("Fiagro Verde", "FIAGRO", "3.00", "20.0")
                .relatorio()
                .linhas()
                .getFirst();
        var historico = HistoricoDePares.vazio().com(marco.conciliar());
        var outro = new HistoricoDePares.Registro(
                MAR, "Outro", historico.registros().getFirst().identificador(), "LISTA_ATIV/COTAS[1]");
        assertThat(historico.linhasDe(historico.registros().getFirst())).containsExactly(linha);
        assertThat(historico.linhasDe(outro)).isEmpty();
    }

    @Test
    void creditoComNomeTrocadoMostraOTituloPeloIdentificador() {
        // a mesma posição (emissor, vencimento, 100% do indexador) com spread diferente e outro nome no relatório
        var jun = new Cenario()
                .em(JUN)
                .cra("6.5", "10000000")
                .linha("Copagri", "CRA", "5.50", "10.0")
                .conciliar();
        var r = new Cenario()
                .cra("13", "10000000")
                .linha("Copagri Agroindustrial", "CRA", "5.50", "10.0")
                .conciliar(HistoricoDePares.vazio().com(jun));
        assertThat(nomesTrocados(r)).singleElement().satisfies(d -> assertThat(d.redacao())
                .isEqualTo(
                        "em jun/2026 o relatório chama de Copagri (linha 1, p. 1); em set/2026, de Copagri Agroindustrial "
                                + "(linha 1, p. 1); a CDA informa a mesma posição nos dois trimestres: título do emissor CNPJ "
                                + "02773542000122, vencimento 2030-01-01, OUT 100% (jun/2026: LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]; "
                                + "set/2026: LISTA_ATIV/TIT_AGRO_CRED_PRIV[1])"));
    }

    @Test
    void mesmoNomeComOutraGrafiaNaoEhTroca() {
        var jun = new Cenario()
                .em(JUN)
                .cota(FUNDO, "15000000")
                .linha("Fiagro Ponto Rural", "FIAGRO", "3.00", "15.0")
                .conciliar();
        var r = new Cenario()
                .cota(FUNDO, "15000000")
                .linha("FIAGRO  PONTO-RURAL", "FIAGRO", "3.00", "15.0")
                .conciliar(HistoricoDePares.vazio().com(jun));
        assertThat(r.pares()).singleElement();
        assertThat(nomesTrocados(r)).isEmpty();
    }

    @Test
    void posicaoComDoisDevedoresAntesNaoEhTrocaSeUmDelesContinua() {
        // duas linhas de COTAS do mesmo fundo em mar/2026 (como em set/2026 real), com devedores diferentes
        var marco = new Cenario()
                .em(MAR)
                .cota(FUNDO, "10000000")
                .cota(FUNDO, "30000000")
                .linha("A", "FIAGRO", "3.00", "10.0")
                .linha("B", "FIAGRO", "3.00", "30.0")
                .conciliar();
        var historico = HistoricoDePares.vazio().com(marco);

        var continua = new Cenario()
                .cota(FUNDO, "30000000")
                .linha("B", "FIAGRO", "3.00", "30.0")
                .conciliar(historico);
        assertThat(nomesTrocados(continua)).isEmpty();

        var outro = new Cenario()
                .cota(FUNDO, "30000000")
                .linha("C", "FIAGRO", "3.00", "30.0")
                .conciliar(historico);
        assertThat(nomesTrocados(outro))
                .singleElement()
                .satisfies(
                        d -> assertThat(d.redacao())
                                .startsWith(
                                        "em mar/2026 o relatório chama de A / B (linha 1, 2, p. 1); em set/2026, de C (linha 1, p. 1); "));
    }

    @Test
    void soContaOTrimestreImediatamenteAnteriorDoHistorico() {
        // dez/2025: o fundo com o nome X; mar/2026: a posição não aparece; set/2026: o fundo com o nome Y
        var historico = HistoricoDePares.vazio()
                .com(new Cenario()
                        .em(DEZ)
                        .cota(FUNDO, "15000000")
                        .linha("X", "FIAGRO", "3.00", "15.0")
                        .conciliar())
                .com(new Cenario()
                        .em(MAR)
                        .cota(OUTRO, "9000000")
                        .linha("Outro", "FIAGRO", "3.00", "9.0")
                        .conciliar());
        var r = new Cenario()
                .cota(FUNDO, "15000000")
                .linha("Y", "FIAGRO", "3.00", "15.0")
                .conciliar(historico);
        assertThat(nomesTrocados(r)).isEmpty();
    }

    @Test
    void posicaoSemIdentificadorNaoEntraNoHistorico() {
        var historico = HistoricoDePares.vazio()
                .com(new Cenario()
                        .em(JUN)
                        .tituloPublico("1000000")
                        .cota(FUNDO, "15000000")
                        .linha("X", "FIAGRO", "3.00", "15.0")
                        .conciliar());
        assertThat(historico.registros())
                .extracting(HistoricoDePares.Registro::caminho)
                .containsExactly("LISTA_ATIV/COTAS[2]");
    }

    @Test
    void competenciaNaRedacao() {
        var meses = List.of("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez");
        for (int m = 1; m <= 12; m++)
            assertThat(Formato.competencia(YearMonth.of(2026, m))).isEqualTo(meses.get(m - 1) + "/2026");
        assertThat(Formato.competencia(YearMonth.of(2025, 12))).isEqualTo("dez/2025");
    }

    @Test
    void asOutrasDivergenciasContinuamComOFormatoDeSempre() {
        var d = new Divergencia(TipoDivergencia.TAXA_DIVERGE, List.<Linha>of(), java.util.Optional.empty(), "X", "Y");
        assertThat(d.redacao()).isEqualTo("o relatório informa X; a CDA informa Y");
        var n = new Divergencia(
                TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES,
                List.<Linha>of(),
                java.util.Optional.empty(),
                "em mar/2026 o relatório chama de A; em set/2026, de B",
                "Y");
        assertThat(n.redacao()).isEqualTo("em mar/2026 o relatório chama de A; em set/2026, de B; a CDA informa Y");
    }
}
