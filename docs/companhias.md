# Companhias abertas: universo, camada larga e fatos relevantes (Fase 9)

Atualizado em 06/12/2026. Entregas da Fase 9 para companhias ([ROTEIRO.md](ROTEIRO.md), itens "Universo de companhias"
e "Camada larga"):

1. o universo por critério público e, para cada companhia, sete números anuais da DFP de 2023 a 2025;
2. os mesmos números nos trimestres, pelo ITR de 2023 a 2026 ([Camada larga trimestral](#camada-larga-trimestral-itr));
3. os fatos relevantes e comunicados ao mercado do IPE de 2024 a 2026, sem resumo
   ([Fatos relevantes e comunicados](#fatos-relevantes-e-comunicados-ipe)).

Cada número e cada documento vêm com arquivo, linha, versão, data de entrega, SHA-256 do arquivo e link do documento na
CVM. As telas (lista do universo, página da companhia e painel na Minha lista) estão em [Telas](#telas); elas ainda
mostram só a DFP (ver [Próximos passos](#próximos-passos)).

- Código: `backend/src/main/java/br/dev/deolho/fundo/companhia/` (regras, sem Spring, banco nem HTTP; no PITest) e, na
  raiz, `CompanhiasCvm` (ZIP e decodificação), `Companhias` (DFP: gravação e consulta), `CompanhiasTrimestrais` (ITR),
  `FatosRelevantes` (IPE), `CompanhiasController` (API) e `ImportarCompanhias` (importador). Tabelas:
  `V11__companhias_camada_larga.sql`, `V13__companhias_itr.sql` e `V14__companhias_ipe.sql`.
- Importação: `./scripts/importar-companhias.sh` (DFP de 2023 a 2025, ITR de 2023 a 2026 e IPE de 2024 a 2026). Para
  escolher, conjuntos e anos: `./scripts/importar-companhias.sh itr 2026`, `./scripts/importar-companhias.sh ipe`,
  `./scripts/importar-companhias.sh 2025` (os três conjuntos, só 2025). Rodar de novo não grava nada em dobro.
- Arquivos completos ficam fora do repositório (aqui, em `~/Documents/de-olho-no-fundo-dados/cvm-cia/`); o recorte usado
  nos testes está em `backend/src/test/resources/cvm-cia/`, com a atribuição da ODbL no README de lá.

## Fontes e licença

| Conjunto | Arquivo | SHA-256 do arquivo lido em 06/12/2026 |
|---|---|---|
| [`CIA_ABERTA/CAD`](https://dados.cvm.gov.br/dataset/cia_aberta-cad) | `cad_cia_aberta.csv` | `0aa3e3ee51068406686160681762de63421d304ae53bfb7e985ac0044f14de80` |
| [`CIA_ABERTA/DOC/DFP`](https://dados.cvm.gov.br/dataset/cia_aberta-doc-dfp) | `dfp_cia_aberta_2023.zip` | `8a1d3fcbe713bb6ea7dbb028605f9a83ee2a94e4157d3b198e04732ad22705ec` |
| | `dfp_cia_aberta_2024.zip` | `ddf81280f2d6e9b1090121ba41b695cd2dd1f87ce5d1a28d58969fd36d2e8c76` |
| | `dfp_cia_aberta_2025.zip` | `d8624b54b2ab2f4963b3b3f3ddc8b159b4e5c9216d9788f711148c8570da31f8` |
| [`CIA_ABERTA/DOC/ITR`](https://dados.cvm.gov.br/dataset/cia_aberta-doc-itr) | `itr_cia_aberta_2023.zip` | `796960808c11cee1741a2a881a139777f13ce53f71710706cf6c31f8cd4b6b8a` |
| | `itr_cia_aberta_2024.zip` | `49830b15019274f9b279a2e7b42c3e0e513df768f5766d2d15fcb908da811fd6` |
| | `itr_cia_aberta_2025.zip` | `6df2922b90783a5e65314c3e48f3acde34564854f050ea7dd0433bffb0a99f1b` |
| | `itr_cia_aberta_2026.zip` | `0722205f10db5bb9017ac844dcfb09ab1a3811f957ed62d678750f00807bd500` |
| [`CIA_ABERTA/DOC/IPE`](https://dados.cvm.gov.br/dataset/cia_aberta-doc-ipe) | `ipe_cia_aberta_2024.zip` | `65878657e487ba86b717e93f112a11cf08faf0356ae245ef6e0e72b0fbac80e2` |
| | `ipe_cia_aberta_2025.zip` | `6a52c8b107a54ee6f96b58656667f659158d37461bdea392167b3ccc82975cf7` |
| | `ipe_cia_aberta_2026.zip` | `049877a08e9e536f74925016a8b6198f83950d5fffd60da176bc19e95a5bc2f6` |

Os quatro conjuntos declaram a licença "Licença Aberta para Bases de Dados (ODbL) do Open Data Commons" (consulta à API
do portal em 06/12/2026; autor: SEP, Superintendência de Relações com Empresas). Vale a mesma atribuição de
[fontes.md](fontes.md): "Contém dados do Portal de Dados Abertos da CVM, disponibilizados sob a Open Database License
(ODbL) 1.0". Os dicionários de dados do portal (`META`) descrevem as colunas, mas não listam os valores possíveis
(`SIT`, `CATEG_REG`, `ORDEM_EXERC`) nem o plano de contas; os valores e as contas abaixo foram conferidos nos próprios
arquivos e no PDF do documento.

## Universo

**Critério:** no cadastro da CVM, `SIT = "ATIVO"`, `CATEG_REG = "Categoria A"` e `TP_MERC = "BOLSA"`, contado por CNPJ.
Em 06/12/2026 são **307 companhias**. O critério está em `companhia.Universo` e é devolvido pela própria API
(`GET /api/companhias`, campo `criterio`).

- O cadastro tem 2.682 linhas e repete o CNPJ, uma linha por tipo de mercado ou registro. Dos 307 CNPJs, 79 têm outras
  linhas no cadastro: 70 de balcão organizado, 8 de balcão não organizado e 5 de registros cancelados (sem mercado,
  alguns com outro código CVM). Nenhum CNPJ satisfaz o critério em duas linhas; se isso acontecer, a importação recusa
  o cadastro em vez de escolher uma delas.
- A linha que satisfaz o critério é a origem gravada (URL, arquivo, número da linha, SHA-256 e data da coleta), com
  setor, categoria, situação e mercado como vieram.
- O cadastro não tem versão: cada importação regrava a última leitura. Quem deixa de satisfazer o critério sai da lista
  (`no_universo = false`) e mantém o que já foi importado.
- **305** das 307 têm DFP de 2025 (data de referência em 2025); **306** têm alguma DFP de 2023 a 2025. As duas sem a de
  2025: AgroGalaxy Participações (em recuperação judicial; última DFP com referência em 31/12/2024) e Massa Falida da
  Brasil Pharma (nenhuma DFP de 2023 a 2025).

## Camada larga: contas usadas e por quê

### Documento, versão e base

- O índice anual (`dfp_cia_aberta_AAAA.csv`) lista **todas** as versões entregues; os CSVs de demonstração trazem só a
  **última**. Cada versão do índice vira uma entrega (data de recebimento e link do documento na CVM); os números são
  da versão que está nas demonstrações. Uma versão nova entra ao lado da antiga e passa a ser a vigente; nada é
  apagado.
- Só o exercício `ÚLTIMO` de cada documento. O `PENÚLTIMO` é a coluna comparativa, que pode ter sido reapresentada no
  ano seguinte; ficou para depois.
- **Base:** a consolidada quando existe com ativo total diferente de zero; senão, a individual, com o motivo gravado
  e devolvido pela API (`motivoBase`). No exercício mais recente: 261 consolidadas e 45 individuais.

### Plano de contas

O plano é reconhecido pela estrutura que a companhia entregou, não pelo nome nem pelo setor: a descrição da conta fixa
3.01 da DRE. Nos arquivos de 2023 a 2025 aparecem três:

| Plano | Descrição da 3.01 | Companhias (exercício mais recente) |
|---|---|---:|
| Empresas (comercial, industrial e outras) | Receita de Venda de Bens e/ou Serviços | 287 |
| Instituição financeira | Receitas de Intermediação Financeira / Receitas da Intermediação Financeira | 17 |
| Seguradora | Receitas das Atividades Seguradoras/Resseguradoras | 2 (BB Seguridade e IRB) |

Uma 3.01 com outra descrição, ou com duas descrições, deixa o plano "não identificado" e todos os números "não
localizado". Não aconteceu nas 307.

Algumas companhias do setor financeiro do cadastro entregam no plano de empresas (Porto Seguro, Caixa Seguridade,
Qualicorp, Wiz, B3, entre outras). Nelas os números aparecem como declarados, porque as contas existem.

### Contas

A conta é reconhecida pelo código **e** pela descrição exata de conta fixa (`ST_CONTA_FIXA = S`). Uma conta parecida com
outro nome nunca entra no lugar. Os pares abaixo foram conferidos nos CSVs de 2023 a 2025 e na DF renderizada no PDF de
cada documento da amostra.

| Número | Demonstração | Código | Descrição aceita | Planos |
|---|---|---|---|---|
| Ativo total | BPA | 1 | Ativo Total | todos |
| Caixa e equivalentes de caixa | BPA | 1.01.01 (empresas, seguradora) ou 1.01 (instituição financeira) | Caixa e Equivalentes de Caixa | todos |
| Empréstimos e financiamentos, circulante | BPP | 2.01.04 | Empréstimos e Financiamentos | empresas |
| Empréstimos e financiamentos, não circulante | BPP | 2.02.01 | Empréstimos e Financiamentos | empresas |
| Patrimônio líquido | BPP | nível 2 (2.03 em empresas e seguradora; 2.07 ou 2.08 em instituição financeira; 2.05 no plano antigo de banco) | Patrimônio Líquido Consolidado / Patrimônio Líquido | todos |
| Receita | DRE | 3.01 | Receita de Venda de Bens e/ou Serviços | empresas |
| Lucro ou prejuízo do período | DRE | nível 2 (3.11 em empresas e banco; 3.09 em parte dos bancos; 3.13 em seguradora e no plano antigo de banco) | Lucro/Prejuízo Consolidado do Período / Lucro/Prejuízo do Período / Lucro ou Prejuízo Líquido Consolidado do Período / Lucro ou Prejuízo Líquido do Período | todos |

O que cada conta inclui, como o plano da CVM a define:

- **Patrimônio líquido e lucro** são os totais, incluindo os acionistas não controladores (2.03.09 e 3.11.02 no plano de
  empresas). A parte da controladora não está na camada larga.
- **Empréstimos e financiamentos** (2.01.04 e 2.02.01) somam três subcontas fixas: empréstimos e financiamentos (.01),
  debêntures (.02) e financiamento por arrendamento (.03). A subconta de arrendamento não é usada do mesmo jeito por
  todas: na amostra, Petrobras e Vale põem ali o passivo de arrendamento (na Petrobras, R$ 238,5 bilhões dos R$ 384
  bilhões da soma), e Axia, JBS e Suzano Holding deixam zero e declaram o arrendamento em outra conta. A dívida bruta
  abaixo é, portanto, o grupo como cada companhia o preencheu; ela não é comparável entre companhias sem olhar a
  subconta .03.
- **Receita:** nos bancos e seguradoras, a 3.01 é receita de intermediação financeira ou de seguros, outro conceito.
  Fica "não se aplica", não é tomada como receita.

### Escala

`ESCALA_MOEDA` vem como `MIL` (quase tudo) ou `UNIDADE`. O valor é guardado como veio (`valor_informado`, com a escala)
e convertido em reais (`valor_reais`), sem arredondar; o banco confere a conversão (`CHECK`).

### Situação de cada número

- `INFORMADO`: a conta existe no documento; valor como veio, em reais, com arquivo e linha.
- `NAO_SE_APLICA`: o plano de contas da companhia não tem a conta (receita e empréstimos em bancos e seguradoras).
- `NAO_LOCALIZADO`: o plano tem a conta, mas ela não está no documento, ou aparece em mais de uma linha com valores
  diferentes. O motivo vai junto.

No exercício mais recente das 306 companhias com DFP, todos os números são `INFORMADO`, fora os 57 `NAO_SE_APLICA`
dos 19 bancos e seguradoras (receita e as duas contas de empréstimos).

### Cálculos rotulados

A API devolve à parte, com `calculo: true`, a fórmula e a situação:

- **Dívida bruta (cálculo)** = empréstimos e financiamentos circulante (2.01.04) + não circulante (2.02.01).
- **Dívida líquida (cálculo)** = dívida bruta − caixa e equivalentes de caixa.

Um número ausente nunca vira zero: o cálculo fica `INCOMPLETO`. Em bancos e seguradoras, os dois ficam
`NAO_SE_APLICA`.

## Camada larga trimestral (ITR)

O ITR (Informações Trimestrais) cobre o 1º, o 2º e o 3º trimestres do exercício; o 4º não tem ITR, está na DFP. O ZIP
anual tem a mesma estrutura da DFP, e as regras são as mesmas, no mesmo código (`LeitorDfp`, `ExtratorCamadaLarga`,
`Indicador`, `Plano`): índice com todas as versões e demonstrações só com a última; só o exercício `ÚLTIMO`; base
consolidada quando tem ativo total diferente de zero, senão a individual com o motivo; plano pela conta 3.01; contas
pelo código e pela descrição exata de conta fixa; conta repetida com o mesmo valor vale uma vez, com valores diferentes
fica "não localizado"; documento sem linha no índice, ou com duas linhas para a mesma versão, é recusado.

### Os dois períodos da DRE

A diferença está na DRE. No `ÚLTIMO` de um ITR, cada conta aparece duas vezes: os **três meses** do trimestre e o
**acumulado** do início do exercício até a data de referência (`DT_INI_EXERC` diferente, `DT_FIM_EXERC` igual). No 1º
trimestre os dois são o mesmo período e há uma linha só. Sem separar os períodos, as duas linhas da mesma conta, com
valores diferentes, ficariam "não localizado" por conflito.

A regra (`companhia.PeriodosItr`):

- **Trimestre:** o período que começa três meses antes do dia seguinte à data de referência (01/07 a 30/09 no ITR de
  30/09). Sem esse período no documento, receita e lucro do trimestre ficam "não localizado", com o motivo.
- **Acumulado:** o período que começa mais cedo. Fica ao lado, só para receita e lucro.
- Balanço (ativo, caixa, empréstimos, patrimônio) é saldo na data de referência, sem período.
- No ITR, toda linha do `ÚLTIMO` tem de terminar na data de referência e o início da DRE tem de ser anterior a ela;
  outra coisa recusa o arquivo.

O que os arquivos de 2023 a 2026 mostram, nas companhias do universo: todo documento tem o período de três meses; no 2º
e no 3º trimestre, também o de seis ou nove meses; nenhuma linha termina fora da data de referência. Cinco companhias
têm exercício que não termina em dezembro (Jalles Machado, CTC, BrasilAgro, São Martinho e Camil): nelas o acumulado
começa no início do exercício delas, e o "3º trimestre" é o terceiro do exercício, não o de julho a setembro. A data de
referência e os dois períodos vão na API.

### Números

Importação completa (`CompanhiasTrimestresDocumentosOficiaisIT`, 06/12/2026), nenhum documento recusado:

| ITR | Entregas no índice (universo) | Trimestres gravados | Companhias | Consolidado / individual | Informado | Não localizado | Não se aplica |
|---|---:|---:|---:|---|---:|---:|---:|
| 2023 | 1.041 | 903 | 301 | 778 / 125 | 7.881 | 30 | 216 |
| 2024 | 1.054 | 918 | 306 | 785 / 133 | 8.031 | 3 | 228 |
| 2025 | 1.012 | 918 | 306 | 788 / 130 | 8.034 | 0 | 228 |
| 2026 | 946 | 889 | 302 | 765 / 124 | 7.773 | 0 | 228 |

Contados os nove números de cada trimestre (sete da camada mais receita e lucro acumulados). Entregas a mais que
trimestres são as versões anteriores, guardadas em `itr_entrega`. Em nenhum documento faltou o período de três meses.
O ITR de 2026 vai até 30/09/2026.

## Fatos relevantes e comunicados (IPE)

**Critério:** no IPE da CVM (`CIA_ABERTA/DOC/IPE`), as categorias "Fato Relevante" e "Comunicado ao Mercado"
(`companhia.LeitorIpe.CATEGORIAS`), das companhias do universo. O critério é devolvido pela API (campo `criterio`).
Assembleias, atas, avisos aos acionistas, calendários e as outras categorias ficam de fora.

De cada documento entram, como a CVM publica: data de entrega, data de referência, categoria, tipo, espécie, assunto,
tipo de apresentação, protocolo, versão e o link do documento. Não há resumo, classificação nem leitura do conteúdo.
Campos vazios na CVM ficam nulos (o tipo do fato relevante vem sempre vazio; o assunto vem vazio em cerca de 10% dos
documentos, sobretudo nas declarações de participação acionária, que têm a espécie).

O que os arquivos de 2024 a 2026 mostram, e o que a importação faz com isso:

| O quê | Tratamento |
|---|---|
| O protocolo de entrega reúne mais de um documento (fato relevante e comunicado na mesma entrega, com links diferentes; 5 casos no universo) | A chave é o link do documento, único em cada arquivo. Link repetido recusa o arquivo. |
| O arquivo traz só a versão mais recente de cada documento; a reapresentação vem com outro protocolo e outro link | Cada versão importada fica gravada, com a versão e o tipo de apresentação. Se a reapresentação chegar depois da original já importada, as duas aparecem. |
| Data de referência informada pela companhia fora do lugar (anos como 2924, 3024 e 3036; cerca de 150 documentos por ano com entrega antes da referência) | Guardada como veio. A ordem é pela data de entrega, que é a da CVM. |
| Aspas soltas no assunto (cerca de 110 documentos) | Mesmo leitor de CSV da DFP: separador `;`, uma linha física por registro. |

Importação completa (06/12/2026), nenhum arquivo recusado:

| IPE | Documentos gravados | Companhias | Fatos relevantes | Comunicados ao mercado |
|---|---:|---:|---:|---:|
| 2024 | 6.662 | 294 | 1.696 | 4.966 |
| 2025 | 6.398 | 294 | 1.713 | 4.685 |
| 2026 (até 06/12) | 5.843 | 284 | 1.579 | 4.264 |

## Proveniência e reimportação

Cada número leva: URL do ZIP da CVM, nome do CSV, número da linha (a do cabeçalho é a 1), versão, data de entrega e
link do documento (do índice), SHA-256 do ZIP e data da coleta. A CVM regera os ZIPs anuais (fontes.md): o SHA-256 e
a posição das linhas mudam sem o dado mudar. Por isso a reimportação compara o **conteúdo** (base, plano e, por número,
situação, conta, valor e escala; `conteudo_sha256`), não o arquivo. Mesmo conteúdo: nada é gravado e a proveniência
continua a da primeira coleta. Conteúdo diferente na mesma versão: a importação falha sem sobrescrever.

## Exceções encontradas nos arquivos

| O quê | Onde | Tratamento |
|---|---|---|
| Aspas soltas dentro do campo, sem campo entre aspas | DFP 2025, BPA consolidado da BRF, conta 1.01.02.01.03 `("VJORA")`; cadastro, endereços com `sala "I"` | O separador é só `;` e cada linha física é um registro; linha com outro número de colunas recusa o arquivo. O leitor de CSV com aspas dos fundos (`CsvCvm.separar`) recusaria esses arquivos. |
| Demonstração consolidada entregue toda zerada | TIM (2024 e 2025), Rio Paranapanema Energia (2023 a 2025), CELGPAR (2023) | Base individual, com o motivo "A demonstração consolidada foi entregue com ativo total zero." |
| Bloco de contas repetido no mesmo CSV | DFP 2023: Brisanet, Automob e Bradsaúde (duas vezes), Belora (quatro vezes), com os mesmos valores | Vale uma vez; as outras linhas ficam em `linhasRepetidas`. Com valores diferentes, ficaria `NAO_LOCALIZADO`. |
| Plano antigo de banco, com "Disponibilidades" em 1.01.01 | Banese, DFP individual de 2023 e 2024 | Caixa e equivalentes `NAO_LOCALIZADO`: "Disponibilidades" não é "Caixa e Equivalentes de Caixa". Patrimônio líquido (2.05) e lucro (3.13) são lidos. Em 2025 o Banese já usa o plano atual. |
| Duas linhas no índice para a mesma versão, com documentos diferentes | Banco Votorantim (2025), TRV XLIII e Travessia VI (2023 e 2024), todas fora do universo | Se acontecer no universo, o documento é recusado e listado no log da importação: sem a entrega certa não há data nem link a citar. |
| Exercício social que não termina em dezembro | 10 companhias no índice de 2025 (Raízen, São Martinho, Camil, BrasilAgro, entre outras: 28/02, 31/03, 30/06 ou 30/09/2025) | A data de referência é a do documento. O exercício encerrado em 2026 dessas companhias está em `dfp_cia_aberta_2026.zip`, que não foi importado. |

## Conferência numa amostra

**Critério da amostra (escrito antes de olhar os números):** as cinco maiores do universo pelo ativo total do
exercício mais recente importado, fora bancos e seguradoras, isto é, fora quem entrega no plano de instituição
financeira ou de seguradora e fora os setores do cadastro "Bancos", "Seguradoras e Corretoras", "Intermediação
Financeira", "Emp. Adm. Part. - Intermediação Financeira" e "Emp. Adm. Part. - Seguradoras e Corretoras". O critério
está escrito em `CompanhiasDocumentosOficiaisIT`, que recalcula a amostra a partir dos arquivos reais.

Resultado: **Petrobras, Vale, Axia Energia, JBS e Suzano Holding**, todas com a DFP de 31/12/2025 na base
consolidada. (A Suzano S.A., controlada da Suzano Holding, é a sexta: R$ 167,94 bilhões contra R$ 167,98 bilhões.)

**Como foi conferido:** para cada companhia, o documento da CVM foi baixado pelo `LINK_DOC` do índice (um ZIP com o XML
do formulário e um PDF) e o texto do PDF foi extraído com `pdftotext`. Cada número foi comparado em duas visões:

1. **DF no PDF do documento** (seção "DFs Consolidadas", em R$ mil): mesma entrega, layout da CVM. Confere se a conta
   e a linha certas foram lidas.
2. **Texto da própria companhia no mesmo PDF** (relatório da administração e notas explicativas, em R$ mil ou
   R$ milhões): visão independente da tabela padronizada. Onde a nota mostra os componentes, a soma foi conferida.

Resultado: **35 de 35 números iguais na visão 1. Na visão 2, 25 de 35 foram encontrados no texto da companhia**,
todos iguais a menos do arredondamento para milhões; em dois da Axia, a nota de segmentos, em R$ mil, difere de R$ 1 mil
a R$ 2 mil (ver a divergência abaixo). Os 10 que não aparecem no texto da companhia foram conferidos só na visão 1.

Valores em R$ (como a API devolve). Página = página do PDF do documento.

**Petrobras** (DFP 2025 v1, entregue em 05/03/2026, [documento 155122](http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=155122))

| Número | Valor | Visão 1 | Visão 2 |
|---|---:|---|---|
| Ativo total | 1.223.389.000.000 | p. 13 | nota de segmentos, total do ativo 1.223.389 milhões (p. 131) |
| Caixa e equivalentes | 35.608.000.000 | p. 13 | relatório da administração, caixa no fim do período 35.608 (p. 44); nota de caixa, total 35.608 (p. 122) |
| Empréstimos, circulante | 67.253.000.000 | p. 14 | financiamentos circulante 12.027 (p. 191) + arrendamentos circulante 55.226 (p. 195) = 67.253 |
| Empréstimos, não circulante | 316.772.000.000 | p. 14 | financiamentos 133.462 (p. 191) + arrendamentos 183.310 (p. 195) = 316.772 |
| Patrimônio líquido | 417.587.000.000 | p. 14 | não encontrado no texto |
| Receita | 497.549.000.000 | p. 15 | receita de vendas 497.549 (p. 40 e nota 9, p. 124) |
| Lucro líquido | 110.605.000.000 | p. 15 | lucro líquido 110.605 (p. 41; nota de segmentos, p. 130) |

**Vale** (DFP 2025 v2, entregue em 12/03/2026, [documento 155313](http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=155313))

| Número | Valor | Visão 1 | Visão 2 |
|---|---:|---|---|
| Ativo total | 476.094.000.000 | p. 17 | não encontrado no texto |
| Caixa e equivalentes | 40.563.000.000 | p. 17 | nota de caixa, 40.563 milhões (p. 99) |
| Empréstimos, circulante | 3.731.000.000 | p. 19 | empréstimos e financiamentos 2.847 + arrendamentos 884 (p. 91) = 3.731 |
| Empréstimos, não circulante | 99.726.000.000 | p. 19 | empréstimos e financiamentos 96.932 + arrendamentos 2.794 (p. 91) = 99.726 |
| Patrimônio líquido | 188.926.000.000 | p. 20 | não encontrado no texto |
| Receita | 213.595.000.000 | p. 22 | receita de vendas, líquida, total 213.595 (nota de segmentos, p. 56) |
| Lucro líquido | 11.811.000.000 | p. 22 | não encontrado no texto (aparece só na DVA da própria DFP, 7.08.04, p. 30) |

**Axia Energia** (DFP 2025 v1, entregue em 26/02/2026, [documento 154939](http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=154939))

| Número | Valor | Visão 1 | Visão 2 |
|---|---:|---|---|
| Ativo total | 279.685.593.000 | p. 14 | não encontrado no texto |
| Caixa e equivalentes | 16.417.860.000 | p. 14 | 16.417.860 mil (p. 148) |
| Empréstimos, circulante | 13.204.168.000 | p. 16 | nota de empréstimos, consolidado circulante 13.204.168 (p. 124) |
| Empréstimos, não circulante | 61.091.597.000 | p. 16 | não circulante 61.091.597 (p. 124) |
| Patrimônio líquido | 118.501.657.000 | p. 17 | total do patrimônio líquido 118.501.657 (p. 149) |
| Receita | 41.281.596.000 | p. 18 | 41.282 milhões (p. 40); na nota de segmentos, **41.281.595** e 41.281.594 mil (p. 146 e 143) |
| Lucro líquido | 6.559.659.000 | p. 18 | 6.560 milhões (p. 40); na nota de segmentos, **6.559.657** mil (p. 146) |

**JBS** (DFP 2025 v1, entregue em 25/03/2026, [documento 155687](http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=155687))

| Número | Valor | Visão 1 | Visão 2 |
|---|---:|---|---|
| Ativo total | 247.689.021.000 | p. 17 | nota de segmentos: 253.405.589 − eliminações 5.716.568 = 247.689.021 mil (p. 77) |
| Caixa e equivalentes | 25.054.137.000 | p. 17 | 25.054.137 mil (p. 87) |
| Empréstimos, circulante | 4.583.966.000 | p. 19 | 4.583.966 mil (p. 59 e 87) |
| Empréstimos, não circulante | 111.464.762.000 | p. 20 | 111.464.762 mil (p. 59); total 116.048.728 (p. 87) |
| Patrimônio líquido | 51.594.835.000 | p. 21 | não encontrado no texto |
| Receita | 480.583.047.000 | p. 22 | receita líquida 480.583.047 mil (p. 73) |
| Lucro líquido | 12.535.912.000 | p. 22 | não encontrado no texto (aparece na DMPL e na DVA da própria DFP, p. 26 e 30) |

**Suzano Holding** (DFP 2025 v1, entregue em 18/03/2026, [documento 155470](http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=155470))

| Número | Valor | Visão 1 | Visão 2 |
|---|---:|---|---|
| Ativo total | 167.979.969.000 | p. 16 | não encontrado no texto |
| Caixa e equivalentes | 15.206.854.000 | p. 16 | 15.206.854 mil (p. 57) |
| Empréstimos, circulante | 3.004.905.000 | p. 18 | 3.004.905 mil (p. 96) |
| Empréstimos, não circulante | 91.796.352.000 | p. 19 | 91.796.352 mil; total 94.801.257 (p. 96) |
| Patrimônio líquido | 42.648.767.000 | p. 19 | não encontrado no texto |
| Receita | 50.116.256.000 | p. 21 | receita líquida 50.116.256 mil (p. 121) |
| Lucro líquido | 13.443.772.000 | p. 21 | não encontrado no texto (aparece só na DVA da própria DFP, p. 31) |

**Divergência registrada (Axia):** a DRE consolidada declara lucro de 6.559.659 mil e receita de 41.281.596 mil; a
DMPL da mesma DFP fecha o lucro em 6.559.658 mil (p. 22), e a nota de segmentos mostra 6.559.657 e 41.281.595 mil. Na
nota de empréstimos, o circulante aparece como 13.204.168 mil numa tabela e 13.204.167 mil em outra (p. 124). São
diferenças de R$ 1 mil a R$ 2 mil entre demonstrações da mesma companhia. A camada larga mostra o valor da DRE e do
balanço, como vieram.

**O que não deu para conferir:**

- 10 números (patrimônio líquido de Petrobras, Vale, JBS e Suzano Holding; ativo total de Vale, Axia e Suzano
  Holding; lucro de Vale, JBS e Suzano Holding) não aparecem no texto da companhia dentro do PDF; foram conferidos só
  contra a DF renderizada pela CVM, que vem da mesma entrega que o CSV. A DF em PDF publicada pela própria companhia (no site de
  relações com investidores ou na categoria de demonstrações financeiras do `IPE`) não foi baixada.
- Os cinco PDFs baixados pelo `LINK_DOC` terminam em bytes zero, e quatro têm tamanho exato de 8 MiB ou 16 MiB, o que
  sugere arquivo cortado na geração. O `pdftotext` leu 95 a 246 páginas de cada um; não foi verificado se faltam
  páginas no fim (notas finais ou parecer).
- A conferência cobre o exercício de 2025 da amostra. Os exercícios de 2023 e 2024 e as outras 301 companhias valem pela
  mesma regra, sem conferência própria.
- Nenhum documento da CVM com o plano de contas fixas foi localizado na página dos conjuntos; os códigos e descrições
  foram conferidos nos dados (contas com `ST_CONTA_FIXA = S`) e nas DFs renderizadas.

Além da amostra, a importação completa foi comparada com um protótipo independente (Python, mesmas regras escritas de
outro jeito) nas 306 companhias: os números coincidem, fora os das companhias com consolidado zerado, em que o
protótipo ainda não tinha a regra da base.

## Conferência do ITR numa amostra

**Critério da amostra:** as mesmas cinco da DFP, pelo critério escrito acima (maiores pelo ativo total da DFP mais
recente, fora bancos e seguradoras): Petrobras, Vale, Axia Energia, JBS e Suzano Holding. Para cada uma, o ITR mais
recente: 30/09/2026, base consolidada. São nove números por companhia (os sete da camada, com receita e lucro dos três
meses, mais receita e lucro acumulados), 45 no total.

**Como foi conferido** (script fora do repositório, sobre os mesmos CSVs e os PDFs do documento):

1. **Contra o ITR publicado:** o documento de cada companhia foi baixado pelo `LINK_DOC` do índice (ZIP com o XML do
   formulário e o PDF) e o texto do PDF extraído com `pdftotext -layout`. Na linha da conta, o primeiro número tem de
   ser o valor do trimestre (ou o saldo) e o segundo, o acumulado; o cabeçalho da DRE confirma a ordem ("Trimestre
   Atual 01/07/2026 à 30/09/2026", "Acumulado do Atual Exercício 01/01/2026 à 30/09/2026").
2. **Contra a DFP:** o saldo de 31/12/2025 que o ITR de 31/03/2026 traz na coluna comparativa (`PENÚLTIMO`) é comparado
   com o número da DFP de 2025 importada (cinco números do balanço por companhia, 25 no total).
3. **Contra o ITR do ano anterior:** a coluna comparativa da DRE do ITR de 30/09/2026 (três meses e acumulado de 2025) é
   comparada com o ITR de 30/09/2025 importado (20 números).

Resultado: **45 de 45 iguais na conferência 1, 24 de 25 na 2 e 20 de 20 na 3.**

| Companhia | Documento (versão, entrega) | Ativo total | Receita 3 meses | Receita acumulada | Lucro 3 meses | Lucro acumulado | Páginas do PDF |
|---|---|---:|---:|---:|---:|---:|---|
| Petrobras | [162255](http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=162255) (v1, 10/11/2026) | 1.326.467.000 | 169.353.000 | 462.569.000 | 39.783.000 | 125.039.000 | 13 a 15 |
| Vale | [161911](http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=161911) (v2, 29/10/2026) | 458.197.000 | 54.462.000 | 156.154.000 | 6.536.000 | 23.776.000 | 12 a 15 |
| Axia Energia | [161996](http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=161996) (v1, 04/11/2026) | 281.914.635 | 10.036.821 | 33.936.708 | 1.112.819 | 4.934.255 | 14 a 18 |
| JBS | [162166](http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=162166) (v1, 09/11/2026) | 242.793.410 | 116.810.537 | 351.049.380 | 702.041 | 1.168.098 | 12 a 16 |
| Suzano Holding | [162425](http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=162425) (v1, 12/11/2026) | 190.626.929 | 16.515.544 | 39.074.093 | 2.085.026 | 8.207.358 | 11 a 15 |

Valores em R$ mil, como no documento (a API devolve em reais). Os outros quatro números de cada companhia (caixa,
empréstimos circulante e não circulante, patrimônio líquido) também conferem com o PDF, nas mesmas páginas do balanço.

**Divergência registrada (Axia, conferência 2):** o patrimônio líquido de 31/12/2025 aparece como 118.501.656 mil na
coluna comparativa do ITR de 31/03/2026 e como 118.501.657 mil na DFP de 2025. É R$ 1 mil de diferença entre dois
documentos da mesma companhia, como as de R$ 1 mil a R$ 2 mil já registradas na DFP dela. A camada larga mostra cada
documento como veio e não usa a coluna comparativa.

**Conferência automática em todas as companhias:** para cada companhia e ano com os três ITR na mesma base e exercício
começando em 1º de janeiro, a soma dos três meses do 1º, 2º e 3º trimestres foi comparada com o acumulado do 3º, em
receita e lucro (`CompanhiasTrimestresDocumentosOficiaisIT`). Foram 2.287 comparações: 1.907 iguais e 380 diferentes.

| Diferença | Receita | Lucro | Total |
|---|---:|---:|---:|
| Até R$ 2 mil (arredondamento dos documentos em R$ mil) | 61 | 160 | 221 |
| Acima de R$ 2 mil e abaixo de 1% do acumulado | 30 | 52 | 82 |
| 1% ou mais (48 companhias) | 35 | 42 | 77 |

As diferenças de 1% ou mais vêm dos documentos como foram entregues. Exemplos: na CEG (Cia. Distrib. de Gás do Rio de
Janeiro), o ITR de 30/09/2024 traz no acumulado do ano o mesmo valor dos três meses (R$ 1.349.106 mil); na Hapvida, os
ITR de 2023 têm receita de três meses do 2º trimestre (R$ 6,8 bilhões) maior que o acumulado do 3º (R$ 3,4 bilhões); na
Fica Empreendimentos, o acumulado de 30/09/2026 é zero. Também entram aqui reapresentações de um trimestre sem a dos
outros. A camada mostra cada ITR como a companhia entregou e não corrige nem escolhe entre o trimestre e o acumulado;
a soma é um relatório do teste, não uma regra de importação. A lista completa sai em
`target/companhias-oficial/trimestres-amostra.txt`.

**O que não deu para conferir:**

- A conferência 1 usa a DF que a CVM renderiza da mesma entrega que gerou o CSV; não é uma fonte independente do número,
  confirma a conta, a linha e a coluna lidas. O ITR em PDF publicado pela própria companhia não foi baixado.
- Três dos cinco PDFs baixados têm exatamente 8 MiB, como na DFP, o que sugere arquivo cortado na geração; as páginas
  usadas (11 a 18) estão no começo do arquivo.
- Os ITR de 2023 e 2024 e os outros trimestres valem pela mesma regra, sem conferência própria além da soma automática.

## API

- `GET /api/companhias`: `criterio`, `total`, `comDfp` e, por companhia (em ordem de denominação), os dados do cadastro
  com a origem e o `ultimoExercicio` (nulo sem DFP).
- `GET /api/companhias/{cnpj}`: aceita o CNPJ com ou sem pontuação e sem o zero à esquerda (sem a barra, que não cabe
  no caminho). Devolve a companhia e `exercicios`: por data de referência, a versão vigente, com `numeros` (situação,
  valor em reais, valor e escala como vieram, conta, demonstração, arquivo, linha, linhas repetidas e motivo),
  `calculos` (dívida bruta e líquida, rotuladas) e `versoesEntregues`. CNPJ inválido: 400; fora do universo importado:
  404.
- `GET /api/companhias/{cnpj}/trimestres`: a companhia e `trimestres`, por data de referência, na versão vigente, com
  os mesmos campos dos exercícios da DFP e mais `periodoTrimestre` e `periodoAcumulado` (`inicio` e `fim`). `numeros`
  tem os sete números (balanço na data e receita e lucro dos três meses); `acumulado`, receita e lucro do início do
  exercício até a data. `calculos` usa o balanço da data. Companhia sem ITR: lista vazia. CNPJ inválido: 400; fora do
  universo importado: 404.
- `GET /api/companhias/{cnpj}/fatos-relevantes?limite=20`: a companhia, o `criterio`, o `total` de documentos
  importados e os `limite` mais recentes pela data de entrega (padrão 20, de 1 a 100; fora disso, 400). Cada documento
  com datas, categoria, tipo, espécie, assunto, tipo de apresentação, versão, protocolo, link e `origem` (URL do ZIP,
  arquivo, linha, SHA-256 e data da coleta).

## Telas

- **`/companhias`**: o critério do universo escrito na página (e a regra exata que a importação aplica, o campo
  `criterio` da API), quantas companhias e quantas têm DFP, e uma linha por companhia com CNPJ, setor declarado,
  exercício, versão e data de entrega da DFP mais recente (link para o documento na CVM) e os sete números, mais a
  dívida líquida rotulada como cálculo. Busca por nome (sem diferença de acento) ou CNPJ e filtro por setor declarado,
  num formulário GET renderizado no servidor. Os valores aparecem em R$ milhões com uma casa, só para leitura; o que
  arredondaria para 0,0 sem ser zero aparece como "menos de 0,1". Sem valor, a palavra da situação ("não se aplica",
  "não localizado"), nunca zero.
- **`/companhias/{cnpj}`**: cadastro na CVM (com arquivo e linha do cadastro) e, por exercício, cada número com o valor
  exato em reais e como veio (valor e escala), situação, arquivo, linha, versão, data de entrega e a conta usada; "não
  se aplica" com o motivo; dívida bruta e líquida numa tabela à parte, como cálculo, com a fórmula; versões entregues,
  SHA-256 do ZIP e coleta. CNPJ inválido ou fora do universo importado dá 404. Tem o botão "na minha lista"
  (`aria-pressed`), o mesmo dos fundos, com a denominação social como rótulo.
- **`/minha-lista`**: o servidor consulta a lista inteira das companhias e monta o painel de todas (ativo, caixa,
  patrimônio líquido, receita, lucro e dívida líquida, em R$ milhões, com o exercício e a entrega citados uma vez); o
  navegador mostra só os das marcadas. A consulta é a mesma para qualquer visitante: nada da lista vai em requisição,
  URL, cookie ou log. Com as 307 companhias, o HTML de `/minha-lista` fica em cerca de 32 KB e o de `/companhias` em
  cerca de 61 KB com gzip (medido com uma lista sintética de 307 linhas montada a partir das amostras; falta medir com
  a base real).

**Amostras do CI.** O job de acessibilidade não tem banco: `frontend/scripts/api-amostras.mjs` serve
`frontend/scripts/amostras/companhias.json` e `companhia-<cnpj>.json`, que são as respostas da API sobre o recorte de
teste (`backend/src/test/resources/cvm-cia/`, 7 companhias, 6 com DFP). `CompanhiasApiIT` compara as amostras com a
resposta da API e falha se o contrato mudar; `-Damostras.atualizar=true` regera os arquivos. O SHA-256 citado nelas é o
do ZIP montado com o recorte (entradas com data fixa, para sair igual em qualquer máquina), não o do arquivo da CVM. O
axe passa em `/companhias` e, do recorte, na companhia de maior ativo total do plano de empresas e do plano de
instituição financeira; `frontend/scripts/privacidade-lista.mjs` marca a primeira companhia com DFP na ordem da página.

## Testes

- Frontend: `frontend/companhias.test.mjs` (CNPJ do endereço, busca e filtro, valores, "não se aplica" em bancos e
  seguradoras, proveniência de cada número nas amostras, links só da CVM, painéis da Minha lista) e
  `frontend/minha-lista.test.mjs` (item de companhia na lista e privacidade).
- Domínio (`companhia`, no PITest): leitura do cadastro e do critério, leitor de CSV sem aspas, leitor da DFP (filtros,
  recusas), identificação do plano, base, contas, repetição e conflito, cálculos, e propriedades com jqwik (ordem e
  repetição de linhas não mudam os números; MIL = 1000 × UNIDADE; dívida líquida + caixa = dívida bruta; CNPJ válido
  sobrevive à perda do zero à esquerda).
- `CompanhiasApiIT` (Testcontainers, recorte real): lista e detalhe, proveniência, não se aplica, consolidado zerado,
  reimportação sem duplicar, conflito sem sobrescrever, versão nova vigente, saída do critério.
- `CompanhiasDocumentosOficiaisIT`: só com `CVM_CIA_DADOS` apontando para os arquivos completos; importa tudo, confere
  307, 305 e 306 e a amostra, e grava `target/companhias-oficial/` (camada larga de todas e a amostra).
- ITR e IPE no domínio: `LeitorItrTest` (índice e demonstrações do recorte, período de cada linha, recusas),
  `ExtratorTrimestreTest` (Petrobras nos três trimestres, versão 2 do 2º, banco, base individual sem consolidado, DRE
  sem os três meses, três períodos, conteúdo para a reimportação), `LeitorIpeTest` (categorias, universo, campos como
  vieram, aspas, link repetido, recusas) e a propriedade de que a ordem das linhas não troca os períodos.
- `CompanhiasTrimestraisApiIT` e `FatosRelevantesApiIT` (Testcontainers, recortes reais): API, proveniência, versão
  vigente, reimportação sem duplicar, conflito sem sobrescrever, limite e ordem.
- `CompanhiasTrimestresDocumentosOficiaisIT`: com `CVM_CIA_DADOS`, importa cadastro, DFP 2025, ITR de 2023 a 2026 e IPE
  de 2024 a 2026, confere que nenhum documento foi recusado e a soma dos trimestres, e grava em
  `target/companhias-oficial/` os trimestres de todas (`trimestres.tsv`) e a amostra (`trimestres-amostra.txt`).

## Próximos passos

- **Trimestres e fatos relevantes nas telas:** a página da companhia ainda mostra só a DFP; a API de
  `/trimestres` e `/fatos-relevantes` já existe.
- **Painel de risco da companhia** (Fase 9): dívida que vence em 12 e 24 meses ao lado do caixa e fatos relevantes;
  depende do cronograma de dívida.
- **Navegação no celular:** com "Companhias", a faixa do topo passa a ocupar três linhas em 390 px.
- **Memória do ITR:** a leitura do ZIP anual do ITR não cabe no heap de 460 MiB da instância (limite de 768m); na
  AWS a importação roda com `FUNDO_LIMITE_BACKEND=1536m` ([deploy-aws.md](deploy-aws.md)). Ler o ZIP em fluxo, entrada
  por entrada, tiraria essa exceção.
- `dfp_cia_aberta_2026.zip`, para as companhias com exercício encerrado antes de dezembro.
- Subcontas de empréstimos (.01, .02 e .03) na API, para separar o arrendamento da dívida bruta.
- Coluna `PENÚLTIMO` (comparativa reapresentada) ao lado do número original, como divergência entre versões.
- Conferir a amostra contra a DF em PDF publicada pela própria companhia, para os 10 números sem visão independente.
- 4º trimestre isolado (DFP anual menos o acumulado do 3º trimestre): não é calculado; seria um cálculo rotulado, com a
  ressalva de que a DFP e o ITR podem ter versões e reapresentações diferentes.
- Fatos relevantes: marcar a versão anterior quando chega a reapresentação (o arquivo do IPE não liga as duas); o
  painel de risco da companhia usa a lista como está.
