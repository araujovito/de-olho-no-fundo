# KNSC11 — teste independente do perfil de conciliação

## Fontes, recorte e identidade

- CNPJ 35.864.448/0001-38, ticker KNSC11, competência 30/09/2026.
- [Relatório gerencial no Fundos.NET (1345803)](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1345803): versão 1, situação ativa (AC), entregue em 09/10/2026 às 18:52 segundo a listagem do fundo consultada em 28/12/2026. Capa confirma classe, CNPJ e cota patrimonial na competência. PDF de 19 páginas, SHA-256 `615a64551991cf578726f0bec3cde5cb4bac3f14fee56a91516c6996fd062158`.
- [Informe trimestral de FII, CVM](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip): mesma classe e data de referência; versão 1 (entregue em 13/11/2026), maior versão disponível para o trimestre no ZIP, SHA-256 `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe`. O valor não deve ser confundido com patrimônio líquido.
- Os documentos originais não são versionados no Git. Teste de integração opcional com `FUNDO_FIXTURE_KNSC_DIR` (PDF salvo como `1345803.pdf`) e `FUNDO_FIXTURE_CVM_PAPEL_DIR` (ZIP acima).

## Validação do leitor fora da amostra

A tabela das páginas 6–7 possui ordem numerada sem título de coluna, seguida de ATIVO, código, devedor, emissor, indexador, duas taxas, dois saldos e percentual. O perfil `KINEA_CRI`, criado com o KNCR11, passou **sem alteração do layout** nesta competência. Não significa compatibilidade automática com qualquer mês: se o cabeçalho ou a ordem mudar, o extrator deve ser revalidado. A ordem impressa 1–86 e o total foram verificados no PDF original; 86 linhas extraídas, soma MTM de R$ 2.086,4 milhões, total impresso de R$ 2.086,4 milhões. A descrição da linha 46 é distribuída em três linhas visuais e foi reconstruída, mantendo seu código e o MTM de R$ 2,5 milhões.

84 linhas do relatório são CRI. As duas restantes são LCI e caixa, excluídas da conciliação de CRI. Entre os CRIs, 75 linhas têm código individual e nove trazem indicação de códigos múltiplos, somando R$ 271,2 milhões. A nota da página remete à planilha de fundamentos; ela não foi consultada nesta rodada. Não houve associação por nome de devedor.

## Resultado da conciliação

| Métrica (30/09/2026) | Resultado |
|---|---:|
| Total CRI no relatório (MTM) | R$ 1.870,0 milhões |
| Valor CRI/CRA no informe trimestral (149 lotes) | R$ 2.021.670.501,09 |
| Valor informado com código ligado (104 lotes) | R$ 1.570.957.856,33 |
| Cobertura por valor informado | 77,7059% |
| Valor informado sem ligação individual (45 lotes) | R$ 450.712.644,76 |
| Tranches com valores compatíveis no arredondamento | 73 |
| Tranches com divergência | 2 |
| Linhas do relatório sem código individual declarado | 9 |

A cobertura é a fração do valor oficial trimestral com código ligado à linha individual do relatório; nem a cobertura nem as classificações confirmam titularidade, saldo equivalente, garantia, devedor final ou risco. As duas divergências, sem causa documental demonstrada:

- `20J0812343`: R$ 28,5 milhões no relatório versus R$ 19.759.141,95 no informe.
- `24E1318751`: R$ 25,4 milhões no relatório versus R$ 6.163.015,66 no informe.

Não atribuir os 45 lotes sem ligação a algum dos nove agrupamentos sem a evidência individual da planilha oficial referente à mesma competência. Não usar o total trimestral como medida de perda, inadimplência ou atraso.

## Escopo e testes

O método `conciliarKnsc` compartilha o motor e seleciona somente o informe da classe KNSC11 na data exata da capa. Não cria endpoint público, armazenamento novo ou download automático. Os metadados de origem (ID, versão e competência) devem vir da listagem oficial; a capa é uma verificação adicional.

Teste com PDF e ZIP reais verifica 86 linhas, soma, continuidade, reconstrução de texto, 149 lotes contabilizados, 75 tranches individuais, agrupamentos e valores, divergências e cobertura exata. Outros testes verificam rejeição do CNPJ incorreto, data distinta e capa de outro fundo; uma posição sintética sem código mantém o valor no denominador e reduz a cobertura. Regressões do KNCR11 e arquitetura foram executadas junto da validação.

## Expansão para três trimestres e correção de layout

Listagem oficial e PDF do KNSC11 confirmam também os gerenciais abaixo, todos versão 1/AC,
com a mesma classe e data patrimonial do informe trimestral correspondente.

| Referência | Relatório Fundos.NET | Entrega (Brasília) | SHA-256 PDF |
|---|---|---|---|
| 31/03/2026 | [1157302](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1157302) | 08/04/2026 20:52 | `eee9ae40668909f863c7285947920144fd9b49bd84dbfcdf00cb9315bcbacf97` |
| 30/06/2026 | [1242374](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1242374) | 08/07/2026 18:40 | `f3b442712f15f0efc5b9186236e91805eff8ec94dfa0a3984a43b63c18378378` |
| 30/09/2026 | [1345803](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1345803) | 09/10/2026 18:52 | `615a64551991cf578726f0bec3cde5cb4bac3f14fee56a91516c6996fd062158` |

A segunda página da carteira do gerencial de março imprime "CÓDIGO DO ATIVO" na mesma linha
entre ATIVO e DEVEDOR IMOBILIÁRIO. Antes, essa página era omitida: 47 linhas e soma divergente
de R$ 700,9 milhões; a verificação de ordem e soma recusou corretamente a conciliação.
Agora o perfil KINEA_CRI reconhece a sequência alternativa exata, sem afrouxar o teste de colunas,
ordem impressa ou total. Março: 92 linhas, soma de MTM R$ 1.965,8 mi versus total impresso
R$ 1.964,7 mi (compatível com o arredondamento de 92 linhas); junho: 95 linhas, soma R$ 1.938,4 mi
versus R$ 1.939,1 mi. Nenhum agrupamento de código múltiplo nesses dois meses;
setembro tem nove agrupamentos, mantidos sem vínculo individual.

| Referência | Lotes CVM | Ligados por código | Total CRI/CRA CVM (R$) | Ligado (R$) | % do valor | Lotes sem linha/falta de chave | Tranches iguais / divergentes |
|---|---:|---:|---:|---:|---:|---:|---:|
| mar/2026 | 130 | 129 | 1.736.640.006,02 | 1.736.636.706,02 | 99,999810% | 1 / 0 | 87 / 2 |
| jun/2026 | 144 | 143 | 1.775.262.838,57 | 1.775.259.538,57 | 99,999814% | 1 / 0 | 91 / 2 |
| set/2026 | 149 | 104 | 2.021.670.501,09 | 1.570.957.856,33 | 77,705930% | 45 / 0 | 73 / 2 |

Há R$ 3.300 do informe sem linha com código em março e junho; não é calote ou perda. Setembro:
R$ 450.712.644,76 sem ligação individual. Não atribuir a redução de cobertura de setembro a
qualquer causa não documentada. Total de CRI do relatório em março R$ 1.768,1 mi; junho R$ 1.804,5
mi; setembro R$ 1.870,0 mi. Ligação por código não certifica igualdade dos valores ou titularidade.

A V23 permite guardar os snapshots KNSC11 sem alterar RURA11 nem liberar o JSON cru. O gate
separado e a consulta pública **somente após revisão explícita** estão documentados em
[contrato do resumo revisado](conciliacao-fii-papel-resumo-revisado.md).
