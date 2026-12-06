package br.dev.deolho.fundo.carteira.cda;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Tabela C do padrão XML da CDA 3.0 (CVM): os códigos que aparecem nas CDAs coletadas e os buracos da tabela. */
class TipoDeAtivoTest {

    /**
     * Códigos das CDAs do RURA11 e dos Fiagros coletados (dez/2025 a set/2026). Em set/2026 o bloco
     * TIT_AGRO_CRED_PRIV do RURA11 tem 45 posições com 36 e uma com 31, como o CSV aberto da CVM (45 CRAs e uma CPR).
     */
    @ParameterizedTest
    @CsvSource({
        "36, CRA",
        "31, CPR",
        "18, CRI",
        "9, Contrato futuro",
        "51, CDB/RDB",
        "76, Letra financeira",
        "38, CCB",
        "1, Ação ordinária",
        "21, Recibo de subscrição",
        "999, Outros",
        "64, Futuro de DOL: dólar comercial"
    })
    void codigoDaTabelaTemNome(int codigo, String nome) {
        assertThat(TipoDeAtivo.nome(codigo)).contains(nome);
    }

    /** A Tabela C pula 5, 8, 10, 16 e 22 e para em 92 antes do 999: nenhum desses vira palpite. */
    @ParameterizedTest
    @ValueSource(ints = {0, 5, 8, 10, 16, 22, 93, 998, 1000, -36})
    void codigoForaDaTabelaNaoGanhaNome(int codigo) {
        assertThat(TipoDeAtivo.nome(codigo)).isEmpty();
    }

    @Test
    void semCodigoNaoHaNome() {
        assertThat(TipoDeAtivo.nome(null)).isEmpty();
    }
}
