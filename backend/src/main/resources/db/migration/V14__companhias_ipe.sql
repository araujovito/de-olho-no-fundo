-- Fatos relevantes e comunicados ao mercado das companhias do universo, pelo IPE da CVM (docs/companhias.md).
--
-- Um documento como a CVM o lista: datas, categoria, tipo, espécie, assunto e link, sem resumo nem interpretação.
-- A chave é o link: o protocolo de entrega pode reunir mais de um documento. O arquivo anual traz só a versão mais
-- recente de cada documento; uma reapresentação vem com outro link e entra ao lado da anterior.
--
-- data_referencia é a que a companhia informou (há anos como 3024 nos arquivos); a data registrada pela CVM é
-- data_entrega, e a API ordena por ela.
CREATE TABLE ipe_documento (
    link_documento text PRIMARY KEY CHECK (link_documento ~ '^https://'),
    cnpj varchar(14) NOT NULL REFERENCES companhia(cnpj),
    codigo_cvm text NOT NULL,
    denominacao_informada text NOT NULL,
    data_referencia date NOT NULL,
    data_entrega date NOT NULL,
    categoria text NOT NULL CHECK (categoria IN ('Fato Relevante', 'Comunicado ao Mercado')),
    tipo text,
    especie text,
    assunto text,
    tipo_apresentacao text NOT NULL,
    protocolo_entrega text NOT NULL CHECK (btrim(protocolo_entrega) <> ''),
    versao integer NOT NULL CHECK (versao > 0),
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    fonte_url text NOT NULL,
    arquivo_csv text NOT NULL,
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL
);

CREATE INDEX ipe_documento_recentes ON ipe_documento (cnpj, data_entrega DESC, protocolo_entrega DESC);
