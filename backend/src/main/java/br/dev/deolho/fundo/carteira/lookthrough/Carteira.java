package br.dev.deolho.fundo.carteira.lookthrough;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

/**
 * A carteira de um fundo numa competência, como o <i>look-through</i> a usa.
 *
 * @param documento identificação do documento de origem (o id no Fundos.NET, quando houver)
 * @param avisos    o que a leitura precisou ajustar ou omitir (CNPJ completado com zero, emissor pessoa física
 *                  omitido), para que nada seja corrigido em silêncio
 */
public record Carteira(
        String cnpj,
        YearMonth competencia,
        LocalDate geradoEm,
        BigDecimal patrimonioLiquido,
        String documento,
        List<Item> itens,
        List<String> avisos) {

    public Carteira {
        Objects.requireNonNull(cnpj);
        Objects.requireNonNull(competencia);
        Objects.requireNonNull(patrimonioLiquido);
        itens = List.copyOf(itens);
        avisos = List.copyOf(avisos);
    }

    /** Soma do que as posições declaradas acrescentam ao patrimônio ({@link Item#valorPatrimonial()}). */
    public BigDecimal saldo() {
        return itens.stream().map(Item::valorPatrimonial).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
