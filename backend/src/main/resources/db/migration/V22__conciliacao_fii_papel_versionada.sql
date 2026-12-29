-- Piloto auditável, sem publicação. Cada execução aceita tem uma cópia integral do resultado e sua proveniência.
-- O JSON fica em texto (não jsonb) para que conteudo_sha256 verifique exatamente os mesmos bytes UTF-8.
-- As FKs incluem a identidade e os hashes aceitos, não apenas IDs: uma posição de outra classe ou
-- um arquivo diferente não podem ser associados ao snapshot, inclusive por uma inserção SQL incorreta.
ALTER TABLE documento_fundosnet ADD CONSTRAINT documento_fundosnet_identidade_arquivo
    UNIQUE (id, cnpj_fundo, versao, arquivo_sha256);
ALTER TABLE informe_trimestral_fii ADD CONSTRAINT informe_trimestral_fii_identidade_arquivo
    UNIQUE (cnpj_classe, data_referencia, versao, arquivo_sha256, conteudo_sha256);

CREATE TABLE conciliacao_fii_papel_versao (
    id bigserial PRIMARY KEY,
    cnpj_classe varchar(14) NOT NULL CHECK (cnpj_classe = '16706958000132'), -- KNCR11, único piloto aceito
    data_referencia date NOT NULL CHECK (extract(month FROM data_referencia) IN (3,6,9,12) AND
        data_referencia = (date_trunc('month', data_referencia) + interval '1 month' - interval '1 day')::date),
    versao integer NOT NULL CHECK (versao > 0),
    regra text NOT NULL CHECK (btrim(regra) <> ''),
    versao_informe integer NOT NULL CHECK (versao_informe > 0),
    documento_relatorio bigint NOT NULL,
    versao_relatorio integer NOT NULL CHECK (versao_relatorio > 0),
    sha256_informe char(64) NOT NULL CHECK (sha256_informe ~ '^[0-9a-f]{64}$'),
    conteudo_informe_sha256 char(64) NOT NULL CHECK (conteudo_informe_sha256 ~ '^[0-9a-f]{64}$'),
    sha256_relatorio char(64) NOT NULL CHECK (sha256_relatorio ~ '^[0-9a-f]{64}$'),
    total_cri_informe_reais numeric NOT NULL CHECK (total_cri_informe_reais > 0),
    total_cri_relatorio_milhoes numeric NOT NULL CHECK (total_cri_relatorio_milhoes > 0),
    valor_informe_ligado_reais numeric NOT NULL CHECK (valor_informe_ligado_reais >= 0),
    fracao_informe_ligada numeric NOT NULL CHECK (fracao_informe_ligada BETWEEN 0 AND 1),
    lotes_sem_chave integer NOT NULL CHECK (lotes_sem_chave >= 0),
    lotes_sem_linha integer NOT NULL CHECK (lotes_sem_linha >= 0),
    linhas_agrupadas integer NOT NULL CHECK (linhas_agrupadas >= 0),
    resultado_json text NOT NULL CHECK (jsonb_typeof(resultado_json::jsonb) = 'object'),
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    importado_em timestamptz NOT NULL,
    -- Não há rota pública neste piloto. Exigir revisão e migração explícitas para liberar.
    apto_publicacao boolean NOT NULL DEFAULT false CHECK (NOT apto_publicacao),
    UNIQUE (cnpj_classe, data_referencia, versao),
    FOREIGN KEY (documento_relatorio, cnpj_classe, versao_relatorio, sha256_relatorio)
        REFERENCES documento_fundosnet(id, cnpj_fundo, versao, arquivo_sha256),
    FOREIGN KEY (cnpj_classe, data_referencia, versao_informe, sha256_informe, conteudo_informe_sha256)
        REFERENCES informe_trimestral_fii(cnpj_classe, data_referencia, versao, arquivo_sha256, conteudo_sha256),
    CHECK (valor_informe_ligado_reais <= total_cri_informe_reais)
);
