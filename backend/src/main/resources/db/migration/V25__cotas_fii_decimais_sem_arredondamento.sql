-- A CVM declara cotas fracionárias no HCTR11. Guardar o número decimal exato, sem arredondamento.
-- Preservar o contrato histórico RURA11 (inteiro, no intervalo bigint) e não alterar informe_mensal_fiagro.
ALTER TABLE informe_mensal_fii ALTER COLUMN cotas_emitidas TYPE numeric USING cotas_emitidas::numeric;
ALTER TABLE informe_mensal_fii ADD CONSTRAINT cotas_rura_fii_inteiras
    CHECK (cnpj_classe <> '42479593000160' OR
           (cotas_emitidas = trunc(cotas_emitidas) AND cotas_emitidas <= 9223372036854775807));
