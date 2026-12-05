-- Exposição por devedor do RURA11 somando a direta e a indireta (Fase 5, docs/lookthrough.md, "Por devedor").
--
-- Deriva de duas versões já gravadas: o look-through (V7) e a conciliação do próprio RURA11 (V8), as duas da mesma
-- CDA. Para os fundos investidos, guarda o que se soube dos devedores de cada um (relatório conciliado, ou o motivo
-- de parar no emissor). Versões como nas outras: o mesmo conteúdo não grava; conteúdo diferente (outra versão do
-- look-through ou da conciliação, um relatório de investido novo) vira a versão seguinte, e a anterior fica.
--
-- Sigilo: as parcelas vêm só das posições que o look-through grava como exposição, e uma posição restrita nunca é
-- gravada como exposição (V9: fica agregada em POSICOES_RESTRITAS). A consulta serve uma versão só quando o
-- look-through de que ela deriva está apto à publicação.

CREATE TABLE lookthrough_devedor_versao (
    id bigserial PRIMARY KEY,
    cnpj_raiz varchar(14) NOT NULL CHECK (cnpj_raiz ~ '^[0-9]{14}$'),
    competencia date NOT NULL CHECK (extract(day FROM competencia) = 1),
    versao integer NOT NULL CHECK (versao > 0),
    regra text NOT NULL CHECK (btrim(regra) <> ''),
    lookthrough_versao_id bigint NOT NULL REFERENCES lookthrough_versao(id),
    conciliacao_versao_id bigint NOT NULL REFERENCES conciliacao_versao(id),
    documento_raiz bigint NOT NULL CHECK (documento_raiz > 0),
    documento_relatorio_raiz bigint NOT NULL CHECK (documento_relatorio_raiz > 0),
    patrimonio_liquido numeric NOT NULL,
    direta_por_devedor numeric NOT NULL,
    indireta_por_devedor numeric NOT NULL,
    direta_sem_devedor numeric NOT NULL,
    indireta_ate_emissor numeric NOT NULL,
    nao_detalhada numeric NOT NULL,
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    importado_em timestamptz NOT NULL,
    UNIQUE (cnpj_raiz, competencia, versao),
    -- as cinco partes fecham o PL exatamente
    CHECK (direta_por_devedor + indireta_por_devedor + direta_sem_devedor + indireta_ate_emissor + nao_detalhada
        = patrimonio_liquido)
);

-- O que se soube dos devedores de cada fundo investido aberto (uma linha por CDA de investido usada).
CREATE TABLE lookthrough_devedor_investido (
    versao_id bigint NOT NULL REFERENCES lookthrough_devedor_versao(id),
    documento_cda bigint NOT NULL CHECK (documento_cda > 0),
    cnpj_fundo varchar(14) NOT NULL CHECK (cnpj_fundo ~ '^[0-9]{14}$'),
    nome_fundo text,
    conciliado boolean NOT NULL,
    motivo text,
    motivo_descricao text,
    detalhe text,
    -- o relatório conciliado ou tentado, quando havia um
    documento_relatorio bigint CHECK (documento_relatorio > 0),
    perfil text,
    PRIMARY KEY (versao_id, documento_cda),
    CHECK (conciliado = (motivo IS NULL)),
    CHECK (NOT conciliado OR (documento_relatorio IS NOT NULL AND perfil IS NOT NULL)),
    CHECK (conciliado OR (motivo_descricao IS NOT NULL AND detalhe IS NOT NULL))
);

-- Uma parcela de exposição a um devedor: a posição (ou a parte dela que coube a uma linha do relatório), com o nó da
-- CDA de onde saiu e a linha e a página do relatório que dá o devedor. Na indireta, documento_cda é a CDA do fundo
-- investido e cota_na_raiz, o nó da cota na CDA do RURA11 por onde se chega a ela.
CREATE TABLE lookthrough_devedor_parcela (
    versao_id bigint NOT NULL REFERENCES lookthrough_devedor_versao(id),
    ordem integer NOT NULL CHECK (ordem > 0),
    tipo text NOT NULL CHECK (tipo IN ('DIRETA', 'INDIRETA')),
    devedor_chave text NOT NULL CHECK (devedor_chave ~ '^[a-z0-9]+$'),
    devedor_impresso text NOT NULL,
    cnpj_fundo varchar(14) NOT NULL CHECK (cnpj_fundo ~ '^[0-9]{14}$'),
    nome_fundo text,
    nivel integer NOT NULL CHECK (nivel >= 0),
    documento_cda bigint NOT NULL CHECK (documento_cda > 0),
    caminho_xml text NOT NULL,
    cota_na_raiz text,
    fator numeric,
    documento_relatorio bigint NOT NULL CHECK (documento_relatorio > 0),
    perfil text NOT NULL,
    linha_relatorio integer NOT NULL CHECK (linha_relatorio > 0),
    pagina integer NOT NULL CHECK (pagina > 0),
    valor numeric NOT NULL,
    PRIMARY KEY (versao_id, ordem),
    CHECK ((tipo = 'DIRETA') = (nivel = 0)),
    CHECK ((tipo = 'INDIRETA') = (fator IS NOT NULL AND cota_na_raiz IS NOT NULL))
);

CREATE INDEX lookthrough_devedor_parcela_por_devedor ON lookthrough_devedor_parcela (versao_id, devedor_chave);

-- O que não chega a um devedor, posição a posição, com o motivo: o resto da direta (e a diferença entre PL e
-- posições, sem nó) e a indireta que para no emissor declarado. A não detalhada não se repete aqui: é a do
-- look-through de que a versão deriva.
CREATE TABLE lookthrough_devedor_sem_devedor (
    versao_id bigint NOT NULL REFERENCES lookthrough_devedor_versao(id),
    ordem integer NOT NULL CHECK (ordem > 0),
    categoria text NOT NULL CHECK (categoria IN ('DIRETA_SEM_DEVEDOR', 'INDIRETA_ATE_EMISSOR')),
    motivo text NOT NULL,
    motivo_descricao text NOT NULL,
    detalhe text NOT NULL,
    cnpj_fundo varchar(14) NOT NULL CHECK (cnpj_fundo ~ '^[0-9]{14}$'),
    nome_fundo text,
    nivel integer NOT NULL CHECK (nivel >= 0),
    documento_cda bigint NOT NULL CHECK (documento_cda > 0),
    caminho_xml text,
    documento_relatorio bigint CHECK (documento_relatorio > 0),
    -- emissor declarado na CDA: num CRA, a securitizadora, não o devedor
    emissor_declarado_cnpj varchar(14) CHECK (emissor_declarado_cnpj ~ '^[0-9]{14}$'),
    emissor_declarado_nome text,
    valor numeric NOT NULL,
    PRIMARY KEY (versao_id, ordem),
    CHECK ((categoria = 'DIRETA_SEM_DEVEDOR') = (nivel = 0)),
    CHECK (caminho_xml IS NOT NULL OR motivo = 'DIFERENCA_SALDO_PL')
);

-- Devedores de gestoras diferentes cujos nomes só se parecem (a chave de um contém a do outro): não somados.
CREATE TABLE lookthrough_devedor_ambiguo (
    versao_id bigint NOT NULL REFERENCES lookthrough_devedor_versao(id),
    ordem integer NOT NULL CHECK (ordem > 0),
    chave_a text NOT NULL,
    nome_a text NOT NULL,
    cnpj_fonte_a varchar(14) NOT NULL,
    chave_b text NOT NULL,
    nome_b text NOT NULL,
    cnpj_fonte_b varchar(14) NOT NULL,
    motivo text NOT NULL,
    PRIMARY KEY (versao_id, ordem),
    CHECK (cnpj_fonte_a <> cnpj_fonte_b)
);
