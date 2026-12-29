package br.dev.deolho.fundo;

import java.util.Optional;

/** Escopo das fontes de conciliação Kinea validadas; independente dos fundos descobertos/listados no catálogo. */
enum FundoConciliavel {
    KNCR11("16706958000132", "16.706.958/0001-32", "KINEA RENDIMENTOS IMOBILIARIOS", "kncr-por-codigo-v1"),
    KNSC11("35864448000138", "35.864.448/0001-38", "KINEA SECURITIES", "knsc-por-codigo-v1"),
    KNUQ11("42754362000118", "42.754.362/0001-18", "KINEA UNIQUE HY CDI", "knuq-por-codigo-v1");

    final String cnpj;
    final String cnpjFormatado;
    final String nomeListagem;
    final String regra;

    FundoConciliavel(String cnpj, String cnpjFormatado, String nomeListagem, String regra) {
        this.cnpj = cnpj;
        this.cnpjFormatado = cnpjFormatado;
        this.nomeListagem = nomeListagem;
        this.regra = regra;
    }

    static Optional<FundoConciliavel> peloTicker(String ticker) {
        for (var f : values()) if (f.name().equals(ticker)) return Optional.of(f);
        return Optional.empty();
    }

    static FundoConciliavel exigir(String ticker) {
        return peloTicker(ticker)
                .orElseThrow(() -> new IllegalArgumentException("Conciliação exige KNCR11, KNSC11 ou KNUQ11"));
    }
}
