# Companhias abertas: universo e camada larga (Fase 9)

Atualizado em 06/12/2026. Primeira entrega da Fase 9 para companhias ([ROTEIRO.md](ROTEIRO.md), itens "Universo de
companhias" e "Camada larga"): o universo por critério público e, para cada companhia, sete números anuais da DFP de
2023 a 2025, cada um com arquivo, linha, versão, data de entrega, SHA-256 do arquivo e link do documento na CVM.
As telas (lista do universo, página da companhia e painel na Minha lista) estão em [Telas](#telas); ITR e fatos
relevantes ficam para depois (ver [Próximos passos](#próximos-passos)).

- Código: `backend/src/main/java/br/dev/deolho/fundo/companhia/` (regras, sem Spring, banco nem HTTP; no PITest) e, na
  raiz, `CompanhiasCvm` (ZIP e decodificação), `Companhias` (gravação e consulta), `CompanhiasController` (API) e
  `ImportarCompanhias` (importador). Tabelas: `V11__companhias_camada_larga.sql`.
- Importação: `./scripts/importar-companhias.sh` (DFP de 2023 a 2025) ou `./scripts/importar-companhias.sh 2025`.
- Arquivos completos ficam fora do repositório (aqui, em `~/Documents/de-olho-no-fundo-dados/cvm-cia/`); o recorte usado
  nos testes está em `backend/src/test/resources/cvm-cia/`, com a atribuição da ODbL no README de lá.

## Fontes e licença

| Conjunto | Arquivo | SHA-256 do arquivo lido em 06/12/2026 |
|---|---|---|
| [`CIA_ABERTA/CAD`](https://dados.cvm.gov.br/dataset/cia_aberta-cad) | `cad_cia_aberta.csv` | `0aa3e3ee51068406686160681762de63421d304ae53bfb7e985ac0044f14de80` |
| [`CIA_ABERTA/DOC/DFP`](https://dados.cvm.gov.br/dataset/cia_aberta-doc-dfp) | `dfp_cia_aberta_2023.zip` | `8a1d3fcbe713bb6ea7dbb028605f9a83ee2a94e4157d3b198e04732ad22705ec` |
| | `dfp_cia_aberta_2024.zip` | `ddf81280f2d6e9b1090121ba41b695cd2dd1f87ce5d1a28d58969fd36d2e8c76` |
| | `dfp_cia_aberta_2025.zip` | `d8624b54b2ab2f4963b3b3f3ddc8b159b4e5c9216d9788f711148c8570da31f8` |

Os dois conjuntos declaram a licença "Licença Aberta para Bases de Dados (ODbL) do Open Data Commons" (consulta à API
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

## API

- `GET /api/companhias`: `criterio`, `total`, `comDfp` e, por companhia (em ordem de denominação), os dados do cadastro
  com a origem e o `ultimoExercicio` (nulo sem DFP).
- `GET /api/companhias/{cnpj}`: aceita o CNPJ com ou sem pontuação e sem o zero à esquerda (sem a barra, que não cabe
  no caminho). Devolve a companhia e `exercicios`: por data de referência, a versão vigente, com `numeros` (situação,
  valor em reais, valor e escala como vieram, conta, demonstração, arquivo, linha, linhas repetidas e motivo),
  `calculos` (dívida bruta e líquida, rotuladas) e `versoesEntregues`. CNPJ inválido: 400; fora do universo importado:
  404.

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

## Próximos passos

- **ITR** (`CIA_ABERTA/DOC/ITR`): a mesma camada nos trimestres, com a mesma regra de versão.
- **Fatos relevantes e comunicados** (`CIA_ABERTA/DOC/IPE`): data, assunto e link, sem resumo automático.
- **Painel de risco da companhia** (Fase 9): dívida que vence em 12 e 24 meses ao lado do caixa e fatos relevantes;
  depende do ITR e do cronograma de dívida.
- **Axe em `/minha-lista` com uma companhia real guardada:** a lista fictícia de `frontend/scripts/axe.mjs` ainda tem
  só uma companhia inventada (que mostra o aviso de fora do universo). O painel real foi conferido com o axe à mão e
  pelo `privacidade-lista.mjs`; trocar a companhia fictícia por uma do recorte depois do merge do outro trabalho no
  axe.
- **Navegação no celular:** com "Companhias", a faixa do topo passa a ocupar três linhas em 390 px.
- `dfp_cia_aberta_2026.zip`, para as companhias com exercício encerrado antes de dezembro.
- Subcontas de empréstimos (.01, .02 e .03) na API, para separar o arrendamento da dívida bruta.
- Coluna `PENÚLTIMO` (comparativa reapresentada) ao lado do número original, como divergência entre versões.
- Conferir a amostra contra a DF em PDF publicada pela própria companhia, para os 10 números sem visão independente.
