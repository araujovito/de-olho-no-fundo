# Conciliação: Relatório Gerencial × CDA

O Relatório Gerencial (PDF da gestora) diz **quem deve** ao fundo, mas não traz CNPJ. A CDA (XML entregue à CVM) traz **o que o fundo tem**, com o CNPJ da securitizadora, mas não diz quem é o devedor. Não há chave comum. A conciliação liga uma linha do relatório a uma posição da CDA pela combinação de taxa, valor e %PL, e registra onde os dois documentos não dizem a mesma coisa.

Código: `backend/src/main/java/br/dev/deolho/fundo/carteira/conciliacao/` (gravação e API em [Persistência e API](#persistência-e-api-fase-4-parte-do-backend)). Entrada: uma `CarteiraCda` e um `RelatorioGerencial` da mesma data e, opcionalmente, o `HistoricoDePares` dos trimestres anteriores (ver [Ligação entre trimestres](#ligação-entre-trimestres)). Saída: `ResultadoConciliacao`, imutável.

## O que o resultado traz

- **Pares**: uma linha do relatório (ou várias, somadas) ligada a uma posição da CDA, com a etapa que fez a ligação, a **evidência** (valor, %PL e taxa dos dois lados, diferença, erro normalizado e a regra com a tolerância usada) e a **confiança**.
- **Confiança**: quantos candidatos cabiam na regra da etapa (o maior entre os da linha e os da posição). 1 = alta, 2 = média, 3 ou mais = baixa. Baixa não quer dizer par errado; quer dizer que outro par também cabia e a escolha foi pelo menor erro. É a lista para auditoria manual. Com histórico, o par traz também a **concordância com o histórico** (confirma, contraria, atributos mudaram, sem histórico); o que o histórico confirma sobe um nível de confiança, o que ele contraria fica baixa, e o título de crédito cujos atributos mudaram desce um nível, com o motivo no par (ver [Atributos do título](#atributos-do-título-continuidade-do-crédito)).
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

**Identificador estável da posição** (`IdentificadorEstavel`). A ordem no XML muda a cada documento e o nome do emissor não é chave (ver `docs/fontes.md`). Cota de fundo: CNPJ do fundo investido. Título de crédito: CNPJ do emissor + vencimento + indexador e percentual do indexador. **O spread fica fora da chave de propósito**: a Copagri (OPEA, vencimento 2026-11-18) aparece com 100% + 6,5 de dez a jun e 100% + 13 em set/2026; com o spread na chave, o histórico nem acharia a posição quando a taxa muda. Mas no crédito a chave é **inferência, não identidade** (a CDA não traz o código do ativo): achar a mesma chave não basta para confirmar que é o mesmo título, e a quantidade e a taxa são conferidas à parte ([Atributos do título](#atributos-do-título-continuidade-do-crédito)). O identificador não é único dentro de um trimestre (o mesmo fundo aparece em duas linhas de COTAS em set/2026); isso só deixa a evidência menos específica. Do lado do relatório, o devedor é comparado pelo nome normalizado (sem acento, sem caixa, só letras e dígitos): é o único nome disponível, escrito pela mesma gestora a cada trimestre.

**O que o histórico diz de um par** (devedor ↔ posição):

1. **Confirma** se, no trimestre mais recente em que o devedor aparece, ele estava ligado a esse identificador e, no crédito, a quantidade e a taxa do título não mudaram além da tolerância. Se mudaram, **atributos mudaram** (abaixo).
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

### Atributos do título (continuidade do crédito)

**O problema.** Achado do QA, conferido nos documentos: a Copagri (CRA022007KK, Opea, vencimento 18/11/2026) saía em set/2026 com etapa 2, confiança **alta** e o histórico **confirmando**. Na CDA, a posição tinha quantidade 20.885 e spread +6,5 em dez/2025, mar e jun/2026 (ids 1078776, 1157777 e 1243612, valor R$ 12.305.276,01 congelado nos três) e aparece em set/2026 (id 1348746) com **quantidade 102.119 e spread +13** (R$ 12.386.836,85). Mesmo emissor, vencimento e indexador: a chave é a mesma, e a confirmação vinha só dela. Com quantidade quase 5 vezes maior, preço unitário 79% menor e outro spread, a CDA está descrevendo outro título, ou o mesmo título muito alterado; a chave não distingue os dois casos, e o histórico não pode tratar isso como continuidade.

**Medição** (as 4 CDAs do RURA11, trimestres consecutivos, mesma chave do `IdentificadorEstavel`; script de leitura direta do XML, fora do motor):

| | dez→mar | mar→jun | jun→set | Total |
|---|---|---|---|---|
| Crédito, chave única nos dois trimestres | 39 | 36 | 38 | 113 |
| ... quantidade mudou | 0 | 1 (ECO 2029-12-17, **+71,3%**, spread 2,9 nos dois, preço unitário +4,7%) | 1 (Copagri, **+389,0%**) | 2 |
| ... spread mudou | 0 | 0 | 1 (Copagri, **6,5 → 13**) | 1 |
| Crédito, chave repetida (OPEA 2029-12-10: 5,00 e 5,01; VERT 2027-12-28: 6 e 7) | 4 | 4 | 4 | 12 posições, todas com uma do trimestre anterior de mesma quantidade e mesmo spread |
| Cotas, CNPJ do fundo | 13 (3 mudam) | 14 (3) | 12 (2) | 39 (8 mudam, de −55% a +395%) |

**Amortização reduz a quantidade?** Não, nestas CDAs. Ela reduz o **preço unitário**: com a quantidade constante, o valor cai até 39% num trimestre (OPEA 2026-04-30, perto do vencimento), e a Frialto (60 unidades nos quatro trimestres) vai de R$ 44,70 para 41,79, 37,67 e 35,02 mi. Quantidade muda por compra ou venda; o que muda por amortização e juros é o preço.

**Regra** (`HistoricoDePares.avaliar`, `IdentificadorEstavel.Atributos`, `Tolerancias.Continuidade`). Vale para crédito (`TIT_AGRO_CRED_PRIV` e título com descrição livre e emissor); cota fica fora. Quando o devedor estava ligado ao mesmo identificador no seu trimestre mais recente, o histórico só confirma se a posição atual e a do registro estão dentro de:

| Atributo | Limite | De onde vem |
|---|---|---|
| Quantidade, \|atual − anterior\| ÷ anterior | **110%** | O maior caso legítimo medido (ECO, 71,3%) × 1,5, arredondado para cima em 10 pontos: o mesmo protocolo das tolerâncias da conciliação. A Copagri (389%) fica 3,5 vezes acima. |
| Taxa: spread (pós) ou taxa (pré), diferença absoluta | **0,005 p.p.** | Meia unidade da última casa que a CDA imprime (0,01, em "100% + 5,01"). Não é parâmetro livre: sai do documento, como as tolerâncias das etapas 1 e 5. Nenhum par legítimo mudou de taxa. |

Atributo que falta num dos lados (spread não informado, quantidade ausente ou zero) não é comparado. Queda de quantidade nunca passa de 100%, então **venda parcial não dispara a regra**: continua sendo a mesma série. Com duas séries de mesma chave ligadas ao devedor (Frialto na OPEA 2029-12-10), basta uma estar dentro da tolerância.

Fora dela, a concordância é **`ATRIBUTOS_MUDARAM`** e o par leva o motivo (`motivoHistorico`), por exemplo, o da Copagri:

> em jun/2026 o histórico liga Copagri a título do emissor CNPJ 02773542000122, vencimento 2026-11-18, OUT 100% (LISTA_ATIV/TIT_AGRO_CRED_PRIV[39]); nesta CDA o título mudou além da tolerância: quantidade 20.885 → 102.119 (+389,0%; limite 110%); spread 6,5 → 13 (6,5 p.p.; limite 0,005 p.p.). O identificador é inferido (a CDA não traz o código do ativo), e a continuidade não é confirmada

**Confiança:** `ATRIBUTOS_MUDARAM` desce **um nível** a partir da contagem de candidatos (alta → média, média → baixa, baixa fica baixa). Não é contrariar (que leva a baixa): nenhum outro devedor reivindica a posição e o valor continua decidindo o par; mas a ligação passada deixa de valer como evidência, e a própria chave fica suspeita de juntar dois títulos. No desempate, vale 0, como a falta de histórico.

**Efeito nos quatro trimestres** (`ConciliacaoDocumentosOficiaisTest.continuidadeDoCreditoMudaSoACopagriEmSet2026`, a mesma cadeia com e sem a regra; grava `target/continuidade-credito.md`):

| Trimestre | Pares | Confiança alta/média/baixa, sem a regra | Com a regra | Pares que mudaram |
|---|---|---|---|---|
| dez/2025 | 64 | 58/4/2 | 58/4/2 | nenhum |
| mar/2026 | 63 | 61/2/0 | 61/2/0 | nenhum |
| jun/2026 | 63 | 60/3/0 | 60/3/0 | nenhum |
| set/2026 | 65 | 61/4/0 | **60/5/0** | Copagri (R$ 12,3 mi ↔ `TIT_AGRO_CRED_PRIV[8]`): confirma/alta → **atributos mudaram/média** |

Os pares são os mesmos (nenhuma troca de desempate muda), o valor conciliado e o livro de divergências também.

**Hipóteses descartadas:**

- *Pôr quantidade ou spread na chave.* A chave serve para achar a posição de um trimestre para o outro; com o spread nela, a Copagri de set nem seria encontrada e o histórico diria "sem histórico", calando justamente o caso a explicar. Separar "achar" de "confirmar" deixa o motivo visível.
- *Preço unitário (valor ÷ quantidade) como critério.* Separaria a Copagri (−79%) da ECO (+4,7%), mas a amortização derruba o preço unitário legitimamente (até −39% por trimestre nas CDAs medidas, e mais perto do vencimento ou numa amortização extraordinária). O limite teria de ficar entre os dois, sem margem honesta.
- *Contrariar (confiança baixa).* Contrariar é a mesma posição com outro devedor; aqui o devedor é o mesmo e o valor ainda decide. Baixa poria a Copagri na lista de auditoria ao lado de pares com três candidatos, o que diz mais do que a evidência sustenta.
- *Só deixar de confirmar (sem histórico), sem estado novo.* A confiança voltaria à contagem (alta, na Copagri) e o motivo se perderia; o problema do QA ficaria igual.
- *Aplicar às cotas.* O CNPJ do fundo investido é identidade, e 8 de 39 pares de cota mudam de quantidade por subscrição e resgate (Portal Agro +395% de dez para mar, o mesmo devedor nos três trimestres seguintes).
- *Limite de quantidade simétrico (razão maior/menor).* Faria uma venda de 55% contar como mudança; venda parcial preserva o título.

**Limitações.** O limite de quantidade se apoia num único caso legítimo de compra (ECO); uma compra que mais que dobre a posição na mesma série vai aparecer como atributos mudados, com o motivo escrito. Esse é o erro que se aceita: o custo é a confiança descer um nível, não um par desfeito.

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

**Confiança.** Concordância com o histórico: mar 56 pares confirmam e 7 sem histórico; jun 55 e 8; set 57, 7 e 1 com atributos mudados (a Copagri, desde a [conferência de atributos](#atributos-do-título-continuidade-do-crédito); antes dela, 58 confirmavam); nenhum contraria. Pares de confiança baixa: dez 2 (sem histórico, Biotrop e Ponto Rural); mar, jun e set **0** (eram 2, 3 e 2): sobem para média com a confirmação do histórico. Um cuidado: a confirmação se apoia em parte em dez, em que o par Biotrop/Ponto Rural também é de confiança baixa; quem ancora a cadeia é jun/2026, em que os valores (R$ 16,52 e 15,17 mi para linhas de 16,8 e 15,2) separam as duas cotas sem ambiguidade.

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
| Copagri | CDI + 5,50% | OUT 100% + 6,5% (dez a jun) e 100% + **13%** (set), mesma chave (`OPEA`, venc. 2026-11-18), com a quantidade de 20.885 para 102.119 em set: [atributos mudaram](#atributos-do-título-continuidade-do-crédito) | os quatro |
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

## Persistência e API (Fase 4, parte do backend)

Os pares e o livro de divergências deixaram de existir só nos testes: viram dado gravado (migração `V8__relatorio_gerencial_e_conciliacao.sql`) e servido pela API, com a mesma proveniência que o motor já carregava.

**1. Extração dos relatórios guardados** (`RelatoriosGerenciaisImportados`). Cada Relatório Gerencial em `documento_fundosnet` é lido pelo extrator (perfil `itau-asset-rural`) e gravado como o `ProcessadorCda` grava a CDA: numa transação, ou o relatório entra inteiro (`relatorio_gerencial` com a linha de total e onde ela está; `linha_relatorio` com cada linha, página e retângulo), ou entram só as verificações que explicam a recusa. As verificações (aprovadas ou não, com o detalhe) vão para `verificacao_documento`, inclusive o TOTAL contra o PL da CDA vigente do mesmo mês. A conferência do %PL gera uma verificação por linha incoerente; a segunda em diante ganha o número da ocorrência (`percentual-coerente #2`), porque a regra é chave no banco. Extrair de novo dá o mesmo SHA-256 e não grava nada; um SHA diferente (extrator corrigido) substitui as linhas.

Não é um `ProcessadorDocumento` da coleta, de propósito: a coleta termina com erro quando um documento é recusado, e um relatório antigo de outro layout não deve impedir a importação das CDAs. É um passo do comando de conciliação.

**2. Conciliação por competência trimestral, em versões** (`ConciliacoesGravadas`). Para cada competência com CDA vigente e aceita (status `AC`, maior versão) e Relatório Gerencial vigente e aceito do mesmo mês, da mais antiga à mais recente: relê a CDA do XML guardado, monta o relatório pelas linhas gravadas e concilia com o histórico dos trimestres anteriores **montado na mesma passada** (não lido do banco). O resultado vira linhas planas (`carteira.devedor.ConciliacaoPlana`, domínio sem Spring nem JDBC) e é gravado como versão:

| Tabela | O que guarda |
|---|---|
| `conciliacao_versao` | competência, versão, regra em texto (etapas, tolerâncias, competências do histórico), tolerâncias, ids dos dois documentos, PL da CDA, TOTAL do relatório, valor conciliável e conciliado, fração, `conteudo_sha256`, data da gravação |
| `conciliacao_par` | etapa, confiança, candidatos, concordância com o histórico e, em `ATRIBUTOS_MUDARAM`, o motivo (`motivo_historico`, V17), regra, erro normalizado, os dois lados (R$, %PL, taxa) e a posição |
| `conciliacao_linha` | cópia de cada linha do relatório (página e retângulo) com a situação: no par, sobra (motivo e detalhe) ou caixa |
| `conciliacao_posicao` | cópia de cada posição da CDA (nó do XML, emissor declarado, fundo investido, remuneração como declarada, valor, %PL) com a situação: no par ou sobra (motivo e detalhe) |
| `conciliacao_divergencia` | tipo, o que o relatório informa, o que a CDA informa, a redação neutra, as linhas e a posição |

O SHA-256 cobre tudo, inclusive os ids dos documentos e o histórico. Conciliar de novo com o mesmo resultado não grava nada; resultado diferente (regra nova, documento novo, trimestre antigo que ganhou documento e muda a cadeia) vira a versão seguinte, e a anterior continua consultável por `?versao=N`. Como no look-through (V7), as tabelas da versão não apontam para `documento_fundosnet` por chave estrangeira: guardam os ids e a própria cópia das linhas e posições, e continuam conferíveis mesmo que o relatório seja extraído de novo.

**3. Comando.** `./scripts/importar-conciliacao.sh` (depois de `importar-carteira.sh`): extrai todos os relatórios guardados e concilia todos os trimestres. Não vai ao Fundos.NET. Um trimestre cujo relatório (ou CDA) foi recusado na leitura fica sem conciliação, com o motivo nas verificações do documento, e o comando termina bem: é o resultado esperado da autoverificação (caso de jun e set/2025, com a tabela em reais). Termina com erro, depois de processar o resto, só se um trimestre com CDA ficou sem conciliação sem motivo gravado (relatório não guardado, CDA que o leitor atual não lê mais).

**4. API** (`DevedoresController`, `/api/fundos/rura11`). Em todo número: o documento do Fundos.NET (id, link de visualização, competência, versão, entrega, **data de coleta** e SHA-256); em cada linha do relatório, página e retângulo; em cada posição da CDA, o nó do XML. Sem `?versao`, a mais recente.

| Endpoint | O que devolve |
|---|---|
| `GET /relatorios-gerenciais` | um relatório por mês (o vigente): aceito ou recusado, linhas, TOTAL, se o mês tem CDA, verificações e as outras versões |
| `GET /conciliacoes` | competências conciliadas: % conciliado, pares por etapa e por confiança, divergências por tipo, documentos e versões |
| `GET /conciliacoes/{AAAA-MM}[?versao=N]` | pares (etapa, confiança, concordância com o histórico e `motivoHistorico`, evidência, linhas e posição), sobras dos dois lados com motivo, linhas de caixa |
| `GET /divergencias/{AAAA-MM}[?versao=N]` | o livro, cada entrada com a redação e os dois lados: linhas do relatório (página, retângulo, link) e posição da CDA (nó do XML, link), cada lado com a sua fonte |
| `GET /exposicao/{AAAA-MM}` | exposição por devedor (R$, %PL, setor, região, garantia, instrumento, e os ativos ligados: etapa, confiança, posição, securitizadora) e concentração top 5 e top 10 |
| `GET /devedores` | todo devedor de algum relatório aceito, com a chave, a primeira e a última aparição |
| `GET /devedores/{chave}/linha-do-tempo` | valor e %PL por mês, em que relatório (e página), quando entrou e quando saiu |

Regras da resposta:

- **Securitizadora não é devedor.** A posição da CDA traz `emissorDeclarado`; o par e o ativo ligado trazem `securitizadora` só quando o instrumento das linhas é CRA ou CRI (numa CPR o emissor pode ser o próprio produtor; numa cota, o ativo é o fundo investido, `cnpjFundoInvestido`). O aviso vai na resposta.
- **Exposição por devedor** agrupa as linhas pelo nome normalizado (o mesmo critério do histórico) e soma R$ e %PL como impressos; `percentualDoTotal` é a conta R$ ÷ TOTAL, para conferência. "Consentini" (CRA, até jun/2026) e "Fiagro Consentini" (cota, desde set/2026) são devedores diferentes para a API: o relatório os escreve diferente, e juntá-los seria uma ligação sem documento.
- **Mês sem CDA.** As linhas, R$, %PL, setor, região e garantia são as do relatório do mês. A ligação ao ativo é a da conciliação vigente do último trimestre com CDA, no campo `ligacao.competenciaCda`, com `mesmoMes: false` e o aviso. É uma ligação por devedor (as posições a que o devedor foi ligado no trimestre), não por linha: casar a linha de outubro com a posição de setembro seria adivinhar. Devedor que entrou depois do trimestre fica sem ativo ligado.
- **Linha do tempo.** Só decide com relatório aceito: mês sem relatório (ou com o vigente recusado) é `SEM_RELATORIO`, não ausência, e vem com o motivo. A entrada vem com o último mês em que o devedor não estava (`ausenteAntesEm`); se ele já está no primeiro relatório da série, `entradaObservada: false`. A saída é o primeiro mês com relatório em que ele não está.
- **Provisão: pendente.** O extrator lê só a tabela de devedores; o texto sobre provisões não é extraído. A linha do tempo traz `provisao: null` e a pendência escrita em `pendencias`.

### Resultado servido nos documentos oficiais

`DevedoresDocumentosOficiaisIT` (opcional: `COMPARADOR_FIXTURES` com a coleta do comparador e, se houver, `FUNDOSNET_LOOKTHROUGH` para o relatório de out/2026) grava os documentos com os ids reais, processa, concilia e confere pela API. As respostas ficam em `backend/target/devedores-oficial/`. Medido em 05/12/2026:

| Competência | CDA (id) | Relatório (id) | Conciliado | Pares por etapa (1/2/3/4/5) | Divergências entre as fontes | Desempate histórico | Histórico usado |
|---|---|---|---|---|---|---|---|
| dez/2025 | 1078776 | 1082759 | **100,00%** (1.426,9 de 1.426,9) | 43/7/10/4/0 | 12 | 0 | nenhum |
| mar/2026 | 1157777 | 1164713 | **100,00%** (1.422,4 de 1.422,4) | 40/8/11/4/0 | 19 | 2 | dez |
| jun/2026 | 1243612 | 1244447 | **94,54%** (1.311,3 de 1.387,1) | 41/7/11/4/0 | 14 | 0 | dez, mar |
| set/2026 | 1348746 | 1350030 | **99,99%** (1.324,8 de 1.324,9) | 39/8/14/3/1 | 22 | 2 | dez, mar, jun |

Os mesmos números da tabela de resultado acima; nenhum "nome trocado entre trimestres". Sobras do relatório: Consentini em jun/2026 e Copagri em set/2026. Conciliar de novo não grava nenhuma versão.

Concentração (o relatório imprime o %PL com uma casa): set/2026, 55 devedores, top 5 R$ 332,8 mi (20,2% somando o impresso; 20,23% do TOTAL de R$ 1.645,1 mi), top 10 R$ 554,5 mi (33,7%). Out/2026, sem CDA, 57 devedores: top 5 R$ 330,3 mi (20,2%), top 10 R$ 552,9 mi (33,8%); a ligação vem de set/2026, e dois devedores que entraram depois (Usina Batatais e Fiagro Green Place) ficam sem ativo ligado.

Exemplo, `GET /api/fundos/rura11/divergencias/2026-09` (uma entrada, resumida):

```json
{
  "ordem": 8,
  "tipo": "VALOR_DIVERGE",
  "redacao": "o relatório informa R$ 19,4 mi para Leal (linha 24); a CDA informa R$ 27,77 mi em LISTA_ATIV/TIT_AGRO_CRED_PRIV[14] (emissor CNPJ 02773542000122, OPEA SECURITIZADORA S.A., vencimento 2031-09-29) (diferença de R$ 8,37 mi)",
  "relatorio": {
    "linhas": [{ "devedor": "Leal", "valorMilhoes": 19.4, "percentualPl": 1.7, "situacao": "PAR", "par": 24,
      "origem": { "documentoId": 1350030, "pagina": 11, "x0": 16.392, "y0": 408.07, "x1": 523.92, "y1": 411.55,
        "url": "https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1350030" } }],
    "fonte": { "documentoId": 1350030, "competencia": "2026-09", "entregueEm": "2026-10-14T22:14:00Z",
      "coletadoEm": "2026-12-05T12:12:11.084615Z" }
  },
  "cda": {
    "posicao": { "caminhoXml": "LISTA_ATIV/TIT_AGRO_CRED_PRIV[14]", "valor": 27770152.77, "percentualPl": 1.688,
      "emissorDeclarado": { "cnpj": "02773542000122", "nome": "OPEA SECURITIZADORA S.A." },
      "remuneracao": "OUT 100% + 4,75%", "documentoId": 1348746 },
    "fonte": { "documentoId": 1348746, "competencia": "2026-09", "coletadoEm": "2026-12-05T12:12:08.359442Z" }
  }
}
```

A linha do tempo da Leal (`GET /devedores/leal/linha-do-tempo`) mostra o que a coleta de teste tem: R$ 23,3 mi (1,4%) em dez/2025, 24,7 em mar, 23,0 em jun, **19,4 (1,7%) em set** e 28,2 (1,7%) em out/2026, com os meses intermediários como `SEM_RELATORIO` (a coleta de teste só tem os relatórios trimestrais e o de outubro; com os 54 relatórios guardados pela coleta completa, a série fica mensal).

## Pendências

1. **Ligação entre trimestres: feita.** O histórico é montado na passada da conciliação gravada, do primeiro trimestre conciliável ao último, com os pares já desempatados; cada versão grava as competências do histórico que usou. Com a coleta completa, a cadeia começa no primeiro trimestre com CDA e relatório aceitos (jun/2025, se o relatório daquele mês passar no extrator), e os pares de dez/2025 podem ganhar histórico; isso vira versão nova, sem mudar o valor conciliado (por construção). Fica para o P.O. se a escolha de quais tranches de cota somar (etapas 3 e 4) deve considerar o histórico, o que hoje não acontece.
2. **Texto de provisão do Relatório Gerencial**: não extraído. A linha do tempo serve `provisao: null` e a pendência; extrair exige localizar e delimitar o texto no PDF, com o mesmo cuidado de proveniência da tabela.
3. **Relatórios fora dos quatro trimestres**: passada real com os relatórios guardados feita em 05/12/2026 (49 meses vigentes): 12 aceitos (out/2025 a out/2026, sem jul/2026), 37 recusados com o motivo. 24 por `leitura-relatorio` (layout anterior a 2024-09 não reconhecido), 12 por `escala-em-milhoes` (set/2024 a ago/2025: a tabela vem em reais, não em R$ milhões; antes dessa verificação eles eram aceitos e a API servia "R$ 22.853.121 mi", e jun/2025 era conciliado a 32% e entrava no histórico) e jul/2026 por `soma-contra-total` (soma 1.646,7 contra total 1.650,5). Os quatro trimestres da tabela acima não mudam. Converter a unidade desses 12 meses fica para um perfil de layout próprio. **Atenção em base já importada:** a conciliação de jun/2025 gravada antes da verificação continua como versão e é usada como ligação de out e nov/2025 (meses sem CDA); numa base nova ela não existe. Limpar ou marcar versões cujo relatório passou a recusado é pendência do backend.
4. ~~Auditoria contra a Demonstração Financeira de jun/2026~~ feita: `docs/auditoria-df-2026-06.md`. Nenhum par de jun/2026 contradito; a DF confirma que o par Ponto Rural de set/2026 estava trocado sem histórico (corrigido pela ligação entre trimestres) e indica que a Consentini é a devedora do CRA da Canal de R$ 72,22 mi, com diferença de valor entre relatório e CDA. A troca TerraMagna × Goplan de mar/2026 ainda não foi auditada contra uma terceira fonte.
5. **Margem da tolerância de cotas.** A diferença de avaliação das maiores cotas cresce a cada trimestre (4,2% em set/2026 contra 6,5% de tolerância). Rever quando chegar dez/2026, sem reabrir a escolha a cada trimestre: a regra é a mesma, e o resultado fora da amostra é o que conta.
6. **jun/2026 passa raspando** (94,54% para um patamar de 94%) por causa de um único crédito, o Consentini. Se o patamar subir, este trimestre reprova, e não há regra honesta para ligá-lo.
7. **Mutação (PITest)** no pacote de conciliação e limite no CI, previstos no roteiro, não foram configurados.

## Como reproduzir

```
FUNDO_FIXTURES=/caminho/com/cda-AAAA-MM.xml/e/relatorio-AAAA-MM.pdf mvn -f backend/pom.xml test
```

Os documentos oficiais não ficam no repositório (são do administrador e da gestora do fundo); os nomes esperados são `cda-2025-12.xml` + `relatorio-2025-12.pdf`, e o mesmo para 2026-03, 2026-06 e 2026-09.

Com os documentos presentes, `CalibracaoTest` grava a varredura em `target/calibracao.md` e `ConciliacaoDocumentosOficiaisTest` grava pares, sobras e livro de cada trimestre em `target/conciliacao-oficial.md` e a comparação com e sem histórico em `target/ligacao-trimestres.md`. Sem eles, os dois testes são pulados e o resto (algoritmo húngaro contra força bruta, exemplos de cada etapa e as propriedades com jqwik) roda normalmente.

### Selos no recorte histórico da carteira

As versões experimentais da ficha, da lista e do dossiê usam a competência
da posição exibida para limitar os selos das cartas e da DF. O documento
mais recente elegível pode ser anterior à posição; o selo conserva a data
e o link do documento, e não comprova o estado atual. A competência não é
a data de publicação: uma carta pode narrar um fato ocorrido depois de seu
mês-base. Sem competência válida não se atribui selo. O histórico completo
do dossiê e o radar continuam mostrando, separadamente, os fatos posteriores.

Com as amostras, setembro mostra atraso informado do Grupo Leal, não a
execução de outubro. A posição de outubro da Dacalda mostra acompanhamento,
não o encerramento informado pela carta de novembro. O teste
`frontend/scripts/selos-competencia-navegador.mjs` confere o texto e o
documento no site local, com a API de amostras.
