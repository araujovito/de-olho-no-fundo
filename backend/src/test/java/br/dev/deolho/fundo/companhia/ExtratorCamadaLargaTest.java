package br.dev.deolho.fundo.companhia;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;

class ExtratorCamadaLargaTest {
    private static final LocalDate REF = LocalDate.of(2025, 12, 31);

    static LinhaDfp linha(int n, Demonstracao d, Base b, String codigo, String descricao, String valor) {
        return new LinhaDfp(
                d.arquivo(b, 2025), n, d, b, "1", REF, 1, codigo, descricao, new BigDecimal(valor), Escala.MIL, true);
    }

    /** Uma DFP mínima do plano de empresas, com todas as contas da camada larga. */
    static List<LinhaDfp> empresa(Base b) {
        return new ArrayList<>(List.of(
                linha(2, Demonstracao.BPA, b, "1", "Ativo Total", "1000"),
                linha(3, Demonstracao.BPA, b, "1.01", "Ativo Circulante", "400"),
                linha(4, Demonstracao.BPA, b, "1.01.01", "Caixa e Equivalentes de Caixa", "50"),
                linha(5, Demonstracao.BPP, b, "2.01.04", "Empréstimos e Financiamentos", "30"),
                linha(6, Demonstracao.BPP, b, "2.02.01", "Empréstimos e Financiamentos", "200"),
                linha(7, Demonstracao.BPP, b, "2.03", "Patrimônio Líquido Consolidado", "500"),
                linha(8, Demonstracao.DRE, b, "3.01", "Receita de Venda de Bens e/ou Serviços", "900"),
                linha(9, Demonstracao.DRE, b, "3.11", "Lucro/Prejuízo Consolidado do Período", "-12")));
    }

    private static BigDecimal reais(CamadaLarga c, Indicador i) {
        return ((Numero.Informado) c.numeros().get(i)).valorEmReais();
    }

    private static Numero.Informado informado(CamadaLarga c, Indicador i) {
        return (Numero.Informado) c.numeros().get(i);
    }

    @Test
    void petrobrasConsolidadoPlanoDeEmpresas() {
        var c = Recorte.camada(2025, Recorte.PETROBRAS);
        assertThat(c.base()).isEqualTo(Base.CONSOLIDADO);
        assertThat(c.motivoBase()).isNull();
        assertThat(c.plano()).isEqualTo(Plano.EMPRESAS);
        assertThat(c.versao()).isEqualTo(1);
        assertThat(c.dataReferencia()).isEqualTo(REF);
        assertThat(reais(c, Indicador.ATIVO_TOTAL)).isEqualByComparingTo("1223389000000");
        assertThat(reais(c, Indicador.CAIXA_E_EQUIVALENTES)).isEqualByComparingTo("35608000000");
        assertThat(reais(c, Indicador.EMPRESTIMOS_CIRCULANTE)).isEqualByComparingTo("67253000000");
        assertThat(reais(c, Indicador.EMPRESTIMOS_NAO_CIRCULANTE)).isEqualByComparingTo("316772000000");
        assertThat(reais(c, Indicador.PATRIMONIO_LIQUIDO)).isEqualByComparingTo("417587000000");
        assertThat(reais(c, Indicador.RECEITA)).isEqualByComparingTo("497549000000");
        assertThat(reais(c, Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("110605000000");
        var ativo = informado(c, Indicador.ATIVO_TOTAL);
        assertThat(ativo.origem().arquivo()).isEqualTo("dfp_cia_aberta_BPA_con_2025.csv");
        assertThat(ativo.origem().linha()).isEqualTo(20);
        assertThat(ativo.origem().valor()).isEqualTo(new BigDecimal("1223389000.0000000000"));
        assertThat(ativo.linhasRepetidas()).isEmpty();
        assertThat(informado(c, Indicador.PATRIMONIO_LIQUIDO).origem().linha()).isEqualTo(44);
        assertThat(informado(c, Indicador.LUCRO_LIQUIDO).origem().codigoConta()).isEqualTo("3.11");
        assertThat(informado(c, Indicador.LUCRO_LIQUIDO).origem().linha()).isEqualTo(52);
    }

    @Test
    void bancoNaoTemReceitaDeVendaNemEmprestimos() {
        var c = Recorte.camada(2025, Recorte.BRADESCO);
        assertThat(c.base()).isEqualTo(Base.CONSOLIDADO);
        assertThat(c.plano()).isEqualTo(Plano.INSTITUICAO_FINANCEIRA);
        assertThat(c.versao()).isEqualTo(2);
        assertThat(reais(c, Indicador.ATIVO_TOTAL)).isEqualByComparingTo("2330327216000");
        assertThat(informado(c, Indicador.CAIXA_E_EQUIVALENTES).origem().codigoConta())
                .isEqualTo("1.01");
        assertThat(reais(c, Indicador.CAIXA_E_EQUIVALENTES)).isEqualByComparingTo("193516834000");
        assertThat(informado(c, Indicador.PATRIMONIO_LIQUIDO).origem().codigoConta())
                .isEqualTo("2.07");
        assertThat(reais(c, Indicador.PATRIMONIO_LIQUIDO)).isEqualByComparingTo("178948630000");
        assertThat(reais(c, Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("23924636000");
        for (var i : List.of(Indicador.RECEITA, Indicador.EMPRESTIMOS_CIRCULANTE, Indicador.EMPRESTIMOS_NAO_CIRCULANTE))
            assertThat(c.numeros().get(i)).isInstanceOf(Numero.NaoSeAplica.class);
        assertThat(((Numero.NaoSeAplica) c.numeros().get(Indicador.RECEITA)).motivo())
                .isEqualTo("O plano de contas de instituição financeira não tem a conta 3.01 "
                        + "Receita de Venda de Bens e/ou Serviços.");
    }

    @Test
    void seguradoraTemCaixaEPatrimonioMasNaoEmprestimos() {
        var c = Recorte.camada(2025, Recorte.IRB);
        assertThat(c.plano()).isEqualTo(Plano.SEGURADORA);
        assertThat(reais(c, Indicador.CAIXA_E_EQUIVALENTES)).isEqualByComparingTo("11232000");
        assertThat(reais(c, Indicador.PATRIMONIO_LIQUIDO)).isEqualByComparingTo("5282690000");
        assertThat(informado(c, Indicador.LUCRO_LIQUIDO).origem().codigoConta()).isEqualTo("3.13");
        assertThat(reais(c, Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("390945000");
        // a conta 2.01.04 da seguradora existe, mas é "Capitalização" e não é fixa: nunca entra no lugar
        assertThat(c.numeros().get(Indicador.EMPRESTIMOS_CIRCULANTE)).isInstanceOf(Numero.NaoSeAplica.class);
        assertThat(c.numeros().get(Indicador.RECEITA)).isInstanceOf(Numero.NaoSeAplica.class);
    }

    @Test
    void consolidadoZeradoUsaIndividualComMotivo() {
        var c = Recorte.camada(2025, Recorte.TIM);
        assertThat(c.base()).isEqualTo(Base.INDIVIDUAL);
        assertThat(c.motivoBase()).isEqualTo("A demonstração consolidada foi entregue com ativo total zero.");
        assertThat(reais(c, Indicador.ATIVO_TOTAL)).isEqualByComparingTo("56939179000");
        assertThat(reais(c, Indicador.EMPRESTIMOS_CIRCULANTE)).isEqualByComparingTo("925626000");
        assertThat(reais(c, Indicador.EMPRESTIMOS_NAO_CIRCULANTE)).isEqualByComparingTo("1853097000");
        assertThat(reais(c, Indicador.RECEITA)).isEqualByComparingTo("26624721000");
        assertThat(reais(c, Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("4311984000");
        assertThat(informado(c, Indicador.ATIVO_TOTAL).origem().arquivo()).isEqualTo("dfp_cia_aberta_BPA_ind_2025.csv");
    }

    @Test
    void soIndividualEmEscalaUnidade() {
        var c = Recorte.camada(2025, Recorte.BELORA);
        assertThat(c.base()).isEqualTo(Base.INDIVIDUAL);
        assertThat(c.motivoBase()).isEqualTo("A DFP não tem demonstração consolidada.");
        var ativo = informado(c, Indicador.ATIVO_TOTAL);
        assertThat(ativo.origem().escala()).isEqualTo(Escala.UNIDADE);
        assertThat(ativo.valorEmReais()).isEqualByComparingTo("5072000");
        assertThat(reais(c, Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("-3425000");
        // zero informado é número, não ausência
        assertThat(reais(c, Indicador.RECEITA)).isEqualByComparingTo("0");
    }

    @Test
    void planoAntigoDeBancoSemCaixaEEquivalentesFicaNaoLocalizado() {
        var c = Recorte.camada(2024, Recorte.BANESE);
        assertThat(c.plano()).isEqualTo(Plano.INSTITUICAO_FINANCEIRA);
        assertThat(c.versao()).isEqualTo(2);
        // tem "Disponibilidades" em 1.01.01, que não é caixa e equivalentes
        assertThat(c.numeros().get(Indicador.CAIXA_E_EQUIVALENTES))
                .isEqualTo(new Numero.NaoLocalizado("Nenhuma conta fixa 1.01 ou 1.01.01 Caixa e Equivalentes de Caixa "
                        + "no Balanço Patrimonial Ativo."));
        assertThat(informado(c, Indicador.PATRIMONIO_LIQUIDO).origem().codigoConta())
                .isEqualTo("2.05");
        assertThat(reais(c, Indicador.PATRIMONIO_LIQUIDO)).isEqualByComparingTo("810042000");
        assertThat(informado(c, Indicador.LUCRO_LIQUIDO).origem().codigoConta()).isEqualTo("3.13");
        assertThat(reais(c, Indicador.LUCRO_LIQUIDO)).isEqualByComparingTo("146703000");
    }

    @Test
    void contaRepetidaComMesmoValorValeUmaVezComAsLinhasAnotadas() {
        var linhas = empresa(Base.CONSOLIDADO);
        linhas.add(linha(40, Demonstracao.BPA, Base.CONSOLIDADO, "1", "Ativo Total", "1000.0000"));
        linhas.add(linha(30, Demonstracao.BPA, Base.CONSOLIDADO, "1", "Ativo Total", "1000"));
        var c = ExtratorCamadaLarga.extrair("1", REF, 1, linhas, List.of());
        var ativo = informado(c, Indicador.ATIVO_TOTAL);
        assertThat(ativo.origem().linha()).isEqualTo(2);
        assertThat(ativo.linhasRepetidas()).containsExactly(30, 40);
    }

    @Test
    void contaRepetidaComValorDiferenteFicaNaoLocalizada() {
        var linhas = empresa(Base.CONSOLIDADO);
        linhas.add(linha(31, Demonstracao.BPP, Base.CONSOLIDADO, "2.03", "Patrimônio Líquido Consolidado", "501"));
        var c = ExtratorCamadaLarga.extrair("1", REF, 1, linhas, List.of());
        assertThat(c.numeros().get(Indicador.PATRIMONIO_LIQUIDO))
                .isEqualTo(new Numero.NaoLocalizado(
                        "Contas conflitantes nas linhas 7, 31 de dfp_cia_aberta_BPP_con_2025.csv."));
        assertThat(c.numeros().get(Indicador.ATIVO_TOTAL)).isInstanceOf(Numero.Informado.class);
    }

    @Test
    void contaComOutraEscalaConflita() {
        var linhas = empresa(Base.CONSOLIDADO);
        linhas.add(new LinhaDfp(
                "x.csv",
                50,
                Demonstracao.DRE,
                Base.CONSOLIDADO,
                "1",
                REF,
                1,
                "3.01",
                "Receita de Venda de Bens e/ou Serviços",
                new BigDecimal("900"),
                Escala.UNIDADE,
                true));
        var c = ExtratorCamadaLarga.extrair("1", REF, 1, linhas, List.of());
        assertThat(c.numeros().get(Indicador.RECEITA)).isInstanceOf(Numero.NaoLocalizado.class);
    }

    @Test
    void contaNaoFixaOuDeOutraDemonstracaoNaoEReconhecida() {
        var naoFixa = new LinhaDfp(
                "x.csv",
                2,
                Demonstracao.BPA,
                Base.CONSOLIDADO,
                "1",
                REF,
                1,
                "1",
                "Ativo Total",
                BigDecimal.TEN,
                Escala.MIL,
                false);
        assertThat(Indicador.ATIVO_TOTAL.reconhece(naoFixa)).isFalse();
        var outraDemonstracao = linha(2, Demonstracao.BPP, Base.CONSOLIDADO, "1", "Ativo Total", "10");
        assertThat(Indicador.ATIVO_TOTAL.reconhece(outraDemonstracao)).isFalse();
        var outraDescricao = linha(2, Demonstracao.BPA, Base.CONSOLIDADO, "1.01.01", "Disponibilidades", "10");
        assertThat(Indicador.CAIXA_E_EQUIVALENTES.reconhece(outraDescricao)).isFalse();
        var nivelTres = linha(2, Demonstracao.BPP, Base.CONSOLIDADO, "2.03.01", "Patrimônio Líquido", "10");
        assertThat(Indicador.PATRIMONIO_LIQUIDO.reconhece(nivelTres)).isFalse();
        var lucroNivelTres = linha(2, Demonstracao.DRE, Base.CONSOLIDADO, "3.11.01", "Lucro/Prejuízo do Período", "1");
        assertThat(Indicador.LUCRO_LIQUIDO.reconhece(lucroNivelTres)).isFalse();
        var plNoAtivo = linha(2, Demonstracao.BPP, Base.CONSOLIDADO, "1.03", "Patrimônio Líquido", "1");
        assertThat(Indicador.PATRIMONIO_LIQUIDO.reconhece(plNoAtivo)).isFalse();
        var lucroForaDaDre = linha(2, Demonstracao.DRE, Base.CONSOLIDADO, "4.01", "Lucro/Prejuízo do Período", "1");
        assertThat(Indicador.LUCRO_LIQUIDO.reconhece(lucroForaDaDre)).isFalse();
        assertThat(Indicador.LUCRO_LIQUIDO.reconhece(
                        linha(2, Demonstracao.DRE, Base.CONSOLIDADO, "3.13", "Lucro/Prejuízo do Período", "1")))
                .isTrue();
    }

    @Test
    void planoNaoIdentificadoDeixaTudoNaoLocalizado() {
        var linhas = empresa(Base.CONSOLIDADO);
        linhas.removeIf(l -> l.codigoConta().equals("3.01"));
        linhas.add(linha(8, Demonstracao.DRE, Base.CONSOLIDADO, "3.01", "Receitas Operacionais", "900"));
        var c = ExtratorCamadaLarga.extrair("1", REF, 1, linhas, List.of());
        assertThat(c.plano()).isEqualTo(Plano.NAO_IDENTIFICADO);
        assertThat(c.numeros().values()).allSatisfy(n -> assertThat(n)
                .isEqualTo(new Numero.NaoLocalizado("Plano de contas não identificado pela conta 3.01 da DRE.")));
    }

    @Test
    void duasDescricoesEm301DeixamOPlanoNaoIdentificado() {
        var linhas = empresa(Base.CONSOLIDADO);
        linhas.add(linha(20, Demonstracao.DRE, Base.CONSOLIDADO, "3.01", "Receitas de Intermediação Financeira", "1"));
        assertThat(Plano.identificar(linhas)).isEqualTo(Plano.NAO_IDENTIFICADO);
        assertThat(Plano.identificar(List.of())).isEqualTo(Plano.NAO_IDENTIFICADO);
        // a mesma descrição repetida não atrapalha
        linhas.removeLast();
        linhas.add(
                linha(20, Demonstracao.DRE, Base.CONSOLIDADO, "3.01", "Receita de Venda de Bens e/ou Serviços", "900"));
        assertThat(Plano.identificar(linhas)).isEqualTo(Plano.EMPRESAS);
        // 3.01 no BPA ou não fixa não conta
        var bpa = new ArrayList<>(List.of(
                linha(2, Demonstracao.BPA, Base.CONSOLIDADO, "3.01", "Receita de Venda de Bens e/ou Serviços", "1"),
                new LinhaDfp(
                        "x",
                        3,
                        Demonstracao.DRE,
                        Base.CONSOLIDADO,
                        "1",
                        REF,
                        1,
                        "3.01",
                        "Receitas das Atividades Seguradoras/Resseguradoras",
                        BigDecimal.ONE,
                        Escala.MIL,
                        false)));
        assertThat(Plano.identificar(bpa)).isEqualTo(Plano.NAO_IDENTIFICADO);
    }

    @Test
    void motivosParaUsarAIndividual() {
        assertThat(ExtratorCamadaLarga.motivoParaIndividual(List.of()))
                .isEqualTo("A DFP não tem demonstração consolidada.");
        var semAtivo = empresa(Base.CONSOLIDADO);
        semAtivo.removeIf(l -> l.codigoConta().equals("1"));
        assertThat(ExtratorCamadaLarga.motivoParaIndividual(semAtivo))
                .isEqualTo("Ativo total não localizado na demonstração consolidada.");
        assertThat(ExtratorCamadaLarga.motivoParaIndividual(empresa(Base.CONSOLIDADO)))
                .isNull();
        var negativo = empresa(Base.CONSOLIDADO);
        negativo.set(0, linha(2, Demonstracao.BPA, Base.CONSOLIDADO, "1", "Ativo Total", "-1"));
        assertThat(ExtratorCamadaLarga.motivoParaIndividual(negativo)).isNull();

        var c = ExtratorCamadaLarga.extrair("1", REF, 1, semAtivo, empresa(Base.INDIVIDUAL));
        assertThat(c.base()).isEqualTo(Base.INDIVIDUAL);
        assertThat(informado(c, Indicador.ATIVO_TOTAL).origem().base()).isEqualTo(Base.INDIVIDUAL);
    }

    @Test
    void consolidadoValidoIgnoraOIndividual() {
        var individual = empresa(Base.INDIVIDUAL);
        individual.set(0, linha(2, Demonstracao.BPA, Base.INDIVIDUAL, "1", "Ativo Total", "7"));
        var c = ExtratorCamadaLarga.extrair("1", REF, 1, empresa(Base.CONSOLIDADO), individual);
        assertThat(reais(c, Indicador.ATIVO_TOTAL)).isEqualByComparingTo("1000000");
        assertThat(c.numeros().values()).allSatisfy(n -> assertThat(n)
                .asInstanceOf(InstanceOfAssertFactories.type(Numero.Informado.class))
                .extracting(i -> i.origem().base())
                .isEqualTo(Base.CONSOLIDADO));
    }

    @Test
    void contaAusenteFicaNaoLocalizadaComAConta() {
        var linhas = empresa(Base.CONSOLIDADO);
        linhas.removeIf(l -> l.codigoConta().equals("2.02.01"));
        var c = ExtratorCamadaLarga.extrair("1", REF, 1, linhas, List.of());
        assertThat(c.numeros().get(Indicador.EMPRESTIMOS_NAO_CIRCULANTE))
                .isEqualTo(new Numero.NaoLocalizado(
                        "Nenhuma conta fixa 2.02.01 Empréstimos e Financiamentos no Balanço Patrimonial Passivo."));
        assertThat(c.numeros().get(Indicador.EMPRESTIMOS_NAO_CIRCULANTE).situacao())
                .isEqualTo(Numero.Situacao.NAO_LOCALIZADO);
    }

    @Test
    void camadaExigeTodosOsIndicadoresEConteudoIgnoraArquivoELinha() {
        var c = ExtratorCamadaLarga.extrair("1", REF, 1, empresa(Base.CONSOLIDADO), List.of());
        var deslocadas = empresa(Base.CONSOLIDADO).stream()
                .map(l -> new LinhaDfp(
                        "outro.csv",
                        l.linha() + 100,
                        l.demonstracao(),
                        l.base(),
                        l.cnpj(),
                        l.dataReferencia(),
                        l.versao(),
                        l.codigoConta(),
                        l.descricaoConta(),
                        l.valor().setScale(10),
                        l.escala(),
                        l.contaFixa()))
                .toList();
        var c2 = ExtratorCamadaLarga.extrair("1", REF, 1, deslocadas, List.of());
        assertThat(c2.conteudo()).isEqualTo(c.conteudo());
        assertThat(c.conteudo())
                .startsWith("CONSOLIDADO|EMPRESAS\nATIVO_TOTAL|INFORMADO|1|Ativo Total|1000|MIL\n")
                .endsWith("LUCRO_LIQUIDO|INFORMADO|3.11|Lucro/Prejuízo Consolidado do Período|-12|MIL");
        var banco = ExtratorCamadaLarga.extrair(
                "1", REF, 1, List.of(), List.of(linha(2, Demonstracao.DRE, Base.INDIVIDUAL, "3.01", "x", "1")));
        assertThat(banco.conteudo()).contains("RECEITA|NAO_LOCALIZADO");
        var outroValor = empresa(Base.CONSOLIDADO);
        outroValor.set(0, linha(2, Demonstracao.BPA, Base.CONSOLIDADO, "1", "Ativo Total", "1001"));
        assertThat(ExtratorCamadaLarga.extrair("1", REF, 1, outroValor, List.of())
                        .conteudo())
                .isNotEqualTo(c.conteudo());
        assertThat(Recorte.camada(2025, Recorte.BRADESCO).conteudo()).contains("RECEITA|NAO_SE_APLICA");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> new CamadaLarga("1", REF, 1, Base.CONSOLIDADO, null, Plano.EMPRESAS, Map.of()))
                .hasMessage("Camada larga sem todos os indicadores");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> c.numeros().put(Indicador.RECEITA, new Numero.NaoSeAplica("x")))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void codigoErradoComDescricaoCertaNaoEReconhecido() {
        var b = Base.CONSOLIDADO;
        assertThat(Indicador.ATIVO_TOTAL.reconhece(linha(2, Demonstracao.BPA, b, "1.01", "Ativo Total", "1")))
                .isFalse();
        assertThat(Indicador.CAIXA_E_EQUIVALENTES.reconhece(
                        linha(2, Demonstracao.BPA, b, "1.02", "Caixa e Equivalentes de Caixa", "1")))
                .isFalse();
        assertThat(Indicador.CAIXA_E_EQUIVALENTES.reconhece(
                        linha(2, Demonstracao.BPA, b, "1.01", "Caixa e Equivalentes de Caixa", "1")))
                .isTrue();
        assertThat(Indicador.CAIXA_E_EQUIVALENTES.reconhece(
                        linha(2, Demonstracao.BPA, b, "1.01.01", "Caixa e Equivalentes de Caixa", "1")))
                .isTrue();
        assertThat(Indicador.RECEITA.reconhece(
                        linha(2, Demonstracao.DRE, b, "3.02", "Receita de Venda de Bens e/ou Serviços", "1")))
                .isFalse();
        assertThat(Indicador.EMPRESTIMOS_CIRCULANTE.reconhece(
                        linha(2, Demonstracao.BPP, b, "2.02.01", "Empréstimos e Financiamentos", "1")))
                .isFalse();
        assertThat(Indicador.EMPRESTIMOS_NAO_CIRCULANTE.reconhece(
                        linha(2, Demonstracao.BPP, b, "2.01.04", "Empréstimos e Financiamentos", "1")))
                .isFalse();
    }

    @Test
    void situacaoDeCadaTipoDeNumero() {
        var c = ExtratorCamadaLarga.extrair("1", REF, 1, empresa(Base.CONSOLIDADO), List.of());
        assertThat(c.numeros().get(Indicador.ATIVO_TOTAL).situacao()).isEqualTo(Numero.Situacao.INFORMADO);
        assertThat(new Numero.NaoSeAplica("x").situacao()).isEqualTo(Numero.Situacao.NAO_SE_APLICA);
        assertThat(new Numero.NaoLocalizado("x").situacao()).isEqualTo(Numero.Situacao.NAO_LOCALIZADO);
    }
}
