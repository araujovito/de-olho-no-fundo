package br.dev.deolho.fundo.carteira.fii;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class CodigoDoTituloTest {

    @ParameterizedTest
    @ValueSource(strings = {"22G0282284", "17I0141606", "26A0000000", "99L9999999", "CRA02200AB1"})
    void codigosValidos(String codigo) {
        assertThat(CodigoDoTitulo.valido(codigo)).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(
            strings = {"", "22M0282284", "2G0282284", "22G028228", "22G02822840", "22g0282284", "CRA02200ab1", "CRA0220"
            })
    void codigosInvalidos(String codigo) {
        assertThat(CodigoDoTitulo.valido(codigo)).isFalse();
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "OPEA SECURITIZADORA S.A. - CRI - 22G0282284|22G0282284",
                "BANCO BRADESCO S.A. - CRI - 14C0138075 (COMPROMISSADA)|14C0138075",
                "COMPANHIA PROVINCIA DE SECURITIZACA - CRI - 26H4361238|26H4361238",
                "ECO SECURITIZADORA - CRA - CRA02200AB1|CRA02200AB1"
            })
    void extraiOCodigoDoCampoEmissor(String emissor, String codigo) {
        assertThat(CodigoDoTitulo.extrair(emissor)).contains(codigo);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(
            strings = {
                "CAIXA ECONOMICA FEDERAL - CEF",
                "SEC - CRI - 22G0282284 e 22G0282370",
                "SEC - CRI - X22G0282284",
                "SEC - CRI - 22G02822841",
                "SEC - CRI - 15L"
            })
    void semCodigoOuComDoisNaoExtraiNada(String emissor) {
        assertThat(CodigoDoTitulo.extrair(emissor)).isEmpty();
    }
}
