-- Alertas de documento novo que cita um código vigiado (docs/alertas.md).
--
-- Duas tabelas, porque a deduplicação tem duas partes:
--   alerta_documento: cada documento do Fundos.NET baixado para verificação, uma vez só (o id é o do Fundos.NET;
--     uma reapresentação ganha id novo lá). Guarda o texto extraído, não o arquivo: é o cache que permite procurar
--     um código que entrou na lista depois sem baixar o documento de novo. O texto não é servido pela API.
--   alerta_verificacao: um par (documento, código) por verificação, com ou sem ocorrência. A chave primária é a
--     regra "um documento já verificado não é alertado de novo": reexecutar não insere nada.
CREATE TABLE alerta_documento (
    documento_id bigint PRIMARY KEY CHECK (documento_id > 0),
    -- de onde a listagem veio: 'fundo:<cnpj>', 'emissora:<cnpj>' ou 'certificado:<id interno do Fundos.NET>'
    origem text NOT NULL CHECK (origem ~ '^(fundo|emissora|certificado):[0-9]+$'),
    -- CNPJ do fundo ou da emissora a que a origem pertence
    cnpj varchar(14) NOT NULL CHECK (cnpj ~ '^[0-9]{14}$'),
    descricao_origem text,
    categoria text NOT NULL CHECK (btrim(categoria) <> ''),
    tipo text NOT NULL CHECK (tipo = btrim(tipo)),
    data_referencia_texto text,
    data_entrega timestamptz NOT NULL,
    versao integer NOT NULL CHECK (versao > 0),
    -- AC ativo, IC inativo (versão substituída), CC cancelado; atualizado a cada listagem, sem novo download
    status text NOT NULL CHECK (btrim(status) <> ''),
    status_conferido_em timestamptz NOT NULL,
    fonte_url text NOT NULL CHECK (fonte_url ~ '^https?://'),
    formato text NOT NULL CHECK (formato IN ('PDF', 'XML')),
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    tamanho_bytes integer NOT NULL CHECK (tamanho_bytes > 0),
    texto text NOT NULL,
    baixado_em timestamptz NOT NULL
);

CREATE TABLE alerta_verificacao (
    documento_id bigint NOT NULL REFERENCES alerta_documento(documento_id),
    codigo text NOT NULL CHECK (codigo ~ '^[A-Z0-9]{6,20}$'),
    ocorrencias integer NOT NULL CHECK (ocorrencias >= 0),
    -- trecho literal em volta da primeira ocorrência; nulo quando o código não aparece
    trecho text CHECK (trecho IS NULL OR char_length(trecho) <= 400),
    verificado_em timestamptz NOT NULL,
    PRIMARY KEY (documento_id, codigo),
    CHECK ((ocorrencias = 0) = (trecho IS NULL))
);

-- A API lista só os pares com ocorrência, do documento entregue mais recentemente para o mais antigo
CREATE INDEX alerta_verificacao_com_ocorrencia ON alerta_verificacao (codigo) WHERE ocorrencias > 0;
CREATE INDEX alerta_documento_por_entrega ON alerta_documento (data_entrega DESC, documento_id DESC);
