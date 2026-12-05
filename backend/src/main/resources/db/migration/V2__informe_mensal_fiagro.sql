CREATE TABLE informe_mensal_fiagro (
    cnpj_classe varchar(14) NOT NULL REFERENCES fundo(cnpj),
    competencia date NOT NULL CHECK (extract(day FROM competencia) = 1),
    versao integer NOT NULL CHECK (versao > 0),
    data_entrega date NOT NULL CHECK (data_entrega >= competencia),
    isin_informado text,
    patrimonio_liquido numeric(24,2) NOT NULL,
    valor_patrimonial_cota numeric(24,10) NOT NULL CHECK (valor_patrimonial_cota >= 0),
    numero_cotistas integer NOT NULL CHECK (numero_cotistas >= 0),
    cotas_emitidas bigint NOT NULL CHECK (cotas_emitidas >= 0),
    fonte_url text NOT NULL,
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL,
    PRIMARY KEY (cnpj_classe, competencia, versao)
);
