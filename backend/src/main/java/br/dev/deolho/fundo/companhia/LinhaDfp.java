package br.dev.deolho.fundo.companhia;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Uma conta de uma demonstração da DFP, do exercício mais recente do documento ({@code ORDEM_EXERC = ÚLTIMO}),
 * com o arquivo e a linha de onde saiu. {@code valor} é o texto da CVM como número, sem arredondar nem converter a
 * escala.
 */
public record LinhaDfp(
        String arquivo,
        int linha,
        Demonstracao demonstracao,
        Base base,
        String cnpj,
        LocalDate dataReferencia,
        int versao,
        String codigoConta,
        String descricaoConta,
        BigDecimal valor,
        Escala escala,
        boolean contaFixa) {

    public BigDecimal valorEmReais() {
        return escala.emReais(valor);
    }

    /** Nível da conta no plano: "1" é 1, "1.01" é 2, "1.01.01" é 3. */
    public static int nivel(String codigo) {
        return (int) codigo.chars().filter(c -> c == '.').count() + 1;
    }
}
