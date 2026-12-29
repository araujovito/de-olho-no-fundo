CREATE TABLE conciliacao_pcip_snapshot (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    regra text NOT NULL DEFAULT 'pcip-codigo-chave-classe-mtm-v2'
        CHECK (regra = 'pcip-codigo-chave-classe-mtm-v2'),
    cnpj_classe varchar(14) NOT NULL DEFAULT '28729197000113' CHECK (cnpj_classe = '28729197000113'),
    data_referencia date NOT NULL CHECK (extract(month FROM data_referencia) IN (3,6,9,12) AND
        data_referencia = (date_trunc('month', data_referencia) + interval '1 month' - interval '1 day')::date),
    competencia_cri date NOT NULL REFERENCES radar_cri_lote(competencia)
        CHECK (competencia_cri = date_trunc('month', data_referencia)::date),
    versao_informe integer NOT NULL,
    sha256_informe char(64) NOT NULL,
    conteudo_informe_sha256 char(64) NOT NULL,
    documento_relatorio bigint NOT NULL,
    versao_relatorio integer NOT NULL,
    sha256_relatorio char(64) NOT NULL,
    sha256_cri char(64) NOT NULL CHECK (sha256_cri ~ '^[0-9a-f]{64}$'),
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    resultado_json text NOT NULL CHECK (jsonb_typeof(resultado_json::jsonb) = 'object'),
    importado_em timestamptz NOT NULL,
    invalidado_em timestamptz,
    UNIQUE (data_referencia, conteudo_sha256),
    UNIQUE (id, conteudo_sha256),
    FOREIGN KEY (cnpj_classe,data_referencia,versao_informe,sha256_informe,conteudo_informe_sha256)
        REFERENCES informe_trimestral_fii(cnpj_classe,data_referencia,versao,arquivo_sha256,conteudo_sha256),
    FOREIGN KEY (documento_relatorio,cnpj_classe,versao_relatorio,sha256_relatorio)
        REFERENCES documento_fundosnet(id,cnpj_fundo,versao,arquivo_sha256)
);

CREATE INDEX conciliacao_pcip_snapshot_periodo ON conciliacao_pcip_snapshot (data_referencia, id DESC);

CREATE TABLE conciliacao_pcip_revisao (
    snapshot_id bigint PRIMARY KEY,
    conteudo_sha256 char(64) NOT NULL,
    parecer text NOT NULL CHECK (length(btrim(parecer)) BETWEEN 20 AND 2000),
    revisado_em timestamptz NOT NULL,
    revogado_em timestamptz CHECK (revogado_em >= revisado_em),
    FOREIGN KEY (snapshot_id,conteudo_sha256) REFERENCES conciliacao_pcip_snapshot(id,conteudo_sha256)
);
