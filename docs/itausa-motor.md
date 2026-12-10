# Motor da holding: conciliações e soma das partes (Itaúsa, 3T26)

Fases I3 e I4 do [roteiro da Itaúsa](ROTEIRO-itausa.md), 10/12/2026. O motor compara o que documentos diferentes
dizem sobre o mesmo fato e mostra a diferença como dado. Também refaz a soma das partes só com o que a Itaúsa
publica.

- Regras puras: `backend/src/main/java/br/dev/deolho/fundo/holding/`, sem Spring, banco nem HTTP. O pacote tem regra
  própria no `ArquiteturaTest` e entra no PITest.
- Gravação e API: `HoldingsGravadas`, `HoldingsCvm`, `HoldingsController` e `ImportarMotorHolding`, na raiz. A tabela
  é a `V23__motor_da_holding.sql`.
- Recursos versionados: `backend/src/main/resources/holding/itausa-2026-09-30/`.
- Importação: `HOLDING_DADOS=~/Documents/de-olho-no-fundo-dados ./scripts/importar-holding.sh`.
- Recorte de teste: `backend/src/test/resources/itausa/i3-motor/`, com a atribuição no README.

## Fontes

| Fonte | O que entra | Rótulo na API |
|---|---|---|
| CVM, `itr_cia_aberta_2026.zip` (SHA-256 `0722205f…bd500`) | conta 3.04.06 da DRE individual da Itaúsa; contas 6.02.07 e 6.03.03 da DFC individual (método indireto); lucro atribuído aos controladores de cada investida (DRE consolidada); versão, ID, entrega e link pelo índice | `CVM, ITR individual` / `CVM, ITR consolidado` |
| CVM, `fre_cia_aberta_2026.zip` (SHA-256 `7341c6db…8431`) | participação declarada em cada sociedade, FRE 2026 v2 (ID 159348, entregue em 03/07/2026) | `CVM, FRE` |
| PDF do ITR de 30/09/2026 da Itaúsa, ID 162174, v1, entregue em 09/11/2026 (SHA-256 `e3e44d50…ae1f`) | notas 12.2, 12.2.1, 12.2.3, 12.3 e 12.4, páginas 60 a 65 | `CVM, nota explicativa` |
| O mesmo PDF, Relatório da Administração anexado (páginas 22 a 40 do PDF) | participação na Aegea, proventos do fluxo de caixa, soma das partes de 30/09 | `gerencial, RI` |
| [Quadro "Valor do portfólio e desconto"](https://ri.itausa.com.br/informacoes-financeiras/valor-do-portfolio-e-desconto/), recorte de 30/10/2026 | soma das partes de 30/10, com as participações. Os números são os de [itausa-e-investidas.md](itausa-e-investidas.md) | `gerencial, RI` (sem SHA-256: a página é atualizável e não foi guardada) |

A página citada é a do PDF gerado pela CVM, contada a partir da capa. A página impressa no rodapé ("PÁGINA: 59 de 90")
é a física menos um. O leitor reconhece cada página pelo rodapé, e não pela posição no arquivo. Por isso o mesmo código
lê o PDF de 91 páginas e o recorte de nove.

## Divergência com o roteiro: a tabela da nota não tem texto

O roteiro pede a extração da tabela de investimentos por posição das palavras, como no relatório gerencial do RURA11.
No ITR 3T26 da Itaúsa isso não é possível. As tabelas 12.2 (movimentação) e 12.3 (reconciliação) são desenho vetorial:
cada número é um contorno, e as investidas aparecem como logotipos. Nem `pdftotext` nem o PDFBox devolvem um número
da tabela. O PDF das notas anexado ao XML do pacote tem o mesmo desenho, e o XML não traz as notas em texto.

O que foi feito:

1. **Transcrição em recurso versionado**: `nota-12-2-movimentacao.csv` (página 60) e `nota-12-3-reconciliacao.csv`
   (página 63). Os valores ficam como impressos: parênteses para negativo, traço para movimento nulo declarado e
   célula vazia para ausente.
2. **Autoverificação bloqueante** (`VerificacoesNota`). Uma transcrição com um número errado é recusada; o teste
   troca 190 por 19 e vê três regras reprovarem.

   | Regra | O que confere |
   |---|---|
   | `colunas-fecham` | saldo em 31/12/2025 + movimentos = saldo em 30/09/2026, nas 10 colunas |
   | `total-por-linha` | soma das investidas = coluna Total, nas 9 linhas de saldo e movimento |
   | `soma-contra-3.04.06` | soma do resultado de participação societária = conta 3.04.06 do CSV individual, acumulada em 9M26: **15.039 = 15.039** (R$ milhões), com tolerância de meio milhão por parcela arredondada |
   | `reconciliacao-percentual` | PL × % = participação, dentro do arredondamento impresso |
   | `reconciliacao-componentes` | participação + não realizados + outros + mais-valia + ágio = saldo contábil |
   | `reconciliacao-contra-movimentacao` | saldo contábil da 12.3 = saldo final da 12.2 |
3. **Vigia informativa** (`tabela-12.2-sem-camada-de-texto`): avisa se um ITR futuro trouxer os números no texto.
   Nesse caso, a transcrição deve dar lugar à leitura por palavras.

Os números que têm camada de texto são tirados do PDF por expressão regular sobre o texto remontado pela geometria.
Cada um é uma regra bloqueante (`trecho-*`):

- 13,98% da Aegea (p. 62);
- 30,61% da Alpargatas (p. 62, conferido contra a 12.3);
- 37,52% do Itaú (p. 65);
- 14,0% da Aegea no RI (p. 22);
- R$ 5.564 mi e R$ 3.330 mi (p. 29);
- valor líquido e valor da Itaúsa em 30/09 (p. 22);
- R$ 5.411 mi e R$ 822 mi da Aegea (p. 31);
- R$ 183.118 mi do Itaú com a IUPAR (p. 61).

## Causas declaradas

Uma divergência só fica **com causa declarada** quando um documento declara a causa. As causas ficam em
`causas-declaradas.csv`, cada uma com o trecho exato e a página. A importação procura o trecho naquela página do PDF e
recusa tudo se não o encontrar (`causa-*`). O teste acrescenta uma causa inventada para a Alpargatas e vê a recusa. O
motor não deduz causa: se nenhuma estiver declarada, o estado é **divergente sem causa**.

## Estados

`conciliado`, `divergente-com-causa-declarada` e `divergente-sem-causa` são os estados do roteiro. Dois estados a mais
marcam o que não é comparação, e nenhum deles vira zero:

- `sem-fonte-para-comparar`: um dos lados não existe em dado aberto, e o motivo é dado. A Copa Energia não tem
  registro na CVM. IUPAR, Itautec e Águas do Rio não têm ITR de 30/09/2026 nos dados abertos. A ITH Zux Cayman fica no
  exterior.
- `nao-se-aplica`: o próprio documento declara que a comparação não cabe. A NTS "é reconhecida como ativo financeiro,
  não sendo avaliada pelo Método de Equivalência Patrimonial" (p. 40).

## Tolerâncias (da precisão impressa)

| Conciliação | Tolerância | Por quê |
|---|---|---|
| Participação | meia unidade da última casa da fonte menos precisa (13,98% × 14,0% → 0,05 p.p.; 13,27% × 13,98% → 0,005 p.p.) | o número impresso já está arredondado |
| Equivalência | R$ 0,5 mi + \|lucro\| × 0,005 p.p. | a nota arredonda para R$ milhões, e o percentual tem duas casas |
| Proventos | R$ 0,5 mi | o RI imprime em R$ milhões |

## Resultado do 3T26 (9M26, R$ milhões)

### Participação

| Investida | FRE (03/07/2026) | Nota (30/09/2026) | RI | Estado FRE × nota |
|---|---:|---:|---:|---|
| Aegea | 13,27 | 13,98 (p. 62) | 14,0 (30/09, p. 22; e 30/10) | divergente com causa declarada: aporte de agosto, "de 12,82% para 13,98%" (p. 62) |
| Alpargatas | 30,16 | 30,61 (p. 63) | 30,6 (30/10) | divergente sem causa (+0,45 p.p.) |
| Dexco | 37,75 | 37,74 (p. 63) | 37,7 (30/10) | divergente sem causa (−0,01 p.p.) |
| Itaú Unibanco | 37,52 | 37,52 (p. 65) | 37,5 (30/10) | conciliado |
| IUPAR, Motiva, Copa, Itautec, ITH | iguais | iguais | — | conciliado |
| NTS | 8,50 | — | 8,5 (30/10) | FRE × RI conciliado |

Todas as comparações nota × RI estão conciliadas. A nota diz "de 12,82% para 13,98%", porque soma os aportes de
fevereiro a março e o de agosto. O RI diz "de 13,3% para 14,0%", só o de agosto. Os dois pontos de partida são de
datas diferentes, e cada documento declara o seu.

Na Alpargatas, a nota 12.2.3 descreve compras de março a junho de 2026 e diz que os 30,61% desconsideram as ações em
tesouraria. Ela não compara esse número com o do FRE. Por isso o estado fica sem causa.

### Equivalência por investida

O lucro é o atribuído aos controladores na DRE consolidada do ITR (3.11.01; no Itaú, 3.09.01). O percentual é a
participação direta da nota 12.3, e a da Aegea vem da 12.2.1.

| Investida | Nota | Lucro | % | Lucro × % | Diferença | Tolerância | Estado |
|---|---:|---:|---:|---:|---:|---:|---|
| Itaú Unibanco (direta) | 7.163 | 35.842 | 19,98 | 7.161,23 | 1,77 | 2,29 | conciliado |
| Dexco | −46 | −121,5 | 37,74 | −45,86 | −0,14 | 0,51 | conciliado |
| Alpargatas | 143 | 508,0 | 30,61 | 155,50 | −12,50 | 0,53 | divergente sem causa |
| Motiva | 271 | 5.464 | 10,38 | 567,16 | −296,16 | 0,77 | divergente com causa declarada (nota (5), p. 61: ganho de R$ 278 mi na venda de aeroportos e baixa de mais-valias de R$ 224 mi) |
| Aegea | 190 | −520,9 | 13,98 | −72,82 | 262,82 | 0,53 | divergente com causa declarada (p. 63: as preferenciais "não refletem o percentual de participação total"; p. 40: efeito positivo de R$ 275 mi da capitalização) |
| IUPAR, Itautec, Copa, Águas do Rio, ITH | — | não localizado | — | — | — | — | sem fonte para comparar |
| NTS | — | — | — | — | — | — | não se aplica |

O cálculo aplica a participação de 30/09 aos nove meses. Na Aegea e na Alpargatas a participação mudou no período
(notas 12.2.1 e 12.2.3), e a API diz isso na observação de cada linha.

### Proventos (caixa, 9M26)

| | DFC individual (CVM) | Relatório do RI (p. 29) | Diferença | Estado |
|---|---:|---:|---:|---|
| Recebidos (6.02.07) | 5.503 | 5.564 | 61 | divergente sem causa |
| Pagos (6.03.03) | −3.330 | −3.330 | 0 | conciliado |

Os números do roteiro foram conferidos no CSV: 5.503.000 e −3.330.000 mil, ITR v1. Nenhum documento lido explica os
R$ 61 mi. Há uma coincidência numérica, registrada aqui e não usada como causa: a nota 12.2 mostra uma redução de
capital de R$ 61 mi na Itautec no mesmo período. Na DFC ela estaria em 6.02.03, junto com o aporte na Aegea. Nenhum
documento liga os dois números.

A visão por competência do RI (R$ 4.345 mi recebidos e a receber, R$ 3.469 mi pagos e a pagar) não entra na
comparação. Caixa e competência nunca se somam.

## Soma das partes e desconto

Desconto calculado como `1 − valor de mercado da Itaúsa ÷ valor líquido`, só com linhas do mesmo quadro.

| Quadro | Valor líquido (soma das linhas) | Valor da Itaúsa | Desconto calculado | Publicado |
|---|---:|---:|---:|---:|
| 30/09/2026 (RI, p. 31 e p. 22) | 199.225 | 163.627 | 17,87% | 17,9% |
| 30/10/2026 (quadro do RI) | **174.734** | 139.532 | **20,15%** | −20,1% (diferença de preço) |

- **Mesma data:** `SomaDasPartes.calcular` lança `DatasDiferentes` quando o valor da Itaúsa ou alguma linha vem de
  outro quadro. A API responde 422 com `erro: "datas-diferentes"`, por exemplo em
  `soma-das-partes?data=2026-10-30&dataValorDeMercado=2026-09-30`.
- **Fotografia híbrida:** num mesmo quadro, as listadas usam a cotação do dia. Aegea, Copa, NTS e os demais ativos e
  passivos usam o balanço de setembro. Cada linha guarda a sua `dataBase`, e a API avisa quando há mais de uma.
- **Conferências:**
  - a soma das linhas tem de bater com o valor líquido publicado (regra bloqueante);
  - em 30/09, o quadro é conferido contra as notas: valor de mercado de Motiva, Alpargatas e Dexco na p. 60; Itaú com
    a IUPAR na p. 61; Copa pelo saldo contábil; Aegea como 5.411 + 822.
- **Sensibilidade:** quanto o valor líquido mudaria se só uma linha variasse −10%. É **cálculo, não projeção**. Em
  30/10, só o Itaú: −16.000,1 mi (−9,16%).

## API

Contrato de cada número: `{ valor, unidade, estado, motivo, origem: { arquivo, linha, pagina, versao, documento,
entregaEm, sha256, url, rotulo } }`. Ausente tem `valor: null` e o motivo.

| Rota | Conteúdo |
|---|---|
| `GET /api/holdings/{cnpj}/conciliacoes?periodo=AAAA-MM-DD` | `holding`, `papel` (`holding` ou `investida`), `periodo`, `periodosDisponiveis`, `importadoEm`, `resumo` (contagem por estado), `conciliacoes[]` (`tipo`, `investida`, `comparacao`, `estado`, `etapas[]`, `diferenca`, `tolerancia`, `causas[]` com trecho e origem, `observacao`), `verificacoes[]`, `avisos[]` |
| `GET /api/holdings/{cnpj}/soma-das-partes?data=AAAA-MM-DD[&dataValorDeMercado=AAAA-MM-DD]` | `entradas[]` (linha, método, `dataBase`, participação, valor, nota), `valorLiquido` (calculado), `valorLiquidoPublicado`, `valorLiquidoConfere`, `valorMercadoHolding`, `desconto`, `descontoPublicado`, `diferencaDescontoPublicado`, `sensibilidade[]`, `datasBase`, `datasDisponiveis`, `avisos[]`; 422 para datas diferentes |

Com o CNPJ de uma investida, como a Aegea (`08827501000158`), a resposta vem com `papel: "investida"` e traz só o que
diz respeito a ela. Na soma das partes, inclui `pesoNoValorLiquido`.

As amostras do frontend estão em `frontend/scripts/amostras/itausa-i3-motor-<cnpj>.json`. Cada arquivo é um objeto
com a resposta real de cada rota, indexada pelo caminho. Elas são geradas e conferidas por `HoldingsApiIT`; para
regerar, use `./ferramentas/testar.sh verify -Dit.test=HoldingsApiIT -Damostras.atualizar=true`.

## Testes

- `ImportacaoTest`: documentos reais, a partir do recorte. Cobre o aceite das três conciliações, a transcrição errada
  recusada e a causa inventada recusada.
- `MotorHoldingTest`: limites de tolerância, causa, lado ausente e não se aplica.
- `SomaDasPartesTest`: aceite de 30/10 e de 30/09, a recusa de datas diferentes e um teste de propriedade da
  sensibilidade.
- `VerificacoesNotaTest` e `NumeroImpressoTest`.
- `ImportacaoRegrasTest`: regras auxiliares da importação e a fotografia do lote inteiro montado sobre o recorte
  (`src/test/resources/holding/lote-recorte-itausa-2026-09-30.txt`; para regerar, `-Dlote.atualizar=true`).
- `PaginasPdfTest`: remontagem do texto pela geometria e identificação das páginas pelo rodapé, com palavras
  sintéticas.
- Mutação (PITest, pacote `holding`): 356 de 419 mutantes mortos (85%). O limiar do build (92%) vale para o conjunto
  dos pacotes puros, que ficou em 3.000 de 3.249 (92%).
- `HoldingsApiIT`: V23 e API. Cobre o 422, as respostas sem CPF e as amostras.
- `HoldingsDocumentosCompletosTest`: roda sobre os ZIPs completos e o PDF inteiro quando `HOLDING_DADOS` está definido.

## Limites e próximos passos

- O quadro de 30/10 não foi guardado. Os números têm link, mas não têm SHA-256 nem página. Guardar uma cópia datada
  resolveria.
- A equivalência por investida é a dos nove meses, porque a nota não abre o trimestre por investida. A abertura
  trimestral só existe no quadro gerencial do RI.
- As participações do FRE são lidas aqui direto do CSV. Quando a fase I1 gravar o FRE (V21), o motor pode ler de lá.
- A leitura por formas de glifo das tabelas vetoriais (ou OCR) poderia substituir a transcrição. As regras de
  autoverificação continuariam as mesmas.
