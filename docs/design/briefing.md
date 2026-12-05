# Briefing de design: De Olho no Fundo

Pesquisa feita em 05/12/2026 (páginas lidas na data; links abaixo). Ponto de partida: a direção visual de
[`decisoes.md`](../decisoes.md#05122026--direção-visual-área-de-fundos-de-instituição-financeira) ("área de fundos de
instituição financeira") e as regras do produto ([ROTEIRO, seção 7](../ROTEIRO.md#7-regras-do-produto-o-po-cobra)).
Este briefing não muda essas regras; ele as usa como conceito e dá metas para os cargos de Design System,
Visualização de dados, Páginas, Movimento e Acessibilidade/desempenho.

---

## (a) Tese de design

1. **Cada número tem endereço.** O site é uma ficha de fundo no formato que bancos e gestoras já usam (faixa de
   indicadores, ficha técnica, tabelas densas), com uma diferença: todo valor leva à página, à linha e à data do
   documento oficial de onde saiu.
2. **O desenho é o de um extrato conferível, não o de uma vitrine.** A hierarquia vem de tamanho, peso e alinhamento;
   a cor fica para a marca e para os dados. Nada no visual é mais alto que o número.
3. **Neutralidade é decisão de design.** Concentração é soma, não nota; divergência entre documentos aparece como
   dois valores lado a lado, com a fonte de cada um, sem vermelho e sem ícone de alerta. Cota patrimonial é
   rotulada como tal e não há preço de bolsa.
4. **O atraso do dado é visível.** A CDA é trimestral: a competência acompanha cada bloco, e o que não foi
   divulgado ou não foi possível detalhar ocupa espaço no gráfico, com nome e motivo, em vez de sumir.
5. **Em 30 segundos, no celular:** quem deve ao fundo, quanto do patrimônio está com os maiores, o que mudou desde o
   trimestre anterior e onde a gestora e a CDA não dizem a mesma coisa.

O texto da página de case usa estas cinco frases, nesta ordem.

---

## (b) Referências e o que levar de cada uma

Inspiração de estrutura e de regra, nunca cópia de marca, logotipo, nome, paleta proprietária ou layout idêntico.

### Fichas de fundo e páginas de produto financeiro

**1. iShares, página de produto do IVV** — https://www.ishares.com/us/products/239726/ishares-core-sp-500-etf
- Levar: bloco de título com código + nome + classe; métricas em pares rótulo/valor **com a data "as of" em cada
  métrica** (a página mistura datas diferentes e mostra cada uma); barra de âncoras (Key Facts, Holdings,
  Performance, Distributions, Fees, Documents) que salta para seções da mesma página; "Key Facts" em duas colunas
  chave-valor; tabela de exposição com alternância gráfico/tabela; CSV dos holdings ao lado da tabela; fonte
  nomeada junto ao dado (Morningstar, índice, fornecedor de preço).
- Não serve: nota Morningstar/medalha (viola a regra de neutralidade), "Buy", preço de fechamento, prêmio/desconto
  sobre o NAV (exige preço da B3), cartões de "outros fundos", blocos promocionais.

**2. Lâmina de informações básicas (CVM 175, Anexo I, Suplemento B) e layout-modelo da ANBIMA** —
https://conteudo.cvm.gov.br/cvm_institucional/export/sites/cvm/legislacao/resolucoes/anexos/100/resol175consolid.pdf
- Levar: a ordem dos blocos e o vocabulário regulatório exato do documento que o investidor brasileiro já recebe.
  A lista de campos não foi lida nesta pesquisa: conferir no Suplemento B e no Ofício-Circular nº 3/2024/CVM/SIN
  antes de usar. É a referência de "cara de instituição" que o avaliador da ANBIMA vai reconhecer.
- Não serve: o formato de documento impresso (PDF de duas páginas); a lâmina não tem proveniência por número.

### Publicações de dados de instituições públicas

**3. Federal Reserve, FEDS Note "U.S. Private Credit Vehicles" (nov/2026)** —
https://www.federalreserve.gov/econres/notes/feds-notes/u-s-private-credit-vehicles-institutional-structure-and-aggregate-balance-sheets-20261109.htm
- Levar: figura numerada e titulada; **Painel A em nível (R$) e Painel B em participação (barras somando 100%)**
  para a mesma decomposição; notas abaixo do gráfico dizendo frequência, amostra, exclusões e o que foi imputado;
  linha "Source:" em toda figura; versão acessível em texto para cada figura com link de volta. O assunto
  (veículos de crédito privado, exposição indireta) é o mesmo do look-through do RURA11.
- Não serve: o tom de working paper e as legendas separadas do gráfico (rotular direto nas barras é melhor no
  celular).

**4. Federal Reserve, Distributional Financial Accounts** — https://www.federalreserve.gov/releases/z1/dataviz/dfa/index.html
- Levar: "Accessible Version" em tabela para cada visualização; CSV completo e código público para baixar;
  metodologia em três passos explicada na própria página; data de última atualização visível.
- Não serve: navegação em abas que esconde o gráfico atrás de cliques; seletores de grupo demais para o celular.

**5. Our World in Data, página de gráfico (grapher)** — https://ourworldindata.org/grapher/gdp-per-capita-worldbank
- Levar: o padrão de proveniência mais completo encontrado: sob o gráfico, **Fonte, Última atualização, Próxima
  atualização prevista, Período, Unidade**; "o que você precisa saber sobre este indicador"; seção "Fontes e
  processamento"; "Como citar"; "Baixar dados exibidos" e "Baixar dados completos"; nota de licença separando o
  que é de terceiros. Aqui isso vira: Fonte (documento e id no Fundos.NET), Competência, Coletado em, Próximo
  documento esperado, Licença (ODbL da CVM).
- Não serve: o volume de blocos editoriais por página; mapas; licença CC BY (o site é limitado pela licença das
  fontes, não pela dele).

**6. U.S. Treasury Fiscal Data / "Your Guide to America's Finances"** — https://fiscaldata.treasury.gov/
- Levar: perguntas como títulos de seção ("Quanto o governo arrecadou este ano?") que viram a narrativa da home
  ("Quem deve ao fundo?", "O que mudou desde 06/2026?", "Onde as fontes divergem?"); cada pergunta com uma
  resposta numérica e um link para o detalhe.
- Não serve: ícones decorativos nos cards de recurso ("Machine-Readable Data" etc.) e cartões com placeholder.

### Design de informação

**7. FT Visual Vocabulary** — https://github.com/Financial-Times/chart-doctor/tree/main/visual-vocabulary
- Levar: escolher o gráfico pela relação (ranking, parte-todo, mudança no tempo, desvio). Para este produto:
  barra ordenada (ranking de devedores), barra proporcional empilhada (parte-todo do PL), slope (mudança entre dois
  trimestres), linha/coluna (série). O próprio vocabulário registra os limites de pizza e rosca ("segment sizes are
  hard to compare").
- Não serve: o pôster e os templates são © Financial Times; usar o método, não o material.

**8. Tabelas: GOV.UK Design System, Matt Ström ("Design better data tables"), A List Apart (Richard Rutter)** —
https://design-system.service.gov.uk/components/table/ · https://mattstromawn.com/writing/tables/ ·
https://alistapart.com/article/web-typography-tables/
- Levar: números à direita e texto à esquerda, cabeçalho alinhado como o dado ("Headers are aligned with their
  data"), nunca centralizar; algarismos tabulares e de altura de caixa-alta; mesma precisão em toda a coluna
  (alinhamento pela vírgula quando as casas variam); unidade uma vez no cabeçalho; `<caption>` e `scope`; filetes
  horizontais leves; fundo só para separar domínios (total, subtotal); tabela monocromática.
- Não serve: o GOV.UK como identidade (é de governo, não de instituição financeira).

**9. Tufte, sparklines** — https://www.edwardtufte.com/notebook/sparkline-theory-and-practice-edward-tufte/
- Levar: gráfico do tamanho de uma palavra ("data-intense, design-simple, word-sized") dentro da tabela de
  devedores (%PL nos últimos trimestres), sem moldura nem fundo; faixa sombreada opcional para o intervalo.
- Não serve: sparkline sem eixo comum entre linhas quando o leitor vai compará-las (usar escala fixa da coluna).

**10. ONS Service Manual, "Showing uncertainty in charts"** —
https://service-manual.ons.gov.uk/data-visualisation/guidance/showing-uncertainty-in-charts
- Levar: mostrar a incerteza só quando ela muda a leitura; faixa sombreada ou ponto com intervalo, não barra de
  erro; linguagem simples na anotação; dados completos no arquivo baixável. Aqui a "incerteza" é de outro tipo
  (fonte não detalhada, ligação de confiança média, mês sem CDA): mesma regra, mostrar onde muda a leitura,
  com palavra e textura, sem alarme.
- Não serve: o vocabulário estatístico (intervalo de confiança) — o site não estima nada.

### Premiados de finanças (o que o júri vem premiando)

**11. Webby, categoria Financial Services & Banking** —
https://winners.webbyawards.com/winners/websites-and-mobile-sites/general-desktop-mobile-sites/financial-services-banking
- 2026: Webby e People's Voice para Cash App Brand Guidelines; indicados Cleo AI, Keytom, MetaMask, Up. 2025:
  Webby para Reown; People's Voice para Lighthouse Credit Union (lighthousecu.org, agência Anchour). 2024: Webby
  para Runway; People's Voice para "Taking the Journey To Net Zero" (Bloomberg Media).
- Levar: a categoria inclui explicitamente "financial news" e "investor relations"; peças de dados (Bloomberg
  Media) já ganharam. É a categoria em que o site concorre com mais chance.
- Não serve: o padrão de marketing de fintech (hero com produto flutuando, cartões).

**12. Awwwards, sites de finanças com SOTD** — BlueYard Capital (SOTD 22/05/2025, 7,61; Design 7,56, Usabilidade
7,39, Criatividade 8,15, Conteúdo 7,39; Acessibilidade no Dev Award 6,80) https://www.awwwards.com/sites/blueyard-capital ·
Wealthsimple (SOTD 10/03/2017, 7,28; Usabilidade 6,88) https://www.awwwards.com/sites/wealthsimple-com
- Levar: as notas por critério mostram onde os premiados perdem ponto: **usabilidade e acessibilidade**. É onde um
  site de dados denso pode pontuar acima da média.
- Não serve: o que levou BlueYard ao SOTD (tags "Experimental", "3D", "WebGL Fluid Mouse Interaction", orbe WebGL)
  contradiz a direção institucional. Fato a registrar: a Awwwards premia com frequência sites experimentais; este
  site disputa ali pela Menção Honrosa (nota ≥ 6,5) e pelo Developer Award, não pelo SOTD por espetáculo.

Não lidos nesta pesquisa (bloqueados ou pagos): Bloomberg Graphics, FT Graphics, Reuters Graphics (acesso
automatizado recusado em 05/12/2026), terminal Bloomberg. Ficam citados como referência de tom (anotação direta no
gráfico, título que diz a conclusão), sem afirmação sobre páginas específicas.

---

## (c) Critérios dos prêmios e como o site pontua

| Prêmio | Critérios oficiais | Fonte | Onde o site pontua | Onde perde |
|---|---|---|---|---|
| **Awwwards** | Design 40%, Usabilidade 30%, Criatividade 20%, Conteúdo 10%; no mínimo 18 jurados, as 3 notas mais distantes da média descartadas; Menção Honrosa com nota ≥ 6,5; Developer Award para SOTD com nota do júri de devs > 7 (WPO, responsivo, semântica/SEO, markup, animação, acessibilidade) | https://www.awwwards.com/about-evaluation/ | Usabilidade (30%): tabelas legíveis no celular, navegação por âncora, foco visível; Conteúdo: dado real e proveniência; Dev: semântica, acessibilidade, desempenho | Criatividade (20%): o júri associa criatividade a experimento visual. Resposta: a interação "ver origem" (seção d) e o gráfico de look-through como assinatura |
| **Webby** (Websites, Financial Services & Banking) | Conteúdo ("engaging, relevant, and appropriate for the audience"), Estrutura e Navegação ("consistent, intuitive, and transparent"), Design Visual (inclui acessibilidade), Funcionalidade (velocidade, links, multiplataforma), Interatividade ("participate, not spectate"), Experiência geral | https://www.webbyawards.com/judging-criteria/ | Conteúdo, estrutura, funcionalidade; interatividade pela consulta por competência, "ver origem" e "Sua posição" | Interatividade se tudo for leitura passiva |
| **CSS Design Awards** | UI, UX e Inovação. A CSSDA não publica pesos na página oficial consultada; limiares (WOTD > 8,0; Special Kudos 6,0–7,99) só em fontes de terceiros, não verificados | https://www.cssdesignawards.com/judges | UX | Inovação, pelo mesmo motivo da Criatividade na Awwwards |
| **The FWA** | Critério oficial não localizado; fontes de terceiros divergem (inovação, design, criatividade, conteúdo, UX). FWA historicamente premia experimentação | https://en.wikipedia.org/wiki/TheFWA | — | Baixa aderência; não priorizar |
| **Information is Beautiful Awards** (Data Visualization Society) | Peças baseadas em dados com componente visual; categoria relevante: **Business Analytics** (2024). Critérios de 2014: apropriado, atinge o objetivo, original, belo (não há versão atual publicada) | https://www.informationisbeautifulawards.com/awards/2024 | O gráfico de look-through (PL inteiro decomposto, com o não detalhado nomeado) e o livro de divergências como peças isoladas | Precisa de uma peça visual autônoma, não só a ficha |
| **Malofiej / SND** | Critérios não lidos (site oficial sem conteúdo acessível em 05/12/2026). Premiam jornalismo visual de veículos | https://www.malofiejgraphics.com/ | Só se o achado do comparador (rastreabilidade dos Fiagros) virar matéria publicada por um veículo | Não é aplicável a portfólio pessoal sem publicação |

Ordem sugerida de inscrição: Webby (Financial Services & Banking) e IIBA (Business Analytics) primeiro; Awwwards
para Menção Honrosa e Developer Award; CSSDA em seguida; FWA e Malofiej fora até haver motivo.

---

## (d) Diretrizes por cargo

### Design System

**Tipografia** (fontes livres, OFL):
- **IBM Plex Sans** (já no projeto, `frontend/public/fonts`, licença em `IBM-Plex-OFL.txt`) para tudo: texto,
  rótulos e números. Números com `font-variant-numeric: tabular-nums lining-nums` em tabelas, indicadores e eixos.
  Conferir que o subset `latin` manteve as features `tnum`/`lnum` (abrir o woff2 com fontTools; não foi conferido
  nesta pesquisa).
- **IBM Plex Mono** (OFL) só para identificadores que o leitor copia ou confere caractere a caractere: nó do XML
  da CDA, id do documento no Fundos.NET, hash SHA-256. Nunca para rótulos ou títulos (a versão anterior fez isso e
  ficou com cara de apresentação, conforme `decisoes.md`).
- **IBM Plex Sans Condensed** (OFL) opcional, só no cabeçalho de tabelas largas no celular.
- Sem segunda família de display, sem serifada de título, sem itálico enfático em palavra de título.

**Escala** (px, razão ~1,2; mobile entre parênteses quando muda):
12 (legenda, fonte, nota) · 13 (rótulo de tabela, data-base) · 15 (corpo e células; 16 no celular) · 17 (h3,
subtítulo) · 21 (h2; valores da faixa de indicadores) · 28 (h1; 24 no celular) · 36 (só no número-resposta da
home, ex.: "20,2% do PL"). Pesos: 400 e 600; 700 só na marca. Entrelinha 1,5 no corpo, 1,25 em títulos, 1,35 em
células.

**Grade e espaçamento**:
- Largura máxima 1180 px (atual); 12 colunas, calha 24 px; celular 4 colunas, margem 16 px.
- Espaço em múltiplos de 4: 4, 8, 12, 16, 24, 32, 48, 64. Entre seções 16 (painéis) ou 48 (narrativa da home).
- Alturas de linha de tabela: 36 px (densa) e 44 px (toque, celular).

**Cores** (contrastes medidos com a fórmula WCAG em 05/12/2026):

| Token | Valor | Uso | Contraste |
|---|---|---|---|
| `--ink` | `#16191d` | texto | 17,6:1 no branco; 16,2:1 no `#f4f5f7` |
| `--muted` | `#4b5563` | rótulo, fonte, nota | 7,6:1 no branco; 6,9:1 no fundo |
| `--brand` | `#0a2d5c` | faixa, links, série principal | 13,6:1 no branco; 11,6:1 no `#e8edf4` |
| `--dado-2` (proposto) | `#3d6ea8` | segunda série, indireta detalhada | 5,3:1 |
| `--dado-3` (proposto) | `#7a8594` | não detalhado, outros | 3,7:1 (≥ 3:1 para objeto gráfico, WCAG 1.4.11) |
| `--line` | `#d5d9df` | filete decorativo | 1,4:1: serve só para separar; **borda de campo de formulário e de controle precisa de ≥ 3:1** (usar `--muted` ou `#767f8c`, 4,1:1) |

Sem verde/vermelho para "bom/ruim". Divergência e "não detalhado" se distinguem por **textura** (hachura) e
**palavra**, não por cor de alerta. Modo escuro fora do escopo até a versão clara estar fechada.

**Componentes** (catálogo mínimo, cada um com estado vazio, carregando, erro e "sem dado divulgado"):
cabeçalho fixo com faixa institucional; navegação por âncora; faixa de indicadores; ficha técnica chave-valor;
tabela densa (primeira coluna fixa no celular, cabeçalho fixo, total separado por fundo); selo com palavra;
**linha de fonte** (Fonte · Competência · Coletado em · link do documento); **painel "ver origem"** (documento, id,
página, linha, posição x/y, nó XML, etapa, confiança, hash); aviso (borda esquerda na cor da marca, nunca amarelo);
seletor de competência; `details` para listas longas; rodapé com fontes, ODbL e aviso legal.

### Visualização de dados

| Pergunta | Gráfico | Onde |
|---|---|---|
| Como o PL se divide? | **Uma barra horizontal 100%**: direta, indireta detalhada, indireta não detalhada (hachura), caixa/outros; rótulos diretos com % e R$ | Home (topo) e `/lookthrough` |
| Quem deve mais? | **Barras horizontais ordenadas** (top 10, %PL), linha de referência na soma acumulada do top 5 | Home e seção Devedores |
| Quanto está concentrado? | Frase com número ("Os 5 maiores devedores somam 20,2% do PL") + curva acumulada em degraus (opcional, tela larga) | Home |
| O que mudou? | **Slope** entre dois trimestres para os maiores, com entradas e saídas rotuladas; na tabela, **sparkline** de %PL por linha com escala comum | Home e tabela de devedores |
| Onde as fontes divergem? | **Dumbbell** (dois pontos ligados: relatório × CDA) por devedor, com a diferença em R$ e % escrita; sem cor de alerta | Home (top 5 divergências) e livro de divergências |
| Como um devedor evoluiu? | Linha em degraus de %PL por mês; **mês sem relatório aceito quebra a linha** e leva rótulo, nunca vira zero | `/devedor/{chave}` |
| Quanto cada Fiagro é rastreável? | **Small multiples** (um por fundo), mesma escala, mesmo eixo de tempo | `/comparador` |

Regras:
- Barra começa no zero; escalas iguais entre small multiples; sem eixo duplo; sem pizza, rosca, 3D, gauge ou
  "termômetro de risco".
- Rótulo direto no dado no lugar de legenda sempre que couber.
- Título diz o que o gráfico mostra, sem adjetivo ("5 maiores devedores: 20,2% do PL em 10/2026").
- **Linha de fonte embaixo de todo gráfico**, no mesmo formato da tabela; cada marca do gráfico leva ao documento
  como o número da tabela.
- Toda figura tem a tabela equivalente (ou é a própria tabela com gráfico embutido) e texto alternativo com os
  valores principais.
- SVG gerado no servidor, sem biblioteca de gráficos no navegador para os estáticos.
- Divergência: os dois valores, a fonte de cada um, a diferença; o texto não diz qual está certo.

### Páginas

**Home: narrativa de 30 segundos (ordem de leitura, igual no celular):**
1. Identificação: RURA11, nome, classe, "Carteira de 09/2026 (CDA trimestral) · Relatório de 10/2026".
2. Faixa de indicadores: PL, cota patrimonial ("não é preço de bolsa"), cotistas, competência.
3. **Quem deve ao fundo?** Resposta numérica + barras ordenadas do top 5 (top 10 em tela larga) + link "todos os
   57 devedores".
4. **Quanto está com os maiores?** Frase de concentração + barra 100% do PL (direta/indireta/não detalhada).
5. **O que mudou desde o trimestre anterior?** Entradas, saídas e as maiores variações em %PL (slope).
6. **Onde as fontes divergem?** Contagem por tipo + os maiores casos em dumbbell, com link para o livro.
7. **De onde vem cada número:** documentos usados, datas de entrega e coleta, licença.
Depois: seções completas (tabelas) e "Sua posição".

Hierarquia: uma pergunta por bloco, resposta em número antes do gráfico, gráfico antes da tabela, tabela antes da
nota metodológica. No celular, o bloco 3 tem de aparecer na primeira ou segunda rolagem (hoje está depois da ficha
técnica inteira: mover a ficha técnica para depois do bloco 6 ou para um `details`).

**Página de case** (`/sobre`, exigida pela submissão): problema, as cinco frases da tese, três capturas anotadas,
decisões (por que sem preço, por que sem nota, por que sem vermelho), pilha técnica, fontes e licenças, créditos.
Em português, com versão em inglês para júri internacional.

### Movimento e microinteração

- Duração 120–200 ms, curva `ease-out`; nada acima de 300 ms. Só em resposta a ação do usuário.
- Interações permitidas: foco e hover em linha de tabela; abrir/fechar `details`; **destaque breve da linha de
  destino** quando se chega por âncora (`:target`, fundo `--brand-claro` que esmaece em 1 s); abertura do painel
  "ver origem"; troca de competência sem salto de layout.
- **Assinatura do site:** "ver origem" em qualquer número (clique, Enter ou toque) abre um painel com o trecho do
  documento: id, página, linha, posição, nó XML, etapa, confiança, coleta. É a interação que o júri de
  Criatividade/Inovação vai lembrar e é a tese em forma de componente.
- Proibido: revelar seções ao rolar, contagem animada de números, parallax, cursor customizado, carrossel,
  animação em carregamento.
- `@media (prefers-reduced-motion: reduce)`: zerar transições e o esmaecimento do `:target` (o destaque fica
  estático); `scroll-behavior: auto`.

### Acessibilidade e desempenho (metas numéricas)

- **WCAG 2.2 AA** inteiro, com atenção a: 1.4.3 (texto 4,5:1), 1.4.11 (bordas de controle e marcas de gráfico
  3:1), 1.4.10 (reflow em 320 px; tabelas de dados podem rolar na horizontal), 1.4.4 (zoom 200%), **2.4.11 foco
  não encoberto** (o cabeçalho fixo não pode cobrir o foco: manter `scroll-padding-top`), **2.5.8 alvo mínimo
  24×24 px** (links de valor dentro da tabela no celular), 2.4.7 foco visível, 1.3.1 (`caption`, `th scope`).
  Fonte: https://www.w3.org/WAI/standards-guidelines/wcag/new-in-22/
- Leitor de tela: cada gráfico com tabela equivalente; selos lidos como texto; o painel "ver origem" como
  `dialog` com foco preso e retorno ao gatilho.
- **Core Web Vitals no p75, celular** (limites "good" de https://web.dev/articles/vitals: LCP ≤ 2,5 s, INP ≤ 200 ms,
  CLS ≤ 0,1). Metas do projeto: **LCP ≤ 1,8 s, INP ≤ 100 ms, CLS ≤ 0,02**.
- **Lighthouse (celular, throttling padrão): Performance ≥ 95, Acessibilidade 100, Boas práticas 100, SEO 100.**
- Orçamento: JS no cliente ≤ 70 KB gzip na home; uma fonte variável pré-carregada (+ Plex Mono só onde houver
  identificador); HTML da home ≤ 100 KB gzip; zero erros no console; axe sem violações.
- Conferir no CI (Lighthouse CI + axe) para a meta não regredir.

---

## (e) O que evitar

Sinais de "cara de IA/template" citados em guias de 2025–2026 (ex.: https://capitalandcompute.net/blog/fix-ai-slop-design/):
- gradiente roxo-azul, texto com gradiente, glassmorphism (`backdrop-filter`), brilho, neon sobre fundo quase preto;
- hero centralizado com selo em pílula, dois botões, faixa de logos e três cartões de recurso;
- cartões idênticos com sombra e raio grande, cartão dentro de cartão, bento grid sem relação com o conteúdo;
- ícone acima de cada título, emoji, ilustração 3D, mockup flutuando;
- a mesma animação de entrada em todas as seções, contagem animada de números, easing com quique;
- texto de marketing ("Descubra", "Comece agora", "Transforme"), número sem fonte;
- a "segunda onda" que aparece quando se proíbe a primeira: creme + serifa + terracota; rótulo em caixa-alta com
  espaçamento largo acima de tudo; monoespaçada como enfeite; numeração 01/02/03 em conteúdo que não é sequência;
  uma palavra do título em itálico ou cor.

Do próprio produto (regras do ROTEIRO, seção 7, e `decisoes.md`):
- nota, semáforo, estrela, medalha ou qualquer escala de risco própria; vermelho/verde para devedor ou divergência;
- preço de bolsa, variação de preço, ágio/deságio, retorno total; cota patrimonial chamada de "preço" ou "valor da
  cota" sem o adjetivo;
- carteira trimestral apresentada como a de hoje; dado ausente desenhado como zero;
- divergência redigida como erro de uma das partes; securitizadora apresentada como devedora;
- marca, logotipo, nome ou paleta de banco, gestora, ANBIMA, CVM ou B3 copiados.

---

## (f) Checklist de submissão

- [ ] Site em produção, URL estável, HTTPS, sem senha, dados reais da API (não a amostra).
- [ ] Página de case `/sobre` (PT e EN) com tese, decisões, capturas anotadas, créditos, fontes e licenças (ODbL
  da CVM; OFL das fontes).
- [ ] Capturas: computador 1440×900 e celular 390×844 de home, devedor, look-through, divergências, comparador;
  uma captura do painel "ver origem" aberto; um vídeo de 30–45 s no celular respondendo às quatro perguntas.
- [ ] Imagem de compartilhamento (Open Graph 1200×630), favicon, título e descrição por página.
- [ ] Estados desenhados: vazio, carregando, erro da API, competência sem CDA, dado não divulgado; página 404.
- [ ] Consistência: mesmo formato de número (pt-BR, vírgula, R$ e % com a mesma precisão por coluna), mesma linha
  de fonte, mesmos selos em todas as páginas.
- [ ] Lighthouse e Core Web Vitals nas metas acima, com relatório salvo; axe sem violações; teste com teclado e
  com leitor de tela (NVDA ou Orca) registrado.
- [ ] Nenhum texto provisório, nenhum número sem fonte, nenhum erro no console.
- [ ] Para a IIBA: peça visual autônoma (gráfico do look-through ou do comparador) com título, fonte e uma frase de
  contexto.
- [ ] Para a Webby: categoria Websites › General Desktop & Mobile Sites › Financial Services & Banking.
- [ ] Aviso "não é recomendação de investimento" visível na home e no case.
