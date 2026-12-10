package br.dev.deolho.fundo.companhia.governanca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ValoresTest {
    @Test
    void colunaNumerica() {
        assertThat(Valores.numerico("4799169.26")).isEqualByComparingTo("4799169.26");
        assertThat(Valores.numerico(" 8.67 ")).isEqualByComparingTo("8.67");
        assertThat(Valores.numerico("-12")).isEqualByComparingTo("-12");
        assertThat(Valores.numerico("0.00")).isEqualByComparingTo("0");
        assertThat(Valores.numerico("")).isNull();
        assertThat(Valores.numerico("  ")).isNull();
        assertThat(Valores.numerico(null)).isNull();
        assertThatThrownBy(() -> Valores.numerico("4.799.169,26")).hasMessageContaining("número inválido");
        assertThatThrownBy(() -> Valores.numerico("1,5")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void textoLivreSoComFormatoInequivoco() {
        // formatos vistos no FRE de 2023 a 2026 da camada funda
        assertThat(Valores.deTexto("4.799.169,26")).isEqualTo(new BigDecimal("4799169.26"));
        assertThat(Valores.deTexto("372.476.000,00")).isEqualTo(new BigDecimal("372476000.00"));
        assertThat(Valores.deTexto("0,00")).isEqualTo(new BigDecimal("0.00"));
        assertThat(Valores.deTexto("1234,5")).isEqualTo(new BigDecimal("1234.5"));
        assertThat(Valores.deTexto("146.157.319,00 ")).isEqualTo(new BigDecimal("146157319.00"));
        assertThat(Valores.deTexto("0")).isEqualTo(BigDecimal.ZERO);
        assertThat(Valores.deTexto("417000000")).isEqualTo(new BigDecimal("417000000"));
        // ambíguos ou não numéricos: sem valor (o texto fica ao lado)
        assertThat(Valores.deTexto("1.234")).isNull();
        assertThat(Valores.deTexto("4799169.26")).isNull();
        assertThat(Valores.deTexto("(488.634,91)")).isNull();
        assertThat(Valores.deTexto(".(12.025.388,00)")).isNull();
        assertThat(Valores.deTexto("R$ 52.522.198,45")).isNull();
        assertThat(Valores.deTexto("Não há")).isNull();
        assertThat(Valores.deTexto("1.234,567")).isNull();
        assertThat(Valores.deTexto("12.34,56")).isNull();
        assertThat(Valores.deTexto("")).isNull();
        assertThat(Valores.deTexto(null)).isNull();
    }
}
