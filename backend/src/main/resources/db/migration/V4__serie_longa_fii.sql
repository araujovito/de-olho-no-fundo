-- Série longa do RURA11: o período em que ele reportava à CVM como FII (fev/2022 a mai/2025).
--
-- As tabelas espelham as do informe Fiagro (V2) em vez de reaproveitar cota_mensal ou posicao_carteira: cada
-- linha é uma versão entregue, com a URL do ZIP, os CSVs de onde os campos saíram, o SHA-256 do ZIP aceito na
-- primeira coleta e a data dessa coleta. A CVM reescreve os ZIPs anuais (o hash muda sem o dado mudar), então a
-- idempotência compara valores, não o arquivo.

CREATE TABLE informe_mensal_fii (
    cnpj_classe varchar(14) NOT NULL REFERENCES fundo(cnpj),
    competencia date NOT NULL CHECK (extract(day FROM competencia) = 1),
    versao integer NOT NULL CHECK (versao > 0),
    data_entrega date NOT NULL CHECK (data_entrega >= competencia),
    nome_informado text NOT NULL CHECK (btrim(nome_informado) <> ''),
    isin_informado text,
    patrimonio_liquido numeric(24,2) NOT NULL,
    -- o FII informa a cota com até 13 casas; guardar como veio, sem arredondar
    valor_patrimonial_cota numeric(30,16) NOT NULL CHECK (valor_patrimonial_cota >= 0),
    numero_cotistas integer NOT NULL CHECK (numero_cotistas >= 0),
    cotas_emitidas bigint NOT NULL CHECK (cotas_emitidas >= 0),
    valor_ativo numeric(24,2),
    data_informacao_cotistas date,
    fonte_url text NOT NULL,
    arquivos_csv text NOT NULL,
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL,
    PRIMARY KEY (cnpj_classe, competencia, versao)
);

-- Um informe trimestral entregue. O total e a contagem saem dos ativos abaixo; conteudo_sha256 resume os
-- ativos na ordem do arquivo e é o que decide se uma reimportação da mesma versão é igual ou conflitante.
CREATE TABLE informe_trimestral_fii (
    cnpj_classe varchar(14) NOT NULL REFERENCES fundo(cnpj),
    data_referencia date NOT NULL,
    versao integer NOT NULL CHECK (versao > 0),
    data_entrega date NOT NULL CHECK (data_entrega >= data_referencia),
    nome_informado text NOT NULL CHECK (btrim(nome_informado) <> ''),
    posicoes integer NOT NULL CHECK (posicoes >= 0),
    valor_total numeric(28,10) NOT NULL,
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    fonte_url text NOT NULL,
    arquivos_csv text NOT NULL,
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL,
    PRIMARY KEY (cnpj_classe, data_referencia, versao)
);

-- Carteira ativo a ativo como o FII declarou. Emissor é quem emitiu o título (a securitizadora, no CRA), não o
-- devedor; o informe não traz devedor.
CREATE TABLE ativo_trimestral_fii (
    cnpj_classe varchar(14) NOT NULL,
    data_referencia date NOT NULL,
    versao integer NOT NULL,
    ordem integer NOT NULL CHECK (ordem > 0),
    tipo text NOT NULL,
    emissor text,
    -- como veio; a CVM perde o zero à esquerda em parte das linhas (8769451000108 é a Virgo, 08.769.451/0001-08)
    cnpj_emissor_informado text,
    -- 14 dígitos recompostos só quando os verificadores conferem; nulo se não conferirem
    cnpj_emissor varchar(14) CHECK (cnpj_emissor ~ '^[0-9]{14}$'),
    emissao text,
    serie text,
    codigo_acao text,
    nome_ativo text,
    data_vencimento date,
    quantidade numeric(30,8),
    -- como veio: há valor com resíduo de ponto flutuante na origem (61161.420000003, swap de jun/2023)
    valor numeric(28,10) NOT NULL,
    PRIMARY KEY (cnpj_classe, data_referencia, versao, ordem),
    FOREIGN KEY (cnpj_classe, data_referencia, versao) REFERENCES informe_trimestral_fii
);
