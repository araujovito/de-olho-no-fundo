package br.dev.deolho.fundo.companhia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExtratorTrimestreTest {
    private static final LocalDate T1 = LocalDate.of(2025, 3, 31);
    private static final LocalDate T2 = LocalDate.of(2025, 6, 30);
    private static final LocalDate T3 = LocalDate.of(2025, 9, 30);

    private static BigDecimal reais(Map<Indicador, Numero> numeros, Indicador i) {
        return ((Numero.Informado) numeros.get(i)).valorEmReais();
    }

    private static Numero.Informado informado(Map<Indicador, Numero> numeros, Indicador i) {
        return (Numero.Informado) numeros.get(i);
    }

    static LinhaDfp linha(int n, Demonstracao d, String codigo, String descricao, String valor, LocalDate inicio) {
        return new LinhaDfp(
                Formulario.ITR.arquivo(d, Base.CONSOLIDADO, 2025),
                n,
                d,
                Base.CONSOLIDADO,
                "1",
                T3,
                1,
                codigo,
                descricao,
                new BigDecimal(valor),
                Escala.MIL,
                true,
                inicio);
    }

    /** Um ITR mínimo do plano de empresas no 3º trimestre, com os dois períodos da DRE. */
    static List<LinhaDfp> empresa(LocalDate... inicios) {
        var linhas = new ArrayList<>(List.of(
                linha(2, Demonstracao.BPA, "1", "Ativo Total", "1000", null),
                linha(3, Demonstracao.BPA, "1.01.01", "Caixa e Equivalentes de Caixa", "50", null),
                linha(4, Demonstracao.BPP, "2.01.04", "Empréstimos e Financiamentos", "30", null),
                linha(5, Demonstracao.BPP, "2.02.01", "Empréstimos e Financiamentos", "200", null),
                linha(6, Demonstracao.BPP, "2.03", "Patrimônio Líquido Consolidado", "500", null)));
        int n = 10;
        for (var inicio : inicios) {
            var meses = inicio.until(T3.plusDays(1)).toTotalMonths();
            linhas.add(linha(
                    n++, Demonstracao.DRE, "3.01", "Receita de Venda de Bens e/ou Serviços", "" + 100 * meses, inicio));
            linhas.add(
                    linha(n++, Demonstracao.DRE, "3.11", "Lucro/Prejuízo Consolidado do Período", "" + -meses, inicio));
        }
        return linhas;
    }

    @Test
    void petrobrasTerceiroTrimestreComTrimestreEAcumulado() {
        var t = Recorte.trimestre(Recorte.PETROBRAS, T3);
        var c = t.camada();
        assertThat(c.base()).isEqualTo(Base.CONSOLIDADO);
        assertThat(c.motivoBase()).isNull();
        assertThat(c.plano()).isEqualTo(Plano.EMPRESAS);
        assertThat(c.versao()).isEqualTo(1);
        assertThat(t.periodos()).isEqualTo(new PeriodosItr(T3, LocalDate.of(2025, 7, 1), LocalDate.of(2025, 1, 1)));
        assertThat(reais(c.numeros(), Indicador.ATIVO_TOTAL)).isEqualByComparingTo("1212038000000");
        assertThat(reais(c.numeros(), Indicador.CAIXA_E_EQUIVALENTES)).isEqualByComparingTo("47675000000");
        assertThat(reais(c.numeros(), Indicador.EMPRESTIMOS_CIRCULANTE)).isEqualByComparingTo("64216000000");
        assertThat(reais(c.numeros(), Indicador.EMPRESTIMOS_NAO_CIRCULANTE)).isEqualByComparingTo("311867000000");
        assertThat(reais(c.numeros(), Indicador.PATRIMONIO_LIQUIDO)).isEqualByComparingTo("424961000000");
        // três meses (01/07 a 30/09) e acumulado do exercício (01/01 a 30/09)
        assertThat(reais(c.numeros(), Indicador.RECEITA)).isEqualByComparingTo("127906000000");
        assertThat(reais(c.numeros(), Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("32847000000");
        assertThat(reais(t.acumulado(), Indicador.RECEITA)).isEqualByComparingTo("370178000000");
        assertThat(reais(t.acumulado(), Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("94952000000");
        assertThat(t.acumulado().keySet()).containsExactly(Indicador.RECEITA, Indicador.LUCRO_LIQUIDO);
        var ativo = informado(c.numeros(), Indicador.ATIVO_TOTAL).origem();
        assertThat(ativo.arquivo()).isEqualTo("itr_cia_aberta_BPA_con_2025.csv");
        assertThat(ativo.linha()).isEqualTo(35);
        var receita = informado(c.numeros(), Indicador.RECEITA).origem();
        assertThat(receita.arquivo()).isEqualTo("itr_cia_aberta_DRE_con_2025.csv");
        assertThat(receita.linha()).isEqualTo(92);
        assertThat(informado(t.acumulado(), Indicador.RECEITA).origem().linha()).isEqualTo(91);
        assertThat(informado(t.acumulado(), Indicador.LUCRO_LIQUIDO).origem().linha())
                .isEqualTo(135);
    }

    @Test
    void primeiroTrimestreTemUmPeriodoSoQueServeAosDois() {
        var t = Recorte.trimestre(Recorte.PETROBRAS, T1);
        assertThat(t.periodos()).isEqualTo(new PeriodosItr(T1, LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 1)));
        assertThat(reais(t.camada().numeros(), Indicador.RECEITA)).isEqualByComparingTo("123144000000");
        assertThat(reais(t.acumulado(), Indicador.RECEITA)).isEqualByComparingTo("123144000000");
        assertThat(informado(t.acumulado(), Indicador.LUCRO_LIQUIDO).origem())
                .isEqualTo(
                        informado(t.camada().numeros(), Indicador.LUCRO_LIQUIDO).origem());
    }

    @Test
    void segundoTrimestreNaVersaoDoisDasDemonstracoes() {
        var t = Recorte.trimestre(Recorte.PETROBRAS, T2);
        assertThat(t.camada().versao()).isEqualTo(2);
        assertThat(reais(t.camada().numeros(), Indicador.RECEITA)).isEqualByComparingTo("119128000000");
        assertThat(reais(t.acumulado(), Indicador.RECEITA)).isEqualByComparingTo("242272000000");
        assertThat(reais(t.camada().numeros(), Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("26774000000");
        assertThat(reais(t.acumulado(), Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("62105000000");
    }

    @Test
    void bancoTemNaoSeAplicaNosDoisPeriodos() {
        var t = Recorte.trimestre(Recorte.BRADESCO, T3);
        assertThat(t.camada().plano()).isEqualTo(Plano.INSTITUICAO_FINANCEIRA);
        assertThat(t.camada().numeros().get(Indicador.RECEITA)).isInstanceOf(Numero.NaoSeAplica.class);
        assertThat(t.acumulado().get(Indicador.RECEITA)).isInstanceOf(Numero.NaoSeAplica.class);
        assertThat(reais(t.camada().numeros(), Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("5568016000");
        assertThat(reais(t.acumulado(), Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("17382943000");
    }

    @Test
    void semConsolidadoABaseEIndividualComOMotivoDoItr() {
        var t = Recorte.trimestre(Recorte.TIM, T3);
        assertThat(t.camada().base()).isEqualTo(Base.INDIVIDUAL);
        assertThat(t.camada().motivoBase()).isEqualTo("O ITR não tem demonstração consolidada.");
        assertThat(reais(t.camada().numeros(), Indicador.ATIVO_TOTAL)).isEqualByComparingTo("57371375000");
        assertThat(informado(t.camada().numeros(), Indicador.ATIVO_TOTAL)
                        .origem()
                        .arquivo())
                .isEqualTo("itr_cia_aberta_BPA_ind_2025.csv");
        assertThat(reais(t.camada().numeros(), Indicador.RECEITA)).isEqualByComparingTo("6710987000");
        assertThat(reais(t.acumulado(), Indicador.RECEITA)).isEqualByComparingTo("19704561000");
    }

    @Test
    void semOsTresMesesADreDoTrimestreFicaNaoLocalizadaEOAcumuladoVale() {
        var t = ExtratorTrimestre.extrair("1", T3, 1, empresa(LocalDate.of(2025, 1, 1)), List.of());
        assertThat(t.periodos()).isEqualTo(new PeriodosItr(T3, null, LocalDate.of(2025, 1, 1)));
        assertThat(t.camada().plano()).isEqualTo(Plano.EMPRESAS);
        for (var i : Indicador.daDre())
            assertThat(t.camada().numeros().get(i))
                    .isEqualTo(new Numero.NaoLocalizado(
                            "O ITR não tem a Demonstração do Resultado dos três meses terminados em 2025-09-30."));
        assertThat(reais(t.acumulado(), Indicador.RECEITA)).isEqualByComparingTo("900000");
        assertThat(reais(t.acumulado(), Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("-9000");
        // o balanço não depende do período
        assertThat(reais(t.camada().numeros(), Indicador.ATIVO_TOTAL)).isEqualByComparingTo("1000000");
    }

    @Test
    void semOsTresMesesOBancoContinuaNaoSeAplica() {
        var linhas = new ArrayList<>(empresa(LocalDate.of(2025, 1, 1)));
        linhas.replaceAll(l -> l.codigoConta().equals("3.01")
                ? linha(
                        l.linha(),
                        Demonstracao.DRE,
                        "3.01",
                        "Receitas de Intermediação Financeira",
                        "900",
                        l.inicioPeriodo())
                : l);
        var t = ExtratorTrimestre.extrair("1", T3, 1, linhas, List.of());
        assertThat(t.camada().plano()).isEqualTo(Plano.INSTITUICAO_FINANCEIRA);
        assertThat(t.camada().numeros().get(Indicador.RECEITA)).isInstanceOf(Numero.NaoSeAplica.class);
        assertThat(t.camada().numeros().get(Indicador.LUCRO_LIQUIDO))
                .isEqualTo(new Numero.NaoLocalizado(
                        "O ITR não tem a Demonstração do Resultado dos três meses terminados em 2025-09-30."));
    }

    @Test
    void semDreOPlanoNaoEIdentificado() {
        var t = ExtratorTrimestre.extrair("1", T3, 1, empresa(), List.of());
        assertThat(t.periodos()).isEqualTo(new PeriodosItr(T3, null, null));
        assertThat(t.camada().plano()).isEqualTo(Plano.NAO_IDENTIFICADO);
        assertThat(t.camada().numeros().values()).allSatisfy(n -> assertThat(n)
                .isEqualTo(new Numero.NaoLocalizado("Plano de contas não identificado pela conta 3.01 da DRE.")));
        assertThat(t.acumulado().values()).allSatisfy(n -> assertThat(n)
                .isEqualTo(new Numero.NaoLocalizado("Plano de contas não identificado pela conta 3.01 da DRE.")));
    }

    @Test
    void tresPeriodosNaDreOAcumuladoEOQueComecaMaisCedo() {
        var t = ExtratorTrimestre.extrair(
                "1",
                T3,
                1,
                empresa(LocalDate.of(2025, 4, 1), LocalDate.of(2025, 7, 1), LocalDate.of(2025, 1, 1)),
                List.of());
        assertThat(t.periodos()).isEqualTo(new PeriodosItr(T3, LocalDate.of(2025, 7, 1), LocalDate.of(2025, 1, 1)));
        assertThat(reais(t.camada().numeros(), Indicador.RECEITA)).isEqualByComparingTo("300000");
        assertThat(reais(t.acumulado(), Indicador.RECEITA)).isEqualByComparingTo("900000");
        assertThat(reais(t.acumulado(), Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("-9000");
    }

    @Test
    void conteudoMudaComOAcumuladoEComOPeriodoENaoComALinha() {
        var dois = empresa(LocalDate.of(2025, 7, 1), LocalDate.of(2025, 1, 1));
        var base = ExtratorTrimestre.extrair("1", T3, 1, dois, List.of());
        assertThat(base.conteudo())
                .contains("PERIODOS|2025-07-01|2025-01-01")
                .contains("ACUMULADO|RECEITA|INFORMADO|3.01|Receita de Venda de Bens e/ou Serviços|900|MIL")
                .contains("ACUMULADO|LUCRO_LIQUIDO|INFORMADO|3.11|")
                .startsWith(base.camada().conteudo());

        var deslocadas = dois.stream()
                .map(l -> linha(
                        l.linha() + 100,
                        l.demonstracao(),
                        l.codigoConta(),
                        l.descricaoConta(),
                        l.valor().toPlainString(),
                        l.inicioPeriodo()))
                .toList();
        assertThat(ExtratorTrimestre.extrair("1", T3, 1, deslocadas, List.of()).conteudo())
                .isEqualTo(base.conteudo());

        var outroAcumulado = new ArrayList<>(dois);
        outroAcumulado.replaceAll(
                l -> l.codigoConta().equals("3.01") && l.inicioPeriodo().equals(LocalDate.of(2025, 1, 1))
                        ? linha(l.linha(), Demonstracao.DRE, "3.01", l.descricaoConta(), "901", l.inicioPeriodo())
                        : l);
        assertThat(ExtratorTrimestre.extrair("1", T3, 1, outroAcumulado, List.of())
                        .conteudo())
                .isNotEqualTo(base.conteudo());

        // o mesmo valor de três meses começando em outra data muda o conteúdo pelo período
        var outroInicio = ExtratorTrimestre.extrair("1", T3, 1, empresa(LocalDate.of(2025, 7, 1)), List.of());
        assertThat(outroInicio.conteudo()).contains("PERIODOS|2025-07-01|2025-07-01");
    }

    @Test
    void camadaTrimestralConfereOAcumuladoEAData() {
        var t = ExtratorTrimestre.extrair("1", T3, 1, empresa(LocalDate.of(2025, 7, 1)), List.of());
        var semLucro = new EnumMap<>(t.acumulado());
        semLucro.remove(Indicador.LUCRO_LIQUIDO);
        assertThatThrownBy(() -> new CamadaTrimestral(t.camada(), t.periodos(), semLucro))
                .hasMessage("Acumulado sem os números da DRE");
        var comAtivo = new EnumMap<>(t.acumulado());
        comAtivo.put(Indicador.ATIVO_TOTAL, new Numero.NaoLocalizado("x"));
        assertThatThrownBy(() -> new CamadaTrimestral(t.camada(), t.periodos(), comAtivo))
                .hasMessage("Acumulado sem os números da DRE");
        assertThatThrownBy(() -> new CamadaTrimestral(t.camada(), new PeriodosItr(T2, null, null), t.acumulado()))
                .hasMessage("Períodos de outra data de referência");
        assertThatThrownBy(() -> new PeriodosItr(null, null, null)).isInstanceOf(NullPointerException.class);
        var copia = new EnumMap<>(t.acumulado());
        var camada = new CamadaTrimestral(t.camada(), t.periodos(), copia);
        copia.clear();
        assertThat(camada.acumulado()).hasSize(2);
        assertThatThrownBy(() -> camada.acumulado().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void inicioDoTrimestrePelaDataDeReferencia() {
        assertThat(PeriodosItr.inicioDoTrimestre(T1)).isEqualTo(LocalDate.of(2025, 1, 1));
        assertThat(PeriodosItr.inicioDoTrimestre(T2)).isEqualTo(LocalDate.of(2025, 4, 1));
        assertThat(PeriodosItr.inicioDoTrimestre(T3)).isEqualTo(LocalDate.of(2025, 7, 1));
        assertThat(PeriodosItr.inicioDoTrimestre(LocalDate.of(2025, 12, 31))).isEqualTo(LocalDate.of(2025, 10, 1));
        // exercício que não termina em dezembro: ITR de 31/08 cobre 01/06 a 31/08
        assertThat(PeriodosItr.inicioDoTrimestre(LocalDate.of(2025, 8, 31))).isEqualTo(LocalDate.of(2025, 6, 1));
    }

    @Test
    void periodosIgnoramLinhasSemInicio() {
        // linhas da DRE sem início (como as da DFP) não contam como período
        var dfp = linha(10, Demonstracao.DRE, "3.01", "Receita de Venda de Bens e/ou Serviços", "1", null);
        var p = PeriodosItr.identificar(T3, List.of(dfp));
        assertThat(p).isEqualTo(new PeriodosItr(T3, null, null));
        assertThat(p.doTrimestre(dfp)).isFalse();
        assertThat(p.doAcumulado(dfp)).isFalse();
        var balanco = linha(2, Demonstracao.BPA, "1", "Ativo Total", "1", null);
        assertThat(p.doTrimestre(balanco)).isTrue();
        assertThat(p.doAcumulado(balanco)).isFalse();
        // o início do trimestre numa linha do balanço não a torna da DRE
        var comInicio = linha(3, Demonstracao.BPA, "1", "Ativo Total", "1", LocalDate.of(2025, 1, 1));
        var q = new PeriodosItr(T3, LocalDate.of(2025, 7, 1), LocalDate.of(2025, 1, 1));
        assertThat(q.doAcumulado(comInicio)).isFalse();
        assertThat(q.doTrimestre(comInicio)).isTrue();
    }
}
