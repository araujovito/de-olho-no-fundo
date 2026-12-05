package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import br.dev.deolho.fundo.carteira.conciliacao.Taxa.Familia;
import br.dev.deolho.fundo.carteira.conciliacao.Taxa.Forma;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** A tradução das duas formas de escrever uma taxa, caso a caso. Nasceu dos mutantes que o PITest achou vivos. */
class TaxaTest {

    private static Taxa taxa(Forma forma, String valor, Familia familia) {
        return new Taxa(forma, new BigDecimal(valor), familia, "x");
    }

    private static Optional<Taxa> daCda(Remuneracao r) {
        return Taxa.daCda(new CreditoPrivado(1, "c", 36, new Parte("02773542000122", null), LocalDate.of(2030, 1, 1), r,
                true, BigDecimal.ONE, new Aplicacao(null, null, 0, null)));
    }

    private static Optional<Taxa> doRelatorio(String indexador, String taxa) {
        return Taxa.doRelatorio(new Linha(1, Optional.of("D"), "S", "R", "G", Optional.of("CRA"), "CRA", indexador,
                taxa == null ? null : new BigDecimal(taxa), BigDecimal.ONE, BigDecimal.ONE, new Retangulo(1, 0, 0, 1, 1)));
    }

    @Test
    void cemPorCentoDoIndexadorViraSpreadZeroSoNaFormaPercentual() {
        var cem = taxa(Forma.PERCENTUAL, "100.0", Familia.CDI);
        assertThat(cem.forma()).isEqualTo(Forma.SPREAD);
        assertThat(cem.valor()).isEqualByComparingTo("0");
        var spreadCem = taxa(Forma.SPREAD, "100", Familia.CDI);
        assertThat(spreadCem.forma()).isEqualTo(Forma.SPREAD);
        assertThat(spreadCem.valor()).isEqualByComparingTo("100");
        assertThat(taxa(Forma.PERCENTUAL, "106.5", Familia.CDI).forma()).isEqualTo(Forma.PERCENTUAL);
    }

    @Test
    void mesmaExigeFormaNumeroEFamiliaCompativel() {
        var cdi = taxa(Forma.SPREAD, "4.75", Familia.CDI);
        assertThat(cdi.mesma(taxa(Forma.SPREAD, "4.750", Familia.CDI))).isTrue();
        assertThat(cdi.mesma(taxa(Forma.SPREAD, "4.75", Familia.IPCA))).isFalse();
        assertThat(cdi.mesma(taxa(Forma.SPREAD, "4.75", Familia.AMBIGUA))).isTrue();
        assertThat(taxa(Forma.SPREAD, "4.75", Familia.AMBIGUA).mesma(cdi)).isTrue();
        assertThat(cdi.mesma(taxa(Forma.SPREAD, "4.70", Familia.CDI))).isFalse();
        assertThat(cdi.mesma(taxa(Forma.PERCENTUAL, "4.75", Familia.CDI))).isFalse();
    }

    @Test
    void chaveIgnoraEscalaETextoInformado() {
        var a = new Taxa(Forma.SPREAD, new BigDecimal("4.750"), Familia.CDI, "CDI+ 4,750%");
        var b = new Taxa(Forma.SPREAD, new BigDecimal("4.75"), Familia.CDI, "OUT 100% + 4,75%");
        assertThat(a.chave()).isEqualTo("SPREAD 4.75 CDI").isEqualTo(b.chave());
    }

    @Test
    void relatorioSemTaxaNaoTemTaxa() {
        assertThat(doRelatorio("CDI+", null)).isEmpty();
        assertThat(doRelatorio("IPCA+", "6.00")).map(Taxa::familia).contains(Familia.IPCA);
        assertThat(doRelatorio("USD+", "2.50")).map(Taxa::familia).contains(Familia.DOLAR);
        assertThat(doRelatorio("Pré", "14.80")).map(Taxa::familia).contains(Familia.PRE);
        assertThat(doRelatorio("?", "1.00")).map(Taxa::familia).contains(Familia.AMBIGUA);
        assertThat(doRelatorio("%CDI", "106.50")).map(Taxa::forma).contains(Forma.PERCENTUAL);
    }

    @Test
    void cdaComPercentualDoIndexadorSemCupomEhPercentual() {
        var semCupom = daCda(new Remuneracao.PosFixada("DI1", new BigDecimal("106.5"), null));
        assertThat(semCupom).hasValueSatisfying(t -> {
            assertThat(t.forma()).isEqualTo(Forma.PERCENTUAL);
            assertThat(t.valor()).isEqualByComparingTo("106.5");
            assertThat(t.familia()).isEqualTo(Familia.CDI);
            assertThat(t.informado()).isEqualTo("DI1 106,5%");
        });
    }

    @Test
    void cdaComPercentualEMaisSpreadNaoTemParNoRelatorio() {
        assertThat(daCda(new Remuneracao.PosFixada("DI1", new BigDecimal("106.5"), new BigDecimal("1.0")))).isEmpty();
        assertThat(daCda(new Remuneracao.PosFixada("DI1", new BigDecimal("100"), null))).isEmpty();
        assertThat(daCda(new Remuneracao.NaoInformada())).isEmpty();
    }

    @Test
    void familiasDaCda() {
        assertThat(daCda(new Remuneracao.PosFixada("IAP", new BigDecimal("100"), new BigDecimal("7"))))
                .map(Taxa::familia).contains(Familia.IPCA);
        assertThat(daCda(new Remuneracao.PosFixada("OUT", new BigDecimal("100"), new BigDecimal("7"))))
                .map(Taxa::familia).contains(Familia.AMBIGUA);
        assertThat(daCda(new Remuneracao.PreFixada(new BigDecimal("14.8")))).hasValueSatisfying(t -> {
            assertThat(t.familia()).isEqualTo(Familia.PRE);
            assertThat(t.informado()).isEqualTo("pré 14,8%");
        });
    }
}
