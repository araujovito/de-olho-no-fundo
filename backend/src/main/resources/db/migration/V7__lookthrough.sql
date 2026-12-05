-- Look-through do RURA11 por competência (Fase 5, docs/lookthrough.md): o PL repartido em exposição direta,
-- indireta detalhada e indireta não detalhada, com a proveniência de cada parcela.
--
-- Cada cálculo gravado é uma versão. Reprocessar a mesma competência com o mesmo resultado não grava nada; um
-- resultado diferente (regra nova, documento novo) entra como versão seguinte e a anterior fica como estava
-- (regra 5 do produto). O que decide se o resultado mudou é conteudo_sha256, calculado sobre todas as linhas.
--
-- Os arquivos das CDAs não ficam aqui: ficam no diretório da coleta (docs/lookthrough.md), com manifesto e
-- SHA-256. Esta migração guarda o id do Fundos.NET, o hash conferido na importação e a data da coleta de cada um.

CREATE TABLE lookthrough_versao (
    id bigserial PRIMARY KEY,
    cnpj_raiz varchar(14) NOT NULL CHECK (cnpj_raiz ~ '^[0-9]{14}$'),
    competencia date NOT NULL CHECK (extract(day FROM competencia) = 1),
    versao integer NOT NULL CHECK (versao > 0),
    -- a regra em texto, para quem lê a versão sem o código; os parâmetros vão também em colunas
    regra text NOT NULL CHECK (btrim(regra) <> ''),
    niveis_maximos integer NOT NULL CHECK (niveis_maximos > 0),
    defasagem_maxima_meses integer NOT NULL CHECK (defasagem_maxima_meses >= 0),
    tolerancia_saldo_pl numeric NOT NULL CHECK (tolerancia_saldo_pl >= 0),
    documento_raiz bigint NOT NULL CHECK (documento_raiz > 0),
    patrimonio_liquido numeric NOT NULL,
    -- PL declarado menos a soma das posições da CDA do próprio fundo; entra na direta, numa linha à parte
    diferenca_saldo_pl numeric NOT NULL,
    total_direto numeric NOT NULL,
    total_indireto_detalhado numeric NOT NULL,
    total_indireto_nao_detalhado numeric NOT NULL,
    conteudo_sha256 char(64) NOT NULL CHECK (conteudo_sha256 ~ '^[0-9a-f]{64}$'),
    importado_em timestamptz NOT NULL,
    UNIQUE (cnpj_raiz, competencia, versao),
    -- a soma fecha o PL exatamente, não só dentro do arredondamento
    CHECK (total_direto + total_indireto_detalhado + total_indireto_nao_detalhado = patrimonio_liquido)
);

-- As CDAs usadas pelo cálculo: a do fundo raiz, as dos fundos abertos e as dos fundos cujo PL não sustentou a
-- divisão (os números delas aparecem no detalhe do não detalhado).
CREATE TABLE lookthrough_documento (
    versao_id bigint NOT NULL REFERENCES lookthrough_versao(id),
    documento_id bigint NOT NULL CHECK (documento_id > 0),
    papel text NOT NULL CHECK (papel IN ('RAIZ', 'INVESTIDO')),
    cnpj_fundo varchar(14) NOT NULL CHECK (cnpj_fundo ~ '^[0-9]{14}$'),
    -- como o cadastro do Fundos.NET o chama na listagem; nulo se a listagem não traz
    nome_fundo text,
    competencia date NOT NULL CHECK (extract(day FROM competencia) = 1),
    versao_documento integer NOT NULL CHECK (versao_documento > 0),
    gerado_em date,
    data_entrega timestamptz NOT NULL,
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    coletado_em timestamptz NOT NULL,
    PRIMARY KEY (versao_id, documento_id)
);

-- Posições que entram na exposição: as diretas (da CDA do fundo raiz), as indiretas detalhadas (de um fundo
-- aberto, na proporção que cabe ao raiz) e as fora do patrimônio (derivativos, listados para não sumir, fora das
-- somas). documento_id e caminho_xml apontam o nó do XML de onde a posição saiu.
--
-- Emissor declarado é quem a CDA põe como emissor: num CRA é a securitizadora, não o devedor. Esta tabela não
-- tem campo de devedor.
CREATE TABLE lookthrough_exposicao (
    versao_id bigint NOT NULL REFERENCES lookthrough_versao(id),
    ordem integer NOT NULL CHECK (ordem > 0),
    tipo text NOT NULL CHECK (tipo IN ('DIRETA', 'INDIRETA', 'FORA_DO_PATRIMONIO')),
    -- do fundo raiz até o fundo que declara a posição: [{detentor, caminhoXml, investido}, ...]
    caminho jsonb NOT NULL CHECK (jsonb_typeof(caminho) = 'array'),
    nivel integer NOT NULL CHECK (nivel >= 0),
    cnpj_fundo_declarante varchar(14) NOT NULL CHECK (cnpj_fundo_declarante ~ '^[0-9]{14}$'),
    nome_fundo_declarante text,
    documento_id bigint NOT NULL,
    caminho_xml text NOT NULL,
    classe text NOT NULL,
    natureza text NOT NULL CHECK (natureza IN ('ATIVO', 'PASSIVO', 'FORA_DO_PATRIMONIO', 'DESCONHECIDA')),
    codigo text,
    descricao text,
    emissor_declarado_cnpj varchar(14) CHECK (emissor_declarado_cnpj ~ '^[0-9]{14}$'),
    emissor_declarado_nome text,
    -- pessoa física: nem documento nem nome são guardados
    emissor_declarado_pessoa_fisica boolean NOT NULL,
    vencimento date,
    valor_declarado numeric NOT NULL,
    -- fração do PL do fundo declarante que cabe ao raiz; só na indireta
    fator numeric,
    valor numeric NOT NULL,
    PRIMARY KEY (versao_id, ordem),
    FOREIGN KEY (versao_id, documento_id) REFERENCES lookthrough_documento(versao_id, documento_id),
    CHECK (tipo <> 'DIRETA' OR nivel = 0),
    CHECK (tipo <> 'INDIRETA' OR nivel > 0),
    CHECK ((tipo = 'INDIRETA') = (fator IS NOT NULL)),
    CHECK (NOT emissor_declarado_pessoa_fisica OR (emissor_declarado_cnpj IS NULL AND emissor_declarado_nome IS NULL))
);

CREATE INDEX lookthrough_exposicao_por_emissor ON lookthrough_exposicao (versao_id, emissor_declarado_cnpj);

-- O que não pôde ser detalhado, com o motivo. documento_id e caminho_xml apontam o nó de origem: a cota na CDA de
-- quem a detém ou, numa posição não classificada, a posição na CDA do fundo aberto. documento_investido_id é a CDA
-- do fundo investido quando ela foi lida e é dela que vêm os números do detalhe (PL incoerente, diferença entre PL
-- e posições).
CREATE TABLE lookthrough_nao_detalhada (
    versao_id bigint NOT NULL REFERENCES lookthrough_versao(id),
    ordem integer NOT NULL CHECK (ordem > 0),
    caminho jsonb NOT NULL CHECK (jsonb_typeof(caminho) = 'array' AND jsonb_array_length(caminho) > 0),
    nivel integer NOT NULL CHECK (nivel > 0),
    cnpj_fundo varchar(14) NOT NULL CHECK (cnpj_fundo ~ '^[0-9]{14}$'),
    nome_fundo text,
    motivo text NOT NULL CHECK (motivo IN ('CARTEIRA_NAO_DIVULGADA', 'NAO_COLETADO', 'CDA_ILEGIVEL', 'PL_INCOERENTE',
        'CICLO', 'LIMITE_DE_NIVEIS', 'ITEM_NAO_CLASSIFICADO', 'DIFERENCA_SALDO_PL')),
    motivo_descricao text NOT NULL,
    detalhe text NOT NULL,
    documento_id bigint NOT NULL,
    caminho_xml text NOT NULL,
    documento_investido_id bigint,
    codigo text,
    valor numeric NOT NULL,
    PRIMARY KEY (versao_id, ordem),
    FOREIGN KEY (versao_id, documento_id) REFERENCES lookthrough_documento(versao_id, documento_id),
    FOREIGN KEY (versao_id, documento_investido_id) REFERENCES lookthrough_documento(versao_id, documento_id)
);

-- Cada fundo aberto, por caminho (o mesmo fundo por dois caminhos aparece duas vezes, com valores diferentes).
CREATE TABLE lookthrough_fundo_aberto (
    versao_id bigint NOT NULL REFERENCES lookthrough_versao(id),
    ordem integer NOT NULL CHECK (ordem > 0),
    caminho jsonb NOT NULL CHECK (jsonb_typeof(caminho) = 'array' AND jsonb_array_length(caminho) > 0),
    nivel integer NOT NULL CHECK (nivel > 0),
    cnpj_fundo varchar(14) NOT NULL CHECK (cnpj_fundo ~ '^[0-9]{14}$'),
    nome_fundo text,
    competencia_investido date NOT NULL CHECK (extract(day FROM competencia_investido) = 1),
    defasagem_meses integer NOT NULL CHECK (defasagem_meses >= 0),
    documento_id bigint NOT NULL,
    valor_atribuido numeric NOT NULL,
    pl_investido numeric NOT NULL,
    saldo_investido numeric NOT NULL,
    participacao numeric NOT NULL,
    -- o que a leitura ajustou ou omitiu (CNPJ completado com zero, emissor pessoa física omitido)
    avisos jsonb NOT NULL CHECK (jsonb_typeof(avisos) = 'array'),
    PRIMARY KEY (versao_id, ordem),
    FOREIGN KEY (versao_id, documento_id) REFERENCES lookthrough_documento(versao_id, documento_id)
);

-- Casos de recuperação: o CRA original saiu e um fundo (o veículo) entrou no lugar. Só existem com evidência
-- documental (carteira.lookthrough.Sucessao); o que nenhum documento diz fica em lacunas.
CREATE TABLE lookthrough_ligacao (
    versao_id bigint NOT NULL REFERENCES lookthrough_versao(id),
    veiculo_cnpj varchar(14) NOT NULL CHECK (veiculo_cnpj ~ '^[0-9]{14}$'),
    veiculo_nome text NOT NULL,
    -- como o Relatório Gerencial chama o devedor
    devedor_no_relatorio text NOT NULL,
    -- emissor do CRA original na CDA: a securitizadora, não o devedor
    cra_emissor_declarado_cnpj varchar(14) NOT NULL CHECK (cra_emissor_declarado_cnpj ~ '^[0-9]{14}$'),
    cra_vencimento date NOT NULL,
    cra_spread numeric NOT NULL,
    cra_ultima_competencia date NOT NULL,
    cra_ligacao_ao_devedor text NOT NULL,
    primeira_competencia_veiculo date NOT NULL,
    -- valor das cotas do veículo na CDA do raiz nesta competência (zero se ausente) e como foram tratadas
    valor_veiculo numeric NOT NULL,
    situacao_veiculo text NOT NULL,
    lacunas jsonb NOT NULL CHECK (jsonb_typeof(lacunas) = 'array'),
    PRIMARY KEY (versao_id, veiculo_cnpj)
);

CREATE TABLE lookthrough_ligacao_evidencia (
    versao_id bigint NOT NULL,
    veiculo_cnpj varchar(14) NOT NULL,
    ordem integer NOT NULL CHECK (ordem > 0),
    fonte text NOT NULL,
    -- id no Fundos.NET; nulo quando a fonte é o cadastro, não um documento
    documento_id bigint CHECK (documento_id > 0),
    pagina integer CHECK (pagina > 0),
    trecho text NOT NULL,
    -- verdadeiro quando o documento afirma a ligação; falso quando só a apoia
    documental boolean NOT NULL,
    PRIMARY KEY (versao_id, veiculo_cnpj, ordem),
    FOREIGN KEY (versao_id, veiculo_cnpj) REFERENCES lookthrough_ligacao(versao_id, veiculo_cnpj)
);
