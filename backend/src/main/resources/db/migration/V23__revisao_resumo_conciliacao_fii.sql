-- O snapshot cru segue SEMPRE não publicável. Revisão explícita autoriza apenas o resumo sanitizado.
ALTER TABLE conciliacao_fii_papel_versao DROP CONSTRAINT conciliacao_fii_papel_versao_cnpj_classe_check;
ALTER TABLE conciliacao_fii_papel_versao ADD CONSTRAINT conciliacao_fii_papel_classes_validadas
    CHECK (cnpj_classe IN ('16706958000132','35864448000138'));
ALTER TABLE conciliacao_fii_papel_versao ADD CONSTRAINT conciliacao_fii_papel_identidade_revisao
    UNIQUE (id,conteudo_sha256,sha256_informe,sha256_relatorio);

CREATE TABLE conciliacao_fii_papel_revisao_resumo (
    snapshot_id bigint PRIMARY KEY,
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    sha256_informe char(64) NOT NULL CHECK (sha256_informe ~ '^[0-9a-f]{64}$'),
    sha256_relatorio char(64) NOT NULL CHECK (sha256_relatorio ~ '^[0-9a-f]{64}$'),
    escopo text NOT NULL CHECK (escopo = 'RESUMO_COBERTURA_SEM_DEVEDOR_V1'),
    parecer text NOT NULL CHECK (length(btrim(parecer)) BETWEEN 20 AND 2000),
    revisado_em timestamptz NOT NULL,
    revogado_em timestamptz,
    CHECK (revogado_em IS NULL OR revogado_em >= revisado_em),
    FOREIGN KEY (snapshot_id,conteudo_sha256,sha256_informe,sha256_relatorio)
        REFERENCES conciliacao_fii_papel_versao(id,conteudo_sha256,sha256_informe,sha256_relatorio)
);
