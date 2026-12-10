-- Motor da holding (docs/itausa-motor.md, fases I3 e I4 do roteiro da Itaúsa): os números lidos de cada documento
-- (insumos), as regras de autoverificação que a importação conferiu e a soma das partes publicada pela holding.
--
-- As conciliações (participação, equivalência, proventos) não são gravadas prontas: a API as recalcula dos insumos
-- pelas regras puras do pacote holding a cada consulta. Assim uma mudança de regra não deixa estado velho no banco,
-- e o que está gravado é só o que os documentos dizem, com a origem de cada número.
--
-- Uma importação é identificada pela holding, pelo período e pela impressão digital dos insumos (SHA-256 do conteúdo
-- serializado): reimportar os mesmos documentos não grava nada; um documento reapresentado gera uma importação nova,
-- e a anterior fica como histórico. A API usa a mais recente.
CREATE TABLE holding_importacao (
    id bigserial PRIMARY KEY,
    cnpj_holding char(14) NOT NULL CHECK (cnpj_holding ~ '^[0-9]{14}$'),
    periodo date NOT NULL,
    impressao char(64) NOT NULL CHECK (impressao ~ '^[0-9a-f]{64}$'),
    importado_em timestamptz NOT NULL,
    UNIQUE (cnpj_holding, periodo, impressao)
);

-- O resultado de cada regra conferida. Uma importação só é gravada com todas as regras bloqueantes aprovadas; as
-- informativas reprovadas ficam aqui como divergência entre documentos, sem esconder nem corrigir.
CREATE TABLE holding_verificacao (
    importacao_id bigint NOT NULL REFERENCES holding_importacao (id) ON DELETE CASCADE,
    ordem integer NOT NULL,
    regra text NOT NULL CHECK (btrim(regra) <> ''),
    gravidade text NOT NULL CHECK (gravidade IN ('bloqueante', 'informativa')),
    aprovada boolean NOT NULL,
    detalhe text NOT NULL,
    PRIMARY KEY (importacao_id, ordem),
    CHECK (gravidade = 'informativa' OR aprovada)
);

-- Um número (ou um trecho, nas causas declaradas) com a origem: arquivo e linha do CSV, ou página do PDF; versão,
-- ID e entrega do documento; SHA-256 do arquivo lido; link. Ausente não vira zero: sem valor, o estado diz por quê.
CREATE TABLE holding_insumo (
    importacao_id bigint NOT NULL REFERENCES holding_importacao (id) ON DELETE CASCADE,
    ordem integer NOT NULL,
    tipo text NOT NULL CHECK (tipo ~ '^[a-z]+(-[a-z]+)*$'),
    investida text CHECK (investida ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    data date,
    valor numeric,
    unidade text NOT NULL CHECK (btrim(unidade) <> ''),
    estado text NOT NULL CHECK (estado IN ('informado', 'calculado', 'nao-se-aplica', 'nao-localizado')),
    motivo text,
    texto text,
    arquivo text,
    linha integer CHECK (linha > 0),
    pagina integer CHECK (pagina > 0),
    versao integer CHECK (versao > 0),
    documento text,
    entregue_em date,
    sha256 char(64) CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    url text CHECK (url ~ '^https?://'),
    rotulo text,
    PRIMARY KEY (importacao_id, ordem),
    CHECK ((estado IN ('informado', 'calculado')) = (valor IS NOT NULL)),
    CHECK (estado <> 'informado' OR rotulo IS NOT NULL)
);

-- Linhas do quadro de soma das partes publicado pela holding, por data do quadro. "data_base" é a data do valor de
-- cada linha dentro do quadro (as listadas pela cotação do dia, os demais pelo balanço do mês anterior).
CREATE TABLE holding_soma_partes (
    importacao_id bigint NOT NULL REFERENCES holding_importacao (id) ON DELETE CASCADE,
    data date NOT NULL,
    ordem integer NOT NULL CHECK (ordem > 0),
    tipo text NOT NULL CHECK (tipo IN ('investida', 'ajuste', 'valor-liquido-publicado', 'valor-mercado-holding',
                                       'desconto-publicado')),
    investida text CHECK (investida ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    rotulo text NOT NULL CHECK (btrim(rotulo) <> ''),
    metodo text NOT NULL,
    data_base date,
    participacao numeric,
    valor numeric NOT NULL,
    unidade text NOT NULL,
    nota text,
    arquivo text,
    pagina integer CHECK (pagina > 0),
    versao integer CHECK (versao > 0),
    documento text,
    entregue_em date,
    sha256 char(64) CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    url text NOT NULL CHECK (url ~ '^https?://'),
    rotulo_fonte text NOT NULL,
    PRIMARY KEY (importacao_id, data, ordem),
    CHECK ((tipo = 'investida') = (investida IS NOT NULL))
);

CREATE INDEX holding_importacao_recente ON holding_importacao (cnpj_holding, periodo, importado_em DESC);
