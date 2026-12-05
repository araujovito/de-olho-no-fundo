package br.dev.deolho.fundo.carteira.devedor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import br.dev.deolho.fundo.carteira.conciliacao.MotorConciliacao;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao;
import br.dev.deolho.fundo.carteira.conciliacao.Tolerancias;
import br.dev.deolho.fundo.carteira.devedor.ConciliacaoPlana.Situacao;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ConciliacaoPlanaTest {
    static final YearMonth SET = YearMonth.of(2026, 9);
    static final Aplicacao APLICACAO = new Aplicacao(195, BigDecimal.ONE, 0, false);
    static final Parte ALFA = new Parte("33333333000191", "SECURITIZADORA ALFA S.A.");

    /** PL de R$ 100 mi: CRA pós (Alfa), CRA pré, cota, título público, CRA com descrição livre e saldo a pagar. */
    static CarteiraCda cda() {
        return new CarteiraCda(
                "42479593000160",
                SET,
                LocalDate.of(2026, 10, 9),
                new BigDecimal("100000000"),
                List.of(
                        new CreditoPrivado(
                                1,
                                "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]",
                                36,
                                ALFA,
                                LocalDate.of(2027, 12, 29),
                                new Remuneracao.PosFixada("DI1", new BigDecimal("100"), new BigDecimal("4.75")),
                                true,
                                new BigDecimal("45000000"),
                                APLICACAO),
                        new CreditoPrivado(
                                2,
                                "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]",
                                36,
                                new Parte("44444444000191", null),
                                LocalDate.of(2028, 1, 1),
                                new Remuneracao.PreFixada(new BigDecimal("12.50")),
                                true,
                                new BigDecimal("7000000"),
                                APLICACAO),
                        new CotaDeFundo(
                                3, "LISTA_ATIV/COTAS[1]", "22222222000191", new BigDecimal("25500000"), APLICACAO),
                        new TituloPublico(
                                4,
                                "LISTA_ATIV/TIT_PUB[1]",
                                "760199",
                                LocalDate.of(2027, 5, 15),
                                new BigDecimal("12000000"),
                                APLICACAO),
                        new OutroAtivo(
                                5,
                                "LISTA_ATIV/DEMAIS_N_CODIF[1]",
                                999,
                                "CRA PRÉ ALFA",
                                Optional.of(ALFA),
                                Natureza.ATIVO,
                                new BigDecimal("10000000"),
                                new Aplicacao(48, BigDecimal.ONE, 0, false)),
                        new OutroAtivo(
                                6,
                                "LISTA_ATIV/DEMAIS_N_CODIF[2]",
                                999,
                                "VALORES A PAGAR",
                                Optional.empty(),
                                Natureza.PASSIVO,
                                new BigDecimal("500000"),
                                new Aplicacao(96, null, 0, null))));
    }

    static Linha linha(
            int ordem, String devedor, String tipo, String indexador, String taxa, String valor, String pct) {
        return new Linha(
                ordem,
                Optional.ofNullable(devedor),
                devedor == null ? "Caixa" : "Setor " + ordem,
                "UF" + ordem,
                "Garantia " + ordem,
                Optional.ofNullable(tipo),
                tipo == null ? "" : tipo,
                indexador,
                taxa == null ? null : new BigDecimal(taxa),
                new BigDecimal(valor),
                new BigDecimal(pct),
                new Retangulo(ordem, 10f * ordem, 20f, 30f * ordem, 40f));
    }

    /** Alfa (etapa 1), Gama (cota), Ômega (sem par, nenhuma posição perto) e caixa. */
    static RelatorioGerencial relatorio() {
        return new RelatorioGerencial(
                "sintetico",
                List.of(
                        linha(1, "Alfa Agro", "CRA", "CDI+", "4.75", "45.0", "45.0"),
                        linha(2, "Fiagro Gama", "FIAGRO", "CDI+", "3.00", "25.0", "25.0"),
                        linha(3, "Ômega", "CRA", "CDI+", "9.00", "3.0", "3.0"),
                        linha(4, null, null, "%CDI", "100", "27.0", "27.0")),
                new BigDecimal("100.0"),
                new Retangulo(1, 0, 0, 1, 1),
                List.of());
    }

    static ConciliacaoPlana plana(List<YearMonth> historico) {
        var cda = cda();
        var relatorio = relatorio();
        var resultado = new MotorConciliacao().conciliar(cda, relatorio);
        return ConciliacaoPlana.de("42479593000160", 501, 502, cda, relatorio, resultado, historico);
    }

    @Test
    void copiaCadaLinhaComPaginaRetanguloESituacao() {
        var p = plana(List.of());
        assertThat(p.competencia()).isEqualTo(SET);
        assertThat(p.documentoCda()).isEqualTo(501);
        assertThat(p.documentoRelatorio()).isEqualTo(502);
        assertThat(p.totalRelatorioMilhoes()).isEqualByComparingTo("100.0");
        assertThat(p.patrimonioLiquidoCda()).isEqualByComparingTo("100000000");
        assertThat(p.linhas())
                .extracting(ConciliacaoPlana.LinhaPlana::situacao)
                .containsExactly(Situacao.PAR, Situacao.PAR, Situacao.SOBRA, Situacao.CAIXA);
        var alfa = p.linhas().getFirst();
        assertThat(alfa.devedor()).isEqualTo("Alfa Agro");
        assertThat(alfa.setor()).isEqualTo("Setor 1");
        assertThat(alfa.regiao()).isEqualTo("UF1");
        assertThat(alfa.garantia()).isEqualTo("Garantia 1");
        assertThat(alfa.tipo()).isEqualTo("CRA");
        assertThat(alfa.tipoInformado()).isEqualTo("CRA");
        assertThat(alfa.indexador()).isEqualTo("CDI+");
        assertThat(alfa.taxa()).isEqualByComparingTo("4.75");
        assertThat(alfa.percentualPl()).isEqualByComparingTo("45.0");
        assertThat(alfa.par()).isEqualTo(1);
        assertThat(alfa.motivoSobra()).isNull();
        var omega = p.linhas().get(2);
        assertThat(omega.pagina()).isEqualTo(3);
        assertThat(omega.x0()).isEqualTo(30f);
        assertThat(omega.y0()).isEqualTo(20f);
        assertThat(omega.x1()).isEqualTo(90f);
        assertThat(omega.y1()).isEqualTo(40f);
        assertThat(omega.par()).isNull();
        assertThat(omega.motivoSobra()).isEqualTo("SEM_POSICAO_NAS_TOLERANCIAS");
        assertThat(omega.detalheSobra()).contains("nenhuma posição");
        var caixa = p.linhas().getLast();
        assertThat(caixa.devedor()).isNull();
        assertThat(caixa.tipo()).isNull();
        assertThat(caixa.par()).isNull();
        assertThat(caixa.motivoSobra()).isNull();
    }

    @Test
    void copiaCadaPosicaoComBlocoRemuneracaoEPercentualDoPl() {
        var p = plana(List.of());
        assertThat(p.posicoes())
                .extracting(ConciliacaoPlana.PosicaoPlana::bloco)
                .containsExactly(
                        "TIT_AGRO_CRED_PRIV",
                        "TIT_AGRO_CRED_PRIV",
                        "COTAS",
                        "TIT_PUB",
                        "DEMAIS_N_CODIF",
                        "DEMAIS_N_CODIF");
        var cra = p.posicao(1).orElseThrow();
        assertThat(cra.emissorCnpj()).isEqualTo("33333333000191");
        assertThat(cra.emissorNome()).isEqualTo("SECURITIZADORA ALFA S.A.");
        assertThat(cra.vencimento()).isEqualTo(LocalDate.of(2027, 12, 29));
        assertThat(cra.remuneracao()).isEqualTo("DI1 100% + 4,75%");
        assertThat(cra.percentualPl()).isEqualByComparingTo("45.0000");
        assertThat(cra.percentualPl().scale()).isEqualTo(4);
        assertThat(cra.situacao()).isEqualTo(Situacao.PAR);
        assertThat(cra.par()).isEqualTo(1);
        assertThat(p.posicao(2).orElseThrow().remuneracao()).isEqualTo("pré 12,5%");
        assertThat(p.posicao(2).orElseThrow().emissorNome()).isNull();
        var cota = p.posicao(3).orElseThrow();
        assertThat(cota.cnpjFundoInvestido()).isEqualTo("22222222000191");
        assertThat(cota.emissorCnpj()).isNull();
        assertThat(cota.par()).isEqualTo(2);
        var tp = p.posicao(4).orElseThrow();
        assertThat(tp.descricao()).isEqualTo("título público 760199");
        assertThat(tp.vencimento()).isEqualTo(LocalDate.of(2027, 5, 15));
        assertThat(tp.situacao()).isEqualTo(Situacao.SOBRA);
        assertThat(tp.motivoSobra()).isEqualTo("CAIXA_E_EQUIVALENTES");
        assertThat(tp.detalheSobra()).isNotBlank();
        var livre = p.posicao(5).orElseThrow();
        assertThat(livre.descricao()).isEqualTo("CRA PRÉ ALFA");
        assertThat(livre.emissorCnpj()).isEqualTo("33333333000191");
        assertThat(livre.emissorNome()).isEqualTo("SECURITIZADORA ALFA S.A.");
        var aPagar = p.posicao(6).orElseThrow();
        assertThat(aPagar.emissorCnpj()).isNull();
        assertThat(aPagar.emissorNome()).isNull();
        assertThat(aPagar.par()).isNull();
        assertThat(p.posicao(7)).isEmpty();
    }

    @Test
    void paresComEtapaEvidenciaELinhasEDivergenciasComOsDoisLados() {
        var p = plana(List.of());
        assertThat(p.pares()).hasSize(2);
        var alfa = p.pares().getFirst();
        assertThat(alfa.ordem()).isEqualTo(1);
        assertThat(alfa.etapa()).isEqualTo(1);
        assertThat(alfa.etapaDescricao()).contains("mesma taxa");
        assertThat(alfa.confianca()).isEqualTo("ALTA");
        assertThat(alfa.candidatos()).isEqualTo(1);
        assertThat(alfa.concordanciaHistorico()).isEqualTo("SEM_HISTORICO");
        assertThat(alfa.regra()).isNotBlank();
        assertThat(alfa.valorRelatorioMilhoes()).isEqualByComparingTo("45.0");
        assertThat(alfa.valorCdaMilhoes()).isEqualByComparingTo("45");
        assertThat(alfa.percentualPlRelatorio()).isEqualByComparingTo("45.0");
        assertThat(alfa.percentualPlCda()).isEqualByComparingTo("45");
        assertThat(alfa.taxaRelatorio()).isEqualTo("CDI+ 4,75%");
        assertThat(alfa.taxaCda()).startsWith("DI1 100%");
        assertThat(alfa.linhas()).containsExactly(1);
        assertThat(alfa.posicao()).isEqualTo(1);
        var gama = p.pares().get(1);
        assertThat(gama.etapa()).isEqualTo(3);
        assertThat(gama.taxaCda()).isNull();
        assertThat(p.linhasDoPar(2))
                .extracting(ConciliacaoPlana.LinhaPlana::devedor)
                .containsExactly("Fiagro Gama");
        assertThat(p.linhasDoPar(9)).isEmpty();

        assertThat(p.divergencias()).isNotEmpty();
        var valor = p.divergencias().stream()
                .filter(d -> d.tipo().equals("VALOR_DIVERGE"))
                .findFirst()
                .orElseThrow();
        assertThat(valor.ordem()).isPositive();
        assertThat(valor.linhas()).containsExactly(2);
        assertThat(valor.posicao()).isEqualTo(3);
        assertThat(valor.redacao()).startsWith("o relatório informa ").contains("; a CDA informa ");
        assertThat(valor.relatorioInforma()).contains("Fiagro Gama");
        assertThat(valor.cdaInforma()).contains("COTAS[1]");
        assertThat(p.divergencias())
                .extracting(ConciliacaoPlana.DivergenciaPlana::ordem)
                .containsExactlyElementsOf(java.util.stream.IntStream.rangeClosed(
                                1, p.divergencias().size())
                        .boxed()
                        .toList());

        assertThat(p.valorConciliavelMilhoes()).isEqualByComparingTo("73.0");
        assertThat(p.valorConciliadoMilhoes()).isEqualByComparingTo("70.0");
        assertThat(p.fracaoConciliada()).isEqualByComparingTo("0.958904");
    }

    @Test
    void divergenciaSemPosicaoFicaSemPosicao() {
        var cda = cda();
        var relatorio = relatorio();
        var semPosicao = new ResultadoConciliacao.Divergencia(
                ResultadoConciliacao.TipoDivergencia.PERCENTUAL_INCOERENTE,
                List.of(relatorio.linhas().get(2)),
                Optional.empty(),
                "x",
                "nenhuma posição ligada a esta linha");
        var r = new MotorConciliacao().conciliar(cda, relatorio);
        var comEla = new ResultadoConciliacao(
                r.competencia(),
                r.tolerancias(),
                r.pares(),
                r.sobrasRelatorio(),
                r.sobrasCda(),
                r.linhasDeCaixa(),
                List.of(semPosicao));
        var p = ConciliacaoPlana.de("42479593000160", 1, 2, cda, relatorio, comEla, List.of());
        assertThat(p.divergencias()).singleElement().satisfies(d -> {
            assertThat(d.posicao()).isNull();
            assertThat(d.linhas()).containsExactly(3);
            assertThat(d.tipo()).isEqualTo("PERCENTUAL_INCOERENTE");
        });
    }

    @Test
    void regraDizAsToleranciasEOHistorico() {
        assertThat(plana(List.of()).regra())
                .contains("R$ 0,14 mi", "cotas 6,5%", "histórico: nenhum")
                .startsWith("conciliação em cinco etapas");
        var comHistorico = plana(List.of(YearMonth.of(2026, 3), YearMonth.of(2026, 6)));
        assertThat(comHistorico.regra()).endsWith("histórico: 2026-03, 2026-06");
        assertThat(comHistorico.historico()).containsExactly(YearMonth.of(2026, 3), YearMonth.of(2026, 6));
        assertThat(comHistorico.tolerancias()).isEqualTo(Tolerancias.CALIBRADAS);
    }

    @Test
    void mesmoConteudoMesmoShaEQualquerMudancaMudaOSha() {
        var a = plana(List.of());
        assertThat(a.conteudoSha256())
                .matches("[0-9a-f]{64}")
                .isEqualTo(plana(List.of()).conteudoSha256());
        assertThat(plana(List.of(YearMonth.of(2026, 6))).conteudoSha256()).isNotEqualTo(a.conteudoSha256());
        var outroDocumento = ConciliacaoPlana.de(
                "42479593000160",
                501,
                999,
                cda(),
                relatorio(),
                new MotorConciliacao().conciliar(cda(), relatorio()),
                List.of());
        assertThat(outroDocumento.conteudoSha256()).isNotEqualTo(a.conteudoSha256());
    }

    @Test
    void resultadoDeOutraCompetenciaOuIncompletoERecusado() {
        var cda = cda();
        var relatorio = relatorio();
        var r = new MotorConciliacao().conciliar(cda, relatorio);
        var outraData = new CarteiraCda(
                cda.cnpjFundo(), SET.plusMonths(3), cda.geradoEm(), cda.patrimonioLiquido(), cda.posicoes());
        assertThatThrownBy(() -> ConciliacaoPlana.de("x", 1, 2, outraData, relatorio, r, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("2026-09")
                .hasMessageContaining("2026-12");

        var semSobras = new ResultadoConciliacao(
                r.competencia(), r.tolerancias(), r.pares(), List.of(), r.sobrasCda(), r.linhasDeCaixa(), List.of());
        assertThatThrownBy(() -> ConciliacaoPlana.de("x", 1, 2, cda, relatorio, semSobras, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("linha 3");

        var semSobrasCda = new ResultadoConciliacao(
                r.competencia(),
                r.tolerancias(),
                r.pares(),
                r.sobrasRelatorio(),
                List.of(),
                r.linhasDeCaixa(),
                List.of());
        assertThatThrownBy(() -> ConciliacaoPlana.de("x", 1, 2, cda, relatorio, semSobrasCda, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("TIT_AGRO_CRED_PRIV[2]");
    }

    @Test
    void remuneracaoComoACdaDeclara() {
        assertThat(ConciliacaoPlana.remuneracao(new Remuneracao.PosFixada("OUT", new BigDecimal("104.50"), null)))
                .isEqualTo("OUT 104,5%");
        assertThat(ConciliacaoPlana.remuneracao(
                        new Remuneracao.PosFixada("DI1", new BigDecimal("100"), BigDecimal.ZERO)))
                .isEqualTo("DI1 100% + 0%");
        assertThat(ConciliacaoPlana.remuneracao(new Remuneracao.PreFixada(new BigDecimal("1E+1"))))
                .isEqualTo("pré 10%");
        assertThat(ConciliacaoPlana.remuneracao(new Remuneracao.NaoInformada())).isNull();
    }

    @Test
    void listasSaoCopiasImutaveis() {
        var p = plana(List.of());
        assertThatThrownBy(() -> p.linhas().add(null)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> p.posicoes().add(null)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> p.pares().add(null)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> p.divergencias().add(null)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> p.historico().add(null)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> p.pares().getFirst().linhas().add(0))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> p.divergencias().getFirst().linhas().add(0))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
