package br.dev.deolho.fundo.companhia.demonstracoes;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReapresentacoesTest {
    record C(String codigo, String colunaDf, String valor) {
        Reapresentacoes.ChaveConta chave() {
            return new Reapresentacoes.ChaveConta(
                    codigo, colunaDf, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31));
        }

        BigDecimal reais() {
            return new BigDecimal(valor);
        }
    }

    /** Aegea, DRE consolidada de 2024: DFP 2024 v3 × coluna comparativa da DFP 2025 v2. */
    @Test
    void soAsContasComValorDiferente() {
        var dfp2025 = List.of(new C("3.11", null, "1803468000"), new C("3.01", null, "100"), new C("3.02", null, "5"));
        var dfp2024 = List.of(
                new C("3.11", null, "2396851000"),
                new C("3.01", null, "100.000"),
                new C("3.99", null, "7"),
                new C("3.02", "Reservas", "9"));
        var d = Reapresentacoes.divergentes(dfp2025, dfp2024, C::chave, C::reais);
        assertThat(d).containsExactly(new C("3.11", null, "2396851000"));
        var porConta = Reapresentacoes.porConta(d, C::chave);
        assertThat(porConta).containsOnlyKeys(new C("3.11", null, "0").chave());
        assertThat(porConta.get(new C("3.11", null, "0").chave())).hasSize(1);
    }

    @Test
    void contaRepetidaNaSelecionadaAceitaQualquerDosValores() {
        var sel = List.of(new C("3.11", null, "1"), new C("3.11", null, "2"));
        assertThat(Reapresentacoes.divergentes(sel, List.of(new C("3.11", null, "2")), C::chave, C::reais))
                .isEmpty();
        assertThat(Reapresentacoes.divergentes(sel, List.of(new C("3.11", null, "3")), C::chave, C::reais))
                .hasSize(1);
    }
}
