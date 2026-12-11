-- Demonstrações completas da camada funda Itaúsa (docs/itausa-demonstracoes.md, fase I2 do ROTEIRO-itausa.md).
--
-- A camada larga (V11, V13) guarda sete números por companhia. Aqui ficam TODAS as contas da DFP e do ITR (BPA,
-- BPP, DRE, DRA, DFC pelos dois métodos, DMPL e DVA; individual e consolidado; colunas ÚLTIMO e PENÚLTIMO), mas só
-- das companhias listadas em itausa/camada-funda.json. Aegea (balcão) e NTS (categoria B) ficam fora do universo de
-- bolsa e por isso estas tabelas não dependem de companhia(cnpj).
--
-- Nada é sobrescrito: cada versão entregue é uma linha; uma versão nova entra ao lado da antiga.

-- Uma versão entregue de uma DFP ou de um ITR, como o índice anual da CVM a lista (todas as versões).
-- O índice lista todas as versões, mas os CSVs de demonstração do mesmo ZIP trazem só as contas da mais recente.
-- Por isso o conteúdo é opcional: conteudo_* fica nulo quando os arquivos lidos não trouxeram as contas da versão.
-- Uma coleta futura não apaga o conteúdo já gravado de uma versão que o arquivo da CVM deixou de trazer.
CREATE TABLE demonstracao_entrega (
    formulario text NOT NULL CHECK (formulario IN ('DFP', 'ITR')),
    cnpj varchar(14) NOT NULL CHECK (cnpj ~ '^[0-9]{14}$'),
    data_referencia date NOT NULL,
    versao integer NOT NULL CHECK (versao > 0),
    denominacao_informada text NOT NULL,
    codigo_cvm text NOT NULL,
    id_documento bigint NOT NULL,
    data_entrega date NOT NULL CHECK (data_entrega >= data_referencia),
    link_documento text NOT NULL,
    -- de onde veio a linha do índice
    fonte_url text NOT NULL,
    arquivo_csv text NOT NULL,
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL,
    -- de onde vieram as contas, quando vieram
    conteudo_sha256 char(64) CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    conteudo_fonte_url text,
    conteudo_arquivo_sha256 char(64) CHECK (conteudo_arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    conteudo_coletado_em timestamptz,
    contas integer CHECK (contas > 0),
    PRIMARY KEY (formulario, cnpj, data_referencia, versao),
    CHECK (
        (conteudo_sha256 IS NULL AND conteudo_fonte_url IS NULL AND conteudo_arquivo_sha256 IS NULL
            AND conteudo_coletado_em IS NULL AND contas IS NULL)
        OR (conteudo_sha256 IS NOT NULL AND conteudo_fonte_url IS NOT NULL AND conteudo_arquivo_sha256 IS NOT NULL
            AND conteudo_coletado_em IS NOT NULL AND contas IS NOT NULL)
    )
);

-- Uma conta como veio no CSV: valor informado, escala e valor em reais (sem arredondar), arquivo e linha.
-- coluna é o ORDEM_EXERC: ÚLTIMO é o período do documento; PENÚLTIMO é a coluna comparativa, que é como uma
-- reapresentação aparece (o mesmo período, publicado de novo num documento posterior).
CREATE TABLE demonstracao_conta (
    formulario text NOT NULL,
    cnpj varchar(14) NOT NULL,
    data_referencia date NOT NULL,
    versao integer NOT NULL,
    demonstracao text NOT NULL CHECK (demonstracao IN ('BPA', 'BPP', 'DRE', 'DRA', 'DFC_MD', 'DFC_MI', 'DMPL',
        'DVA')),
    escopo text NOT NULL CHECK (escopo IN ('CONSOLIDADO', 'INDIVIDUAL')),
    coluna text NOT NULL CHECK (coluna IN ('ULTIMO', 'PENULTIMO')),
    inicio_periodo date,
    fim_periodo date NOT NULL,
    coluna_df text,
    codigo_conta text NOT NULL CHECK (codigo_conta ~ '^[0-9]+(\.[0-9]+)*$'),
    descricao_conta text NOT NULL,
    conta_fixa boolean NOT NULL,
    valor_informado numeric(30,10) NOT NULL,
    escala text NOT NULL CHECK (escala IN ('MIL', 'UNIDADE')),
    valor_reais numeric(34,10) NOT NULL,
    arquivo_csv text NOT NULL,
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    PRIMARY KEY (formulario, cnpj, data_referencia, versao, arquivo_csv, numero_linha),
    FOREIGN KEY (formulario, cnpj, data_referencia, versao) REFERENCES demonstracao_entrega,
    CHECK (valor_reais = valor_informado * CASE escala WHEN 'MIL' THEN 1000 ELSE 1 END),
    CHECK ((coluna = 'ULTIMO') = (fim_periodo = data_referencia)),
    CHECK (fim_periodo <= data_referencia),
    CHECK ((demonstracao IN ('BPA', 'BPP')) = (inicio_periodo IS NULL)),
    CHECK (inicio_periodo IS NULL OR inicio_periodo < fim_periodo),
    CHECK ((demonstracao = 'DMPL') = (coluna_df IS NOT NULL))
);

-- A consulta da API: uma companhia, uma demonstração, um escopo e um período.
CREATE INDEX demonstracao_conta_consulta ON demonstracao_conta (cnpj, demonstracao, escopo, fim_periodo);
