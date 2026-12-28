# Auditoria de design: telas de FIIs de papel (linha de base)

Data: 28/12/2026. Base medida: commit `8237b1e` (`feat/catalogo-fiis-papel`), build de produção do Next 16.5.0,
`scripts/api-amostras.mjs` na porta 8897 e `next start` na porta 3100, numa cópia separada do repositório. Navegador:
Firefox em modo headless, por `puppeteer-core` 23.11.1 (WebDriver BiDi). Nesta máquina não há Chromium.

Capturas: [`capturas/experiencia-fiis-papel/antes/`](capturas/experiencia-fiis-papel/antes/), 32 arquivos PNG,
`<rota>-<atual|z>-<1366|390>.png`.

O que este documento é: fatos medidos, riscos e opções. O que não é: decisão. As escolhas ficam com o dono.

## 0. Limites desta medição

- **Os dados das telas de FIIs de papel são fictícios.** A API de amostras (`scripts/amostras-fiis-papel.mjs`) serve
  três fundos com o mesmo patrimônio (R$ 1.230,00 mi), 2.000 cotistas e **uma** posição de R$ 10.000 cada
  (KNSC11 sem informe trimestral, MXRF11 com código ausente). Com dados reais, as carteiras têm 159, 150 e 135
  posições (`docs/fundos-papel-interface.md`). As capturas mostram a estrutura da página; não mostram o peso real
  da tabela de posições. Alturas de página e "o que cabe na primeira tela" abaixo valem para a amostra.
- **Capturas reduzidas.** As 32 capturas originais somavam 32 MB. Foram convertidas para PNG com paleta de 64 cores
  (sem pontilhado) e as páginas de referência com mais de 6.000 px de altura foram cortadas em 6.000 px. As telas
  de FIIs de papel estão inteiras. Total final: 4,6 MB. Cortadas: `home-atual-390` (8.950 px), `home-z-1366`
  (7.288), `home-z-390` (10.107), `devedores-atual-1366` (7.491), `devedores-atual-390` (8.933), `devedores-z-390`
  (9.702), `risco-*` (13.393 a 25.243), `lookthrough-atual-*` (10.329 e 17.341), `carteira-atual-390` (7.840).
- **Capturas a mais.** Além das rotas pedidas, há `fundos-papel-KNCR11-z-{1366,390}.png`, para a seção 3.
- **Escala 1.** As capturas de 390 px têm 390 px de largura (escala 1, não 2). O texto pequeno fica menos nítido do
  que num celular real.
- **Não medido:** leitor de tela real, Safari, Chromium, zoom de 200%, cores forçadas, impressão, tempo de carga.

## 1. Identidade visual atual

Fontes: `docs/design/sistema.md`, `frontend/app/site.css`, capturas `home-atual-*`, `devedores-atual-*`,
`comparador-atual-*`.

| Elemento | Como é hoje (layout atual) |
|---|---|
| Cor | Uma cor institucional, `--cor-marca` `#0a2d5c` (faixa do topo, links, botão, borda do aviso, foco). Fundo `--cor-fundo` `#f4f5f7`, painéis brancos `--cor-superficie`. Texto `--cor-texto` `#16191d` e `--cor-texto-2` `#4b5563`. Dados: `--cor-dado-1` `#3d6ea8`, `--cor-dado-2` `#e76624` (identidade de série, não alerta) e `--cor-neutro` `#7a8594`. Nenhuma cor diz "bom" ou "ruim". |
| Textura | `--hachura` (listras a 135°) marca divergência, "não detalhado" e ligação de confiança média. A palavra acompanha. |
| Tipografia | IBM Plex Sans em tudo; IBM Plex Mono só em identificadores (CNPJ, id de documento, hash). Escala fechada: 12, 13, 15, 16, 17, 21, 24, 28 e 36 px. Pesos 400 e 600; 700 só na marca. Algarismos tabulares. |
| Densidade | Linha de tabela de 36 px (44 no celular). Largura máxima 1.180 px. Raio 2 px. Espaços em múltiplos de 4 px. |
| Seção | `.secao`: painel branco com borda `--cor-filete` de 1 px, sem sombra. `.secao-cab`: título h2 de 21 px à esquerda e a data-base (`.data-base`, 13 px) à direita, com filete embaixo. |
| Abertura | `.produto`: sobretítulo `.tipo` (13 px), h1 (28 px) com `<small>` de 17 px, e a linha "Dados: …" (`.datas-pagina`) quando a página passa `asOf` à `Moldura`. |
| Número em destaque | `.indicadores`: faixa de quatro valores de 21 px/600, com filete de 3 px na cor da marca no topo. Na home, `.num-resposta` de 36 px abre cada pergunta. |
| Selo | `Selo`: uma palavra, borda de 1 px, 12 px/600. Variantes por moldura: `neutro`, `marca`, `ausente` (tracejado), `divergencia` (hachura). |
| Aviso | `Aviso`: fundo `--cor-superficie-2`, borda esquerda de 3 px na marca. Sem amarelo, vermelho ou ícone. |
| Linha de fonte | `LinhaDeFonte`: "Fonte: documento (origem) · Competência · Coletado em · Licença", 12 px, no pé de cada bloco. `PainelOrigem` ("ver origem") abre arquivo, versão, coleta e SHA-256 num `<details>`. |
| Figura | SVG do servidor (`app/graficos/figura.mjs`): título de 15 px/600, subtítulo com competência, legenda, rótulo direto na barra, "Ver os números em tabela" num `<details>` e a linha de fonte. Máximo de 760 px dentro da seção. Versão larga e compacta trocadas por container query. |
| Navegação | Faixa fixa de 48 px (44 no celular); índice "Nesta página" à esquerda a partir de 1.100 px, botão no celular. |

### O que o layout Z ("Relatório") muda

Fontes: `frontend/app/ousado/relatorio.css`, `docs/design/direcoes-2026-12.md`, capturas `home-z-*`, `devedores-z-*`,
`risco-z-*`.

| Elemento | Atual | Z |
|---|---|---|
| Fonte do texto | IBM Plex Sans | Public Sans (IBM Plex fica nos gráficos e no código) |
| Cor de estrutura | marinho `#0a2d5c` | petróleo `#0d3b44`; número de seção e série 1 `#00788e`; série 2 `#a19326` |
| Fundo | cinza `#f4f5f7`, seções em painel branco com borda | branco; seção sem fundo nem borda, 64 px de espaço e filete fino |
| Título | h1 28 px/700; h2 21 px/600 | h1 44 px/300 (32 no celular); h2 28 px/300 (22 no celular), numerado pelo CSS ("1 Informações gerais") |
| Pesos | 400 e 600 | 300, 400 e 500; nada em 600 ou 700 |
| Corpo | 15 px (16 no celular) | 17 px (16 no celular); parágrafo limitado a 72 caracteres |
| Números | `.indicadores` em caixa, 21 px/600 | `Numeros` (`.z-numeros`): 36 px/300, sem caixa, filete vertical entre eles |
| Ficha técnica | `FichaChaveValor` | `.z-pares`: linhas rótulo e valor separadas por filete |
| Tabela | zebra, cabeçalho `--cor-superficie-3`, rola de lado no celular | sem zebra, cabeçalho em faixa `#e6eef0`; abaixo de 560 px cada linha vira um bloco (`.z-blocos` e variantes) |
| Barra | SVG à parte | barra de % do PL dentro da célula da tabela (`TabelaZ`), na mesma escala |
| Situação | `Selo` | `SeloZ`: forma (quadrado cheio, vazado, tracejado) + palavra + data; ocre `#8a4b0c` só para situação de crédito |
| Fonte | linha com rótulos em negrito | linha cinza `#5f6d70`, sem negrito, no pé do bloco |
| Rodapé | "Tipografia IBM Plex" | "Tipografia Public Sans e IBM Plex", quando a página passa `direcao` à `Moldura` |

## 2. Estado medido das três telas de FIIs de papel

Medidas do Firefox. "Topo" é a distância em px do início da página.

### 2.1 `/fundos-papel` (catálogo)

Capturas: `fundos-papel-atual-1366.png`, `fundos-papel-atual-390.png`.

| Medida | 1366 × 900 | 390 × 844 |
|---|---|---|
| Altura da página | 900 px (cabe numa tela, com rodapé) | 1.521 px |
| Topo do h1 | 94 | 90 |
| Topo da seção "Fundos acompanhados" | 263 | 389 |
| Topo do campo de busca | 344 | 462 |
| Topo da tabela | 417 | 574 |
| Largura visível × largura da tabela | 1.128 × 1.128 (não rola) | 330 × 480 (rola 150 px de lado) |
| Figuras (`svg[role=img]`) | 0 | 0 |
| Tamanhos de fonte distintos | 12, 13, 13,33, 15, 17, 21, 28 | 12, 13, 13,33, 15, 16, 17, 21, 24 |

- **Hierarquia.** Sobretítulo, h1, subtítulo, um parágrafo de três frases a 15 px, o aviso legal a 13 px, e uma
  seção com busca e uma tabela de cinco colunas. Não há número em destaque nem figura.
- **Primeira tela no celular.** Os primeiros 389 px são texto de apresentação. A tabela começa em 574 px. Cabem
  duas linhas e meia, com as colunas Fundo, Informe mensal e Patrimônio líquido. "Cotistas" aparece cortada ("2.0")
  e "Carteira trimestral" fica fora da tela.
- **Coluna fixa.** No celular, a coluna "Fundo" ocupa 75 dos 330 px e o nome quebra em três linhas.
- **Unidade repetida.** "R$ … mi" vem em toda célula; o padrão do sistema é a unidade uma vez no cabeçalho
  (`ColunaNumero`).
- **Botão sem estilo do sistema.** "Buscar" é um `<button>` sem classe: aparece com o estilo padrão do navegador
  (cinza, 13,33 px), o único tamanho fora da escala. A classe `.botao` existe e é usada em "Consultar", na home.
- **Estado vazio.** KNSC11 mostra "Sem informe trimestral importado" em texto cinza (`.muted`) na célula. Busca sem
  resultado mostra um `Aviso` com "Limpar filtro" (não capturado; coberto por `fiis-papel-navegador.mjs` só na
  ficha).
- **Contador.** "3 de 3 pilotos" no canto da seção.

### 2.2 `/fundos-papel/KNCR11` e `/fundos-papel/MXRF11` (ficha com carteira)

Capturas: `fundos-papel-KNCR11-atual-*.png`, `fundos-papel-MXRF11-atual-*.png`.

| Medida | 1366 × 900 | 390 × 844 |
|---|---|---|
| Altura da página (amostra de 1 posição) | 1.352 px | 2.513 px (MXRF11: 2.534) |
| Topo do h1 | 94 | 161 (o botão "Nesta página" vem antes) |
| Topo da seção "Patrimônio e cotistas" | 273 | 421 |
| Topo da primeira faixa de indicadores | 391 | 607 |
| Topo do formulário de filtro | 846 | 1.524 |
| Topo da tabela de posições | 939 | 1.723 |
| Largura visível × largura da tabela | 1.074 × 1.074 (não rola) | 330 × 834 (2,5 vezes a largura visível) |
| Figuras | 0 | 0 |

- **Hierarquia.** Sobretítulo, ticker em h1, nome, CNPJ em mono, um parágrafo de glossário ("O CNPJ é o número de
  registro na Receita Federal. A fonte é a Comissão de Valores Mobiliários (CVM).") e o aviso legal. Depois duas
  seções: quatro indicadores do informe mensal; quatro indicadores do informe trimestral, filtro e tabela.
- **Primeira tela a 1366.** Cabem o cabeçalho, os quatro indicadores de patrimônio com a linha de fonte e os quatro
  indicadores da carteira. O filtro começa em 846 px; a tabela fica abaixo da dobra.
- **Primeira tela a 390.** Cabem o cabeçalho e os quatro indicadores de patrimônio (o último, "Cotistas", termina
  perto de 800 px). A carteira começa na segunda tela; a tabela, na terceira.
- **Tabela no celular.** Das sete colunas, ficam à vista "Título / tipo" e "Emissor informado". "Valor (R$)", o
  número principal da linha, fica fora da tela, com emissão/série, vencimento, quantidade e registro CSV.
- **Parágrafo de abertura é glossário.** A frase mais visível depois do título explica siglas. Ela existe para
  cumprir a regra de siglas do `leitura.mjs`. O mesmo vale para a primeira frase de cada seção ("O Informe Mensal é
  o formulário entregue todo mês…", "Certificados de recebíveis imobiliários (CRI)… são títulos de dívida.").
- **Textos longos.** A legenda sob os indicadores da carteira tem três frases e cerca de 50 palavras a 13 px, com
  quatro negações ("Não é o patrimônio líquido… nem prova de ausência de risco…"). A nota "Registro CSV" tem três
  frases de método. No celular, as duas somam cerca de 150 px de texto cinza entre os números e a tabela.
- **Datas diferentes.** Mensal 11/2026 e trimestral 30/09/2026 aparecem cada um no canto da sua seção, em 13 px
  cinza, com "v1". Nada na página diz, em uma frase, que as duas seções são de datas diferentes. A página não passa
  `asOf` à `Moldura`: a linha "Dados: …" das outras páginas não aparece.
- **Valores pequenos.** R$ 10.000 aparece como "R$ 0,01 mi" e "CRI/CRA sem código reconhecido" como "R$ 0,00 mi".
  É efeito da amostra, mas mostra que `reaisEmMilhoes` não troca de unidade. "1 de 1 posições" não flexiona.
- **Coluna "Registro CSV".** Metadado de origem ocupando coluna de dado. Nas outras páginas, origem de linha vai no
  `PainelOrigem` ("ver origem").
- **Botão.** "Filtrar posições" também é `<button>` sem classe.

### 2.3 `/fundos-papel/KNSC11` (ficha sem carteira)

Capturas: `fundos-papel-KNSC11-atual-*.png`. Altura: 995 px (1366) e 1.741 px (390).

- A seção "Carteira declarada" mostra a frase de glossário e um `Aviso`: "Sem informe trimestral importado. Não é
  possível afirmar que a carteira esteja vazia." Sem indicadores, sem filtro, sem tabela. O canto da seção fica
  vazio (sem data).
- O índice "Nesta página" continua listando "Carteira declarada".
- O estado é honesto no texto. Visualmente, a seção vazia tem o mesmo peso da seção com dados.

### 2.4 Onde as telas parecem "tabela crua"

1. Nenhuma figura nas três telas (`figuras: 0`). Na mesma medição, a home tem 8, `/devedores` 59 (contando as
   sparklines) e `/comparador` 2.
2. Nenhuma frase com número na abertura. A home abre com "lista 57 nomes… Os 10 maiores somam 33,8%".
3. O catálogo é uma tabela de cinco colunas dentro de um painel; a única ação visual é o link do ticker.
4. Na ficha, a tabela de posições é a única leitura da carteira: não há composição por tipo, maiores posições nem
   concentração.
5. Indicadores sem data nem nota embaixo (o componente `Indicador` tem `asOf` e `nota`; a ficha usa um `<dl>`
   próprio, `Campo`, sem esses campos).
6. Botões com aparência do navegador.

## 3. As rotas `/fundos-papel*` reagem a `?direcao=z`?

**Reagem em parte: só pelo CSS, só com JavaScript, sem a estrutura Z.**

Evidência:

| Verificação | `/devedores?direcao=z` | `/fundos-papel?direcao=z` e `/fundos-papel/KNCR11?direcao=z` |
|---|---|---|
| HTML do servidor (`curl`), `data-direcao="z"` | 1 ocorrência (`<div class="direcao">` da `Moldura`) | nenhuma |
| Rodapé no HTML do servidor | "Tipografia Public Sans e IBM Plex" | "Tipografia IBM Plex" |
| No navegador, `<html data-direcao>` (script do `<head>`) | `z` | `z` |
| No navegador, `div.direcao` | `z` | ausente |
| Fonte computada do `body` | Public Sans | Public Sans |
| h1 computado | 44 px/300 | 44 px/300 |
| Fundo | branco | branco |

- Causa: `fundos-papel/page.jsx` e `fundos-papel/[ticker]/page.jsx` não chamam `direcaoDaPagina` nem passam `direcao`
  à `Moldura`. O script do `<head>` (`layout.jsx`) marca o `<html>`, e as regras `[data-direcao="z"]` de
  `relatorio.css` passam a valer: cores, Public Sans, títulos leves, seções numeradas e sem caixa.
- Sem JavaScript, `?direcao=z` não muda nada nessas rotas (o HTML do servidor não leva o atributo). Só
  `FUNDO_DIRECAO=z` no servidor mudaria.
- O que não acompanha (capturas `fundos-papel-z-*.png`, `fundos-papel-KNCR11-z-*.png`):
  - `.indicadores` continua em caixa com filete de 3 px; o Z usa `.z-numeros`, sem caixa.
  - As tabelas continuam rolando de lado a 390 px: catálogo 358 × 466, posições 358 × 794. Nas rotas com estrutura
    Z, nenhuma tabela rola de lado no celular (`direcoes-2026-12.md`, seção 8).
  - O rodapé diz "Tipografia IBM Plex" com o texto em Public Sans.
  - Os botões continuam com o estilo do navegador.
- `/comparador` está num meio-termo: lê a direção (tabela em blocos, `papeis` no gráfico), mas também não passa
  `direcao` à `Moldura` (rodapé "IBM Plex", sem `div.direcao`).

## 4. Recomendações

Regras mantidas em todas: nenhum token de cor novo; nada de verde ou vermelho para bom ou ruim; nada de sombra,
gradiente, emoji ou ícone decorativo; nenhum número inventado. Onde há mais de um caminho, as opções estão listadas.

### R1. Ligar as rotas à direção no servidor

- **Problema.** Z entra só por CSS e só com JavaScript; rodapé e estrutura não acompanham (seção 3;
  `fundos-papel-KNCR11-z-1366.png`).
- **Mudança.** Chamar `direcaoDaPagina(await searchParams)` nas duas páginas e passar `direcao` à `Moldura`. Com
  `z` em mãos, escolher os componentes Z das recomendações abaixo.
- **Reaproveitar.** `ousado/direcao.mjs` (`direcaoDaPagina`), `Moldura` (`direcao`), como em `devedores/page.jsx`.
- **Risco.** Sem isso, qualquer componente Z novo nessas rotas não aparece sem JavaScript.

### R2. Datas das bases no topo e diferença de datas dita em uma frase

- **Problema.** Mensal 11/2026 e trimestral 30/09/2026 só aparecem no canto de cada seção
  (`fundos-papel-KNCR11-atual-1366.png`).
- **Mudança.** Passar `asOf` à `Moldura` ("Dados: Informe mensal 11/2026 · Informe trimestral 30/09/2026"). Quando
  as datas diferem, um `Aviso` com título, como a home faz em "Posições de 10/2026 e auditoria de 30/06/2026: datas
  diferentes".
- **Reaproveitar.** `Moldura` (`asOf`, `.datas-pagina`), `Aviso` (`titulo`), `.data-base` no canto da seção.
- **Cuidado.** `.datas-pagina` e `.data-base` ficam fora da regra de siglas do `leitura.mjs`; o texto do `Aviso`
  não fica.

### R3. Abertura com dado, glossário em segundo plano

- **Problema.** A primeira frase depois do título é definição de sigla (`fundos-papel-KNCR11-atual-390.png`,
  primeiros 420 px).
- **Mudança.** Abrir com uma frase montada só com campos da API: patrimônio, cotistas, número de posições e as duas
  datas. A explicação das siglas desce para uma `.legenda` logo abaixo, como em `/comparador` e `/devedores` Z.
- **Reaproveitar.** `.resposta` e `.num-resposta` (atual); `Corrido`/`.z-lede` e `.legenda` (Z); `Sigla` de
  `glossario.mjs`.
- **Cuidado.** Cada frase com até 30 palavras; a sigla precisa da explicação na primeira ocorrência do `<main>`.
  Campo ausente tira o trecho da frase; não vira zero.

### R4. Catálogo como lista de entradas, não como tabela em painel

- **Problema.** Tabela de cinco colunas; a 390 px rola 150 px e esconde cotistas e carteira
  (`fundos-papel-atual-390.png`).
- **Mudança.** Uma entrada por fundo, separadas por filete: ticker (link) e nome; patrimônio e cotistas com a
  competência; posições e valor da carteira com a data; selo tracejado quando falta um informe. Sem caixa por
  entrada.
- **Opções.** (a) Lista `<ul>` no padrão de `.lista-fundos` do comparador, com `<dl>` por entrada. (b) Manter
  `<table>` e virar blocos no celular com `TabelaDados blocos` e `atributosDeBloco` (`data-rotulo`).
- **Reaproveitar.** `.lista-fundos`, `Selo tipo="ausente"`, `ColunaNumero unidade="R$ mi"`, `formatarColuna`.
- **Cuidado.** `fiis-papel-navegador.mjs` conta `table tbody tr` (3 linhas, 1 depois da busca). A opção (a) quebra
  esse teste, que precisaria mudar junto, sem ser desligado. O CSS de `.z-blocos` só vale sob
  `[data-direcao="z"]` e abaixo de 560 px: no layout atual, a opção (b) pede regra nova.

### R5. Botões com a classe do sistema

- **Problema.** "Buscar" e "Filtrar posições" com aparência do navegador, 13,33 px
  (`fundos-papel-atual-1366.png`, `fundos-papel-KNCR11-atual-1366.png`).
- **Mudança.** `className="botao"` (ou `botao-secundario`).
- **Reaproveitar.** `.botao`, `.botao-secundario`, `.tools`; no Z, `.z-form`.

### R6. Indicadores pelo componente do sistema, com data e nota

- **Problema.** `<dl className="indicadores">` com `Campo` local, sem data nem nota por valor; sob Z fica em caixa
  (`fundos-papel-KNCR11-z-1366.png`).
- **Mudança.** `FaixaIndicadores` com `asOf` ("em 11/2026") e `nota` ("Não é preço de bolsa") em cada item. Sob Z,
  `Numeros`.
- **Reaproveitar.** `componentes/Indicadores.jsx`, `ousado/relatorio.jsx` (`Numeros`, `.z-numeros`).
- **Cuidado.** Valores pequenos: decidir a unidade por coluna (`formatarColuna`), para não imprimir "R$ 0,00 mi".

### R7. Tabela de posições legível no celular

- **Problema.** 834 px de tabela em 330 px visíveis; o valor fica fora da tela
  (`fundos-papel-KNCR11-atual-390.png`, a partir de 1.720 px).
- **Opções.** (a) Blocos por linha (`TabelaDados blocos`), com título, valor e emissor no topo do bloco. (b)
  Esconder colunas secundárias no celular, como `#carteira .detail-col` em `/carteira` (`site.css`, regra de
  540 px). (c) Mostrar as N maiores e pôr o resto em "ver todas" (`<details>`).
- **Reaproveitar.** `TabelaDados`, `atributosDeBloco`, `.detail-col`, `PainelOrigem` para o registro do CSV.
- **Risco.** Com 135 a 159 posições reais, (a) sozinha gera página muito longa (o `/risco` em blocos mede 25.243 px
  a 390). (c) muda o conteúdo visível por padrão: decisão do dono. `teclado.mjs` exige que tabela em blocos siga
  `table/row/cell` com `columnheader` na árvore de acessibilidade.

### R8. Três figuras simples, com os componentes que já existem

- **Problema.** Zero figuras nas três telas (seção 2.4).
- **Mudança.** (1) Composição da carteira por tipo, em barra de 100%, com "CRI/CRA sem código reconhecido" em
  hachura. (2) Maiores posições em barras horizontais na mesma escala, com o valor escrito ao lado. (3) Histórico
  do patrimônio, quando houver série.
- **Reaproveitar.** `graficos/figura.mjs` (título, subtítulo, tabela equivalente, fonte), `barra100` e
  `escalaComum` (`graficos/base.mjs`), `DecomposicaoPl`, `DevedoresMaiores`, `SerieLonga`, `Sparkline`; no Z, a
  barra em célula de `TabelaZ`. Cores `--cor-dado-1`, `--cor-neutro` para "outros", `--hachura`.
- **Limite de dado.** `GET /api/fundos/papel/{ticker}` devolve um informe mensal e um trimestral. Não há série. A
  figura (3) depende de endpoint ou campo novo; sem ele, não se desenha. As figuras (1) e (2) saem de `ativos`.
- **Cuidado.** Concentração por emissor informado não é concentração por devedor; o título da figura precisa dizer
  isso. `axe.mjs` tem piso de figuras só para rotas listadas em `FIGURAS`; as de FIIs não estão lá.

### R9. Ausência com forma própria

- **Problema.** "Sem informe trimestral importado" em texto cinza na célula; seção vazia com o mesmo peso da cheia
  (`fundos-papel-atual-1366.png`, `fundos-papel-KNSC11-atual-1366.png`).
- **Mudança.** `Selo tipo="ausente"` (tracejado) no catálogo e no canto da seção; `Aviso` com título ("Carteira não
  divulgada nesta base") e o que isso impede de afirmar. "Código não identificado" na tabela com o mesmo selo.
- **Reaproveitar.** `Selo` (`ausente`), `Aviso` (`titulo`), `--hachura` nas figuras.
- **Cuidado.** `fiis-papel-navegador.mjs` procura os textos "Código não identificado", "carteira completa" e
  "Nenhuma posição corresponde ao filtro".

### R10. Comparador de FIIs: mesma escala, datas à vista, sem ticker fixo

- **Problema.** `/comparador` é de Fiagros e de uma métrica só (rastreabilidade); os fundos vêm de
  `FUNDOS_COBERTOS`, fixo no código (`comparador-atual-1366.png`).
- **Mudança.** Página própria (por exemplo `/fundos-papel/comparar?fundos=A,B`), com os fundos lidos do catálogo
  da API. Tabela com um fundo por coluna e uma métrica por linha; small multiples na mesma escala; competência de
  cada fundo escrita no cabeçalho da coluna; `Selo` "Não comparável" e nota quando as datas diferem.
- **Reaproveitar.** `ComparadorRastreabilidade` (small multiples, "mesma escala nos N painéis"), `escalaComum`,
  `TabelaDados blocos`, `Selo tipo="ausente"`, a lista de notas "competências não comparáveis".
- **Risco.** `catalogoPapel` hoje rejeita resposta com número de itens diferente de três (`PILOTOS`). Para fundos
  novos entrarem sem mudar código, a validação precisa aceitar a lista da API; é mudança de contrato do frontend
  com o backend, a combinar.

### R11. Método e origem em "ver origem", não em parágrafo

- **Problema.** Legendas de método de até 50 palavras entre os números e a tabela; coluna "Registro CSV"
  (`fundos-papel-KNCR11-atual-390.png`, 1.420 a 1.510 px e 1.840 a 1.900 px).
- **Mudança.** Uma frase curta à vista; o resto num `<details>` ("De onde vem este número"). Registro do CSV, versão
  e hash dentro do `PainelOrigem`.
- **Reaproveitar.** `PainelOrigem` (`extras`), `.mais`, `FontesDoBloco` para juntar as duas fontes numa linha.
- **Cuidado.** `leitura.mjs` lê as frases com todos os `<details>` abertos; `teclado.mjs` testa cada `<summary>` com
  Enter e Espaço.

### R12. Radar de crédito, qualidade do dividendo e conciliação: molde existe, dado não

- **Fato.** `/risco` já tem `RadarCredito`, `QualidadeDividendo` e `ComparativoMensal` (`risco-z-1366.png`: caso
  em três colunas, nome e código, fato em título e texto, prazo e documentos). Os três leem módulos do RURA11
  (`risco-radar.mjs`, `risco-dividendo.mjs`, `risco-comparativo.mjs`); não recebem dados por propriedade.
- **Mudança.** Extrair a casca visual (linha de caso, selo de situação, tabela mês a mês) para componentes que
  recebem dados por propriedade e têm estado vazio próprio ("Sem evento documentado nesta base").
- **Reaproveitar.** `risco/painel.module.css`, `SeloZ`, `Aviso`, `TabelaDados`.
- **Limite de dado.** A API de FIIs de papel não tem eventos, dividendos nem conciliação. Nessas telas, os três
  componentes só podem aparecer no estado vazio.

## 5. Scripts de verificação e o que cada um cobra

Todos rodam contra o build de produção com a API de amostras (`.github/workflows/ci.yml`, job `acessibilidade`, com
Chrome). Lá as portas são 3000 e 8797.

| Script | Telas | O que faz falhar |
|---|---|---|
| `scripts/axe.mjs` | 1366 × 900 e 390 × 844; 26 rotas, com as quatro de FIIs de papel | Violação séria ou crítica do axe-core 4.14 (WCAG 2.0, 2.1 e 2.2 A/AA e boas práticas). Aviso de erro de consulta numa rota. Menos figuras que o piso de `FIGURAS` (`/` 5, `/devedores` 10, `/devedor/hohl`, `/divergencias`, `/historico`, `/lookthrough`, `/comparador` e `/risco` 1). Moderadas e menores só são listadas. |
| `scripts/fiis-papel-navegador.mjs` | 1366 × 900 e 390 × 844 | Catálogo sem h1 "FIIs de papel"; `table tbody tr` diferente de 3 (e de 1 depois de buscar "KNCR11" em `#busca-papel` e clicar em `form button[type=submit]`); link `a[href="/fundos-papel/KNCR11"]` ausente; `#patrimonio` sem "11/2026"; `#carteira` sem "30/09/2026" ou sem linha em `table tbody`; página rolando na horizontal; MXRF11 sem "Código não identificado"; `?recorte=sem-codigo` sem "carteira completa"; busca inexistente sem "Nenhuma posição corresponde ao filtro"; `/fundos-papel/KNIP11` diferente de 404. |
| `scripts/leitura.mjs` | 1366 × 900 e 375 × 812; 21 rotas, com as quatro de FIIs de papel | Sigla ou termo do glossário (`app/glossario.mjs`) sem explicação na primeira vez no `<main>`, com `<details>` fechados e abertos. Ficam fora: `.linha-fonte`, `.data-base`, `.gf-cab`, `.datas-pagina`. Frase de `p`, `li`, `dd`, `figcaption` ou `summary` com mais de 30 palavras (fora `data-origem="api"`). Só na home: nota da auditoria, gráfico na primeira tela do celular, cabeçalho, painéis "Menu", "Mais" e "Nesta página", índice lateral, rolagem horizontal. |
| `scripts/teclado.mjs` | 1366 × 900 e 375 × 812; 15 rotas, com as quatro de FIIs de papel | Primeiro Tab fora do "pular para o conteúdo"; ordem de Tab que volta para cima; foco sem contorno, fora da tela ou escondido; elemento invisível com foco; `<summary>` que não abre com Enter e Espaço; tabela em blocos que deixa de ser `table/row/cell` com `columnheader`; mais de um h1 ou salto de nível de título; texto do CSS lido como título; duas regiões do mesmo papel com o mesmo nome. Usa a árvore de acessibilidade do CDP: só Chromium. |
| `scripts/painel-evidencias-navegador.mjs` | RURA11, nos dois tamanhos e nos dois layouts | Aceite de `/risco` e `/lookthrough` do RURA11 (`?direcao=atual` e `?direcao=z`): links de documentos esperados em cada bloco, `<details>` que abrem por Enter, rolagem horizontal e axe sem nenhuma violação (de qualquer gravidade) em cada estado. Não toca nas rotas de FIIs de papel, mas quebra se componentes comuns mudarem. |

Outros do mesmo job, não rodados aqui: `piloto-navegador.mjs` (com `PILOTO_AMOSTRA=1`) e `privacidade-lista.mjs`.
`npm test` (`node --test`) tem `fundos-papel.test.mjs`, `navegacao.test.mjs` (lista exata do menu) e
`amostras.test.mjs`.

Pontos de atenção para quem implementa:

- Texto novo: frase com até 30 palavras; FII, CRI, CRA, CNPJ, CVM, PL e "Informe Mensal" explicados na primeira vez.
  É por isso que as frases de glossário estão hoje no topo de cada bloco. Movê-las muda a "primeira vez".
- Duas tabelas ou regiões na mesma página precisam de `rotulo` diferente (`TabelaDados` usa `role="region"`).
- Página nova entra nas listas `ROTAS` dos quatro scripts e no catálogo de `navegacao.mjs`, com o teste de lista
  exata atualizado.
- Figura nova: `svg role="img"` com `title`/`desc` e a tabela equivalente (`figura.mjs` já faz).

## 6. Resultado dos scripts na base, com Firefox

Comandos, da pasta `frontend/` da cópia da base, com `NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox` e o site em
`http://127.0.0.1:3100`. Nenhum script do repositório foi alterado.

| Script | Como está no repositório, com Firefox | Cópia com `browser: 'firefox'` (fora do repositório) |
|---|---|---|
| `axe.mjs` | **Passou** (código 0). 26 rotas × 2 telas = 52 linhas, todas "sem violações", inclusive as oito de FIIs de papel. Nenhuma violação moderada ou menor listada. | não foi preciso |
| `leitura.mjs` | **Passou** (código 0): "Regras de leitura: ok". | não foi preciso |
| `fiis-papel-navegador.mjs` | **Não roda** (código 1): `Error: Failed to launch the browser process!` | **Passou**: "1366 px: busca, navegação, competências, lacunas e 404 conferidos." e o mesmo a 390 px. |
| `teclado.mjs` | **Não roda** (código 1): `Error: Failed to launch the browser process!` | **Não roda**: `UnsupportedOperation: CDP support is required for this feature. The current browser does not support CDP.` em `Accessibility.snapshot` (`conferirEstrutura`). |
| `painel-evidencias-navegador.mjs` | **Não roda** (código 1): `Error: Failed to launch the browser process!` | **Falhou** na linha 49: `TypeError: evento.querySelector(...) is null`. |

Por que três não rodam: `axe.mjs` e `leitura.mjs` leem `NAVEGADOR=firefox` e passam `browser: 'firefox'` ao
`puppeteer.launch`. Os outros três não leem a variável: chamam o Firefox como se fosse Chrome, com
`--no-sandbox --disable-gpu`, e o processo não sobe. A cópia de teste só trocou essa chamada.

`teclado.mjs` não tem saída com Firefox: usa `page.accessibility.snapshot`, que depende do CDP. O próprio cabeçalho
do script diz "Só Chromium". **Nada do que o `teclado.mjs` cobra foi verificado nesta medição.**

A falha do `painel-evidencias-navegador.mjs` não é do Firefox. No GitHub Actions, com Chrome, o mesmo commit
`8237b1e` falhou no mesmo ponto (execução 52388975671, job `acessibilidade`):
`Error [TypeError]: Cannot read properties of null (reading 'dateTime')` em
`painel-evidencias-navegador.mjs:49:28`. O script procura `#agenda-credito a[href$="/CRA021005L2"]` e sobe ao
`li` mais próximo; esse `li` é o item da lista de fontes, que não tem `<time>`. É uma falha que já existe na base,
em `/risco`, fora das telas de FIIs de papel. No remoto, a branch `feat/catalogo-fiis-papel` tem commits depois de
`8237b1e`; o seguinte ("test(axe): aguarda rolagem estável e confirma foco do evento") passou no CI.

Medidas do `leitura.mjs` nas rotas de FIIs de papel (frases com todos os `<details>` abertos):

| Rota | Frases | Média de palavras | Maior frase |
|---|---|---|---|
| `/fundos-papel` | 11 | 9,1 | 14 |
| `/fundos-papel/KNCR11` | 46 | 7,0 | 22 |
| `/fundos-papel/KNSC11` | 26 | 6,7 | 22 |
| `/fundos-papel/MXRF11` | 46 | 7,0 | 22 |

Há folga de oito palavras até o limite de 30. Na home, a maior frase tem 29; em `/devedor/hohl`, 30.

### Comando de captura usado

Script próprio, fora do repositório (`capturar.cjs`): `puppeteer.launch({ browser: 'firefox', executablePath:
'/usr/bin/firefox', headless: true, extraPrefsFirefox: { 'ui.useOverlayScrollbars': 1 } })`, uma página nova por
captura, `setViewport` em 1366 × 900 e 390 × 844 com escala 1, `goto(rota + '?direcao=atual|z', networkidle0)`,
`document.fonts.ready` e `screenshot({ fullPage: true })`. Sem a preferência de barra de rolagem sobreposta, a
captura de 390 px sai com 378 px. Toda captura leva `?direcao=` explícito: `atual` apaga o cookie, `z` grava.

```sh
NODE_PATH=<frontend>/node_modules CHROME_PATH=/usr/bin/firefox node capturar.cjs http://127.0.0.1:3100 <pasta>
```
