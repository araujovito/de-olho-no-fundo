-- A revisão é explícita e vinculada a uma observação exata. Revisões antigas
-- não tornam uma fonte ativa novamente nem descartam observações posteriores.
CREATE TABLE radar_fonte_zip_revisado (
    sha256 char(64) PRIMARY KEY CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    arquivo bytea NOT NULL CHECK (octet_length(arquivo) BETWEEN 1 AND 50000000)
);

ALTER TABLE radar_fonte_observacao ADD UNIQUE(id,tipo,competencia,sha_aceito);

CREATE TABLE radar_fonte_revisao (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tipo text NOT NULL CHECK (tipo IN ('CRI','CRA')),
    competencia date NOT NULL CHECK (extract(day FROM competencia)=1),
    observacao_id bigint NOT NULL,
    acao text NOT NULL CHECK (acao IN ('REVALIDAR','SUBSTITUIR')),
    sha_anterior char(64) NOT NULL CHECK (sha_anterior ~ '^[0-9a-f]{64}$'),
    sha_novo char(64) NOT NULL REFERENCES radar_fonte_zip_revisado(sha256),
    recorte_anterior char(64) NOT NULL CHECK (recorte_anterior ~ '^[0-9a-f]{64}$'),
    recorte_novo char(64) NOT NULL CHECK (recorte_novo ~ '^[0-9a-f]{64}$'),
    fonte_url text NOT NULL,
    coletado_em timestamptz NOT NULL,
    revisado_em timestamptz NOT NULL DEFAULT clock_timestamp(),
    parecer text NOT NULL CHECK (length(btrim(parecer)) BETWEEN 15 AND 1000),
    -- Arquivo lógico do lote anterior, com ordinais e valores originais. A
    -- versão anterior do ZIP só existe se ela própria já tiver sido revisada.
    lote_anterior jsonb,
    UNIQUE(tipo,competencia,observacao_id),
    FOREIGN KEY(observacao_id,tipo,competencia,sha_anterior)
        REFERENCES radar_fonte_observacao(id,tipo,competencia,sha_aceito),
    CHECK (
        (acao='REVALIDAR' AND sha_anterior=sha_novo AND recorte_anterior=recorte_novo
            AND lote_anterior IS NULL)
        OR (acao='SUBSTITUIR' AND sha_anterior<>sha_novo AND lote_anterior IS NOT NULL
            AND jsonb_typeof(lote_anterior)='object')
    )
);
CREATE INDEX radar_fonte_revisao_periodo ON radar_fonte_revisao(tipo,competencia,sha_novo,observacao_id DESC);
CREATE INDEX radar_fonte_observacao_ordem ON radar_fonte_observacao(tipo,competencia,id DESC);

-- Prova revisada não é sobrescrita por uma operação comum. O papel de banco
-- administrador continua responsável por backups, acesso e retenção.
CREATE FUNCTION radar_fonte_revisao_imutavel() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Prova de revisão de fonte é imutável';
END;
$$;
CREATE TRIGGER radar_revisao_imutavel BEFORE UPDATE OR DELETE ON radar_fonte_revisao
    FOR EACH ROW EXECUTE FUNCTION radar_fonte_revisao_imutavel();
CREATE TRIGGER radar_zip_revisado_imutavel BEFORE UPDATE OR DELETE ON radar_fonte_zip_revisado
    FOR EACH ROW EXECUTE FUNCTION radar_fonte_revisao_imutavel();
