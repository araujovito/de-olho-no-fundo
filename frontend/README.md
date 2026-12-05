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
| `/` | A ficha como sequência de perguntas (docs/design/briefing.md, "Páginas"): identificação e faixa de indicadores com data; **Quem deve ao fundo?** (número-resposta, barras dos 10 maiores, tabela com sparkline de %PL por trimestre e "ver origem"); **Quanto está com os maiores?** (top 5 e top 10); **Como o PL se divide?** (decomposição da última CDA, com a nota de que a indireta para no emissor); **O que mudou desde o trimestre anterior?** (slope entre os dois últimos trimestres com CDA, com os nomes que mudaram de grafia apontados); **Onde as fontes divergem?** (dumbbell e o livro inteiro); **De onde vem cada número?** (documentos, método, licença e a ficha técnica num `details`). Depois: histórico (série longa), sua posição, carteira e consulta de CRA. `?competencia=AAAA-MM` escolhe o relatório | `informes-mensais`, `relatorios-gerenciais`, `exposicao/{AAAA-MM}` (o mês, os fins de trimestre da sparkline e os dois trimestres comparados), `divergencias/{AAAA-MM}`, `lookthrough/{AAAA-MM}[/devedores]`, `serie-longa`, `carteiras/atual` |
| `/devedores` | Todos os devedores do relatório, com a mesma tabela da home (a home mostra os 10 maiores e liga para cá, para o HTML do celular ficar leve) | as mesmas da exposição |
| `/devedor/{chave}` | Linha do tempo em degraus (mês sem relatório aceito quebra a linha) e a tabela mês a mês com a origem de cada número | `devedores/{chave}/linha-do-tempo` |
| `/lookthrough` | Divisão do PL em R$ e em % por competência (todas as publicadas), resumo, não detalhado por motivo, emissores declarados, parcelas não detalhadas e casos de recuperação | `lookthrough`, `lookthrough/{AAAA-MM}[/devedores\|/emissores\|/nao-detalhado\|/ligacoes-de-recuperacao]` |
| `/comparador` | Small multiples de % do PL rastreável de RURA11, KNCA11 e XPAG11, na mesma escala, e a tabela com os documentos | `/api/comparador/rastreabilidade` |
| `/sobre`, `/en/about` | Página de case (PT e EN): problema, tese, método, decisões, números do projeto (`app/case.mjs`) e créditos | nenhuma |
| 404 | Mensagem neutra e os caminhos que existem (`app/not-found.jsx`) | nenhuma |

Cada página tem título, descrição, Open Graph e Twitter (`app/metadados.mjs`). As imagens de compartilhamento são PNG
de 1200 × 630 em `public/og/`, desenhadas pelos mesmos componentes de gráfico com as amostras reais de
`scripts/amostras/` (`scripts/imagens-og.sh`). O ícone (`app/icon.svg` e `app/favicon.ico`) sai de
`scripts/icones.mjs`. Em produção, `FUNDO_SITE_URL` (endereço público, com https) precisa estar definida no build e no
servidor, para as URLs do Open Graph e o `canonical` saírem absolutas; sem ela, apontam para `http://127.0.0.1:3000`.

**Estados.** A página é montada no servidor e só chega com os números: não há esqueleto de carregamento nem bloco
vazio. Cada bloco tem o seu aviso neutro para API não configurada, competência sem documento e falha de consulta
(timeout de 2,5 a 4 s), e `app/error.jsx` cobre um erro inesperado ao montar a página. Um `loading.jsx` foi testado e
retirado: com ele, o React manda a página inteira escondida e depende de JavaScript para mostrá-la.

**Desempenho (medido em 05/12/2026, `next start`, primeira visita sem cache, `scripts/capturas-paginas.sh`).**

| Rota | JS transferido (gzip) | HTML transferido (gzip) |
|---|---|---|
| `/` | 144,8 KB | 73,3 KB |
| `/devedores` | 136,7 KB | 39,1 KB |
| `/devedor/hohl` | 136,7 KB | 15,2 KB |
| `/lookthrough` | 136,7 KB | 39,1 KB |
| `/comparador` | 136,7 KB | 20,9 KB |
| `/sobre`, `/en/about` | 136,7 KB | 9,0 KB, 9,5 KB |

Os 136,7 KB são o piso do Next 16 com App Router (React DOM, roteador e runtime), iguais em toda rota. O código
próprio no cliente é de 8,1 KB gzip, só na home: `posicao.jsx` (a quantidade de cotas fica no navegador), `carteira.jsx`
(filtro), `credito.jsx` (consulta de CRA) e `error.jsx`. Os gráficos não mandam JS. A meta do briefing (JS da home
≤ 70 KB gzip) não é alcançável com o Next 16: o piso do framework já passa dela. O HTML da home fica abaixo de 100 KB
gzip; cerca de 41 KB dele é o payload do React Server Components, que repete o conteúdo.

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
- **Sem preço e sem nota.** Só cota patrimonial (licença da B3, `docs/decisoes.md`); concentração é soma, não nota de
  risco. A atribuição da ODbL da CVM está na seção de fontes e no rodapé.

A lógica de dados (formato, ordenação, top N, selo, linha do tempo, validação) fica em `app/devedores.mjs`, testada
em `devedores.test.mjs`; a do look-through, em `app/lookthrough.mjs` (`lookthrough.test.mjs`); a da posição pessoal,
em `app/posicao.mjs` (`posicao.test.mjs`, com `localStorage` simulado e quantidades fictícias). Direção visual: `docs/decisoes.md` ("área de fundos de instituição financeira").

Referências de interface: páginas de fundos de bancos e gestoras, informes de investimento e as fichas da ANBIMA/CVM
(faixa de indicadores, ficha técnica, tabelas densas).
