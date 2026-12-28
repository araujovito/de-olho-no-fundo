# Qualidade da distribuição dos FIIs de papel

## Série financeira mensal do MXRF11

Primeiro recorte validado com os relatórios gerenciais oficiais e o informe
mensal da CVM. As quatro competências têm a mesma definição de resultado
financeiro na tabela de fluxo de caixa da gestora. O resultado gerencial inclui
as rubricas descritas na página 4, entre elas ganhos e perdas de capital. A
série mantém lacunas explícitas de DFC, resultado contábil, reservas, declaração
separada e itens não recorrentes.

| Mês | Relatório oficial | Versão | Resultado financeiro (R$) | Distribuição na tabela (R$) | Cobertura financeira |
|---|---|---:|---:|---:|---:|
| Jun/2026 | [1277999, p. 4](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1277999#page=4) | 1 | 50.484.717 | 46.026.953 | 109,69% |
| Jul/2026 | [1307338, p. 4](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1307338#page=4) | 2 | 42.295.763 | 46.478.894 | Indisponível |
| Ago/2026 | [1339341, p. 4](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1339341#page=4) | 1 | 53.197.849 | 56.720.627 | 93,79% |
| Set/2026 | [1367646, p. 4](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1367646#page=4) | 1 | 56.371.759 | 56.720.627 | 99,38% |

Em julho, a tabela mostra média de R$ 0,1010 por cota, e o texto informa um
pagamento de R$ 0,100 por cota em 14/08/2026. A quantidade de cotas na ficha e
na CVM também não reconcilia o evento com o total da tabela. Os dois registros
são preservados e a cobertura e a diferença ficam nulas.

A definição da cobertura é resultado financeiro dividido pelo total
distribuído da tabela para a mesma competência. O cálculo exige distribuição
positiva e corroboração do denominador pelo evento descrito e pelas cotas de
encerramento, com tolerância de R$ 1 no total inteiro do relatório. O resultado
por cota é uma normalização explícita pelo número de cotas de encerramento
corroborado pelo [informe mensal da CVM](https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_2026.zip).
O valor normalizado usa oito casas decimais. O pagamento descrito é um evento
reportado pela gestora, com data-base e data de pagamento separadas.

## Contrato

`GET /api/v1/fundos/papel/{ticker}/dividendos?de=2026-06&ate=2026-09`

A resposta retorna `ticker`, `de`, `ate`, `baseResultado`, `meses` e
`competenciasSemDados`. Cada mês contém fatos publicados em
`declaradoNoRelatorio`, as duas fontes e suas versões, além de
`resultadoFinanceiroPorCotaEncerramento`, `coberturaFinanceira`,
`diferencaFinanceiraReais` e `lacunas`. A cobertura é uma razão sem unidade
e os campos monetários indicam reais ou reais por cota no nome.

Sem parâmetros, o recorte padrão é junho a setembro de 2026. É possível pedir
outro intervalo de até 36 meses, com as duas datas. Cada competência sem
fonte validada entra em `competenciasSemDados`. O catálogo inteiro responde
a esta rota, mas só MXRF11 tem dados neste recorte. Ticker fora do catálogo
retorna 404 e intervalo inválido retorna 400. O contrato Fiagro do RURA11 é
independente.

## Reprodução

A listagem pública do Fundos.NET filtrada pelo CNPJ 97.521.225/0001-25
confirmou as versões ativas usadas. O arquivo [de fatos e fontes](../backend/src/main/resources/dividendos/mxrf11-2026-jun-set.json)
é um recorte editorialmente fixado. A extração local confere os cinco hashes,
o mês da coluna, a identidade, as datas do evento e as cotas da ficha.
Uma nova edição precisa de validação antes de entrar nesse recorte.

```sh
python3 scripts/extrair_dividendos_mxrf11.py \
  --relatorios /caminho/com/os/quatro/pdfs \
  --mensal-cvm /caminho/inf_mensal_fii_2026.zip > /tmp/mxrf11-dividendos.json
cmp /tmp/mxrf11-dividendos.json backend/src/main/resources/dividendos/mxrf11-2026-jun-set.json
```
