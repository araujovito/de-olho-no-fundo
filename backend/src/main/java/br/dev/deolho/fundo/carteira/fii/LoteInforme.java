package br.dev.deolho.fundo.carteira.fii;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Uma linha do arquivo de ativos do informe trimestral de FII da CVM ({@code inf_trimestral_fii_ativo}). O mesmo
 * código pode aparecer em várias linhas (lotes comprados em momentos diferentes, ou tranches de mesmo código).
 *
 * @param codigo     código do título, tirado do campo Emissor ({@link CodigoDoTitulo#extrair})
 * @param emissor    o campo Emissor como veio, com a securitizadora e às vezes uma observação ("(COMPROMISSADA)")
 * @param quantidade quantidade de títulos declarada
 * @param valorReais valor declarado, em reais
 * @param origem     onde a linha está (arquivo e número da linha); identifica o lote e precisa ser único
 */
public record LoteInforme(String codigo, String emissor, long quantidade, BigDecimal valorReais, String origem) {
    public LoteInforme {
        if (!CodigoDoTitulo.valido(codigo)) throw new IllegalArgumentException("código fora do padrão: " + codigo);
        Objects.requireNonNull(emissor, "emissor");
        if (quantidade < 0) throw new IllegalArgumentException("quantidade negativa em " + origem);
        if (valorReais == null || valorReais.signum() < 0)
            throw new IllegalArgumentException("valor ausente ou negativo em " + origem);
        if (origem == null || origem.isBlank()) throw new IllegalArgumentException("lote sem origem");
    }

    /** O valor em R$ milhões, sem arredondar. */
    public BigDecimal valorMilhoes() {
        return valorReais.movePointLeft(6);
    }

    /** Se o emissor marca uma operação compromissada lastreada no título (o relatório a trata como caixa). */
    public boolean compromissada() {
        return emissor.toUpperCase(java.util.Locale.ROOT).contains("COMPROMISSADA");
    }
}
