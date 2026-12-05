-- O cadastro é do veículo. Quando a fonte distingue classe/subclasse,
-- o identificador da série preserva esse recorte e não mistura cotas.
CREATE TABLE fundo (
    cnpj varchar(14) PRIMARY KEY CHECK (cnpj ~ '^[0-9]{14}$'),
    nome text NOT NULL CHECK (btrim(nome) <> ''),
    categoria text NOT NULL,
    ticker text UNIQUE,
    fonte_url text NOT NULL,
    data_referencia date NOT NULL
);

CREATE TABLE cota_diaria (
    fundo_cnpj varchar(14) REFERENCES fundo(cnpj),
    identificador_serie text NOT NULL,
    data_referencia date NOT NULL,
    valor_cota numeric(24,10) CHECK (valor_cota >= 0),
    patrimonio_liquido numeric(24,2),
    numero_cotistas integer CHECK (numero_cotistas >= 0),
    fonte_url text NOT NULL,
    PRIMARY KEY (fundo_cnpj, identificador_serie, data_referencia)
);

-- Uma observação patrimonial mensal não vira uma cota diária artificial.
CREATE TABLE cota_mensal (
    fundo_cnpj varchar(14) REFERENCES fundo(cnpj),
    identificador_serie text NOT NULL,
    data_referencia date NOT NULL,
    valor_patrimonial_cota numeric(24,10) CHECK (valor_patrimonial_cota >= 0),
    patrimonio_liquido numeric(24,2),
    numero_cotistas integer CHECK (numero_cotistas >= 0),
    fonte_url text NOT NULL,
    PRIMARY KEY (fundo_cnpj, identificador_serie, data_referencia)
);

CREATE TABLE empresa (
    cnpj varchar(14) PRIMARY KEY CHECK (cnpj ~ '^[0-9]{14}$'),
    nome text NOT NULL,
    fonte_url text NOT NULL
);

-- Uma linha é uma posição identificada na publicação; emissor e devedor
-- são papéis distintos e podem não estar confirmados ou divulgados.
CREATE TABLE posicao_carteira (
    fundo_cnpj varchar(14) REFERENCES fundo(cnpj),
    identificador_serie text NOT NULL,
    competencia date NOT NULL CHECK (extract(day FROM competencia) = 1),
    fonte_url text NOT NULL,
    chave_posicao text NOT NULL,
    tipo_ativo text NOT NULL,
    nome_ativo text,
    emissor_cnpj varchar(14) REFERENCES empresa(cnpj),
    devedor_cnpj varchar(14) REFERENCES empresa(cnpj),
    valor_exposicao numeric(24,2),
    peso_percentual numeric(18,8),
    PRIMARY KEY (fundo_cnpj, identificador_serie, competencia, fonte_url, chave_posicao)
);

CREATE TABLE preco_mercado (
    fundo_cnpj varchar(14) REFERENCES fundo(cnpj),
    ticker text NOT NULL,
    data_pregao date NOT NULL,
    preco_fechamento numeric(24,10) NOT NULL CHECK (preco_fechamento > 0),
    fonte_url text NOT NULL,
    PRIMARY KEY (fundo_cnpj, ticker, data_pregao)
);

-- Posições pessoais não são persistidas no servidor nesta fase. Ao lançar
-- "Minha posição", preferir armazenamento local no navegador.
