-- Dados sintéticos exclusivos do smoke test; não representam o fundo real.
BEGIN;
INSERT INTO fundo(cnpj,nome,categoria,ticker,fonte_url,data_referencia)
VALUES ('42479593000160','RURA11 sintético','FIAGRO','RURA11','https://dados.cvm.gov.br/',DATE '2026-09-01');
INSERT INTO informe_mensal_fii
(cnpj_classe,competencia,versao,data_entrega,nome_informado,patrimonio_liquido,valor_patrimonial_cota,numero_cotistas,cotas_emitidas,fonte_url,arquivos_csv,arquivo_sha256,coletado_em)
VALUES ('42479593000160',DATE '2025-05-01',1,DATE '2025-06-10','RURA11 sintético',1000000,10,100,100000,'https://dados.cvm.gov.br/','fixture.csv',repeat('a',64),now());
INSERT INTO informe_mensal_fiagro
(cnpj_classe,competencia,versao,data_entrega,patrimonio_liquido,valor_patrimonial_cota,numero_cotistas,cotas_emitidas,fonte_url,arquivo_sha256,coletado_em)
VALUES ('42479593000160',DATE '2026-09-01',1,DATE '2026-10-10',1000000,12.34,100,81037,'https://dados.cvm.gov.br/dados/FIAGRO/DOC/INF_MENSAL/DADOS/inf_mensal_fiagro_202609.zip',repeat('a',64),now());
INSERT INTO documento_fundosnet
(id,cnpj_fundo,categoria,tipo,data_referencia_texto,competencia,data_entrega,versao,status,fonte_url,arquivo_sha256,tamanho_bytes,formato,coletado_em,arquivo)
VALUES (999001,'42479593000160','Informes Periódicos','Composição da Carteira (CDA)','09/2026',DATE '2026-09-01',now(),1,'AC','https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=999001',repeat('a',64),1,'XML',now(),decode('00','hex'));
INSERT INTO carteira_cda VALUES (999001,'42479593000160',DATE '2026-09-01',DATE '2026-10-10',1000000,now());
INSERT INTO posicao_cda
(documento_id,ordem,bloco,caminho_xml,emissor_cnpj,emissor_nome,vencimento,remuneracao,dias_confidencialidade,valor,natureza)
VALUES
  (999001,1,'TIT_AGRO_CRED_PRIV','LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]','33333333000191','Emissor Sintetico Smoke',DATE '2027-12-29','POS_FIXADA',0,450,'ATIVO'),
  (999001,2,'TIT_AGRO_CRED_PRIV','LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]','33333333000191','Emissor Restrito Smoke',DATE '2028-12-29','POS_FIXADA',30,500,'ATIVO');
COMMIT;
