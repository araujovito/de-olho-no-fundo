# Gráficos

Componentes de gráfico do site, em `frontend/app/graficos/`. Seguem a seção "Visualização de dados" do
[briefing](briefing.md) e as regras do produto ([ROTEIRO, seção 7](../ROTEIRO.md#7-regras-do-produto-o-po-cobra)).
Este documento diz, para cada gráfico, a pergunta que ele responde, de onde vêm os dados, as regras que ele cumpre, as
props e um exemplo de uso.

## Como são feitos

- **SVG gerado no servidor.** São React Server Components escritos em `.mjs` com `createElement`, sem JSX, para os testes
  rodarem com `node --test`. Não há biblioteca de gráficos e não há JS no cliente: nenhum componente usa estado, efeito
  ou `'use client'`.
- **Duas versões em cada figura.** Uma larga (viewBox de 720) e uma compacta (340), trocadas por *container query*
  quando a figura fica com menos de 560 px. A troca depende da largura do contêiner, não da tela: o mesmo gráfico numa
  coluna estreita do desktop também usa a versão compacta. A versão escondida fica com `display: none` e sai da árvore
  de acessibilidade. O `<svg>` leva `width` e `height`, então a página não salta (CLS) quando ele carrega.
- **Cor, fonte e tamanho só por variável CSS do [design system](sistema.md).** As variáveis são `--cor-superficie`,
  `--cor-texto`, `--cor-texto-2`, `--cor-filete`, `--cor-dado-1`, `--cor-dado-2`, `--cor-dado-3`, `--cor-dado-fundo`,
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
- **Paleta (valores de `site.css`).** `--cor-dado-1` é o azul médio da série principal, `--cor-dado-2` o cinza de
  "outros" e `--cor-dado-3` a ardósia escura. O validador de paleta da skill de visualização reprova dado-1 ao lado de
  dado-2: a distância em visão normal é 11,4 (ΔE OKLab × 100), abaixo do piso de 15, e o contraste entre os dois é
  1,40:1. Por isso esses dois nunca ficam lado a lado sem vão e rótulo, e a barra do PL ordena as partes para não
  encostá-los. Os pares vizinhos usados passam:
  - dado-1 com dado-3: 22,5 em visão normal, 21,7 em deuteranopia;
  - dado-3 com dado-2.

  Vão entre segmentos, anel de pontos e halo de texto usam `--cor-superficie`. O texto dentro de um segmento usa a
  tinta com contraste de 4,5:1:
  - `--cor-superficie` sobre dado-1 (5,26:1) e sobre dado-3 (12,59:1);
  - `--cor-texto` sobre dado-2.

  O fundo do não detalhado (`--cor-dado-fundo`) tem 1,24:1. Quem o identifica é a hachura em `--cor-texto-2` e o
  rótulo.

## Arquivos

| Arquivo | O que tem |
|---|---|
| `base.mjs` | formatação, escala linear, ticks redondos, escala comum, largura estimada de texto, afastamento de rótulos, trechos e lacunas, caminho em degraus, barra 100% (maior resto) |
| `figura.mjs` | `Figura` (as duas versões, title/desc, tabela, nota e fonte), `Tabela`, `Hachura`, `Texto`, caminhos de barra e coluna com a ponta arredondada |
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
| Indireta, só até o emissor | dado-3 |
| Direta, sem devedor | dado-2 |
| Não detalhada | hachura |

**Regras:**
- Painel A em R$ milhões, uma barra por parte e todas do zero, na competência `destaque` (padrão: a última). Painel B
  em % do PL, uma barra 100% por competência.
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
- Quem entrou ou saiu tem só o ponto do lado em que existe, com um traço curto e cor `--cor-dado-3`. Não há linha até
  zero.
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
- Dumbbell: relatório em círculo (`--cor-dado-3`), CDA em quadrado vazado (`--cor-dado-1`), ligados por um traço. O
  quadrado é desenhado primeiro e o círculo por cima, para os dois continuarem visíveis quando os valores quase
  coincidem.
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
- A coluna é o % do PL rastreável: crédito (`--cor-dado-3`) embaixo e cotas (`--cor-dado-1`) em cima, com vão. As cotas são a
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

As amostras saíram de uma base local carregada pelos scripts de importação em 05/12/2026 e foram recortadas aos campos
que os gráficos usam. Posição com prazo de confidencialidade não aparece nelas: a API já não a identifica (fica
agregada no não detalhado, V9) e o recorte nem guarda o não detalhado por motivo. Para renovar as amostras, suba o
Compose, rode as importações do README e salve as mesmas rotas.
