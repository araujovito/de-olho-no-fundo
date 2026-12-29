# Direções visuais (dezembro de 2026)

Pedido do dono (07/12/2026): "o site tá muito feio". Este documento tem o diagnóstico medido do visual atual e três
direções visuais aplicadas de verdade na home e na ficha de crédito (`/credito/CRA022007KK`), atrás de um seletor.
Nada aqui muda o site sem a escolha do dono: sem o seletor, a página é a de `main`.

Base: `main` em `850386d`. A navegação (faixa única marinho, índice "Nesta página" na lateral e menu ☰ no celular) está
sendo refeita em `feat/cabecalho-unico`; as direções mudam o cabeçalho só por token (cor da faixa e da marca) e dizem,
uma a uma, como se encaixam nele.

## Como ver

```sh
cd frontend && npm ci && npm run build
node scripts/api-amostras.mjs 8901 &
FUNDO_API_URL=http://127.0.0.1:8901 npx next start --hostname 127.0.0.1 --port 3301
```

- `http://127.0.0.1:3301/?direcao=a` (ou `b`, `c`); `http://127.0.0.1:3301/credito/CRA022007KK?direcao=b`.
- A direção escolhida pela URL fica na sessão da aba: os links do site continuam nela. `?direcao=atual` volta ao site
  de `main`.
- Sem JavaScript, ou para fixar no servidor: `FUNDO_DIRECAO=a npx next start ...`.
- Código: `frontend/app/direcoes.css` (tokens e regras por direção, sob `:root[data-direcao="a|b|c"]`) e o script de
  escolha no `<head>` de `frontend/app/layout.jsx`. Fontes novas em `frontend/public/fonts/` (origem e hash em
  `FONTES.txt`): só baixam quando a direção que as usa está ativa.

## Como foi medido

Build de produção com a API de amostras, Firefox (puppeteer-core, WebDriver BiDi), 1366 × 900 e 375 × 812, densidade 1.
Por página: tamanhos e pesos de fonte calculados nos elementos com texto (ponderados por caracteres), cores de texto,
fundo e borda, "assinaturas" de caixa (bordas por lado, fundo, sombra, raio) em blocos com mais de 30 px de altura,
margens e recuos, caracteres por linha em `p`/`li`/`dd`/`figcaption` com mais de 80 caracteres (comprimento ÷ linhas
desenhadas), larguras de bloco, tamanho efetivo do texto dos gráficos (tamanho CSS × escala do SVG na tela),
contraste WCAG de cada texto contra o fundo efetivo, e densidade da primeira tela. Capturas e o JSON das medidas ficam
fora do repositório, em `/tmp/claude-1000/s/366077685765/scratchpad/design/` (`capturas/antes-*`, `capturas/dir-*`,
`medidas-*.json`, `quadro-comparativo*.png`).

## 1. Diagnóstico (antes)

| Medida | `/` 1366 | `/` 375 | `/devedores` 1366 | `/credito/…` 1366 | `/credito/…` 375 | `/risco` 1366 | `/lookthrough` 1366 |
|---|---:|---:|---:|---:|---:|---:|---:|
| Tamanhos de fonte distintos | 8 | 8 | 8 | 7 | 7 | 7 | 8 |
| Combinações tamanho/peso | 15 | 16 | 14 | 11 | 12 | 12 | 14 |
| Caracteres em peso 700 | 412 | 412 | 99 | 149 | 149 | 489 | 393 |
| Fundos distintos | 5 | 5 | 5 | 5 | 5 | 5 | 5 |
| Padrões de borda | 7 | 7 | 7 | 7 | 7 | 3 | 7 |
| Padrões de caixa | 10 | 11 | 7 | 6 | 6 | 5 | 8 |
| Valores de espaço | 12 | 13 | 10 | 11 | 12 | 10 | 12 |
| Caracteres por linha: máximo / mediana | 186 / 81 | 51 / 40 | 160 / 121 | 189 / 126 | 47 / 42 | 181 / 96 | 180 / 107 |
| Parágrafos acima de 80 caracteres por linha | 19 de 37 | 0 | 6 de 8 | 9 de 9 | 0 | 25 de 41 | 15 de 21 |
| Larguras de bloco distintas | 11 | 4 | 5 | 2 | 2 | 5 | 4 |
| Texto dos gráficos (px efetivos) | 10,4–13,7 (4) | 10,5–11,7 (4) | 12,7–13,7 | sem gráfico | sem gráfico | 12,7–13,7 | 12,7–13,7 |
| Menor contraste de texto | 6,38:1 | 6,38:1 | 6,38:1 | 6,38:1 | 6,38:1 | 6,38:1 | 6,38:1 |
| 1ª tela: caracteres / elementos / em negrito / links | 2.138 / 80 / 46 / 28 | 1.020 / 43 / 29 / 27 | 806 / 30 / 20 / 14 | 1.659 / 57 / 27 / 26 | 707 / 35 / 19 / 21 | 2.537 / 58 / 27 / 27 | 1.050 / 44 / 28 / 18 |

O que os números dizem, do maior efeito para o menor:

1. **Negrito demais.** Na primeira tela da home (1366), 46 dos 80 elementos com texto estão em 600 ou 700 (58%). Os
   títulos saem no negrito padrão do navegador (700): `h1` e `h2` não declaram peso, e o `sistema.md` diz "700 só na
   marca" (412 caracteres em 700 na home, 489 em `/risco`). Cada linha de fonte põe 3 ou 4 valores em 600
   ("Competência: **10/2026** · Coletado em: **05/12/2026** · Licença: **documento…**"); a home tem 11 linhas de fonte.
2. **Linhas longas demais.** No computador, metade dos parágrafos da home passa de 80 caracteres por linha (19 de 37;
   máximo 186); na ficha de crédito, todos (9 de 9; mediana 126). Legendas de 13 px correm 1.130 px de largura. A
   faixa de leitura confortável costuma ficar entre 45 e 75.
3. **Caixas que competem.** Dez padrões de caixa na home: painel branco com borda (raio 0 e raio 2), painel com
   barra marinho de 3 px em cima (gráfico de abertura), painel com barra de 3 px à esquerda (nota da auditoria),
   aviso cinza com barra à esquerda, botão. A barra de destaque aparece em duas orientações. Tabela dentro de painel
   desenha moldura dupla: na ficha de crédito, quatro painéis com borda, cada um com uma tabela com borda a 24 px da
   primeira (captura `antes-credito_CRA022007KK-1366-1tela.png`). Em `/risco`, cartões com borda dentro de painel com
   borda, de alturas diferentes, com sobra em branco embaixo (`antes-risco-1366-1tela.png`).
4. **Dois tamanhos pequenos quase iguais.** 12 e 13 px dividem o texto miúdo da home (2.393 e 3.063 caracteres): a
   diferença de 1 px não se lê como hierarquia, só como inconsistência. O `h2` tem dois tamanhos na mesma página (17
   na nota da auditoria, 21 nas seções). Os degraus de corpo → `h3` → `h2` são 15 → 17 → 21 (razões 1,13 e 1,24): o
   título de seção mal se separa do texto.
5. **Gráficos fora do passo do texto.** A figura estica até 760 px sobre um viewBox de 720 (escala 1,06) e o mesmo
   rótulo sai em quatro tamanhos na home (10,4 a 13,7 px). No celular, todo texto de gráfico fica entre 10,5 e 11,7 px,
   abaixo do menor texto HTML do site (12 px). Rótulos de valor encostam na grade ("3,9%" sobre a linha de 4%; "R$ 888,00
   mi" sobre a linha de 600 no look-through) e, em `/devedores`, a coluna de R$ flutua ~140 px à direita das barras.
6. **Onze larguras de bloco na home do computador** (760, 1.180, 1.130, 624, 816, 482, 900, 645, 930, 806, 461 px):
   o olho não acha uma margem esquerda e direita comum além da da página.
7. **Espaços fora da grade de 4 px.** 6 px aparece 18 vezes na home do computador e 36 no celular; 10, 2, 13, 7, 5 e
   3 px também; em `/risco`, 15 px 45 vezes e 21,6 px 5 vezes (vindos do CSS do módulo e de `rem` soltos).
8. **Fundos e cinzas.** Cinco fundos: branco, `#f8f9fa`, `#eef0f3`, `#e9ecf0` e o marinho. Os três cinzas ficam entre
   1,03:1 e 1,2:1 contra o branco: o leitor não distingue o que cada um quer dizer (zebra, cabeçalho de tabela,
   rodapé). Dois filetes cinza (`#d5d9df` e `#e7eaee`) e a borda de controle (`#767f8c`).
9. **Links sublinhados na cor cheia em todo lugar.** 28 links na primeira tela da home, 26 na da ficha de crédito,
   todos com sublinhado de 1 px na cor do texto do link; no parágrafo de análise da home, cinco números sublinhados e
   três siglas com sublinhado pontilhado na mesma frase.
10. **No celular:** o cabeçalho ocupa três linhas (135 px, em refação em `feat/cabecalho-unico`); a tabela
    "Instrumento" da ficha de crédito tem três colunas em 305 px, a coluna de documento é cortada e rola dentro do
    painel (`antes-credito_CRA022007KK-375-1tela.png`).
11. **Contraste não é o problema.** O menor contraste de texto medido em todas as rotas é 6,38:1 (texto secundário no
    rodapé); o axe não acusa violação. O "feio" vem de peso, medida de linha, caixas e escala, não de cor ilegível.

Fora do escopo visual, registrado para o redator: o subtítulo da ficha de crédito termina em "S.A.." (ponto duplo).

## 2. As três direções

As três corrigem os itens 1, 2, 4 e 5 do diagnóstico da mesma forma (regras comuns no topo de `direcoes.css`): títulos
em 600; valores da linha de fonte em 400; sublinhado de link em 1 px a 45% da cor, cheio no hover; medida de leitura
máxima em parágrafos, legendas, avisos e linhas de fonte; figura com no máximo 720 px e versão compacta com no máximo
340 px (texto do gráfico na escala 1:1 da página); sem moldura lateral em tabela dentro de seção; `h2` com 12 px até o
conteúdo; espaços de 6, 10 e 2 px mais repetidos levados a 8 e 12. O que muda entre elas é tipografia, cor e grade.

### A. Caderno de economia

*A página como caderno de economia de jornal: título e resposta em serifa, filetes pretos no lugar de caixas, uma
coluna de leitura.*

- **Tipografia.** Source Serif 4 (OFL, 50,9 KB, eixo de peso) em `h1`, `h2`, frase-resposta, número-resposta,
  valores da faixa de indicadores e marca; IBM Plex Sans no resto (texto de apoio, tabelas, rótulos, gráficos). Escala
  13 · 16 · 20 · 26 · 40 · 48 px (razão ~1,25); no celular 13 · 17 · 18 · 22 · 32 · 40. Um só tamanho pequeno (13).
  Pesos 400 e 600.
- **Cor.** Papel branco, tinta `#121212` (18,73:1), texto secundário `#545454` (7,57:1 no branco; 6,35:1 no cabeçalho
  de tabela), link e botão `#1f4e79` (8,66:1), filete de régua `#121212`, divisória `#d0d0d0`, borda de controle
  `#707070` (4,95:1; 4,50:1 na zebra). Dados: azul-tinta `#24689f` e ocre `#c27a12`, aprovados no validador da skill
  de visualização (ΔE 28,3 em visão normal, 22,6 em protanopia, 26,1 em tritanopia; contraste ≥ 3:1); texto dentro
  do segmento: branco no azul (5,91:1), tinta no ocre (5,43:1) e no neutro `#878787` (5,21:1).
- **Espaço e grade.** Seções sem caixa: filete preto de 1 px em cima, 16 px até o título, 48 px entre seções (32 no
  celular). Coluna de leitura de 40rem (640 px) para texto; tabela e figura na largura da página. Grade de 12 colunas
  mantida.
- **Navegação.** Variação da faixa única: faixa branca com régua preta de 4 px em cima e 1 px embaixo, marca em
  serifa, itens em tinta. Em `feat/cabecalho-unico` muda só o token da faixa (`--cor-faixa`, `--cor-faixa-texto`); o
  índice "Nesta página" e o menu ☰ ficam como estão.
- **Medido (home 1366).** Caracteres em 700: 412 → 83; elementos em negrito na 1ª tela: 46 → 30; padrões de caixa:
  10 → 6; fundos: 5 → 3; larguras de bloco: 11 → 5; caracteres por linha máx./mediana: 186/81 → 116/72 (acima de 80:
  19 → 10); texto dos gráficos: 12,2–13 px (2 tamanhos; no celular 12,7, um só). Altura: 5.691 → 6.199 px (+9%); no
  celular 8.890 → 9.257 (+4%). Ficha de crédito 1366: 3.035 → 3.373 px; caixas 6 → 3.
- **Trocas.**
  - Ganha: a maior separação de hierarquia (título 40 contra corpo 16, 2,5×), o menor número de caixas e de fundos,
    um só tamanho de texto nos gráficos do celular.
  - Custa: +50,9 KB de fonte em toda página; páginas mais altas (+4 a +11%); no celular o topo do primeiro gráfico da
    home vai de 712 para 862 px, abaixo da primeira tela (812), contra a meta da Etapa 1 do
    [roteiro de leitura](../ROTEIRO-leitura.md) (≤ 700 px): voltar a ela pede frase-resposta de 17 px no celular.
  - Contraria o briefing: a seção (d) diz "sem serifada de título". A direção evita o par "creme + serifa +
    terracota" que o briefing lista em (e), mas a serifa em si é a regra que ela quebra.
  - Acessibilidade: o filete preto sozinho separa as seções (sem fundo); quem usa zoom de 200% perde a moldura que hoje
    agrupa a seção. axe sem violações nas duas páginas, nas duas telas.
  - Esforço no site inteiro: médio. Tokens resolvem cor e escala; seções, painel do gráfico de abertura, nota da
    auditoria, indicadores e tabelas precisam das regras de componente (~28 regras para A neste arquivo); `/risco`
    (CSS de módulo) e os cartões de casos precisam ser refeitos sem caixa.

### B. Relatório de research

*A página como relatório de análise de banco: uma família, marinho da marca, título de seção numa margem lateral e o
conteúdo ao lado.*

- **Tipografia.** Só IBM Plex Sans (já no projeto, nenhum byte a mais). Escala 12 · 14 · 16 · 18 · 22 · 32 · 40 px
  (razão ~1,2); no celular `h1` 26, `h2` 20, número-resposta 36. Corpo passa de 15 para 16 px no computador. Pesos 400
  e 600.
- **Cor.** Papel branco, texto `#1b2129` (16,20:1), secundário `#4a5462` (7,68:1; 6,53:1 no cabeçalho de tabela),
  marca `#0a2d5c` (a atual, 13,61:1), filetes `#c5ceda` e `#e3e8ef`, borda de controle `#6f7a89` (4,36:1; 4,06:1 na
  zebra). Dados: os atuais (`#3d6ea8` e `#e76624`, validados em 06/12/2026).
- **Espaço e grade.** A partir de 1.100 px, cada seção é uma grade de duas colunas: trilho de 13rem com o título e a
  data-base (fixo ao rolar), conteúdo ao lado. Filete marinho de 2 px abre seção, tabela e faixa de indicadores; 48 px
  entre seções. Abaixo de 1.100 px, uma coluna, como hoje. Medida de 42rem.
- **Navegação.** É a do `feat/cabecalho-unico` sem mudança (faixa marinho). Conflito a resolver: o índice "Nesta
  página" usa uma coluna lateral de 11rem a partir de 1.100 px; com o trilho de 13rem, o conteúdo fica com ~740 px
  (as figuras têm 720). Duas saídas: o índice vira o próprio trilho (o título de cada seção já está nele) ou o trilho
  só entra a partir de 1.280 px.
- **Medido (home 1366).** Caracteres em 700: 412 → 98; negrito na 1ª tela: 46 → 31; caixas: 10 → 7; fundos: 5 → 4;
  larguras: 11 → 9; caracteres por linha: 186/81 → 131/77 (acima de 80: 19 → 10); texto dos gráficos: 11,2–14 px (4
  tamanhos, ainda presos ao `--tam-*` que os gráficos usam). Altura: 5.691 → 5.767 (+1%); celular 8.890 → 8.929.
  Topo do primeiro gráfico no celular: 712 → 734 px. Menor contraste medido: 7,15:1 (o maior das três).
- **Trocas.**
  - Ganha: a hierarquia sai da grade (título fora da coluna de texto), não de caixa nem de cor; mantém marca, paleta de
    dados validada e fonte; muda pouco a altura das páginas.
  - Custa: a primeira tela da home muda menos que nas outras duas (o trilho aparece da segunda seção em diante);
    o conflito de largura com o índice lateral; o `h2` fixo no trilho depende de `position: sticky` dentro de grade.
  - Acessibilidade: a ordem do código continua a de leitura (título antes do conteúdo); nada muda para leitor de tela.
    axe sem violações.
  - Esforço no site inteiro: o menor. Tokens + ~25 regras; a grade de trilho vale para toda `.secao` sem mexer em JSX;
    `/risco` precisa só tirar a moldura dos cartões.

### C. Painel de dados

*A página como painel de dados limpo: blocos brancos planos sobre fundo cinza-azulado, números grandes, perguntas em
pares.*

- **Tipografia.** Public Sans (OFL, 26,8 KB, eixo de peso; algarismos tabulares por `font-feature-settings: "tnum"`
  em números, tabelas e indicadores). Escala 12 · 14 · 15 · 18 · 20 · 28 · 40 px; no celular `h1` 24, número 36. Pesos
  400 e 600.
- **Cor.** Fundo `#eef1f5`, blocos `#ffffff`, texto `#18212b` (16,26:1 no bloco; 14,35:1 no fundo), secundário `#4d5966`
  (7,15:1; 6,31:1), faixa grafite `#1f2933` (texto branco 14,76:1), link e botão verde-petróleo `#006a7e` (6,24:1 no
  bloco; 5,51:1 no fundo; 5,11:1 no rodapé, o menor medido), borda de controle `#6b7785` (4,56:1; 4,03:1). Dados:
  petróleo `#00789c` e laranja `#e07033`, aprovados no validador (ΔE 29,3 normal, 17,2 protanopia, 31,1 tritanopia);
  texto dentro: branco no petróleo (5,04:1), tinta no laranja (5,06:1) e no neutro `#838e9b` (4,88:1).
- **Espaço e grade.** Blocos com raio de 6 px, borda de 1 px, sem sombra, 16 px entre eles. Na home a partir de
  1.100 px, as perguntas do meio vão em pares (concentração + divisão do PL; o que mudou + divergências); a análise e o
  gráfico de abertura viram dois blocos lado a lado. Indicadores em blocos separados, número de 28 px.
- **Navegação.** Variação da faixa única: grafite em vez de marinho (token `--cor-faixa`). Índice e menu ☰ sem
  mudança.
- **Medido (home 1366).** Caracteres em 700: 412 → 98; negrito na 1ª tela: 46 → 31; caixas: 10 → 6 (mas 18 blocos com
  a mesma assinatura); fundos: 5 → 7; larguras: 11 → 7; caracteres por linha: 186/81 → 116/55 (acima de 80: 19 → 8);
  texto dos gráficos: 10,4–14 px. Altura: 5.691 → 5.062 px (−11%, a única que encurta no computador); celular 8.890 →
  9.350 (+5%). Topo do primeiro gráfico no celular: 712 → 785 px.
- **Trocas.**
  - Ganha: a home mais curta no computador; quatro perguntas visíveis em duas alturas de tela em vez de quatro; o
    formato de painel que o público de finanças reconhece.
  - Custa: mais fundos (7) e muitos blocos iguais, o padrão de "cartões idênticos" que o briefing (e) lista como sinal
    de template (aqui sem sombra e com raio pequeno); nos pares, os gráficos usam a versão compacta (340 px) e sobra
    espaço no bloco; +26,8 KB de fonte, e a Plex Sans continua pré-carregada (42,9 KB sem uso) até o `preload` mudar;
    o subset latin da Public Sans não tem `→ ≈ ≤ ≥` (caem na fonte de reserva).
  - Acessibilidade: o texto dos gráficos no celular fica em 10,5–12,2 px, o menor das três; contraste do link no
    rodapé 5,11:1 (passa, com a menor folga). axe sem violações.
  - Esforço no site inteiro: médio. Tokens + ~30 regras; a grade de pares é por página (cada rota precisa decidir quais
    blocos andam juntos) e os gráficos pedem uma versão média para blocos de ~530 px.

## 3. Quadro de comparação

| | Atual | A. Caderno | B. Research | C. Painel |
|---|---|---|---|---|
| Famílias | Plex Sans (+ Mono) | Source Serif 4 + Plex Sans | Plex Sans | Public Sans |
| Fonte a mais | — | +50,9 KB | 0 | +26,8 KB (Plex ainda pré-carregada) |
| Faixa do topo | marinho | branca com régua preta | marinho | grafite |
| Seções | painel com borda | filete preto, sem caixa | filete marinho + trilho lateral | bloco branco, raio 6 |
| Grade | 12 col., uma coluna de seções | coluna de leitura 40rem | trilho 13rem + conteúdo (≥ 1.100 px) | pares na home (≥ 1.100 px) |
| Caracteres em 700 (home 1366) | 412 | 83 | 98 | 98 |
| Negrito na 1ª tela (home 1366) | 46 | 30 | 31 | 31 |
| Padrões de caixa (home 1366) | 10 | 6 | 7 | 6 |
| Fundos (home 1366) | 5 | 3 | 4 | 7 |
| Caract./linha máx. / mediana (home 1366) | 186 / 81 | 116 / 72 | 131 / 77 | 116 / 55 |
| Altura da home 1366 / 375 | 5.691 / 8.890 | 6.199 / 9.257 | 5.767 / 8.929 | 5.062 / 9.350 |
| Topo do 1º gráfico, home 375 | 712 | 862 | 734 | 785 |
| Altura da ficha de crédito 1366 / 375 | 3.035 / 6.124 | 3.373 / 6.446 | 3.884 / 6.394 | 3.319 / 6.425 |
| Menor contraste de texto | 6,38:1 | 6,89:1 | 7,15:1 | 5,11:1 |
| axe (home e crédito, 1366 e 375) | 0 | 0 | 0 | 0 |
| Linhas de regra próprias em `direcoes.css` (aprox.) | — | 28 | 25 | 30 |

axe-core 4.14 (WCAG 2.0, 2.1 e 2.2 A/AA e boas práticas), Firefox, `?direcao=atual|a|b|c`, 16 combinações: 0 violações.

## 4. Recomendação

B, pelos fatos medidos: é a única que não acrescenta fonte (0 KB), mantém a cor da faixa que o `feat/cabecalho-unico`
já usa e a paleta de dados validada em 06/12/2026, tem o maior contraste mínimo (7,15:1), muda menos a altura das
páginas e o topo do primeiro gráfico no celular (+22 px, contra +150 em A e +73 em C), e é a de menor esforço para o
site inteiro (a grade de trilho vale para toda `.secao` sem mudar JSX). O que ela não resolve tão bem quanto A: o
número de caixas e de fundos (7 e 4, contra 6 e 3), e a primeira tela da home muda menos. O conflito de largura com o
índice lateral precisa de decisão antes da implementação (seção 2.B, "Navegação").

Se o critério do dono for a maior mudança percebida na primeira tela, A é a que mais muda (serifa, faixa branca,
nenhuma caixa), ao custo de fonte, altura e da regra do briefing sobre serifa.

## 5. Ainda não feito

- Nenhuma direção mexe em JSX: a tabela de três colunas da ficha de crédito no celular continua rolando na
  horizontal nas três (precisa virar lista de pares rótulo/valor com a fonte embaixo, no componente).
- Os gráficos ainda usam `--tam-12/13/15` também para o texto do SVG; numa implementação, o gráfico ganha tokens
  próprios para não crescer junto com o texto da página.
- `/risco`, `/devedores` e `/lookthrough` não foram ajustadas além do que os tokens mudam; os cartões de `/risco` vêm de
  `risco/painel.module.css`.
- Teste de teclado e leitor de tela só depois da escolha, na direção escolhida.

---

# Rodada 2 (07/12/2026): duas direções que mudam estrutura

O dono viu A, B e C e escolheu "nenhuma: mais ousado". As três mudavam fonte, peso e moldura; a estrutura das páginas
era a mesma. A rodada 2 tem duas direções, X e Y, que mudam ordem, hierarquia e componentes, aplicadas de verdade à
home, a `/devedores` e a `/credito/CRA022007KK`. Base: `main` local em 4c37d8c (cabeçalho único e índice "Nesta
página"), com as fontes da rodada 1.

## 1. Como ver

- `?direcao=x` ou `?direcao=y` em qualquer página; o script do `<head>` grava o cookie `direcao` e os links internos
  seguem na mesma direção. `?direcao=atual` volta ao site de sempre e apaga o cookie.
- `FUNDO_DIRECAO=x|y` no servidor fixa a direção para todos, também sem JavaScript.
- Sem JavaScript, `?direcao=` na URL também funciona nas três páginas: o servidor escolhe a estrutura e a Moldura marca
  um `<div data-direcao>` para o CSS.
- Código: `frontend/app/ousado/` (direção, selos, peças, as três páginas e `ousado.css`). Fora das direções, nada muda na
  tela: a `LinhaDeFonte` emite também a forma recolhida, escondida por padrão.

## 2. O que as duas têm em comum

| Ideia do briefing | Como ficou |
|---|---|
| Primeira tela responde a uma pergunta | "Quem deve ao fundo?": 57 devedores, 10 maiores = 33,8% do PL, o maior (Fiagro Quatro Gerações, 5,1%) e a lista dos 10 maiores em largura total |
| Rótulo do gráfico do tamanho do texto | A lista dos maiores é HTML, não SVG: nome a 17/18 px, % do PL a 17/20 px, barra de 12–16 px na mesma escala, a partir do zero |
| Fonte como nota | Marcador [n] depois do número ou da frase, com o documento e a data-base no nome acessível, levando à lista "Fontes desta página" no fim. O número continua sendo link para a página do documento. As linhas de fonte das seções de baixo viram "ⓘ Fonte · documento", que abre a linha completa (`<details>`) |
| Sem caixa em tudo | `.secao` perde fundo e borda; 64 px de espaço, filete fino e título de 28/32 px separam as seções |
| Cartão só com significado | Cartões só para situação de crédito: os quatro registros da ficha (inadimplência, vencimento, liquidação, provisão) e, em Y, os devedores com situação informada nas cartas |
| Tipografia | Número-chave 44 px no celular / 64 px no computador; títulos de seção 28/32; corpo 17/18; parágrafos limitados a 70 caracteres |
| Cor com função | Marinho = estrutura (faixa, links, barras). Uma cor de destaque, `#9a4a00`, só para "olhe isto" (selos de situação, posição do devedor com caso). O resto neutro |
| `/devedores` como lista visual | Cada devedor: posição, nome, barra de % do PL, valor em R$, chips de setor, UF e instrumento, selos. A tabela completa (origem de cada linha, ativos na CDA, garantia, trimestres) fica em "Ver como tabela" |
| Celular primeiro | Na home a 375 px, a primeira tela tem o número-chave e o começo da lista (X: 1º devedor com barra; Y: os três números e o 1º devedor) |

### Linguagem de selos de situação

Para o dossiê por devedor que vem aí. Sempre palavra + forma; a cor é reforço.

| Nível | Quando | Forma | Exemplos |
|---|---|---|---|
| Alerta | Um documento afirma um fato de crédito | Fundo de destaque `#fff1e0`, texto `#6b3300` (9,01:1), borda `#9a4a00`, quadrado cheio | Inadimplência documentada, Execução informada; depois: Em atraso, Vencimento antecipado |
| Acompanhar | O documento descreve um processo em curso | Fundo branco, borda de destaque, quadrado vazado | Recuperação pela garantia, Pagamentos retomados, Reestruturação, Liquidação não confirmada; depois: Renegociação |
| Registro | Registro contábil ou de calendário | Borda neutra `#767f8c` (4,05:1), círculo vazado | Provisão na DF, Vencimento informado |
| Modificador | A ligação ao devedor não é confirmada | Borda tracejada + "· vínculo provável" no texto | Provisão na DF · vínculo provável 06/2026 |

Cada selo traz a data (mês da carta ou data-base da DF) e é link para a página do documento; o nome acessível começa
pelo texto visível e termina com o documento. A tabela caso → devedor é explícita em `ousado/situacao.mjs`
(`CHAVE_DO_CASO`), e o teste confere que toda chave existe no relatório de 10/2026. O selo diz o que o documento
informa; não é nota de risco, e exposição não vira perda.

### Cores, conferidas

| Par | Contraste |
|---|---|
| Destaque `#9a4a00` em branco / em `#fff1e0` | 6,26:1 / 5,64:1 |
| Barra `#2f5f98` em branco | 6,54:1 |
| Série 2 `#2a9d8f` em branco; texto dentro em `#16191d` | 3,32:1; 5,31:1 |
| Texto 2 da faixa `#c9d6e8` em marinho `#0a2d5c` | 9,25:1 |

O laranja `#e76624` deixou de ser a série 2 dos gráficos sob as direções: laranja passa a querer dizer "atenção".
Par de séries `#2f5f98` + `#2a9d8f` no `validate_palette.js`: faixa de luminosidade, croma, separação para
daltonismo (ΔE 18,5) e visão normal (ΔE 19,3) e contraste ≥ 3:1, todos aprovados.

## 3. X, Manchete

Página de jornal de dados: uma coluna, título e número em Source Serif 4, corpo em IBM Plex Sans.

- **Home:** "57 devedores" em 64 px como título; frase de abertura em serifa de 26 px com os 10 maiores e o maior;
  "Os 10 maiores devedores, por % do PL" e a lista larga (barra de 16 px sob cada nome). Depois, o PL do Informe, a
  frase da CDA, a nota da auditoria e as seções de sempre sem caixa.
- **/devedores:** "57 devedores" em 64 px, "7 têm situação informada pela gestora ou provisão na DF", e a lista dos
  57 de cima a baixo; tabela em "Ver como tabela".
- **Ficha de crédito:** o código em mono de 64 px; frase com devedora e emissora; os quatro cartões de situação
  lado a lado (empilhados no celular); instrumento como pares rótulo/valor com nota [n] em cada campo; fatos,
  documentos novos, histórico e fontes.

## 4. Y, Dossiê

Painel de análise: só IBM Plex Sans, faixa marinho com três números no topo.

- **Home:** faixa com "RURA11: quem deve ao fundo" e 57 · 33,8% · R$ 1.637,5 mi (cada número com link e nota);
  abaixo, a lista dos 10 maiores em linhas de razão (posição | nome, selos e chips | % e R$ | barra).
- **/devedores:** faixa com 57 devedores · 5 com situação nas cartas · 33,8% com os 10 maiores; os cinco casos em
  cartões (nome, % do PL, selos, a frase da carta); depois os 57 em linhas de razão com cabeçalho de colunas.
- **Ficha de crédito:** faixa com o código, chips (tipo, emissora, devedora) e três números (valor na DF,
  vencimento informado, taxa); no computador, situação e instrumento em duas colunas.

## 5. Medidas (Firefox, primeira tela e página inteira)

| | Atual | X | Y |
|---|---|---|---|
| Altura da home 1366 / 375 (px) | 5.687 / 8.805 | 7.490 / 10.219 | 7.038 / 10.248 |
| Altura de /devedores 1366 / 375 | 7.394 / 8.603 | 9.101 / 10.321 | 6.517 / 11.337 |
| Altura da ficha de crédito 1366 / 375 | 3.230 / 6.039 | 4.385 / 6.936 | 4.244 / 7.072 |
| Tamanhos de fonte distintos, home 1366 | 8 | 14 | 13 |
| Tamanhos de fonte distintos, ficha 1366 | 7 | 11 | 10 |
| Rolagem lateral, todas as páginas | 0 | 0 | 0 |
| axe, 3 páginas × 1366 e 375 | 0 | 0 | 0 |
| axe com todos os `<details>` abertos | — | 0 | 0 |

axe-core (WCAG 2.0–2.2 A/AA e boas práticas), Firefox. Uma violação apareceu na primeira medição
(`label-content-name-mismatch`, o nome do selo provável não começava pelo texto visível) e foi corrigida.
`npm test` (238 testes) e `npm run build` passam.

Os números de tamanhos de fonte sobem porque as seções de baixo da home continuam com a escala antiga (13/15 px) ao
lado da nova (17/18, 28/32, 44/64). Na implementação, a escala nova substitui a antiga nos componentes.

## 6. Trocas

| | X, Manchete | Y, Dossiê |
|---|---|---|
| Primeira tela | Um número e uma frase; a lista começa no fim da tela | Três números de uma vez; a lista começa mais cedo no computador |
| Densidade | Baixa: cada devedor ocupa ~140 px a 1366; /devedores fica 23% mais longa | Alta: ~75 px por devedor a 1366; /devedores fica 12% mais curta. No celular, vira a mesma pilha de X e fica a mais longa |
| Fonte | +51 KB (Source Serif 4); o briefing reservava serifa para a marca | Nenhuma fonte nova |
| Cor | Marinho quase só em links e barras; o destaque aparece mais | Faixa marinho grande no topo de cada página; o destaque compete menos com ela |
| Celular | Número-chave de 44 px e o 1º devedor na primeira tela | A faixa ocupa ~410 px; os três números cabem, a lista começa logo abaixo |
| Casos de crédito | Selo na linha do devedor | Selo na linha e cartões com a frase da carta em /devedores |

## 7. Recomendação (fatos)

Y, se o critério for chegar ao dossiê por devedor: já separa casos em cartões, mostra três números sem rolar, não
acrescenta fonte e deixa /devedores mais curta no computador. X, se o critério for a maior mudança de leitura: é a
mais diferente do site atual, com a pergunta e a resposta na primeira tela em tipografia de manchete, ao custo de
páginas mais longas e de uma fonte a mais. As duas peças comuns (lista visual com selos, notas de fonte, ficha com
cartões de situação e pares rótulo/valor) valem para qualquer uma.

## 8. Rodada 4 (09 e 10/12/2026): feito

- **Home, seções 4 a 10:** títulos nominais (Concentração, Composição do PL, Mudanças no trimestre, Divergências entre
  relatório e CDA, Fontes dos números, Evolução do patrimônio), número de abertura no corpo do texto, sem a faixa de
  PL, cota e cotistas da seção 9 (repetia a ficha técnica). Títulos são parâmetro dos componentes, com o texto de
  antes como padrão. O link "Painel de crédito: o que acompanhar" entrou na seção Devedores da home Z.
- **Fontes:** blocos com dois documentos viram uma linha (`FontesDoBloco`), sem a parte "Competência:".
- **Gráficos:** token próprio `--gf-tam-N`, um degrau acima no Z, texto do SVG em IBM Plex Sans porque `larguraTexto`
  mede com ela (a Public Sans cortava o eixo do histórico e sobrepunha nomes no comparador); rótulos em espaço
  apertado com `Texto fixo`; o comparador fica no tamanho da página. Eixo do comparador de 30 para 40 px, nos dois
  modos (o "100%" passava da borda).
- **Páginas com estrutura Z:** `/risco` (`ousado/relatorio-risco.jsx`, piloto em blocos, casos em tabela, agenda em
  tabela, aviso sem "cartões"), `/lookthrough` (`ousado/relatorio-lookthrough.jsx`, `lookthrough/tabelas.jsx`) e
  `/devedor/[chave]` (`ousado/relatorio-devedor.jsx`, eventos como citação, matriz de fatores com classe própria).
- **Tabelas no celular:** nenhuma das 14 rotas medidas rola de lado a 375 px sob Z, com os `<details>` abertos. Linha
  vira bloco abaixo de 560 px e continua `<table>` com role explícito (o Safari tira o papel de tabela de quem perde
  `display:table`); rótulos por `content: "x" / ""`.
- **Teclado e leitor de tela:** `scripts/teclado.mjs` (no CI) confere "pular para o conteúdo", foco visível e na
  ordem da tela, `<details>` por Enter e Espaço, títulos e tabelas em blocos na árvore de acessibilidade. O número
  da seção e o "Nota" do CSS saíram da leitura (`/ ""`). Conferido pela árvore de acessibilidade do Chromium, não
  com leitor de tela real.
- **Revisão independente:** HTML do padrão idêntico em 20 rotas, fora o eixo do comparador e dois avisos do
  `/lookthrough` de mês sem dados (agora explicam "look-through" e "CRA"). Corrigidos: índice do `/lookthrough`
  desalinhado sem resumo, ficha do devedor que afirmava "não informado" com a API fora, regras de bloco em disputa
  na tabela do PL, unidades em volta de "–", e `.z-matriz`/`.z-blocos` usados por dois arquivos (as de `/risco`
  viraram `z-risco-*`).

## 9. Ainda não feito

- **Cinco implementações de "tabela em blocos"** (`relatorio-tabela-celular.css`, `relatorio-tabelas-restantes.css`
  com `z-blocos` e `data-rotulo`, `relatorio-risco-celular.css`, `relatorio-lookthrough.css`,
  `relatorio-devedor.css`) com a mesma base de ~8 regras, e cinco jeitos de pôr `role` (`atributosDeBloco`, `p()` em
  `figura.mjs`, `papel`/`Blocos` em `risco/blocos.jsx`, outro `papel` em `devedor/[chave]/page.jsx`, `PAPEIS` em
  `lookthrough/tabelas.jsx`). Barato: uma regra-base comum e só `atributosDeBloco`. Caro: trocar os rótulos por
  `nth-child` por `data-rotulo`, que pede reconferir cada tabela a 375 px.
- **Corte do celular:** a matriz do devedor vira bloco abaixo de 760 px, as outras abaixo de 560; entre 560 e 759 px
  as tabelas de nome e securitizadora do devedor ainda rolam.
- **Parada de Tab vazia:** `TabelaDados` mantém `tabIndex=0 role="region"` mesmo quando o bloco tira a rolagem.
- **`FontesDoBloco`:** com coletas diferentes, a data só aparece dentro do detalhe do documento; licenças
  deduplicadas não dizem de qual documento são. Não acontece nos usos atuais (tudo do Fundos.NET).
- **Altura no celular:** `/risco` ~18.800 px (57 devedores sem coluna cortada), `/lookthrough` ~16.500 px. Encurtar
  ("primeiros N" e "ver todos") muda conteúdo: decisão do dono.
- **Folga da primeira tela:** na home a 375×812 a primeira barra da tabela de devedores fica a 1 px do limite do
  `leitura.mjs`; qualquer linha acima da seção Devedores derruba a regra.
- **Mapa por UF** em grade de quadrados, aproximada. Desde a correção de 24/12, mapa e tabela usam
  a mesma agregação: soma só quando todos os percentuais do grupo existem. N/D e contagem de
  percentuais ausentes distinguem soma incompleta de zero informado. Regiões múltiplas e desconhecidas
  seguem separadas, sem rateio. `mapa-uf.test.mjs` e `scripts/mapa-uf-navegador.mjs` verificam a
  regra e as telas Z da home e de Devedores a 375 e 1366 px com API de amostras modificada em memória.
- **Direções X e Y** não ganharam a estrutura das páginas novas (só Z).
- **Site padrão, fora do Z:** tabelas que rolam de lado no celular; foco que fica escondido sob a coluna fixa
  (`th.fixa`) nessas tabelas (exceção 1 do `teclado.mjs`; uma saída é `scroll-padding-left` no `.table-wrap`);
  tabelas de gráfico que rolam a 1366 px.
