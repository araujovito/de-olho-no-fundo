package br.dev.deolho.fundo.carteira.fii;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Uma linha da tabela de carteira do relatório gerencial que traz código de título. Linhas sem código (cotas de FII,
 * LCI, caixa) não entram na conciliação por código.
 *
 * @param ordem        número da linha impresso na tabela; único no relatório
 * @param codigo       código do título
 * @param devedor      devedor como a gestora escreve
 * @param indexador    indexador como a gestora escreve ("CDI+", "IPCA+")
 * @param valorMilhoes saldo em R$ milhões como impresso: a escala do número diz o arredondamento (61,8 → ±0,05)
 * @param origem       página e posição da linha no PDF
 */
public record LinhaRelatorio(
        int ordem, String codigo, String devedor, String indexador, BigDecimal valorMilhoes, String origem) {
    public LinhaRelatorio {
        if (!CodigoDoTitulo.valido(codigo)) throw new IllegalArgumentException("código fora do padrão: " + codigo);
        Objects.requireNonNull(devedor, "devedor");
        Objects.requireNonNull(indexador, "indexador");
        if (valorMilhoes == null || valorMilhoes.signum() < 0)
            throw new IllegalArgumentException("valor ausente ou negativo na linha " + ordem);
        Objects.requireNonNull(origem, "origem");
    }

    /** Meia unidade da última casa impressa: o erro que o arredondamento do relatório explica. */
    public BigDecimal arredondamento() {
        return BigDecimal.valueOf(5, Math.max(valorMilhoes.scale(), 0) + 1);
    }
}
