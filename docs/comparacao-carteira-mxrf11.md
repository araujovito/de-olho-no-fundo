# MXRF11 | Comparação de saldos entre junho e setembro de 2026

A comparação cobre o recorte CRI/CRA dos informes trimestrais oficiais do
MXRF11 em 30/06/2026 e 30/09/2026. O backend usa os [snapshots de conciliação
revisados](conciliacao-mxrf-por-competencia.md) e compara saldos declarados em
reais quando o código e a chave de emissora, emissão e série coincidem nas duas
competências. As variações são diferenças entre os saldos de fechamento.
Esses informes não permitem atribuir a mudança a compra, venda, amortização
ou reavaliação. Os links e hashes dos ZIPs CVM e relatórios oficiais estão na
[auditoria](fiis-de-papel-mxrf11.md).

## Resultado das amostras oficiais

| Métrica | Junho | Setembro |
|---|---:|---:|
| Posições CRI/CRA no informe | 82 | 98 |
| Posições identificadas pela conciliação | 47 | 46 |
| Posições sem vínculo | 35 | 52 |
| Saldo das 43 posições comparáveis | R$ 2.050.747.085,81 | R$ 2.255.483.444,83 |
| Saldo total CRI/CRA declarado | R$ 3.082.647.402,49 | R$ 3.892.924.050,08 |

Dos **43 códigos comparáveis**, 25 tiveram aumento de saldo, 15 tiveram
redução e 3 permaneceram com o mesmo saldo. O saldo líquido desse conjunto
aumentou em **R$ 204.736.359,02**. O total CRI/CRA declarado aumentou em
**R$ 810.276.647,59**, abrangendo também as posições sem vínculo. Os dois
totais têm coberturas diferentes.

| Maiores reduções de saldo | Junho (R$) | Setembro (R$) | Variação (R$) |
|---|---:|---:|---:|
| `21I0605705` | 75.428.325,97 | 57.186.092,22 | −18.242.233,75 |
| `21D0429192` | 9.214.278,83 | 6.666.095,86 | −2.548.182,97 |
| `23H1074707` | 61.687.607,23 | 59.577.147,95 | −2.110.459,28 |

Três códigos apareceram apenas no conjunto identificado de setembro
(`22J1202552`, `24I1177541` e `24L0003403`). Como não há saldo verificável em
junho, o saldo inicial e a variação ficam nulos. Nenhum código teve saída
confirmada. Quatro códigos perderam o vínculo entre junho e setembro, mas
ainda apresentam indícios em setembro:

| Código | Lacuna em setembro |
|---|---|
| `11F0042226` | Registro 38578 do informe tem a mesma chave, sem linha correspondente no relatório |
| `12E0031990` | Registro 38605 do informe tem a mesma chave, sem linha correspondente no relatório |
| `23C2830001` | O código aparece no relatório. A chave do registro 38497 diverge do cadastro CRI e o registro 38525 tem colisão de candidatos |
| `23C2830002` | O código aparece no relatório, com divergência entre a chave do registro 38569 e o cadastro CRI |

O saldo de cada candidato fica separado do saldo confirmado. Nenhum candidato
é promovido a vínculo por coincidência de valor, nome ou chave incompleta.

## Contrato de API

`GET /api/fundos/papel/MXRF11/carteira/comparacao?de=2026-06&ate=2026-09`

O HTTP 200 contém `ticker`, `de`, `ate` e `comparacao`. Cada período segue
o contrato da conciliação por competência. O campo `comparacao` fica nulo
enquanto uma das duas conciliações estiver pendente, ausente, revogada ou
com fontes divergentes. Ticker ou competência fora do escopo retorna 404.
Competência malformada ou intervalo invertido retorna 400.

Quando os dois snapshots estão revisados, `comparacao` contém `unidadeSaldo`
(`BRL`), `variacaoTotalCriCraReais`, `variacaoComparavelReais`,
`saldoComparavelDeReais`, `saldoComparavelAteReais`, `codigosComparaveis`,
`contagem` por estado e `linhas` ordenadas por código. Se nenhum código
for comparável, os saldos e a variação desse conjunto ficam nulos.

| Estado por código | Como apresentar |
|---|---|
| `AUMENTO`, `REDUCAO`, `SEM_VARIACAO` | Diferença entre saldos identificados com a mesma chave |
| `ENTRADA_DE_SALDO`, `SAIDA_DE_SALDO` | Transição entre saldo zero e positivo, com ambos os saldos declarados e vinculados. Sem ocorrência no par validado |
| `ENTRADA_NO_CONJUNTO_IDENTIFICADO`, `SAIDA_NO_CONJUNTO_IDENTIFICADO` | Código vinculado em um período, sem indício documental no outro. Saldo do outro lado e variação nulos |
| `LACUNA_DE_IDENTIFICACAO` | Código vinculado em um período com menções no relatório ou registros candidatos no outro. Sem saldo confirmado para o lado da lacuna |
| `CHAVE_DIVERGENTE` | Código com chave documental diferente entre os períodos. Variação nula |

Cada linha apresenta `codigo`, `estado`, observações `de` e `ate`,
`variacaoSaldoReais` e, quando pertinentes, `indiciosDe` e `indiciosAte`.
Uma observação confirmada contém `saldoReais`, `chave`, `registroInforme`,
página e linha em `relatorio` e a lista `registrosCri` com registros CSV,
versão e identificador do certificado. Use os links de fonte do período
correspondente e a página do relatório para abrir a evidência. Indícios têm
registros candidatos e menções no relatório. Renderize valores nulos como
indisponíveis e conserve o rótulo de lacuna junto do candidato.

Os testes oficiais usam as mesmas seis entradas documentadas na
[conciliação por competência](conciliacao-mxrf-por-competencia.md#reprodução-dos-testes-de-integração).
As revisões do teste são sintéticas e executadas em PostgreSQL descartável.
