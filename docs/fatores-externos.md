# Fatores externos

Séries oficiais, de licença aberta, que descrevem o ambiente em que os devedores do RURA11 operam: a fase do ENSO no
Pacífico, preços internacionais de insumos, energia e produtos agrícolas, o diesel S10 por UF e a safra por UF e
cultura. O painel `/risco` consulta o catálogo e uma janela curta dos pontos de RONI, ureia, DAP e Brent. Cada ponto preserva
período, versão, fonte e licença; a variação só aparece entre meses consecutivos de uma mesma série de preços.
Diesel e safra entram pelo recorte documentado no dossiê. Série sem dado importado ou API indisponível não ganha
valor fixo, estimativa ou zero.

**O que estas séries não fazem.** Não dizem o efeito de um fator sobre um devedor nem sobre o fundo. El Niño forte
não é seca no município do devedor; ureia mais cara na Pink Sheet não é custo contratado no Brasil; diesel médio da
UF não é o frete de uma operação. A ligação de um fator a um devedor continua exigindo evidência própria (localização
da lavoura, cultura, fase da safra, contratos), como pede [painel-credito.md](painel-credito.md). A API devolve só a
série, a fonte e a licença; o campo `aviso` repete isso em toda resposta.

## Séries

| Código | O quê | Fonte | Licença | Atualização da fonte |
|---|---|---|---|---|
| `enso-oni` | Oceanic Niño Index, anomalia (°C) por trimestre móvel, e a condição (El Niño ≥ +0,5; La Niña ≤ -0,5; Neutro) | [NOAA CPC, `oni.ascii.txt`](https://www.cpc.ncep.noaa.gov/data/indices/oni.ascii.txt) | Domínio público ([aviso do NWS](https://www.weather.gov/disclaimer)) | Mensal (até o dia 5); os últimos valores podem mudar por até dois meses |
| `enso-roni` | Relative ONI, o índice que o CPC usa desde 2026 para o monitoramento oficial; mesma regra de condição | [NOAA CPC, `RONI.ascii.txt`](https://www.cpc.ncep.noaa.gov/data/indices/RONI.ascii.txt) | Domínio público | Mensal |
| `enso-prob-el-nino`, `enso-prob-neutro`, `enso-prob-la-nina` | Previsão oficial de probabilidade (%) de cada fase para os 9 trimestres móveis seguintes; recorte = mês de emissão | [NOAA CPC, ENSO Probabilities](https://www.cpc.ncep.noaa.gov/products/analysis_monitoring/enso/roni/probabilities/) | Domínio público | Mensal (2ª quinta-feira) |
| `pink-ureia`, `pink-dap`, `pink-cloreto-potassio`, `pink-brent`, `pink-soja`, `pink-milho`, `pink-algodao`, `pink-acucar` | Preço mensal em US$ correntes desde 1960, com a unidade e a especificação impressas na planilha | [Banco Mundial, `CMO-Historical-Data-Monthly.xlsx`](https://www.worldbank.org/en/research/commodity-markets) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | Mensal (início do mês) |
| `anp-diesel-s10` | Preço médio mensal de venda do diesel S10 por UF (R$/litro) e o número de coletas | [ANP, Série Histórica de Preços de Combustíveis](https://www.gov.br/anp/pt-br/centrais-de-conteudo/dados-abertos/serie-historica-de-precos-de-combustiveis), arquivos "dados semanais agrupados mensalmente" de diesel e GNV | Dados abertos federais ([Decreto 8.777/2016](https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2016/decreto/d8777.htm), art. 2º, III) | Mensal |
| `conab-area`, `conab-producao`, `conab-produtividade` | Área plantada (mil ha), produção (mil t) e produtividade (t/ha) por UF, cultura e safra, no levantamento mais recente de cada ano agrícola | [Conab, Portal de Informações, `LevantamentoGraos.txt`](https://portaldeinformacoes.conab.gov.br/download-arquivos.html) | [CC BY-ND 3.0](https://creativecommons.org/licenses/by-nd/3.0/deed.pt_BR) (ver [fontes.md](fontes.md#fatores-externos--licenças-conferidas-em-07122026)) | Mensal (levantamento de safra) |

### Regras de cada série

- **ENSO (ONI e RONI).** Grava a coluna `ANOM` como o CPC publica e o rótulo da condição pelo limiar oficial de
  ±0,5 °C, com igualdade (0,5 é El Niño). É a condição do **trimestre**, não um episódio: o CPC só chama de episódio
  cinco trimestres móveis seguidos além do limiar, e o projeto não calcula episódio. A referência é o primeiro dia do
  mês do meio do trimestre (`DJF 2025` = 2025-01-01; `NDJ 2026` = 2026-12-01). O ONI continua publicado, mas o CPC
  passou a usar o RONI no monitoramento e na verificação da previsão (NWS Public Information Statement 26-05); as duas
  séries ficam, e a fonte primária para a fase atual é o RONI.
- **Probabilidades do ENSO.** O CPC não publica essa tabela em arquivo de dados; ela é lida da tabela HTML da página,
  com regras estritas (id da tabela, legenda com o mês de emissão, as quatro colunas na ordem conhecida, trimestres em
  sequência, as três chances somando 100 ± 1). Qualquer mudança de layout recusa a página em vez de gravar errado. O
  recorte é `emitida em AAAA-MM`: previsões de meses diferentes ficam lado a lado, sem se sobrescrever.
- **Pink Sheet.** O produto é achado pelo nome da coluna na aba "Monthly Prices" e a especificação pelo começo do texto
  na aba "Description" (a planilha diz quando a especificação mudou: a ureia é f.o.b. Oriente Médio desde mar/2022,
  antes Mar Negro; o cloreto de potássio é CFR Brasil desde jan/2020, antes f.o.b. Vancouver). Mês com reticências é
  mês sem preço e fica de fora. Os números são guardados com até seis casas, porque o XML da planilha grava o binário
  (`71.099999999999994` para 71,1). Sem conversão de moeda nem de unidade. A URL da planilha muda a cada edição; o
  importador a tira da página "Commodity Markets".
- **Diesel S10 (ANP).** Cada linha do arquivo é um preço coletado num posto numa data. O valor gravado é a **média
  aritmética simples** dos preços de venda com produto exatamente `DIESEL S10` coletados no mês, por UF, com três
  casas e o número de coletas (`observacoes`). Não é ponderada por volume nem por posto, e não é a média do
  levantamento semanal que a ANP publica em outra página: é calculada aqui a partir das coletas abertas. O produto
  `DIESEL` (o S500) não entra, nem o GNV. Unidade diferente de `R$ / litro` numa linha de S10 recusa o arquivo. Os
  nomes dos arquivos mensais não seguem um padrão (`precos-diesel-gnv-01.csv`, `11-diesel-gnv.csv`, um sem extensão);
  o importador pega os links de diesel da página e tira o mês das datas de coleta, não do nome.
- **Conab.** O arquivo traz todos os levantamentos de cada ano agrícola desde 2017/18; fica só o mais recente de cada
  ano (o 12º, para os anos fechados). Os números são os impressos, sem conta. Linha com área e produção zeradas (a UF
  não tem estimativa para aquela cultura e safra) fica de fora; a produtividade fica de fora quando a área é zero. O
  recorte é `UF · produto · safra` (por exemplo `MT · MILHO · 2ª SAFRA`) e o período, `2025/26 · 12º LEV`. A
  referência é só para ordenar: 1º de julho do primeiro ano para `2025/26`, 1º de janeiro para o ano único das
  culturas de inverno (`2025`).

### Proveniência, idempotência e revisões

Cada arquivo lido vira uma linha de `fator_documento`: URL oficial, SHA-256 e tamanho dos bytes lidos, data da
coleta e a licença declarada pela fonte (V19). O mesmo arquivo (mesma URL e mesmo SHA-256) é registrado uma vez só.

Cada ponto aponta o documento de onde saiu. Reimportar não duplica: um ponto com o mesmo período, valor, rótulo e
número de observações do último gravado é ignorado. Diferente da CVM, estas fontes revisam o que já publicaram (o CPC
avisa que o ONI recente muda; a Pink Sheet de dez/2026 corrigiu o milho de outubro). Um valor diferente vira a
**versão seguinte** do ponto, com o documento novo, e a anterior fica guardada. A API serve a última versão e diz qual
é (`versao`). Os testes de integração cobrem os dois casos (`FatoresExternosIT`).

## API

- `GET /api/fatores`: o catálogo. Todas as séries (importadas ou não), cada uma com fonte, licença, unidade,
  especificação, método, número de pontos e de recortes, primeira e última referência, último período e última coleta;
  e as lacunas, com o motivo.
- `GET /api/fatores/{serie}?desde=AAAA-MM[-DD]&recorte=...`: os pontos (última versão), cada um com período,
  referência, recorte, valor, rótulo, observações, versão e o documento de origem (URL, coleta, SHA-256, licença).
  Série fora do catálogo: 404; `desde` em outro formato: 400; série do catálogo ainda não importada: lista vazia.

## Lacunas

| Assunto | Por que não entrou (conferido em 07/12/2026) |
|---|---|
| ENSO pelo INMET, como segunda fonte | O INMET publica o ENSO em notícias e boletins (texto e PDF), sem série nem arquivo legível por máquina; o portal recusou a conexão automatizada. Os boletins do INMET citam o monitoramento do NOAA/CPC, que é a fonte primária usada aqui. A página do INMET continua citada no painel como leitura. |
| Probabilidades do ENSO em arquivo de dados | O CPC só publica a tabela em HTML (arquivo mensal desde abr/2026). Entrou com leitura estrita da tabela; a previsão do IRI não é usada. Se o CPC passar a publicar CSV ou texto, trocar a leitura. |
| Calendário de plantio e colheita da Conab | Só em PDF (publicação "Calendário de Plantio e Colheita de Grãos no Brasil" e tabelas dentro dos boletins). Transcrever seria derivar, e a licença declarada pela Conab (CC BY-ND 3.0) não permite derivações. |
| Safra 2026/27 | O `LevantamentoGraos.txt` (modificado em 06/12/2026) termina no 12º levantamento de 2025/26; os levantamentos de 2026/27 estão só nos boletins em PDF. Entram quando o arquivo de dados os trouxer. |
| Preços agrícolas no Brasil e cotações | Fora por decisão do projeto: a B3 veda a redistribuição de preços ([fontes.md](fontes.md#preço-de-bolsa--licença-consultada-em-05122026-fase-6)) e o Cepea ficou de fora pelo mesmo critério, sem conferência própria da licença dele. |

## Como rodar

```sh
./scripts/importar-fatores.sh                 # todas as fontes, diesel desde 2023
./scripts/importar-fatores.sh enso pinksheet  # só as pedidas
./scripts/importar-fatores.sh anp 2026        # diesel só com os arquivos de 2026 em diante
```

Um arquivo por vez, com 1,5 s de pausa entre downloads e limite de 64 MB por arquivo. Um arquivo que falha não impede
os outros; a execução termina com erro se algum falhou. Para ler de um diretório local (mesmos nomes dos arquivos
oficiais, os da ANP numa pasta por ano como no endereço, por exemplo `2026/11-diesel-gnv.csv`, mais
`enso-probabilidades.html`, `commodity-markets.html` e `anp-serie-historica.html`), passar
`--fatores.dir=<dir>` ao backend.

Frequência sugerida: uma vez por mês, depois da segunda quinta-feira (probabilidades do CPC) e da primeira semana (ONI,
RONI, Pink Sheet). Nada é agendado.

### Na AWS (não executado)

A V19 entra na próxima subida da API (o Flyway a aplica). Depois dela, pelo Run Command do SSM, da máquina do dono:

```sh
aws ssm send-command --profile deolho --region us-east-2 \
  --document-name AWS-RunShellScript \
  --instance-ids i-06c3cc8afa2b40ebe \
  --comment "importar fatores externos" \
  --timeout-seconds 600 \
  --parameters '{"commands":["cd /opt/deolhofundo && ./scripts/importar-fatores.sh"],"executionTimeout":["3600"]}' \
  --query Command.CommandId --output text
```

E a saída, com o id devolvido:

```sh
aws ssm get-command-invocation --profile deolho --region us-east-2 \
  --instance-id i-06c3cc8afa2b40ebe --command-id <id> --query '[Status,StandardOutputContent]' --output text
```

O diesel desde 2023 baixa cerca de 47 arquivos de ~4 MB; a primeira carga leva alguns minutos.

## Execução real (07/12/2026)

Primeira carga contra os endereços oficiais, num PostgreSQL descartável (a base local de desenvolvimento não recebeu a
V19, para não adiantar migração em relação aos outros branches). 52 arquivos lidos, nenhum falhou:

| Série | Pontos | Recortes | Primeira referência | Último período |
|---|---|---|---|---|
| `enso-oni` | 922 | — | DJF 1950 | SON 2026 (anomalia 2,73 °C, El Niño) |
| `enso-roni` | 922 | — | DJF 1950 | SON 2026 (2,15 °C, El Niño) |
| `enso-prob-*` (3 séries) | 9 cada | emitida em 2026-11 | OND 2026 | JJA 2027 (El Niño 6%, Neutro 61%, La Niña 33%) |
| `pink-*` (ureia, cloreto de potássio, Brent, soja, milho, algodão, açúcar) | 803 cada | — | 1960M01 | 2026M11 |
| `pink-dap` | 719 | — | 1967M01 (antes, reticências) | 2026M11 |
| `anp-diesel-s10` | 1.269 (47 meses × 27 UFs) | 27 | 2023-01 | 2026-11 |
| `conab-area`, `conab-producao` | 1.140 cada | 239 | 2017 | 2025/26 · 12º LEV |
| `conab-produtividade` | 1.139 | 239 | 2017 | 2025/26 · 12º LEV |

Conferências: ureia 420,0 → 414,4, DAP 803,1 → 779,8 e Brent 125,0 → 95,3 (out → nov/2026) foram conferidos na Pink Sheet de 02/12/2026. Diesel S10 de nov/2026
no AC: 8,201 R$/l em 39 coletas, igual à média do mesmo arquivo calculada à parte (Python, `csv` da biblioteca
padrão); gravados também MT 7,528 (229 coletas) e SP 7,295 (3.847). Soja de MT em 2025/26, 12º levantamento: 51.621,6 mil t, como no arquivo.

A segunda execução, logo depois, leu os mesmos 52 arquivos e gravou 0 ponto novo e 0 revisado.
