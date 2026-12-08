# Roteiro de leitura: o site mais fácil de ler

Pedido do dono (07/12/2026): "um roteiro de como deixar esse site melhor, mais fácil de ser lido". Dois públicos:
o investidor pessoa física que não é especialista em crédito ou em fundos, e o avaliador técnico que olha o projeto
como portfólio. Este documento tem três partes: o diagnóstico medido (antes de mudar código), os princípios que as
mudanças seguem e as etapas, cada uma com critério de aceite que se mede com script. A Etapa 1 foi implementada no
branch `feat/leitura`; o resultado está no fim.

## 1. Como foi medido

- Build de produção (`next build` + `next start`) com a API de amostras (`frontend/scripts/api-amostras.mjs`), como
  no job de acessibilidade do CI, e o site no ar (`https://dtzljvdhpfcyx.cloudfront.net`) para conferir. As alturas
  batem com diferença de até 20 px nas rotas do RURA11; as rotas de companhias divergem porque o site no ar tem a
  lista inteira da CVM e as amostras têm um recorte (no ar, `/companhias` mede 25.823 px no computador e 29.171 px
  no celular).
- Duas telas: computador 1366 × 900 e celular 375 × 812 (densidade 2, toque). Chromium headless
  (`zenika/alpine-chrome:with-puppeteer`), movimento reduzido.
- Medidas por página: altura total; número de `h2` e de `<details>`; posição do topo do primeiro gráfico
  (`svg[role=img]` visível); frases do texto corrido (`p`, `li`, `dd`, `figcaption`, `summary`), com a média de
  palavras por frase e as acima de 30 palavras; siglas e se a primeira ocorrência traz o nome por extenso ao lado;
  frases idênticas em mais de uma página; barra de âncoras (links, largura total, quantos cabem na tela);
  tamanho de fonte calculado dos níveis de texto.
- A contagem de "números sem unidade" foi tentada por heurística (número sem `%`, `R$`, `mi`, data ou palavra de
  unidade a 14 caracteres) e descartada como métrica: quase todos os achados eram número de página, de nota ou de
  documento ("pp. 2–3", "Nota 21") e células de tabela cuja unidade está no cabeçalho. Nas frases-resposta da home
  nenhum número saiu sem unidade ou sem competência.
- Capturas (página inteira e primeira tela) e o JSON com todas as medidas ficam fora do repositório, em
  `/tmp/claude-1000/s/366077685765/scratchpad/leitura/` (`antes-*`, `noar-*`, `depois-*`).

## 2. Diagnóstico (antes)

### 2.1 Tamanho, estrutura e primeiro gráfico

| Página | Altura 1366 | Altura 375 | Topo do 1º gráfico em 375 | `h2` | `<details>` | Frases | Palavras/frase | Frases > 30 palavras | Maior frase |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `/` | 6.505 | 10.851 | 824 | 9 | 6 | 105 | 15,6 | 6 | 52 |
| `/devedores` | 7.349 | 8.609 | 953 | 1 | 72 | 96 | 10,6 | 0 | 27 |
| `/divergencias` | 2.539 | 3.553 | 938 | 1 | 25 | 38 | 10,6 | 1 | 44 |
| `/carteira` | 3.747 | 7.646 | sem gráfico | 2 | 0 | 12 | 9,6 | 0 | 18 |
| `/lookthrough` | 9.727 | 16.612 | 1.034 | 7 | 48 | 64 | 15,5 | 5 | 47 |
| `/comparador` | 1.941 | 3.300 | 947 | 2 | 1 | 19 | 14,5 | 0 | 28 |
| `/companhias` (amostra) | 1.703 | 2.673 | sem gráfico | 2 | 0 | 15 | 17,3 | 2 | 39 |
| `/companhias/33000167000101` | 3.102 | 4.773 | sem gráfico | 3 | 2 | 30 | 14,1 | 2 | 31 |
| `/credito/CRA022007KK` | 2.453 | 4.801 | sem gráfico | 3 | 0 | 17 | 15,9 | 1 | 56 |
| `/risco` | 6.921 | 11.349 | 7.111 | 4 | 5 | 97 | 11,8 | 0 | 30 |
| `/sobre` | 3.568 | 6.944 | sem gráfico | 6 | 0 | 47 | 19,3 | 8 | 53 |

Altura em px CSS. A janela do celular tem 812 px; a do computador, 900 px.

Leitura dos números:

- **Home no celular.** O primeiro gráfico começa em 824 px, 12 px abaixo da primeira tela. Antes dele: faixa do topo
  em três linhas (135 px), barra de âncoras (44 px), tipo, título, botão da lista, linha de datas, o parágrafo de
  análise (180 px) e duas linhas de fonte completas (54 px cada, com margens ~125 px). A nota da auditoria, logo
  depois do gráfico, mede **2.437 px** no celular, 22% da página, e empurra as seis perguntas para baixo.
- **Home no computador.** O gráfico está na primeira tela (364 px), lado a lado com a análise; a nota da auditoria
  ocupa ~1.400 px depois dele.
- **`/risco`.** O primeiro gráfico está em 7.111 px no celular (8,8 telas) e em 4.137 px no computador: a página
  abre com os cartões dos casos, e o gráfico de exposição vem depois.
- **`/lookthrough`.** A maior página no celular (16.612 px, 20 telas), com 48 `<details>`.
- **`/companhias` no ar.** 25.823 px no computador: a lista inteira da CVM numa página, sem paginação.
- **Frases longas.** `/sobre` tem média de 19,3 palavras por frase e 8 acima de 30. A maior frase da home (52
  palavras) é a da ressalva do auditor; a de `/credito` (56) é a descrição do instrumento.

### 2.2 Siglas e jargão

Siglas presentes no texto principal e quantas trazem o nome por extenso, ou uma explicação entre parênteses, na
primeira ocorrência da página:

| Página | Siglas presentes | Explicadas na 1ª vez |
|---|---|---:|
| `/` | CDA, PL, look-through, CRA, Fiagro, FII, DF, CDI, CVM | 2 de 9 |
| `/devedores` | CDA, PL, CRA, CRI, Fiagro, FII, DF, CNPJ | 1 de 8 |
| `/divergencias` | CDA, PL, Fiagro, FII, CVM | 0 de 5 |
| `/carteira` | CDA, PL, CRA, CVM | 0 de 4 |
| `/lookthrough` | CDA, PL, look-through, CRA, Fiagro, DF, CDI, CNPJ | 0 de 8 |
| `/comparador` | CDA, PL, Fiagro, CNPJ | 0 de 4 |
| `/companhias` | CVM, CNPJ | 0 de 2 |
| `/companhias/{cnpj}` | CVM, CNPJ | 0 de 2 |
| `/credito/CRA022007KK` | CDA, CRA, DF, CDI, CNPJ | 0 de 5 |
| `/risco` | CDA, PL, CRA, CRI, Fiagro, FII, DF | 0 de 7 |
| `/sobre` | CDA, PL, look-through, Fiagro, FII, CVM, CNPJ | 1 de 7 |

Ocorrências na home (computador): CDA 30, PL 34, Fiagro 30, Relatório Gerencial 19, DF 14, CRA 6, FII 5 (todas em
nome de fundo, como "Fiagro FII Capsicum"), CVM 7. "PL" aparece 34 vezes e não é escrito por extenso antes da
primeira; a explicação de CDA ("Composição e Diversificação das Aplicações") só aparece na tabela de fontes, perto do
fim da página. O site não usa `<abbr>` em nenhuma rota, e não há glossário. Termos que não são sigla mas pedem
explicação para o leigo: competência, data-base, cota patrimonial, ressalva, provisão, exposição, emissor declarado.

### 2.3 Repetição entre páginas

18 frases idênticas (7 palavras ou mais) aparecem em mais de uma rota: home × `/devedores` 7, home × `/divergencias`
6, home × `/lookthrough` 4, `/companhias` × ficha de companhia 1. Quase todas são legendas de gráfico e linhas de
fonte dos blocos que a home reaproveita das páginas de detalhe. A repetição é deliberada (a home resume e a página
de detalhe aprofunda); o custo é que, na home, as 11 linhas de fonte completas somam 720 px no celular e 396 px no
computador.

### 2.4 Navegação

- **Faixa do topo no celular**: nove itens em três linhas, 135 px. Decisão anterior registrada em `moldura.jsx`:
  quebrar em linhas para nenhum item ser cortado.
- **Barra de âncoras no celular** (fixa no topo, 44 px): já rola na horizontal, mas sem sinal visual de que há mais
  itens. Na home, 9 links somam 703 px numa área de 343 px; 4 cabem inteiros e o quinto aparece cortado ("Mud").
  `/lookthrough`: 6 links, 722 px, 3 visíveis. `/risco`: 4 links, 549 px, 2 visíveis ("Casos em acompanhamento"
  ocupa quase metade da largura). As datas ("as of") da barra ficam escondidas no celular.

### 2.5 Tipografia e contraste

Corpo 16 px nas duas telas; frase-resposta 16 px no celular; `h1` 28 px (computador) e 24 px (celular); `h2` 21 px
(17 px na nota da auditoria); legendas 13 px; linhas de fonte 12 px. A hierarquia por tamanho e peso é consistente
entre rotas. O axe (WCAG 2.0–2.2 A/AA e boas práticas) não acusa violação de contraste em nenhuma rota, nas duas
telas (ver 6.3). O texto de 12 px das linhas de fonte é o menor do site e é o que mais se repete.

## 3. Princípios

1. **Resposta primeiro.** Cada bloco abre com a frase-resposta, em número, com a data; depois o gráfico; depois a
   tabela; por último a nota e a fonte detalhada.
2. **Uma ideia por bloco.** Um bloco responde a uma pergunta. Uma frase com mais de 30 palavras vira duas.
3. **Toda sigla explicada na primeira vez.** Por extenso ao lado ("patrimônio líquido (PL)") ou num quadro de
   siglas antes do trecho em que aparece. A regra vale nos dois estados da página: com os blocos recolhíveis
   fechados e abertos.
4. **Detalhe recolhível, resumo à vista.** Texto de apoio longo (ressalvas, método, listas inteiras) fica num
   `<details>` com um resumo de uma ou duas frases sempre visível; o resumo não pode mudar o sentido do texto
   completo.
5. **Datas sempre visíveis.** Todo número leva a competência ou a data-base, à vista, mesmo na versão compacta.
   Quando duas fontes têm datas diferentes, o texto diz isso.
6. **Ausente ≠ zero.** Dado que falta aparece como "não informado" ou com o aviso neutro, nunca como 0 ou vazio.
7. **A fonte continua a um toque.** Compactar a linha de fonte não pode tirar o link, nem o id do documento e a
   data-base do nome acessível.
8. **Medir antes e depois.** Toda etapa tem critério que um script confere (altura, posição, contagem), e o
   verificador entra no CI quando a regra precisa durar.

## 4. Glossário curto proposto

Texto para o leigo, uma linha cada. As siglas marcadas com * já estão em `frontend/app/glossario.mjs` e são
conferidas na home pelo teste e pelo script do CI.

| Termo | Explicação |
|---|---|
| Fiagro* | Fundo de investimento nas cadeias produtivas agroindustriais: aplica em ativos do agronegócio, como títulos de dívida (CRAs) e cotas de outros Fiagros; as cotas do RURA11 são negociadas em bolsa. |
| PL* | Patrimônio líquido: o valor total do fundo, o que ele tem menos o que deve. |
| CVM* | Comissão de Valores Mobiliários: o órgão que regula os fundos e recebe os documentos oficiais. |
| CDA* | Composição e Diversificação das Aplicações: a carteira que o fundo declara à CVM, a cada três meses. |
| DF* | Demonstrações financeiras: o balanço anual ou semestral do fundo, conferido por auditor independente. |
| CRA* | Certificado de recebíveis do agronegócio: título de dívida ligado a um devedor do agro. |
| CRI | Certificado de recebíveis imobiliários: o mesmo, ligado a um devedor do setor imobiliário. |
| CDI* | Taxa de juros de referência entre bancos; "CDI + 5%" quer dizer essa taxa mais 5 pontos ao ano. |
| FII | Fundo de investimento imobiliário; até 05/2025 o RURA11 entregava o informe nesse formato. |
| look-through* | Abrir a carteira de cada fundo investido para ver quem é o devedor no fim da cadeia. |
| Relatório Gerencial | Relatório mensal da gestora, o único documento que nomeia cada devedor. |
| Informe Mensal | Formulário mensal entregue à CVM, com patrimônio, cota e número de cotistas. |
| Competência / data-base | O mês (ou o dia) a que o número se refere; não é a data em que o documento saiu. |
| Cota patrimonial | PL dividido pelo número de cotas; não é o preço da cota na bolsa. |
| Exposição | Quanto o fundo tem aplicado num devedor, como a gestora informa; não é estimativa do que vai receber. |
| Ressalva | Parte da opinião do auditor em que ele diz o que não conseguiu conferir ou o que discorda. |
| Provisão | Valor que o fundo separa na contabilidade porque pode não receber tudo; é estimativa, não valor já perdido. |
| Emissor declarado | Quem a CDA aponta como emissor do título; pode ser a securitizadora, e não o devedor final. |
| Fundos.NET | Sistema da B3 em que os fundos publicam os documentos que o site lê. |

## 5. Roteiro em etapas

Ordem por impacto para o leitor e esforço de código. Impacto: alto (muda a primeira impressão ou a página mais
vista), médio, baixo. Esforço: baixo (CSS e texto), médio (componente novo ou mudança em várias rotas), alto
(mudança de estrutura de página ou de dados).

| Etapa | O quê | Impacto | Esforço |
|---|---|---|---|
| 1 | Home no celular: gráfico na primeira tela, nota da auditoria recolhível, barra de âncoras, siglas da home | alto | baixo |
| 2 | Siglas explicadas em todas as rotas e glossário em `/sobre#glossario` | alto | médio |
| 3 | Resposta primeiro em `/risco` e `/lookthrough` | alto | médio |
| 4 | Frases longas | médio | baixo |
| 5 | Faixa do topo no celular (implementada como cabeçalho único + índice, seção 7) | médio | médio |
| 6 | Linhas de fonte compactas em todos os blocos da home | médio | baixo |
| 7 | Lista de companhias com busca e paginação | médio | médio |
| 8 | Termos de leigo (competência, cota patrimonial, exposição) com dica | baixo | médio |

### Etapa 1: home no celular (implementada)

- Linhas de fonte do parágrafo de análise compactas no celular: uma linha com os dois documentos e a competência
  de cada um, links mantidos; o nome acessível de cada link continua com a origem, o id no Fundos.NET, a
  competência e a data de coleta. No computador, as linhas completas continuam.
- Nota da auditoria recolhível: título e resumo de duas frases sempre à vista (as datas diferentes; a ressalva é
  sobre o valor de cotas de fundos investidos; a nota 21 registra provisões; o site não presume que isso continuava
  valendo); o texto completo, com as duas fontes, dentro de um `<details>`. O texto completo não muda.
- Barra de âncoras do celular mais curta (fonte e espaço menores), com sinal de que rola e `scroll-padding` para o
  link em foco nunca ficar sob o sinal.
- Siglas da home (Fiagro, PL, CVM, CDA, DF, CRA, CDI, look-through) explicadas na primeira ocorrência, com o mesmo
  dado em `app/glossario.mjs`, conferido por teste e por script de navegador nos dois estados dos `<details>`.

Critérios de aceite:

| Critério | Antes | Meta |
|---|---:|---:|
| Topo do gráfico principal da home no celular (375 × 812) | 824 px | ≤ 700 px (gráfico começa na primeira tela, com ao menos as três primeiras barras à vista) |
| Altura da home no celular (375) | 10.851 px | ≤ 8.700 px (−20%) |
| Altura da nota da auditoria fechada no celular | 2.437 px | ≤ 400 px |
| Largura da barra de âncoras da home no celular | 703 px, 4 links inteiros | ≤ 620 px, ≥ 5 links inteiros, sinal de rolagem |
| Link de âncora em foco totalmente visível (Tab por todos) | não medido | 9 de 9 |
| Siglas da home sem explicação na 1ª ocorrência (fechado / aberto) | 7 de 9 | 0 / 0 |
| Resumo da nota sem termos de perda e com as duas datas | não havia | teste |
| axe, sérias e críticas, home nas duas telas | 0 | 0 |

### Etapa 2: siglas em todas as rotas (implementada, resultado na seção 8)

- O verificador da Etapa 1 (`siglasSemExplicacao`) roda em todas as rotas no script de leitura do CI.
- Glossário da seção 4 em `/sobre#glossario`, com âncora por termo; a primeira ocorrência de cada sigla nas
  outras rotas pode ligar para lá, além do extenso.
- Aceite: 0 siglas sem explicação na primeira ocorrência em todas as rotas, com `<details>` fechados e abertos.
  Antes: 4 explicadas em 61 pares sigla-página (tabela 2.2); a lista por rota depois da Etapa 1 está em 6.3.

### Etapa 3: resposta primeiro em `/risco` e `/lookthrough`

- `/risco`: uma frase-resposta com os números (exposição com provisão, data da carta) e o gráfico de exposição antes
  dos cartões dos casos; os cartões viram lista com o resumo à vista e o detalhe recolhível.
- `/lookthrough`: resposta e gráfico no topo (já estão), seções de apoio recolhíveis com resumo.
- Aceite: topo do primeiro gráfico de `/risco` no celular de 7.111 px para ≤ 1.200 px; altura de `/lookthrough` no
  celular de 16.612 px para ≤ 10.000 px; nenhum texto factual muda de sentido (testes dos textos existentes passam
  sem edição de expectativa).

### Etapa 4: frases longas (implementada, resultado na seção 8)

- Dividir as frases acima de 30 palavras (home 6, `/sobre` 8, `/lookthrough` 5, `/companhias` 2, ficha de
  companhia 2, `/divergencias` 1, `/credito` 1).
- Aceite: nenhuma frase acima de 35 palavras e média ≤ 16 palavras por frase em todas as rotas, medido pelo script
  de leitura. Listas de nomes (cotas da ressalva) contam como lista, não como frase, e passam a ser `<ul>`.

### Etapa 5: faixa do topo no celular (implementada, seção 7)

- Opção A: a faixa mostra marca, "Ficha", "Devedores" e um botão "Mais" que abre os outros itens (`<details>` ou
  botão com `aria-expanded`). Opção B: os nove itens numa linha rolável, com o mesmo sinal de rolagem da barra de
  âncoras. Opção C: manter as três linhas (decisão atual: nada cortado).
- Troca: A e B tiram ~65 px da primeira tela em todas as rotas; A esconde itens atrás de um toque, B esconde atrás
  de uma rolagem; C mantém tudo à vista ao custo de 135 px.
- Aceite (A ou B): faixa ≤ 70 px no celular; todos os itens alcançáveis por Tab, com foco visível e não coberto;
  alvos ≥ 24 px; o item da página atual sempre à vista.

### Etapa 6: linhas de fonte compactas na home

- O formato compacto da Etapa 1 nos outros blocos da home (concentração, PL, mudanças, divergências), no celular.
- Aceite: soma da altura das linhas de fonte da home no celular de 720 px para ≤ 300 px; cada link mantém id e
  competência no nome acessível (teste); computador sem mudança.

### Etapa 7: lista de companhias

- Busca por nome ou CNPJ e paginação por GET (funciona sem JavaScript, como `/carteira`).
- Aceite: `/companhias` no ar ≤ 4.000 px no computador e ≤ 6.000 px no celular (hoje 25.823 e 29.171 px); o total
  de companhias e a data-base continuam no topo.

### Etapa 8: termos de leigo com dica (implementada, resultado na seção 8)

- Competência, data-base, cota patrimonial e exposição com explicação curta na primeira ocorrência de cada página,
  pelo mesmo mecanismo das siglas.
- Aceite: os quatro termos entram no verificador; 0 sem explicação em todas as rotas.

## 6. Etapa 1: resultado (07/12/2026)

Medido como na seção 1, com o build do branch `feat/leitura` e a API de amostras. Capturas antes e depois:
`antes-home-celular-1tela.png`, `depois-home-celular-1tela.png` e a comparação lado a lado
`comparacao-home-celular-1tela.png`, na pasta de capturas da seção 1.

### 6.1 Critérios de aceite

| Critério | Antes | Depois | Meta | Situação |
|---|---:|---:|---:|---|
| Topo do gráfico principal da home no celular (375 × 812) | 824 px | 706 px | ≤ 700 px, ≥ 3 barras inteiras | 3 barras inteiras na primeira tela (antes, nenhuma); o topo ficou 6 px acima da meta numérica |
| Altura da home no celular (375) | 10.851 px | 8.748 px (−19,4%) | ≤ 8.700 px | 48 px acima da meta; os textos das siglas somaram ~80 px |
| Altura da home no celular (390) | 10.638 px | 8.625 px (−18,9%) | | |
| Altura da home no computador (1366) | 6.505 px | 5.693 px (−12,5%) | | |
| Nota da auditoria no celular (fechada) | 2.437 px | 388 px | ≤ 400 px | atingida |
| Barra de âncoras da home no celular | 703 px, 4 links inteiros | 602 px, 5 links inteiros, sombra de rolagem | ≤ 620 px, ≥ 5 | atingida |
| Links da barra inteiros ao receber foco (Tab) | home 7 de 9 (no ar); `/lookthrough` 4 de 6 | home 9 de 9; `/lookthrough` 6 de 6; `/risco` 4 de 4; `/sobre` 6 de 6 | todos | atingida |
| Siglas da home sem explicação na 1ª vez (fechado / aberto) | 7 de 9 | 0 / 0 (computador e celular; Chromium e Firefox) | 0 / 0 | atingida; no CI |
| Resumo da nota: até duas frases, as duas datas, sem termos de perda | não havia | teste em 10, 09 e 06/2026 | teste | atingida |
| axe, sérias e críticas, todas as rotas, duas telas | 0 | 0 | 0 | atingida |

Duas metas numéricas ficaram perto e não foram forçadas: tirar mais 48 px da home ou 6 px do topo exigiria apertar
margens só para bater o número, ou tirar da vista a linha de exposição da nota. A Etapa 6 (fontes compactas nos
outros blocos da home) tira ~300 px no celular.

### 6.2 O que mudou

| Commit | Mudança |
|---|---|
| fonte compacta | No celular, as duas linhas de fonte do parágrafo de análise viram uma, com um link por documento; origem, id no Fundos.NET e coleta continuam no nome acessível. Com a análise na tela, a linha de datas sai no celular (as três competências já estão no parágrafo e na fonte) |
| nota recolhível | Título, resumo de duas frases e a linha de exposição à vista; o texto completo, sem mudança, num `<details>` |
| barra de âncoras | Texto de 13 px e espaço menor; sombra só do lado que tem item escondido; respiro para o contorno do foco; no foco, a lista rola o mínimo para mostrar o link inteiro |
| siglas | `app/glossario.mjs` (dado e regra), textos da home com o extenso na primeira vez e `<abbr>` com o nome oficial, `glossario.test.mjs` e `scripts/leitura.mjs` no CI |

### 6.3 Testes e verificações

- `npm test`: 211 testes, 0 falhas (eram 203; 8 novos: fonte compacta, dois da nota recolhível, cinco do
  glossário). Três expectativas antigas mudaram só pelo extenso acrescentado ("do patrimônio líquido (PL)", "CRAs
  (certificados de recebíveis do agronegócio)").
- axe (WCAG 2.0–2.2 A/AA e boas práticas) nas 18 rotas do script, computador e celular, Chromium: 0 violações de
  qualquer nível, antes e depois. Firefox em `/`, `/lookthrough` e `/risco`: 0.
- `scripts/leitura.mjs`: home ok em Chromium e Firefox. Relatório das outras rotas (base da Etapa 2), siglas sem
  explicação na primeira vez: `/devedores` Fiagro, PL, CDA, DF, CRA; `/divergencias` Fiagro, PL, CVM, CDA, CDI;
  `/carteira` PL, CVM, CDA, CRA; `/lookthrough` Fiagro, PL, CDA, DF, CRA, CDI, look-through; `/comparador` Fiagro,
  PL, CDA; `/companhias` CVM; `/credito/CRA022007KK` CDA, DF, CRA, CDI; `/risco` Fiagro, PL, CDA, DF, CRA; `/sobre`
  Fiagro, PL, CVM, CDA, look-through.
- Teclado (Tab do início ao fim, Chromium): nenhum foco sem contorno e nenhum coberto pelo cabeçalho fixo em `/`
  (375 e 1366), `/lookthrough`, `/risco` e `/sobre` (375). A home tem 78 paradas de Tab (102 no site no ar): os
  links da nota ficam no `<details>` até ele ser aberto. A ordem segue a visual: pular para o conteúdo, marca,
  navegação, âncoras, conteúdo.

## 7. Cabeçalho único e índice "Nesta página": resultado (07/12/2026)

Pedido do dono: os dois cabeçalhos (faixa com nove páginas e, embaixo, a barra de âncoras em negrito com as datas à
direita) tinham o mesmo peso, repetiam itens com sentidos diferentes ("Devedores" e "Divergências" eram página e
seção) e somavam 176 px no celular antes do conteúdo. Direção escolhida: **um menu + índice lateral**, que cumpre a
Etapa 5 pela opção A (botão que abre os itens) e vai além dela, tirando também a barra de âncoras do topo. Padrão de
navegação em [sistema.md, seção 7](design/sistema.md#7-navegação-07122026); branch `feat/cabecalho-unico`.

- Uma faixa fixa, numa linha: no computador, marca, Ficha, Devedores, Carteira, Companhias, "Mais" (Divergências,
  Look-through, Comparador, Sobre) e "Minha lista" à direita; no celular, marca e "Menu".
- As seções da página num índice "Nesta página": coluna lateral fixa a partir de 1100 px, com a seção em leitura
  marcada; botão no início do conteúdo nas telas estreitas. A API `secoes` da `Moldura` não mudou: as 9 páginas que
  passavam `secoes` trocaram de componente sem edição.
- Datas das bases ("Dados: CDA 09/2026") no início do conteúdo, na linha do sobretítulo. `/devedores`,
  `/divergencias` e `/historico` passavam `asOf` sem ter seções, e as datas não apareciam: agora aparecem.
- Sem JavaScript, "Mais", "Menu" e "Nesta página" são `<details>`; com JavaScript, botões com `aria-expanded` e
  `aria-controls`, Escape fecha e devolve o foco ao botão.

### 7.1 Medidas

Mesmo método da seção 1 (build de produção, API de amostras, Chromium `zenika/alpine-chrome:with-puppeteer`,
movimento reduzido). "Antes" é o `main` local (`ee39eb9`).

| Medida | Antes | Depois | Meta |
|---|---:|---:|---:|
| Cabeçalho antes do conteúdo, celular (375), home | 176 px (faixa de 3 linhas 135 + âncoras 41) | 44 px (faixa); o conteúdo, com o botão "Nesta página", começa em 96 px | ≤ 64 px |
| Topo do gráfico principal da home, celular (375) | 706 px | 626 px (−80) | subir |
| Topo do `h1` da home, celular / computador | 213 / 137 px | 134 / 94 px | |
| O que fica fixo ao rolar, computador / celular | 92 / 41 px | 48 / 44 px | |
| Paradas de Tab antes do conteúdo, home, celular | 20 | 4 (pular, marca, Menu, Nesta página) | menos |
| Paradas de Tab antes do conteúdo, home, computador | 20 | 17 (8 do cabeçalho + 9 do índice; o "pular" salta as 16) | menos |
| Paradas de Tab antes do conteúdo, celular / computador: `/lookthrough`, `/risco`, `/sobre`, `/devedores` | 17, 16, 17, 11 | 4 / 14, 4 / 13, 4 / 14, 3 / 8 | |
| Paradas de Tab na home inteira, computador / celular | 78 | 74 / 61 | |
| Altura da home, computador / celular | 5.693 / 8.730 px | 5.670 / 8.651 px | |
| axe (WCAG 2.0–2.2 A/AA e boas práticas), 19 rotas do script, 1366 e 390 px | 0 violações | 0 violações | 0 |
| axe sem o JavaScript do site (`/`, `/lookthrough`, `/en/about`, `/devedores`; 1366 e 375), com os painéis abertos e fechados | não medido | 0 violações | 0 |

No celular, a faixa passou a ficar fixa em todas as páginas (antes, só a barra de âncoras ficava fixa, e só nas
páginas com seções; `/devedores` não tinha nada fixo). Troca: 44 px ocupados ao rolar, em troca do menu sempre a um
toque. Na faixa de 1100 a 1366 px, o conteúdo das páginas com índice fica até 54 px mais estreito que antes (1126 px em
1366, eram 1180); a tabela de devedores da home continua sem rolar na horizontal.

### 7.2 Verificações

- `npm test`: 233 testes, 0 falhas (5 novos em `navegacao.test.mjs`: o HTML sem JavaScript do cabeçalho e do índice,
  `aria-current` nas duas versões, a versão em inglês e a regra da seção em leitura).
- `scripts/leitura.mjs` mede o desenho novo no lugar da largura da barra de âncoras e falha se: o cabeçalho do celular
  passar de 64 px; o do computador não for uma linha (48 px); "Menu", "Mais" ou "Nesta página" não abrirem com
  `aria-expanded="true"` e a lista inteira à vista, ou o Escape não fechar e devolver o foco ao botão; o índice
  lateral não ficar à vista abaixo da faixa ao rolar ou não marcar `#divergencias` depois de rolar até ela; a página
  rolar na horizontal. Ok em Chromium e Firefox; imprime também as paradas de Tab antes do conteúdo.
- Teclado (Tab do início ao fim, Chromium, `/`, `/lookthrough`, `/risco`, `/sobre`, `/en/about`, 1366 e 375): nenhum
  foco sem contorno e nenhum coberto pela faixa. As únicas exceções detectadas são regiões de tabela roláveis mais
  altas que a tela, de que fica à vista a parte abaixo da faixa.
- Relatório de siglas das outras rotas (Etapa 2): igual ao da seção 6.3, com uma diferença: `/credito/CRA022007KK`
  deixou de listar DF. A linha "Dados: CDA …" no início do conteúdo traz a sigla em `<abbr>`, mas não o extenso; nas
  rotas que já listavam CDA, continua listada.
- Capturas antes e depois (1366 e 375, primeira tela de 7 rotas, home rolada, "Mais" aberto, menu do celular aberto,
  "Nesta página" aberto, índice lateral com a seção marcada, e o menu e o "Mais" abertos sem JavaScript) em
  `/tmp/claude-1000/s/366077685765/scratchpad/cabecalho/` (`antes-*`, `depois-*`), fora do repositório.

## 8. Etapas 2, 4 e 8: resultado (07/12/2026)

Medido como na seção 1: build do branch `leitura/texto`, API de amostras, Chromium, 1366 × 900 e 375 × 812.
"Antes" é o build de partida (`850386d`) lido pelo verificador novo, com o glossário inteiro; "depois" é o
`scripts/leitura.mjs` do CI, que falha em qualquer item abaixo.

### 8.1 Por rota

Frases: texto corrido (`p`, `li`, `dd`, `figcaption`, `summary`) com os `<details>` abertos. Siglas e termos: os 28
itens de `app/glossario.mjs`, sem explicação na primeira vez, somados fechado e aberto, computador e celular.

| Rota | Frases > 30 palavras | Maior frase | Siglas sem explicação | Termos sem explicação |
|---|---:|---:|---|---|
| `/` | 8 → 0 | 52 → 29 | 2 → 0 (FII, CNPJ) | 11 → 0 |
| `/devedores` | 2 → 0 | 39 → 27 | 7 → 0 (Fiagro, PL, CDA, CRA, CRI, CPR, CNPJ) | 6 → 0 |
| `/devedor/hohl` | 0 → 0 | 22 → 24 | 1 → 0 (PL) | 4 → 0 |
| `/divergencias` | 1 → 0 | 42 → 26 | 6 → 0 (Fiagro, PL, CVM, CDA, CDI, CNPJ) | 2 → 0 |
| `/carteira` | 0 → 0 | 17 → 21 | 6 → 0 (PL, CVM, CDA, CRA, CRI, CPR) | 3 → 0 |
| `/historico` | 0 → 0 | 23 → 23 | 4 → 0 (Fiagro, CVM, FII, CNPJ) | 3 → 0 |
| `/lookthrough` | 5 → 0 | 47 → 26 | 7 → 0 (Fiagro, PL, CDA, DF, CRA, CDI, CNPJ) | 9 → 0 |
| `/comparador` | 0 → 0 | 26 → 26 | 5 → 0 (Fiagro, PL, CDA, FIDC, CNPJ) | 3 → 0 |
| `/risco` | 0 → 0 | 27 → 27 | 7 → 0 (Fiagro, PL, CDA, CRA, CRI, CPR, CDCA) | 6 → 0 |
| `/credito` | 1 → 0 | 48 → 20 | 4 → 0 (CDA, CRA, CRI, CPR) | 5 → 0 |
| `/credito/CRA022007KK` | 2 → 0 | 56 → 27 | 4 → 0 (CDA, CRA, CDI, CNPJ) | 7 → 0 |
| `/minha-lista` | 0 → 0 | 25 → 26 | 1 → 0 (CNPJ) | 0 → 0 |
| `/sobre` | 8 → 0 | 53 → 25 | 6 → 0 (Fiagro, PL, CVM, CDA, FII, CNPJ) | 10 → 0 |
| `/en/about` | 9 → 0 | 62 → 25 | não conferido (inglês) | não conferido |
| `/companhias` | 2 → 0 | 39 → 26 | 3 → 0 (CVM, CNPJ, DFP) | 0 → 0 |
| `/companhias/33000167000101` | 2 → 0 | 31 → 23 | 3 → 0 (CVM, CNPJ, DFP) | 0 → 0 |
| `/companhias/60746948000112` | 1 → 0 | 31 → 23 | 3 → 0 (CVM, CNPJ, DFP) | 0 → 0 |

Total de falhas do verificador nas 17 rotas (cada sigla ou termo conta por tela e estado dos `<details>`): 605 → 0.
Frases entre 26 e 30 palavras que ficaram (meta de 25): 17, quase todas na home e em `/lookthrough`; nenhuma é
lista de nomes. A média por rota ficou entre 8,8 e 16,1 palavras (meta ≤ 16; `/minha-lista` e `/companhias` com 16,1).

### 8.2 Regras do verificador

- Explicação: o extenso, a definição curta ou uma das formas de `explica` do glossário, antes do termo ou até 80
  caracteres depois da primeira ocorrência; sem acento e sem caixa.
- Metadado fora da regra das siglas e termos: `.linha-fonte`, `.data-base` e `.gf-cab` (linhas de fonte, de data e
  cabeçalho dos gráficos). Repetem o mesmo formato em todo bloco ("Fonte: Relatório Gerencial 10/2026 (Fundos.NET,
  documento N) · Competência: 10/2026"); pôr a explicação nelas a repetiria em cada bloco. O termo é conferido no
  texto em volta, que vem antes ou logo depois. A linha "Dados: CDA 09/2026 · …" que o cabeçalho único (seção 7)
  pôs no início do conteúdo (`.datas-pagina`) entra pela mesma razão: é a data das bases, no mesmo formato em várias
  páginas, com a sigla em `<abbr>` que leva o nome oficial. Sem isso, CDA e DFP falhavam em `/devedores`,
  `/divergencias`, `/lookthrough` e nas fichas de companhia (20 falhas), com a explicação de leigo logo abaixo, na
  legenda do título.
- Texto pronto da API (`data-origem="api"`): fora da regra das frases. São avisos, lacunas, trechos de evidência e
  motivos gerados no backend; mudar a redação deles é mudança no backend (pendência abaixo).
- Usos que não são o termo (`ignorar`): DF em lista de UFs ("DF - GO - TO"), FII dentro de nome de fundo.
- `/en/about` entra só na regra das frases.

### 8.3 O que mudou no texto

- Cada rota ganhou, logo depois do título, uma legenda curta com as siglas e os termos que as tabelas usam, ou a
  explicação entrou na própria frase do termo.
- Glossário em `/sobre#glossario`, gerado de `app/glossario.mjs` (28 itens, âncora por termo:
  `/sobre#glossario-cota-patrimonial`). O mesmo dado alimenta o verificador; o teste confere que a definição de cada
  item satisfaz a regra.
- Resumo da nota da auditoria: de duas para três frases curtas. O sentido ficou: as datas são diferentes, a ressalva
  é sobre cotas de fundos investidos, o site não presume que ressalva e provisões continuavam valendo, e o valor não
  é estimativa de perda. O teste cobra até três frases de no máximo 30 palavras.
- Cotas da ressalva viraram `<ul>`.

Cinco reescritas, antes e depois:

1. Nota da auditoria (resumo, 32 palavras): "Nelas, o auditor ressalvou que faltou evidência para conferir o valor de
   cotas de fundos investidos e a nota 21 registra provisões; o site não presume que isso continuava valendo em
   10/2026." → "Nelas, o auditor ressalvou que faltou evidência para conferir o valor de cotas de fundos investidos." +
   "A nota 21 registra provisões para o que o fundo pode não receber; o site não presume que a ressalva e as
   provisões continuavam valendo em 10/2026." O "isso" virou o que ele designava; a provisão ganhou a explicação.
2. Ressalva do auditor (52 palavras, os dois grupos de fundos numa frase): cada grupo virou frase própria ("O
   primeiro grupo tem ...", "O segundo tem ...: motivo"), com os mesmos números e o mesmo motivo.
3. Livro de divergências (42 palavras): a contagem por tipo saiu da frase da definição ("... casos em que o
   relatório e a CDA não dizem a mesma coisa. Por tipo: ..."). Os números e a ausência de lado escolhido ficaram.
4. `/sobre`, o problema (53 palavras): "três documentos que não conversam: o Informe Mensal (...), a CDA (...) e o
   Relatório Gerencial (...)" virou uma frase por documento, com o que cada um traz e não traz e a explicação de
   leigo de cada sigla. Nenhum documento ganhou ou perdeu atributo.
5. `/companhias`, dívida líquida (39 palavras): "A dívida líquida é um cálculo (empréstimos e financiamentos
   circulante e não circulante, menos caixa e equivalentes), não uma linha da DFP; empréstimos e financiamentos
   incluem a subconta de arrendamento, ..." → "A dívida líquida é um cálculo, não uma linha da DFP: empréstimos e
   financiamentos circulante e não circulante, menos caixa e equivalentes." + "Empréstimos e financiamentos incluem a
   subconta de arrendamento, ...". A fórmula e a ressalva sobre a subconta ficaram iguais.

### 8.4 Medidas da home e trocas

| Medida | Depois da Etapa 1 | Etapas 2, 4 e 8, antes do cabeçalho único | Com o cabeçalho único (seção 7) | Meta da Etapa 1 |
|---|---:|---:|---:|---:|
| Altura no computador | 5.693 px | 5.818 px | 5.795 px | |
| Altura no celular (375) | 8.730 px | 9.057 px | 8.977 px | ≤ 8.700 px |
| Topo do gráfico no celular | 706 px | 726 px | 646 px | ≤ 812 px no CI (3 barras inteiras) |
| Nota da auditoria fechada, celular | 388 px | 433 px | 433 px | ≤ 400 px |

A explicação das siglas e termos custa altura: o resumo da nota tem uma frase a mais (provisão explicada) e o bloco
de método ganhou a explicação de conciliação e Informe Mensal. As opções são aceitar os 33 px a mais na nota,
recolher a terceira frase do resumo no `<details>`, ou levar a explicação da provisão só para o glossário com link.
A Etapa 6 (fontes compactas) tira ~300 px da home no celular.

### 8.5 Testes e verificações

- `npm test`: 243 testes, 0 falhas, já com os testes da navegação (seção 7). Novos: `frases.test.mjs` (divisão de frases, abreviações) e casos do glossário
  (plural, caixa, `ignorar`, render do glossário em ordem, âncoras únicas).
- `scripts/leitura.mjs`, 17 rotas, Chromium: "Regras de leitura: ok", com as regras de navegação da seção 7 na home
  (cabeçalho ≤ 64 px, "Menu", "Mais" e "Nesta página", índice lateral, paradas de Tab).
- axe nas 19 rotas do script, computador e celular: 38 de 38 sem violações.
- `npm run build`: ok.

### 8.6 Pendências

- Frases longas geradas no backend (aviso de `Sucessoes.java`, motivos de `HistoricoDePares`, lacunas e evidências
  do look-through, aviso da lista de `/credito` sobre o vínculo provável, de 26 a 48 palavras). Estão marcadas com `data-origem="api"`.
- Jargão fora do glossário: "extraconcursalidade" (fato relevante da Opea), "fundo veículo", "etapa"/"confiança"
  da conciliação.
- Link "Glossário": feito no índice "Nesta página" de `/sobre` (pela `secoes` da `Moldura`) e na linha de tipo. Fora
  de `/sobre`, a navegação do site não liga para o glossário.
- `/en/about` não tem regra de siglas (o glossário é em português).
- Firefox não foi rodado nesta etapa.
