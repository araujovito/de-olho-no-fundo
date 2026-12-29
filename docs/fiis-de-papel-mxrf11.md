# MXRF11 — chave emissão/série verificada em três fontes

## Escopo e fontes

Competência 30/09/2026; CNPJ do fundo `97.521.225/0001-25`. Experimento local, isolado do extrator oficial e da publicação: não altera os registros da CVM, não inventa código em posição não conciliada e não alimenta painel de risco.

| Fonte | Referência e origem | SHA-256 da amostra |
|---|---|---|
| Informe trimestral FII | [ZIP CVM](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip), período 30/09/2026, versão 1; [Fundos.NET 1384720](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1384720), entregue 13/11/2026 18:38, ativo | `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe` |
| Relatório gerencial XP | [Fundos.NET 1367646](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1367646), versão 1, entregue 03/11/2026 às 18:04, ativo; páginas 11–12 | `35da3201d08eca98cadca1c158af67d9aba8be2f7e868ee7f7db943f925ce3a4` |
| Informe mensal de CRI das securitizadoras | [ZIP CVM](https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRI/DADOS/inf_mensal_cri_2026.zip); competência setembro representada pela data 01/09/2026; arquivos geral e classe unidos por CNPJ emissora, identificador certificado, competência e maior versão disponível | `46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a` |

A listagem Fundos.NET por CNPJ foi consultada em 28/12/2026 e confirma classe, data, versão e situação dos documentos. O site da gestora lista uma planilha de fundamentos em 30/09/2026, porém a tentativa de abertura direta do HTML retornou 403; não foi baixada. Não se presumiu estrutura de outro mês. O relatório oficial da competência bastou para o teste.

## Por que o vínculo não pode partir apenas de uma chave

O CSV de ativos do FII declara 98 posições CRI/CRA, totalizando **R$ 3.892.924.050,08**. Não há código CETIP, nome do ativo ou vencimento preenchido nesses registros; a securitizadora emissora, seu CNPJ, emissão e série são campos distintos. 22 posições trazem emissão/série 0/0 (R$ 860.235.507,38); seis securitizadoras aparecem entre elas. 19 pertencem a grupos repetidos e três têm 0/0 mesmo sem repetição. Zero não é identificador.

As páginas 11–12 do relatório gerencial declaram 91 códigos individuais e contêm campos separados para securitizadora, devedor e emissão/série. As linhas extraídas somam R$ 3.892,95 milhões, contra R$ 3.892,92 milhões impressos (diferença R$ 0,03 milhão, soma de valores arredondados). Duas séries estão vazias, e três chaves declaradas repetem-se com códigos diferentes:

| CNPJ emissora | Emissão/série | Códigos que colidem no relatório |
|---|---|---|
| Opea, 02.773.542/0001-22 | 286/1 | 24C1526928 e 25L4477754 |
| Riza, 08.769.451/0001-08 | 148/1 | 24C1690314 e 24C1690313 |
| Bari, 10.608.405/0001-60 | 1/84 | 20G0703191 e 20G0703083 |

A terceira fonte oficial fornece CNPJ emissora, número da emissão, número da série e código CETIP. A existência de um mesmo par em duas bases não é suficiente se o registro da securitizadora também tiver múltiplos códigos; por exemplo, Opea 24/2 tem os códigos 22F1357736 e 22H1697882 no registro CRI. O relatório mostra um código, mas essa informação não identifica inequivocamente qual posição do informe FII é a correspondente.

Os aliases de securitizadoras da tabela foram conferidos pelo código individual no registro CRI da competência e não por semelhança textual. Exemplos explícitos: Bari 24L1853110 → CNPJ 10608405000160; Canal 24E2453531 → 41811375000119; Casa da Pedra 25H1983516 → 31468139000198; Ecoagro 24I2431440 → 10753164000143; Habitasec 21F0211653 → 09304427000158; Opea 24I1345178 → 02773542000122; Riza 24G1557250 → 08769451000108; Vert 21I0605705 → 25005683000109. Alias valida a identidade declarada e ajuda a detectar colisões; não produz elo sozinho.

## Resultado conservador

Só associa quando o trio CNPJ emissora/emissão/série é positivo, tem uma única posição FII e uma única linha no relatório, e o mesmo trio e código tanto aparecem unicamente no cadastro CRI quanto têm vínculo de registro/proveniência. O mesmo código não pode aparecer com chaves diferentes no cadastro ou em várias linhas do relatório. O algoritmo não usa aproximação por nome, devedor, quantidade, valor ou vencimento.

| Estado | Lotes FII | Valor FII (R$) |
|---|---:|---:|
| Associação inequívoca pelas três fontes | 46 | 2.292.907.999,43 |
| Chave FII incompleta (0/0) | 22 | 860.235.507,38 |
| Sem linha no relatório com a chave | 12 | 155.301.063,13 |
| Colisão de códigos no cadastro CRI | 9 | 290.933.692,02 |
| Divergência entre código/chave do cadastro e relatório | 5 | 44.404.364,07 |
| Colisão no relatório | 3 | 209.041.654,69 |
| Chave sem registro oficial CRI encontrado | 1 | 40.099.769,36 |
| **Total** | **98** | **3.892.924.050,08** |

A fração ligada é **58,8994% do valor CRI/CRA do informe**, e as 52 posições restantes continuam sem código atribuído. Uma associação é identificação por chave documentada, não igualdade dos saldos, titularidade verificada, identidade do devedor final, pagamento, risco ou perda. Uma diferença documental não implica inadimplência.

## Reprodução local e limites

A ferramenta exclusiva desta amostra verifica SHA-256 dos três documentos antes de ler, usa o recorte original e falha se a estrutura, quantidade de linhas ou totais forem diferentes. Não envia dados nem escreve no banco. Os arquivos originais não estão no Git. A saída JSON registra o número de registro FII, chave, valor, candidatos conflitantes, página e linha do relatório, códigos e registros de evidência CVM. As aspas nos CSVs CRI são literais na amostra: a leitura usa separação sem reconhecimento de aspas e exige o número exato de campos de todos os registros; a leitura CSV tradicional engolia linhas válidas. A versão mais recente do documento geral é ligada à classe da mesma versão e competência.

```sh
python scripts/auditar_chave_mxrf11.py \
  --fii /caminho/inf_trimestral_fii_2026.zip \
  --cri /caminho/inf_mensal_cri_2026.zip \
  --pdf /caminho/1367646.pdf > auditoria-mxrf11.json
FUNDO_FIXTURE_MXRF_DIR=/caminho/mxrf \
FUNDO_FIXTURE_CVM_PAPEL_DIR=/caminho/fii \
  python -m unittest discover -s scripts -p 'test_auditar_chave_mxrf11.py'
```

Requer Python 3 e `pdftotext` (Poppler). A validação com os 3 arquivos oficiais foi executada e os demais testes cobrem lacunas, colisões, código repetido, versão/competência e ausência de prova. Junho foi validado em uma amostra independente, descrita abaixo. Para adicionar outro período, conferir formato, identidade e resultado antes de habilitá-lo. Nenhum código foi adicionado ao importador Java ou ao painel nesta rodada.

## Validação independente em 30/06/2026

Foi usado o mesmo CNPJ do MXRF11. A listagem Fundos.NET por CNPJ, consultada em
28/12/2026, confirmou os documentos da classe, ambos ativos (AC), versão 1 e
com referência em 30/06/2026. O informe CRI usa 01/06/2026 para representar
o mês de junho.

| Fonte oficial | Documento e entrega | SHA-256 |
|---|---|---|
| Informe trimestral do FII | [ZIP CVM](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip), [Fundos.NET 1290586](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1290586), 13/08/2026 20:15 | `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe` |
| Relatório gerencial XP | [Fundos.NET 1277999](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1277999), 05/08/2026 19:57, páginas 11–12 | `29cd9dde08e25931bd8fcf64b2fb17e3538d8a505e71d475354073e31617f63f` |
| Informe mensal CRI | [ZIP CVM](https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRI/DADOS/inf_mensal_cri_2026.zip), registros gerais e de classe na mesma competência e versão | `46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a` |

O PDF tem 77 linhas com código. Seus valores arredondados somam R$ 3.082,68
milhões, frente a R$ 3.082,65 milhões impressos. Os valores da tabela
abaixo vêm do informe do FII. Os oito aliases de securitizadoras foram
corroborados por códigos do próprio mês. Por exemplo, a linha do relatório
com código `24L2170982` coincide com o CNPJ 10.608.405/0001-60, emissão 43,
série 1 no cadastro de junho.

| Estado | Posições FII | Valor FII (R$) |
|---|---:|---:|
| Associação inequívoca pelas três fontes | 47 | 2.052.969.465,23 |
| Chave FII incompleta | 10 | 352.453.533,77 |
| Sem linha no relatório com a chave | 10 | 152.635.486,53 |
| Colisão de códigos no cadastro CRI | 9 | 241.143.781,24 |
| Colisão no relatório | 3 | 211.254.906,90 |
| Divergência entre o cadastro e o relatório | 2 | 33.427.378,52 |
| Chave sem registro oficial CRI encontrado | 1 | 38.762.850,30 |
| **Total** | **82** | **3.082.647.402,49** |

A cobertura foi de **57,32% das posições e 66,60% do valor CRI/CRA**
declarado pelo FII. As 35 posições restantes ficaram sem código atribuído.
Do lado do relatório, 30 linhas ficaram sem vínculo, incluindo duas da
Bari cuja série está em branco. As colisões de chave completa no relatório
voltaram a ocorrer em Opea 286/1, Riza 148/1 e Bari 1/84. Para cada lacuna,
o JSON mantém o registro do informe, o estado, as linhas candidatas e os
códigos encontrados, quando disponíveis. A associação documenta a identidade
da posição. A cobertura mede o alcance dessas fontes naquela competência.

O seletor aceita as duas amostras verificadas e usa setembro por padrão.
PDF de outra competência ou bytes diferentes dos hashes documentados
interrompem a auditoria. A ferramenta segue local e isolada do importador e
da API. Os 14 testes passaram com as duas amostras oficiais, incluindo a
regressão dos 46 vínculos de setembro.

```sh
python3 scripts/auditar_chave_mxrf11.py \
  --competencia 2026-06 \
  --fii /caminho/inf_trimestral_fii_2026.zip \
  --cri /caminho/inf_mensal_cri_2026.zip \
  --pdf /caminho/1277999.pdf > auditoria-mxrf11-junho.json

FUNDO_FIXTURE_MXRF_DIR=/caminho/setembro \
FUNDO_FIXTURE_MXRF_JUN_DIR=/caminho/junho \
FUNDO_FIXTURE_CVM_PAPEL_DIR=/caminho/fii \
  python3 -m unittest discover -s scripts -p 'test_auditar_chave_mxrf11.py'
```
