-- Lote mensal integral do cadastro de CRI, separado dos informes de posição dos FIIs.
-- Um lote imutável por competência; substituições/retificações de lote exigem revisão explícita futura.
CREATE TABLE radar_cri_lote (
    competencia date PRIMARY KEY CHECK (extract(day FROM competencia) = 1),
    fonte_url text NOT NULL,
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL,
    emissoes integer NOT NULL CHECK (emissoes > 0),
    classes integer NOT NULL CHECK (classes > 0)
);

CREATE TABLE radar_cri_emissao (
    competencia date NOT NULL REFERENCES radar_cri_lote,
    cnpj_emissora varchar(14) NOT NULL CHECK (cnpj_emissora ~ '^[0-9]{14}$'),
    certificado text NOT NULL CHECK (btrim(certificado) <> ''),
    versao integer NOT NULL CHECK (versao > 0),
    data_entrega date NOT NULL,
    emissao text,
    registro_geral integer NOT NULL CHECK (registro_geral >= 2),
    registro_ativo_passivo integer CHECK (registro_ativo_passivo >= 2),
    registro_creditos integer CHECK (registro_creditos >= 2),
    creditos numeric,
    creditos_a_vencer_sem_atraso numeric,
    creditos_a_vencer_com_atraso numeric,
    creditos_vencidos numeric,
    reducao_valor_recuperacao numeric,
    parcelas_atraso numeric,
    nao_pagos numeric,
    PRIMARY KEY (competencia, cnpj_emissora, certificado)
);

CREATE TABLE radar_cri_classe (
    competencia date NOT NULL,
    cnpj_emissora varchar(14) NOT NULL,
    certificado text NOT NULL,
    registro_classe integer NOT NULL CHECK (registro_classe >= 2),
    codigo_cetip text,
    codigo_isin text,
    serie text,
    classe text,
    situacao text,
    PRIMARY KEY (competencia, registro_classe),
    FOREIGN KEY (competencia, cnpj_emissora, certificado) REFERENCES radar_cri_emissao
);
CREATE INDEX radar_cri_classe_codigo ON radar_cri_classe (competencia, codigo_cetip);
