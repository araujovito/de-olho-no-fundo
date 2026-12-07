package br.dev.deolho.fundo.alerta;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BuscaDeCodigoTest {
    private static final String CODIGO = "CRA022007KK";

    @Test
    void encontraOCodigoInteiroEContaAsOcorrencias() {
        var texto = "Comunicado sobre o CRA022007KK. Os titulares do cra022007kk serão convocados.";
        var achado = BuscaDeCodigo.procurar(texto, CODIGO).orElseThrow();
        assertThat(achado.ocorrencias()).isEqualTo(2);
        assertThat(achado.trecho()).isEqualTo(texto);
    }

    @Test
    void naoCasaComCodigoMaiorNemComPrefixo() {
        assertThat(BuscaDeCodigo.procurar("série CRA022007KK2 e XCRA022007KK", CODIGO))
                .isEmpty();
        assertThat(BuscaDeCodigo.procurar("CRA022007K", CODIGO)).isEmpty();
        assertThat(BuscaDeCodigo.procurar("", CODIGO)).isEmpty();
        // pontuação e marcação XML em volta não atrapalham
        assertThat(BuscaDeCodigo.procurar("<Codigo>CRA022007KK</Codigo>", CODIGO))
                .isPresent();
        assertThat(BuscaDeCodigo.procurar("(CRA022007KK)", CODIGO)).isPresent();
        assertThat(BuscaDeCodigo.procurar("CRA022007KK", CODIGO)).isPresent();
    }

    @Test
    void codigoEmMinusculasNaListaTambemCasa() {
        assertThat(BuscaDeCodigo.procurar("o CRA022007KK venceu", "cra022007kk"))
                .isPresent();
    }

    @Test
    void trechoCortaEmEspacoEMarcaOsCortesComReticencias() {
        var antes = "palavra ".repeat(40);
        var depois = " outra".repeat(40);
        var texto = antes + "CRA022007KK" + depois;
        var trecho = BuscaDeCodigo.procurar(texto, CODIGO).orElseThrow().trecho();

        assertThat(trecho).startsWith("…palavra ").endsWith("outra…").contains("CRA022007KK");
        // nenhuma palavra cortada ao meio nas pontas
        var miolo = trecho.substring(1, trecho.length() - 1);
        assertThat(miolo.split(" ")).allSatisfy(p -> assertThat(p).isIn("palavra", "outra", "CRA022007KK"));
        assertThat(miolo.length()).isBetween(2 * BuscaDeCodigo.CONTEXTO - 16, 2 * BuscaDeCodigo.CONTEXTO + 11);
    }

    @Test
    void trechoNoComecoENoFimDoTextoNaoTemReticencias() {
        var texto = "CRA022007KK " + "x".repeat(10);
        assertThat(BuscaDeCodigo.procurar(texto, CODIGO).orElseThrow().trecho()).isEqualTo(texto);
        // texto longo sem espaços: corta no limite exato, sem recuar
        var semEspaco = "a".repeat(300) + "CRA022007KK" + "b".repeat(300);
        var trecho = BuscaDeCodigo.trecho(semEspaco, 300, 311);
        assertThat(trecho).isEqualTo("…" + "a".repeat(140) + "CRA022007KK" + "b".repeat(140) + "…");
    }

    @Test
    void trechoRecuaAteOEspacoMaisProximoDentroDoLimite() {
        // o espaço logo depois do início da janela vira o começo do trecho; o anterior ao fim vira o fim
        var texto = "x".repeat(15) + " " + "y".repeat(135) + "CRA022007KK" + "z".repeat(130) + " " + "w".repeat(20);
        int inicio = 151;
        var trecho = BuscaDeCodigo.trecho(texto, inicio, inicio + 11);
        assertThat(trecho).isEqualTo("…" + "y".repeat(135) + "CRA022007KK" + "z".repeat(130) + "…");
    }
}
