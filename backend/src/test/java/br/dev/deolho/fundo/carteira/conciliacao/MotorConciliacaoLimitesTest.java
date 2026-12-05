package br.dev.deolho.fundo.carteira.conciliacao;

import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Fronteiras e desempates do motor que o teste de mutação (PITest) mostrou sem teste. Cada caso derruba ao menos um
 * mutante que sobrevivia; os que ficaram vivos de propósito estão em docs/qualidade.md.
 */
class MotorConciliacaoLimitesTest {
    private static final Aplicacao APLICACAO = new Aplicacao(null, null, 0, null);
    private static final Parte SECURITIZADORA = new Parte("02773542000122", "OPEA SECURITIZADORA S.A.");

    private static String resumo(Par p) {
        return p.etapa().numero + ":"
                + String.join(
                        "+",
                        p.linhas().stream().map(l -> l.devedor().orElseThrow()).toList()) + "→"
                + p.posicao().ordem();
    }

    private static Cenario cotas(Cenario c, String devedor, int linhas, String valorMilhoes) {
        for (int i = 0; i < linhas; i++) c.linha(devedor, "FIAGRO", "3.00", valorMilhoes);
        return c;
    }

    // ------------------------------------------------------------------ etapas de crédito

    @Test
    void etapa4NaoSomaLinhasDeTaxaDiferenteDaCda() {
        var r = new Cenario()
                .cra("5", "10132684.76")
                .linha("Vilas Boas", "CRA", "6.00", "6.1")
                .linha("Vilas Boas", "CRA", "6.00", "4.1")
                .conciliar();
        assertThat(r.pares()).isEmpty();
    }

    @Test
    void etapa4SomaQuandoACdaNaoTrazTaxa() {
        var r = new Cenario()
                .cra(null, "10132684.76")
                .linha("Vilas Boas", "CRA", "6.00", "6.1")
                .linha("Vilas Boas", "CRA", "6.00", "4.1")
                .conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> {
            assertThat(resumo(p)).isEqualTo("4:Vilas Boas+Vilas Boas→1");
            assertThat(p.evidencia().erroNormalizado())
                    .isCloseTo(0.67315, within(1e-4)); // 0,0673 ÷ 0,1 (meia unidade de cada linha)
        });
    }

    @Test
    void etapa4SomaForaDoArredondamentoNaoCasa() {
        var r = new Cenario()
                .cra("6", "10500000")
                .linha("Vilas Boas", "CRA", "6.00", "6.1")
                .linha("Vilas Boas", "CRA", "6.00", "4.1")
                .conciliar();
        assertThat(r.pares()).isEmpty();
    }

    @Test
    void etapa4NaoPegaLinhaSozinha() {
        // sem tolerância de só valor, uma linha que difere R$ 0,03 mi de uma posição sem taxa não casa em etapa nenhuma
        var c = new Cenario().cra(null, "10030000").linha("A", "CRA", "4.00", "10.0");
        var r = new MotorConciliacao()
                .conciliar(c.cda(), c.relatorio(), new Tolerancias(BigDecimal.ZERO, new BigDecimal("0.065")));
        assertThat(r.pares()).isEmpty();
    }

    @Test
    void etapa5ExigeAMesmaTaxa() {
        var r = new Cenario()
                .pl("1645126021.13")
                .cra("5.00", "27770152.77")
                .linha("Leal", "CRA", "CDI+", "4.75", "19.4", "1.7")
                .linha("Outros", "CRA", "CDI+", "3.00", "1625.7", "98.8")
                .conciliar();
        assertThat(r.pares()).isEmpty();
    }

    @Test
    void erroNormalizadoEhOErroDivididoPelaTolerancia() {
        var r = new Cenario()
                .cra(null, "10070000")
                .linha("A", "CRA", "4.00", "10.0")
                .conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> {
            assertThat(p.etapa()).isEqualTo(Etapa.SO_VALOR);
            assertThat(p.evidencia().erroNormalizado()).isCloseTo(0.5, within(1e-9));
        });
    }

    @Test
    void toleranciaZeroAceitaSoOExato() {
        var c = new Cenario().cra(null, "10000000").linha("A", "CRA", "4.00", "10.0");
        var r = new MotorConciliacao()
                .conciliar(c.cda(), c.relatorio(), new Tolerancias(BigDecimal.ZERO, BigDecimal.ZERO));
        assertThat(r.pares())
                .singleElement()
                .satisfies(p -> assertThat(p.evidencia().erroNormalizado()).isZero());
    }

    @Test
    void paresSaemNaOrdemDasLinhasENaoNaDasEtapas() {
        // a linha 2 casa na etapa 1, a linha 1 só na etapa 2
        var r = new Cenario()
                .cra("5", "10050000")
                .cra("2.5", "62300000")
                .linha("A", "CRA", "4.00", "10.0")
                .linha("B", "CRA", "2.50", "62.3")
                .conciliar();
        assertThat(r.pares()).extracting(MotorConciliacaoLimitesTest::resumo).containsExactly("2:A→1", "1:B→2");
        assertThat(r.porEtapa())
                .extracting(ResumoEtapa::etapa, ResumoEtapa::linhas, ResumoEtapa::pares)
                .containsExactly(
                        tuple(Etapa.TAXA_E_VALOR, 1, 1),
                        tuple(Etapa.SO_VALOR, 1, 1),
                        tuple(Etapa.COTA_VALOR_RELATIVO, 0, 0),
                        tuple(Etapa.SOMA_DE_LINHAS, 0, 0),
                        tuple(Etapa.TAXA_E_PERCENTUAL_PL, 0, 0));
        assertThat(r.porEtapa().get(1).valorMilhoes()).isEqualByComparingTo("10.0");
    }

    @Test
    void confiancaContaQuantasLinhasCabiamNaPosicao() {
        // só a linha A cabe na posição; B fica de fora: um candidato, confiança alta
        var r = new Cenario()
                .cra("2.5", "62300000")
                .linha("A", "CRA", "2.50", "62.3")
                .linha("B", "CRA", "2.50", "10.0")
                .conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> {
            assertThat(p.candidatos()).isEqualTo(1);
            assertThat(p.confianca()).isEqualTo(Confianca.ALTA);
        });
        assertThat(r.paresDeConfiancaBaixa()).isEmpty();
    }

    @Test
    void tresCandidatosDaoConfiancaBaixa() {
        var r = new Cenario()
                .cra(null, "10000000")
                .cra(null, "10010000")
                .cra(null, "10020000")
                .linha("A", "CRA", "4.00", "10.0")
                .linha("B", "CRA", "4.00", "10.0")
                .linha("C", "CRA", "4.00", "10.0")
                .conciliar();
        assertThat(r.pares()).hasSize(3);
        assertThat(r.paresDeConfiancaBaixa()).hasSize(3);
    }

    @Test
    void diferencaIgualAoArredondamentoNaoEhDivergenciaDeValor() {
        var r = new Cenario()
                .cra("2.5", "62350000")
                .linha("Hohl", "CRA", "2.50", "62.3")
                .conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> assertThat(p.etapa())
                .isEqualTo(Etapa.TAXA_E_VALOR));
        assertThat(r.divergencias()).noneMatch(d -> d.tipo() == TipoDivergencia.VALOR_DIVERGE);
    }

    @Test
    void tituloDeDescricaoLivreComCodigoDeCreditoEhCredito() {
        var c = new Cenario();
        c.posicoes.add(new OutroAtivo(
                1,
                "LISTA_ATIV/DEMAIS_N_CODIF[1]",
                999,
                "CRA PRÉ C/ FLUXO",
                Optional.of(SECURITIZADORA),
                Natureza.ATIVO,
                new BigDecimal("10000000"),
                new Aplicacao(48, null, 0, null)));
        c.posicoes.add(new OutroAtivo(
                2,
                "LISTA_ATIV/DEMAIS_N_CODIF[2]",
                999,
                "VALORES A RECEBER",
                Optional.empty(),
                Natureza.ATIVO,
                new BigDecimal("20000000"),
                APLICACAO));
        c.posicoes.add(new OutroAtivo(
                3,
                "LISTA_ATIV/DEMAIS_N_CODIF[3]",
                999,
                "VALORES A PAGAR",
                Optional.of(SECURITIZADORA),
                Natureza.PASSIVO,
                new BigDecimal("30000000"),
                APLICACAO));
        var r = c.linha("A", "CRA", "Pré", "14.80", "10.0", "16.7")
                .linha("B", "CRA", "Pré", "14.80", "20.0", "33.3")
                .linha("C", "CRA", "Pré", "14.80", "30.0", "50.0")
                .conciliar();
        assertThat(r.pares()).extracting(MotorConciliacaoLimitesTest::resumo).containsExactly("2:A→1");
        assertThat(r.sobrasCda())
                .extracting(s -> s.posicao().ordem(), SobraCda::motivo)
                .containsExactly(
                        tuple(2, MotivoSobraCda.CAIXA_E_EQUIVALENTES), tuple(3, MotivoSobraCda.CAIXA_E_EQUIVALENTES));
    }

    /**
     * O emissor não decide se é crédito: uma compromissada (147) e um depósito a prazo (sem código de aplicação) têm
     * emissor e ficam como caixa e equivalentes; um CRI só com código (152) não tem emissor e é crédito.
     */
    @Test
    void creditoForaDoBlocoEhDecididoPeloCodigoDeAplicacao() {
        var c = new Cenario();
        c.posicoes.add(new OutroAtivo(
                1,
                "LISTA_ATIV/DEMAIS_N_CODIF[1]",
                999,
                "CRA COMP POS REVERSE",
                Optional.of(SECURITIZADORA),
                Natureza.ATIVO,
                new BigDecimal("10000000"),
                new Aplicacao(147, null, 0, null)));
        c.posicoes.add(new OutroAtivo(
                2,
                "LISTA_ATIV/DEP_PRAZO_TIT_IF[1]",
                50,
                "depósito a prazo",
                Optional.of(SECURITIZADORA),
                Natureza.ATIVO,
                new BigDecimal("20000000"),
                APLICACAO));
        c.posicoes.add(new OutroAtivo(
                3,
                "LISTA_ATIV/DEMAIS_CODIF[1]",
                18,
                "código 22E1056953",
                Optional.empty(),
                Natureza.ATIVO,
                new BigDecimal("30000000"),
                new Aplicacao(152, null, 0, null)));
        c.posicoes.add(new OutroAtivo(
                4,
                "LISTA_ATIV/DEMAIS_CODIF[2]",
                18,
                "código 22E1056954",
                Optional.empty(),
                Natureza.PASSIVO,
                new BigDecimal("40000000"),
                new Aplicacao(152, null, 0, null)));
        var r = c.linha("A", "CRA", "Pré", "14.80", "10.0", "10.0")
                .linha("B", "CRA", "Pré", "14.80", "20.0", "20.0")
                .linha("C", "CRI", "IPCA+", "8.67", "30.0", "30.0")
                .linha("D", "CRI", "IPCA+", "8.67", "40.0", "40.0")
                .conciliar();
        assertThat(r.pares()).extracting(MotorConciliacaoLimitesTest::resumo).containsExactly("2:C→3");
        assertThat(r.sobrasCda())
                .extracting(s -> s.posicao().ordem(), SobraCda::motivo)
                .containsExactly(
                        tuple(1, MotivoSobraCda.CAIXA_E_EQUIVALENTES),
                        tuple(2, MotivoSobraCda.CAIXA_E_EQUIVALENTES),
                        tuple(4, MotivoSobraCda.CAIXA_E_EQUIVALENTES));
    }

    /** A Kinea e a XP rotulam as cotas de fundo como FIDC; elas entram na etapa das cotas como as de FIAGRO. */
    @Test
    void cotaRotuladaFidcConciliaComoCota() {
        var r = new Cenario()
                .cota("11111111000111", "10300000")
                .cota("22222222000122", "50000000")
                .linha("FIDC Eurochem", "FIDC", "CDI+", "3.00", "10.0", "16.7")
                .linha("Fiagro X", "FIAGRO", "CDI+", "3.00", "50.0", "83.3")
                .conciliar();
        assertThat(r.pares())
                .extracting(MotorConciliacaoLimitesTest::resumo)
                .containsExactly("3:FIDC Eurochem→1", "3:Fiagro X→2");
    }

    // ------------------------------------------------------------------ cotas

    @Test
    void empateEmValorFicaComOMenorErroQuandoASomaVemDepois() {
        // cada tranche sozinha cabe em Q1 e Q2 (3% e 4%); a soma cabe exata em P. Os dois arranjos conciliam R$ 20 mi.
        var r = cotas(
                        new Cenario()
                                .cota("11111111000111", "10300000")
                                .cota("22222222000122", "10400000")
                                .cota("33333333000133", "20000000"),
                        "X",
                        2,
                        "10.0")
                .conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> {
            assertThat(resumo(p)).isEqualTo("4:X+X→3");
            assertThat(p.evidencia().regra()).isEqualTo("mesmo devedor; |soma das linhas − R$ CDA| ≤ 6,5% da soma");
        });
    }

    @Test
    void empateEmValorFicaComOMenorErroQuandoASomaEhPior() {
        // tranches exatas em Q1 e Q2; a soma também cabe em P, mas com 5% de erro
        var r = cotas(
                        new Cenario()
                                .cota("11111111000111", "10000000")
                                .cota("22222222000122", "10000000")
                                .cota("33333333000133", "21000000"),
                        "X",
                        2,
                        "10.0")
                .conciliar();
        assertThat(r.pares()).hasSize(2).allSatisfy(p -> assertThat(p.etapa()).isEqualTo(Etapa.COTA_VALOR_RELATIVO));
        assertThat(r.pares()).extracting(p -> p.posicao().ordem()).containsExactlyInAnyOrder(1, 2);
        assertThat(r.pares().getFirst().evidencia().regra())
                .isEqualTo("|R$ relatório − R$ CDA| ≤ 6,5% do valor do relatório");
    }

    @Test
    void trancheSozinhaNaoEntraComoSoma() {
        // nenhuma soma cabe: as duas linhas casam sozinhas, cada uma com um só candidato
        var r = new Cenario()
                .cota("11111111000111", "10000000")
                .cota("22222222000122", "30000000")
                .linha("X", "FIAGRO", "3.00", "10.0")
                .linha("X", "FIAGRO", "3.00", "30.0")
                .conciliar();
        assertThat(r.pares()).hasSize(2).allSatisfy(p -> {
            assertThat(p.etapa()).isEqualTo(Etapa.COTA_VALOR_RELATIVO);
            assertThat(p.confianca()).isEqualTo(Confianca.ALTA);
        });
    }

    @Test
    void outraLinhaQueCabiaNaCotaBaixaAConfianca() {
        var r = new Cenario()
                .cota("11111111000111", "10000000")
                .linha("A", "FIAGRO", "3.00", "10.0")
                .linha("B", "FIAGRO", "3.00", "10.3")
                .conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> {
            assertThat(resumo(p)).isEqualTo("3:A→1");
            assertThat(p.candidatos()).isEqualTo(2);
            assertThat(p.confianca()).isEqualTo(Confianca.MEDIA);
        });
    }

    @Test
    void variasSomasPossiveisParaAMesmaCotaBaixamAConfianca() {
        // {10 + 10,3} e {10 + 10,3} (as duas primeiras com a terceira) e {10 + 10} cabem na cota de R$ 20 mi
        var r = new Cenario()
                .cota("11111111000111", "20000000")
                .linha("X", "FIAGRO", "3.00", "10.0")
                .linha("X", "FIAGRO", "3.00", "10.0")
                .linha("X", "FIAGRO", "3.00", "10.3")
                .conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> {
            assertThat(p.etapa()).isEqualTo(Etapa.SOMA_DE_LINHAS);
            assertThat(p.valorRelatorioMilhoes()).isEqualByComparingTo("20.3");
            assertThat(p.candidatos()).isEqualTo(3);
            assertThat(p.confianca()).isEqualTo(Confianca.BAIXA);
        });
    }

    @Test
    void ateSeisLinhasDeCotaPorDevedorSaoEnumeradas() {
        var seis = cotas(new Cenario().cota("11111111000111", "3000000"), "X", 6, "1.0");
        assertThatCode(seis::conciliar).doesNotThrowAnyException();
        var sete = cotas(new Cenario().cota("11111111000111", "3000000"), "X", 7, "1.0");
        assertThatThrownBy(sete::conciliar)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("7 linhas de cota para X: acima de 6");
    }

    @Test
    void combinacoesDemaisSaoRecusadasAntesDeEnumerar() {
        // três devedores com seis tranches de R$ 1 mi e cotas de 2 a 6: 58 formas cada, 58³ > 65.536
        var c = new Cenario();
        for (var v : new String[] {"2000000", "3000000", "4000000", "5000000", "6000000"}) c.cota("11111111000111", v);
        for (var d : new String[] {"X", "Y", "Z"}) cotas(c, d, 6, "1.0");
        assertThatThrownBy(c::conciliar)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mais de 65536 formas");
    }

    @Test
    void cotaDeValorZeroNoRelatorioNaoCasaNemDivide() {
        var r = new Cenario()
                .cota("11111111000111", "0")
                .linha("X", "FIAGRO", "CDI+", "3.00", "0.0", "0.0")
                .conciliar();
        assertThat(r.pares()).isEmpty();
        assertThat(r.fracaoConciliada()).isEqualByComparingTo("1"); // nada conciliável: 0 de 0
    }

    // ------------------------------------------------------------------ sobras

    @Test
    void posicaoMaisProximaEhDaMesmaClasseESemTaxaIgualNaoDizMesmaTaxa() {
        // Z casa com a quarta posição: a mais próxima de A continua "livre"
        var r = new Cenario()
                .cota("11111111000111", "49000000")
                .cra("5", "30000000")
                .cra("6", "80000000")
                .cra("2.5", "5000000")
                .linha("A", "CRA", "4.00", "50.0")
                .linha("Z", "CRA", "2.50", "5.0")
                .conciliar();
        assertThat(r.pares()).extracting(MotorConciliacaoLimitesTest::resumo).containsExactly("1:Z→4");
        assertThat(r.sobrasRelatorio())
                .singleElement()
                .satisfies(
                        s -> assertThat(s.detalhe())
                                .endsWith(
                                        "a posição mais próxima em valor é LISTA_ATIV/TIT_AGRO_CRED_PRIV[2] (emissor CNPJ 02773542000122, "
                                                + "OPEA SECURITIZADORA S.A., vencimento 2030-01-01) (diferença de R$ -20,00 mi; livre)"));
    }

    @Test
    void posicaoDeMesmaTaxaVemAntesDaMaisProximaEDizSeJaFoiLigada() {
        var r = new Cenario()
                .cra("2.5", "62300000")
                .cra("6", "71000000")
                .linha("A", "CRA", "2.50", "62.3")
                .linha("B", "CRA", "2.50", "75.0")
                .conciliar();
        assertThat(r.sobrasRelatorio()).singleElement().satisfies(s -> assertThat(s.detalhe())
                .contains("a posição de mesma taxa mais próxima em valor é LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]")
                .endsWith("(diferença de R$ -12,70 mi; já ligada na etapa 1 a A (linha 1))"));
    }

    @Test
    void semPosicaoDaClasseADetalheDiz() {
        var r = new Cenario()
                .cra("2.5", "62300000")
                .linha("X", "FIAGRO", "3.00", "10.0")
                .conciliar();
        assertThat(r.sobrasRelatorio()).singleElement().satisfies(s -> assertThat(s.detalhe())
                .endsWith("a CDA não tem posição dessa classe"));
    }

    @Test
    void cotaQueBateComLinhaDeCaixaSoAteOArredondamento() {
        var r = new Cenario()
                .cota("11111111000111", "254015000")
                .cota("22222222000122", "254016000")
                .linha(null, "FIAGRO", "%CDI", "91", "254.01", "15.45")
                .conciliar();
        assertThat(r.sobrasCda())
                .extracting(SobraCda::motivo)
                .containsExactly(MotivoSobraCda.CORRESPONDE_A_LINHA_DE_CAIXA, MotivoSobraCda.SEM_LINHA_NAS_TOLERANCIAS);
        assertThat(r.sobrasCda().getFirst().detalhe())
                .isEqualTo("o valor bate com a linha de caixa \"Caixa\" (R$ 254,01 mi), que fica fora da conciliação");
    }

    @Test
    void sobrasDaCdaSaemNaOrdemDoDocumento() {
        var r = new Cenario()
                .cota("11111111000111", "5000000")
                .tituloPublico("7000000")
                .conciliar();
        assertThat(r.sobrasCda())
                .extracting(s -> s.posicao().ordem(), SobraCda::motivo)
                .containsExactly(
                        tuple(1, MotivoSobraCda.SEM_LINHA_NAS_TOLERANCIAS),
                        tuple(2, MotivoSobraCda.CAIXA_E_EQUIVALENTES));
    }

    // ------------------------------------------------------------------ percentual do PL

    @Test
    void percentualNoLimiteDaToleranciaNaoEhIncoerente() {
        // 10,0 de 100,0 é 10%; tolerância = 0,05 (%PL impresso) + 0,05 × 100 ÷ 100 (valor impresso) = 0,1
        var r = new Cenario()
                .cra("2.5", "90000000")
                .linha("A", "CRA", "CDI+", "4.00", "10.0", "10.1")
                .linha("B", "CRA", "CDI+", "2.50", "90.0", "90.0")
                .conciliar();
        assertThat(r.divergencias()).noneMatch(d -> d.tipo() == TipoDivergencia.PERCENTUAL_INCOERENTE);
    }

    @Test
    void percentualIncoerenteDeLinhaSemParNaoPegaOParDeOutraLinha() {
        var r = new Cenario()
                .cra("2.5", "90000000")
                .linha("A", "CRA", "CDI+", "4.00", "10.0", "12.0")
                .linha("B", "CRA", "CDI+", "2.50", "90.0", "90.0")
                .conciliar();
        assertThat(r.divergencias())
                .filteredOn(d -> d.tipo() == TipoDivergencia.PERCENTUAL_INCOERENTE)
                .singleElement()
                .satisfies(d -> {
                    assertThat(d.posicao()).isEmpty();
                    assertThat(d.cdaInforma()).isEqualTo("nenhuma posição ligada a esta linha");
                });
    }

    @Test
    void caixaFicaForaDaConferenciaDoPercentual() {
        var r = new Cenario()
                .cra("2.5", "90000000")
                .linha(null, null, "%CDI", "100.0", "10.0", "50.0")
                .linha("B", "CRA", "CDI+", "2.50", "90.0", "90.0")
                .conciliar();
        assertThat(r.divergencias()).noneMatch(d -> d.tipo() == TipoDivergencia.PERCENTUAL_INCOERENTE);
    }

    @Test
    void relatorioDeTotalZeroNaoDivide() {
        var c = new Cenario().cra("2.5", "1000000").linha("A", "CRA", "CDI+", "2.50", "0.0", "0.0");
        assertThatCode(c::conciliar).doesNotThrowAnyException();
    }

    // ------------------------------------------------------------------ redação e parâmetros

    @Test
    void emissorSemNomeFicaSemNome() {
        var cra = new CreditoPrivado(
                3,
                "LISTA_ATIV/TIT_AGRO_CRED_PRIV[3]",
                36,
                new Parte("02773542000122", null),
                LocalDate.of(2030, 1, 1),
                new Remuneracao.NaoInformada(),
                true,
                BigDecimal.ONE,
                APLICACAO);
        assertThat(MotorConciliacao.descrever(cra))
                .isEqualTo("LISTA_ATIV/TIT_AGRO_CRED_PRIV[3] (emissor CNPJ 02773542000122, vencimento 2030-01-01)");
    }

    @Test
    void toleranciaNegativaEhRecusadaEZeroNao() {
        assertThatCode(() -> new Tolerancias(BigDecimal.ZERO, BigDecimal.ZERO)).doesNotThrowAnyException();
        assertThatThrownBy(() -> new Tolerancias(new BigDecimal("-0.01"), BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Tolerancias(BigDecimal.ZERO, new BigDecimal("-0.001")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
