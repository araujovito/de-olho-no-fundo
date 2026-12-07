-- Demonstração Financeira (DF) anual como terceira fonte de produção (docs/evidencias-credito.md, "Ficha de crédito por
-- código"). O PDF fica em documento_fundosnet, como os outros documentos; aqui fica o que o extrator leu dele, título
-- por título, com a página de onde saiu.
--
-- Só o que a DF imprime: valor que a DF imprime como traço é nulo com o texto "-" ao lado; provisão dada no agregado
-- fica agregada, com os códigos citados, e nunca é rateada; percentual só quando a nota o imprime. Reimportar o mesmo
-- documento com a mesma leitura não grava nada; leitura diferente (extrator corrigido) substitui as linhas.

-- 1. Uma DF lida e aceita. Só existe se nenhuma verificação bloqueante reprovou; as verificações (aprovadas ou não,
--    com o motivo) ficam em verificacao_documento, como as da CDA e do Relatório Gerencial.
CREATE TABLE demonstracao_financeira (
    documento_id bigint PRIMARY KEY REFERENCES documento_fundosnet(id),
    cnpj_fundo varchar(14) NOT NULL CHECK (cnpj_fundo ~ '^[0-9]{14}$'),
    -- "Em 30 de junho de 2026 e 2025": data-base 2026-06-30, comparativo 2025-06-30 (nulo se a DF não traz)
    data_base date NOT NULL,
    exercicio_anterior date CHECK (exercicio_anterior < data_base),
    paginas integer NOT NULL CHECK (paginas > 0),
    -- resume tudo o que foi lido: decide se uma nova leitura mudou alguma coisa
    extracao_sha256 char(64) NOT NULL CHECK (extracao_sha256 ~ '^[0-9a-f]{64}$'),
    importado_em timestamptz NOT NULL
);

CREATE INDEX demonstracao_financeira_por_data ON demonstracao_financeira (cnpj_fundo, data_base);

-- 2. Uma linha da tabela de composição da carteira (CRA na nota 5(d), CRI na 4(e), CPR na 5(c) da DF de 2026), com a
--    nota do título pelo mesmo número: garantias, data de emissão e taxa de aquisição. Emissor e devedor como impressos
--    (a grafia da DF não é corrigida). origem: página e retângulo da linha (pontos, origem no canto superior esquerdo).
CREATE TABLE df_titulo (
    documento_id bigint NOT NULL REFERENCES demonstracao_financeira(documento_id),
    tipo text NOT NULL CHECK (tipo IN ('CRA', 'CRI', 'CPR')),
    numero integer NOT NULL CHECK (numero > 0),
    secao text,
    codigo text NOT NULL CHECK (codigo ~ '^[0-9A-Z]{8,14}$'),
    emissor text,
    devedor text,
    vencimento date NOT NULL,
    vencimento_impresso text NOT NULL,
    pagina integer NOT NULL CHECK (pagina > 0),
    x0 real NOT NULL,
    y0 real NOT NULL,
    x1 real NOT NULL,
    y1 real NOT NULL,
    garantia_estado text NOT NULL CHECK (garantia_estado IN ('DESCRITA', 'SEM_DETALHE', 'SEM_GARANTIA_DECLARADA',
        'NAO_RECONHECIDA', 'NOTA_NAO_LOCALIZADA')),
    garantias jsonb NOT NULL CHECK (jsonb_typeof(garantias) = 'array'),
    nota_pagina integer CHECK (nota_pagina > 0),
    nota_texto text,
    emitido_em date,
    taxa_aquisicao text,
    PRIMARY KEY (documento_id, tipo, numero),
    UNIQUE (documento_id, codigo),
    CHECK ((garantia_estado = 'NOTA_NAO_LOCALIZADA') = (nota_texto IS NULL)),
    CHECK ((nota_texto IS NULL) = (nota_pagina IS NULL)),
    CHECK (garantia_estado = 'DESCRITA' OR garantias = '[]'::jsonb)
);

CREATE INDEX df_titulo_por_codigo ON df_titulo (codigo);

-- Uma célula de valor da linha, em R$ mil, por exercício (a coluna 2026 e a comparativa 2025).
CREATE TABLE df_titulo_valor (
    documento_id bigint NOT NULL,
    tipo text NOT NULL,
    numero integer NOT NULL,
    exercicio date NOT NULL,
    valor_mil numeric,
    impresso text NOT NULL CHECK (btrim(impresso) <> ''),
    PRIMARY KEY (documento_id, tipo, numero, exercicio),
    FOREIGN KEY (documento_id, tipo, numero) REFERENCES df_titulo(documento_id, tipo, numero),
    CHECK ((valor_mil IS NULL) = (impresso = '-'))
);

-- 3. Os itens da nota de provisões ("b) ... provisão para perdas ... no montante de R$ (48.160)"), com os subitens. O
--    montante é o agregado impresso; codigos são todos os que o item cita, na ordem. Não há coluna de valor por código.
CREATE TABLE df_provisao (
    documento_id bigint NOT NULL REFERENCES demonstracao_financeira(documento_id),
    nota integer NOT NULL CHECK (nota >= 0),
    item text NOT NULL CHECK (item ~ '^[a-z]$'),
    pagina integer NOT NULL CHECK (pagina > 0),
    total_mil numeric NOT NULL CHECK (total_mil >= 0),
    texto text NOT NULL,
    codigos jsonb NOT NULL CHECK (jsonb_typeof(codigos) = 'array'),
    percentual numeric CHECK (percentual > 0 AND percentual <= 100),
    percentual_impresso text,
    PRIMARY KEY (documento_id, nota, item),
    CHECK ((percentual IS NULL) = (percentual_impresso IS NULL))
);

CREATE TABLE df_provisao_subitem (
    documento_id bigint NOT NULL,
    nota integer NOT NULL,
    item text NOT NULL,
    ordem integer NOT NULL CHECK (ordem > 0),
    rotulo text NOT NULL,
    codigo text CHECK (codigo ~ '^[0-9A-Z]{8,14}$'),
    texto text NOT NULL,
    percentual numeric CHECK (percentual > 0 AND percentual <= 100),
    percentual_impresso text,
    pagina integer NOT NULL CHECK (pagina > 0),
    PRIMARY KEY (documento_id, nota, item, ordem),
    FOREIGN KEY (documento_id, nota, item) REFERENCES df_provisao(documento_id, nota, item),
    CHECK ((percentual IS NULL) = (percentual_impresso IS NULL))
);

CREATE INDEX df_provisao_subitem_por_codigo ON df_provisao_subitem (codigo);
