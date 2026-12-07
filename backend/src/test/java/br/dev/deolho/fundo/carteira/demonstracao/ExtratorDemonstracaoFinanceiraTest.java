package br.dev.deolho.fundo.carteira.demonstracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.EstadoGarantia;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.TipoTitulo;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.Valor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExtratorDemonstracaoFinanceiraTest {
    private static final LocalDate JUN26 = LocalDate.of(2026, 6, 30);
    private static final LocalDate JUN25 = LocalDate.of(2025, 6, 30);
    private final ExtratorDemonstracaoFinanceira extrator = new ExtratorDemonstracaoFinanceira();

    private DemonstracaoFinanceira ler(DfDeTeste df) {
        return extrator.extrair(df.bytes());
    }

    private static Verificacao regra(DemonstracaoFinanceira df, String regra) {
        return df.verificacoes().stream()
                .filter(v -> v.regra().equals(regra))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void cabecalhoDaDataBaseECnpj() {
        var df = ler(new DfDeTeste());
        assertThat(df.cnpjFundo()).isEqualTo("42479593000160");
        assertThat(df.dataBase()).isEqualTo(JUN26);
        assertThat(df.exercicioAnterior()).isEqualTo(JUN25);
        assertThat(df.paginas()).isEqualTo(3);
        assertThat(df.verificacoes()).noneMatch(Verificacao::bloqueia).allMatch(Verificacao::aprovada);
        assertThat(regra(df, "data-base-impressa").detalhe()).isEqualTo("data-base 2026-06-30, comparativo 2025-06-30");
        assertThat(regra(df, "titulos-na-tabela").detalhe()).isEqualTo("linhas por tipo: {CRA=4}");
        assertThat(regra(df, "total-cra-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 94595 + provisão -48160 = 46435; total impresso 46435 (R$ mil)");
        assertThat(regra(df, "total-cra-2025-06-30").aprovada()).isTrue();
    }

    @Test
    void cadaLinhaDaTabelaComOsCamposComoImpressos() {
        var df = ler(new DfDeTeste());
        assertThat(df.titulos())
                .extracting(t -> t.codigo())
                .containsExactly("CRA024002S4", "CRA022008HL", "CRA022007KK", "CRA0190020E");
        var primeira = df.titulos().getFirst();
        assertThat(primeira.tipo()).isEqualTo(TipoTitulo.CRA);
        assertThat(primeira.secao()).isEqualTo("5(d)");
        assertThat(primeira.numero()).isEqualTo(1);
        assertThat(primeira.emissor()).isEqualTo("Opea Securitizadora S.A.");
        assertThat(primeira.devedor()).isEqualTo("Pessoa Física");
        assertThat(primeira.vencimento()).isEqualTo(LocalDate.of(2030, 5, 6));
        assertThat(primeira.vencimentoImpresso()).isEqualTo("06/05/2030");
        assertThat(primeira.valores())
                .containsExactly(
                        new Valor(JUN26, new BigDecimal("72218"), "72.218"),
                        new Valor(JUN25, new BigDecimal("60033"), "60.033"));
        assertThat(primeira.origem().pagina()).isEqualTo(1);
        // célula de quatro linhas começa mais perto da linha de cima; vai inteira para a sua
        var tecnomyl = df.titulos().get(1);
        assertThat(tecnomyl.emissor()).isEqualTo("Virgo Companhia de Securitização.");
        assertThat(tecnomyl.devedor()).isEqualTo("Tecnomyl Brasil Distribuidora de Produtos Agrícolas Ltda.");
        assertThat(tecnomyl.origem().y0()).isLessThan(180).isGreaterThan(170);
        assertThat(tecnomyl.origem().y1()).isGreaterThanOrEqualTo(210);
        var copagri = df.titulo("CRA022007KK").orElseThrow();
        assertThat(copagri.devedor()).isEqualTo("Copagri Comercial Paranaesnse Agrícola");
        assertThat(copagri.numero()).isEqualTo(3);
        var coruripe = df.titulo("CRA0190020E").orElseThrow();
        assertThat(coruripe.valores())
                .containsExactly(new Valor(JUN26, null, "-"), new Valor(JUN25, new BigDecimal("884"), "884"));
        assertThat(coruripe.valor(JUN26)).contains(new Valor(JUN26, null, "-"));
        assertThat(coruripe.valor(LocalDate.of(2024, 6, 30))).isEmpty();
        assertThat(df.titulo("CRA0000000X")).isEmpty();
    }

    @Test
    void notaDeCadaTituloPeloNumero() {
        var df = ler(new DfDeTeste());
        var n1 = df.titulos().get(0).nota();
        assertThat(n1.numero()).isEqualTo(1);
        assertThat(n1.pagina()).isEqualTo(2);
        assertThat(n1.garantia()).isEqualTo(EstadoGarantia.DESCRITA);
        assertThat(n1.garantias()).containsExactly("Aval", "Alienação Fiduciária");
        assertThat(n1.emitidoEm()).isEqualTo(LocalDate.of(2024, 3, 12));
        assertThat(n1.taxaAquisicao()).isEqualTo("CDI + 4,80%");
        assertThat(n1.texto()).startsWith("1. O CRA é lastreado").endsWith("taxa CDI + 4,80%.");
        var n2 = df.titulos().get(1).nota();
        assertThat(n2.garantia()).isEqualTo(EstadoGarantia.SEM_DETALHE);
        assertThat(n2.garantias()).isEmpty();
        assertThat(n2.taxaAquisicao()).isEqualTo("pré-fixada 14,08%");
        var n3 = df.titulos().get(2).nota();
        assertThat(n3.garantias()).containsExactly("Cessão Fiduciária");
        assertThat(n3.taxaAquisicao()).isEqualTo("CDI + 5,50%");
        var n4 = df.titulos().get(3);
        assertThat(n4.garantia()).isEqualTo(EstadoGarantia.SEM_GARANTIA_DECLARADA);
        assertThat(n4.nota().taxaAquisicao()).isEqualTo("106,50% do CDI");
        assertThat(n4.nota().texto()).doesNotContain("Riscos");
    }

    @Test
    void tituloSemNotaFicaComONumeroEADivergenciaInformativa() {
        var df = ler(new DfDeTeste().semNota(2));
        var t = df.titulos().get(1);
        assertThat(t.nota()).isNull();
        assertThat(t.garantia()).isEqualTo(EstadoGarantia.NOTA_NAO_LOCALIZADA);
        var v = regra(df, "nota-de-cada-titulo");
        assertThat(v.aprovada()).isFalse();
        assertThat(v.bloqueia()).isFalse();
        assertThat(v.detalhe()).isEqualTo("sem nota com o número: CRA 2");
    }

    @Test
    void provisoesComoImpressasSemRateio() {
        var df = ler(new DfDeTeste());
        assertThat(df.provisoes()).hasSize(2);
        var a = df.provisoes().getFirst();
        assertThat(a.nota()).isEqualTo(21);
        assertThat(a.item()).isEqualTo("a");
        assertThat(a.pagina()).isEqualTo(3);
        assertThat(a.totalMil()).isEqualByComparingTo("15285");
        assertThat(a.codigos()).containsExactly("4JATOMZ4", "CRA02300GTM");
        assertThat(a.percentual()).isEqualByComparingTo("95.24");
        assertThat(a.percentualImpresso()).isEqualTo("provisão equivalente a aproximadamente 95,24%");
        assertThat(a.subitens()).isEmpty();
        var b = df.provisoes().get(1);
        assertThat(b.totalMil()).isEqualByComparingTo("48160");
        assertThat(b.texto()).endsWith("no montante de R$ (48.160), decorrente dos CRAs:");
        assertThat(b.percentual()).isNull();
        assertThat(b.percentualImpresso()).isNull();
        assertThat(b.codigos()).containsExactly("CRA024002S4", "CRA022007KK");
        var b1 = b.subitem("CRA024002S4").orElseThrow();
        assertThat(b1.rotulo()).isEqualTo("b.1");
        assertThat(b1.percentual()).isEqualByComparingTo("20");
        assertThat(b1.percentualImpresso()).isEqualTo("provisão de 20%");
        assertThat(b1.pagina()).isEqualTo(3);
        var b2 = b.subitem("CRA022007KK").orElseThrow();
        assertThat(b2.rotulo()).isEqualTo("b.2");
        assertThat(b2.texto())
                .isEqualTo("CRA022007KK - O ativo encontra-se inadimplente e o devedor ingressou com pedido de "
                        + "recuperação judicial.");
        assertThat(b2.percentual()).isNull();
        assertThat(b.subitem("CRA0190020E")).isEmpty();
        assertThat(regra(df, "provisao-da-tabela-na-nota").aprovada()).isTrue();
    }

    @Test
    void totalQueNaoFechaRecusa() {
        var df = ler(new DfDeTeste().total2026("46.436"));
        var v = regra(df, "total-cra-2026-06-30");
        assertThat(v.bloqueia()).isTrue();
        assertThat(v.detalhe()).endsWith("= 46435; total impresso 46436 (R$ mil)");
    }

    @Test
    void anoDoCabecalhoSemDataBaseRecusa() {
        var df = ler(new DfDeTeste().dataImpressa("Em 30 de junho de 2026."));
        assertThat(df.exercicioAnterior()).isNull();
        assertThat(regra(df, "data-base-impressa").detalhe()).endsWith("sem exercício comparativo");
        var v = regra(df, "colunas-de-valor");
        assertThat(v.bloqueia()).isTrue();
        assertThat(v.detalhe()).isEqualTo("anos sem data-base correspondente: [2025 (p. 1)]");
        assertThat(df.titulos().getFirst().valores())
                .containsExactly(new Valor(JUN26, new BigDecimal("72218"), "72.218"));
    }

    @Test
    void semDataImpressaRecusa() {
        var df = ler(new DfDeTeste().dataImpressa("Data não impressa"));
        assertThat(df.dataBase()).isNull();
        assertThat(regra(df, "data-base-impressa").bloqueia()).isTrue();
        assertThat(regra(df, "colunas-de-valor").bloqueia()).isTrue();
    }

    @Test
    void codigoRepetidoOuIlegivelRecusa() {
        var repetido = ler(new DfDeTeste().codigoDaLinha3("CRA024002S4"));
        var v = regra(repetido, "codigo-de-cada-titulo");
        assertThat(v.bloqueia()).isTrue();
        assertThat(v.detalhe()).isEqualTo("ilegíveis: []; repetidos: [CRA024002S4]");
        var ilegivel = ler(new DfDeTeste().codigoDaLinha3("cra-22"));
        assertThat(regra(ilegivel, "codigo-de-cada-titulo").detalhe())
                .isEqualTo("ilegíveis: [CRA 3 (cra-22)]; repetidos: []");
    }

    @Test
    void semTabelaRecusa() {
        var df = ler(new DfDeTeste().semTabela());
        assertThat(df.titulos()).isEmpty();
        var v = regra(df, "titulos-na-tabela");
        assertThat(v.bloqueia()).isTrue();
        assertThat(v.detalhe()).isEqualTo("nenhuma linha de CRA, CRI ou CPR");
        assertThat(regra(df, "provisao-da-tabela-na-nota").aprovada()).isTrue();
        assertThat(regra(df, "nota-de-cada-titulo").aprovada()).isTrue();
    }

    @Test
    void naoEhPdf() {
        assertThatThrownBy(() -> extrator.extrair("texto".getBytes()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("PDF ilegível");
    }

    @Test
    void notaSoComOTexto() {
        var semMarcador = ExtratorDemonstracaoFinanceira.nota(
                5,
                7,
                "5. O CRA é lastreado. A operação conta com a garantia de Alienação Fiduciária de Terras. O CPR foi emitido em 19/02/2026");
        assertThat(semMarcador.garantia()).isEqualTo(EstadoGarantia.DESCRITA);
        assertThat(semMarcador.garantias()).containsExactly("Alienação Fiduciária de Terras");
        var desconhecida = ExtratorDemonstracaoFinanceira.nota(5, 7, "5. O CRA é lastreado. A operação tem fiança.");
        assertThat(desconhecida.garantia()).isEqualTo(EstadoGarantia.NAO_RECONHECIDA);
        assertThat(desconhecida.emitidoEm()).isNull();
        assertThat(desconhecida.taxaAquisicao()).isNull();
        assertThat(desconhecida.numero()).isEqualTo(5);
        assertThat(desconhecida.pagina()).isEqualTo(7);
        var noFim = ExtratorDemonstracaoFinanceira.nota(1, 1, "A operação conta com as seguintes garantias: (i) Aval.");
        assertThat(noFim.garantias()).containsExactly("Aval");
        assertThat(ExtratorDemonstracaoFinanceira.nota(1, 1, "emitido em 31/02/2022")
                        .emitidoEm())
                .isNull();
        assertThat(ExtratorDemonstracaoFinanceira.nota(1, 1, "com a taxa CDI + 4,90% a.a. e mais")
                        .taxaAquisicao())
                .isEqualTo("CDI + 4,90% a.a.");
    }

    @Test
    void listaDeGarantias() {
        assertThat(ExtratorDemonstracaoFinanceira.garantias("(i) Aval; e (ii) Alienação Fiduciária"))
                .containsExactly("Aval", "Alienação Fiduciária");
        assertThat(ExtratorDemonstracaoFinanceira.garantias(
                        "(i) Alienação Fiduciária de Imóvel; (ii) Cessão Fiduciária; (iii) Aval e (iv) Hipoteca"))
                .containsExactly("Alienação Fiduciária de Imóvel", "Cessão Fiduciária", "Aval", "Hipoteca");
        assertThat(ExtratorDemonstracaoFinanceira.garantias(
                        "(i) Cessão Fiduciária, (ii) Alienação Fiduciária e (iii) Fiança"))
                .containsExactly("Cessão Fiduciária", "Alienação Fiduciária", "Fiança");
        assertThat(ExtratorDemonstracaoFinanceira.garantias("Coobrigação da Cedente"))
                .containsExactly("Coobrigação da Cedente");
    }

    @Test
    void valoresEDatas() {
        assertThat(ExtratorDemonstracaoFinanceira.valorMil("1.301.170")).isEqualByComparingTo("1301170");
        assertThat(ExtratorDemonstracaoFinanceira.valorMil("(48.160)")).isEqualByComparingTo("-48160");
        assertThat(ExtratorDemonstracaoFinanceira.valorMil("884")).isEqualByComparingTo("884");
        assertThat(ExtratorDemonstracaoFinanceira.valorMil("4,5")).isEqualByComparingTo("4.5");
        assertThat(ExtratorDemonstracaoFinanceira.valorMil("-")).isNull();
        assertThat(ExtratorDemonstracaoFinanceira.data("29", "fevereiro", "2025"))
                .isEqualTo(LocalDate.of(2025, 2, 28));
        assertThat(ExtratorDemonstracaoFinanceira.data("31", "dezembro", "2025"))
                .isEqualTo(LocalDate.of(2025, 12, 31));
        assertThat(ExtratorDemonstracaoFinanceira.data("1", "janeiro", "2025")).isEqualTo(LocalDate.of(2025, 1, 1));
        assertThat(ExtratorDemonstracaoFinanceira.dia("18/11/2026")).isEqualTo(LocalDate.of(2026, 11, 18));
        assertThat(ExtratorDemonstracaoFinanceira.dia("31/11/2026")).isNull();
        assertThat(ExtratorDemonstracaoFinanceira.juntar(List.of("taxa pré-", "fixada", "14%")))
                .isEqualTo("taxa pré-fixada 14%");
        assertThat(ExtratorDemonstracaoFinanceira.codigos("o ativo 4JATOMZ4 e o CRA02300GTM, não CRA nem 30/06/2026"))
                .containsExactly("4JATOMZ4", "CRA02300GTM");
    }
}
