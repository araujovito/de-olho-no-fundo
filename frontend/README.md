# Ficha do RURA11

Next.js / React, renderizado no servidor. A chamada à API Spring é feita pelo servidor Next (`FUNDO_API_URL`); o
navegador não fala com a API. Sem a variável, a visão patrimonial e a carteira mostram um recorte oficial fixo de
setembro e outubro de 2026, rotulado como amostra, e as seções de devedores, divergências e look-through dizem que a
API não está configurada: nenhum devedor aparece sem fonte. Com a API configurada e indisponível, a tela informa o
erro, sem trocar os dados pela amostra.

```sh
npm ci
npm test
npm run dev -- --port 3000
```

Abra http://127.0.0.1:3000. Com o backend importado (README da raiz: carteira, conciliação e look-through),
`FUNDO_API_URL=http://127.0.0.1:8797 npm run dev -- --port 3000`. Sem Node instalado, da pasta `frontend/`:
`docker run --rm -v "$PWD":/app -w /app node:22-alpine sh -c 'npm ci && npm test && npm run build'`.
Para produção local: `npm run build && npm start -- --port 3000`.

## Páginas

| Rota | O que mostra | API |
|---|---|---|
| `/` | A ficha como sequência de perguntas (docs/design/briefing.md, "Páginas"), cada uma com o número-resposta, um gráfico, no máximo uma tabela curta e o link para a página com tudo: identificação e faixa de indicadores com data; **Quem deve ao fundo?** (barras dos 10 maiores → `/devedores`); **Quanto está com os maiores?** (top 5 e top 10); **Como o PL se divide?** (R$ e % da última CDA → `/lookthrough`); **O que mudou desde o trimestre anterior?** (slope entre os dois últimos trimestres com CDA); **Onde as fontes divergem?** (as 3 maiores diferenças → `/divergencias`); **De onde vem cada número?** (documentos e a ficha técnica num `details`); uma frase da série longa (→ `/historico`) e "Sua posição". `?competencia=AAAA-MM` escolhe o relatório | `informes-mensais`, `relatorios-gerenciais`, `exposicao/{AAAA-MM}` (o mês e os dois trimestres comparados), `divergencias/{AAAA-MM}`, `lookthrough/{AAAA-MM}[/devedores]`, `serie-longa`, `carteiras/atual` |
| `/devedores` | Todos os devedores do relatório: tabela com sparkline de %PL por trimestre, "ver origem" em cada linha, securitizadora na CDA, setor, região e garantia | as mesmas da exposição |
| `/divergencias` | O livro de divergências de um trimestre com CDA: contagem por tipo, as 5 maiores diferenças de valor e todas as entradas com os dois lados. `?competencia=AAAA-MM` | as mesmas da exposição |
| `/carteira` | Posições de crédito da CDA vigente, com filtro e ordem (`?busca=`, `?ordem=maior\|menor`), e a consulta de CRA por código da demonstração financeira (`?codigo=`). Formulários GET renderizados no servidor, sem JavaScript | `carteiras/atual` |
| `/historico` | Série longa do PL e da cota patrimonial (FII até 05/2025, Fiagro desde 06/2025) e a tabela mensal do Informe Mensal | `serie-longa`, `informes-mensais` |
| `/devedor/{chave}` | Linha do tempo em degraus (mês sem relatório aceito quebra a linha) e a tabela mês a mês com a origem de cada número | `devedores/{chave}/linha-do-tempo` |
| `/lookthrough` | Divisão do PL em R$ e em % por competência (todas as publicadas), resumo, não detalhado por motivo, emissores declarados, parcelas não detalhadas e casos de recuperação | `lookthrough`, `lookthrough/{AAAA-MM}[/devedores\|/emissores\|/nao-detalhado\|/ligacoes-de-recuperacao]` |
| `/risco` | Painel de crédito: o piloto com três devedores (exposição, situação no Informe Mensal, último evento e o que checar, com link para o dossiê), os casos das cartas da gestora, a exposição por devedor, a matriz de fatores externos, choques externos e a agenda de 90 dias | `exposicao/{AAAA-MM}`, `/api/devedores`, fatores externos |
| `/credito/{codigo}` | Ficha de um título (CRA, CRI, CPR) pelo código: o que a demonstração financeira, a CDA e o Relatório Gerencial dizem dele, a situação de crédito e o histórico por data-base | `/api/credito/{codigo}` |
| `/companhias` | Companhias abertas do universo coberto, com os números da DFP mais recente de cada uma (docs/companhias.md) | `/api/companhias` |
| `/comparador` | Small multiples de % do PL rastreável de RURA11, KNCA11 e XPAG11, na mesma escala, e a tabela com os documentos | `/api/comparador/rastreabilidade` |
| `/fundos-papel` | Caderno dos FIIs de papel que a API serve (sem lista fixa de tickers): busca por ticker, nome, CNPJ ou ticker antigo, filtro e classificação na URL, um verbete por fundo com patrimônio e cotistas sob a data do informe mensal, posições e soma sob a data do trimestral, caixas para o comparador e o gráfico de patrimônio | `/api/fundos/papel` |
| `/fundos-papel/[ticker]` | Ficha do fundo: patrimônio e cotistas, composição por tipo, concentração por posição declarada, dez maiores títulos, vencimentos, radar de crédito, conciliação, qualidade do dividendo (sem endpoint: só o estado sem acompanhamento), histórico (série só com `FUNDO_PAPEL_HISTORICO=1`), carteira completa com filtro e identidade | `/api/fundos/papel/{ticker}`, `…/radar-credito`, `…/conciliacao` |
| `/fundos-papel/comparar` | Até quatro fundos lado a lado (`?fundos=A&fundos=B`), com as mesmas métricas e a competência de cada informe à vista; fundo recusado ou excedente é dito na tela | `/api/fundos/papel`, `/api/fundos/papel/{ticker}` |
| `/minha-lista` | Os itens marcados neste navegador ("Minha lista"), cada um com o painel resumido (PL e cota do Informe Mensal, PL da CDA e % do PL rastreável, com a competência e o documento de cada dado, e o link para a página do item), estado vazio, "Tirar da lista", "Apagar tudo" (com confirmação) e exportar/importar um arquivo JSON local. O servidor monta o painel de todos os itens cobertos; o navegador escolhe quais mostrar | `informes-mensais`, `/api/comparador/rastreabilidade` |
| `/sobre`, `/en/about` | Página de case (PT e EN): problema, tese, método, decisões, números do projeto (`app/case.mjs`) e créditos | nenhuma |
| 404 | Mensagem neutra e os caminhos que existem (`app/not-found.jsx`); `/devedor/{chave}` com chave desconhecida também responde 404 | nenhuma |

Cada página tem título, descrição, Open Graph e Twitter (`app/metadados.mjs`). As imagens de compartilhamento são PNG
de 1200 × 630 em `public/og/`, desenhadas pelos mesmos componentes de gráfico com as amostras reais de
`scripts/amostras/` (`scripts/imagens-og.sh`). O ícone (`app/icon.svg` e `app/favicon.ico`) sai de
`scripts/icones.mjs`. Em produção, `FUNDO_SITE_URL` (endereço público, com https) precisa estar definida no build e no
servidor, para as URLs do Open Graph e o `canonical` saírem absolutas; sem ela, apontam para `http://127.0.0.1:3000`.

**Estados.** A página é montada no servidor e só chega com os números: não há esqueleto de carregamento nem bloco
vazio. Cada bloco tem o seu aviso neutro para API não configurada, competência sem documento e falha de consulta
(timeout de 2,5 a 4 s), e `app/error.jsx` cobre um erro inesperado ao montar a página. Um `loading.jsx` foi testado e
retirado: com ele, o React manda a página inteira escondida e depende de JavaScript para mostrá-la.

**Desempenho (medido em 05/12/2026, imagem de produção com dados reais, primeira visita sem cache,
`scripts/capturas-paginas.sh`).** Lighthouse, axe e teclado por rota, antes e depois da revisão de qualidade:
[docs/design/qualidade-visual.md](../docs/design/qualidade-visual.md).

| Rota | JS transferido (gzip) | HTML transferido (gzip) | Altura no computador / celular |
|---|---|---|---|
| `/` | 139,9 KB | 45,4 KB | 5.358 / 7.785 px |
| `/devedores` | 136,7 KB | 47,9 KB | 7.310 / 8.495 px |
| `/devedor/hohl` | 136,7 KB | 24,3 KB | 1.733 / 2.448 px |
| `/divergencias` | 136,7 KB | 27,6 KB | 2.538 / 3.518 px |
| `/carteira` | 136,7 KB | 23,3 KB | 3.746 / 8.358 px |
| `/historico` | 136,7 KB | 28,0 KB | 1.171 / 1.658 px |
| `/lookthrough` | 136,7 KB | 49,0 KB | 9.749 / 16.454 px |
| `/comparador` | 136,7 KB | 29,6 KB | 1.725 / 2.998 px |
| `/sobre`, `/en/about` | 136,7 KB | 20,1 KB, 20,8 KB | 3.567 / 6.746 px |

Os 136,7 KB são o piso do Next 16 com App Router (React DOM, roteador e runtime), iguais em toda rota. O código
próprio no cliente é `posicao.jsx` (a quantidade de cotas fica no navegador), na home, `componentes/BotaoLista.jsx` (o
botão de marcar na Minha lista, na home e no comparador), `minha-lista/lista.jsx`, `error.jsx` e
`componentes/DicasDosGraficos.jsx` (a caixa com o valor no hover e no foco dos gráficos, `graficos/dicas.mjs`);
carteira e consulta de CRA são formulários GET renderizados no servidor. Os gráficos em si continuam sendo SVG do
servidor: a dica só lê os data-atributos deles. As medidas da tabela acima são de antes da dica e da Minha lista. A meta do briefing (JS da home
≤ 70 KB gzip) não é alcançável com o Next 16: o piso do framework já passa dela. O CSS vai embutido no HTML
(`next.config.mjs`, `experimental.inlineCss`), cerca de 6 KB gzip por página, para a primeira pintura no celular não
esperar outro arquivo. O payload do React Server Components na home é de 26 KB gzip (era 41,8 KB, quando a carteira
atravessava para o navegador como propriedade de componente de cliente).

**Acessibilidade no CI.** O job `acessibilidade` (`.github/workflows/ci.yml`) roda `scripts/axe.mjs` em todas as rotas,
em 1366 e 390 px, contra o build de produção e `scripts/api-amostras.mjs` (as respostas reais de `scripts/amostras/`),
e falha em violação séria ou crítica. Também falha se uma rota mostrar aviso de erro de consulta ou tiver menos
figuras do que o esperado com a API de amostras: é o sinal de que uma amostra saiu do formato que a página valida.
`amostras.test.mjs` (`npm test`) confere o mesmo sem navegador. `/minha-lista` entra duas vezes: vazia e com uma lista fictícia gravada no
`localStorage` antes de a página abrir (`/minha-lista+itens`: os três fundos cobertos e uma companhia inventada). No
mesmo servidor, `scripts/privacidade-lista.mjs` marca itens na ficha (mouse) e no comparador (teclado), abre a lista,
tira um item e apaga tudo, e falha se a lista aparecer em URL, corpo ou cabeçalho de requisição, em chamada de `fetch`
ou `sendBeacon`, se a URL mudar ou se surgir cookie. Localmente, da pasta `frontend/`, com um Chromium instalado:

```sh
npm run build
node scripts/api-amostras.mjs 8797 &
FUNDO_API_URL=http://127.0.0.1:8797 npx next start --port 3000 &
CHROME_PATH=/usr/bin/chromium node scripts/axe.mjs http://127.0.0.1:3000
CHROME_PATH=/usr/bin/chromium node scripts/privacidade-lista.mjs http://127.0.0.1:3000
```

Sem Chromium, os dois scripts aceitam o Firefox: `NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox` (no Firefox o
puppeteer não mostra o corpo das requisições; os corpos ficam cobertos pelo registro de `fetch` e `sendBeacon`).

Regras que a tela segue (ROTEIRO, seção 7):

- **Proveniência.** Valor e %PL abrem o PDF no Fundos.NET na página da linha (`downloadDocumento?id=…#page=N`); a
  coluna de origem mostra página, linha e posição (x, y em pontos do PDF), e a do ativo, o nó do XML da CDA. O arquivo
  não passa pelo site.
- **Securitizadora não é devedor.** O devedor é o nome do relatório; a securitizadora/emissor é o que a CDA declara.
  Em cota de Fiagro, aparece o CNPJ do fundo investido.
- **Mês sem CDA.** Os números são os do relatório do mês; um aviso diz de que CDA vem a ligação ao ativo. A coluna de
  divergência some, porque o livro é de outro mês.
- **Divergência é dado.** "Sim"/"Não" na tabela e, no livro, o que cada fonte informa, sem escolher lado.
- **Linha do tempo.** Mês sem relatório aceito aparece como tal, nunca como saída; provisão aparece como "não
  extraída", com a pendência que a API devolve.
- **Emissor declarado não é devedor.** No look-through, a tabela por emissor diz isso no título e no aviso da API;
  a indireta é aberta por fundo investido. Só aparece o que a API serve: cálculo não apto à publicação responde 404 e
  posições com prazo de confidencialidade vêm agregadas, sem emissor nem código.
- **Posição pessoal só no navegador.** A quantidade de cotas fica no `localStorage` (chave
  `deolho-fundo:rura11:cotas`, só o número). O campo não tem `name` e o formulário não é enviado: nada vai para a URL,
  para o servidor ou para log. O valor é cotas × cota patrimonial, com a data da cota e o aviso de que não é preço de
  mercado; cada parte é a posição × o %PL do documento citado na linha. "Apagar" remove a chave.
- **Minha lista só no navegador (regra 9).** Chave `deolho-fundo:minha-lista` no `localStorage`, com
  `{ versao: 1, itens: [{ tipo: 'fundo' | 'companhia', cnpj, rotulo }] }` e nada mais (sem data, sem identificação). O
  botão de marcar tem `aria-pressed` e o mesmo nome acessível nos dois estados; a página da lista não tem formulário
  nem campo com `name`, não chama `fetch` e não muda a URL. A página recebe do servidor o painel de **todos** os itens
  cobertos e filtra no navegador: nenhuma consulta depende da lista. Conteúdo guardado corrompido, de outra versão ou
  com item inválido (CNPJ sem dígito verificador certo, rótulo com marcação, tipo desconhecido) é descartado sem quebrar a
  tela. Companhia já passa na validação (CNPJ numérico ou alfanumérico); a tela dela vem com a API das companhias, e até
  lá o item aparece na lista com um aviso. Exportar gera o arquivo no próprio navegador (`blob:`); importar lê o arquivo
  local e junta sem duplicar.
- **Sem preço e sem nota.** Só cota patrimonial (licença da B3, `docs/decisoes.md`); concentração é soma, não nota de
  risco. A atribuição da ODbL da CVM está na seção de fontes e no rodapé.

A lógica de dados (formato, ordenação, top N, selo, linha do tempo, validação) fica em `app/devedores.mjs`, testada
em `devedores.test.mjs`; a do look-through, em `app/lookthrough.mjs` (`lookthrough.test.mjs`); a da posição pessoal,
em `app/posicao.mjs` (`posicao.test.mjs`, com `localStorage` simulado e quantidades fictícias); a da Minha lista, em
`app/minha-lista.mjs` (`minha-lista.test.mjs`: validação, `localStorage` corrompido, importação, painéis e a prova de
privacidade com `fetch`, `XMLHttpRequest`, `sendBeacon`, cookie, histórico e `console` interceptados). Direção visual: `docs/decisoes.md` ("área de fundos de instituição financeira").

Referências de interface: páginas de fundos de bancos e gestoras, informes de investimento e as fichas da ANBIMA/CVM
(faixa de indicadores, ficha técnica, tabelas densas).
