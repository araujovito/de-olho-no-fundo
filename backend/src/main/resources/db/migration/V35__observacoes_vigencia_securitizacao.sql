-- Lotes novos preservam o hash semântico; os antigos não ganham uma prova retroativa.
ALTER TABLE radar_cri_lote ADD COLUMN sha_recorte char(64) CHECK (sha_recorte ~ '^[0-9a-f]{64}$');
ALTER TABLE radar_cra_lote ADD COLUMN sha_recorte char(64) CHECK (sha_recorte ~ '^[0-9a-f]{64}$');

-- Evidência append-only, independente da transação de importação recusada.
-- Sem FK ao lote em uso: observação precisa sobreviver rollback sem esperar a trava do lote.
CREATE TABLE radar_fonte_observacao (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tipo text NOT NULL CHECK (tipo IN ('CRI','CRA')),
    competencia date NOT NULL CHECK (extract(day FROM competencia)=1),
    sha_aceito char(64) NOT NULL CHECK (sha_aceito ~ '^[0-9a-f]{64}$'),
    sha_observado char(64) NOT NULL CHECK (sha_observado ~ '^[0-9a-f]{64}$' AND sha_observado<>sha_aceito),
    coletado_em timestamptz NOT NULL,
    fonte_url text NOT NULL,
    estado text NOT NULL CHECK (estado IN ('RECORTE_IDENTICO','RECORTE_DIVERGENTE','PENDENTE_LEITURA')),
    sha_recorte_aceito char(64) CHECK (sha_recorte_aceito ~ '^[0-9a-f]{64}$'),
    sha_recorte_observado char(64) CHECK (sha_recorte_observado ~ '^[0-9a-f]{64}$'),
    CHECK ((estado='PENDENTE_LEITURA' AND sha_recorte_observado IS NULL)
        OR (estado='RECORTE_IDENTICO' AND sha_recorte_aceito IS NOT NULL
            AND sha_recorte_observado IS NOT NULL AND sha_recorte_aceito=sha_recorte_observado)
        OR (estado='RECORTE_DIVERGENTE' AND sha_recorte_aceito IS NOT NULL
            AND sha_recorte_observado IS NOT NULL AND sha_recorte_aceito<>sha_recorte_observado))
);
CREATE INDEX radar_fonte_observacao_periodo ON radar_fonte_observacao(tipo,competencia,estado);
