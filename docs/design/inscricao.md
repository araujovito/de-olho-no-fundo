# Kit de inscrição: De Olho no Fundo

Preparado em 05/12/2026, depois da revisão de qualidade ([qualidade-visual.md](qualidade-visual.md)). Os critérios e
as categorias vêm do [briefing](briefing.md#c-critérios-dos-prêmios-e-como-o-site-pontua); os links marcados "lido em
05/12/2026" foram abertos na pesquisa do briefing, os outros são a página geral do prêmio e precisam ser conferidos
na abertura das inscrições (as categorias mudam de um ano para outro).

## Texto do case

### Português (145 palavras)

> **De Olho no Fundo** é uma ficha do Fiagro RURA11 em que cada número tem endereço no documento oficial.
>
> Três documentos públicos descrevem o mesmo fundo e não conversam: o informe mensal da CVM, a carteira trimestral
> (CDA) e o relatório da gestora. O projeto lê os três, liga cada devedor do relatório a uma posição da carteira e
> abre as cotas de outros Fiagros até onde os documentos permitem. Onde as fontes discordam, mostra os dois valores
> lado a lado, sem escolher lado.
>
> A home responde em 30 segundos, no celular: quem deve ao fundo, quanto está com os maiores, como o patrimônio se
> divide, o que mudou no trimestre e onde as fontes divergem. Qualquer número abre a página, a linha ou o nó do XML
> de onde saiu. Sem preço, sem nota de risco, sem vermelho: a neutralidade é decisão de design.

### English (149 words)

> **De Olho no Fundo** ("Eye on the Fund") is a fact sheet for RURA11, a Brazilian agribusiness credit fund, in which
> every number has an address in an official document.
>
> Three public filings describe the same fund and do not talk to each other: the regulator's monthly report, the
> quarterly portfolio filing and the manager's report. It reads all three, links each borrower in the
> manager's report to a holding in the portfolio, and opens the fund's stakes in other funds as far as the filings
> allow. Where sources disagree, it shows both values side by side without choosing.
>
> The home page answers in 30 seconds, on a phone: who owes the fund, how concentrated it is, how its assets split,
> what changed this quarter and where the sources diverge. Any number opens the page, line or XML node it came from.
> No price, no risk score, no red.

## Capturas recomendadas

Geradas por `frontend/scripts/capturas-paginas.sh` (prefixo `final`) em
`~/Documents/de-olho-no-fundo-capturas/`, com os dados reais importados em 05/12/2026. Para a inscrição, recapturar
contra a URL pública.

| Ordem | Arquivo | Para quê |
|---|---|---|
| 1 | `final-home-computador.png` | Imagem principal: as seis perguntas, cada uma com número, gráfico e link |
| 2 | `final-home-celular.png` | A mesma narrativa no celular (o júri da Awwwards e da Webby avalia as duas telas) |
| 3 | `final-lookthrough-computador.png` | Peça de dados autônoma para a IIBA: o PL inteiro decomposto, com o não detalhado nomeado |
| 4 | `final-divergencias-computador.png` | O livro de divergências: os dois lados de cada entrada, sem escolher um |
| 5 | `final-devedores-computador.png` | Tabela densa com sparkline e "ver origem" em cada linha |
| 6 | `final-devedor-celular.png` | Linha do tempo de um devedor, com o mês sem relatório quebrando a linha |
| 7 | `final-comparador-computador.png` | Small multiples dos três Fiagros na mesma escala |
| 8 | `final-carteira-celular.png` | Formulário de filtro sem JavaScript, tabela rolável no celular |
| 9 | `final-sobre-computador.png` | Página de case (tese, método, decisões) |
| — | captura com o painel "ver origem" aberto | A interação-assinatura; tirar à mão na URL pública, em `/devedores`, abrindo "p. 11, linha 1" |
| — | vídeo de 30 a 45 s no celular | Pedido pelo checklist do briefing; gravar na URL pública respondendo às perguntas da home |

## Categorias sugeridas

| Prêmio | Categoria | Página | Por quê |
|---|---|---|---|
| Webby Awards | Websites and Mobile Sites › General Desktop & Mobile Sites › **Financial Services & Banking** | https://winners.webbyawards.com/winners/websites-and-mobile-sites/general-desktop-mobile-sites/financial-services-banking (lido em 05/12/2026; lista de vencedores da categoria) · inscrição: https://www.webbyawards.com/ | A categoria inclui "investor relations" e peças de dados já venceram; é onde o site tem mais aderência |
| Webby Awards (opcional) | Websites and Mobile Sites › Features & Design › **Best Data Visualization** | https://www.webbyawards.com/ (conferir o nome na abertura) | Se a inscrição permitir uma segunda categoria; o look-through e o comparador são o argumento |
| Information is Beautiful Awards | **Business Analytics** (nome de 2024) | https://www.informationisbeautifulawards.com/awards/2024 (lido em 05/12/2026) | Inscrever a peça autônoma: o gráfico do look-through (ou o comparador) com título, fonte e uma frase de contexto |
| Awwwards | Submissão de site (júri: Design 40, Usabilidade 30, Criatividade 20, Conteúdo 10), mirando **Honorable Mention** (nota ≥ 6,5) e **Developer Award** | https://www.awwwards.com/about-evaluation/ (lido em 05/12/2026) · submissão: https://www.awwwards.com/submit/ | Usabilidade, acessibilidade e desempenho são onde os sites de finanças premiados perdem ponto (briefing, referência 12) |
| CSS Design Awards | Submissão de site (UI, UX, Inovação) | https://www.cssdesignawards.com/ | Opcional, depois das três acima |

FWA e Malofiej ficam de fora, como no briefing: a FWA premia experimentação, e a Malofiej exige publicação por um
veículo.

## O que o dono precisa fazer

1. **Publicar na AWS** ([docs/deploy-aws.md](../deploy-aws.md), seção 3). A inscrição exige URL pública estável, com
   HTTPS, sem senha e com os dados reais (não a amostra). Hoje o site só roda localmente: sem URL não há inscrição.
   Depende de aprovação do dono (recurso cobrado e chamada às fontes oficiais a partir da AWS).
2. Conferir depois do `apply` que o `canonical` e o `og:url` da home começam pelo endereço público
   ([deploy-aws.md, "Endereço público"](../deploy-aws.md#endereço-público-fundo_site_url)), e testar a prévia do link
   num mensageiro.
3. Se houver domínio próprio, aplicar com `-var endereco_do_site=https://...` (exige certificado no CloudFront, que o
   Terraform de hoje não cria).
4. Rodar de novo, contra a URL pública, o Lighthouse e o axe ([qualidade-visual.md](qualidade-visual.md#como-reproduzir))
   e guardar os relatórios: o Developer Award da Awwwards olha desempenho e acessibilidade na produção, não no local.
5. Fazer o teste com leitor de tela (NVDA ou Orca) e registrar o resultado: não foi feito nesta revisão.
6. Recapturar as imagens contra a URL pública, tirar a do "ver origem" aberto e gravar o vídeo de 30–45 s no celular.
7. Criar as contas nos prêmios, conferir as categorias e as datas da edição de 2027, e pagar as taxas (Webby e
   Awwwards cobram por inscrição; os valores não foram levantados aqui).
8. Créditos: o case (`/sobre`) já lista fontes e licenças (ODbL da CVM, OFL das fontes). Conferir se o nome do autor
   e o link do repositório estão como devem aparecer na inscrição.
