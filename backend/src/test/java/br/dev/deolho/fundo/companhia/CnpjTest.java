package br.dev.deolho.fundo.companhia;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CnpjTest {
    @Test
    void aceitaFormatadoESoDigitos() {
        assertThat(Cnpj.normalizar("33.000.167/0001-01")).isEqualTo("33000167000101");
        assertThat(Cnpj.normalizar(" 33000167000101 ")).isEqualTo("33000167000101");
    }

    @Test
    void recompoeZeroAEsquerdaSoComVerificadoresConferidos() {
        // Banco do Brasil, 00.000.000/0001-91: sem os zeros, sobram três dígitos
        assertThat(Cnpj.normalizar("191")).isEqualTo("00000000000191");
        assertThat(Cnpj.normalizar("2421421000111")).isEqualTo("02421421000111");
        assertThat(Cnpj.normalizar("2421421000112")).isNull();
    }

    @Test
    void recusaVerificadorErradoLetrasTamanhoERepeticao() {
        assertThat(Cnpj.normalizar("33.000.167/0001-02")).isNull();
        assertThat(Cnpj.normalizar("33.000.167/0001-10")).isNull();
        assertThat(Cnpj.normalizar("33A00167000101")).isNull();
        assertThat(Cnpj.normalizar("133000167000101")).isNull();
        assertThat(Cnpj.normalizar("11111111111111")).isNull();
        assertThat(Cnpj.normalizar("00000000000000")).isNull();
        assertThat(Cnpj.normalizar("")).isNull();
        assertThat(Cnpj.normalizar(null)).isNull();
    }

    @Test
    void verificadoresComRestoMenorQueDoisViramZero() {
        // 60.746.948/0001-12 (Bradesco) e 13.009.717/0001-46 (Banese): os dois dígitos por conta própria
        assertThat(Cnpj.verificadores("607469480001")).isEqualTo("12");
        assertThat(Cnpj.verificadores("130097170001")).isEqualTo("46");
        assertThat(Cnpj.verificadores("000000000001")).isEqualTo("91");
    }
}
