-- Comparador de rastreabilidade (docs/comparador.md).
--
-- 1. As CDAs do KNCA11 e do XPAG11 trazem dois blocos que as do RURA11 não tinham: DEP_PRAZO_TIT_IF (depósito a
--    prazo, LCI) e DEMAIS_CODIF (título só com o código, CRI). O bloco gravado é o de origem.
ALTER TABLE posicao_cda DROP CONSTRAINT posicao_cda_bloco_check;
ALTER TABLE posicao_cda ADD CONSTRAINT posicao_cda_bloco_check
    CHECK (bloco IN ('TIT_PUB', 'TIT_AGRO_CRED_PRIV', 'COTAS', 'DEMAIS_N_CODIF', 'DEMAIS_CODIF', 'DEP_PRAZO_TIT_IF'));

-- 2. Quanto da carteira de cada fundo é rastreável até o devedor, por competência trimestral: valor das posições da
--    CDA ligadas a uma linha do Relatório Gerencial ÷ PL da mesma CDA. É um cálculo sobre documentos guardados em
--    documento_fundosnet; recalcular substitui a linha e grava os ids dos documentos usados, para que a origem de
--    cada número continue conferível.
CREATE TABLE rastreabilidade_trimestral (
    cnpj_fundo varchar(14) NOT NULL CHECK (cnpj_fundo ~ '^[0-9]{14}$'),
    competencia date NOT NULL CHECK (extract(day FROM competencia) = 1),
    situacao text NOT NULL CHECK (situacao IN ('MEDIDA', 'SEM_TABELA_POR_DEVEDOR', 'DOCUMENTO_AUSENTE', 'LEITURA_RECUSADA')),
    pl_cda numeric,
    valor_conciliado numeric NOT NULL CHECK (valor_conciliado >= 0),
    valor_credito numeric NOT NULL CHECK (valor_credito >= 0),
    valor_cotas numeric NOT NULL CHECK (valor_cotas >= 0),
    pares integer NOT NULL CHECK (pares >= 0),
    linhas_relatorio integer NOT NULL CHECK (linhas_relatorio >= 0),
    motivo text,
    perfil text NOT NULL,
    documento_cda_id bigint REFERENCES documento_fundosnet(id),
    documento_relatorio_id bigint REFERENCES documento_fundosnet(id),
    calculado_em timestamptz NOT NULL,
    PRIMARY KEY (cnpj_fundo, competencia),
    CHECK (valor_credito + valor_cotas = valor_conciliado),
    CHECK (situacao = 'MEDIDA' OR btrim(coalesce(motivo, '')) <> ''),
    CHECK (situacao = 'DOCUMENTO_AUSENTE' OR pl_cda IS NOT NULL)
);
