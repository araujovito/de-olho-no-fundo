# Experiência dos FIIs de papel: frente de frontend

Branch `feat/experiencia-fiis-papel`, criada de `feat/catalogo-fiis-papel` em `8237b1e` e atualizada com ela em
`1e47f98` (nove fundos, contratos de conciliação e de radar). Nada foi para o `main`, não houve deploy e nenhum dado de
produção foi tocado. O backend não foi alterado por esta frente.

Documentos irmãos: [auditoria da linha de base](design/experiencia-fiis-papel-auditoria.md) (estado medido antes, com
capturas), [peças reutilizáveis](fundos-papel-pecas.md) (radar de crédito, conciliação e dividendo), e os contratos do
backend: [catálogo](api-fiis-papel.md), [radar](api-radar-credito-fiis-papel.md) e
[conciliação](conciliacao-fii-papel-resumo-revisado.md).

## 1. Decisões

### 1.1 Sem lista fixa de tickers

O catálogo, a ficha e o comparador mostram os fundos que `GET /api/fundos/papel` serve. O frontend deixou de exigir
uma lista exata e passou a conferir a identidade de cada item (`frontend/app/fundos-papel.mjs`):

- ticker no formato de quatro letras e dois algarismos, CNPJ com dígitos verificadores, sem repetição de um ou de outro;
- para os nove fundos do cadastro conferido, o par ticker e CNPJ tem de ser o que foi conferido nos documentos;
- KNIP11, KNHY11, CVBI11 e RURA11 são recusados também aqui (fora do escopo documentado em
  [expansao-fiis-papel-nove.md](expansao-fiis-papel-nove.md)); o backend já responde 404 para eles;
- um item fora do padrão derruba a resposta inteira: a tela mostra o cadastro conferido sem números.

Consequência a combinar com o backend: o teste que exigia os nove fundos na resposta foi trocado. Uma resposta com
parte do cadastro, ou com um fundo novo, é aceita como veio. Fundo fora do cadastro só tem página de ficha se a API
confirmar a identidade pedida; com a API fora do ar, a rota dele responde 404, e a dos nove conferidos mostra a página
sem números.

A API de teste (`frontend/scripts/amostras-fiis-papel.mjs`) serve um décimo fundo, fictício e fora do cadastro
(FICT11), justamente para os testes de navegador provarem esse caminho.

### 1.2 Direção visual: boletim impresso

Pedido do dono: fugir da aparência de interface gerada por IA, com um ar retrô. As telas de FIIs de papel leem como
caderno de cotações de jornal e livro-razão (`frontend/app/fundos-papel/papel.css`):

- título em serifa (Source Serif 4, que o projeto já servia), números e códigos em monoespaçada (IBM Plex Mono);
- fio duplo entre seções numeradas, linha pontilhada ligando rótulo e número, carimbo com a data e a versão do documento;
- hachura e borda tracejada no lugar de cor para dizer "outra competência", "sem código", "não verificado";
- sem cartão, sombra, canto arredondado, gradiente, ícone ou cor de alerta; nenhuma cor fora dos tokens de `site.css`.

Tudo fica sob a classe `.papel`. As telas do RURA11 e o `/comparador` de Fiagros não mudaram de aparência.

### 1.3 O que a tela nunca faz

- Campo que a fonte não informou aparece escrito como "não divulgado"; faixa que não existe na carteira, como
  "não se aplica"; informe que falta, como "sem informe". Nenhum dos três vira zero.
- Informe mensal e informe trimestral têm datas independentes e cada número aparece com a data da sua fonte.
- Concentração é por posição declarada (linha do informe), sobre a soma das posições do trimestre, que não é o
  patrimônio líquido. Emissor informado não é tratado como devedor.
- Número calculado pelo site (patrimônio por cotista, ativo sobre patrimônio, frações) é marcado como cálculo.
- Não há preço de bolsa, rentabilidade, nota de risco, ranking nem destaque de melhor ou pior.

## 2. O que falta na API, sem bloquear a tela

Nenhum destes itens foi pedido ao backend como mudança de contrato; são propostas para quem cuida dele decidir.

| Necessidade da tela | Estado hoje | Proposta |
|---|---|---|
| Histórico mensal na ficha (patrimônio, cota patrimonial, cotistas) | A API serve só o informe mais recente. A ficha diz isso e não desenha série | `GET /api/fundos/papel/{ticker}/historico` → `{ ticker, pontos: [{ competencia, versao, patrimonioLiquido, valorAtivo, valorPatrimonialCota, numeroCotistas, fonteUrl, arquivoSha256, coletadoEm }] }`, uma versão por competência (a maior importada), mês sem informe simplesmente ausente. O gráfico e o validador (`historicoPapel` em `papel-metricas.mjs`) já existem e só são consultados com `FUNDO_PAPEL_HISTORICO=1` |
| Qualidade do dividendo | Sem endpoint. A peça mostra "sem acompanhamento" | `GET /api/fundos/papel/{ticker}/distribuicoes`, descrito em [fundos-papel-pecas.md](fundos-papel-pecas.md) |
| Radar em outras datas | O contrato aceita `dataReferencia`, mas não lista as datas disponíveis | lista de datas por fundo e URL do documento de cada emissão |
| Conciliação ao longo do tempo | O resumo é só da maior data | histórico por `dataReferencia` e o motivo dos lotes sem linha, que o motor já calcula |

## 3. Como conferir localmente

A máquina de desenvolvimento desta rodada tinha só o Firefox instalado, e `scripts/teclado.mjs` depende do protocolo
de depuração do Chrome. Para rodar a mesma sequência do job `acessibilidade` foi usado um Chrome de teste baixado em
pasta temporária (`npx @puppeteer/browsers install chrome-headless-shell@stable --path <pasta>`), passado em
`CHROME_PATH`. A porta 3000 estava ocupada por outro programa: use portas livres.

```sh
cd frontend && npm ci && npm test && npm run build
node scripts/api-amostras.mjs 8910 &
FUNDO_API_URL=http://127.0.0.1:8910 npx next start --hostname 127.0.0.1 --port 3210 &
export CHROME_PATH=<pasta>/chrome-headless-shell
node scripts/axe.mjs http://127.0.0.1:3210
node scripts/leitura.mjs http://127.0.0.1:3210
node scripts/teclado.mjs http://127.0.0.1:3210
node scripts/fiis-papel-navegador.mjs http://127.0.0.1:3210
node scripts/papel-catalogo-navegador.mjs http://127.0.0.1:3210
node scripts/papel-ficha-navegador.mjs http://127.0.0.1:3210
node scripts/papel-comparar-navegador.mjs http://127.0.0.1:3210
```

Os dados que esses comandos mostram são fictícios e marcados como tal. Nada nesta rodada foi conferido contra a API
real com os informes oficiais importados.

## 4. O que ficou pronto

Estado conferido no commit `54c0544` (código; os commits seguintes são só documentação e capturas).

| Entrega | Onde | Pronto |
|---|---|---|
| Auditoria e identidade visual | [auditoria](design/experiencia-fiis-papel-auditoria.md), `papel.css` | Linha de base medida e capturada; direção "boletim impresso" só sob `.papel`; telas do RURA11 sem mudança de estilo |
| Catálogo `/fundos-papel` | `app/fundos-papel/page.jsx`, `catalogo.mjs` | Busca (ticker, nome, CNPJ, ticker antigo), filtro, classificação, verbete com patrimônio, cotistas, posições e soma, cada grupo sob a data do seu informe; gráfico de patrimônio; seleção para o comparador |
| Ficha `/fundos-papel/[ticker]` | `[ticker]/page.jsx`, `ficha.mjs`, `graficos/papel/` | Patrimônio, composição, concentração, dez maiores títulos, vencimentos, radar, conciliação, dividendo, histórico, carteira completa com filtro, identidade; fonte e versão em cada caderno |
| Comparador `/fundos-papel/comparar` | `comparar/page.jsx`, `comparar.mjs` | Até quatro fundos, métricas padronizadas, três gráficos, competência diferente marcada por texto, selo e hachura; sem ticker fixo |
| Peças reutilizáveis | `app/componentes/papel/`, [fundos-papel-pecas.md](fundos-papel-pecas.md) | Radar de crédito e conciliação leem os endpoints reais; qualidade do dividendo só tem o estado sem acompanhamento |
| Telas atuais e testes | `frontend/scripts/`, `.github/workflows/ci.yml` | Nenhum teste desativado; três testes de navegador novos no job de acessibilidade |

Capturas: [antes](design/capturas/experiencia-fiis-papel/antes/) e
[depois](design/capturas/experiencia-fiis-papel/depois/) (1366 e 390 px; sufixo `-z` é o layout Z; `rura11-*` são
as telas antigas no estado final). São PNG reduzidos a 64 cores: servem para ler a página, não para comparar pixel a pixel.

### Segunda rodada (28/12/2026), depois da junção com `feat/backend-fiis-papel-evolucao`

- Radar de crédito no contrato novo (CRA cruzado como o CRI) e situação do fundo lida da API.
- Ficha: série mensal de resultado e distribuição, resultado trimestral declarado à CVM, eventos de crédito com
  documento, conciliação do mês do informe e histórico trimestral da carteira (lista de informes e versões).
- Comparador: carteiras na mesma data-base e resultado e distribuição no mesmo mês.

O detalhe, o que ficou de fora e as divergências achadas nos contratos estão no
[roteiro](ROTEIRO-experiencia-fiis-papel.md). Tudo continua verificado só com a API de amostras.

## 5. Como foi verificado

- `npm test`: 416 testes, 416 passam. `npm run build`: compila.
- Sequência do job `acessibilidade` rodada localmente com o Chrome de teste, sobre a API de amostras: `axe`,
  `fiis-papel-navegador`, `papel-catalogo-navegador`, `papel-ficha-navegador`, `papel-comparar-navegador`,
  `piloto-navegador`, `painel-evidencias-navegador`, `privacidade-lista`, `leitura` e `teclado`: os dez com saída 0.
- Duas revisões independentes, por quem não escreveu o código:
  - honestidade dos dados e aderência ao contrato (records Java e migrações): seis achados, todos corrigidos e
    cobertos por `frontend/honestidade-papel.test.mjs`; a amostra de teste foi alinhada ao contrato;
  - acessibilidade, teclado, celular, impressão e regressão do RURA11: axe sem violações em 84 combinações de rota,
    largura, layout e `<details>`; teclado e uso sem JavaScript conferidos; achados de 320 px, texto mínimo,
    impressão e foco do topo no layout Z corrigidos.
- `piloto-navegador` (telas do RURA11, não alteradas) oscilou na máquina local: falhou em 5 de 9 execuções, sempre no
  clique de `/risco` para o dossiê, com a máquina sob carga de outros processos. Passou na execução final. A causa não
  foi isolada.

## 6. Limitações reais

- Nada foi conferido contra o backend real com informes importados: só contra a API de amostras, com dados fictícios.
  Os validadores de radar e conciliação são estritos; a revisão não achou resposta legítima que eles recusariam, mas
  isso foi lido no código, não exercitado.
- Histórico mensal: a tela existe e fica desligada (`FUNDO_PAPEL_HISTORICO=1`) até haver endpoint (seção 2).
- Resultado e distribuição: a ficha lê a série mensal e o resultado trimestral que a API serve. A peça
  `QualidadeDividendo`, feita antes do contrato real, continua no repositório sem uso.
- O comparador de informe mais recente não lê o campo `lacunas` da API; o caso "trimestral sem posições" é deduzido
  de `posicoes === 0`. O catálogo e o radar já leem os campos da API.
- Um item fora do formato na lista da API (ticker ou URL de fonte inválidos) faz o catálogo inteiro cair para o cadastro
  conferido sem números. É a regra de identidade da seção 1.1, com esse alcance.
- Comparador no celular: cabem dois fundos por vez; os outros aparecem rolando a região da tabela.
- Impressão: os `<details>` fechados saem fechados; a faixa de navegação do site sai impressa.
- Não verificado: leitor de tela real, Safari e Firefox (os testes usam Chrome), alto contraste forçado, zoom só de
  fonte. Texto de gráfico fica abaixo de 12 px a 320 px de largura.
- A amostra do radar dos fundos sem modelo próprio não conversa com a carteira da mesma ficha (contagens diferentes).
  São dados fictícios de teste.
- Mudanças fora das telas de FIIs de papel: `frontend/fundos-papel.test.mjs` deixou de exigir exatamente nove fundos
  (o catálogo aceita o que a API serve, com identidade conferida), e `app/ousado/relatorio.css` ganhou duas regras de
  foco para a faixa do topo no layout Z.

