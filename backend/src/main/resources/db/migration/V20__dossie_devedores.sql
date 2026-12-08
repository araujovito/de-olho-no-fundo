-- Dossiê de devedores (docs/matriz-exposicao.md): identidade do devedor como os documentos do fundo o descrevem,
-- atributos só quando um documento os declara (com o id do documento), eventos de crédito com o trecho literal e a
-- data-base, e as divergências entre fontes, guardadas sem resolver.
--
-- A identidade, as linhas, os atributos e as divergências são o retrato do inventário mais recente: a importação de
-- um inventário novo substitui o retrato do devedor. Os eventos e os trechos citados não são apagados: reimportar
-- não duplica (a chave natural é devedor + documento + tipo + código + trecho), e um documento novo acrescenta.

-- Os arquivos lidos (inventário, levantamento de documentos, classificação dos trechos), com o SHA-256.
CREATE TABLE devedor_importacao (
    id bigserial PRIMARY KEY,
    arquivo text NOT NULL CHECK (btrim(arquivo) <> ''),
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    gerado_em text,
    importado_em timestamptz NOT NULL,
    UNIQUE (arquivo, arquivo_sha256)
);

CREATE TABLE devedor (
    chave text PRIMARY KEY CHECK (chave ~ '^[a-z0-9]{1,200}$'),
    nome text NOT NULL CHECK (btrim(nome) <> ''),
    tipo text NOT NULL CHECK (tipo IN ('PJ', 'cooperativa', 'fundo', 'pessoa física', 'indeterminado')),
    -- de onde sai o tipo, como o inventário escreve (DF, carta)
    tipo_base text,
    competencia date NOT NULL CHECK (extract(day FROM competencia) = 1),
    busca_fundosnet text NOT NULL
        CHECK (busca_fundosnet IN ('localizado', 'não localizado', 'não pesquisado', 'fora do escopo')),
    busca_nota text,
    importacao_id bigint NOT NULL REFERENCES devedor_importacao(id),
    atualizado_em timestamptz NOT NULL
);

-- Linhas da tabela da carta, como impressas, com documento e página.
CREATE TABLE devedor_linha (
    chave text NOT NULL REFERENCES devedor(chave) ON DELETE CASCADE,
    ordem integer NOT NULL CHECK (ordem > 0),
    valor_milhoes numeric(14,2),
    valor_impresso text,
    percentual_pl numeric(8,2),
    percentual_pl_impresso text,
    taxa text,
    instrumento text,
    garantia text,
    setor text,
    regiao text,
    documento_id bigint NOT NULL,
    pagina integer CHECK (pagina IS NULL OR pagina > 0),
    PRIMARY KEY (chave, ordem)
);

-- UF, região impressa, setor e cultura, só quando um documento os declara.
CREATE TABLE devedor_atributo (
    chave text NOT NULL REFERENCES devedor(chave) ON DELETE CASCADE,
    atributo text NOT NULL CHECK (atributo IN ('uf', 'regiao', 'setor', 'cultura')),
    valor text NOT NULL CHECK (btrim(valor) <> ''),
    impresso text NOT NULL,
    documento_id bigint NOT NULL,
    pagina integer,
    no_xml text,
    observacao text,
    PRIMARY KEY (chave, atributo, valor)
);

-- O nome do devedor em cada fonte (carta, DF), e as emissões como listadas no Fundos.NET.
CREATE TABLE devedor_nome (
    chave text NOT NULL REFERENCES devedor(chave) ON DELETE CASCADE,
    ordem integer NOT NULL,
    nome text NOT NULL,
    origem text NOT NULL,
    documento_id bigint,
    pagina integer,
    PRIMARY KEY (chave, ordem)
);

CREATE TABLE devedor_emissao (
    chave text NOT NULL REFERENCES devedor(chave) ON DELETE CASCADE,
    id_fundo bigint NOT NULL,
    descricao text NOT NULL,
    PRIMARY KEY (chave, id_fundo)
);

CREATE TABLE devedor_codigo (
    chave text NOT NULL REFERENCES devedor(chave) ON DELETE CASCADE,
    codigo text NOT NULL,
    PRIMARY KEY (chave, codigo)
);

-- Securitizadora segundo cada fonte; DF e CDA divergem em alguns títulos, e as duas ficam.
CREATE TABLE devedor_securitizadora (
    chave text NOT NULL REFERENCES devedor(chave) ON DELETE CASCADE,
    ordem integer NOT NULL,
    origem text NOT NULL,
    codigo text,
    nome text NOT NULL,
    cnpj text,
    documento_id bigint NOT NULL,
    pagina integer,
    no_xml text,
    PRIMARY KEY (chave, ordem)
);

-- Inconsistências entre fontes registradas no inventário; fontes = [{documentoId, pagina|noXml}].
CREATE TABLE devedor_divergencia (
    chave text NOT NULL REFERENCES devedor(chave) ON DELETE CASCADE,
    ordem integer NOT NULL,
    tipo text NOT NULL,
    texto text NOT NULL,
    fontes jsonb NOT NULL,
    PRIMARY KEY (chave, ordem)
);

-- Eventos de crédito. "data_base" ordena a linha do tempo (competência no Informe Mensal; data do fato quando o
-- trecho a diz; senão a entrega). "informe" guarda os campos do Informe Mensal quando o evento vem dele.
CREATE TABLE devedor_evento (
    id bigserial PRIMARY KEY,
    chave text NOT NULL REFERENCES devedor(chave) ON DELETE CASCADE,
    codigo text,
    tipo text NOT NULL CHECK (tipo IN ('em_atraso', 'nao_pagamento', 'vencimento_antecipado', 'resgate_antecipado',
        'renegociacao', 'waiver', 'recuperacao_judicial', 'adimplente_informado')),
    data_fato date,
    data_documento date,
    data_base date NOT NULL,
    documento_id bigint NOT NULL,
    rotulo_documento text NOT NULL,
    link text CHECK (link IS NULL OR link ~ '^https?://'),
    trecho text NOT NULL CHECK (btrim(trecho) <> ''),
    observacao text,
    informe jsonb,
    importacao_id bigint NOT NULL REFERENCES devedor_importacao(id),
    gravado_em timestamptz NOT NULL
);

CREATE UNIQUE INDEX devedor_evento_natural
    ON devedor_evento (chave, documento_id, tipo, coalesce(codigo, ''), md5(trecho));

-- Trechos lidos que não sustentam evento (pauta de assembleia, anuência de imóvel), com o motivo.
CREATE TABLE devedor_citado (
    id bigserial PRIMARY KEY,
    chave text NOT NULL REFERENCES devedor(chave) ON DELETE CASCADE,
    documento_id bigint NOT NULL,
    rotulo_documento text NOT NULL,
    data_documento date,
    link text,
    trecho text NOT NULL,
    motivo text NOT NULL,
    gravado_em timestamptz NOT NULL
);

CREATE UNIQUE INDEX devedor_citado_natural ON devedor_citado (chave, documento_id, md5(trecho));
