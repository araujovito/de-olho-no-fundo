-- Governança e controle da camada funda da Itaúsa (fase I5, docs/itausa-governanca.md).
--
-- Fontes: FRE (partes relacionadas, remuneração por órgão, auditor), FCA (valores mobiliários: ON e PN com o código
-- de negociação), CGVN (prática adotada, parcial ou não, com a explicação da empresa), VLMO consolidado (somado por
-- mês, cargo, empresa e classe) e programas de recompra. Todos do portal de dados abertos da CVM (ODbL).
--
-- Dados pessoais: nenhuma tabela tem coluna para CPF. Nome de parte relacionada, de auditor ou de empresa do VLMO só
-- é gravado quando tem marca de pessoa jurídica (regra em companhia.governanca.PessoaJuridica); senão fica nulo, com
-- a marca de omitido, e os textos livres da linha também ficam nulos.
--
-- Versões: o índice de cada formulário lista todas as entregas; uma versão nova entra ao lado da anterior. O detalhe
-- de um documento é gravado uma vez, com o SHA-256 do conteúdo; a mesma leitura não grava de novo, e conteúdo
-- diferente para a mesma versão falha a importação sem sobrescrever.

CREATE TABLE gov_documento (
    id bigserial PRIMARY KEY,
    formulario text NOT NULL CHECK (formulario IN ('FRE', 'FCA', 'CGVN', 'VLMO')),
    cnpj varchar(14) NOT NULL CHECK (cnpj ~ '^[0-9]{14}$'),
    data_referencia date NOT NULL,
    versao integer NOT NULL CHECK (versao > 0),
    denominacao_informada text NOT NULL,
    id_documento text NOT NULL CHECK (btrim(id_documento) <> ''),
    data_entrega date NOT NULL,
    link_documento text NOT NULL CHECK (link_documento ~ '^https?://'),
    tipo_apresentacao text,
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    -- nulo enquanto o detalhe não foi lido: o ZIP anual traz o detalhe só da versão mais recente
    detalhe_sha256 char(64) CHECK (detalhe_sha256 ~ '^[0-9a-f]{64}$'),
    fonte_url text NOT NULL,
    arquivo_csv text NOT NULL,
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL,
    UNIQUE (formulario, cnpj, data_referencia, versao)
);

CREATE INDEX gov_documento_companhia ON gov_documento (cnpj, formulario, data_referencia DESC, versao DESC);

CREATE TABLE gov_parte_relacionada (
    documento_id bigint NOT NULL REFERENCES gov_documento(id),
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_csv text NOT NULL,
    parte text,
    parte_omitida boolean NOT NULL,
    relacao text,
    data_transacao date,
    objeto text,
    montante numeric,
    saldo_informado text,
    saldo numeric,
    interesse_informado text,
    interesse numeric,
    garantia text,
    duracao text,
    emprestimo text,
    rescisao text,
    natureza text,
    taxa_juros text,
    posicao text,
    especificacao_posicao text,
    PRIMARY KEY (documento_id, numero_linha),
    CHECK ((parte IS NULL) = parte_omitida),
    -- linha com nome omitido não guarda texto livre, que pode repetir o nome
    CHECK (NOT parte_omitida OR (objeto IS NULL AND garantia IS NULL AND duracao IS NULL AND emprestimo IS NULL
        AND rescisao IS NULL AND natureza IS NULL AND taxa_juros IS NULL AND especificacao_posicao IS NULL))
);

CREATE TABLE gov_remuneracao (
    documento_id bigint NOT NULL REFERENCES gov_documento(id),
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_csv text NOT NULL,
    inicio_exercicio date NOT NULL,
    fim_exercicio date NOT NULL CHECK (fim_exercicio > inicio_exercicio),
    orgao text NOT NULL,
    numero_membros numeric,
    numero_membros_remunerados numeric,
    total_orgao numeric,
    total_companhia numeric,
    salario numeric,
    beneficios numeric,
    participacao_comites numeric,
    outros_fixos numeric,
    bonus numeric,
    participacao_resultados numeric,
    participacao_reunioes numeric,
    comissoes numeric,
    outros_variaveis numeric,
    pos_emprego numeric,
    cessacao_cargo numeric,
    baseada_em_acoes numeric,
    observacao text,
    PRIMARY KEY (documento_id, numero_linha)
);

CREATE TABLE gov_auditor (
    documento_id bigint NOT NULL REFERENCES gov_documento(id),
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_csv text NOT NULL,
    nome text,
    nome_omitido boolean NOT NULL,
    cnpj_auditor varchar(14) CHECK (cnpj_auditor ~ '^[0-9]{14}$'),
    codigo_cvm text,
    tipo_origem text,
    inicio_contratacao date,
    fim_contratacao date,
    inicio_prestacao date,
    servico text,
    remuneracao text,
    justificativa_substituicao text,
    razao_apresentada text,
    PRIMARY KEY (documento_id, numero_linha),
    CHECK ((nome IS NULL) = nome_omitido)
);

CREATE TABLE gov_valor_mobiliario (
    documento_id bigint NOT NULL REFERENCES gov_documento(id),
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_csv text NOT NULL,
    especie text,
    sigla_classe_preferencial text,
    codigo_negociacao text,
    mercado text,
    segmento text,
    inicio_negociacao date,
    fim_negociacao date,
    PRIMARY KEY (documento_id, numero_linha)
);

CREATE TABLE gov_pratica_cgvn (
    documento_id bigint NOT NULL REFERENCES gov_documento(id),
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_csv text NOT NULL,
    item text NOT NULL,
    capitulo text,
    principio text,
    pratica_recomendada text,
    adotada_informada text,
    adocao text NOT NULL CHECK (adocao IN ('ADOTADA', 'PARCIAL', 'NAO_ADOTADA', 'NAO_SE_APLICA', 'NAO_INFORMADA')),
    explicacao text,
    PRIMARY KEY (documento_id, numero_linha)
);

-- VLMO consolidado somado por mês (documento), cargo, empresa e valor mobiliário. As linhas do CSV que entraram em
-- cada soma ficam em linhas_*; a descrição, o intermediário, a data e o preço de cada linha não são gravados.
CREATE TABLE gov_vlmo_grupo (
    id bigserial PRIMARY KEY,
    documento_id bigint NOT NULL REFERENCES gov_documento(id),
    arquivo_csv text NOT NULL,
    tipo_empresa text,
    empresa text,
    tipo_cargo text,
    tipo_ativo text,
    caracteristica text,
    saldo_inicial numeric,
    linhas_saldo_inicial integer[] NOT NULL,
    creditos numeric NOT NULL,
    debitos numeric NOT NULL,
    -- cálculo: saldo inicial + créditos − débitos; nulo sem saldo inicial
    saldo_final_calculado numeric,
    CHECK ((saldo_inicial IS NULL) = (saldo_final_calculado IS NULL))
);

CREATE INDEX gov_vlmo_grupo_documento ON gov_vlmo_grupo (documento_id);

CREATE TABLE gov_vlmo_movimento (
    grupo_id bigint NOT NULL REFERENCES gov_vlmo_grupo(id),
    tipo_movimentacao text NOT NULL,
    operacao text NOT NULL CHECK (operacao IN ('CREDITO', 'DEBITO')),
    quantidade numeric NOT NULL,
    volume numeric,
    linhas_sem_volume integer NOT NULL CHECK (linhas_sem_volume >= 0),
    linhas integer[] NOT NULL,
    PRIMARY KEY (grupo_id, tipo_movimentacao, operacao),
    CHECK ((volume IS NULL) = (linhas_sem_volume > 0))
);

-- Programas de recompra: o arquivo da CVM é um retrato sem versão (a situação muda com o tempo). Cada leitura
-- diferente do mesmo programa entra ao lado da anterior; a API mostra a mais recente e conta as outras.
CREATE TABLE gov_recompra (
    id bigserial PRIMARY KEY,
    id_programa integer NOT NULL,
    cnpj varchar(14) NOT NULL CHECK (cnpj ~ '^[0-9]{14}$'),
    data_deliberacao date,
    data_final_prazo date,
    situacao text,
    tipo_operacao text,
    motivo text,
    finalidade text,
    quantidade_ordinarias numeric,
    quantidade_preferenciais numeric,
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    fonte_url text NOT NULL,
    arquivo_csv text NOT NULL,
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL,
    UNIQUE (id_programa, conteudo_sha256)
);

CREATE INDEX gov_recompra_companhia ON gov_recompra (cnpj, data_deliberacao DESC);

CREATE TABLE gov_recompra_quantidade (
    recompra_id bigint NOT NULL REFERENCES gov_recompra(id),
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_csv text NOT NULL,
    especie text,
    classe text,
    em_circulacao numeric,
    programa numeric,
    PRIMARY KEY (recompra_id, numero_linha)
);
