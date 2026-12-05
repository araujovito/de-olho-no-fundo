-- Fase 4 (parte do backend): o Relatório Gerencial extraído e a conciliação com a CDA viram dado servido
-- (docs/conciliacao.md, "Persistência e API").

-- 1. A tabela de devedores de um Relatório Gerencial guardado em documento_fundosnet, como o extrator a leu. Só existe
--    se nenhuma verificação bloqueante reprovou; as verificações (aprovadas ou não, com o motivo) ficam em
--    verificacao_documento, como as da CDA. Extrair de novo com o mesmo resultado não muda nada; resultado diferente
--    (extrator corrigido) substitui as linhas, e as conciliações já gravadas não são afetadas: elas guardam a própria
--    cópia das linhas.
CREATE TABLE relatorio_gerencial (
    documento_id bigint PRIMARY KEY REFERENCES documento_fundosnet(id),
    cnpj_fundo varchar(14) NOT NULL CHECK (cnpj_fundo ~ '^[0-9]{14}$'),
    competencia date NOT NULL CHECK (extract(day FROM competencia) = 1),
    perfil text NOT NULL CHECK (btrim(perfil) <> ''),
    -- linha de total, como impressa, e onde ela está na página
    total_milhoes numeric NOT NULL,
    total_pagina integer NOT NULL CHECK (total_pagina > 0),
    total_x0 real NOT NULL,
    total_y0 real NOT NULL,
    total_x1 real NOT NULL,
    total_y1 real NOT NULL,
    -- resume todas as linhas extraídas: decide se uma nova extração mudou alguma coisa
    extracao_sha256 char(64) NOT NULL CHECK (extracao_sha256 ~ '^[0-9a-f]{64}$'),
    importado_em timestamptz NOT NULL
);

CREATE INDEX relatorio_gerencial_por_competencia ON relatorio_gerencial (cnpj_fundo, competencia);

-- Uma linha da tabela de devedores, na ordem do documento, com a página e o retângulo (pontos, origem no canto
-- superior esquerdo) de onde saiu. Valores em R$ milhões e %PL exatamente como impressos. Linha sem devedor é caixa.
-- O relatório não traz CNPJ de ninguém, e esta tabela não tem campo de securitizadora: isso é da CDA.
CREATE TABLE linha_relatorio (
    documento_id bigint NOT NULL REFERENCES relatorio_gerencial(documento_id),
    ordem integer NOT NULL CHECK (ordem > 0),
    devedor text CHECK (btrim(devedor) <> ''),
    setor text NOT NULL,
    regiao text NOT NULL,
    garantia text NOT NULL,
    -- tipo reconhecido pelo perfil (CRA, CRI, CPR, FIAGRO); tipo_informado é o texto impresso
    tipo text,
    tipo_informado text NOT NULL,
    indexador text NOT NULL,
    taxa numeric,
    valor_milhoes numeric NOT NULL,
    percentual_pl numeric NOT NULL,
    pagina integer NOT NULL CHECK (pagina > 0),
    x0 real NOT NULL,
    y0 real NOT NULL,
    x1 real NOT NULL,
    y1 real NOT NULL,
    PRIMARY KEY (documento_id, ordem),
    CHECK (x0 <= x1 AND y0 <= y1)
);

-- 2. A conciliação Relatório Gerencial × CDA por competência trimestral, em versões (regra 5 do produto). Conciliar de
--    novo com o mesmo resultado não grava nada; resultado diferente (regra nova, documento novo, histórico novo) vira
--    a versão seguinte e a anterior continua consultável. Decide conteudo_sha256, calculado sobre tudo o que segue.
--    Como no look-through (V7), as tabelas da versão não apontam para documento_fundosnet por chave estrangeira: a
--    versão guarda os ids e a própria cópia das linhas e posições, e continua conferível sozinha.
CREATE TABLE conciliacao_versao (
    id bigserial PRIMARY KEY,
    cnpj_fundo varchar(14) NOT NULL CHECK (cnpj_fundo ~ '^[0-9]{14}$'),
    competencia date NOT NULL CHECK (extract(day FROM competencia) = 1),
    versao integer NOT NULL CHECK (versao > 0),
    regra text NOT NULL CHECK (btrim(regra) <> ''),
    tolerancia_so_valor_milhoes numeric NOT NULL CHECK (tolerancia_so_valor_milhoes >= 0),
    tolerancia_cota_relativa numeric NOT NULL CHECK (tolerancia_cota_relativa >= 0),
    -- competências ("AAAA-MM") cujos pares entraram como evidência, da mais antiga à mais recente
    historico jsonb NOT NULL CHECK (jsonb_typeof(historico) = 'array'),
    documento_cda bigint NOT NULL CHECK (documento_cda > 0),
    documento_relatorio bigint NOT NULL CHECK (documento_relatorio > 0),
    patrimonio_liquido_cda numeric NOT NULL CHECK (patrimonio_liquido_cda > 0),
    total_relatorio_milhoes numeric NOT NULL,
    valor_conciliavel_milhoes numeric NOT NULL CHECK (valor_conciliavel_milhoes >= 0),
    valor_conciliado_milhoes numeric NOT NULL CHECK (valor_conciliado_milhoes >= 0),
    fracao_conciliada numeric NOT NULL CHECK (fracao_conciliada BETWEEN 0 AND 1),
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    importado_em timestamptz NOT NULL,
    UNIQUE (cnpj_fundo, competencia, versao),
    CHECK (valor_conciliado_milhoes <= valor_conciliavel_milhoes)
);

-- Os pares: uma ou mais linhas do relatório ligadas a uma posição da CDA, com a etapa, a confiança e a evidência.
CREATE TABLE conciliacao_par (
    versao_id bigint NOT NULL REFERENCES conciliacao_versao(id),
    ordem integer NOT NULL CHECK (ordem > 0),
    etapa integer NOT NULL CHECK (etapa BETWEEN 1 AND 5),
    etapa_descricao text NOT NULL,
    confianca text NOT NULL CHECK (confianca IN ('ALTA', 'MEDIA', 'BAIXA')),
    candidatos integer NOT NULL CHECK (candidatos > 0),
    concordancia_historico text NOT NULL CHECK (concordancia_historico IN ('CONFIRMA', 'SEM_HISTORICO', 'CONTRARIA')),
    regra text NOT NULL,
    erro_normalizado double precision NOT NULL CHECK (erro_normalizado >= 0),
    valor_relatorio_milhoes numeric NOT NULL,
    valor_cda_milhoes numeric NOT NULL,
    percentual_pl_relatorio numeric NOT NULL,
    percentual_pl_cda numeric NOT NULL,
    taxa_relatorio text,
    taxa_cda text,
    posicao integer NOT NULL CHECK (posicao > 0),
    PRIMARY KEY (versao_id, ordem),
    UNIQUE (versao_id, posicao)
);

-- Cópia de cada linha do relatório conciliado, com a situação: no par, sobra (com o motivo) ou caixa (sem devedor).
CREATE TABLE conciliacao_linha (
    versao_id bigint NOT NULL REFERENCES conciliacao_versao(id),
    ordem integer NOT NULL CHECK (ordem > 0),
    devedor text,
    setor text NOT NULL,
    regiao text NOT NULL,
    garantia text NOT NULL,
    tipo text,
    tipo_informado text NOT NULL,
    indexador text NOT NULL,
    taxa numeric,
    valor_milhoes numeric NOT NULL,
    percentual_pl numeric NOT NULL,
    pagina integer NOT NULL CHECK (pagina > 0),
    x0 real NOT NULL,
    y0 real NOT NULL,
    x1 real NOT NULL,
    y1 real NOT NULL,
    situacao text NOT NULL CHECK (situacao IN ('PAR', 'SOBRA', 'CAIXA')),
    par integer,
    motivo_sobra text,
    detalhe_sobra text,
    PRIMARY KEY (versao_id, ordem),
    FOREIGN KEY (versao_id, par) REFERENCES conciliacao_par(versao_id, ordem),
    CHECK ((situacao = 'PAR') = (par IS NOT NULL)),
    CHECK ((situacao = 'SOBRA') = (motivo_sobra IS NOT NULL AND detalhe_sobra IS NOT NULL)),
    CHECK ((situacao = 'CAIXA') = (devedor IS NULL))
);

-- Cópia de cada posição da CDA conciliada. emissor_* é quem a CDA declara como emissor: num CRA ou CRI, a
-- securitizadora, nunca o devedor.
CREATE TABLE conciliacao_posicao (
    versao_id bigint NOT NULL REFERENCES conciliacao_versao(id),
    ordem integer NOT NULL CHECK (ordem > 0),
    caminho_xml text NOT NULL,
    bloco text NOT NULL,
    descricao text,
    emissor_cnpj varchar(14) CHECK (emissor_cnpj ~ '^[0-9]{14}$'),
    emissor_nome text,
    cnpj_fundo_investido varchar(14) CHECK (cnpj_fundo_investido ~ '^[0-9]{14}$'),
    vencimento date,
    remuneracao text,
    valor numeric NOT NULL,
    percentual_pl numeric NOT NULL,
    situacao text NOT NULL CHECK (situacao IN ('PAR', 'SOBRA')),
    par integer,
    motivo_sobra text,
    detalhe_sobra text,
    PRIMARY KEY (versao_id, ordem),
    UNIQUE (versao_id, caminho_xml),
    FOREIGN KEY (versao_id, par) REFERENCES conciliacao_par(versao_id, ordem),
    CHECK ((situacao = 'PAR') = (par IS NOT NULL)),
    CHECK ((situacao = 'SOBRA') = (motivo_sobra IS NOT NULL AND detalhe_sobra IS NOT NULL))
);

-- O livro de divergências: os dois lados, com a redação neutra do motor. linhas são as ordens das linhas do relatório
-- deste trimestre; posicao, a da CDA, quando há uma.
CREATE TABLE conciliacao_divergencia (
    versao_id bigint NOT NULL REFERENCES conciliacao_versao(id),
    ordem integer NOT NULL CHECK (ordem > 0),
    tipo text NOT NULL CHECK (tipo IN ('TAXA_DIVERGE', 'VALOR_DIVERGE', 'PERCENTUAL_INCOERENTE', 'LINHAS_SOMADAS',
        'NOME_TROCADO_ENTRE_TRIMESTRES', 'PAR_MUDOU_POR_DESEMPATE_HISTORICO')),
    relatorio_informa text NOT NULL,
    cda_informa text NOT NULL,
    redacao text NOT NULL,
    linhas jsonb NOT NULL CHECK (jsonb_typeof(linhas) = 'array'),
    posicao integer,
    PRIMARY KEY (versao_id, ordem),
    FOREIGN KEY (versao_id, posicao) REFERENCES conciliacao_posicao(versao_id, ordem)
);
