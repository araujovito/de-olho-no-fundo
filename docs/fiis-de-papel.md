# FIIs de papel: investigação e conciliação por código (Fase 8)

Investigação feita em 06/12/2026 para decidir como o projeto passa do RURA11 para os maiores FIIs de papel. Fundo de teste: **KNCR11** (Kinea Rendimentos Imobiliários, CNPJ 16.706.958/0001-32), em mar, jun e set/2026. O código que saiu daqui está em `backend/src/main/java/br/dev/deolho/fundo/carteira/fii/`. O modo de extrair, em [metodologia-extracao.md](metodologia-extracao.md). As tarefas, no [roteiro](ROTEIRO.md#fase-8-fiis-de-papel-outros-fundos-nova-06122026).

## Fontes

| Fonte | O que traz | Onde |
|---|---|---|
| Informe mensal de FII (CVM, ODbL) | PL, cotistas, composição do ativo por classe | `FII/DOC/INF_MENSAL`, `inf_mensal_fii_2026.zip` |
| Informe trimestral de FII, arquivo `ativo` (CVM, ODbL) | **cada título**: tipo, emissor (texto com o **código do CRI**), CNPJ do emissor, emissão, série, quantidade, valor em reais | `FII/DOC/INF_TRIMESTRAL`, `inf_trimestral_fii_2026.zip` |
| Relatório gerencial (Fundos.NET, PDF da gestora, não redistribuído) | tabela "Carteira de ativos": nº, tipo, **código do ativo**, devedor, emissor abreviado, indexador, taxas, saldo de aquisição, saldo MTM, % da carteira | ids 1157297 (31/03/2026), 1242367 (30/06/2026) e 1345792 (30/09/2026), todos ativos, versão 1 |

**Diferença para o RURA11.** Os 10 maiores FIIs de papel não entregam CDA: nas listagens do Fundos.NET desde jan/2025 há zero CDAs, de 22 a 26 relatórios gerenciais e de 7 a 10 informes trimestrais estruturados por fundo. A carteira título a título vem do informe trimestral da CVM. E esse informe traz o **código do título**, que o relatório da Kinea também imprime. No RURA11 não havia chave comum: a conciliação ligava por taxa, valor e %PL, em cinco etapas.

**Quais fundos.** Ranking pelo PL de out/2026 no informe mensal, entre os FIIs listados em bolsa com CRI + CRI/CRA ≥ 50% do ativo (127 fundos): KNCR11 (R$ 12,6 bi), KNIP11 (7,5), MXRF11 (5,2), KNHY11 (3,1), Iridium CRI (2,9), KNUQ11 (2,6), RECR11 (2,3), HCTR11 (2,3), KNSC11 (2,1), CVBI11 (1,6). O código de negociação veio do ISIN e precisa ser conferido. Cinco dos dez são da Kinea. O critério de 50% e o corte em dez são escolhas desta investigação, não da CVM.

## Resultado atualizado (28/12/2026, extrator com ordem impressa)

A leitura automatizada dos três PDFs oficiais agora preserva todas as linhas impressas e corrige a contagem manual da investigação inicial abaixo: o CRI 26C3045601 (Crediblue – 159) está nos três relatórios. As 91, 94 e 114 linhas da carteira incluem os ativos não CRI, que ficam fora do motor. Na tabela de setembro há ainda duas linhas de CRI explicitamente marcadas “Múltiplos³” (R$ 89,0 mi); conservadas separadamente, sem forçar associação por código.

| Trimestre | Linhas CRI com código | Lotes CVM CRI/CRA | Igual | Deslocamento comum | Repartição entre códigos | Diverge | Sem lote | Valor CVM ligado por código |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| mar/2026 | 88 | 140 | 82 | 0 | 2 | 4 | 0 | 94,84% |
| jun/2026 | 91 | 147 | 87 | 0 | 0 | 4 | 0 | 94,66% |
| set/2026 | 107 | 153 | 21 | 60 | 0 | 12 | 14 | 96,71% |

Ligação por código não prova igualdade de valor ou de tranche. O denominador é todo o valor CRI/CRA declarado no informe trimestral; códigos ausentes/ambíguos permanecem no denominador, com motivo. Os quatro casos persistentes seguem sem causa documental demonstrada. O deslocamento comum é uma classificação descritiva, não confirmação de que a diferença se deve a datas. O lote 26C3045601 tem linha no gerencial e em setembro é uma das divergências adicionais.

Fontes PDF de controle (não versionadas no Git):
- [Março](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1157297): SHA-256 c87caa4b03427ca2165085ad3bed5aec68c09e36080a415452c46e7ba3fb9ebf.
- [Junho](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1242367): SHA-256 7c67f6543217cde83c9b4edb950c44c498a58f308b7710cfeb5c124dd34a7ee6.
- [Setembro](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1345792): SHA-256 111a8eb1bab3062608732b77ed73bc8dd7fbded6d156f87c5a1f70a25cf3f4ea.

A capa confirma ticker, CNPJ e data patrimonial antes da conciliação; a versão mais recente do informe naquela data é selecionada. Ainda não há publicação, ingestão automática de PDFs, persistência do resultado conciliado nem API pública; metadados do relatório devem vir da listagem oficial verificada.

## Resultado inicial nos três trimestres (histórico, supersedido pela seção acima)

Motor `ConciliacaoPorCodigo` rodado sobre as linhas da tabela do relatório (texto do PDF, nesta investigação) e os lotes CRI/CRA do informe trimestral da mesma data. Tranches com cada classificação:

| Trimestre | Linhas do relatório com código | Lotes CRI/CRA no informe | Igual | Deslocamento comum | Repartição entre códigos | Diverge | Sem lote no informe | Valor do informe ligado pelo código |
|---|---|---|---|---|---|---|---|---|
| mar/2026 | 87 | 140 | 81 | 0 | 2 | 4 | 0 | 94,8% |
| jun/2026 | 90 | 147 | 86 | 0 | 0 | 4 | 0 | 94,6% |
| set/2026 | 106 | 153 | 21 | 60 | 0 | 11 | 14 | 96,6% |

Em mar e jun, **todo código que liga fica dentro do arredondamento do relatório** (±R$ 0,05 mi), exceto as quatro divergências persistentes e o par do EZ Tower em março. Por isso a tolerância de "igual" é o arredondamento, sem calibrar. O valor que não liga é, sobretudo, compromissada (abaixo).

## As diferenças, por tipo

### 1. Deslocamento comum (set/2026)

Em set/2026, 60 posições divergem pouco e na mesma direção: a razão relatório ÷ informe fica entre 1,0012 e 1,0028, com mediana de **1,00178**, medida em 64 posições. Quase todas são CRIs de CDI. Em mar e jun, nenhuma.

- **Leitura:** as duas fontes calcularam o valor em datas diferentes. Uma razão uniforme é compatível com alguns dias úteis de juros, e não com troca de posição.
- **O que não se sabe:** o informe não diz a data de cálculo. A explicação é inferência, não fato documentado.
- **No motor:** a razão mediana é medida no próprio documento. Uma posição dentro dela, com faixa de ±0,15% mais o arredondamento, vira `DESLOCAMENTO_COMUM`. Os dois valores continuam visíveis, mas a posição não entra no livro como divergência.
- **Parâmetros:** a faixa, o limite de 1% para entrar na medida, o mínimo de 10 posições e a fração mínima de 25% foram tirados deste único trimestre. Avaliar fora da amostra é critério de aceite da Fase 8.

### 2. Mesmo código em duas tranches (CashMe 180, set/2026)

O relatório traz o código 26H4361238 em duas linhas: "CashMe – 180 – Sênior" (CDI+, R$ 104,5 mi) e "CashMe – 180" (IPCA+, R$ 41,7 mi). O informe traz dois lotes do mesmo código, emissão 180, série 1: R$ 58,66 mi e R$ 44,99 mi. O KNUQ11 tem outros R$ 8,1 mi do mesmo código.

O motor reparte os lotes entre as linhas. Cada lote vai para exatamente uma linha, e fica a repartição que fecha mais linhas no arredondamento; havendo empate, fica a de menor diferença total.
- **Resultado no CashMe:** os dois lotes vão para a sênior (R$ 103,65 mi contra 104,5: diverge em R$ 0,85 mi), e a tranche IPCA fica `SEM_LOTE_NO_INFORME`.
- **Limite:** quando a diferença não fecha, a repartição é a melhor disponível, não a prova de que o lote é daquela tranche.
- **Teto:** acima de 4.096 combinações (linhas ^ lotes), o grupo é comparado só pela soma (`POR_SOMA`, tranches `NAO_REPARTIDA`). O motor não lança exceção nem corta a busca em silêncio. O motor do RURA11 lança exceção acima do teto, e um teste aleatório que caía nesse caso falhava de vez em quando.

### 3. Repartição entre códigos (EZ Tower, mar/2026)

Dois códigos do mesmo devedor (17I0141606 e 17I0141643, "Ed. EZ Tower"):
- o relatório traz R$ 294,0 mi em cada;
- o informe traz R$ 378,8 mi e 209,2 mi;
- as somas batem: 588,0 nos dois lados.

Em jun/2026, os dois lados já trazem a mesma repartição. No motor, os códigos de uma linha que ainda divergem são agrupados pelo nome normalizado do devedor. Se a soma de todos os códigos do devedor cabe na tolerância, eles viram `REPARTICAO_ENTRE_CODIGOS`.

### 4. Divergências persistentes (os três trimestres)

Em R$ mi, relatório (saldo MTM) × informe, mar / jun / set/2026:

| Código | Devedor | Relatório | Informe | Observação |
|---|---|---|---|---|
| 24H2231338 | HSLG – BTS Meli | 61,7 / 61,7 / 61,8 | 30,9 / 30,9 / 30,9 | Informe com **27.500 unidades e R$ 30.866.747,89 idênticos** nos três trimestres; relatório ≈ 2×. |
| 20J0812325 | Autonomy – Ed. Luna | 118,7 / 120,2 / 122,9 | 75,6 / 76,5 / 78,1 | Dois lotes (50.000 e 37.500 unidades). O KNSC11 declara outros 37.500 (R$ 33,5 mi em set). |
| 20A0797060 | Ed. Concórdia | 89,9 / 86,6 / 83,5 | 66,5 / 64,0 / 61,7 | Seis lotes. |
| 20B0820360 | RBR Log | 11,1 / 10,6 / 10,1 | 8,4 / 8,0 / 7,6 | |

Três dos quatro são da mesma emissão (Riza, ex-Virgo, emissão 4, séries 65, 78 e 134). Hipóteses testadas e descartadas:
- **data:** a diferença se repete nos três trimestres;
- **saldo de aquisição × MTM:** nessas linhas as duas colunas do relatório quase coincidem;
- **FII investido:** os três FIIs do KNCR11 (Castello Branco, Logístico DI+, Brookfield Ed. Sigma) não são essas operações, e o outro fundo com o CRI Autonomy é o KNSC11, que o KNCR11 não tem;
- **valor parado no informe:** só o HSLG repete o valor (3 dos 98 códigos de set têm valor idêntico ao de jun).

**Em aberto.** Nenhum documento público olhado explica as quatro. Terceira fonte candidata: a demonstração financeira anual do KNCR11, que lista os CRIs, como a DF serviu de gabarito no RURA11 ([auditoria-df-2026-06.md](auditoria-df-2026-06.md)). Outra via: pergunta ao RI da gestora. Até lá, ficam como `DIVERGE`, com os dois valores.

Em set/2026 divergem também, por pouco e sem acompanhar o deslocamento:
- Partage (IPCA): 8,0 × 8,8;
- Even Estoque: 116,4 × 116,9;
- São Benedito: 16,7 × 17,7;
- VISC Midway: 41,5 × 41,7 e 62,3 × 62,5;
- JHSF Malls II: 423,8 × 429,5, o relatório abaixo do informe, ao contrário do deslocamento;
- CashMe sênior.

### 5. Sem par

- **Lotes do informe sem linha no relatório.** São sobretudo **compromissadas do Bradesco lastreadas em CRI**: o emissor traz "(COMPROMISSADA)" e o relatório trata a operação como caixa. Em set, R$ 203,8 mi (14C0138075); em mar, 5 lotes. Há também CRIs comprados em set/2026 que o relatório ainda não traz (Liqi 26I4030511 e 26I4031297, ~R$ 62 mi; Província 26E3078471 e 26E3078556, ~R$ 26 mi) e um lote da Vert (26C3045601), que está no informe em mar, jun e set e em nenhum dos relatórios. Motivos no motor: `COMPROMISSADA` ou `CODIGO_FORA_DO_RELATORIO`.
- **Linhas do relatório sem lote no informe, só em set/2026.** A família JFL (Opea: Ed. JFL125, JML747 e AVNU, 11 linhas, R$ 375,0 mi) e o HGBS Araraquara (2 linhas, R$ 108,6 mi) estão no relatório de set e não no informe de set; em mar e jun, a JFL está nas duas fontes. Não se sabe se a posição saiu ou se o informe a omitiu: o informe mensal de set/2026 não ajuda a decidir (ver a conferência abaixo).

### Conferência entre os dois informes da CVM

A soma dos lotes CRI/CRA do informe trimestral contra os campos `CRI` + `CRI_CRA` do informe mensal do mesmo mês:

| | mar/2026 | jun/2026 | set/2026 |
|---|---|---|---|
| Trimestral, soma dos lotes CRI/CRA | 8.735,8 | 8.866,1 | 8.869,4 |
| Mensal, CRI + CRI_CRA | 8.836,0 | 8.965,8 | 8.969,1 |
| Diferença | −100,2 | −99,7 | −99,7 |

A diferença é estável e não está explicada. Na extração, a regra entra como verificação **informativa** (não bloqueia): uma mudança brusca nela indica erro de leitura ou informe trocado.

## O motor (`carteira.fii`)

| Classe | Papel |
|---|---|
| `CodigoDoTitulo` | valida o código (CRI: `AAMnnnnnnn`, com a letra do mês de A a L; CRA: `CRA` + 8) e o extrai do campo Emissor; com dois códigos no texto, não extrai nenhum |
| `LoteInforme` | linha do arquivo `ativo`: código, emissor como veio, quantidade, valor em reais e origem (arquivo e linha), única |
| `LinhaRelatorio` | linha da tabela com código: ordem impressa (única), devedor, indexador, valor em R$ mi como impresso (a escala dá o arredondamento) e origem |
| `ConciliacaoPorCodigo` | as cinco regras acima, nesta ordem: ligação pelo código, repartição das tranches, deslocamento comum, repartição entre códigos, diverge |
| `ResultadoPorCodigo` | grupos por código (tranches e lotes), lotes sem linha com motivo, deslocamento medido e a fração do informe ligada |

**Garantias, testadas:**
- **Exemplos** com os números reais acima (`ConciliacaoPorCodigoTest`, 27 casos, incluindo as bordas do arredondamento, do teto, do mínimo de posições e da fração mínima).
- **Propriedades** com jqwik:
  - cada lote aparece exatamente uma vez no resultado, e só no grupo do seu código;
  - permutar linhas e lotes não muda o resultado;
  - lotes que somam o valor impresso dão "igual".
- **Mutação:** o pacote entra no PITest do CI.

**O que o motor não faz:**
- não lê PDF nem CSV (isso é a extração, ver a metodologia);
- não escolhe entre os dois valores;
- não procura subconjuntos de códigos de um devedor, só a soma de todos os que divergem;
- não usa emissão e série do informe para separar tranches. Elas seriam evidência a mais; no CashMe as duas tranches têm a mesma série no informe.
