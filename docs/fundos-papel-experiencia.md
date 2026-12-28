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
```

Os dados que esses comandos mostram são fictícios e marcados como tal. Nada nesta rodada foi conferido contra a API
real com os informes oficiais importados.
