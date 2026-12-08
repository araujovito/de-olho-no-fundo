-- Fatores externos (docs/fatores-externos.md): séries oficiais e de licença aberta que descrevem o ambiente dos
-- devedores (clima do Pacífico, preços internacionais de insumos e produtos, diesel por UF, safra por UF), sem
-- nenhuma leitura de impacto. Mesmos princípios das outras séries: cada valor aponta o documento de onde saiu, com
-- URL, data de coleta, SHA-256 e a licença declarada pela fonte.
--
-- Diferente dos documentos da CVM, essas fontes revisam valores já publicados (o ONI dos últimos trimestres, uma
-- correção de preço na Pink Sheet). Por isso um ponto tem versões: a reimportação do mesmo valor não grava nada; um
-- valor diferente vira a versão seguinte, e a anterior fica como histórico.

-- Um arquivo baixado (ou lido de um diretório local com o mesmo conteúdo). O mesmo arquivo, com o mesmo SHA-256,
-- é registrado uma vez só.
CREATE TABLE fator_documento (
    id bigserial PRIMARY KEY,
    fonte_url text NOT NULL CHECK (fonte_url ~ '^https?://'),
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    tamanho_bytes integer NOT NULL CHECK (tamanho_bytes > 0),
    coletado_em timestamptz NOT NULL,
    licenca text NOT NULL CHECK (btrim(licenca) <> ''),
    UNIQUE (fonte_url, arquivo_sha256)
);

-- Uma série do catálogo. Unidade e especificação como a fonte imprime (a Pink Sheet, por exemplo, muda a
-- especificação de um produto ao longo do tempo e diz isso no texto).
CREATE TABLE fator_serie (
    codigo text PRIMARY KEY CHECK (codigo ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    nome text NOT NULL CHECK (btrim(nome) <> ''),
    grupo text NOT NULL CHECK (grupo IN ('clima', 'insumos', 'produtos', 'energia', 'safra')),
    fonte text NOT NULL CHECK (btrim(fonte) <> ''),
    fonte_pagina text NOT NULL CHECK (fonte_pagina ~ '^https?://'),
    licenca text NOT NULL CHECK (btrim(licenca) <> ''),
    licenca_url text NOT NULL CHECK (licenca_url ~ '^https?://'),
    frequencia text NOT NULL CHECK (frequencia IN ('trimestral móvel', 'mensal', 'por levantamento')),
    unidade text NOT NULL CHECK (btrim(unidade) <> ''),
    especificacao text NOT NULL CHECK (btrim(especificacao) <> ''),
    metodo text NOT NULL CHECK (btrim(metodo) <> ''),
    atualizada_em timestamptz NOT NULL
);

-- Um valor. "periodo" é o rótulo como a fonte escreve (SON 2026, 2026M11, 2025/26 12º LEV); "referencia" é a data
-- usada para ordenar e filtrar (regra por série em docs/fatores-externos.md). "recorte" separa valores da mesma
-- série no mesmo período: a UF no diesel, UF · produto · safra na Conab, o mês de emissão nas probabilidades; vazio
-- quando não há recorte. "rotulo" guarda a classificação objetiva quando existe (fase do ENSO pelo limiar oficial).
CREATE TABLE fator_ponto (
    serie text NOT NULL REFERENCES fator_serie(codigo),
    referencia date NOT NULL,
    recorte text NOT NULL DEFAULT '' CHECK (recorte = btrim(recorte)),
    versao integer NOT NULL CHECK (versao > 0),
    periodo text NOT NULL CHECK (btrim(periodo) <> ''),
    valor numeric(20,6) NOT NULL,
    rotulo text CHECK (rotulo IS NULL OR btrim(rotulo) <> ''),
    -- quantas observações da fonte entram no valor (a média mensal do diesel); nulo quando o valor é o publicado
    observacoes integer CHECK (observacoes IS NULL OR observacoes > 0),
    documento_id bigint NOT NULL REFERENCES fator_documento(id),
    gravado_em timestamptz NOT NULL,
    PRIMARY KEY (serie, referencia, recorte, versao)
);

CREATE INDEX fator_ponto_ultima ON fator_ponto (serie, referencia, recorte, versao DESC);
