# Conciliação: Relatório Gerencial × CDA

O Relatório Gerencial (PDF da gestora) diz **quem deve** ao fundo, mas não traz CNPJ. A CDA (XML entregue à CVM) traz **o que o fundo tem**, com o CNPJ da securitizadora, mas não diz quem é o devedor. Não há chave comum. A conciliação liga uma linha do relatório a uma posição da CDA pela combinação de taxa, valor e %PL, e registra onde os dois documentos não dizem a mesma coisa.

Código: `backend/src/main/java/br/dev/deolho/fundo/carteira/conciliacao/`. Entrada: uma `CarteiraCda` e um `RelatorioGerencial` da mesma data e, opcionalmente, o `HistoricoDePares` dos trimestres anteriores (ver [Ligação entre trimestres](#ligação-entre-trimestres)). Saída: `ResultadoConciliacao`, imutável.

## O que o resultado traz

- **Pares**: uma linha do relatório (ou várias, somadas) ligada a uma posição da CDA, com a etapa que fez a ligação, a **evidência** (valor, %PL e taxa dos dois lados, diferença, erro normalizado e a regra com a tolerância usada) e a **confiança**.
- **Confiança**: quantos candidatos cabiam na regra da etapa (o maior entre os da linha e os da posição). 1 = alta, 2 = média, 3 ou mais = baixa. Baixa não quer dizer par errado; quer dizer que outro par também cabia e a escolha foi pelo menor erro. É a lista para auditoria manual. Com histórico, o par traz também a **concordância com o histórico** (confirma, contraria, sem histórico); o que o histórico confirma sobe um nível de confiança e o que ele contraria fica baixa.
- **Sobras** dos dois lados, **cada uma com motivo**. Sobra do relatório leva a posição mais próxima (de mesma taxa, se houver) só como informação, nunca como par. Sobra da CDA diz se é caixa e equivalentes (título público, saldos, derivativos), se o valor bate com uma linha de caixa do relatório, ou se nenhuma linha coube.
- **Livro de divergências**: taxa diverge, valor diverge, %PL incoerente com o R$, várias linhas somando uma posição e, com histórico, nome trocado entre trimestres e par mudado por desempate histórico. Redação neutra, no formato "o relatório informa X; a CDA informa Y", com o caminho do nó no XML (`LISTA_ATIV/TIT_AGRO_CRED_PRIV[14]`). No nome trocado entre trimestres os dois lados do relatório são de trimestres diferentes, e a redação diz isso: "em mar/2026 o relatório chama de X (linha 3, p. 2); em set/2026, de Y (linha 5, p. 2); a CDA informa a mesma posição nos dois trimestres: ...".

Linhas sem devedor ("Caixa, contas a pagar, e outros", "Caixa Fiagro Itaúba") ficam fora: o percentual conciliado é sobre as linhas com devedor.

## Etapas

Da regra mais estrita à mais frouxa. O que casa numa etapa sai das seguintes. Dentro de cada etapa, a atribuição é **ótima** pelo algoritmo húngaro (`AlgoritmoHungaro`), com custo = erro da regra ÷ tolerância e pares fora da regra proibidos. Entre as atribuições possíveis, fica a que liga mais pares e, entre essas, a de menor erro total. O casamento guloso da prova de conceito (menor erro primeiro) podia tomar a única posição que servia a outra linha.

| Etapa | Classe | Regra | Tolerância |
|---|---|---|---|
| 1 | crédito | mesma taxa e mesmo valor | arredondamento do relatório: meia unidade da última casa impressa (R$ 62,3 mi → ± R$ 0,05 mi) |
| 2 | crédito | só valor (taxa ausente na CDA ou diferente entre as fontes) | **R$ 0,14 mi** (calibrada) |
| 3 | cota de Fiagro | valor relativo (as fontes avaliam a cota de jeitos diferentes) | **6,5%** do valor do relatório (calibrada) |
| 4 | crédito ou cota | linhas do mesmo devedor (e mesma taxa, no crédito) somando uma posição | crédito: soma do arredondamento das linhas; cota: os mesmos 6,5% |
| 5 | crédito | mesma taxa, e o %PL impresso bate com valor da CDA ÷ PL | arredondamento do %PL (1,7% → ± 0,05 ponto) |

**Taxa comparável.** O relatório escreve "CDI+ 4,75%" ou "%CDI 106,50%"; a CDA, percentual do indexador e cupom ("OUT 100% + 4,75", "OUT 106,5% + 0"). As duas viram spread ou percentual do indexador. O indexador `OUT` da CDA não diz qual é o índice (aparece em CDI+, USD+ e %CDI, ver `docs/fontes.md`) e por isso é compatível com qualquer família; nada além disso é deduzido.

**Etapas 3 e 4 das cotas são resolvidas juntas.** Em sequência, a etapa 3 entrega a uma tranche sozinha a cota que outra linha precisava, e a soma da etapa 4 não fecha mais. Em mar/2026, "Portal Agro R$ 16,1 mi" e "Fiagro Biotrop R$ 16,1 mi" cabem na mesma cota de R$ 16,01 mi; só a Portal Agro tem outra tranche (R$ 5,3 mi), e 16,1 + 5,3 fecha com a cota de R$ 21,40 mi. A prova de conceito, gulosa e sequencial, deixava R$ 21,4 mi sem par nesse trimestre. Agora, para cada devedor com várias linhas de cota, todo jeito de somá-las (cada uma sozinha, ou um subconjunto de duas ou mais somado) é testado, cada combinação é uma atribuição ótima, e fica a que concilia mais valor. Cada par continua marcado com a etapa 3 ou 4. Somas que não cabem em cota nenhuma nem entram, e há um teto explícito de combinações (o motor recusa acima dele, em vez de cortar a busca em silêncio).

## Ligação entre trimestres

Um trimestre isolado não decide entre duas posições de valor quase igual. A ligação entre trimestres usa os pares já conciliados nos trimestres anteriores como **evidência**: desempata e mexe na confiança, mas nunca troca um par que o valor decide.

**Identificador estável da posição** (`IdentificadorEstavel`). A ordem no XML muda a cada documento e o nome do emissor não é chave (ver `docs/fontes.md`). Cota de fundo: CNPJ do fundo investido. Título de crédito: CNPJ do emissor + vencimento + indexador e percentual do indexador. **O spread fica fora de propósito**: a mesma posição da Copagri (OPEA, vencimento 2026-11-18) aparece com 100% + 6,5 de dez a jun e 100% + 13 em set/2026; com o spread na chave, o histórico perderia a posição justamente quando a taxa já diverge. O identificador não é único dentro de um trimestre (o mesmo fundo aparece em duas linhas de COTAS em set/2026); isso só deixa a evidência menos específica. Do lado do relatório, o devedor é comparado pelo nome normalizado (sem acento, sem caixa, só letras e dígitos): é o único nome disponível, escrito pela mesma gestora a cada trimestre.

**O que o histórico diz de um par** (devedor ↔ posição):

1. **Confirma** se, no trimestre mais recente em que o devedor aparece, ele estava ligado a esse identificador.
2. **Contraria** se, no trimestre mais recente em que o identificador aparece, ele estava ligado só a outros devedores: a mesma posição, outro nome.
3. **Sem histórico** nos outros casos, inclusive devedor que aparece com posição nova. O mesmo devedor pode ganhar outro título (Minerva em set/2026 tem três títulos novos e continua com o da Habitasec), e a posição antiga pode ter vencido. Isso é a carteira mudando, não indício de par errado; o par errado aparece pela regra 2, porque a posição dele fica com outro devedor. (Uma primeira versão também contrariava o devedor cuja posição antiga continuava na CDA; nos documentos oficiais, isso marcou como contrariados os títulos novos de FS Bio em jun/2026 (VORTX, além do da ECO, que continua com ela) e de Minerva em set/2026, sem par errado nenhum, e a regra saiu.)

**Regra de desempate.** Lexicográfica: primeiro o erro, exatamente como sem histórico; depois a concordância. A atribuição ótima de cada etapa é calculada como antes. Em seguida o motor procura trocas entre dois pares da própria solução (a linha A, ligada a X, passa para Y, e a linha B, ligada a Y, passa para X), e só troca se:

- os dois pares novos cabem na regra da etapa;
- mais pares passam a concordar com o histórico (confirma = +1, sem histórico = 0, contraria = −1);
- o erro normalizado total sobe **no máximo o que o arredondamento do relatório explica**: meia unidade da última casa impressa da linha, na escala da etapa, a menor das duas linhas. Nas cotas de R$ 15,7 mi, 0,05 ÷ 15,7 ÷ 6,5% = 0,049; na etapa 2, 0,05 ÷ 0,14 = 0,36; nas etapas 1, 4 (crédito) e 5, em que a tolerância já é o próprio arredondamento, 1.

Cada linha troca no máximo uma vez, sempre a partir do par que o valor escolheu; havendo várias trocas possíveis, vai primeiro a que mais ganha concordância e, empatando, a de menor aumento de erro.

Por que assim, e não um termo de histórico somado ao custo do húngaro: um peso somado ao custo é um número livre a mais (quanto vale um trimestre de histórico em unidades de erro?) e, com qualquer peso, existe uma diferença de valor que ele passa a sobrepor. A margem do arredondamento não é parâmetro: sai do documento, como as tolerâncias das etapas 1 e 5. Abaixo dela, o valor impresso não distingue as duas alternativas; acima, o valor decide e o histórico não entra. E, como a troca é entre pares que já existiam, **as mesmas linhas e as mesmas posições continuam ligadas**: o valor conciliado e a entrada das etapas seguintes não mudam, por construção. A escolha de quais tranches de cota somar (etapas 3 e 4) continua sendo só pelo valor.

**API e ordem.** Sem banco: `motor.conciliar(cda, relatorio, historico)`, com `HistoricoDePares.vazio().com(resultadoDez).com(resultadoMar)...`. `com` recusa trimestre que não seja posterior ao último, e o motor recusa histórico com trimestre igual ou posterior ao da CDA. Com histórico vazio, o resultado é idêntico ao da conciliação de um trimestre só (propriedade com jqwik). Outras duas propriedades: histórico de outra carteira não muda pares nem divergências entre as fontes; e um histórico que embaralha os devedores nunca reduz o valor conciliado (as mesmas linhas e posições continuam ligadas, e todo par mudado está no livro).

**Livro de divergências.** Duas entradas novas:

- *Nome trocado entre trimestres*: o mesmo identificador (mesmo CNPJ do fundo investido, ou mesmo emissor + vencimento + indexador no crédito) ligado a devedores diferentes no trimestre anterior do histórico e no atual. Não diz qual nome está certo: pode ser troca de nome, par errado num dos trimestres ou duas posições com o mesmo identificador. Os dois lados vêm com proveniência: a linha e a página do PDF de cada trimestre e o nó do XML de cada CDA. Exemplo (dos testes):

  > em mar/2026 o relatório chama de Fiagro Verde (linha 1, 2, p. 3, 4); em set/2026, de Fiagro Azul (linha 2, p. 2); a CDA informa a mesma posição nos dois trimestres: cotas do fundo CNPJ 11111111000111 (mar/2026: LISTA_ATIV/COTAS[1]; set/2026: LISTA_ATIV/COTAS[2])

  O que é e o que não é troca: o nome é comparado normalizado ("Fiagro Ponto Rural" e "FIAGRO  PONTO-RURAL" são o mesmo); se a posição estava ligada a dois devedores no trimestre anterior (o mesmo fundo em duas linhas de COTAS), basta um deles continuar; e só conta o trimestre **imediatamente anterior** do histórico (uma posição que some num trimestre e volta com outro nome não entra). Na `Divergencia`, `linhas` são as do trimestre atual; as do anterior ficam no histórico (`HistoricoDePares.linhasDe(registro)`, com página e retângulo; o `Registro` continua só com competência, devedor, identificador e nó do XML). Testes: `NomeTrocadoEntreTrimestresTest` (exemplos) e duas propriedades em `ConciliacaoPropriedadesTest`: renomear devedores ao acaso gera exatamente uma divergência por posição cujo nome mudou (conferido contra um oráculo que não usa o histórico) e nenhuma mudança de par; outra grafia do mesmo nome não gera nenhuma.
- *Par mudou por desempate histórico*: para auditoria, cada par que não é o de menor erro, com o par que o valor sozinho daria, o registro do histórico que decidiu e o erro antes e depois.

### Resultado nos quatro trimestres (dez → mar → jun → set)

Conciliando em ordem, cada trimestre com o histórico dos anteriores, e comparando com cada trimestre sozinho (`ConciliacaoDocumentosOficiaisTest.ligacaoEntreTrimestres`, que grava `target/ligacao-trimestres.md`):

| Trimestre | Pares que mudaram | Erro total (antes → depois) | Margem |
|---|---|---|---|
| dez/2025 | nenhum (sem histórico) | | |
| mar/2026 | **TerraMagna** (R$ 26,3 mi): fundo 51550112000157 → **43616501000100**; **Goplan** (14,8 + 11,6 = R$ 26,4 mi): 43616501000100 → **51550112000157** | 0,3496 → 0,3498 | 0,0292 |
| jun/2026 | nenhum | | |
| set/2026 | **Biotrop** (R$ 15,7 mi): fundo 57131490000182 → **52908543000105**; **Ponto Rural** (R$ 15,8 mi): 52908543000105 → **57131490000182** | 0,1238 → 0,1239 | 0,0487 |

O par de set/2026 era o esperado. O de mar/2026 **não tinha sido notado**: as cotas de R$ 26,01 e 26,09 mi para linhas de 26,3 e 26,4 mi têm erro praticamente igual nas duas atribuições, e o motor sem histórico dava à TerraMagna o fundo que a Goplan tem em dez, jun e set. Nenhum outro par muda; o valor conciliado e as divergências entre as fontes (taxa, valor, %PL, linhas somadas) ficam iguais em tipo e quantidade em todos os trimestres.

Com o histórico, cada devedor de cota fica com o mesmo fundo em todos os trimestres em que aparece (DC Mav tem dois fundos, os mesmos nos quatro). Os que mudaram:

| Devedor | Fundo investido (CNPJ) | Trimestres |
|---|---|---|
| Fiagro Biotrop | 52908543000105 | os quatro |
| FIAGRO Ponto Rural | 57131490000182 | os quatro |
| Fiagro Goplan | 51550112000157 | os quatro |
| TerraMagna | 43616501000100 | dez, mar, jun |

**Divergências novas no livro:** quatro "par mudou por desempate histórico" (os pares acima, dois em mar e dois em set). **Nenhum "nome trocado entre trimestres"** nos documentos oficiais: depois do desempate, nenhuma posição aparece com devedores diferentes em trimestres consecutivos. Sem o desempate, as duas trocas apareceriam como nomes trocados.

**Confiança.** Concordância com o histórico: mar 56 pares confirmam e 7 sem histórico; jun 55 e 8; set 58 e 7; nenhum contraria. Pares de confiança baixa: dez 2 (sem histórico, Biotrop e Ponto Rural); mar, jun e set **0** (eram 2, 3 e 2): sobem para média com a confirmação do histórico. Um cuidado: a confirmação se apoia em parte em dez, em que o par Biotrop/Ponto Rural também é de confiança baixa; quem ancora a cadeia é jun/2026, em que os valores (R$ 16,52 e 15,17 mi para linhas de 16,8 e 15,2) separam as duas cotas sem ambiguidade.

## Tolerâncias: de onde vieram

Só dois números são livres; o resto sai do próprio documento (casas decimais impressas). Eles foram escolhidos por uma regra declarada antes de olhar o resultado nos outros trimestres, e a regra é executável (`CalibracaoTest`): o teste refaz a escolha e falha se os números em `Tolerancias.CALIBRADAS` não forem os que ela produz.

**Regra:** no trimestre de calibração, varrer uma grade (etapa 2: R$ 0,05 a 1,00 mi, passo 0,01; cotas: 0 a 15%, passo 0,1 ponto), achar o **menor** valor que concilia o máximo de valor, multiplicar por **1,5** (margem) e arredondar para cima até o passo da grade. Os dois parâmetros são independentes (o da etapa 2 só age em crédito, o das cotas só em cotas, e nenhuma etapa liga crédito a cota), então cada um é varrido com o outro fixo.

**Trimestre de calibração: set/2026.** Por ser o mais recente, que é o que o site vai mostrar, e por ser o mesmo em que a prova de conceito foi ajustada: assim dez/2025, mar/2026 e jun/2026 continuam fora da amostra das duas. Para ser franco: as leituras dos quatro trimestres foram vistas durante o desenvolvimento do motor (para entender a forma dos dados), antes da escolha dos números. O protocolo protege contra ajustar um número até o resultado ficar bonito; não apaga o que se aprendeu olhando os documentos.

| Parâmetro | Menor valor que concilia o máximo em set/2026 | Mesmos pares até | Escolhido (× 1,5) |
|---|---|---|---|
| Etapa 2 (R$ mi) | 0,09 | 1,00 (fim da grade) | **0,14** |
| Cotas (relativa) | 4,3% | 15% (fim da grade) | **6,5%** |

"Mesmos pares até" é o platô: acima do valor escolhido, nenhum par muda até o fim da grade. A margem não está perto de criar par novo em set/2026.

### Contrafactual: calibrar no trimestre mais antigo

O mesmo protocolo aplicado a dez/2025 dá R$ 0,08 mi e 4,1%, e **reprova set/2026 (88,1%)**. Motivo: a diferença entre o valor que o relatório e a CDA dão às maiores cotas cresce ao longo do ano.

| Cota | dez/2025 | mar/2026 | jun/2026 | set/2026 |
|---|---|---|---|---|
| Fiagro Quatro Gerações | 2,3% | 3,1% | 3,3% | 4,1% |
| Fiagro FII Capsicum | 2,7% | 3,0% | 3,4% | 4,2% |

Uma tolerância calibrada em dez/2025 fica justa demais para set/2026. É a razão de existir da regra 6 da empresa e é um alerta para os próximos trimestres: se a diferença continuar crescendo, 6,5% deixa de bastar, e o teste com os documentos oficiais é o que vai mostrar.

## Resultado por trimestre (tolerâncias de set/2026, sem reajuste)

Valores em R$ milhões, como impressos no relatório. Conciliável = soma das linhas com devedor.

| Trimestre | Etapa 1 | Etapa 2 | Etapa 3 | Etapa 4 | Etapa 5 | Conciliado | Linhas sem par | Sobras da CDA (fora caixa e equivalentes) |
|---|---|---|---|---|---|---|---|---|
| dez/2025 | 43 linhas, 986,4 | 7, 116,7 | 10, 261,8 | 8 linhas em 4 pares, 62,0 | 0 | **100,00%** (1.426,9 de 1.426,9) | 0 | 0 |
| mar/2026 | 40, 905,5 | 8, 114,9 | 11, 290,3 | 8 em 4, 111,7 | 0 | **100,00%** (1.422,4 de 1.422,4) | 0 | 0 |
| jun/2026 | 41, 844,0 | 7, 103,6 | 11, 251,3 | 8 em 4, 112,4 | 0 | **94,54%** (1.311,3 de 1.387,1) | 1 (Consentini, 75,8) | 1 (CRA da Canal, 72,22) |
| set/2026 (calibração) | 39, 730,3 | 8, 129,6 | 14, 388,6 | 6 em 3, 56,9 | 1, 19,4 | **99,99%** (1.324,8 de 1.324,9) | 1 (Copagri, 0,1) | 1 (cota de 254,01 = linha "Caixa Fiagro Itaúba") |

Caixa e equivalentes (títulos públicos, disponibilidades, valores a receber e a pagar, futuros) ficam como sobra da CDA com esse motivo: 7, 8, 9 e 7 posições.

Aceite da Fase 3: ≥ 94% do valor em cada trimestre, nenhuma posição usada duas vezes, toda sobra com motivo. Os três são conferidos por `ConciliacaoDocumentosOficiaisTest` sempre que os documentos estão em `FUNDO_FIXTURES`.

Comparado à prova de conceito: mar/2026 sobe de 98,5% para 100% (a soma conjunta das cotas); dez, jun e set ficam iguais.

### O que ficou sem par, e por quê

- **Consentini, jun/2026** (CRA, CDI + 4,80%, R$ 75,8 mi, 4,6% do PL). A posição de mesma taxa mais próxima é o CRA da Canal Securitizadora de R$ 72,22 mi (4,38% do PL). Nem o valor (diferença de R$ 3,58 mi) nem o %PL batem. O motor não liga: as duas aparecem como sobra, com a posição mais próxima registrada na sobra para quem audita. Em set/2026 o crédito aparece como "Fiagro Consentini", em cotas.
- **Copagri, set/2026** (CDI + 0,00%, R$ 0,1 mi). Nenhuma posição perto desse valor.

## Pares de confiança baixa (para auditoria manual)

| Trimestre | Linha do relatório | Posição da CDA | Candidatos |
|---|---|---|---|
| dez/2025 | Fiagro Biotrop, R$ 15,2 mi | `COTAS[9]`, fundo 52908543000105, R$ 15,19 mi | 3 |
| dez/2025 | FIAGRO Ponto Rural, R$ 15,2 mi | `COTAS[6]`, fundo 57131490000182, R$ 15,18 mi | 3 |
| mar/2026 | Fiagro Biotrop, R$ 16,1 mi | `COTAS[9]`, fundo 52908543000105, R$ 16,01 mi | 5 |
| mar/2026 | FIAGRO Ponto Rural, R$ 15,9 mi | `COTAS[1]`, fundo 57131490000182, R$ 15,71 mi | 7 |
| jun/2026 | Fiagro Biotrop, R$ 16,8 mi | `COTAS[7]`, fundo 52908543000105, R$ 16,52 mi | 3 |
| jun/2026 | FIAGRO Ponto Rural, R$ 15,2 mi | `COTAS[11]`, fundo 57131490000182, R$ 15,17 mi | 4 |
| jun/2026 | FIAGRO Nagro, R$ 10,1 mi | `COTAS[6]`, fundo 48946335000123, R$ 10,11 mi | 3 |
| set/2026 | FIAGRO Ponto Rural, R$ 15,8 mi | `COTAS[5]`, fundo **52908543000105**, R$ 15,67 mi | 4 |
| set/2026 | Fiagro Biotrop, R$ 15,7 mi | `COTAS[7]`, fundo **57131490000182**, R$ 15,70 mi | 4 |

A tabela é da conciliação de cada trimestre sozinho. **Achado da auditoria:** em dez, mar e jun a Biotrop fica com o fundo 52908543000105 e a Ponto Rural com o 57131490000182. Em set/2026 o motor, sem histórico, inverte os dois: os valores são quase iguais (R$ 15,67 e 15,70 mi contra 15,8 e 15,7 mi) e o erro total das duas atribuições é praticamente o mesmo. Pelo valor, um trimestre isolado não decide. Com a [ligação entre trimestres](#ligação-entre-trimestres), o histórico desempata, o par volta a ser o dos outros três trimestres (e o mesmo acontece com TerraMagna e Goplan em mar/2026, que não estavam nesta lista por terem confiança média), e mar, jun e set ficam sem par de confiança baixa.

A soma conjunta também deixa mar/2026 coerente com jun e set: a cota do fundo 63884798000100 é Portal Agro nos três (16,1 + 5,3; 15,5 + 5,6; 15,2 + 5,8), e não "dividida entre Biotrop e Portal Agro" como a prova de conceito leu.

## Divergências encontradas

Contagem no livro: dez 12, mar 19, jun 14, set 22 (taxa 23, valor 28, linhas somadas 15, %PL 1). As de valor são quase todas de cotas, onde a diferença de avaliação é esperada e fica registrada mesmo assim. As que mais dizem algo:

**Taxa** (o relatório informa uma taxa; a CDA informa outra para a posição de mesmo valor):

| Devedor | Relatório | CDA | Trimestres |
|---|---|---|---|
| Frialto | CDI + 6,50% | OUT 100% + 5% (`OPEA`, venc. 2029-12-10) | os quatro |
| UISA | CDI + 5,25% | OUT 100% + 4,5% (`VERT`, venc. 2028-03-15) | os quatro |
| UISA | CDI + 7,00% | OUT 100% + 6% (`VERT`, venc. 2027-12-28) | os quatro |
| Copagri | CDI + 5,50% | OUT 100% + 6,5% (dez a jun) e 100% + **13%** (set), mesma posição (`OPEA`, venc. 2026-11-18) | os quatro |
| Agrológica | CDI + 6,50% | OUT 100% + 8% (`VIRGO`) | dez, mar, jun |
| Agromave | CDI + 6,30% | OUT 100% + 4,5% (`OPEA`, venc. 2026-04-30) | dez, mar |
| José Domingos Lot | CDI + 5,00% | OUT 100% + 2% (`OPEA`, venc. 2035-11-28) | set |
| Minerva | CDI + 4,20% | OUT 104,5% + 0 (`RIZA`) | set |

**Valor e %PL:** Leal, set/2026: o relatório informa R$ 19,4 mi e 1,7% do PL (R$ 19,4 mi são 1,18% do total); a CDA informa R$ 27,77 mi, 1,69% do PL. Ligado pela etapa 5, a única que usa o %PL.

**Linhas somadas:** o relatório abre em várias linhas o que a CDA declara numa posição só: Goplan, Ubyfol, DC Mav, Sete Águas e Portal Agro (cotas) e Vilas Boas (séries de CRA, dez/2025).

## Outras gestoras (Fase 6)

O motor foi aplicado sem reajuste às CDAs e aos relatórios da Kinea (KNCA11) e da XP (XPAG11); resultado e limites em [`comparador.md`](comparador.md). Duas mudanças vieram dessas carteiras, sem alterar os números do RURA11:

- **Crédito fora de `TIT_AGRO_CRED_PRIV` é decidido pelo código de aplicação (48 e 152)**, não por ter emissor: compromissada e depósito a prazo têm emissor e não são crédito ao agro, e o CRI que a XP declara só com o código (`DEMAIS_CODIF`) não tem emissor.
- **Cota rotulada "FIDC" passa pela mesma etapa da rotulada "FIAGRO"**: as duas são `COTAS` na CDA.

## Pendências

1. **Ligação entre trimestres: feita, com o histórico passado em memória** (`HistoricoDePares`). Fica para o P.O.: onde o histórico é guardado quando houver banco (e se guarda os pares já desempatados, como hoje, ou os do valor sozinho); e se a escolha de quais tranches de cota somar (etapas 3 e 4) deve considerar o histórico, o que hoje não acontece. dez/2025, o primeiro trimestre, não tem histórico e continua com Biotrop e Ponto Rural de confiança baixa.
2. ~~Auditoria contra a Demonstração Financeira de jun/2026~~ feita: `docs/auditoria-df-2026-06.md`. Nenhum par de jun/2026 contradito; a DF confirma que o par Ponto Rural de set/2026 estava trocado sem histórico (corrigido pela ligação entre trimestres) e indica que a Consentini é a devedora do CRA da Canal de R$ 72,22 mi, com diferença de valor entre relatório e CDA. A troca TerraMagna × Goplan de mar/2026 ainda não foi auditada contra uma terceira fonte.
3. **Margem da tolerância de cotas.** A diferença de avaliação das maiores cotas cresce a cada trimestre (4,2% em set/2026 contra 6,5% de tolerância). Rever quando chegar dez/2026, sem reabrir a escolha a cada trimestre: a regra é a mesma, e o resultado fora da amostra é o que conta.
4. **jun/2026 passa raspando** (94,54% para um patamar de 94%) por causa de um único crédito, o Consentini. Se o patamar subir, este trimestre reprova, e não há regra honesta para ligá-lo.
5. **Mutação (PITest)** no pacote de conciliação e limite no CI, previstos no roteiro, não foram configurados.

## Como reproduzir

```
FUNDO_FIXTURES=/caminho/com/cda-AAAA-MM.xml/e/relatorio-AAAA-MM.pdf mvn -f backend/pom.xml test
```

Os documentos oficiais não ficam no repositório (são do administrador e da gestora do fundo); os nomes esperados são `cda-2025-12.xml` + `relatorio-2025-12.pdf`, e o mesmo para 2026-03, 2026-06 e 2026-09.

Com os documentos presentes, `CalibracaoTest` grava a varredura em `target/calibracao.md` e `ConciliacaoDocumentosOficiaisTest` grava pares, sobras e livro de cada trimestre em `target/conciliacao-oficial.md` e a comparação com e sem histórico em `target/ligacao-trimestres.md`. Sem eles, os dois testes são pulados e o resto (algoritmo húngaro contra força bruta, exemplos de cada etapa e as propriedades com jqwik) roda normalmente.
