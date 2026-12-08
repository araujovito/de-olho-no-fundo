package br.dev.deolho.fundo.fator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

class ProbabilidadesEnsoTest {
    private static final String CABECALHO =
            "<tr class=\"cell-headings\"><th scope=\"col\">Season</th><th scope=\"col\">"
                    + "La Ni&ntilde;a</th><th scope=\"col\">Neutral</th><th scope=\"col\">El Ni&ntilde;o</th></tr>";

    private static String tabela(String mes, String linhas) {
        return "<table id=\"probabilities-table\"><caption>ENSO Probabilities data for " + mes + "</caption><tbody>"
                + CABECALHO + linhas + "</tbody></table>";
    }

    private static String linha(String estacao, int laNina, int neutro, int elNino) {
        return "<tr><th scope=\"row\"><abbr>" + estacao + " <span class=\"tooltip\">x y z</span></abbr></th><td>"
                + laNina + "</td><td>" + neutro + "</td><td>" + elNino + "</td></tr>";
    }

    @Test
    void leAsNoveLinhasDaPrevisaoDeNovembro() {
        var previsao = ProbabilidadesEnso.ler(Recortes.texto("enso-probabilidades.html"));
        assertThat(previsao.emissao()).isEqualTo(YearMonth.of(2026, 11));
        assertThat(previsao.linhas()).hasSize(9);
        var primeira = previsao.linhas().getFirst();
        assertThat(primeira.estacao()).isEqualTo("OND");
        assertThat(primeira.centro()).isEqualTo(YearMonth.of(2026, 11));
        assertThat(primeira.elNino()).isEqualTo(100);
        var ultima = previsao.linhas().getLast();
        assertThat(ultima.estacao()).isEqualTo("JJA");
        assertThat(ultima.centro()).isEqualTo(YearMonth.of(2027, 7));
        assertThat(ultima.laNina()).isEqualTo(33);
        assertThat(ultima.neutro()).isEqualTo(61);
        assertThat(ultima.elNino()).isEqualTo(6);
        assertThat(previsao.recorte()).isEqualTo("emitida em 2026-11");
    }

    @Test
    void pontosDeCadaFaseComORecorteDaEmissao() {
        var previsao = ProbabilidadesEnso.ler(Recortes.texto("enso-probabilidades.html"));
        var elNino = previsao.pontos(Fase.EL_NINO);
        var neutro = previsao.pontos(Fase.NEUTRO);
        var laNina = previsao.pontos(Fase.LA_NINA);
        assertThat(elNino.get(6).periodo()).isEqualTo("AMJ 2027");
        assertThat(elNino.get(6).referencia()).isEqualTo(LocalDate.of(2027, 5, 1));
        assertThat(elNino.get(6).valor()).isEqualByComparingTo("38");
        assertThat(neutro.get(6).valor()).isEqualByComparingTo("61");
        assertThat(laNina.get(6).valor()).isEqualByComparingTo("1");
        assertThat(elNino.get(2).periodo()).isEqualTo("DJF 2027");
        assertThat(laNina).allSatisfy(p -> {
            assertThat(p.recorte()).isEqualTo("emitida em 2026-11");
            assertThat(p.rotulo()).isNull();
        });
    }

    @Test
    void primeiroTrimestrePodeSerOAnteriorOuOSeguinteAoMesDeEmissao() {
        var antes = ProbabilidadesEnso.ler(tabela("January 2027", linha("NDJ", 0, 10, 90)));
        assertThat(antes.linhas().getFirst().centro()).isEqualTo(YearMonth.of(2026, 12));
        var depois = ProbabilidadesEnso.ler(tabela("December 2026", linha("DJF", 0, 10, 90)));
        assertThat(depois.linhas().getFirst().centro()).isEqualTo(YearMonth.of(2027, 1));
        assertThatThrownBy(() -> ProbabilidadesEnso.ler(tabela("November 2026", linha("FMA", 0, 10, 90))))
                .hasMessageContaining("longe do mês de emissão 2026-11");
    }

    @Test
    void somaAceitaUmPontoDeArredondamento() {
        assertThat(ProbabilidadesEnso.ler(tabela("November 2026", linha("OND", 0, 1, 98)))
                        .linhas())
                .hasSize(1);
        assertThat(ProbabilidadesEnso.ler(tabela("November 2026", linha("OND", 1, 1, 99)))
                        .linhas())
                .hasSize(1);
        assertThatThrownBy(() -> ProbabilidadesEnso.ler(tabela("November 2026", linha("OND", 0, 0, 98))))
                .hasMessageContaining("somam 98");
        assertThatThrownBy(() -> ProbabilidadesEnso.ler(tabela("November 2026", linha("OND", 2, 1, 99))))
                .hasMessageContaining("somam 102");
    }

    @Test
    void recusaPaginaSemTabelaOuSemLegenda() {
        assertThatThrownBy(() -> ProbabilidadesEnso.ler("<html></html>")).hasMessageContaining("sem a tabela");
        assertThatThrownBy(() -> ProbabilidadesEnso.ler("<table id=\"probabilities-table\">" + CABECALHO + "</table>"))
                .hasMessageContaining("sem a legenda");
        assertThatThrownBy(() -> ProbabilidadesEnso.ler(tabela("Novembro 2026", linha("OND", 0, 0, 100))))
                .hasMessageContaining("ilegível: Novembro 2026");
        assertThatThrownBy(() -> ProbabilidadesEnso.ler(tabela("November 2026", "")))
                .hasMessageContaining("sem trimestres");
    }

    @Test
    void recusaColunasForaDaOrdemConhecida() {
        var trocada = tabela("November 2026", linha("OND", 0, 0, 100)).replace(">Neutral<", ">Neutro<");
        assertThatThrownBy(() -> ProbabilidadesEnso.ler(trocada)).hasMessageContaining("Colunas inesperadas");
        var semCabecalho = "<table id=\"probabilities-table\"><caption>ENSO Probabilities data for November 2026"
                + "</caption>" + linha("OND", 0, 0, 100) + "</table>";
        assertThatThrownBy(() -> ProbabilidadesEnso.ler(semCabecalho)).hasMessageContaining("Colunas inesperadas");
        var cabecalhoComValor =
                tabela("November 2026", "").replace("El Ni&ntilde;o</th></tr>", "El Ni&ntilde;o</th><td>1</td></tr>");
        assertThatThrownBy(() -> ProbabilidadesEnso.ler(cabecalhoComValor)).hasMessageContaining("Colunas inesperadas");
    }

    @Test
    void recusaLinhaIncompletaOuForaDeSequencia() {
        var incompleta = "<tr><th>OND</th><td>0</td><td>100</td></tr>";
        assertThatThrownBy(() -> ProbabilidadesEnso.ler(tabela("November 2026", incompleta)))
                .hasMessageContaining("1 rótulo(s) e 2 valores");
        var semRotulo = "<tr><td>0</td><td>0</td><td>100</td></tr>";
        assertThatThrownBy(() -> ProbabilidadesEnso.ler(tabela("November 2026", semRotulo)))
                .hasMessageContaining("0 rótulo(s) e 3 valores");
        var pulou = linha("OND", 0, 0, 100) + linha("DJF", 0, 0, 100);
        assertThatThrownBy(() -> ProbabilidadesEnso.ler(tabela("November 2026", pulou)))
                .hasMessageContaining("fora de sequência: DJF depois de OND");
    }

    @Test
    void textoTiraMarcasDicaEEntidades() {
        assertThat(ProbabilidadesEnso.texto("<abbr>OND <span class=\"t\">Oct Nov Dec</span></abbr>"))
                .isEqualTo("OND");
        assertThat(ProbabilidadesEnso.texto(" La Ni&ntilde;a&nbsp;&amp; ")).isEqualTo("La Niña &");
    }
}
