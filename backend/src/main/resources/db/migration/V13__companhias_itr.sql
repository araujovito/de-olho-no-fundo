-- Camada larga trimestral das companhias abertas, pelo ITR da CVM (docs/companhias.md). Mesmas regras da DFP (V11):
-- cada número com a URL do ZIP, o CSV e a linha, a versão e a data de entrega do documento, o SHA-256 do arquivo
-- aceito na primeira coleta e a data dessa coleta; a reimportação compara o conteúdo, não o arquivo.
--
-- O que muda: a DRE do ITR tem dois períodos no mesmo documento, os três meses do trimestre e o acumulado do
-- exercício. Os números do balanço são saldos na data de referência (periodo = 'SALDO'); receita e lucro aparecem
-- duas vezes, com periodo 'TRIMESTRE' e 'ACUMULADO'.

-- Uma versão entregue de um ITR, como o índice anual da CVM a lista (todas as versões).
CREATE TABLE itr_entrega (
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

-- A camada de uma versão: base, plano, os dois períodos da DRE (início; os dois terminam na data de referência) e o
-- resumo do conteúdo. inicio_trimestre é nulo quando o documento não tem os três meses; inicio_acumulado, quando a
-- DRE não tem linhas.
CREATE TABLE itr_camada_larga (
    cnpj varchar(14) NOT NULL,
    data_referencia date NOT NULL,
    versao integer NOT NULL,
    base text NOT NULL CHECK (base IN ('CONSOLIDADO', 'INDIVIDUAL')),
    motivo_base text,
    plano text NOT NULL CHECK (plano IN ('EMPRESAS', 'INSTITUICAO_FINANCEIRA', 'SEGURADORA', 'NAO_IDENTIFICADO')),
    inicio_trimestre date CHECK (inicio_trimestre < data_referencia),
    inicio_acumulado date CHECK (inicio_acumulado < data_referencia),
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    fonte_url text NOT NULL,
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL,
    PRIMARY KEY (cnpj, data_referencia, versao),
    FOREIGN KEY (cnpj, data_referencia, versao) REFERENCES itr_entrega,
    CHECK ((base = 'INDIVIDUAL') = (motivo_base IS NOT NULL)),
    CHECK (inicio_trimestre IS NULL OR inicio_acumulado <= inicio_trimestre)
);

-- Um número do ITR, com as mesmas colunas de dfp_numero mais o período.
CREATE TABLE itr_numero (
    cnpj varchar(14) NOT NULL,
    data_referencia date NOT NULL,
    versao integer NOT NULL,
    indicador text NOT NULL CHECK (indicador IN ('ATIVO_TOTAL', 'CAIXA_E_EQUIVALENTES', 'EMPRESTIMOS_CIRCULANTE',
        'EMPRESTIMOS_NAO_CIRCULANTE', 'PATRIMONIO_LIQUIDO', 'RECEITA', 'LUCRO_LIQUIDO')),
    periodo text NOT NULL CHECK (periodo IN ('SALDO', 'TRIMESTRE', 'ACUMULADO')),
    situacao text NOT NULL CHECK (situacao IN ('INFORMADO', 'NAO_SE_APLICA', 'NAO_LOCALIZADO')),
    codigo_conta text,
    descricao_conta text,
    valor_informado numeric(30,10),
    escala text CHECK (escala IN ('MIL', 'UNIDADE')),
    valor_reais numeric(34,10),
    arquivo_csv text,
    numero_linha integer CHECK (numero_linha > 1),
    linhas_repetidas integer[] NOT NULL DEFAULT '{}',
    motivo text,
    PRIMARY KEY (cnpj, data_referencia, versao, indicador, periodo),
    FOREIGN KEY (cnpj, data_referencia, versao) REFERENCES itr_camada_larga,
    -- receita e lucro vêm da DRE e têm período; os outros são saldos do balanço
    CHECK ((indicador IN ('RECEITA', 'LUCRO_LIQUIDO')) = (periodo <> 'SALDO')),
    CHECK (
        (situacao = 'INFORMADO' AND codigo_conta IS NOT NULL AND descricao_conta IS NOT NULL
            AND valor_informado IS NOT NULL AND escala IS NOT NULL AND arquivo_csv IS NOT NULL
            AND numero_linha IS NOT NULL AND motivo IS NULL
            AND valor_reais = valor_informado * CASE escala WHEN 'MIL' THEN 1000 ELSE 1 END)
        OR (situacao <> 'INFORMADO' AND valor_informado IS NULL AND valor_reais IS NULL AND motivo IS NOT NULL)
    )
);
