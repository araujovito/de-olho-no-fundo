# Conciliação documental do KNUQ11

O KNUQ11 tem CNPJ 42.754.362/0001-18. Os relatórios gerenciais declaram códigos
individuais na coluna **Código do ativo**. O informe trimestral estruturado
inclui esses códigos no campo Emissor das posições CRI/CRA. O perfil KNUQ
verifica o código como uma palavra inteira na região dessa coluna, pois em
algumas linhas o PDF agrupa código e devedor no mesmo trecho de texto. Os
saldos usam a coluna **MTM**, em milhões de reais no relatório. A revisão
preserva a ordem impressa, confere o número de linhas e verifica o total
contra a soma com tolerância para o arredondamento do próprio relatório.

## Fontes conferidas

A listagem pública do Fundos.NET por CNPJ em 28/12/2026 indicou os documentos
abaixo na versão 1, ativos (AC) e com referência na data de fechamento.

| Competência | PDF oficial e entrega | Informe trimestral e entrega | SHA-256 do PDF |
|---|---|---|---|
| 31/03/2026 | [1157303](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1157303), 08/04/2026 20:56 | [1190873](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1190873), 14/05/2026 13:53 | `effdb9ba1ad1436610dc9696650f0c12ade64185235200fd095bc6f50beb1af2` |
| 30/06/2026 | [1242377](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1242377), 08/07/2026 18:41 | [1292928](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1292928), 14/08/2026 16:45 | `b9f0734322f4330ea8f0156e2f6e4609de220aa7a3308dc3c8162b29a551eb96` |
| 30/09/2026 | [1345808](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1345808), 09/10/2026 18:56 | [1383538](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1383538), 13/11/2026 16:12 | `d7a866d255e85209e42bfe5ba43c1ec8c5e0e6485ceec38633b12570d91ee4eb` |

O [ZIP trimestral da CVM](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip)
usado nos testes tem SHA-256
`7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe`.
Os originais ficam fora do Git.

## Resultado por competência

| Competência | Lotes CVM ligados / total | Saldo ligado no informe (R$) | Total CRI/CRA do informe (R$) | Linhas agrupadas no PDF |
|---|---:|---:|---:|---:|
| 31/03/2026 | 147 / 147 | 1.895.117.926,12 | 1.895.117.926,12 | 0 |
| 30/09/2026 | 132 / 171 | 1.722.973.357,95 | 2.009.569.279,3565 | 5 |

Em março, a linha de código `24D5115405` no relatório ficou sem lote
correspondente no informe. Em setembro, os 132 lotes ligados têm 73 códigos
distintos. Os 39 lotes sem linha individual no PDF somam R$ 286.595.921,4065.
As cinco linhas identificadas como “Múltiplos” na tabela do relatório
somam R$ 214,0 milhões e permanecem agrupadas, sem repartir o saldo entre
códigos. O saldo de CRI somado nas linhas do relatório de setembro é
R$ 1.949,0 milhões. A cobertura por valor do informe é 85,7384%.

Em junho, a tabela oficial salta da linha 66 para a 68 na página 7. A
verificação de continuidade bloqueia a conciliação por essa lacuna impressa,
inclusive quando o PDF é válido, pertence ao fundo e tem a data correta.
O arquivo pode ser coletado para auditoria. A conciliação depende de uma
fonte vigente que passe nas verificações documentais.

## Operação e testes

```sh
./scripts/importar-relatorios-fii-papel.sh --ticker=KNUQ11 --conciliar 2026-03-31 2026-09-30
```

A V30 permite a persistência interna no fluxo Kinea. O contrato
`GET /api/fundos/papel/KNUQ11/conciliacao` consulta o trimestre mais recente
importado. O resumo depende de [revisão humana explícita e fontes vigentes](conciliacao-fii-papel-resumo-revisado.md).
Para a revisão do KNUQ11, use `--fundo.ticker=KNUQ11` e os hashes exatos do
snapshot e das duas fontes. A cobertura descreve o alcance da associação
documental. Uma lacuna de cobertura não recebe classificação de risco.

Os testes de amostra usam `FUNDO_FIXTURE_KNUQ_DIR` com os três PDFs oficiais
nomeados pelo ID e `FUNDO_FIXTURE_CVM_PAPEL_DIR` com o ZIP da CVM. Em banco
local descartável, `FUNDO_PG_TEST_URL` ativa o teste de migração, revisão
simulada e contrato HTTP. A perda da situação ativa do PDF retira o resumo.
