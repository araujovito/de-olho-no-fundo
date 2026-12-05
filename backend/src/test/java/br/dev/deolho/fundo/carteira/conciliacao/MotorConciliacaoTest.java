package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Cada etapa e cada tipo de divergência num caso pequeno, com os números dos documentos reais. */
class MotorConciliacaoTest {

    private static String resumo(Par p) {
        return p.etapa().numero + ":" + String.join("+", p.linhas().stream().map(l -> l.devedor().orElseThrow()).toList())
                + "→" + p.posicao().ordem();
    }

    @Test
    void etapa1MesmaTaxaEValorDentroDoArredondamento() {
        var r = new Cenario().cra("2.5", "62349999.99").cra("2.5", "40100000")
                .linha("Hohl", "CRA", "2.50", "62.3").conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> {
            assertThat(resumo(p)).isEqualTo("1:Hohl→1");
            assertThat(p.confianca()).isEqualTo(Confianca.ALTA);
            assertThat(p.evidencia().diferencaMilhoes()).isEqualByComparingTo("0.04999999");
        });
        assertThat(r.divergencias()).noneMatch(d -> d.tipo() == TipoDivergencia.VALOR_DIVERGE);
    }

    @Test
    void foraDoArredondamentoNaoEhEtapa1() {
        // 62,3 impresso cobre de 62,25 a 62,35; R$ 62,36 mi cai na etapa 2 e o valor vira divergência
        var r = new Cenario().cra("2.5", "62360000").linha("Hohl", "CRA", "2.50", "62.3").conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> assertThat(p.etapa()).isEqualTo(Etapa.SO_VALOR));
        assertThat(r.divergencias()).extracting(Divergencia::tipo).contains(TipoDivergencia.VALOR_DIVERGE);
    }

    @Test
    void etapa2TaxaDivergenteViraDivergenciaComRedacaoNeutra() {
        var r = new Cenario().cra("5", "44700405.96").linha("Frialto", "CRA", "6.50", "44.7").conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> assertThat(p.etapa()).isEqualTo(Etapa.SO_VALOR));
        assertThat(r.divergencias()).filteredOn(d -> d.tipo() == TipoDivergencia.TAXA_DIVERGE).singleElement()
                .satisfies(d -> assertThat(d.redacao()).isEqualTo(
                        "o relatório informa taxa CDI+ 6,50% para Frialto (linha 1); a CDA informa taxa OUT 100% + 5% em "
                                + "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1] (emissor CNPJ 02773542000122, OPEA SECURITIZADORA S.A., "
                                + "vencimento 2030-01-01)"));
    }

    @Test
    void percentualDoCdiCasaComPercentualDoIndexadorDaCda() {
        var r = new Cenario().craPercentual("106.5", "36320556.21")
                .linha("LAR Cooperativa", "CRA", "%CDI", "106.50", "36.3", "2.2").conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> assertThat(p.etapa()).isEqualTo(Etapa.TAXA_E_VALOR));
    }

    @Test
    void atribuicaoOtimaLigaOQueOGulosoDeixariaDeFora() {
        // sem taxa na CDA, só valor (tolerância R$ 0,14 mi). O guloso liga A (10,0) a X (10,08), o menor erro,
        // e B (10,2) fica sem par: Y (9,9) está a R$ 0,3 mi. O ótimo liga A a Y e B a X.
        var r = new Cenario().cra(null, "10080000").cra(null, "9900000")
                .linha("A", "CRA", "4.00", "10.0").linha("B", "CRA", "4.00", "10.2").conciliar();
        assertThat(r.pares()).extracting(MotorConciliacaoTest::resumo).containsExactly("2:A→2", "2:B→1");
        assertThat(r.pares()).extracting(Par::confianca).containsOnly(Confianca.MEDIA);
        assertThat(r.sobrasRelatorio()).isEmpty();
    }

    @Test
    void etapa4SeriesDeUmCraSomamUmaPosicao() {
        var r = new Cenario().cra("6", "10132684.76")
                .linha("Vilas Boas", "CRA", "6.00", "6.1").linha("Vilas Boas", "CRA", "6.00", "4.1").conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> assertThat(resumo(p)).isEqualTo("4:Vilas Boas+Vilas Boas→1"));
        assertThat(r.divergencias()).filteredOn(d -> d.tipo() == TipoDivergencia.LINHAS_SOMADAS).singleElement()
                .satisfies(d -> assertThat(d.redacao()).startsWith(
                        "o relatório informa Vilas Boas (linha 1, 2) em 2 linhas (R$ 6,1 mi + R$ 4,1 mi = R$ 10,2 mi); "
                                + "a CDA informa uma posição"));
    }

    @Test
    void cotasSomadasNaoPerdemParaUmaTrancheSozinha() {
        // mar/2026: Portal Agro e Fiagro Biotrop têm R$ 16,1 mi cada; a cota de R$ 16,01 mi cabe às duas. Só a Portal
        // Agro tem outra tranche (R$ 5,3 mi), e 16,1 + 5,3 fecha com a cota de R$ 21,40 mi. Em sequência, a etapa 3
        // poderia dar a cota de 16,01 à Portal Agro e deixar Biotrop e a cota de 21,40 sem par.
        var r = new Cenario().cota("52908543000105", "16007958.82").cota("63884798000100", "21396271.93")
                .linha("Portal Agro", "FIAGRO", "%CDI", "100.00", "16.1", "1.0")
                .linha("Fiagro Biotrop", "FIAGRO", "CDI+", "3.00", "16.1", "1.0")
                .linha("Portal Agro", "FIAGRO", "CDI+", "5.00", "5.3", "0.3").conciliar();
        assertThat(r.pares()).extracting(MotorConciliacaoTest::resumo)
                .containsExactlyInAnyOrder("4:Portal Agro+Portal Agro→2", "3:Fiagro Biotrop→1");
        assertThat(r.sobrasRelatorio()).isEmpty();
    }

    @Test
    void etapa5PercentualBateComACdaEnquantoOValorNao() {
        // Leal, set/2026: R$ 19,4 mi impresso com 1,7% do PL; a CDA tem R$ 27,77 mi, que são 1,69% do PL
        var r = new Cenario().pl("1645126021.13").cra("4.75", "27770152.77")
                .linha("Leal", "CRA", "CDI+", "4.75", "19.4", "1.7")
                .linha("Outros", "CRA", "CDI+", "3.00", "1625.7", "98.8").conciliar();
        assertThat(r.pares()).singleElement().satisfies(p -> assertThat(resumo(p)).isEqualTo("5:Leal→1"));
        assertThat(r.divergencias()).extracting(Divergencia::tipo)
                .contains(TipoDivergencia.VALOR_DIVERGE, TipoDivergencia.PERCENTUAL_INCOERENTE);
        assertThat(r.divergencias()).filteredOn(d -> d.tipo() == TipoDivergencia.PERCENTUAL_INCOERENTE).singleElement()
                .satisfies(d -> assertThat(d.redacao()).isEqualTo(
                        "o relatório informa R$ 19,4 mi e 1,7% do PL para Leal (R$ 19,4 mi são 1,18% do total de "
                                + "R$ 1.645,1 mi); a CDA informa R$ 27,77 mi, 1,69% do PL, em LISTA_ATIV/TIT_AGRO_CRED_PRIV[1] "
                                + "(emissor CNPJ 02773542000122, OPEA SECURITIZADORA S.A., vencimento 2030-01-01)"));
    }

    @Test
    void nadaEhAdivinhadoOQueNaoFechaViraSobraComMotivo() {
        // Consentini, jun/2026: mesma taxa, R$ 75,8 mi × R$ 72,22 mi, e o %PL também não bate
        var r = new Cenario().pl("1650484962.11").cra("4.8", "72218401.39")
                .linha("Consentini", "CRA", "CDI+", "4.80", "75.8", "4.6").conciliar();
        assertThat(r.pares()).isEmpty();
        assertThat(r.sobrasRelatorio()).singleElement().satisfies(s -> {
            assertThat(s.motivo()).isEqualTo(MotivoSobraRelatorio.SEM_POSICAO_NAS_TOLERANCIAS);
            assertThat(s.detalhe()).contains("de mesma taxa mais próxima", "diferença de R$ -3,58 mi", "livre");
        });
        assertThat(r.sobrasCda()).singleElement().satisfies(s ->
                assertThat(s.motivo()).isEqualTo(MotivoSobraCda.SEM_LINHA_NAS_TOLERANCIAS));
        assertThat(r.fracaoConciliada()).isEqualByComparingTo("0");
    }

    @Test
    void caixaFicaForaEAsSobrasDaCdaTrazemOMotivo() {
        var r = new Cenario().tituloPublico("137694326.01").cota("68164780000149", "254008918.75").cra("2.5", "62300000")
                .linha("Hohl", "CRA", "2.50", "62.3")
                .linha(null, "FIAGRO", "%CDI", "91", "254.01", "15.45")
                .linha(null, null, "%CDI", "100.0", "65.89", "4.01").conciliar();
        assertThat(r.linhasDeCaixa()).hasSize(2);
        assertThat(r.valorConciliavelMilhoes()).isEqualByComparingTo("62.3");
        assertThat(r.fracaoConciliada()).isEqualByComparingTo("1");
        assertThat(r.sobrasCda()).extracting(SobraCda::motivo)
                .containsExactly(MotivoSobraCda.CAIXA_E_EQUIVALENTES, MotivoSobraCda.CORRESPONDE_A_LINHA_DE_CAIXA);
    }

    @Test
    void tipoDesconhecidoNaoEhLigado() {
        var r = new Cenario().cra("2.5", "62300000").linha("X", null, "2.50", "62.3").conciliar();
        assertThat(r.pares()).isEmpty();
        assertThat(r.sobrasRelatorio()).extracting(SobraRelatorio::motivo)
                .containsExactly(MotivoSobraRelatorio.TIPO_NAO_RECONHECIDO);
    }

    @Test
    void ambiguidadeBaixaAConfianca() {
        // dez/2025: Biotrop e Ponto Rural, R$ 15,2 mi cada, para duas cotas de R$ 15,18 e 15,19 mi
        var r = new Cenario().cota("57131490000182", "15183331.77").cota("52908543000105", "15191878.93")
                .linha("Fiagro Biotrop", "FIAGRO", "3.00", "15.2").linha("FIAGRO Ponto Rural", "FIAGRO", "3.00", "15.2")
                .conciliar();
        assertThat(r.pares()).hasSize(2).extracting(Par::confianca).containsOnly(Confianca.MEDIA);
        assertThat(List.of(r.pares().get(0).posicao(), r.pares().get(1).posicao())).doesNotHaveDuplicates();
    }
}
