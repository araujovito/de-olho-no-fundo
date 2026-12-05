-- Os resultados antigos ficam guardados para auditoria, mas não são servidos:
-- o leitor anterior descartava o marcador de confidencialidade. Recalcular para republicar.
ALTER TABLE lookthrough_versao ADD COLUMN apto_publicacao boolean NOT NULL DEFAULT false;

ALTER TABLE lookthrough_nao_detalhada
    DROP CONSTRAINT lookthrough_nao_detalhada_caminho_check,
    DROP CONSTRAINT lookthrough_nao_detalhada_nivel_check,
    DROP CONSTRAINT lookthrough_nao_detalhada_motivo_check,
    ADD CONSTRAINT lookthrough_nao_detalhada_caminho_check
        CHECK (jsonb_typeof(caminho) = 'array' AND jsonb_array_length(caminho) = nivel),
    ADD CONSTRAINT lookthrough_nao_detalhada_nivel_check
        CHECK (nivel > 0 OR (nivel = 0 AND motivo = 'POSICOES_RESTRITAS')),
    ADD CONSTRAINT lookthrough_nao_detalhada_motivo_check
        CHECK (motivo IN ('CARTEIRA_NAO_DIVULGADA', 'NAO_COLETADO', 'CDA_ILEGIVEL', 'PL_INCOERENTE',
            'CICLO', 'LIMITE_DE_NIVEIS', 'ITEM_NAO_CLASSIFICADO', 'DIFERENCA_SALDO_PL', 'POSICOES_RESTRITAS'));
