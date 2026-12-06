-- Companhias abertas: o universo por critério público e a camada larga anual da DFP (docs/companhias.md).
--
-- Mesmos princípios das séries de fundos (V2, V4): cada número com a URL do arquivo da CVM, o CSV e a linha de onde
-- saiu, a versão e a data de entrega do documento, o SHA-256 do arquivo aceito na primeira coleta e a data dessa
-- coleta. A CVM regera os ZIPs anuais (o SHA-256 e a posição das linhas mudam sem o dado mudar), então a
-- reimportação compara o conteúdo, não o arquivo; arquivo, linha e SHA-256 ficam os da primeira coleta.

-- Uma companhia que já satisfez o critério do universo. O cadastro da CVM não tem versão: a linha guarda a última
-- leitura. Quem deixa de satisfazer o critério fica com no_universo = false, com o que já foi importado.
CREATE TABLE companhia (
    cnpj varchar(14) PRIMARY KEY CHECK (cnpj ~ '^[0-9]{14}$'),
    codigo_cvm text NOT NULL CHECK (btrim(codigo_cvm) <> ''),
    denominacao_social text NOT NULL CHECK (btrim(denominacao_social) <> ''),
    setor_atividade text,
    situacao text NOT NULL,
    categoria_registro text NOT NULL,
    tipo_mercado text NOT NULL,
    no_universo boolean NOT NULL,
    fonte_url text NOT NULL,
    arquivo_csv text NOT NULL,
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL
);

-- Uma versão entregue de uma DFP, como o índice anual da CVM a lista (todas as versões, inclusive as que os CSVs de
-- demonstração já não trazem).
CREATE TABLE dfp_entrega (
    cnpj varchar(14) NOT NULL REFERENCES companhia(cnpj),
    data_referencia date NOT NULL,
    versao integer NOT NULL CHECK (versao > 0),
    denominacao_informada text NOT NULL,
    id_documento bigint NOT NULL,
    data_entrega date NOT NULL CHECK (data_entrega >= data_referencia),
    link_documento text NOT NULL,
    fonte_url text NOT NULL,
    arquivo_csv text NOT NULL,
    numero_linha integer NOT NULL CHECK (numero_linha > 1),
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL,
    PRIMARY KEY (cnpj, data_referencia, versao)
);

-- A camada larga de uma versão: base (consolidada ou individual, com o motivo), plano de contas identificado e o
-- resumo do conteúdo que decide se uma reimportação é igual ou conflitante.
CREATE TABLE dfp_camada_larga (
    cnpj varchar(14) NOT NULL,
    data_referencia date NOT NULL,
    versao integer NOT NULL,
    base text NOT NULL CHECK (base IN ('CONSOLIDADO', 'INDIVIDUAL')),
    motivo_base text,
    plano text NOT NULL CHECK (plano IN ('EMPRESAS', 'INSTITUICAO_FINANCEIRA', 'SEGURADORA', 'NAO_IDENTIFICADO')),
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    fonte_url text NOT NULL,
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL,
    PRIMARY KEY (cnpj, data_referencia, versao),
    FOREIGN KEY (cnpj, data_referencia, versao) REFERENCES dfp_entrega,
    CHECK ((base = 'INDIVIDUAL') = (motivo_base IS NOT NULL))
);

-- Um número da camada larga. Informado: a conta como veio (valor e escala) e o valor em reais, com o CSV e a linha.
-- Não se aplica ou não localizado: sem valor, com o motivo.
CREATE TABLE dfp_numero (
    cnpj varchar(14) NOT NULL,
    data_referencia date NOT NULL,
    versao integer NOT NULL,
    indicador text NOT NULL CHECK (indicador IN ('ATIVO_TOTAL', 'CAIXA_E_EQUIVALENTES', 'EMPRESTIMOS_CIRCULANTE',
        'EMPRESTIMOS_NAO_CIRCULANTE', 'PATRIMONIO_LIQUIDO', 'RECEITA', 'LUCRO_LIQUIDO')),
    situacao text NOT NULL CHECK (situacao IN ('INFORMADO', 'NAO_SE_APLICA', 'NAO_LOCALIZADO')),
    codigo_conta text,
    descricao_conta text,
    -- como veio no CSV, sem converter a escala nem arredondar
    valor_informado numeric(30,10),
    escala text CHECK (escala IN ('MIL', 'UNIDADE')),
    valor_reais numeric(34,10),
    arquivo_csv text,
    numero_linha integer CHECK (numero_linha > 1),
    -- outras linhas do mesmo CSV com a mesma conta e o mesmo valor (a DFP 2023 repete blocos de algumas companhias)
    linhas_repetidas integer[] NOT NULL DEFAULT '{}',
    motivo text,
    PRIMARY KEY (cnpj, data_referencia, versao, indicador),
    FOREIGN KEY (cnpj, data_referencia, versao) REFERENCES dfp_camada_larga,
    CHECK (
        (situacao = 'INFORMADO' AND codigo_conta IS NOT NULL AND descricao_conta IS NOT NULL
            AND valor_informado IS NOT NULL AND escala IS NOT NULL AND arquivo_csv IS NOT NULL
            AND numero_linha IS NOT NULL AND motivo IS NULL
            AND valor_reais = valor_informado * CASE escala WHEN 'MIL' THEN 1000 ELSE 1 END)
        OR (situacao <> 'INFORMADO' AND valor_informado IS NULL AND valor_reais IS NULL AND motivo IS NOT NULL)
    )
);

CREATE INDEX companhia_no_universo ON companhia (no_universo, denominacao_social);
