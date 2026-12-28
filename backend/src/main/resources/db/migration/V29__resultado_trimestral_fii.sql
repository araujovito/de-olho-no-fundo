CREATE TABLE resultado_trimestral_fii (
    cnpj_classe varchar(14) NOT NULL,
    data_referencia date NOT NULL,
    versao integer NOT NULL,
    resultado_contabil_reais numeric,
    resultado_financeiro_reais numeric,
    financeiro_acumulado_reais numeric,
    parcela_rendimento_retido_reais numeric,
    rendimentos_declarados_reais numeric,
    rendimentos_pagos_antecipadamente_reais numeric,
    rendimento_liquido_a_pagar_reais numeric,
    fonte_url text NOT NULL,
    arquivo_csv text NOT NULL,
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    registro_csv integer NOT NULL CHECK (registro_csv >= 2),
    coletado_em timestamptz NOT NULL,
    PRIMARY KEY (cnpj_classe, data_referencia, versao),
    FOREIGN KEY (cnpj_classe, data_referencia, versao)
        REFERENCES informe_trimestral_fii(cnpj_classe, data_referencia, versao)
);
