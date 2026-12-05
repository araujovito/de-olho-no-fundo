package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Fronteiras do desempate pelo histórico ({@link MotorConciliacao}, "Ligação entre trimestres") que o teste de mutação
 * mostrou sem teste: a margem de cada etapa, a contagem de concordância, a escolha entre duas trocas possíveis e a
 * redação do livro. Os que ficaram vivos de propósito estão em docs/qualidade.md.
 */
class LigacaoEntreTrimestresLimitesTest {
    private static final YearMonth JUN = YearMonth.of(2026, 6);
    private static final String BIOTROP = "52908543000105";
    private static final String PONTO_RURAL = "57131490000182";
    private static final String X = "11111111000111";
    private static final String Y = "22222222000122";
    private static final String Z = "33333333000133";
    private static final LocalDate V1 = LocalDate.of(2030, 1, 1);
    private static final LocalDate V2 = LocalDate.of(2031, 1, 1);

    /** Cada par como "devedor→ordem da posição na CDA", na ordem das linhas. */
    private static List<String> ligacoes(ResultadoConciliacao r) {
        return r.pares().stream().map(p -> p.linhas().getFirst().devedor().orElseThrow() + "→" + p.posicao().ordem()).toList();
    }

    private static List<Divergencia> mudados(ResultadoConciliacao r) {
        return r.divergencias().stream().filter(d -> d.tipo() == TipoDivergencia.PAR_MUDOU_POR_DESEMPATE_HISTORICO).toList();
    }

    private static HistoricoDePares historico(Cenario junho) {
        return HistoricoDePares.vazio().com(junho.em(JUN).conciliar());
    }

    // ------------------------------------------------------------------ margem e erro da troca

    @Test
    void trocaComErroNosQuatroParesEntraNaMargemPeloAumentoDeErro() {
        // as duas cotas abaixo das duas linhas: todo par tem erro, e trocar aumenta o total só 0,0003 (margem 0,0487)
        var h = historico(new Cenario().cota(BIOTROP, "16517070.33").cota(PONTO_RURAL, "15170420.19")
                .linha("Fiagro Biotrop", "FIAGRO", "3.00", "16.8").linha("FIAGRO Ponto Rural", "FIAGRO", "3.00", "15.2"));
        var r = new Cenario().cota(BIOTROP, "15600000").cota(PONTO_RURAL, "15650000")
                .linha("FIAGRO Ponto Rural", "FIAGRO", "3.00", "15.8").linha("Fiagro Biotrop", "FIAGRO", "3.00", "15.7")
                .conciliar(h);
        assertThat(ligacoes(r)).containsExactly("FIAGRO Ponto Rural→2", "Fiagro Biotrop→1");
        assertThat(mudados(r)).hasSize(2).first().satisfies(d -> assertThat(d.redacao()).endsWith(
                "Trocar os dois pares muda o erro normalizado total de 0.2437 para 0.2440, dentro do arredondamento do "
                        + "relatório (0.0487)"));
    }

    @Test
    void etapa1TrocaDentroDoArredondamentoDaLinha() {
        // 10,0 e 10,02 contra R$ 10,020 e 10,024 mi: o menor erro liga 10,0 à segunda; trocar soma 0,72 (margem 1)
        var h = historico(new Cenario().cra("5", "10000000", V1).cra("5", "20000000", V2)
                .linha("Alfa", "CRA", "5.00", "10.0").linha("Beta", "CRA", "5.00", "20.0"));
        var semHistorico = new Cenario().cra("5", "10020000", V1).cra("5", "10024000", V2)
                .linha("Alfa", "CRA", "5.00", "10.0").linha("Beta", "CRA", "5.00", "10.02");
        assertThat(ligacoes(semHistorico.conciliar())).containsExactly("Alfa→2", "Beta→1");
        var r = semHistorico.conciliar(h);
        assertThat(ligacoes(r)).containsExactly("Alfa→1", "Beta→2");
        assertThat(r.pares()).allSatisfy(p -> assertThat(p.etapa()).isEqualTo(Etapa.TAXA_E_VALOR));
    }

    @Test
    void etapa2TrocaDentroDoArredondamentoNaEscalaDaTolerancia() {
        // sem taxa na CDA: 10,0 e 10,1 contra 10,04 e 10,06; trocar soma 0,29 (margem 0,05 ÷ 0,14 = 0,36)
        var h = historico(new Cenario().cra(null, "20000000", V1).cra(null, "30000000", V2)
                .linha("Beta", "CRA", "5.00", "20.0").linha("Alfa", "CRA", "5.00", "30.0"));
        var c = new Cenario().cra(null, "10040000", V1).cra(null, "10060000", V2)
                .linha("Alfa", "CRA", "5.00", "10.0").linha("Beta", "CRA", "5.00", "10.1");
        assertThat(ligacoes(c.conciliar())).containsExactly("Alfa→1", "Beta→2");
        var r = c.conciliar(h);
        assertThat(ligacoes(r)).containsExactly("Alfa→2", "Beta→1");
        assertThat(r.pares()).allSatisfy(p -> assertThat(p.etapa()).isEqualTo(Etapa.SO_VALOR));
    }

    @Test
    void etapa4TrocaSomasDentroDoArredondamento() {
        // somas 6,1 + 4,1 = 10,2 e 5,1 + 5,12 = 10,22 contra 10,20 e 10,23; trocar soma 0,48 (margem 1)
        var h = historico(new Cenario().cra(null, "30000000", V1).cra(null, "20000000", V2)
                .linha("Beta", "CRA", "6.00", "30.0").linha("Alfa", "CRA", "6.00", "20.0"));
        var c = new Cenario().cra(null, "10200000", V1).cra(null, "10230000", V2)
                .linha("Alfa", "CRA", "6.00", "6.1").linha("Alfa", "CRA", "6.00", "4.1")
                .linha("Beta", "CRA", "6.00", "5.1").linha("Beta", "CRA", "6.00", "5.12");
        assertThat(ligacoes(c.conciliar())).containsExactly("Alfa→1", "Beta→2");
        var r = c.conciliar(h);
        assertThat(ligacoes(r)).containsExactly("Alfa→2", "Beta→1");
        assertThat(r.pares()).allSatisfy(p -> assertThat(p.etapa()).isEqualTo(Etapa.SOMA_DE_LINHAS));
    }

    @Test
    void etapa5TrocaDentroDoArredondamentoDoPercentual() {
        // %PL 2,0 e 2,04 contra 2,040% e 2,043% do PL; trocar soma 0,54 (margem 1). O valor em R$ não fecha
        var h = historico(new Cenario().cra("5", "10000000", V1).cra("5", "30000000", V2)
                .linha("Alfa", "CRA", "5.00", "10.0").linha("Beta", "CRA", "5.00", "30.0"));
        var c = new Cenario().pl("1000000000").cra("5", "20400000", V1).cra("5", "20430000", V2)
                .linha("Alfa", "CRA", "CDI+", "5.00", "25.0", "2.0").linha("Beta", "CRA", "CDI+", "5.00", "26.0", "2.04");
        assertThat(ligacoes(c.conciliar())).containsExactly("Alfa→2", "Beta→1");
        var r = c.conciliar(h);
        assertThat(ligacoes(r)).containsExactly("Alfa→1", "Beta→2");
        assertThat(r.pares()).allSatisfy(p -> assertThat(p.etapa()).isEqualTo(Etapa.TAXA_E_PERCENTUAL_PL));
    }

    @Test
    void comToleranciaZeroOHistoricoAindaDesempataValoresIdenticos() {
        // tolerância de cota zero: só valor idêntico casa, e a margem do arredondamento é ilimitada
        var h = historico(new Cenario().cota(X, "10000000").cota(Y, "20000000")
                .linha("Beta", "FIAGRO", "3.00", "10.0").linha("Alfa", "FIAGRO", "3.00", "20.0"));
        var c = new Cenario().cota(X, "15700000").cota(Y, "15700000")
                .linha("Alfa", "FIAGRO", "3.00", "15.7").linha("Beta", "FIAGRO", "3.00", "15.7");
        var r = new MotorConciliacao().conciliar(c.cda(), c.relatorio(), new Tolerancias(new BigDecimal("0.14"), BigDecimal.ZERO), h);
        assertThat(ligacoes(r)).containsExactly("Alfa→2", "Beta→1");
        assertThat(mudados(r)).hasSize(2);
    }

    // ------------------------------------------------------------------ contagem de concordância

    @ParameterizedTest
    @ValueSource(strings = {"Alfa", "Beta"})
    void devedorConfirmadoNasDuasPosicoesNaoTrocaNada(String nasDuas) {
        // em jun, um dos devedores tinha as duas cotas. Trocar não muda quantos pares o histórico confirma: o
        // confirmado continua confirmado, e o outro continua contrariado
        var h = historico(new Cenario().cota(X, "10000000").cota(Y, "20000000")
                .linha(nasDuas, "FIAGRO", "3.00", "10.0").linha(nasDuas, "FIAGRO", "3.00", "20.0"));
        var r = new Cenario().cota(X, "15000000").cota(Y, "15000000")
                .linha("Alfa", "FIAGRO", "3.00", "15.0").linha("Beta", "FIAGRO", "3.00", "15.0").conciliar(h);
        assertThat(ligacoes(r)).containsExactly("Alfa→1", "Beta→2");
        assertThat(mudados(r)).isEmpty();
    }

    // ------------------------------------------------------------------ duas trocas possíveis

    /** Em jun, Alfa tinha as cotas Y e Z; X não existia. */
    private static HistoricoDePares alfaEmYeZ() {
        return historico(new Cenario().cota(Y, "10000000").cota(Z, "20000000")
                .linha("Alfa", "FIAGRO", "3.00", "10.0").linha("Alfa", "FIAGRO", "3.00", "20.0"));
    }

    @Test
    void entreDuasTrocasDeMesmoGanhoFicaADeMenorAumentoDeErro() {
        // Alfa→X pelo menor erro; trocar com Beta (Alfa→Y) ou com Gama (Alfa→Z) ganha o mesmo. Com Gama o erro
        // aumenta menos
        var r = new Cenario().cota(X, "15550000").cota(Y, "15500000").cota(Z, "15530000")
                .linha("Alfa", "FIAGRO", "3.00", "15.6").linha("Beta", "FIAGRO", "3.00", "15.8")
                .linha("Gama", "FIAGRO", "3.00", "15.7").conciliar(alfaEmYeZ());
        assertThat(ligacoes(r)).containsExactly("Alfa→3", "Beta→2", "Gama→1");
    }

    @Test
    void entreDuasTrocasIguaisFicaAPrimeiraNaOrdemDoDocumento() {
        // tudo igual: trocar com Beta ou com Gama ganha o mesmo e não muda o erro; fica Beta, a primeira
        var r = new Cenario().cota(X, "15700000").cota(Y, "15700000").cota(Z, "15700000")
                .linha("Alfa", "FIAGRO", "3.00", "15.7").linha("Beta", "FIAGRO", "3.00", "15.7")
                .linha("Gama", "FIAGRO", "3.00", "15.7").conciliar(alfaEmYeZ());
        assertThat(ligacoes(r)).containsExactly("Alfa→2", "Beta→1", "Gama→3");
        assertThat(mudados(r)).extracting(Divergencia::redacao).last().asString()
                .contains("a CDA informa LISTA_ATIV/COTAS[1] (cotas do fundo CNPJ 11111111000111), R$ 15,70 mi; "
                        + "sem registro do par escolhido no histórico. Trocar");
    }

    // ------------------------------------------------------------------ confiança

    @Test
    void confirmadoSobeUmNivelEContrariadoFicaBaixo() {
        assertThat(Confianca.de(1, ConcordanciaHistorico.CONFIRMA)).isEqualTo(Confianca.ALTA);
        assertThat(Confianca.de(2, ConcordanciaHistorico.CONFIRMA)).isEqualTo(Confianca.ALTA);
        assertThat(Confianca.de(3, ConcordanciaHistorico.CONFIRMA)).isEqualTo(Confianca.MEDIA);
        assertThat(Confianca.de(3, ConcordanciaHistorico.SEM_HISTORICO)).isEqualTo(Confianca.BAIXA);
        assertThat(Confianca.de(2, ConcordanciaHistorico.SEM_HISTORICO)).isEqualTo(Confianca.MEDIA);
        assertThat(Confianca.de(1, ConcordanciaHistorico.CONTRARIA)).isEqualTo(Confianca.BAIXA);
    }
}
