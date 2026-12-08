# Design System: De Olho no Fundo

Versão de 05/12/2026. Ordem de serviço: [briefing de design](briefing.md), seção (d) "Design System"; direção visual
em [decisoes.md](../decisoes.md#05122026--direção-visual-área-de-fundos-de-instituição-financeira). Código:
tokens no topo de [`frontend/app/site.css`](../../frontend/app/site.css), componentes em
[`frontend/app/componentes/`](../../frontend/app/componentes/), formatação e proveniência em
[`componentes/formato.mjs`](../../frontend/app/componentes/formato.mjs) (testada em `frontend/formato.test.mjs`).

Regra geral: componente e gráfico usam só `var(--…)`. Valor solto de cor, tamanho ou espaço no CSS é exceção que
precisa de comentário.

---

## 1. Tokens

### Cores

Contraste pela fórmula da WCAG 2.2 (luminância relativa), calculado em 05/12/2026. Texto pede 4,5:1 (1.4.3); borda
de controle e marca de gráfico pedem 3:1 (1.4.11).

| Token | Valor | Uso | Contraste |
|---|---|---|---|
| `--cor-fundo` | `#f4f5f7` | fundo da página | — |
| `--cor-superficie` | `#ffffff` | painéis, tabelas, campos | — |
| `--cor-superficie-2` | `#f8f9fa` | zebra de tabela, fundo do aviso | — |
| `--cor-superficie-3` | `#eef0f3` | cabeçalho e total de tabela | — |
| `--cor-rodape` | `#e9ecf0` | rodapé | — |
| `--cor-texto` | `#16191d` | texto | 17,63:1 na superfície; 16,16:1 no fundo; 14,99:1 no `--cor-marca-claro` |
| `--cor-texto-2` | `#4b5563` | rótulo, fonte, nota, data-base | 7,56:1 na superfície; 6,93:1 no fundo; 6,62:1 no cabeçalho de tabela; 6,38:1 no rodapé |
| `--cor-marca` | `#0a2d5c` | faixa, links, botão, borda do aviso, foco | 13,61:1 na superfície; 12,48:1 no fundo; 11,57:1 no `--cor-marca-claro` |
| `--cor-marca-forte` | `#071f40` | hover do botão | 16,42:1 com o texto branco |
| `--cor-marca-claro` | `#e8edf4` | hover de linha, destaque do destino da âncora | — |
| `--cor-marca-texto` | `#ffffff` | texto e foco sobre a marca | 13,61:1 |
| `--cor-marca-texto-2` | `#d7e0ec` | texto secundário sobre a marca | 10,22:1 |
| `--cor-filete` | `#d5d9df` | divisória decorativa, borda de painel | 1,42:1: só separa; **nunca borda de controle** |
| `--cor-filete-leve` | `#e7eaee` | divisória entre linhas de tabela | decorativa |
| `--cor-borda-controle` | `#767f8c` | campo, seletor, selo | 4,05:1 na superfície; 3,71:1 no fundo; 3,84:1 na zebra; 3,44:1 no hover |
| `--cor-foco` | `#0a2d5c` | contorno de foco (2 px, afastado 2 px) | 13,61:1 na superfície; na faixa da marca o foco é branco |
| `--cor-dado-1` | `#3d6ea8` | série 1 | 5,26:1 na superfície; 4,82:1 no fundo; 4,23:1 no trilho; texto dentro: `--cor-superficie` (5,26:1) |
| `--cor-dado-2` | `#e76624` | série 2 | 3,32:1 na superfície; 3,04:1 no fundo; texto dentro: `--cor-texto` (5,31:1; a superfície daria 3,32:1) |
| `--cor-neutro` | `#7a8594` | fora de foco ("sem devedor", "outros"); nunca série | 3,74:1 na superfície; 3,43:1 no fundo; texto dentro: `--cor-texto` (4,71:1) |
| `--cor-dado-fundo` | `#e3e7ec` | trilho, base de barra | decorativo (1,24:1) |
| `--hachura` | listras de 135°, texto a 28% | textura de "não detalhado" e de divergência | — |

As cores de dado são duas séries e um neutro, validados em 06/12/2026 pelo `validate_palette.js` da skill de
visualização (detalhes em [graficos.md](graficos.md#paleta)). A paleta anterior (azul, cinza e grafite como três
séries) reprovava em três checagens: o grafite fora da faixa de luminosidade, cinza e grafite sem croma (leem como
cinza, não como identidade) e azul × cinza a ΔE 11,4 em visão normal, abaixo do piso de 15. O cinza ficou como
neutro, para o que está fora do foco da pergunta, e a série 2 virou laranja. Laranja aqui é identidade de série, não
alerta: nada no site usa cor para dizer bom ou ruim. Divergência e parcela não detalhada se distinguem por **textura** (`--hachura`)
e **palavra**, nunca por cor de alerta. Sem verde/vermelho para bom/ruim. O filete `#d5d9df` usado antes como
borda de controle (1,4:1) foi trocado por `--cor-borda-controle` em campos, seletores e selos; os campos antes
usavam `#8a94a3` (3,07:1, no limite).

### Tipografia

| Token | Valor | Uso |
|---|---|---|
| `--fonte-sans` | `'IBM Plex Sans', system-ui, …` | tudo: texto, rótulos e números |
| `--fonte-mono` | `'IBM Plex Mono', ui-monospace, …` | só identificadores (nó do XML, id do documento, hash) |
| `--tam-12` | 12 px | legenda, linha de fonte, nota, cabeçalho de tabela |
| `--tam-13` | 13 px | rótulo de campo, data-base, legenda de bloco |
| `--tam-15` | 15 px | corpo e células |
| `--tam-16` | 16 px | corpo no celular |
| `--tam-17` | 17 px | h3, subtítulo do h1; valores da faixa de indicadores no celular |
| `--tam-21` | 21 px | h2; valores da faixa de indicadores |
| `--tam-24` | 24 px | h1 no celular |
| `--tam-28` | 28 px | h1 |
| `--tam-36` | 36 px | só o número-resposta da home (reservado para o cargo de Páginas) |
| `--peso-normal`, `--peso-forte`, `--peso-marca` | 400, 600, 700 | 700 só na marca |
| `--entrelinha`, `--entrelinha-titulo`, `--entrelinha-celula` | 1,5; 1,25; 1,35 | corpo, títulos, células |

Os tamanhos estão em `rem` (base 16 px), para acompanhar o zoom de texto do navegador (1.4.4).

### Espaço, grade, forma e movimento

| Token | Valor |
|---|---|
| `--esp-1` … `--esp-8` | 4, 8, 12, 16, 24, 32, 48, 64 px |
| `--largura-max` | 1180 px |
| `--margem` | 16 px (margem lateral mínima) |
| `--calha` | 24 px (16 no celular) |
| `--colunas` | 12 (4 no celular) |
| `--raio` | 2 px |
| `--linha-tabela` | 36 px densa; 44 px no celular (alvo de toque) |
| `--altura-faixa` | 48 px (44 no celular): a faixa do cabeçalho, a única coisa fixa ao rolar |
| `--largura-indice` | 11 rem: coluna do índice "Nesta página" (≥ 1100 px) |
| `--largura-pagina` | `--largura-max` + `--largura-indice` + 32 px: cabeçalho, rodapé e página com índice (`.shell-largo`) |
| `--duracao`, `--curva` | 160 ms, `ease-out` |

---

## 2. Tipografia: arquivos e algarismos

- `frontend/public/fonts/ibm-plex-sans-latin.woff2` (42,9 KB): subset gerado em 05/12/2026 a partir da fonte
  oficial (IBM/plex, release `@ibm/plex-sans-variable@0.2.0`), eixo de peso 100–700, Latin-1 + pontuação geral,
  `€`, setas `← ↑ → ↓` (a página de look-through usa `→`, que faltava no subset anterior), `−`, `≈ ≤ ≥`.
  Pré-carregada pelo `layout.jsx` (`preload` do React, `crossOrigin: anonymous`), `font-display: swap`.
- `frontend/public/fonts/ibm-plex-mono-latin-400.woff2` (12,1 KB): IBM Plex Mono 400 (release
  `@ibm/plex-mono@2.5.0`), só no `<code>`. Não é pré-carregada: o navegador baixa quando aparece um identificador.
- Origem, hashes e comandos em `frontend/public/fonts/FONTES.txt`; licença (SIL OFL 1.1) em `IBM-Plex-OFL.txt`.

**Algarismos tabulares (`tnum`).** Conferido com fontTools: nem o subset anterior nem a fonte oficial completa da
IBM Plex Sans têm a feature `tnum` (a fonte oficial tem `lnum`, `onum`, `zero`, `frac`, mas não `tnum`/`pnum`).
Não é defeito do subset: na Plex Sans os algarismos padrão **já são tabulares e de altura de caixa-alta**, 600
unidades cada nos pesos 400, 600 e 700. O CSS declara `font-variant-numeric: tabular-nums lining-nums` em toda
célula `.numero`, nos indicadores e na ficha: sem efeito na Plex, garante o alinhamento na fonte de reserva enquanto
a Plex carrega. Atenção: a vírgula muda de largura entre pesos (272 em 400, 299 em 600), então um total em 600
pode desalinhar 1 px em relação às linhas em 400 na mesma coluna.

---

## 3. Grade e layout

- **Grade:** `.grade` com `repeat(var(--colunas), minmax(0, 1fr))` e calha `--calha`; filhos com `.col-3`, `.col-4`,
  `.col-6`, `.col-8`, `.col-12`. No celular (≤ 760 px) são 4 colunas e todo `.col-*` ocupa a linha inteira; `.col-m-2`
  ocupa meia linha. O rodapé usa a grade (4 × `.col-3`).
- **Cabeçalho fixo** (`.topo`, em `navegacao.mjs`): uma faixa na cor da marca, numa linha só, com a navegação entre
  páginas; as seções da página ficam no índice "Nesta página" e as datas das bases no início do conteúdo. Padrão
  completo na seção 7.
- **Foco não encoberto (WCAG 2.4.11):** `scroll-padding-top` = faixa + 16 px, nas duas telas (só a faixa é fixa).
  Medido com Chromium em 07/12/2026 (Tab do início ao fim em `/`, `/lookthrough`, `/risco`, `/sobre` e `/en/about`,
  1366 e 375 px): nenhum foco sem contorno e nenhum coberto pela faixa; as únicas exceções são regiões de tabela
  roláveis mais altas que a tela, de que fica à vista a parte abaixo da faixa. A página não rola na horizontal em
  375 px (reflow, 1.4.10): só as tabelas rolam, dentro da própria região.
- **Rodapé institucional:** Fontes, Licença (ODbL 1.0 da CVM e OFL da tipografia), Aviso legal ("não é
  recomendação de investimento"; cota patrimonial não é preço) e Atualização (coleta mais recente).

---

## 4. Componentes

Todos são componentes de servidor (sem estado nem efeito); os de seção que já eram de cliente (`carteira`,
`posicao`, `credito`) importam os mesmos componentes.

### `LinhaDeFonte` — o padrão de proveniência

`Fonte: <documento + competência, com link> (Fundos.NET, documento <id em mono>) · Competência · Coletado em ·
Licença [· Próximo documento esperado]`. A licença sai do endereço da fonte (`licencaDaFonte`): portal da CVM →
ODbL 1.0; Fundos.NET → "documento do Fundos.NET, não redistribuído". Sem `documento`, não desenha nada.

```jsx
<LinhaDeFonte documento="Relatório Gerencial" url={relatorio.url} id={relatorio.documentoId}
  competencia="2026-10" coletadoEm={relatorio.coletadoEm} />
```

Em uso: visão geral (Informe Mensal), exposição por devedor (Relatório Gerencial), carteira (CDA), look-through
(CDA do RURA11 da competência). Para o cargo de gráficos: a mesma linha vai embaixo de toda figura.

### `PainelOrigem` — "ver origem", a microinteração-assinatura

Disclosure nativo (`<details>`/`<summary>`): funciona sem JavaScript, com Enter e Espaço, e o leitor de tela anuncia
"recolhido/expandido". Abre em 160 ms (`--duracao`, opacidade e 4 px de deslocamento); com
`prefers-reduced-motion: reduce`, abre sem animação. Campos, na ordem de conferência (`camposDaOrigem`): documento,
id no Fundos.NET, página, linha, posição no PDF (x/y em pontos), nó do XML, etapa, confiança, coleta, SHA-256;
o que falta não aparece. Identificadores em Plex Mono. Termina com "Abrir o documento na página N".

```jsx
<PainelOrigem rotulo="p. 11, linha 1" descricao="ver origem de Hohl"
  origem={{ documento: 'Relatório Gerencial', competencia: '2026-10', documentoId: 1385016, pagina: 11, linha: 1,
    retangulo: { x0, y0, x1, y1 }, coletadoEm, sha256, url }}
  extras={[{ rotulo: 'Nó do XML na CDA', valor: 'LISTA_ATIV/COTAS[9]', href: cdaUrl, mono: true }]} />
```

Em uso: coluna "Origem no relatório" da exposição por devedor (com o nó do XML, a etapa e a confiança da ligação à
CDA), coluna "Origem" da linha do tempo do devedor, coluna de origem das parcelas não detalhadas do look-through.

**Destaque do destino da âncora:** linha de tabela, `details`, `li` ou `.destino` que for o `:target` recebe
`--cor-marca-claro` que esmaece em 1 s; com movimento reduzido o destaque fica estático. Em uso: o "Sim" da
coluna de divergência leva a `#divergencia-N`, que pisca ao chegar.

### `TabelaDados` e `ColunaNumero`

Região rolável com `role="region"`, `aria-label` e `tabIndex={0}` (rolagem horizontal por teclado no celular),
`<caption>` (oculto visualmente quando um h3 já diz o mesmo; `legendaVisivel` para mostrar), `densa` para
`white-space: nowrap`. Convenções das células: `scope` em todo `th`; `className="fixa"` na primeira coluna
(fica fixa ao rolar); `className="numero"` à direita, algarismos tabulares. Unidade uma vez no cabeçalho
(`<ColunaNumero titulo="Patrimônio líquido" unidade="R$" />`) e não repetida na célula. Mesma precisão por coluna:
`casasDaColuna`/`formatarColuna` usam o maior número de casas presente, sem arredondar valor impresso (ex.: a
concentração passou de "20,17 … 100,0" para "20,17 … 100,00").

```jsx
<TabelaDados rotulo="Histórico patrimonial" legenda="Histórico patrimonial por competência do Informe Mensal">
  <thead><tr><th scope="col">Competência</th><ColunaNumero titulo="Patrimônio líquido" unidade="R$" /></tr></thead>
  <tbody>…<td className="numero">{numeroFixo(v, 2)}</td>…</tbody>
</TabelaDados>
```

Em uso: todas as tabelas do site (ficha, devedor, look-through, comparador, posição, carteira, consulta de CRA).

### `FaixaIndicadores` / `Indicador`

Faixa de extrato com rótulo, valor (21 px, 600) e, embaixo, a data do dado ("em 10/2026") e uma nota ("Não é preço
de bolsa"), ou o link do documento.

```jsx
<FaixaIndicadores itens={[{ rotulo: 'Cota patrimonial', valor: 'R$ 10,23', nota: 'Não é preço de bolsa', asOf: 'em 10/2026' }]} />
```

Em uso: visão geral e "Sua posição".

### `FichaChaveValor`

`<FichaChaveValor itens={[['CNPJ da classe', '42.479.593/0001-60'], …]} />`, duas colunas (uma no celular;
`colunas={1}` força uma). Valor ausente vira "Não informado". Em uso: ficha técnica da visão geral.

### `Selo`

Sempre uma palavra; a variante muda a moldura, não a cor de alerta: `neutro` (borda `--cor-borda-controle`),
`marca`, `ausente` (borda tracejada, texto secundário), `divergencia` (hachura). Em uso: coluna "Divergência" dos
devedores ("Sim" com hachura, "Não"), situação na linha do tempo ("Sem relatório aceito" tracejado, "Entrada",
"Saída"), tipo de evidência no look-through ("Documental", "De apoio"), "Não comparável" no comparador.

### `Aviso`

Bloco neutro: fundo `--cor-superficie-2`, borda esquerda na cor da marca; nunca amarelo, vermelho ou ícone. Estados
de vazio, erro da API, "mês sem CDA" e lacunas. `bloco` para lista ou parágrafos, `titulo` para a palavra-chave
em negrito. Em uso: todos os avisos do site (a antiga classe `.notice` continua estilizada igual, por
compatibilidade).

### `Moldura`, `Cabecalho`, `IndiceDaPagina` e `Revelar`

`<Moldura pagina="ficha" secoes={[['#panorama', 'Visão geral'], …]} asOf={[{ rotulo: 'CDA', valor: '09/2026' }]}>`.
A API é a mesma da antiga barra de âncoras: `secoes` (na ordem das seções na página) vira o índice "Nesta página";
`asOf` vira a linha "Dados: CDA 09/2026" no início do conteúdo, com a sigla em `<abbr>`. `Cabecalho`
(`app/navegacao.mjs`) e `IndiceDaPagina` (`app/componentes/IndiceDaPagina.mjs`) são escritos com `createElement`,
como os gráficos, para o teste renderizar o HTML sem JavaScript no Node (`frontend/navegacao.test.mjs`). `Revelar`
(`app/componentes/Revelar.mjs`) é o painel que abre e fecha, usado no "Mais", no "Menu" e no "Nesta página" do
celular (seção 7).

---

## 5. Movimento

160 ms `ease-out` na abertura do "ver origem" e na seta do disclosure; 1 s no esmaecimento do destino da âncora
(exceção prevista no briefing). Nada anima sozinho. `prefers-reduced-motion: reduce` zera animações e transições
e troca a rolagem suave por instantânea.

## 6. Páginas (entregue em 05/12/2026)

Feito: número-resposta com `--tam-36` (`.num-resposta`) em cada pergunta da home; narrativa na ordem do briefing, com a
ficha técnica num `details` em "De onde vem cada número?"; favicon (`app/icon.svg` e `app/favicon.ico`, mesmo
desenho: três barras ordenadas na cor da marca); Open Graph e Twitter por página; 404; `/sobre` e `/en/about`.
Mudanças no sistema:

- **Cabeçalho no celular** (substituído em 07/12/2026 pelo cabeçalho único da seção 7). A faixa deixou de ser fixa abaixo de 760 px e quebra em duas linhas (marca; navegação),
  para "Comparador" e "Sobre" não serem cortados; só a barra de âncoras fica fixa (`.ancoras` agora é irmã do
  `<header>`, com `position: sticky` própria). O `scroll-padding-top` no celular passou a contar só a barra.
- **Tabela de devedores.** Ordem: devedor, valor, % do PL, % do PL por trimestre (sparkline), origem no relatório,
  divergência, securitizadora/emissor, setor, região, garantia. A origem entra na primeira tela do computador (1366 px).
- **Figuras** ficam com no máximo 760 px de largura dentro das seções (`.secao .gf`), para o texto do SVG não crescer
  além do corpo.
- Classes novas: `.pergunta` (48 px entre blocos da narrativa; 24 no celular), `.resposta`, `.num-resposta`, `.mais`,
  `.lista-metodo`, `.lista-case`, `.texto-case`, `td.spark`.

## 7. Navegação (07/12/2026)

Antes havia dois cabeçalhos empilhados com o mesmo peso: a faixa da marca com nove páginas (três linhas e 135 px no
celular) e, embaixo, a barra de âncoras da página em negrito, com as datas das bases espremidas à direita. Itens se
repetiam com sentidos diferentes ("Devedores" e "Divergências" eram página e seção), e o celular gastava 176 px antes
do conteúdo. Direção escolhida pelo dono: **um menu + índice lateral**.

**Faixa do site (`Cabecalho`, `app/navegacao.mjs`).** Uma linha, fixa ao rolar, 48 px (44 no celular).

| Onde | O quê |
|---|---|
| Computador (> 760 px) | marca · Ficha (do RURA11, ≥ 1000 px) · Devedores · Carteira · Companhias · Mais ▾ · … · Minha lista (à direita) |
| "Mais" | Divergências · Look-through · Comparador · Sobre |
| Celular (≤ 760 px) | marca · botão "Menu" (ícone de três linhas), que abre as nove páginas numa lista sob a faixa |
| Inglês (`/en/about`) | quatro páginas, sem "More"; "Menu" no celular |

Critério da divisão: as principais respondem às perguntas de primeira visita (o fundo, a quem ele empresta, o que ele
declara ter, as companhias devedoras). Em "Mais" ficam os aprofundamentos de uma pergunta que a ficha já responde em
resumo (Divergências e Look-through são seções da ficha abertas em página própria), a comparação com outros Fiagros e
o "Sobre". "Minha lista" é da pessoa, não do fundo: fica separada, à direita. Quando a página atual está em "Mais", o
botão ganha o mesmo sublinhado do item atual.

**Índice "Nesta página" (`IndiceDaPagina`).** As seções saem do topo.

- ≥ 1100 px: coluna à esquerda (`--largura-indice`), fixa abaixo da faixa ao rolar (`position: sticky`, sem cobrir o
  conteúdo, que fica na coluna ao lado), texto de 13 px em `--cor-texto-2`, filete à esquerda; a seção em leitura fica
  em `--cor-marca`, 600, com o filete da marca e `aria-current="location"`. A seção em leitura é a última cujo topo
  passou da linha de leitura (um terço da janela abaixo da faixa), calculada com `IntersectionObserver`.
- < 1100 px: botão "Nesta página ▾" no início do conteúdo (borda `--cor-borda-controle`, 36 px), que abre a lista e
  empurra o conteúdo; alvos de 44 px.

**Datas das bases.** "Dados: Informe 10/2026 · CDA 09/2026" no início do conteúdo (`.datas-pagina`, 13 px,
`--cor-texto-2`, só a data em `--cor-texto` 600): no computador, à direita, na linha do sobretítulo; no celular, uma
linha acima dele. A home não usa: as três datas já estão ao lado do título, com o nome de cada documento.

**Sem JavaScript e acessibilidade (`Revelar`).**

- O HTML do servidor traz `<details>`/`<summary>` para "Mais", "Menu" e "Nesta página": abrem e fecham sem
  JavaScript, com Enter e Espaço, e o leitor de tela anuncia o estado. O índice lateral é uma lista de links; só a
  marcação da seção atual depende de JavaScript.
- Depois da hidratação, o `<summary>` vira `<button aria-expanded aria-controls>` e o painel ganha `hidden`. Escape
  fecha e devolve o foco ao botão; clicar num link do painel fecha. "Mais" e "Menu" também fecham com clique ou foco
  fora deles; "Nesta página" (que empurra o conteúdo) não fecha sozinho, para a página não pular durante a leitura.
- As versões de computador e de celular estão as duas no HTML; o CSS mostra uma (a outra fica com `display: none`,
  fora da ordem de Tab e da árvore de acessibilidade). `aria-current="page"` no item atual das duas.
- "Pular para o conteúdo" leva ao `<main>`, depois do índice. Foco branco sobre a faixa (contorno sem afastamento,
  para caber nos 48 px) e na cor da marca dentro dos painéis brancos.
- Seta e ícone de menu são desenhados com borda (não com caractere fora do subset da Plex nem com fundo), para
  aparecerem também em cores forçadas.

Medidas antes e depois na seção 7 de [ROTEIRO-leitura.md](../ROTEIRO-leitura.md#7-cabeçalho-único-e-índice-nesta-página-resultado-07122026).
