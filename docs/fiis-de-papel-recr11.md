# RECR11 — auditoria documental de setembro de 2026

**Escopo:** prova independente por código literal, comparação de valores e
registros oficiais. Não é aprovação de publicação, associação nova de
devedor, nem estimativa de risco.

## Fontes e identidade

- Classe RECR11, CNPJ **28.152.272/0001-26**, ISIN BRRECRCTF004.
- [Relatório gerencial oficial Fundos.NET, ID 1342523](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1342523)
  (23 páginas). Na listagem oficial consultada em 28/12/2026, filtrada pelo
  CNPJ da classe, o documento tem categoria Relatórios, tipo Relatório
  Gerencial, referência **30/09/2026**, entrega **07/10/2026 19:10**, versão 1,
  situação AC (ativo com visualização), descrição FII REC Recebíveis
  Imobiliários. A listagem mostra o identificador 1342523; não foi localizado
  número de protocolo separado. A primeira página da listagem (100 de 726,
  por entrega decrescente) continha esse registro. O download e o endereço
  de exibição retornaram bytes idênticos. A capa confirma setembro de 2026;
  p. 2 declara 99 operações; p. 4 informa saldos; pp. 5–7 contêm a carteira.
- [Informe trimestral FII CVM 2026](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip),
  geral registro CSV 820 (cabeçalho = 1), CNPJ/ISIN exatos,
  referência 30/09/2026, versão 1, entrega 13/11/2026. 329 posições, sendo
  322 CRI/CRA, 6 FII e 1 Outras Cotas de FI; estas 7 não integram o
  denominador de crédito.
- [Informe mensal FII CVM 2026](https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_2026.zip),
  competência 01/09/2026, versão 1, entrega 15/10/2026, registros 3033 no
  geral, complemento e ativo/passivo.
- [Cadastro mensal CRI CVM 2026](https://dados.cvm.gov.br/dados/CRI/DOC/INF_MENSAL/DADOS/inf_mensal_cri_2026.zip),
  competência 01/09/2026; identidade por CNPJ da emissora, certificado,
  emissão, série, código CETIP, versão vigente por certificado e registros
  lógicos geral/classe. O
  [cadastro CRA de 2026](https://dados.cvm.gov.br/dados/CRA/DOC/INF_MENSAL/DADOS/inf_mensal_cra_2026.zip)
  tem 1194 linhas de classe de setembro (todas as versões) e nenhum código
  em comum com os 99 códigos CRI da amostra; não é fonte de vínculo nesta
  carteira.

| Fonte | SHA-256 |
|---|---|
| PDF 1342523 | 09a54da9b2127e0210324aaa810823e08ccd4ece6c10d0324654f8f57e59f294 |
| FII trimestral 2026 | 7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe |
| FII mensal 2026 | 560adc15b4ac316057b70ec9200816fb4ffcc244004582e5ad9707fafd81c91d |
| CRI mensal 2026 | 46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a |
| CRA mensal 2026 | f298d747f265f87db6dcd5f9aaf5e5063ca20fc266d8729ce06dd61b3fe0a96b |

## Resultado: 99 códigos, 322 lotes

A coluna **Código ativo** do relatório contém 36, 39 e 24 linhas nas
páginas 5, 6 e 7, respectivamente: 99 códigos IF CRI distintos. Todos estão
literalmente presentes também no campo Emissor das 322 posições CRI/CRA
trimestrais; nenhum código sem contraparte em qualquer das duas fontes.
49 códigos têm mais de um lote trimestral, e 50 têm um. O maior agrupamento
tem 19 posições (24A2073778). Não separam-se valores do relatório por lote
nem se inferem tranches: códigos e linhas têm unidades de contagem diferentes.
Uma emissão pode ter mais de uma série/código; as 99 operações chamadas assim
pelo gerencial não autorizam contar 99 devedores ou 99 emissores.

O valor do relatório está em **reais inteiros**, não milhares ou milhões.
A soma das linhas é R$ 2.303.826.888,00, R$ 2 acima do total impresso
R$ 2.303.826.886 (p. 7 e p. 4). O critério é de arredondamento ao real:
diferença absoluta de até R$ 0,50 por código. Não é igualdade em centavos.

| Fonte | CRI/CRA |
|---|---:|
| CVM trimestral, soma das 322 linhas | R$ 2.214.069.365,75 |
| CVM mensal, linha CRI_CRA | R$ 2.303.826.886,37 |
| PDF, total impresso | R$ 2.303.826.886 |
| PDF, soma de 99 linhas | R$ 2.303.826.888 |

O mensal corrobora o total impresso do gerencial (diferença de R$ 0,37),
mas excede a soma trimestral detalhada em **R$ 89.757.520,62** (3,896%
do total mensal). Não há igualdade de saldos entre as duas fontes de posição.
93 códigos são compatíveis com o arredondamento; 6 não são. O saldo trimestral
não deve ser ajustado, completado ou redistribuído pelo valor do PDF.

| Código IF (página PDF) | Lotes CVM | CVM, R$ | PDF, R$ | PDF − CVM, R$ |
|---|---:|---:|---:|---:|
| 21K0906902 (6) | 18 | 123.235.778,83 | 164.926.073 | 41.690.294,17 |
| 21L0866334 (6) | 7 | 51.696.441,00 | 67.114.266 | 15.417.825,00 |
| 24L1786760 (7) | 3 | 19.755.544,01 | 30.235.272 | 10.479.727,99 |
| 26D4874450 (6) | 3 | 39.883.213,72 | 49.962.368 | 10.079.154,28 |
| 21I0798465 (5) | 1 | 7.163.630,86 | 14.327.262 | 7.163.631,14 |
| 24J2335548 (7) | 6 | 42.080.556,67 | 47.007.445 | 4.926.888,33 |

As seis diferenças somam R$ 89.757.520,91. Os 93 códigos restantes explicam
R$ 1,34 líquidos de arredondamento. Não é evidência de perda, erro de
pagamento, atraso ou causa específica para a diferença. A página 3 relata,
por exemplo, R$ 10.046.398 de aquisição VIC FIT, R$ 1.730.385 Hotel
Rosewood, R$ 1.679.791 Hotel Rosewood 2 e R$ 80.948 de alienação VIC 5.
Valores de negociação não são saldos de posição; não os utilize como ajuste
nem suponha que expliquem as seis diferenças.

## Identidade com cadastro de crédito

O código isolado é suficiente para **comparação documental por código
literal** (99/99) mas não para um novo vínculo de risco. O critério estrito
do radar exige código único no cadastro vigente de setembro e coincidência
do CNPJ da emissora, emissão e série, todas positivas. Não substituir
CNPJ/série baseado em alias, nome do produto, valor ou semelhança.

| Estado do cadastro CRI | Códigos | Lotes | Saldo trimestral |
|---|---:|---:|---:|
| Código + chave confirmados | 78 | 232 | R$ 1.711.495.060,56 |
| Chave divergente | 20 | 72 | R$ 440.228.094,99 |
| Sem registro | 1 | 18 | R$ 62.346.210,20 |
| Total | 99 | 322 | R$ 2.214.069.365,75 |

A cobertura estrita por valor é **77,300878%** da posição trimestral, a
mesma quantidade de 232 lotes do radar anterior. Nenhum vínculo adicional.
O relatório pode mencionar Opea enquanto a posição trimestral traz TRUE
ou RBCapital; isso não prova transferência. Exemplo: 21K0906902 (registro
FII 7075 e outros 17) possui chave 12.130.744/0001-00, emissão 1, série 473;
o cadastro CRI contém código com chave 02.773.542/0001-22, emissão 1,
série 473. Permanece divergente. Outro exemplo: 24A2020350 tem série 1 no
trimestral e 39 no cadastro, CNPJ e emissão coincidem. O código 21D0695469
(18 lotes, R$ 62.346.210,20) não consta do cadastro vigente daquele mês.
Não preencher por similaridade ou pela natureza da operação.

### Interseção estrita: candidato documental, não publicação

Exigindo, simultaneamente, código literal presente nas duas fontes,
**todos** os lotes do grupo confirmados por código + chave no cadastro,
soma dentro da tolerância de R$ 0,50 por código e alias da emissora
documentalmente corroborado, a interseção tem **73 grupos, 212 lotes,
R$ 1.550.915.674,30** no trimestre (70,048197% da carteira CRI/CRA
trimestral; PDF R$ 1.550.915.676). A mesma interseção sem recorrer ao alias
tem igualmente 73 grupos; a verificação do alias não adiciona vínculos.
Os 5 grupos de identidade confirmada mas valores divergentes ficam fora
(20 lotes), assim como os 21 grupos sem chave confirmada. Não repartir ou
completar o valor de um grupo com lotes que falharam.

O vínculo de alias é validado por nome e CNPJ do registro geral exato do
certificado vigente. Os seis aliases Opea, Riza, Província, Habitasec, Canal
e Travessia têm nome corroborado diretamente no cadastro CRI. Os sete
grupos Braz.Securities foram confirmados também por nome histórico do
**mesmo certificado e CNPJ** no cadastro de junho: CNPJ 03.767.538/0001-14,
certificado 15E0186329, registro geral 10534 junho v1 declara BRAZILIAN
SECURITIES CIA SECURITIZAÇÃO, e registro 10537 setembro v1 declara BSEC
COMPANHIA DE SECURITIZAÇÃO (classe 18520), por exemplo. Não supõe transferência
de emissor nem generaliza aliases não validados a outros fundos.
Se o alias não corresponder ao nome/CNPJ documentado ou não houver prova,
o grupo não entra na interseção estrita. O código registra a prova por grupo
e distingue divergência de falta de validação. Nenhum vínculo novo foi
liberado ou publicado.

## Mudanças de saldo entre junho e setembro

Na mesma edição ZIP trimestral, junho v1 (registro geral 819, entrega
13/08/2026) tem 311 lotes CRI/CRA, 100 códigos, saldo **R$ 2.143.412.181,65**.
Setembro tem 322 lotes, 99 códigos, **R$ 2.214.069.365,75**, variação agregada
+R$ 70.657.184,10. Dos 98 códigos comuns, nenhum mudou o conjunto de chaves
CNPJ/emissão/série declaradas. Saldo dos códigos comuns variou
+R$ 75.415.911,07; um código passou a constar (24K1488063, R$ 1.990.454,27),
dois deixaram de constar (19E0299199, R$ 3.632.542,92; 22I1423539,
R$ 3.116.638,32). São mudanças em saldos declarados e presença no conjunto,
não compras, vendas, pagamentos nem posições correntes de dezembro.

## Reproduzir

A auditoria independente exige os cinco arquivos exatos acima, não baixa
nada e não grava em banco, não modifica perfil/gate/API/radar. O JSON de
saída traz registros lógicos do FII e do cadastro, chaves e valores por
código, página e linha do PDF, diferenças e lacunas. As fontes divergentes
continuam explícitas; mudança de hash exige nova conferência.

```sh
python3 scripts/auditar_chave_recr11.py \
  --fii-trimestral /dados/inf_trimestral_fii_2026.zip \
  --fii-mensal /dados/inf_mensal_fii_2026.zip \
  --cri /dados/inf_mensal_cri_2026.zip \
  --cra /dados/inf_mensal_cra_2026.zip \
  --pdf /dados/1342523.pdf > auditoria-recr11.json
```

Os testes sintéticos exigem associação por chave, preservam agrupamentos sem
repartir valor, negam chave divergente mesmo com código/valor idêntico e
recusam dados malformados/duplicados. O teste real usa
`FUNDO_FIXTURE_RECR_DIR` (PDF), `FUNDO_FIXTURE_CVM_PAPEL_DIR` (os ZIPs FII)
e `FUNDO_FIXTURE_MXRF_CONCILIACAO_DIR` (os ZIPs CRI/CRA). Executar
`python3 -m unittest discover -s scripts -p 'test_auditar_chave_recr11.py'`.
Foram executados sete testes com as cinco fontes, sem falhas.
