CREATE TABLE radar_evento_fonte (
    documento_id bigint NOT NULL CHECK (documento_id > 0),
    sha256 char(64) NOT NULL CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    url text NOT NULL CHECK (
        url = 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=' || documento_id
    ),
    coletado_em timestamptz NOT NULL,
    arquivo bytea NOT NULL CHECK (octet_length(arquivo) BETWEEN 1 AND 16777216),
    PRIMARY KEY (documento_id, sha256)
);

CREATE TABLE radar_evento_credito (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    codigo text NOT NULL CHECK (codigo ~ '^([0-9]{2}[A-L][0-9]{7}|CRA[0-9A-Z]{8})$'),
    tipo text NOT NULL CHECK (tipo IN ('CRI','CRA')),
    cnpj_emissora varchar(14) NOT NULL CHECK (cnpj_emissora ~ '^[0-9]{14}$'),
    certificado text NOT NULL CHECK (btrim(certificado) <> ''),
    emissao text NOT NULL CHECK (emissao ~ '^[1-9][0-9]{0,29}$'),
    serie text NOT NULL CHECK (serie ~ '^[1-9][0-9]{0,29}$'),
    competencia_identidade date NOT NULL CHECK (extract(day FROM competencia_identidade) = 1),
    sha256_identidade char(64) NOT NULL CHECK (sha256_identidade ~ '^[0-9a-f]{64}$'),
    registro_geral integer NOT NULL CHECK (registro_geral >= 2),
    registro_classe integer NOT NULL CHECK (registro_classe >= 2),
    categoria_original text NOT NULL,
    data_original date NOT NULL,
    escopo_original text NOT NULL,
    UNIQUE (id, codigo),
    UNIQUE (codigo, tipo, cnpj_emissora, certificado, emissao, serie, categoria_original, data_original, escopo_original)
);
CREATE INDEX radar_evento_credito_codigo ON radar_evento_credito (codigo, id);

CREATE TABLE radar_evento_credito_versao (
    evento_id bigint NOT NULL,
    codigo text NOT NULL,
    versao integer NOT NULL CHECK (versao > 0),
    acao text NOT NULL CHECK (acao IN ('REGISTRO','RETIFICACAO','CANCELAMENTO')),
    categoria text NOT NULL CHECK (categoria IN (
        'ATRASO','WAIVER','RENEGOCIACAO','RECUPERACAO_JUDICIAL','RECUPERACAO_EXTRAJUDICIAL',
        'VENCIMENTO','VENCIMENTO_ANTECIPADO','PAGAMENTO','AMORTIZACAO','RESGATE'
    )),
    natureza text NOT NULL CHECK (natureza IN ('OCORRIDO','PREVISTO')),
    escopo text NOT NULL CHECK (escopo IN ('CLASSE','EMISSAO','LASTRO')),
    data_evento date NOT NULL,
    lastro text CHECK (lastro IS NULL OR length(btrim(lastro)) BETWEEN 1 AND 160),
    documento_id bigint NOT NULL,
    fonte_sha256 char(64) NOT NULL,
    pagina integer NOT NULL CHECK (pagina BETWEEN 1 AND 1000),
    trecho text NOT NULL CHECK (length(btrim(trecho)) BETWEEN 15 AND 350),
    registrado_em timestamptz NOT NULL,
    PRIMARY KEY (evento_id, versao),
    UNIQUE (codigo, documento_id, fonte_sha256, pagina, trecho),
    FOREIGN KEY (evento_id, codigo) REFERENCES radar_evento_credito(id, codigo),
    FOREIGN KEY (documento_id, fonte_sha256) REFERENCES radar_evento_fonte(documento_id, sha256),
    CHECK ((versao = 1) = (acao = 'REGISTRO'))
);
