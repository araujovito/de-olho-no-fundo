package br.dev.deolho.fundo.carteira.lookthrough;

import static br.dev.deolho.fundo.carteira.lookthrough.Montagem.bd;
import static br.dev.deolho.fundo.carteira.lookthrough.Montagem.fundo;
import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough.Motivo;
import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough.NaoDetalhada;
import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough.Passo;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

class LookThroughTest {
    static final String RAIZ = "42479593000160";
    static final String A = "11111111000111";
    static final String B = "22222222000122";
    static final String C = "33333333000133";
    static final String D = "44444444000144";
    static final String SEC = "02773542000122";

    private final LookThrough motor = new LookThrough(LookThrough.Parametros.PADRAO);

    private ResultadoLookThrough abrir(Carteira raiz, Carteira... investidos) {
        return motor.abrir(raiz, Carteiras.emMemoria(List.of(investidos)));
    }

    @Test
    void rejeitaCotaIncoerentePeloValorDeclaradoMesmoAposRateio() {
        var raiz = fundo(RAIZ, "1000").credito(SEC, "900").cota(A, "100").carteira();
        var a = fundo(A, "1000").credito(SEC, "880").cota(B, "120").carteira();
        var b = fundo(B, "100").credito(SEC, "100").carteira();

        var r = abrir(raiz, a, b);

        assertThat(r.fundosAbertos()).extracting(f -> f.cnpj()).containsExactly(A);
        assertThat(r.naoDetalhadas()).singleElement().satisfies(n -> {
            assertThat(n.motivo()).isEqualTo(Motivo.PL_INCOERENTE);
            assertThat(n.valor()).isEqualByComparingTo("12");
            assertThat(n.detalhe()).contains("120", "PL declarado 100");
        });
        assertThat(r.total()).isEqualByComparingTo("1000");
    }

    @Test
    void separaDiretaDeIndiretaEReparteNaProporcaoDoValorSobreOPl() {
        var raiz = fundo(RAIZ, "1000").credito(SEC, "700").cota(A, "300").carteira();
        var a = fundo(A, "1200")
                .credito(SEC, "900")
                .credito("55555555000155", "400")
                .pagar("100")
                .carteira();

        var r = abrir(raiz, a);

        assertThat(r.diretas()).singleElement().satisfies(d -> assertThat(d.valor())
                .isEqualByComparingTo("700"));
        assertThat(r.indiretas())
                .extracting(i -> i.valor().stripTrailingZeros().toPlainString())
                .containsExactly("225", "100", "-25");
        assertThat(r.indiretas()).allSatisfy(i -> {
            assertThat(i.fator()).isEqualByComparingTo("0.25");
            assertThat(i.fundo()).isEqualTo(A);
            assertThat(i.competenciaFundo()).isEqualTo(Montagem.SET);
            assertThat(i.caminho()).containsExactly(new Passo(RAIZ, "LISTA_ATIV/COTAS[1]", A));
        });
        assertThat(r.naoDetalhadas()).isEmpty();
        assertThat(r.totalDireto()).isEqualByComparingTo("700");
        assertThat(r.totalIndiretoDetalhado()).isEqualByComparingTo("300");
        assertThat(r.totalIndiretoNaoDetalhado()).isEqualByComparingTo("0");
        assertThat(r.total()).isEqualByComparingTo("1000");
        assertThat(r.fundosAbertos()).singleElement().satisfies(f -> {
            assertThat(f.cnpj()).isEqualTo(A);
            assertThat(f.nivel()).isEqualTo(1);
            assertThat(f.valorAtribuido()).isEqualByComparingTo("300");
            assertThat(f.plInvestido()).isEqualByComparingTo("1200");
            assertThat(f.saldoInvestido()).isEqualByComparingTo("1200");
            assertThat(f.participacao()).isEqualByComparingTo("0.25");
            assertThat(f.defasagemMeses()).isZero();
            assertThat(f.documento()).isEqualTo("doc-" + A + "-" + Montagem.SET);
        });
    }

    @Test
    void aSobraEntrePlESaldoDoInvestidoViraUmaLinhaNaoDetalhada() {
        var raiz = fundo(RAIZ, "100").cota(A, "100").carteira();
        var a = fundo(A, "1000").credito(SEC, "990").carteira(); // 1% abaixo do PL, dentro dos 2%

        var r = abrir(raiz, a);

        assertThat(r.indiretas()).singleElement().satisfies(i -> assertThat(i.valor())
                .isEqualByComparingTo("99"));
        assertThat(r.naoDetalhadas()).singleElement().satisfies(n -> {
            assertThat(n.motivo()).isEqualTo(Motivo.DIFERENCA_SALDO_PL);
            assertThat(n.valor()).isEqualByComparingTo("1");
            assertThat(n.item()).isNull();
            assertThat(n.detalhe()).contains("PL 1000", "posições 990");
        });
        assertThat(r.total()).isEqualByComparingTo("100");
    }

    @Test
    void diferencaDoProprioFundoRaizFicaNaDireta() {
        var raiz = fundo(RAIZ, "1000").credito(SEC, "980").carteira();

        var r = abrir(raiz);

        assertThat(r.diferencaSaldoPlRaiz()).isEqualByComparingTo("20");
        assertThat(r.totalDireto()).isEqualByComparingTo("1000");
        assertThat(r.total()).isEqualByComparingTo("1000");
    }

    @Test
    void cotaSemCarteiraFicaNaoDetalhadaComOMotivoDaFonte() {
        var raiz = fundo(RAIZ, "100").cota(A, "40").credito(SEC, "60").carteira();

        var r = abrir(raiz);

        assertThat(r.naoDetalhadas()).singleElement().satisfies(n -> {
            assertThat(n.motivo()).isEqualTo(Motivo.CARTEIRA_NAO_DIVULGADA);
            assertThat(n.valor()).isEqualByComparingTo("40");
            assertThat(n.caminho()).containsExactly(new Passo(RAIZ, "LISTA_ATIV/COTAS[1]", A));
            assertThat(n.detalhe()).contains(A, "2026-09");
        });
        assertThat(r.totalIndiretoNaoDetalhado()).isEqualByComparingTo("40");
        assertThat(r.naoDetalhadoPorMotivo()).containsOnlyKeys(Motivo.CARTEIRA_NAO_DIVULGADA);
        assertThat(r.fundosAbertos()).isEmpty();
    }

    @Test
    void carteiraDeOutraCompetenciaSoServeDentroDaDefasagemEAparece() {
        var raiz = fundo(RAIZ, "100").cota(A, "100").carteira();
        var junho = fundo(A, YearMonth.of(2026, 6), "1000").credito(SEC, "1000").carteira();
        var maio = fundo(A, YearMonth.of(2026, 5), "1000")
                .credito("55555555000155", "1000")
                .carteira();
        var outubro = fundo(A, YearMonth.of(2026, 10), "1000")
                .credito("66666666000166", "1000")
                .carteira();
        var carteiras = Carteiras.emMemoria(List.of(maio, junho, outubro));

        var exata = new LookThrough(LookThrough.Parametros.PADRAO).abrir(raiz, carteiras);
        assertThat(exata.naoDetalhadas())
                .extracting(NaoDetalhada::motivo)
                .containsExactly(Motivo.CARTEIRA_NAO_DIVULGADA);

        var tresMeses = new LookThrough(new LookThrough.Parametros(3, 3, bd("0.02"))).abrir(raiz, carteiras);
        assertThat(tresMeses.fundosAbertos()).singleElement().satisfies(f -> {
            assertThat(f.competenciaInvestido()).isEqualTo(YearMonth.of(2026, 6));
            assertThat(f.competenciaRaiz()).isEqualTo(Montagem.SET);
            assertThat(f.defasagemMeses()).isEqualTo(3);
        });
        assertThat(tresMeses.indiretas()).singleElement().satisfies(i -> {
            assertThat(i.item().emissor().cnpj()).isEqualTo(SEC);
            assertThat(i.competenciaFundo()).isEqualTo(YearMonth.of(2026, 6));
        });

        var doisMeses = new LookThrough(new LookThrough.Parametros(3, 2, bd("0.02"))).abrir(raiz, carteiras);
        assertThat(doisMeses.fundosAbertos()).isEmpty();
    }

    @Test
    void naMesmaCompetenciaODesempateEPeloDocumento() {
        var raiz = fundo(RAIZ, "100").cota(A, "100").carteira();
        var v1 = fundo(A, "1000").documento("100").credito(SEC, "1000").carteira();
        var v2 = fundo(A, "1000")
                .documento("200")
                .credito("55555555000155", "1000")
                .carteira();

        var r1 = abrir(raiz, v1, v2);
        var r2 = abrir(raiz, v2, v1);

        assertThat(r1.fundosAbertos())
                .extracting(ResultadoLookThrough.FundoAberto::documento)
                .containsExactly("200");
        assertThat(r2.fundosAbertos())
                .extracting(ResultadoLookThrough.FundoAberto::documento)
                .containsExactly("200");
    }

    @Test
    void plNaoPositivoNaoEAberto() {
        var raiz = fundo(RAIZ, "100").cota(A, "50").cota(B, "50").carteira();
        var a = fundo(A, "0").credito(SEC, "10").carteira();
        var b = fundo(B, "-5").pagar("5").carteira();

        var r = abrir(raiz, a, b);

        assertThat(r.naoDetalhadas()).extracting(NaoDetalhada::motivo).containsOnly(Motivo.PL_INCOERENTE);
        assertThat(r.naoDetalhadas())
                .extracting(NaoDetalhada::detalhe)
                .containsExactly("PL declarado 0", "PL declarado -5");
        assertThat(r.total()).isEqualByComparingTo("100");
    }

    @Test
    void valorMaiorQueOPlDoInvestidoNaoEAberto() {
        var raiz = fundo(RAIZ, "100").cota(A, "50").carteira();
        var a = fundo(A, "49.99").credito(SEC, "49.99").carteira();

        var r = abrir(raiz, a);

        assertThat(r.naoDetalhadas()).singleElement().satisfies(n -> {
            assertThat(n.motivo()).isEqualTo(Motivo.PL_INCOERENTE);
            assertThat(n.detalhe()).isEqualTo("valor atribuído 50 maior que o PL declarado 49.99");
        });
    }

    @Test
    void valorIgualAoPlDoInvestidoEAberto() {
        var raiz = fundo(RAIZ, "100").cota(A, "50").carteira();
        var a = fundo(A, "50").credito(SEC, "50").carteira();

        assertThat(abrir(raiz, a).indiretas()).singleElement().satisfies(i -> assertThat(i.fator())
                .isEqualByComparingTo("1"));
    }

    @Test
    void cotaComValorNaoPositivoNaoEAberta() {
        var raiz = fundo(RAIZ, "100").credito(SEC, "100").cota(A, "0").carteira();
        var a = fundo(A, "50").credito(SEC, "50").carteira();

        var r = abrir(raiz, a);

        assertThat(r.naoDetalhadas()).singleElement().satisfies(n -> {
            assertThat(n.motivo()).isEqualTo(Motivo.PL_INCOERENTE);
            assertThat(n.detalhe()).isEqualTo("valor atribuído não positivo: 0");
        });
    }

    @Test
    void toleranciaDeSaldoContraPlTemFronteiraInclusiva() {
        var raiz = fundo(RAIZ, "100")
                .cota(A, "10")
                .cota(B, "10")
                .cota(C, "10")
                .credito(SEC, "70")
                .carteira();
        var noLimite = fundo(A, "1000").credito(SEC, "1020").carteira(); // exatamente 2%
        var abaixo = fundo(B, "1000").credito(SEC, "980").carteira(); // exatamente 2%, para baixo
        var acima = fundo(C, "1000").credito(SEC, "1020.01").carteira();

        var r = abrir(raiz, noLimite, abaixo, acima);

        assertThat(r.fundosAbertos())
                .extracting(ResultadoLookThrough.FundoAberto::cnpj)
                .containsExactly(A, B);
        assertThat(r.naoDetalhadas())
                .filteredOn(n -> n.motivo() == Motivo.PL_INCOERENTE)
                .singleElement()
                .satisfies(n -> assertThat(n.detalhe())
                        .isEqualTo("PL declarado 1000; posições declaradas somam 1020.01 (2.0% do PL)"));
        assertThat(r.total()).isEqualByComparingTo("100");
    }

    @Test
    void oProprioFundoRaizDentroDoInvestidoECiclo() {
        var raiz = fundo(RAIZ, "100").cota(A, "50").credito(SEC, "50").carteira();
        var a = fundo(A, "200").cota(RAIZ, "20").credito(SEC, "180").carteira();

        var r = abrir(raiz, a);

        assertThat(r.naoDetalhadas()).singleElement().satisfies(n -> {
            assertThat(n.motivo()).isEqualTo(Motivo.CICLO);
            assertThat(n.valor()).isEqualByComparingTo("5");
            assertThat(n.caminho()).extracting(Passo::investido).containsExactly(A, RAIZ);
            assertThat(n.detalhe()).startsWith(RAIZ + " já está no caminho");
        });
        assertThat(r.totalIndiretoDetalhado()).isEqualByComparingTo("45");
        assertThat(r.total()).isEqualByComparingTo("100");
    }

    @Test
    void cicloEntreDoisInvestidosParaNoSegundoRetorno() {
        var raiz = fundo(RAIZ, "100").cota(A, "100").carteira();
        var a = fundo(A, "100").cota(B, "50").credito(SEC, "50").carteira();
        var b = fundo(B, "100").cota(A, "40").credito("55555555000155", "60").carteira();

        var r = abrir(raiz, a, b);

        assertThat(r.fundosAbertos())
                .extracting(ResultadoLookThrough.FundoAberto::cnpj)
                .containsExactly(A, B);
        assertThat(r.fundosAbertos())
                .extracting(ResultadoLookThrough.FundoAberto::nivel)
                .containsExactly(1, 2);
        assertThat(r.naoDetalhadas()).singleElement().satisfies(n -> {
            assertThat(n.motivo()).isEqualTo(Motivo.CICLO);
            assertThat(n.valor()).isEqualByComparingTo("20");
            assertThat(n.caminho()).extracting(Passo::investido).containsExactly(A, B, A);
        });
        assertThat(r.totalIndiretoDetalhado()).isEqualByComparingTo("80");
        assertThat(r.total()).isEqualByComparingTo("100");
    }

    @Test
    void mesmoFundoPorDoisCaminhosNaoECicloECadaParteEContadaUmaVez() {
        var raiz = fundo(RAIZ, "100").cota(A, "50").cota(B, "50").carteira();
        var a = fundo(A, "100").cota(D, "100").carteira();
        var b = fundo(B, "100").cota(D, "50").credito(SEC, "50").carteira();
        var d = fundo(D, "1000").credito("55555555000155", "1000").carteira();

        var r = abrir(raiz, a, b, d);

        assertThat(r.naoDetalhadas()).isEmpty();
        assertThat(r.fundosAbertos())
                .extracting(ResultadoLookThrough.FundoAberto::cnpj)
                .containsExactly(A, D, B, D);
        assertThat(r.indiretas())
                .filteredOn(i -> i.fundo().equals(D))
                .extracting(i -> i.valor().stripTrailingZeros().toPlainString())
                .containsExactly("50", "25");
        assertThat(r.chaves()).doesNotHaveDuplicates();
        assertThat(r.total()).isEqualByComparingTo("100");
    }

    @Test
    void limiteDeNiveisDeixaOResto() {
        var raiz = fundo(RAIZ, "100").cota(A, "100").carteira();
        var a = fundo(A, "100").cota(B, "100").carteira();
        var b = fundo(B, "100").credito(SEC, "100").carteira();
        var umNivel = new LookThrough(new LookThrough.Parametros(1, 0, bd("0.02")));

        var r = umNivel.abrir(raiz, Carteiras.emMemoria(List.of(a, b)));

        assertThat(r.fundosAbertos())
                .extracting(ResultadoLookThrough.FundoAberto::cnpj)
                .containsExactly(A);
        assertThat(r.naoDetalhadas()).singleElement().satisfies(n -> {
            assertThat(n.motivo()).isEqualTo(Motivo.LIMITE_DE_NIVEIS);
            assertThat(n.detalhe()).isEqualTo("nível 2 de 1");
            assertThat(n.valor()).isEqualByComparingTo("100");
        });

        var doisNiveis = new LookThrough(new LookThrough.Parametros(2, 0, bd("0.02")));
        assertThat(doisNiveis.abrir(raiz, Carteiras.emMemoria(List.of(a, b))).naoDetalhadas())
                .isEmpty();
    }

    @Test
    void naoClassificadoEDerivativoNoInvestido() {
        var raiz = fundo(RAIZ, "100").cota(A, "100").carteira();
        var a = fundo(A, "200")
                .credito(SEC, "150")
                .naoClassificado("40", A)
                .naoClassificado("10", null)
                .derivativo("999")
                .carteira();

        var r = abrir(raiz, a);

        assertThat(r.naoDetalhadas())
                .filteredOn(n -> n.motivo() == Motivo.ITEM_NAO_CLASSIFICADO)
                .extracting(NaoDetalhada::detalhe)
                .containsExactly("SWAP; o emissor declarado é o próprio fundo", "SWAP");
        assertThat(r.naoDetalhadas())
                .filteredOn(n -> n.motivo() == Motivo.ITEM_NAO_CLASSIFICADO)
                .allSatisfy(n -> assertThat(n.item()).isNotNull());
        assertThat(r.totalIndiretoNaoDetalhado()).isEqualByComparingTo("25");
        assertThat(r.foraDoPatrimonio()).singleElement().satisfies(f -> {
            assertThat(f.valorProporcional()).isEqualByComparingTo("499.5");
            assertThat(f.fundo()).isEqualTo(A);
        });
        assertThat(r.total()).isEqualByComparingTo("100");
    }

    @Test
    void naRaizDerivativoFicaForaENaoClassificadoEDireta() {
        var raiz = fundo(RAIZ, "100")
                .credito(SEC, "90")
                .naoClassificado("10", null)
                .derivativo("7")
                .carteira();

        var r = abrir(raiz);

        assertThat(r.diretas()).hasSize(2);
        assertThat(r.foraDoPatrimonio()).singleElement().satisfies(f -> {
            assertThat(f.valorProporcional()).isEqualByComparingTo("7");
            assertThat(f.caminho()).isEmpty();
        });
        assertThat(r.diferencaSaldoPlRaiz()).isEqualByComparingTo("0");
    }

    @Test
    void porCotaDaRaizEPorEmissor() {
        var raiz = fundo(RAIZ, "1000")
                .credito(SEC, "400")
                .cota(A, "300")
                .cota(A, "200")
                .cota(B, "100")
                .carteira();
        var a = fundo(A, "1000")
                .credito(SEC, "600")
                .credito("55555555000155", "300")
                .pagar("50")
                .receber("150")
                .carteira();

        var r = abrir(raiz, a);

        var porCota = r.porCotaDaRaiz();
        assertThat(porCota).hasSize(3);
        var primeira = porCota.get(new Passo(RAIZ, "LISTA_ATIV/COTAS[1]", A));
        assertThat(primeira.detalhado()).isEqualByComparingTo("300");
        assertThat(primeira.naoDetalhado()).isEmpty();
        assertThat(primeira.total()).isEqualByComparingTo("300");
        assertThat(primeira.passo().investido()).isEqualTo(A);
        var terceira = porCota.get(new Passo(RAIZ, "LISTA_ATIV/COTAS[3]", B));
        assertThat(terceira.detalhado()).isEqualByComparingTo("0");
        assertThat(terceira.naoDetalhado()).containsOnlyKeys(Motivo.CARTEIRA_NAO_DIVULGADA);
        assertThat(terceira.total()).isEqualByComparingTo("100");

        assertThat(r.porEmissor())
                .extracting(ResultadoLookThrough.PorEmissor::cnpj)
                .containsExactly(SEC, "55555555000155");
        var sec = r.porEmissor().getFirst();
        assertThat(sec.direta()).isEqualByComparingTo("400");
        assertThat(sec.indireta()).isEqualByComparingTo("300");
        assertThat(sec.total()).isEqualByComparingTo("700");
        assertThat(sec.nome()).isEqualTo("SEC " + SEC);
        var outro = r.porEmissor().get(1);
        assertThat(outro.direta()).isEqualByComparingTo("0");
        assertThat(outro.indireta()).isEqualByComparingTo("150");
    }

    @Test
    void porEmissorOrdenaPeloTotalEEmpataPeloCnpj() {
        var raiz = fundo(RAIZ, "300")
                .credito("99999999000199", "100")
                .credito("11111111000111", "100")
                .credito("55555555000155", "100")
                .credito(null, "0")
                .carteira();

        assertThat(abrir(raiz).porEmissor())
                .extracting(ResultadoLookThrough.PorEmissor::cnpj)
                .containsExactly("11111111000111", "55555555000155", "99999999000199");
    }

    @Test
    void nomeDoEmissorNaoDependeDaOrdem() {
        var raiz = fundo(RAIZ, "200")
                .item(
                        "TIT_AGRO_CRED_PRIV",
                        Item.Classe.CREDITO_PRIVADO,
                        "100",
                        null,
                        new Item.Emissor(SEC, "ZETA", false))
                .item(
                        "TIT_AGRO_CRED_PRIV",
                        Item.Classe.CREDITO_PRIVADO,
                        "100",
                        null,
                        new Item.Emissor(SEC, "ALFA", false))
                .carteira();

        assertThat(abrir(raiz).porEmissor().getFirst().nome()).isEqualTo("ALFA");
        var invertida = fundo(RAIZ, "200")
                .item(
                        "TIT_AGRO_CRED_PRIV",
                        Item.Classe.CREDITO_PRIVADO,
                        "100",
                        null,
                        new Item.Emissor(SEC, "ALFA", false))
                .item(
                        "TIT_AGRO_CRED_PRIV",
                        Item.Classe.CREDITO_PRIVADO,
                        "100",
                        null,
                        new Item.Emissor(SEC, "ZETA", false))
                .carteira();
        assertThat(abrir(invertida).porEmissor().getFirst().nome()).isEqualTo("ALFA");
    }

    @Test
    void chavesTemUmaEntradaPorParcelaContada() {
        var raiz = fundo(RAIZ, "100")
                .credito(SEC, "50")
                .cota(A, "30")
                .cota(B, "20")
                .carteira();
        var a = fundo(A, "60").credito(SEC, "60").carteira();

        var r = abrir(raiz, a);

        assertThat(r.chaves())
                .hasSize(r.diretas().size()
                        + r.indiretas().size()
                        + r.naoDetalhadas().size())
                .hasSize(3)
                .anyMatch(k -> k.startsWith("direta|"))
                .doesNotHaveDuplicates();
        assertThat(Item.Emissor.pessoaFisicaOmitida()).isEqualTo(new Item.Emissor(null, null, true));
    }

    @Test
    void emissorPessoaFisicaOuSemCnpjNaoEntraNoPorEmissor() {
        var raiz = fundo(RAIZ, "200")
                .item(
                        "TIT_AGRO_CRED_PRIV",
                        Item.Classe.CREDITO_PRIVADO,
                        "100",
                        null,
                        Item.Emissor.pessoaFisicaOmitida())
                .credito(SEC, "100")
                .carteira();

        assertThat(abrir(raiz).porEmissor())
                .extracting(ResultadoLookThrough.PorEmissor::cnpj)
                .containsExactly(SEC);
    }

    @Test
    void passivoComEmissorNaoEExposicaoAoEmissor() {
        var banco = new Item.Emissor("62232889000190", "BANCO", false);
        var raiz = fundo(RAIZ, "100")
                .credito(SEC, "150")
                .item("DEMAIS_N_CODIF", Item.Classe.VALOR_A_PAGAR, "50", null, banco)
                .item("SWAP", Item.Classe.NAO_CLASSIFICADO, "7", null, banco)
                .item("DEMAIS_N_CODIF", Item.Classe.DERIVATIVO, "9", null, banco)
                .carteira();

        assertThat(abrir(raiz).porEmissor())
                .extracting(ResultadoLookThrough.PorEmissor::cnpj)
                .containsExactly(SEC);
    }

    @Test
    void avisosDaLeituraAcompanhamOFundoAberto() {
        var raiz = fundo(RAIZ, "100").cota(A, "100").carteira();
        var a = fundo(A, "100").credito(SEC, "100").aviso("CNPJ completado").carteira();

        assertThat(abrir(raiz, a).fundosAbertos().getFirst().avisos()).containsExactly("CNPJ completado");
    }

    @Test
    void parametrosInvalidosSaoRecusados() {
        assertThatIllegalArgumentException().isThrownBy(() -> new LookThrough.Parametros(0, 0, BigDecimal.ZERO));
        assertThatIllegalArgumentException().isThrownBy(() -> new LookThrough.Parametros(1, -1, BigDecimal.ZERO));
        assertThatIllegalArgumentException().isThrownBy(() -> new LookThrough.Parametros(1, 0, bd("-0.01")));
        assertThatNoException().isThrownBy(() -> new LookThrough.Parametros(1, 0, BigDecimal.ZERO));
    }

    @Test
    void faltaSoComMotivoDeDisponibilidade() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Carteiras.Falta(Motivo.CICLO, "x"));
        for (var m : Motivo.values())
            assertThat(m.disponibilidade)
                    .isEqualTo(
                            m == Motivo.CARTEIRA_NAO_DIVULGADA || m == Motivo.NAO_COLETADO || m == Motivo.CDA_ILEGIVEL);
        assertThat(new Carteiras.Falta(Motivo.NAO_COLETADO, "x").detalhe()).isEqualTo("x");
    }

    @Test
    void itemSoTemFundoInvestidoQuandoECota() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Item(
                        1, "x", Item.Classe.COTA_DE_FUNDO, "COTAS", BigDecimal.ONE, null, null, null, null, null));
        assertThatIllegalArgumentException()
                .isThrownBy(() ->
                        new Item(1, "x", Item.Classe.CREDITO_PRIVADO, "T", BigDecimal.ONE, null, A, null, null, null));
        assertThatIllegalArgumentException().isThrownBy(() -> new Item.Emissor(SEC, null, true));
        assertThatIllegalArgumentException().isThrownBy(() -> new Item.Emissor(null, "Fulano", true));
    }

    @Test
    void valorPatrimonialPorNatureza() {
        var montagem = fundo(A, "0")
                .credito(SEC, "10")
                .pagar("3")
                .derivativo("5")
                .naoClassificado("-2", null)
                .carteira();
        assertThat(montagem.itens())
                .extracting(i -> i.valorPatrimonial().toPlainString())
                .containsExactly("10", "-3", "0", "-2");
        assertThat(montagem.saldo()).isEqualByComparingTo("5");
    }
}
