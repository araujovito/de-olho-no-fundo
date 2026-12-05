-- Documentos baixados do Fundos.NET, com o arquivo original.
--
-- O arquivo fica no banco local, não no Git, e não é redistribuído (docs/fontes.md): pertence ao
-- administrador do fundo. Guardá-lo permite reprocessar com um leitor corrigido sem baixar de novo e
-- conferir qualquer número contra o documento exato de onde saiu.
--
-- O id é o do próprio Fundos.NET. Uma reapresentação ganha id novo lá, então cada linha é uma versão.
CREATE TABLE documento_fundosnet (
    id bigint PRIMARY KEY CHECK (id > 0),
    cnpj_fundo varchar(14) NOT NULL CHECK (cnpj_fundo ~ '^[0-9]{14}$'),
    categoria text NOT NULL CHECK (btrim(categoria) <> ''),
    tipo text NOT NULL CHECK (tipo = btrim(tipo)),
    -- como veio ("09/2026", "30/09/2026", "27/11/2026 09:00"); a competência só existe quando a data é de um período
    data_referencia_texto text,
    competencia date CHECK (extract(day FROM competencia) = 1),
    data_entrega timestamptz NOT NULL,
    versao integer NOT NULL CHECK (versao > 0),
    status text NOT NULL,
    fonte_url text NOT NULL,
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    tamanho_bytes integer NOT NULL CHECK (tamanho_bytes > 0),
    formato text NOT NULL CHECK (formato IN ('PDF', 'XML')),
    coletado_em timestamptz NOT NULL,
    arquivo bytea NOT NULL,
    CHECK (octet_length(arquivo) = tamanho_bytes)
);

CREATE INDEX documento_fundosnet_por_tipo ON documento_fundosnet (cnpj_fundo, tipo, competencia);

-- Um id já guardado não é baixado de novo. Se acontecer (duas coletas ao mesmo tempo, correção manual)
-- e o arquivo vier diferente, o original fica intocado e a outra versão fica aqui, como evidência.
CREATE TABLE documento_fundosnet_divergente (
    documento_id bigint NOT NULL REFERENCES documento_fundosnet(id),
    arquivo_sha256 char(64) NOT NULL CHECK (arquivo_sha256 ~ '^[0-9a-f]{64}$'),
    tamanho_bytes integer NOT NULL CHECK (tamanho_bytes > 0),
    formato text NOT NULL CHECK (formato IN ('PDF', 'XML')),
    coletado_em timestamptz NOT NULL,
    arquivo bytea NOT NULL,
    PRIMARY KEY (documento_id, arquivo_sha256),
    CHECK (octet_length(arquivo) = tamanho_bytes)
);

-- Regras que conferiram a leitura de um documento (carteira.Verificacao). Ficam gravadas também quando o
-- documento é recusado: o motivo da recusa é dado, não só linha de log.
CREATE TABLE verificacao_documento (
    documento_id bigint NOT NULL REFERENCES documento_fundosnet(id),
    regra text NOT NULL,
    gravidade text NOT NULL CHECK (gravidade IN ('BLOQUEANTE', 'INFORMATIVA')),
    aprovada boolean NOT NULL,
    detalhe text NOT NULL,
    verificado_em timestamptz NOT NULL,
    PRIMARY KEY (documento_id, regra)
);

-- Uma CDA aceita. Só existe se nenhuma verificação bloqueante reprovou.
-- Esta é a carteira como a CDA a declara; a tabela posicao_carteira (V1) fica para a conciliação.
CREATE TABLE carteira_cda (
    documento_id bigint PRIMARY KEY REFERENCES documento_fundosnet(id),
    cnpj_fundo varchar(14) NOT NULL CHECK (cnpj_fundo ~ '^[0-9]{14}$'),
    competencia date NOT NULL CHECK (extract(day FROM competencia) = 1),
    gerado_em date NOT NULL,
    patrimonio_liquido numeric NOT NULL CHECK (patrimonio_liquido > 0),
    importado_em timestamptz NOT NULL
);

CREATE INDEX carteira_cda_por_competencia ON carteira_cda (cnpj_fundo, competencia);

-- Uma linha por posição, na ordem do documento. Valores sem escala fixa: guardam exatamente o que o XML
-- declara, sem arredondar. "caminho_xml" aponta o nó de origem (ex.: LISTA_ATIV/TIT_AGRO_CRED_PRIV[12]).
-- Num CRA o emissor é a securitizadora, nunca o devedor do lastro; esta tabela não tem campo de devedor.
CREATE TABLE posicao_cda (
    documento_id bigint NOT NULL REFERENCES carteira_cda(documento_id),
    ordem integer NOT NULL CHECK (ordem > 0),
    bloco text NOT NULL CHECK (bloco IN ('TIT_PUB', 'TIT_AGRO_CRED_PRIV', 'COTAS', 'DEMAIS_N_CODIF')),
    caminho_xml text NOT NULL,
    codigo_tipo_ativo integer,
    codigo_tipo_aplicacao integer,
    codigo_selic text,
    descricao text,
    emissor_cnpj varchar(14) CHECK (emissor_cnpj ~ '^[0-9]{14}$'),
    emissor_nome text,
    cnpj_fundo_investido varchar(14) CHECK (cnpj_fundo_investido ~ '^[0-9]{14}$'),
    vencimento date,
    remuneracao text CHECK (remuneracao IN ('POS_FIXADA', 'PRE_FIXADA', 'NAO_INFORMADA')),
    indexador text,
    percentual_indexador numeric,
    spread numeric,
    taxa_pre numeric,
    registrado_cetip boolean,
    empresa_ligada boolean,
    dias_confidencialidade integer NOT NULL CHECK (dias_confidencialidade >= 0),
    quantidade numeric,
    valor numeric NOT NULL,
    natureza text NOT NULL CHECK (natureza IN ('ATIVO', 'PASSIVO', 'DERIVATIVO')),
    PRIMARY KEY (documento_id, ordem),
    UNIQUE (documento_id, caminho_xml),
    CHECK ((bloco = 'TIT_AGRO_CRED_PRIV') = (remuneracao IS NOT NULL)),
    CHECK ((bloco = 'COTAS') = (cnpj_fundo_investido IS NOT NULL)),
    CHECK (remuneracao = 'POS_FIXADA' OR (indexador IS NULL AND percentual_indexador IS NULL AND spread IS NULL)),
    CHECK (remuneracao = 'PRE_FIXADA' OR taxa_pre IS NULL),
    CHECK (emissor_nome IS NULL OR emissor_cnpj IS NOT NULL)
);

CREATE INDEX posicao_cda_por_emissor ON posicao_cda (emissor_cnpj);
