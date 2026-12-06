package br.dev.deolho.fundo.carteira.fii;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.fii.ConciliacaoPorCodigo.Parametros;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.Classe;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.Grupo;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.MotivoLoteSemLinha;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.Reparticao;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo.Tranche;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Exemplos com os números do KNCR11 (relatório gerencial da Kinea e informe trimestral de FII da CVM, mar e set/2026;
 * ver docs/fiis-de-papel.md) e casos montados para cada regra.
 */
class ConciliacaoPorCodigoTest {

    private final ConciliacaoPorCodigo motor = new ConciliacaoPorCodigo();
    private int origem;

    static LinhaRelatorio linha(int ordem, String codigo, String devedor, String valorMilhoes) {
        return new LinhaRelatorio(ordem, codigo, devedor, "CDI+", new BigDecimal(valorMilhoes), "p. 7, linha " + ordem);
    }

    LoteInforme lote(String codigo, String valorReais) {
        return new LoteInforme(codigo, "SEC - CRI - " + codigo, 1000, new BigDecimal(valorReais), "linha " + ++origem);
    }

    static Grupo grupo(ResultadoPorCodigo r, String codigo) {
        return r.grupos().stream()
                .filter(g -> g.codigo().equals(codigo))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void umCodigoUmLoteDentroDoArredondamentoEhIgual() {
        var r = motor.conciliar(
                List.of(linha(1, "26B4409996", "JHSF Malls II", "425.3")), List.of(lote("26B4409996", "425260803.65")));
        var g = grupo(r, "26B4409996");
        assertThat(g.reparticao()).isEqualTo(Reparticao.UM_LOTE);
        assertThat(g.tranches().getFirst().classe()).isEqualTo(Classe.IGUAL);
        assertThat(r.deslocamento()).isEmpty();
        assertThat(r.lotesSemLinha()).isEmpty();
    }

    @Test
    void naBordaDoArredondamentoAindaEhIgualEUmCentavoAlemDiverge() {
        var r = motor.conciliar(
                List.of(linha(1, "22G0282284", "A", "10.0"), linha(2, "22G0282370", "B", "10.0")),
                List.of(lote("22G0282284", "10050000.00"), lote("22G0282370", "10050000.01")));
        assertThat(grupo(r, "22G0282284").tranches().getFirst().classe()).isEqualTo(Classe.IGUAL);
        assertThat(grupo(r, "22G0282370").tranches().getFirst().classe()).isEqualTo(Classe.DIVERGE);
    }

    @Test
    void doisLotesDoMesmoCodigoSaoSomadosAutonomySet2026() {
        var r = motor.conciliar(
                List.of(linha(23, "20J0812325", "Autonomy - Edifício Luna", "122.9")),
                List.of(lote("20J0812325", "44616279.50"), lote("20J0812325", "33462209.62")));
        var g = grupo(r, "20J0812325");
        assertThat(g.reparticao()).isEqualTo(Reparticao.LOTES_SOMADOS);
        var t = g.tranches().getFirst();
        assertThat(t.lotes()).hasSize(2);
        assertThat(t.classe()).isEqualTo(Classe.DIVERGE);
        assertThat(t.diferencaMilhoes()).contains(new BigDecimal("44.82151088"));
        assertThat(g.somaRelatorioMilhoes()).isEqualByComparingTo("122.9");
        assertThat(g.somaInformeMilhoes()).isEqualByComparingTo("78.07848912");
    }

    @Test
    void mesmoCodigoEmDuasTranchesCashMeSet2026() {
        var r = motor.conciliar(
                List.of(
                        linha(29, "26H4361238", "CashMe – 180 – Sênior", "104.5"),
                        new LinhaRelatorio(107, "26H4361238", "CashMe – 180", "IPCA+", new BigDecimal("41.7"), "p. 9")),
                List.of(lote("26H4361238", "58657686.14"), lote("26H4361238", "44995461.06")));
        var g = grupo(r, "26H4361238");
        assertThat(g.reparticao()).isEqualTo(Reparticao.TRANCHES);
        var senior = g.tranches().get(0);
        var ipca = g.tranches().get(1);
        assertThat(senior.linha().ordem()).isEqualTo(29);
        assertThat(senior.lotes()).hasSize(2);
        assertThat(senior.classe()).isEqualTo(Classe.DIVERGE);
        assertThat(senior.diferencaMilhoes()).contains(new BigDecimal("0.84685280"));
        assertThat(ipca.lotes()).isEmpty();
        assertThat(ipca.classe()).isEqualTo(Classe.SEM_LOTE_NO_INFORME);
        assertThat(ipca.diferencaMilhoes()).isEmpty();
        assertThat(g.lotes()).hasSize(2);
    }

    @Test
    void lotesRepartidosFechamAsDuasTranches() {
        var r = motor.conciliar(
                List.of(linha(1, "22G0282284", "A sênior", "60.0"), linha(2, "22G0282284", "A mezanino", "40.0")),
                List.of(
                        lote("22G0282284", "25000000"),
                        lote("22G0282284", "40000000"),
                        lote("22G0282284", "35000000")));
        var g = grupo(r, "22G0282284");
        assertThat(g.tranches()).extracting(Tranche::classe).containsExactly(Classe.IGUAL, Classe.IGUAL);
        assertThat(g.tranches().get(0).somaInformeMilhoes()).isEqualByComparingTo("60");
        assertThat(g.tranches().get(0).lotes()).hasSize(2);
        assertThat(g.tranches().get(1).somaInformeMilhoes()).isEqualByComparingTo("40");
    }

    @Test
    void entreRepartiçõesQueNaoFechamFicaADeMenorDiferenca() {
        var r = motor.conciliar(
                List.of(linha(1, "22G0282284", "A", "50.0"), linha(2, "22G0282284", "B", "20.0")),
                List.of(lote("22G0282284", "49000000"), lote("22G0282284", "21000000")));
        var g = grupo(r, "22G0282284");
        assertThat(g.tranches().get(0).somaInformeMilhoes()).isEqualByComparingTo("49");
        assertThat(g.tranches().get(1).somaInformeMilhoes()).isEqualByComparingTo("21");
        assertThat(g.tranches()).extracting(Tranche::classe).containsOnly(Classe.DIVERGE);
    }

    @Test
    void fecharMaisTranchesVemAntesDeDiferencaMenor() {
        // Fechar a linha 2 com o lote de 2,0 deixa a linha 1 a 6,0 do seu lote (diferença total 6,0); juntar os dois
        // lotes na linha 1 e deixar a 2 vazia também dá 6,0 de diferença total, mas não fecha nada.
        var r = motor.conciliar(
                List.of(linha(1, "22G0282284", "A", "10.0"), linha(2, "22G0282284", "B", "2.0")),
                List.of(lote("22G0282284", "2000000"), lote("22G0282284", "4000000")));
        var g = grupo(r, "22G0282284");
        assertThat(g.tranches().get(1).classe()).isEqualTo(Classe.IGUAL);
        assertThat(g.tranches().get(1).somaInformeMilhoes()).isEqualByComparingTo("2");
        assertThat(g.tranches().get(0).classe()).isEqualTo(Classe.DIVERGE);
    }

    @Test
    void acimaDoTetoOGrupoSoEComparadoPelaSoma() {
        var pequeno = new ConciliacaoPorCodigo(
                new Parametros(new BigDecimal("0.0015"), new BigDecimal("0.01"), 10, new BigDecimal("0.25"), 8));
        var linhas = List.of(linha(1, "22G0282284", "A", "10.0"), linha(2, "22G0282284", "B", "10.0"));
        var quatro = List.of(
                lote("22G0282284", "5000000"),
                lote("22G0282284", "5000000"),
                lote("22G0282284", "5000000"),
                lote("22G0282284", "5000000"));
        var g = grupo(pequeno.conciliar(linhas, quatro), "22G0282284");
        assertThat(g.reparticao()).isEqualTo(Reparticao.POR_SOMA);
        assertThat(g.tranches()).extracting(Tranche::classe).containsOnly(Classe.NAO_REPARTIDA);
        assertThat(g.tranches()).allSatisfy(t -> assertThat(t.lotes()).isEmpty());
        assertThat(g.somaInformeMilhoes()).isEqualByComparingTo("20");
        assertThat(g.somaRelatorioMilhoes()).isEqualByComparingTo("20");

        // 2³ = 8 combinações: ainda dentro do teto
        var tres = quatro.subList(0, 3);
        assertThat(grupo(pequeno.conciliar(linhas, tres), "22G0282284").reparticao())
                .isEqualTo(Reparticao.TRANCHES);
    }

    @Test
    void codigoSoNoRelatorioFicaSemLote() {
        var r = motor.conciliar(List.of(linha(89, "19K0093603", "JFL - Ed. JFL125", "13.5")), List.of());
        var g = grupo(r, "19K0093603");
        assertThat(g.reparticao()).isEqualTo(Reparticao.SEM_LOTE);
        assertThat(g.tranches().getFirst().classe()).isEqualTo(Classe.SEM_LOTE_NO_INFORME);
        assertThat(r.fracaoDoInformeLigada()).isEqualByComparingTo("0");
    }

    @Test
    void loteSemLinhaTrazOMotivo() {
        var compromissada = new LoteInforme(
                "14C0138075",
                "BANCO BRADESCO S.A. - CRI - 14C0138075 (COMPROMISSADA)",
                1,
                new BigDecimal("203794929.18"),
                "linha 900");
        var nova = lote("26I4031297", "20069115.13");
        var r = motor.conciliar(List.of(), List.of(compromissada, nova));
        assertThat(r.grupos()).isEmpty();
        assertThat(r.lotesSemLinha())
                .extracting(s -> s.lote().codigo(), s -> s.motivo())
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("14C0138075", MotivoLoteSemLinha.COMPROMISSADA),
                        org.assertj.core.groups.Tuple.tuple("26I4031297", MotivoLoteSemLinha.CODIGO_FORA_DO_RELATORIO));
    }

    @Test
    void fracaoDoInformeLigadaPeloCodigo() {
        var r = motor.conciliar(
                List.of(linha(1, "22G0282284", "A", "75.0")),
                List.of(lote("22G0282284", "75000000"), lote("26I4031297", "25000000")));
        assertThat(r.fracaoDoInformeLigada()).isEqualByComparingTo("0.75");
        assertThat(motor.conciliar(List.of(), List.of()).fracaoDoInformeLigada())
                .isEqualByComparingTo("0");
    }

    @Test
    void codigosDoMesmoDevedorComSomaQueBateEzTowerMar2026() {
        var r = motor.conciliar(
                List.of(
                        linha(5, "17I0141606", "Ed. EZ Tower", "294.0"),
                        linha(6, "17I0141643", "ED  EZ-TOWER", "294.0")),
                List.of(lote("17I0141606", "378800000"), lote("17I0141643", "209200000")));
        assertThat(r.tranches()).extracting(Tranche::classe).containsOnly(Classe.REPARTICAO_ENTRE_CODIGOS);
    }

    @Test
    void devedoresDiferentesNaoSomamEntreSi() {
        var r = motor.conciliar(
                List.of(linha(5, "17I0141606", "Ed. EZ Tower", "294.0"), linha(6, "17I0141643", "Outro", "294.0")),
                List.of(lote("17I0141606", "378800000"), lote("17I0141643", "209200000")));
        assertThat(r.tranches()).extracting(Tranche::classe).containsOnly(Classe.DIVERGE);
    }

    @Test
    void codigosDoMesmoDevedorCujaSomaNaoBateContinuamDivergindo() {
        var r = motor.conciliar(
                List.of(
                        linha(5, "17I0141606", "Ed. EZ Tower", "294.0"),
                        linha(6, "17I0141643", "Ed. EZ Tower", "294.0")),
                List.of(lote("17I0141606", "378800000"), lote("17I0141643", "200000000")));
        assertThat(r.tranches()).extracting(Tranche::classe).containsOnly(Classe.DIVERGE);
    }

    /** Doze posições a +0,17% (como set/2026), uma igual e o HSLG, que diverge pelo dobro. */
    private List<LinhaRelatorio> linhasComDeslocamento(int quantas, List<LoteInforme> lotes) {
        var linhas = new ArrayList<LinhaRelatorio>();
        for (int i = 0; i < quantas; i++) {
            var codigo = String.format("26A%07d", i);
            linhas.add(linha(i + 1, codigo, "Devedor " + i, "100.2"));
            lotes.add(lote(codigo, "100030000"));
        }
        linhas.add(linha(90, "24H2231338", "HSLG - BTS Meli", "61.8"));
        lotes.add(lote("24H2231338", "30866747.89"));
        linhas.add(linha(91, "26B4409996", "JHSF Malls II", "429.5"));
        lotes.add(lote("26B4409996", "429539976.62"));
        return linhas;
    }

    @Test
    void deslocamentoComumNaoViraDivergencia() {
        var lotes = new ArrayList<LoteInforme>();
        var r = motor.conciliar(linhasComDeslocamento(12, lotes), lotes);
        assertThat(r.deslocamento()).isPresent();
        var d = r.deslocamento().get();
        assertThat(d.posicoesMedida()).isEqualTo(12);
        assertThat(d.razaoMediana())
                .isEqualByComparingTo(
                        new BigDecimal("100.2").divide(new BigDecimal("100.03"), java.math.MathContext.DECIMAL64));
        assertThat(d.faixa()).isEqualByComparingTo("0.0015");
        assertThat(grupo(r, "26A0000000").tranches().getFirst().classe()).isEqualTo(Classe.DESLOCAMENTO_COMUM);
        assertThat(grupo(r, "24H2231338").tranches().getFirst().classe()).isEqualTo(Classe.DIVERGE);
        assertThat(grupo(r, "26B4409996").tranches().getFirst().classe()).isEqualTo(Classe.IGUAL);
    }

    @Test
    void poucasPosicoesNaoBastamParaDeslocamento() {
        var lotes = new ArrayList<LoteInforme>();
        var r = motor.conciliar(linhasComDeslocamento(9, lotes), lotes);
        assertThat(r.deslocamento()).isEmpty();
        assertThat(grupo(r, "26A0000000").tranches().getFirst().classe()).isEqualTo(Classe.DIVERGE);
    }

    @Test
    void deslocamentoPrecisaDaFracaoMinimaDasPosicoes() {
        var lotes = new ArrayList<LoteInforme>();
        var linhas = linhasComDeslocamento(10, lotes);
        // 10 deslocadas entre 41 com lote: 24%, abaixo dos 25%
        for (int i = 0; i < 29; i++) {
            var codigo = String.format("25B%07d", i);
            linhas.add(linha(200 + i, codigo, "Igual " + i, "50.0"));
            lotes.add(lote(codigo, "50000000"));
        }
        assertThat(motor.conciliar(linhas, lotes).deslocamento()).isEmpty();
        // 10 entre 40: 25%, basta
        lotes.removeLast();
        linhas.removeLast();
        assertThat(motor.conciliar(linhas, lotes).deslocamento()).isPresent();
    }

    @Test
    void medianaComNumeroParDePosicoesEhAMediaDasDuasDoMeio() {
        var lotes = new ArrayList<LoteInforme>();
        var linhas = new ArrayList<LinhaRelatorio>();
        for (int i = 0; i < 10; i++) {
            var codigo = String.format("26A%07d", i);
            linhas.add(linha(i + 1, codigo, "D" + i, i < 5 ? "100.1" : "100.3"));
            lotes.add(lote(codigo, "100000000"));
        }
        var d = motor.conciliar(linhas, lotes).deslocamento().orElseThrow();
        assertThat(d.razaoMediana()).isEqualByComparingTo("1.002");
    }

    @Test
    void razaoLongeDeUmNaoEntraNaMedida() {
        var lotes = new ArrayList<LoteInforme>();
        var linhas = new ArrayList<LinhaRelatorio>();
        for (int i = 0; i < 12; i++) {
            var codigo = String.format("26A%07d", i);
            linhas.add(linha(i + 1, codigo, "D" + i, "102.0")); // +2%: além do limite de 1%
            lotes.add(lote(codigo, "100000000"));
        }
        var r = motor.conciliar(linhas, lotes);
        assertThat(r.deslocamento()).isEmpty();
        assertThat(r.tranches()).extracting(Tranche::classe).containsOnly(Classe.DIVERGE);
    }

    @Test
    void codigosDoMesmoDevedorPodemFecharComODeslocamento() {
        var lotes = new ArrayList<LoteInforme>();
        var linhas = linhasComDeslocamento(12, lotes);
        linhas.add(linha(50, "17I0141606", "Ed. EZ Tower", "294.5"));
        linhas.add(linha(51, "17I0141643", "Ed. EZ Tower", "294.5"));
        lotes.add(lote("17I0141606", "378800000"));
        lotes.add(lote("17I0141643", "209200000"));
        var r = motor.conciliar(linhas, lotes);
        assertThat(grupo(r, "17I0141606").tranches().getFirst().classe()).isEqualTo(Classe.REPARTICAO_ENTRE_CODIGOS);
    }

    @Test
    void entradaRepetidaERecusada() {
        assertThatThrownBy(() -> motor.conciliar(
                        List.of(linha(1, "22G0282284", "A", "1.0"), linha(1, "22G0282370", "B", "1.0")), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("linha 1");
        var a = new LoteInforme("22G0282284", "X", 1, BigDecimal.ONE, "linha 7");
        var b = new LoteInforme("22G0282370", "X", 1, BigDecimal.ONE, "linha 7");
        assertThatThrownBy(() -> motor.conciliar(List.of(), List.of(a, b)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("linha 7");
    }

    @Test
    void parametrosInvalidosSaoRecusados() {
        var um = BigDecimal.ONE;
        var cem = new BigDecimal("0.01");
        assertThatThrownBy(() -> new Parametros(null, cem, 1, um, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Parametros(um.negate(), cem, 1, um, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Parametros(um, BigDecimal.ZERO, 1, um, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Parametros(um, null, 1, um, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Parametros(um, cem, 0, um, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Parametros(um, cem, 1, null, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Parametros(um, cem, 1, um.negate(), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Parametros(um, cem, 1, new BigDecimal("1.01"), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Parametros(um, cem, 1, um, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Parametros(BigDecimal.ZERO, cem, 1, BigDecimal.ZERO, 1).tetoCombinacoes())
                .isEqualTo(1);
        assertThat(new Parametros(BigDecimal.ZERO, cem, 1, um, 1).fracaoMinima())
                .isEqualByComparingTo("1");
    }

    @Test
    void entradasInvalidasSaoRecusadas() {
        var v = BigDecimal.TEN;
        assertThatThrownBy(() -> new LinhaRelatorio(1, "XYZ", "A", "CDI+", v, "p"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LinhaRelatorio(1, "22G0282284", "A", "CDI+", v.negate(), "p"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LinhaRelatorio(1, "22G0282284", "A", "CDI+", null, "p"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LinhaRelatorio(1, "22G0282284", null, "CDI+", v, "p"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new LinhaRelatorio(1, "22G0282284", "A", null, v, "p"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new LinhaRelatorio(1, "22G0282284", "A", "CDI+", v, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new LoteInforme("XYZ", "E", 1, v, "o")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LoteInforme("22G0282284", null, 1, v, "o"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new LoteInforme("22G0282284", "E", -1, v, "o"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LoteInforme("22G0282284", "E", 1, v.negate(), "o"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LoteInforme("22G0282284", "E", 1, null, "o"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LoteInforme("22G0282284", "E", 1, v, " "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LoteInforme("22G0282284", "E", 1, v, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new LoteInforme("22G0282284", "E", 0, BigDecimal.ZERO, "o").valorMilhoes())
                .isEqualByComparingTo("0");
    }

    @Test
    void arredondamentoSaiDaEscalaDoValorImpresso() {
        assertThat(linha(1, "22G0282284", "A", "61.8").arredondamento()).isEqualByComparingTo("0.05");
        assertThat(linha(1, "22G0282284", "A", "61.80").arredondamento()).isEqualByComparingTo("0.005");
        assertThat(linha(1, "22G0282284", "A", "62").arredondamento()).isEqualByComparingTo("0.5");
        assertThat(linha(1, "22G0282284", "A", "6E+1").arredondamento()).isEqualByComparingTo("0.5");
    }

    @Test
    void nomeNormalizado() {
        assertThat(ConciliacaoPorCodigo.normalizar("Ed. Concórdia")).isEqualTo("edconcordia");
        assertThat(ConciliacaoPorCodigo.normalizar("ED  CONCORDIA")).isEqualTo("edconcordia");
        assertThat(ConciliacaoPorCodigo.normalizar("– .")).isEmpty();
    }

    @Test
    void devedorSemLetrasNaoJuntaCodigos() {
        var r = motor.conciliar(
                List.of(linha(5, "17I0141606", "–", "294.0"), linha(6, "17I0141643", "-", "294.0")),
                List.of(lote("17I0141606", "378800000"), lote("17I0141643", "209200000")));
        assertThat(r.tranches()).extracting(Tranche::classe).containsOnly(Classe.DIVERGE);
    }

    @Test
    void descricaoDeCadaClasse() {
        for (var c : Classe.values()) assertThat(c.descricao).isNotBlank();
        assertThat(Classe.IGUAL.descricao).contains("arredondamento");
    }
}
