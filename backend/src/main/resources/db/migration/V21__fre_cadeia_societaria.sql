-- Cadeia societária pelo Formulário de Referência (FRE) da CVM: fase I1 de docs/ROTEIRO-itausa.md, docs/itausa-fre.md.
--
-- Mesmos princípios da camada larga (V11): cada linha com a URL do ZIP da CVM, o CSV e a linha de onde saiu, o
-- SHA-256 do ZIP aceito na primeira coleta e a data dessa coleta. Cada versão entra ao lado da anterior; nada é
-- sobrescrito. As tabelas não apontam para companhia(cnpj): a camada funda Itaúsa inclui companhias fora do universo
-- de bolsa (Aegea, de balcão; NTS, de categoria B).
--
-- Dado pessoal: nenhuma coluna guarda CPF, nome de pessoa física, nacionalidade, UF ou representante legal. Pessoas
-- físicas da posição acionária entram só somadas por acionista de cima (tipo PESSOAS_FISICAS, sem nome). Os CHECKs
-- abaixo barram, no banco, um nome no agregado de pessoas físicas ou com algo no formato de CPF. Números são
-- numeric sem escala: guardados exatamente como vieram, sem arredondar.

-- Uma versão entregue, como o índice anual a lista. A chave é o documento: o índice de 2026 tem duas companhias com
-- dois documentos na mesma versão.
CREATE TABLE fre_entrega (
    id_documento bigint PRIMARY KEY CHECK (id_documento > 0),
    cnpj varchar(14) NOT NULL CHECK (cnpj ~ '^[0-9]{14}$'),
    data_referencia date NOT NULL,
    versao integer NOT NULL CHECK (versao > 0),
    denominacao_informada text NOT NULL,
    codigo_cvm text NOT NULL,
    categoria_documento text NOT NULL,
    data_entrega date NOT NULL,
    link_documento text NOT NULL CHECK (link_documento ~ '^https?://'),
    fonte_url text NOT NULL,
    arquivo_csv text NOT NULL,
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL
);

CREATE INDEX fre_entrega_companhia ON fre_entrega (cnpj, data_referencia, versao);

-- Uma versão com conteúdo nos CSVs (só a mais recente de cada companhia e ano vem nos arquivos da CVM). O resumo do
-- conteúdo decide se uma reimportação é igual ou conflitante. 'camada' diz por que a companhia foi importada.
CREATE TABLE fre_documento (
    id_documento bigint PRIMARY KEY REFERENCES fre_entrega(id_documento),
    camada text NOT NULL CHECK (camada IN ('UNIVERSO', 'CAMADA_FUNDA_ITAUSA', 'UNIVERSO_E_CAMADA_FUNDA_ITAUSA')),
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    linhas_abaixo_de_pessoa_fisica integer NOT NULL CHECK (linhas_abaixo_de_pessoa_fisica >= 0),
    fonte_url text NOT NULL,
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL
);

-- participacao_sociedade: sociedades em que a companhia declara participação. cnpj_sociedade só quando os dígitos
-- verificadores conferem; senão, o texto da CVM fica em documento_informado (00000000000000 nas sociedades no exterior).
-- percentual é Participacao_Emissor como veio, nulo se vazio; o intervalo é conferido pela regra da cadeia, que recusa
-- e mostra um percentual fora de 0 a 100 em vez de barrar a importação.
CREATE TABLE fre_participacao (
    id_documento bigint NOT NULL REFERENCES fre_documento(id_documento),
    id_sociedade bigint NOT NULL,
    razao_social text NOT NULL,
    cnpj_sociedade varchar(14) CHECK (cnpj_sociedade ~ '^[0-9]{14}$'),
    documento_informado text,
    tipo_sociedade text,
    pais_sede text,
    uf_sede text,
    municipio_sede text,
    percentual numeric,
    possui_registro_cvm text,
    codigo_cvm text,
    data_valor_mercado date,
    valor_mercado numeric,
    data_valor_contabil date,
    valor_contabil numeric,
    arquivo_csv text NOT NULL,
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    PRIMARY KEY (id_documento, id_sociedade)
);

CREATE INDEX fre_participacao_sociedade ON fre_participacao (cnpj_sociedade);

-- posicao_acionaria sem dado pessoal. 'chave' é A<ID_Acionista> para PJ, Outros e Tesouraria, e PF:<pai> (ou
-- PF:diretos) para a soma das pessoas físicas de um nível; 'linhas' são as linhas do CSV somadas.
CREATE TABLE fre_posicao_acionaria (
    id_documento bigint NOT NULL REFERENCES fre_documento(id_documento),
    chave text NOT NULL,
    id_acionista bigint,
    id_acionista_pai bigint,
    tipo text NOT NULL CHECK (tipo IN ('PJ', 'PESSOAS_FISICAS', 'OUTROS', 'TESOURARIA')),
    nome text CHECK (nome !~ '[0-9]{3}\.?[0-9]{3}\.?[0-9]{3}-?[0-9]{2}'),
    cnpj varchar(14) CHECK (cnpj ~ '^[0-9]{14}$'),
    pessoas integer NOT NULL CHECK (pessoas >= 0),
    quantidade_ordinarias numeric,
    percentual_ordinarias numeric,
    quantidade_preferenciais numeric,
    percentual_preferenciais numeric,
    quantidade_total numeric,
    percentual_total numeric,
    controladores integer NOT NULL CHECK (controladores >= 0),
    participantes_acordo integer NOT NULL CHECK (participantes_acordo >= 0),
    data_composicao_capital date,
    data_ultima_alteracao date,
    arquivo_csv text NOT NULL,
    linhas integer[] NOT NULL CHECK (cardinality(linhas) > 0),
    PRIMARY KEY (id_documento, chave),
    CHECK ((tipo = 'PESSOAS_FISICAS') = (nome IS NULL)),
    CHECK (tipo <> 'PESSOAS_FISICAS' OR (id_acionista IS NULL AND cnpj IS NULL AND pessoas > 0)),
    CHECK (tipo = 'PESSOAS_FISICAS' OR (id_acionista IS NOT NULL AND pessoas = 0 AND cardinality(linhas) = 1))
);

CREATE INDEX fre_posicao_acionista ON fre_posicao_acionaria (cnpj) WHERE id_acionista_pai IS NULL;

CREATE TABLE fre_capital_social (
    id_documento bigint NOT NULL REFERENCES fre_documento(id_documento),
    id_capital_social bigint NOT NULL,
    tipo_capital text NOT NULL,
    data_autorizacao date,
    valor numeric,
    prazo_integralizacao text,
    quantidade_ordinarias numeric,
    quantidade_preferenciais numeric,
    quantidade_total numeric,
    arquivo_csv text NOT NULL,
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    PRIMARY KEY (id_documento, id_capital_social)
);

CREATE TABLE fre_capital_social_classe (
    id_documento bigint NOT NULL REFERENCES fre_documento(id_documento),
    id_capital_social bigint NOT NULL,
    classe text NOT NULL,
    quantidade numeric,
    arquivo_csv text NOT NULL,
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    PRIMARY KEY (id_documento, id_capital_social, classe)
);

-- Contagens de acionistas (sem identificar ninguém) e ações em circulação.
CREATE TABLE fre_distribuicao_capital (
    id_documento bigint PRIMARY KEY REFERENCES fre_documento(id_documento),
    acionistas_pessoa_fisica bigint,
    acionistas_pessoa_juridica bigint,
    investidores_institucionais bigint,
    ordinarias_circulacao numeric,
    percentual_ordinarias_circulacao numeric,
    preferenciais_circulacao numeric,
    percentual_preferenciais_circulacao numeric,
    total_circulacao numeric,
    percentual_total_circulacao numeric,
    data_ultima_assembleia date,
    arquivo_csv text NOT NULL,
    numero_linha integer NOT NULL CHECK (numero_linha > 1)
);
