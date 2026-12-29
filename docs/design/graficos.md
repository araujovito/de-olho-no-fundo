# Gráficos

Componentes de gráfico do site, em `frontend/app/graficos/`. Seguem a seção "Visualização de dados" do
[briefing](briefing.md) e as regras do produto ([ROTEIRO, seção 7](../ROTEIRO.md#7-regras-do-produto-o-po-cobra)).
Este documento diz, para cada gráfico, a pergunta que ele responde, de onde vêm os dados, as regras que ele cumpre, as
props e um exemplo de uso.

## Como são feitos

- **SVG gerado no servidor.** São React Server Components escritos em `.mjs` com `createElement`, sem JSX, para os testes
  rodarem com `node --test`. Não há biblioteca de gráficos e nenhum gráfico usa estado, efeito ou `'use client'`. O
  único JS de cliente ligado a eles é a camada de dica (seção [Dica](#dica-valor-no-hover-e-no-foco)), que lê
  data-atributos do SVG e não desenha o gráfico.
- **Duas versões em cada figura.** Uma larga (viewBox de 720) e uma compacta (340), trocadas por *container query*
  quando a figura fica com menos de 560 px. A troca depende da largura do contêiner, não da tela: o mesmo gráfico numa
  coluna estreita do desktop também usa a versão compacta. A versão escondida fica com `display: none` e sai da árvore
  de acessibilidade. O `<svg>` leva `width` e `height`, então a página não salta (CLS) quando ele carrega.
- **Cor, fonte e tamanho só por variável CSS do [design system](sistema.md).** As variáveis são `--cor-superficie`,
  `--cor-texto`, `--cor-texto-2`, `--cor-filete`, `--cor-dado-1`, `--cor-dado-2`, `--cor-neutro`, `--cor-dado-fundo`,
  `--cor-marca`, `--fonte-sans`, `--fonte-mono`, `--tam-12`, `--tam-13` e `--tam-15`. Nenhum valor de cor fica no componente. Um
  teste falha se aparecer hex, `rgb()`, `hsl()`, vermelho/verde ou uma variável fora dessa lista. Cada figura traz o seu
  `<style>` curto, com seletores de prefixo `gf-`, para a troca de versão e o texto do SVG. A hachura é um `<pattern>`
  SVG, porque o `--hachura` do design system é um gradiente CSS e não serve de `fill`.
- **Acessibilidade.** Cada `<svg>` tem `role="img"`, `<title>` (o título da figura) e `<desc>` (os números principais
  escritos). A tabela equivalente fica num `<details>`. Ela usa a mesma marcação do `TabelaDados`
  (`componentes/TabelaDados.jsx`) e herda o estilo do `site.css`:
  - região rolável com rótulo e foco por teclado;
  - `<caption>` e `th scope`;
  - primeira coluna `fixa`;
  - números com a classe `numero`.

  O componente não é importado porque é JSX, e os gráficos são `.mjs` para rodarem em `node:test` sem transpilar. Identidade nunca depende só de cor:
  - o não detalhado e a confiança média/baixa da ligação são hachura (textura) com o nome escrito;
  - a divergência é a palavra "divergência" com um losango vazado;
  - relatório e CDA têm formas diferentes (círculo e quadrado).
- **Sem movimento.** Não há animação, transição, gradiente, sombra, pizza, 3D nem eixo duplo, e um teste confere isso.
  Por isso não há nada a desligar em `prefers-reduced-motion`.
- **Números** em pt-BR: R$, vírgula decimal, ponto no milhar, e "–" quando não há número. `numero` e `competencia`
  de `base.mjs` são o `numeroFixo` e o `competencia` de `componentes/formato.mjs`. Por cima deles, `base.mjs` monta
  `milhoes`, `reaisEmMilhoes`, `pct`, `pp` e `reais`.
- **Dado ausente nunca vira zero.** O mês sem relatório quebra a linha (`trechos`, `lacunas`). Um devedor que só existe
  de um dos lados do slope não ganha ponto do outro lado. Uma parte que vale zero não desenha barra.
- **Barras começam no zero.** No slope, na linha da cota e no dumbbell o eixo pode não começar no zero, e o cabeçalho ou
  a unidade da figura dizem isso.
- **A linha de fonte é uma prop.** `fonte` recebe um nó React, que entra no fim da `<figure>`. A página passa o
  `LinhaDeFonte` de `componentes/LinhaDeFonte.jsx`. Os gráficos não montam a linha de fonte.
- **Paleta:** ver a seção [Paleta](#paleta), logo abaixo.

## Paleta

Valores em `site.css`, conferidos em `frontend/paleta.test.mjs`:

| Token | Valor | Papel | Onde |
|---|---|---|---|
| `--cor-dado-1` | `#3d6ea8` (azul) | série 1 | devedor com nome, crédito, CDA, linhas do tempo |
| `--cor-dado-2` | `#e76624` (laranja) | série 2 | parte indireta só até o emissor, cotas de FIDC/Fiagro, relatório no dumbbell, devedor que entrou ou saiu |
| `--cor-neutro` | `#7a8594` (cinza) | fora de foco, nunca série | direta, sem devedor |
| `--cor-dado-fundo` | `#e3e7ec` | fundo da hachura | não detalhado |

**Validação.** `validate_palette.js` da skill de visualização, rodado em 06/12/2026 no modo claro:

| Paleta | Superfície | Pares | Resultado |
|---|---|---|---|
| anterior: `#3d6ea8,#7a8594,#2b3440` | `#ffffff` | vizinhos | **reprovada**: grafite fora da faixa de luminosidade (L 0,322; a faixa é 0,43–0,78), cinza e grafite abaixo do piso de croma (0,026 e 0,025; o piso é 0,10), azul × cinza a ΔE 11,4 em visão normal (piso 15). Daltonismo (9,7 em protanopia) e contraste passavam |
| nova: `#3d6ea8,#e76624` | `#ffffff` | vizinhos e todos | aprovada: luminosidade, croma, ΔE 30,3 em visão normal, 20,8 em protanopia (pior caso) e 33,7 em tritanopia, contraste ≥ 3:1 |
| nova: `#3d6ea8,#e76624` | `#f4f5f7` (fundo da página) | todos | aprovada, os mesmos números |
| série 2 e neutro: `#3d6ea8,#e76624,#7a8594` | `#ffffff` | vizinhos | o neutro reprova o croma, como esperado de um cinza; laranja × cinza, vizinhos na barra do PL, ficam a ΔE 20,5 em visão normal e 14,2 em protanopia |

ΔE é a distância euclidiana em OKLab × 100. Todos os pares importam no comparador (small multiples), por isso a
rodada com `--pairs all`. Com duas séries os dois modos dão o mesmo resultado.

Para refazer (a pasta da skill muda com a versão do Claude Code):

```sh
node <skill dataviz>/scripts/validate_palette.js "#3d6ea8,#e76624" --mode light --surface "#ffffff" --pairs all
node <skill dataviz>/scripts/validate_palette.js "#3d6ea8,#e76624" --mode light --surface "#f4f5f7" --pairs all
```

**Contraste (WCAG 2.2).** Marca de gráfico pede 3:1 contra o fundo; texto, 4,5:1.
- Azul: 5,26:1 na superfície e 4,82:1 no fundo. Laranja: 3,32:1 e 3,04:1. Cinza: 3,74:1 e 3,43:1.
- Texto dentro de segmento: `--cor-superficie` sobre o azul (5,26:1); `--cor-texto` sobre o laranja (5,31:1) e sobre o
  cinza (4,71:1). Branco sobre o laranja daria 3,32:1 e não passa. O APCA preferiria o branco (Lc −65 contra 43), mas o
  site segue a WCAG 2 AA, como o resto do design system.
- O fundo do não detalhado (`--cor-dado-fundo`) tem 1,24:1. Quem o identifica é a hachura em `--cor-texto-2` e o
  rótulo.

**Regras de uso.**
- O cinza não é série: azul × cinza fica a ΔE 11,4, perto demais para identidade. Ele marca o que está fora do foco da
  pergunta. Na barra do PL, ele só encosta no azul quando a parte "até o emissor" vale zero; aí o vão de 2 px e o nome
  no painel A os separam.
- O laranja é identidade de série, não alerta. Divergência e não detalhado continuam sendo textura (hachura) e palavra.
- Vão entre segmentos, anel de pontos e halo de texto usam `--cor-superficie`.
- Texto nunca usa a cor da série; a exceção é o texto dentro de um segmento, na tinta da tabela acima.

## Dica: valor no hover e no foco

Segue `interaction.md` da skill de visualização. Todo gráfico mostra, numa caixa, os números do ponto em que o
ponteiro está ou do alvo em foco. A caixa é a mesma nas duas entradas e não é o único caminho: os números continuam
nos rótulos diretos, no `<desc>` e na tabela equivalente de cada figura.

**Como funciona.**
- O servidor marca tudo no SVG. Ninguém precisa de JS para desenhar o gráfico:
  - `data-dicas` e `tabindex="0"` no `<svg>`;
  - cada alvo é um `<rect class="gf-alvo">` transparente, com `data-dica-grupo`, `data-dica-titulo` e
    `data-dica-linhas`. Este último é um JSON de `[valor, rótulo, cor?]`, com os textos já formatados em pt-BR, como
    no gráfico e na tabela;
  - as marcas do alvo levam o mesmo `data-dica-grupo`;
  - a mira (fio e ponto) nasce com `visibility="hidden"`.

  As peças estão em `figura.mjs`: `ATRIBUTOS_COM_DICA`, `dica()`, `Acerto` e `mira()`.
- `componentes/DicasDosGraficos.jsx` (`'use client'`, montado uma vez no `layout.jsx`) chama `ligarDicas` de
  `graficos/dicas.mjs`. A camada funciona por delegação de eventos no `document`, para todos os gráficos da página.
  - Ponteiro (mouse, caneta e toque): o alvo sob o ponteiro fica ativo.
  - Teclado: o Tab para uma vez em cada gráfico. As setas andam de alvo em alvo, Home e End vão às pontas e Esc
    fecha a caixa (WCAG 1.4.13).
  - No foco, uma região `aria-live` lê a mesma frase. A caixa em si é `aria-hidden`, porque o `<desc>` e a tabela já
    dão tudo ao leitor de tela.
- O texto entra só por `textContent`, nunca por `innerHTML`: nomes de devedor e de documento vêm de fora. A cor da
  chave só é aceita se for `var(--cor-…)`.
- O alvo ativo mantém as suas marcas, e as outras recuam para 35% de opacidade. A mira aparece. Não há animação.
- Sem JS, a área de acerto é transparente e a mira fica escondida: o gráfico é o mesmo de antes. O SVG continua
  focável, e o leitor de tela lê o `<title>` e o `<desc>`.
- O `<title>` nativo que as marcas tinham saiu. Ele abria uma segunda caixa, só no mouse e com outro texto.

**Na caixa.** O título (devedor, mês ou fundo e competência) vem em segundo plano. Em cada linha, o valor vem em
destaque e o rótulo depois. Quando a caixa lista mais de uma série (relatório e CDA, crédito e cotas), cada linha leva
uma chave curta em traço, na cor da série.

**Áreas de acerto.** O mínimo é de 24 px nas duas direções, com estas exceções:

| Gráfico | Alvo |
|---|---|
| Barras (`DevedoresMaiores`, painel A do `DecomposicaoPl`) e dumbbell (`Divergencias`) | a linha inteira do item (30 a 80 px de altura), do nome à ponta |
| Barra 100% (painel B) | o segmento, com o vão até o vizinho e a altura da linha. Não cresce para os lados, porque cobriria o vizinho; um segmento estreito demais se alcança pelo teclado e pela tabela |
| Colunas (`ComparadorRastreabilidade`) | a faixa da competência no painel, do topo ao rótulo do mês |
| Linhas (`LinhaDoTempoDevedor`, `SerieLonga`, `Sparkline`) | uma faixa por mês ou trimestre. As faixas ladrilham o eixo, então o ponteiro sempre cai num mês: é a mira que encaixa no mês mais próximo. Na série longa, a faixa cobre os dois painéis e a caixa traz PL e cota juntos |
| Slope (`OQueMudou`) | 24 × 24 em cada ponto e o retângulo do rótulo de cada lado, que tem a altura da linha de rótulo (17 ou 18 px) para não invadir o vizinho |

**Sparkline.** Cada sparkline da tabela de devedores é um ponto de parada do Tab. Isso põe uma parada a mais por
linha da tabela. Sem ela, quem usa teclado e enxerga não teria como ler os trimestres: o `aria-label` só chega ao
leitor de tela.

**Testes.** `frontend/dicas.test.mjs` confere, em cada gráfico e em cada versão:
- `tabindex` e `data-dicas` no `<svg>`;
- alvos com título e linhas, transparentes e com o tamanho mínimo;
- cada grupo das marcas e da mira com o seu alvo;
- a mira escondida e sem `<title>` nas marcas;
- os números de cada gráfico (o %PL e o R$ de um devedor, os dois lados de uma divergência, o mês sem relatório).

Também confere as funções puras da camada: a leitura das linhas (JSON ruim ou cor fora de token são descartados), a
ordem do teclado e a posição da caixa. O comportamento no navegador (eventos, foco, posição real) não tem teste
automático. Ele foi conferido nas capturas (seção [Capturas](#capturas)).

## Revisão contra os anti-padrões (06/12/2026)

Cada gráfico foi conferido contra `anti-patterns.md` e `marks-and-anatomy.md` da skill de visualização:
- barra de até 24 px;
- rótulo seletivo e um número só na ponta da barra;
- grade sólida e recessiva, sem tracejado;
- texto nunca na cor da série;
- legenda a partir de duas séries;
- vão de 2 px entre marcas que se tocam e anel de 2 px nos pontos;
- sem eixo duplo;
- dica que não é o único caminho até o número.

| Gráfico | Achado | O que mudou |
|---|---|---|
| todos | grafite e cinza usados como série (validador reprovava) | paleta nova (seção [Paleta](#paleta)) |
| todos | sem hover; `<title>` nativo só no mouse | dica no hover e no foco (seção [Dica](#dica-valor-no-hover-e-no-foco)) |
| `DecomposicaoPl` (home) | dois números na ponta da barra ("R$ 888,00 mi · 53,98%") | um número: o painel A da home mede em % do PL; o R$ fica na dica e na tabela |
| `OQueMudou` | duas séries (com par e sem par) sem legenda; a nota falava em "ponto claro" | legenda com chave em traço; nota corrigida |
| `Divergencias` | anel de 1,5 px no círculo do relatório | anel de 2 px |

**Passaram sem mudança.**
- Barras de 16 e 12 px (devedores) e de 18 px (painel A); colunas de até 24 px (comparador).
- Linhas de 2 px; grade em `--cor-filete`, 1 px e sólida. A linha de base do zero vai em `--cor-texto-2`, por ser
  eixo, não grade.
- Texto dentro de segmento usa a tinta da paleta, e nenhum outro texto usa a cor de série.
- O comparador tem legenda e a mesma escala nos três painéis; a série longa usa dois painéis, sem eixo duplo.

**Exceções mantidas de propósito.**
- A barra 100% do painel B tem 28 px, com o número dentro de cada segmento que comporta o rótulo. É a "barra
  segmentada alta" de `marks-and-anatomy.md`, isenta do teto de 24 px e da regra do número em todo ponto. A legenda
  dela é o painel A, com o nome de cada parte ao lado da barra na mesma cor.
- O slope (`OQueMudou`) escreve o valor de todos os pontos. O gráfico existe para ler cada devedor nos dois
  trimestres, e são no máximo 20 rótulos de cada lado, afastados com fio de chamada.
- O dumbbell (`Divergencias`) escreve os dois valores, a diferença e a fonte de cada lado. É a regra 6 do produto:
  divergência é dado, e os dois lados aparecem com a fonte.
- O comparador escreve o total no topo de cada coluna: "colunas, valor no topo", e a tabela traz as duas casas.
- A sparkline tem traço de 1,5 px e ponto final de raio 2,5. Ela tem o tamanho de uma palavra, dentro da célula da
  tabela.

## Arquivos

| Arquivo | O que tem |
|---|---|
| `base.mjs` | formatação, escala linear, ticks redondos, escala comum, largura estimada de texto, afastamento de rótulos, trechos e lacunas, caminho em degraus, barra 100% (maior resto) |
| `figura.mjs` | `Figura` (as duas versões, title/desc, tabela, nota e fonte), `Tabela`, `Hachura`, `Texto`, caminhos de barra e coluna com a ponta arredondada, e as peças da dica (`ATRIBUTOS_COM_DICA`, `dica`, `Acerto`, `mira`) |
| `dicas.mjs` | a camada de dica no navegador (`ligarDicas`) e as funções puras dela; não é importado pelos gráficos |
| `adaptadores.mjs` | resposta da API → props, sem calcular valor novo |
| `index.mjs` | o que a página importa |
| um arquivo por gráfico | `DecomposicaoPl`, `DevedoresMaiores`, `OQueMudou`, `Sparkline`, `LinhaDoTempoDevedor`, `Divergencias`, `ComparadorRastreabilidade`, `SerieLonga` |

Props comuns às figuras:

| Prop | Uso |
|---|---|
| `titulo` | o que o gráfico mostra, sem adjetivo (vira o `<title>` e o título visível) |
| `mostrarTitulo` | `false` quando a página já tem o título num `<h2>`/`<h3>` (o `<title>` do SVG continua) |
| `fonte` | `<LinhaDeFonte …/>` |
| `nota` | texto extra abaixo do gráfico, antes da tabela |

Todo gráfico devolve `null` quando não há dado. Cabe à página mostrar o estado vazio.

---

## 1. Decomposição do PL (`DecomposicaoPl`)

**Pergunta:** Como o PL se divide? Quanto chega ao devedor?

**Dados:** `GET /api/fundos/rura11/lookthrough/{AAAA-MM}/devedores` (uma chamada por competência), passando por
`decomposicaoDoLookThrough`. As partes vêm na ordem `PARTES_DO_PL`, primeiro o que chega ao devedor, depois o que não
chega, do que vai mais longe ao que não foi aberto:

| Parte | Cor |
|---|---|
| Direta, com devedor | dado-1 |
| Indireta, com devedor | dado-1 com listras (hoje vale zero) |
| Indireta, só até o emissor | dado-2 |
| Direta, sem devedor | neutro |
| Não detalhada | hachura |

**Regras:**
- Painel A em R$ milhões, uma barra por parte e todas do zero, na competência `destaque` (padrão: a última). Painel B
  em % do PL, uma barra 100% por competência.
- Com `painelB={false}` (a home), o painel A mede em % do PL, que é a pergunta da home, e a ponta da barra leva só o
  percentual. O R$ fica na dica e na tabela. Antes a ponta levava "R$ 888,00 mi · 53,98%": dois números competindo
  numa ponta de barra, um dos anti-padrões da skill de visualização.
- Com o painel B, o painel A serve de legenda das cores: cada parte tem o nome ao lado da barra na cor dela.
- As partes precisam somar o PL ao centavo (`barra100(...).somaConfere`). Se não somam, a barra mostra a soma das
  partes e a nota escreve os dois números.
- Os percentuais são arredondados pelo maior resto, para cada barra somar 100,00%. Podem diferir em 0,01 do
  `percentualDoPl` da API, que arredonda cada parte sozinha. A nota da figura avisa.
- O não detalhado é hachura com o rótulo "não detalhado". Ele aparece dentro do segmento quando cabe, e sempre na
  legenda da hachura.
- O cabeçalho traz a competência, a versão do cálculo e o PL. Cada barra do painel B leva "MM/AAAA · vN".

**Props:** `competencias: [{ competencia, versao, patrimonioLiquido (R$), partes: [{ chave, nome, valor (R$) }] }]`,
`destaque?`.

```jsx
import { DecomposicaoPl, decomposicaoDoLookThrough } from './graficos/index.mjs';
const respostas = await Promise.all(meses.map(m => consultar(`/api/fundos/rura11/lookthrough/${m}/devedores`)));
<DecomposicaoPl
  titulo="Como o PL se divide em 09/2026: 54,0% chega ao devedor"
  competencias={respostas.filter(r => r.modo === 'api').map(r => decomposicaoDoLookThrough(r.dados)).filter(Boolean)}
  fonte={<LinhaDeFonte documentos={[r.documentoCdaRaiz, r.documentoRelatorioRaiz]} competencia="2026-09" coletadoEm={r.coletadoEmCdaRaiz} />}
/>
```

Na home cabe só a última competência; em `/lookthrough`, as quatro.

## 2. Maiores devedores (`DevedoresMaiores`)

**Pergunta:** Quem deve mais ao fundo?

**Dados:** `GET /api/fundos/rura11/exposicao/{AAAA-MM}`, que traz R$ e %PL como impressos no Relatório Gerencial e a
confiança de cada ligação, e `GET /api/fundos/rura11/divergencias/{AAAA-MM}` da mesma competência, para marcar a
divergência. As duas passam por `devedoresDaExposicao(exposicao, livro)`. Para somar direta e indireta, use
`devedoresDoLookThrough(GET /lookthrough/{AAAA-MM}/devedores)`. Hoje a indireta por devedor é zero e essa resposta
não traz confiança nem divergência.

**Regras:**
- Barras horizontais ordenadas (maior %PL primeiro; empate pelo valor e pelo nome), todas do zero. A escala é comum, e
  `maximo` serve para várias figuras na mesma escala.
- %PL na ponta da barra; R$ numa coluna à direita (no celular, na linha do nome).
- Divergência: losango vazado e a palavra "divergência". O tipo aparece na tabela.
- Confiança média: hachura a 45°. Confiança baixa: hachura a 135°, mais densa. Há legenda escrita da textura. Não se usa
  cor.

**Props:** `itens: [{ chave, nome, valorMilhoes, percentualPl, divergencia?: string|null, confianca?: 'ALTA'|'MEDIA'|'BAIXA'|null }]`,
`competencia`, `limite = 10`, `maximo?`.

```jsx
<DevedoresMaiores titulo="10 maiores devedores em 09/2026; os 5 primeiros somam 20,2% do PL"
  competencia="2026-09" itens={devedoresDaExposicao(exposicao, livro)}
  fonte={<LinhaDeFonte documento={exposicao.relatorio} competencia="2026-09" />} />
```

Na home, use `limite={5}` no celular se a página preferir; o componente não decide o limite pelo tamanho da tela.

## 3. O que mudou (`OQueMudou`)

**Pergunta:** O que mudou nos maiores devedores desde o trimestre anterior?

**Dados:** duas `GET /exposicao/{AAAA-MM}` (trimestre anterior e atual), cada uma passando por `devedoresDaExposicao`.
A lista inteira de cada lado é necessária: só assim "entrou/saiu" quer dizer "não está no relatório".

**Regras:**
- Entram os `limite` maiores de cada lado (`compararTrimestres`). A classe vem escrita: entrou, saiu, subiu, caiu ou
  igual. Igual é uma diferença menor que 0,05 p.p., o arredondamento do relatório.
- Quem entrou ou saiu tem só o ponto do lado em que existe, com um traço curto e cor `--cor-dado-2`. Não há linha até
  zero. Com as duas séries no gráfico, uma legenda embaixo diz o que é cada cor ("nos dois trimestres", "só num deles
  (entrou ou saiu)"), com a chave em traço como a marca. Antes, a cor só era explicada pela nota, que ainda falava em
  "ponto claro" de quando a cor era o grafite.
- Rótulos diretos dos dois lados (à esquerda só o %, ou nome e % para quem saiu; à direita % e nome). Rótulos que se
  tocariam são afastados por `afastarRotulos`, com fio de chamada até o ponto.
- O eixo vai de um valor redondo abaixo do menor a um acima do maior (`dominioDoSlope`), sem grade, porque todo ponto
  tem valor escrito. O cabeçalho diz que o eixo não começa no zero.
- O relatório escreve "Consentini" (CRA) e "Fiagro Consentini" (cota) de jeitos diferentes, e a API os trata como
  devedores diferentes. O gráfico mostra um que saiu e outro que entrou e não junta os dois.

**Props:** `antes: { competencia, itens }`, `depois: { competencia, itens }`, `limite = 10`.

```jsx
<OQueMudou titulo="O que mudou entre 06/2026 e 09/2026 nos maiores devedores"
  antes={{ competencia: '2026-06', itens: devedoresDaExposicao(expoJun) }}
  depois={{ competencia: '2026-09', itens: devedoresDaExposicao(expoSet) }} fonte={…} />
```

## 4a. Sparkline (`Sparkline`, `EscalaDaSparkline`)

**Pergunta:** Como o %PL do devedor andou nos últimos trimestres (dentro da tabela)?

**Dados:** as `GET /exposicao/{AAAA-MM}` dos trimestres, em ordem, passando por `sparklinesPorDevedor`
(`Map` chave → pontos). O trimestre em que o devedor não aparece fica `null`.

**Regras:**
- 96 × 24 px, sem moldura.
- A escala é comum a todas as linhas: `escalaComum(series)` vai de 0 até o tick redondo acima do maior valor. Ela é
  declarada uma vez com `<EscalaDaSparkline/>`, na `caption` ou no cabeçalho da coluna.
- O trimestre sem número quebra a linha e leva um tique no chão. Um ponto isolado vira um ponto. O último valor tem um
  ponto maior.
- O texto alternativo (`aria-label`) lista cada trimestre e diz "sem número" onde falta. Não há tabela equivalente
  própria, porque a sparkline já está dentro da tabela.

**Props:** `pontos: [{ competencia, valor|null }]`, `escala: { min, max }`, `rotulo` (nome do devedor), `largura = 96`,
`altura = 24`.

```jsx
const series = sparklinesPorDevedor(exposicoes);
const escala = escalaComum([...series.values()]);
<caption>… <EscalaDaSparkline escala={escala} competencias={meses} /></caption>
<td><Sparkline pontos={series.get(d.chave)} escala={escala} rotulo={d.nome} /></td>
```

## 4b. Linha do tempo do devedor (`LinhaDoTempoDevedor`)

**Pergunta:** Como um devedor evoluiu mês a mês?

**Dados:** `GET /api/fundos/rura11/devedores/{chave}/linha-do-tempo`, passando por `linhaDoTempo`.

**Regras:**
- Linha em degraus: cada mês vale do início ao fim do mês. O eixo vai de 0% ao tick redondo.
- Só `PRESENTE` tem valor. `SEM_RELATORIO` (relatório recusado ou ausente), `AUSENTE` (devedor fora do relatório) e um
  mês que falta na resposta quebram a linha. No lugar fica uma faixa hachurada com o rótulo ("sem relatório aceito",
  "fora do relatório").
- O último valor é rotulado ("3,7% em out/2026"). O eixo de tempo usa o menor intervalo (1, 3, 6 ou 12 meses) em que
  os rótulos não se encostam.
- A tabela tem todos os meses, com a situação e o motivo da API.

**Props:** `nome`, `pontos: [{ competencia, situacao, percentualPl, valorMilhoes, motivo }]`, `maximo?`.

```jsx
<LinhaDoTempoDevedor {...linhaDoTempo(resposta)} titulo={`${resposta.nome}: % do PL mês a mês`} fonte={…} />
```

## 5. Divergências relatório × CDA (`Divergencias`)

**Pergunta:** Onde a gestora e a CDA não dizem a mesma coisa?

**Dados:** `GET /api/fundos/rura11/divergencias/{AAAA-MM}`, passando por `divergenciasDeValor`. Só `VALOR_DIVERGE`
tem dois números:
- o relatório: a soma das linhas citadas, em R$ mi como impresso;
- a CDA: o valor da posição, de R$ para R$ mi.

Os outros tipos (taxa, linhas somadas, nome trocado) ficam no livro de divergências, em texto.

**Regras:**
- Dumbbell: relatório em círculo (`--cor-dado-2`), CDA em quadrado vazado (`--cor-dado-1`), ligados por um traço. O
  quadrado é desenhado primeiro e o círculo por cima, para os dois continuarem visíveis quando os valores quase
  coincidem. O círculo leva o anel de 2 px na cor da superfície (era 1,5 px), a medida de todos os pontos do site.
- Cada valor fica escrito do seu lado. Embaixo vêm a diferença em R$ e em pontos do PL (`plMilhoes`), sem sinal, e a
  fonte de cada lado: página do relatório e nó do XML da CDA. O texto não diz qual lado está certo.
- O eixo começa no zero e é comum às linhas. Entram as `limite` maiores diferenças.

**Props:** `itens: [{ chave, nome, relatorio: { valorMilhoes, fonte, onde? }, cda: { valorMilhoes, fonte, onde? } }]`,
`competencia`, `plMilhoes?`, `limite = 5`.

```jsx
<Divergencias titulo="Maiores diferenças de valor entre relatório e CDA em 09/2026" competencia="2026-09"
  itens={divergenciasDeValor(livro)} plMilhoes={lookthrough.patrimonioLiquido / 1e6} fonte={…} />
```

## 6. Comparador de rastreabilidade (`ComparadorRastreabilidade`)

**Pergunta:** Quanto de cada Fiagro é rastreável até o devedor?

**Dados:** `GET /api/comparador/rastreabilidade`. Os campos `fundos` e `competencias` passam direto.

**Regras:**
- Um painel por fundo (small multiples), todos com a mesma escala de 0% a 100% e as mesmas competências, em ordem.
- A coluna é o % do PL rastreável: crédito (`--cor-dado-1`) embaixo e cotas (`--cor-dado-2`) em cima, com vão. As cotas são a
  diferença entre o total e o crédito, e a tabela mostra os dois números da API.
- Uma competência sem número fica sem coluna, com a falta escrita em pé ("leitura recusada", "sem documento"). O motivo
  inteiro está na tabela e no campo `faltas` da API.
- Sem preço, rentabilidade ou retorno, como diz a nota.

**Props:** `fundos: [{ ticker, nome?, gestora? }]`,
`competencias: [{ competencia, comparavel, fundos: [{ ticker, percentualDoPl, percentualCreditoDoPl, situacao, motivo }] }]`.
Para mostrar só as competências comparáveis, filtre antes:
`competencias.filter(c => c.comparavel)`.

```jsx
const { dados } = await consultar('/api/comparador/rastreabilidade');
<ComparadorRastreabilidade titulo="% do PL rastreável até o devedor, por Fiagro"
  fundos={dados.fundos} competencias={dados.competencias} fonte={…} />
```

## 7. Série longa do PL e da cota (`SerieLonga`)

**Pergunta:** Como o PL e a cota patrimonial evoluíram desde fev/2022?

**Dados:** `GET /api/fundos/rura11/serie-longa`, passado inteiro em `serie`.

**Regras:**
- Dois painéis com o mesmo eixo de tempo, cada um com a sua escala (não há eixo duplo):
  - PL em R$ milhões, a partir de zero;
  - cota patrimonial em R$, num eixo redondo em torno dos valores, dito na unidade. O painel se chama "Cota
    patrimonial (não é preço de bolsa)".
- Cada regime (informe FII, informe Fiagro) é um traço próprio. A troca em 06/2025 é anotada embaixo do eixo, com um fio
  vertical nos dois painéis.
- Um mês sem informe em nenhuma fonte (`LACUNA` ou ausente) quebra a linha e vira faixa "sem informe".
- Uma cota com `cotaCoerente: false` (jun–ago/2025, cota declarada igual ao PL) não é desenhada: a faixa diz
  "cota declarada = PL", e a tabela mostra o valor como veio.
- O último valor de cada painel é rotulado.

**Props:** `serie` (a resposta da API).

```jsx
<SerieLonga titulo="PL e cota patrimonial, 02/2022 a 10/2026" serie={dados} fonte={…} />
```

---

## Para o cargo de Páginas

| Gráfico | Onde (briefing) | Endpoint(s) | Adaptador |
|---|---|---|---|
| `DecomposicaoPl` | home (bloco 4) e `/lookthrough` | `/api/fundos/rura11/lookthrough/{AAAA-MM}/devedores` | `decomposicaoDoLookThrough` |
| `DevedoresMaiores` | home (bloco 3) e seção Devedores | `/api/fundos/rura11/exposicao/{AAAA-MM}` + `/divergencias/{AAAA-MM}` | `devedoresDaExposicao` |
| `OQueMudou` | home (bloco 5) | duas `/exposicao/{AAAA-MM}` | `devedoresDaExposicao` |
| `Sparkline` | tabela de devedores | as `/exposicao/{AAAA-MM}` dos trimestres | `sparklinesPorDevedor`, `escalaComum` |
| `LinhaDoTempoDevedor` | `/devedor/{chave}` | `/api/fundos/rura11/devedores/{chave}/linha-do-tempo` | `linhaDoTempo` |
| `Divergencias` | home (bloco 6) e livro de divergências | `/api/fundos/rura11/divergencias/{AAAA-MM}` | `divergenciasDeValor` |
| `ComparadorRastreabilidade` | `/comparador` | `/api/comparador/rastreabilidade` | nenhum |
| `SerieLonga` | ficha (seção de histórico) | `/api/fundos/rura11/serie-longa` | nenhum |

As consultas continuam com `consultar()` de `app/api.mjs`. Quando a API não responde (`modo` diferente de `'api'`), a
página não chama o gráfico e mostra o estado do design system.

## Capturas

A página de catálogo não existe no site. Para ver os gráficos:

```sh
frontend/scripts/capturas-graficos.sh            # PNGs em ~/Documents/de-olho-no-fundo-capturas/viz-*.png
```

O script tem três passos:
1. `scripts/catalogo-graficos.mjs` monta um HTML estático por gráfico a partir das respostas reais da API guardadas em
   `frontend/scripts/amostras/`. Usa o `site.css` do projeto (tokens e tabelas) e as fontes.
2. `scripts/capturar-graficos.cjs` captura cada HTML com Chromium headless, no container
   `zenika/alpine-chrome:with-puppeteer`.
3. As capturas ficam em computador (1280 px de tela, figura com 760 px) e celular (390 px).
4. `scripts/capturar-dicas.cjs` captura a dica de cada gráfico, recortada: `viz-*-hover.png` (ponteiro sobre o
   terceiro alvo) e `viz-*-teclado.png` (foco no SVG e duas setas). O catálogo embute `app/graficos/dicas.mjs` no
   HTML para isso.

As amostras saíram de uma base local carregada pelos scripts de importação em 05/12/2026 e foram recortadas aos campos
que os gráficos usam. Posição com prazo de confidencialidade não aparece nelas: a API já não a identifica (fica
agregada no não detalhado, V9) e o recorte nem guarda o não detalhado por motivo. Para renovar as amostras, suba o
Compose, rode as importações do README e salve as mesmas rotas.

### Lacunas na comparação trimestral

O bloco de mudanças na home (padrão e Relatório Z) conferia o ranking após o adaptador
`devedoresDaExposicao` descartar linhas sem percentual do PL. Isso podia transformar
uma linha ainda presente em falsa entrada ou saída. O aceite reproduz a situação com
uma cópia em memória da amostra de setembro de 2026: retirar apenas o percentual de
Fiagro Quatro Gerações (5,0%, antes 4,8%) preservava a linha, mas o comparador antigo
classificava como saída. Não é afirmação de lacuna no relatório publicado.

A comparação valida a lista original dos dois relatórios, antes do filtro. Se uma linha
tiver percentual ausente, não finito ou negativo, o bloco retém as competências e as
fontes, informa quantas linhas por mês estão incompletas e oferece links às carteiras;
não desenha ranking, mudanças nem contagem de entradas/saídas. Um zero informado é
válido. A ausência efetiva de uma chave em um relatório completo continua podendo
ser classificada como entrada/saída da lista, não como confirmação de venda ou baixa.
A regra não recalcula percentuais pelos valores monetários nem corrige o documento.
Teste: `cd frontend && npm test`; após build, `CHROME_PATH=/caminho/chrome node scripts/comparacao-trimestral-navegador.mjs`.
