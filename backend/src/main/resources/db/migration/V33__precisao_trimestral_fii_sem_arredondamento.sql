-- A CVM contém valores e quantidades com mais casas do que as escalas originais.
-- Não inferir/corrigir valores antigos arredondados: reparo explícito requer ZIP original e prova da diferença.
ALTER TABLE ativo_trimestral_fii ALTER COLUMN quantidade TYPE numeric USING quantidade::numeric;
ALTER TABLE ativo_trimestral_fii ALTER COLUMN valor TYPE numeric USING valor::numeric;
ALTER TABLE informe_trimestral_fii ALTER COLUMN valor_total TYPE numeric USING valor_total::numeric;

CREATE TABLE reparo_precisao_fii (
    cnpj_classe varchar(14) NOT NULL,
    data_referencia date NOT NULL,
    versao integer NOT NULL,
    arquivo_sha256 char(64) NOT NULL,
    conteudo_sha256 char(64) NOT NULL,
    total_anterior numeric NOT NULL,
    total_exato numeric NOT NULL,
    ajustes jsonb NOT NULL CHECK (jsonb_typeof(ajustes) = 'array' AND jsonb_array_length(ajustes) > 0),
    reparado_em timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (cnpj_classe, data_referencia, versao),
    FOREIGN KEY (cnpj_classe,data_referencia,versao,arquivo_sha256,conteudo_sha256)
        REFERENCES informe_trimestral_fii(cnpj_classe,data_referencia,versao,arquivo_sha256,conteudo_sha256)
);
