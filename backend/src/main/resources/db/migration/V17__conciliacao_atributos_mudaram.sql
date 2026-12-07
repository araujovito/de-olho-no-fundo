-- Continuidade do título de crédito entre trimestres (docs/conciliacao.md, "Atributos do título").
--
-- O identificador estável do crédito (emissor + vencimento + indexador) é inferência: a CDA não traz o código do
-- ativo. Quando o devedor estava ligado à mesma chave no trimestre anterior, mas a quantidade ou a taxa do título
-- mudou além da tolerância (Copagri, set/2026: quantidade 20.885 → 102.119, spread 6,5 → 13), o histórico não
-- confirma a continuidade: a concordância passa a ser ATRIBUTOS_MUDARAM e o motivo fica gravado para a API servir.
--
-- Não depende de V15 nem de V16: só mexe em conciliacao_par (V8). O CHECK de V8 foi criado sem nome; o nome gerado
-- pelo PostgreSQL é procurado no catálogo pela tabela e pela coluna, em vez de suposto.
DO $$
DECLARE
    nome text;
BEGIN
    SELECT c.conname INTO nome
    FROM pg_constraint c
    JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = ANY (c.conkey)
    WHERE c.conrelid = 'conciliacao_par'::regclass
      AND c.contype = 'c'
      AND a.attname = 'concordancia_historico'
      AND array_length(c.conkey, 1) = 1;
    IF nome IS NULL THEN
        RAISE EXCEPTION 'CHECK de conciliacao_par.concordancia_historico não encontrado';
    END IF;
    EXECUTE format('ALTER TABLE conciliacao_par DROP CONSTRAINT %I', nome);
END
$$;

ALTER TABLE conciliacao_par
    ADD CONSTRAINT conciliacao_par_concordancia_historico_valida
        CHECK (concordancia_historico IN ('CONFIRMA', 'SEM_HISTORICO', 'CONTRARIA', 'ATRIBUTOS_MUDARAM'));

-- O que mudou, de quanto para quanto, e o limite. Só existe em ATRIBUTOS_MUDARAM; as linhas já gravadas ficam nulas
-- (são de concordâncias que não têm motivo).
ALTER TABLE conciliacao_par ADD COLUMN motivo_historico text;

ALTER TABLE conciliacao_par
    ADD CONSTRAINT conciliacao_par_motivo_historico_so_com_atributos
        CHECK ((motivo_historico IS NOT NULL) = (concordancia_historico = 'ATRIBUTOS_MUDARAM')
            AND (motivo_historico IS NULL OR btrim(motivo_historico) <> ''));
