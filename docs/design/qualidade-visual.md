# Qualidade visual: o júri antes do júri

Revisão de 05/12/2026, feita como se fosse a banca dos prêmios do [briefing](briefing.md) (Webby, Information is
Beautiful, Awwwards Menção Honrosa e Developer Award). Mede, critica pelos critérios oficiais e registra o que foi
corrigido. "Antes" é o `main` em `052ea6e`; "depois" é o fim desta revisão. As duas medições usam o mesmo banco, com
dados reais importados pelos scripts do README (informes da CVM, carteira e relatórios do Fundos.NET, conciliação,
look-through e comparador), no Compose `deolho-fundo-qa`, com a imagem de produção da página
(`infra/frontend.Dockerfile`, `next start`).

## Como reproduzir

- **Lighthouse 12.8** (API do Node, perfis padrão de celular e de computador) e **axe-core 4.14** (WCAG 2.0, 2.1 e 2.2 A e
  AA, mais as boas práticas), num container `node:22-alpine` com o Chromium do Alpine (158). O Chromium 124 da imagem
  `zenika/alpine-chrome` trava o Lighthouse 12 na primeira rota: não serve para esta medição.
- **Teclado**: Tab do início ao fim da página (até 250 paradas), conferindo em cada parada se há contorno de foco
  visível e se o elemento focado está coberto pelo cabeçalho fixo (ponto central e topo do elemento, com
  `elementFromPoint`). **Reflow**: largura de rolagem da página em 320 px e em 640 px (1280 px com zoom de 200%);
  tabelas rolam dentro da própria região, o que a WCAG 1.4.10 admite.
- **Altura**: `scrollHeight` em 1366 × 900 e 390 × 844, em px CSS. As capturas antigas (`pag-home-celular.png`) têm
  densidade 2, por isso a imagem tinha ~41.000 px para uma página de ~20.600 px CSS.
- No CI, o job `acessibilidade` roda `frontend/scripts/axe.mjs` em todas as rotas contra o build de produção e uma API
  de amostras (`frontend/scripts/api-amostras.mjs`). O Lighthouse ficou fora do CI: os números de desempenho variam
  com a máquina do runner e a meta de 95 no celular fica no limite (abaixo), o que faria o job falhar por ruído.

## Medições

| Rota | | Lighthouse celular P / A / BP / SEO | LCP celular | TBT celular | Lighthouse computador P / A / BP / SEO | axe: sérias+críticas (regras) | Teclado: paradas, problemas | Rolagem lateral 320 / 640 px |
|---|---|---|---|---|---|---|---|---|
| `/` | antes | 94 / 100 / 79 / 100 | 2,6 s | 169 ms | 100 / 100 / 79 / 100 | 0 | 200, 0 | 0 / 0 |
| `/` | depois | 97 / 100 / 79 / 100 | 2,0 s | 167 ms | 100 / 100 / 79 / 100 | 0 | 60, 0 | 0 / 0 |
| `/devedores` | antes | 97 / 100 / 79 / 100 | 2,3 s | 143 ms | 100 / 100 / 79 / 100 | 0 | 250+, 0 | 0 / 0 |
| `/devedores` | depois | 95 / 100 / 79 / 100 | 2,3 s | 204 ms | 100 / 100 / 79 / 100 | 0 | 250+, 0 | 0 / 0 |
| `/devedor/hohl` | antes | 95 / 100 / 79 / 100 | 2,5 s | 159 ms | 100 / 100 / 79 / 100 | 0 | 38, 0 | 0 / 0 |
| `/devedor/hohl` | depois | 98 / 100 / 79 / 100 | 1,9 s | 150 ms | 100 / 100 / 79 / 100 | 0 | 41, 0 | 0 / 0 |
| `/lookthrough` | antes | 96 / 100 / 79 / 100 | 2,0 s | 188 ms | 100 / 100 / 79 / 100 | 0 | 79, 0 | 28 / 0 |
| `/lookthrough` | depois | 96 / 100 / 79 / 100 | 2,3 s | 178 ms | 100 / 100 / 79 / 100 | 0 | 82, 0 | 0 / 0 |
| `/comparador` | antes | 97 / 96 / 79 / 100 | 2,4 s | 107 ms | 100 / 96 / 79 / 100 | 48 (target-size serious) | 44, 0 | 0 / 0 |
| `/comparador` | depois | 96 / 100 / 79 / 100 | 2,4 s | 155 ms | 100 / 100 / 79 / 100 | 0 | 47, 0 | 0 / 0 |
| `/sobre` | antes | 98 / 100 / 79 / 100 | 1,9 s | 135 ms | 100 / 100 / 79 / 100 | 0 (landmark-unique moderate) | 26, 0 | 0 / 0 |
| `/sobre` | depois | 96 / 100 / 79 / 100 | 2,5 s | 137 ms | 100 / 100 / 79 / 100 | 0 | 29, 0 | 0 / 0 |
| `/divergencias` | antes | rota não existia | | | | | | |
| `/divergencias` | depois | 98 / 100 / 79 / 100 | 1,9 s | 143 ms | 100 / 100 / 79 / 100 | 0 | 43, 0 | 0 / 0 |
| `/carteira` | antes | rota não existia | | | | | | |
| `/carteira` | depois | 97 / 100 / 79 / 100 | 2,4 s | 137 ms | 100 / 100 / 79 / 100 | 0 | 73, 0 | 0 / 0 |
| `/historico` | antes | rota não existia | | | | | | |
| `/historico` | depois | 97 / 100 / 79 / 100 | 2,4 s | 145 ms | 100 / 100 / 79 / 100 | 0 | 18, 0 | 0 / 0 |

Leitura da tabela:

- **Desempenho no celular**: todas as rotas ficam em 95 ou mais depois (a home passou de 94 para 97). Duas rodadas
  seguidas na mesma máquina variam de 2 a 3 pontos; as rotas que "caíram" (`/sobre`, `/devedores`) estão dentro desse
  ruído e não tiveram mudança que pese no carregamento além do CSS embutido. O que segura a nota é o JS do framework
  (`unused-javascript`, `legacy-javascript`): ~137 KB gzip em toda rota, TBT simulado de 140 a 200 ms.
- **Boas práticas 79** em toda rota, antes e depois: falham só `is-on-https` e `redirects-http`, porque a medição é
  em HTTP local. Não é corrigível aqui; com o CloudFront (HTTPS e redirecionamento de HTTP) deve ir a 100. Conferir na
  URL pública.
- **Acessibilidade e SEO 100** em toda rota depois. O comparador tinha 96: 24 links de valor com alvo menor que 24 px
  (WCAG 2.5.8), corrigidos.
- **axe**: zero violações sérias ou críticas depois, no computador e no celular, na última rodada sobre o build final
  (as nove rotas da tabela e `/en/about`, com os dados reais). Uma regressão apareceu no meio da revisão e foi pega
  pelo script do CI: com a navegação do celular em duas linhas, a marca do topo ficou com alvo menor que 24 px. A única moderada (`landmark-unique`,
  região da tabela com o mesmo nome da seção, no case) foi corrigida.
- **Teclado**: nenhum foco sem contorno, nenhum foco coberto pelo cabeçalho fixo, em nenhuma rota, antes e depois (o
  `scroll-padding-top` já cobria isso). A ordem de foco segue a ordem visual: pular para o conteúdo, marca,
  navegação, âncoras, conteúdo, rodapé. Em `/devedores` o percurso passa de 250 paradas (57 linhas, cada uma com
  links de valor e "ver origem"); a home caiu de 200 para 60.
- **Reflow**: em 320 px, o look-through rolava 28 px na horizontal (ficha dos casos de recuperação) e a home nova
  rolava 26 px (concentração lado a lado); os dois foram corrigidos. Em 640 px (200% de zoom) nenhuma rota rola.

## Altura da home

| | Computador (1366) | Celular (390) | HTML da home (gzip) | Payload RSC dentro dele (gzip) | JS transferido |
|---|---|---|---|---|---|
| Antes (`052ea6e`) | 12.688 px | 20.645 px (41.290 px na captura em densidade 2) | 72,3 KB | 41,8 KB | 144,8 KB |
| Depois | 5.358 px | 7.785 px | 45,4 KB (36,7 KB antes do CSS embutido) | 26,0 KB | 139,9 KB |
| Meta | ≤ ~5.000 px | ≤ ~12.000 px | ≤ 100 KB | | ≤ 70 KB (inalcançável com Next 16) |

O que saiu da home e para onde foi: a tabela completa dos devedores (já em `/devedores`), o livro de divergências
(`/divergencias`), a carteira da CDA e a consulta de CRA (`/carteira`), a série longa e a tabela mensal (`/historico`),
o painel B (barra 100%) de "Como o PL se divide" quando há uma competência só, o aviso longo da indireta que para no
emissor (virou uma frase), o método (está no `/sobre`) e a atribuição repetida (está no rodapé). No computador a home
fica 358 px acima da meta aproximada: os seis blocos têm, cada um, um gráfico com a sua linha de fonte, e cortar mais
seria tirar a fonte de um gráfico ou uma das perguntas do briefing.

O payload RSC caiu porque a carteira inteira (73 posições) e o recorte da consulta de CRA atravessavam para o
navegador como propriedades de componentes de cliente, além do HTML. O que sobra é o payload que o App Router manda
para toda árvore de servidor; só o componente "Sua posição" recebe dados do servidor (a cota, os cinco maiores com
chave, nome e % do PL, e a parcela não detalhada).

## Avaliação pelos critérios

Notas de 0 a 10, dadas como jurado, com o que impede nota maior. A ponderação da Awwwards é a oficial (Design 40,
Usabilidade 30, Criatividade 20, Conteúdo 10); a Menção Honrosa exige 6,5.

### Awwwards

| Critério (peso) | Antes | Depois | O que mudou | O que impede nota maior |
|---|---|---|---|---|
| Design (40%) | 6,5 | 7,0 | A home deixou de ser um extrato inteiro empilhado: cada bloco tem número, um gráfico e um link. Hierarquia por tamanho e peso, uma cor, tokens únicos; nenhum sinal de template (gradiente, sombra, emoji, ícone decorativo, texto de marketing: verificado no CSS e nos textos) | Visual correto e sóbrio, mas sem um momento de impacto: não há uma composição que o júri reconheça a dois metros. A home ainda é uma coluna de painéis iguais; falta ritmo (um bloco de largura total, um gráfico protagonista no topo) |
| Usabilidade (30%) | 6,0 | 7,5 | Home de 12.700 para 5.400 px no computador e de 20.600 para 7.800 px no celular; cada lista inteira tem rota própria e endereço compartilhável; carteira e CRA funcionam sem JavaScript (GET); devedor inexistente dá 404; reflow em 320 px sem rolagem lateral; alvos de 24 px | A navegação do topo tem sete itens e ocupa duas linhas no celular; o seletor de competência ainda é um `select` + botão (troca de página inteira); na home, o painel "ver origem" aparece só para o maior devedor (as outras linhas estão em `/devedores`) |
| Criatividade (20%) | 5,5 | 5,5 | Nada mudou de propósito: a assinatura continua o "ver origem" (agora também na resposta da home) e o look-through | Para o júri da Awwwards, criatividade é experimento visual; o site escolhe não fazer isso (briefing, seção c). A nota sobe só com uma interação de dado memorável (ex.: passar de um número da home direto ao trecho do PDF destacado) |
| Conteúdo (10%) | 8,0 | 8,0 | Dado real, fonte em cada número, case em PT e EN | O case não tem capturas anotadas nem vídeo; a home não diz em uma linha por que o RURA11 (e não outro Fiagro) |
| **Média ponderada** | **6,3** | **6,9** | | Acima do corte de 6,5 da Menção Honrosa depois, abaixo antes |

Developer Award (só para SOTD, mas é o que o júri de devs olha): semântica e acessibilidade fortes (axe zero sérias,
foco visível, `caption`/`scope`, 404 real), HTML sem JS para tudo que não é a posição pessoal. Perde em desempenho no
celular: o JavaScript mínimo do Next 16 (~137 KB gzip) é carregado em toda rota mesmo sem componente de cliente.

### Webby (Websites › Financial Services & Banking)

| Critério | Antes | Depois | O que impede nota maior |
|---|---|---|---|
| Conteúdo | 8,0 | 8,0 | Excelente para o público especializado; para o leigo falta uma frase de contexto sobre o que é um Fiagro |
| Estrutura e navegação | 5,5 | 7,5 | Antes, tudo numa página e âncoras para dez seções; agora seis perguntas e rotas próprias. Falta um caminho de volta explícito de `/devedor/{chave}` para a lista em que o leitor estava |
| Design visual | 6,5 | 7,0 | Mesmo diagnóstico do Design acima |
| Funcionalidade | 6,5 | 7,5 | 404 correto, formulários sem JS, reflow; desempenho no celular no limite da meta (seção Medições) |
| Interatividade | 5,0 | 5,5 | "Participate, not spectate": filtros e consultas por GET, "ver origem", "Sua posição". Ainda é majoritariamente leitura; não há comparação escolhida pelo usuário (ex.: dois trimestres quaisquer) |
| Experiência geral | 6,0 | 7,0 | Responde às perguntas em 30 s no celular; a profundidade está a um clique |

### Consistência entre páginas

Conferido em todas as rotas: competência sempre `MM/AAAA`, datas `DD/MM/AAAA`; valores de relatório em `R$ mi` com a
precisão impressa (uma casa), valores da CDA em reais com centavos (`R$` no cabeçalho quando a coluna é de reais);
% do PL do relatório com a casa impressa e, nas frases-resposta, uma casa. Corrigido nesta revisão: a frase de "Como
o PL se divide?" misturava "54,0%" e "25,98%" na mesma linha; "Securitizadora/emissor" e "Emissor" para a mesma coisa
viraram "Emissor declarado" na carteira, como no look-through; o botão de consulta tinha duas classes (`credito-buscar`
e `botao`) para o mesmo componente. Ficou como está, de propósito: a faixa de indicadores mostra o PL em reais com
centavos (é o número do informe, que se confere caractere a caractere), e os blocos mostram em milhões.

## O que ainda impede nota maior

1. **URL pública.** Sem a publicação na AWS não há inscrição; as medições de produção (HTTPS, HTTP/2, CDN) só valem lá.
2. **Desempenho no celular.** O piso de JavaScript do Next 16 com App Router (~137 KB gzip, `unused-javascript` e
   `legacy-javascript` no Lighthouse) é o mesmo em toda rota; a meta do briefing (≤ 70 KB na home) não é alcançável
   sem trocar de framework ou servir as páginas como HTML estático puro. O TBT simulado no celular fica entre 100 e
   200 ms por causa dele.
3. **Boas práticas = 79 localmente.** As auditorias que falham são `is-on-https` e `redirects-http` (o teste é em HTTP
   local). Com o CloudFront (HTTPS e redirecionamento) devem passar; conferir na URL pública.
4. **Leitor de tela.** Não houve teste com NVDA ou Orca nesta revisão; está no checklist do briefing.
5. **Criatividade.** Ver a tabela da Awwwards: falta uma peça visual que o júri lembre.
6. **Capturas anotadas e vídeo** para o case e para a inscrição ([inscricao.md](inscricao.md)).
