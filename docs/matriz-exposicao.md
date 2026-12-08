# Dossiê de devedores e matriz de exposição

O dossiê junta, para cada devedor do RURA11, o que os documentos dizem dele: quem é (o nome em cada fonte, o tipo, os
códigos dos títulos e a securitizadora segundo cada fonte), quanto pesa na carteira (cada linha da carta, com a
página), o que aconteceu com o crédito (eventos com o trecho literal do documento) e a quais fatores externos
([fatores-externos.md](fatores-externos.md)) um atributo declarado o liga. As divergências entre fontes ficam ao lado,
sem resolver.

**O que o dossiê não faz.** Não mede impacto nem estima perda. "Exposto" quer dizer só que um documento declara uma
cultura, um setor ou uma UF que a regra liga ao fator. "Em atraso" e "Adimplente" são o campo `<Situacao>` do Informe
Mensal na data-base, não perda nem quitação. Atributo que nenhum documento declara fica ausente: a célula diz "não dá
para saber", nunca "não exposto". Vínculo provável continua provável (o código do título é confirmado só na DF; a
ligação da linha da carta ao código é da conciliação). As respostas da API trazem o campo `aviso`, como `/api/fatores`.

## Fontes

| Arquivo | O que é | Onde fica |
|---|---|---|
| `inventario.json` | Os 57 devedores da carta de out/2026 (Fundos.NET 1385016, pp. 11–12), com o histórico de dez/25 a out/26, o tipo e a base do tipo (DF de 30/06/2026, 1329258), os códigos, a securitizadora segundo a DF e a CDA, as culturas citadas e as inconsistências entre fontes; cada valor com o documento e a página (ou o nó do XML da CDA) | Fora do repositório (`~/Documents/de-olho-no-fundo-dados/devedores-2026-12/`); recorte de 14 devedores em `backend/src/test/resources/devedores/` |
| `documentos.json` | Para cada emissão de empresa ou cooperativa: a emissão no Fundos.NET (achada pelo `<CodigoNegociacaoMercadoSec>` do Informe Mensal), o Informe mais recente, a lista de documentos com a data de entrega e trechos literais de fatos relevantes, comunicados e atas | Idem |
| `<id>.xml` | O Informe Mensal de CRA/CRI de cada emissão (40 arquivos) | Idem |
| `classificacao-trechos.csv` | A leitura, feita à mão, de cada trecho: o tipo de evento que ele sustenta (ou nenhum, com o motivo), a data do fato quando o trecho a diz e o recorte literal | `backend/src/main/resources/devedores/`, versionado com o código |

Pessoas físicas: só o que a carta, a CDA e a DF do próprio fundo trazem. Nenhuma busca externa, CPF ou endereço; o
levantamento de documentos de emissão não as inclui. Fundos investidos (cotas de Fiagro): os devedores finais do
veículo não estão nos documentos lidos.

### Ligação entre as fontes

A entrada do levantamento liga ao devedor do inventário **pelo código do título**, nunca pelo nome. Código que
apareça em dois devedores, ou entrada cujos códigos liguem a dois devedores, recusa a importação. Entradas cujo código
não está na carta de out/2026 ficam de fora e são listadas no log (no levantamento de 07/12/2026: Agrológica,
CRA02200ENW; Agrosecpac Serrados, CRA02300F4I, cuja relação com "Fiagro Agrosepac" não está documentada; Tecnomyl,
CRA022008HL).

A busca no Fundos.NET de cada devedor fica registrada como **localizado**, **não localizado** (Leal, CRA02300ID5, e
Solinftec, CRA02500A1B: o dossiê diz "não localizado" e não infere nada), **não pesquisado** (sem código, como Usina
Batatais, ou código sem entrada no levantamento, como a CPR de Vilas Boas) ou **fora do escopo** (pessoa física ou
fundo investido).

## Eventos de crédito

| Tipo | De onde sai |
|---|---|
| `em_atraso` | `<Situacao>Em atraso</Situacao>` do Informe Mensal |
| `adimplente_informado` | `<Situacao>Adimplente</Situacao>` do Informe Mensal |
| `nao_pagamento` | Trecho que diz que um pagamento não foi feito, ou foi parcial (fato relevante, ata, carta do gestor, DF) |
| `vencimento_antecipado` | Trecho que diz que o vencimento antecipado foi caracterizado ou declarado |
| `resgate_antecipado` | Trecho que diz que o resgate antecipado foi efetivado ou anunciado (a observação diz qual) |
| `renegociacao` | Trecho que aprova novo cronograma, carência ou incorporação ao saldo devedor |
| `waiver` | Trecho que aprova a não declaração do vencimento antecipado, com ou sem condição |
| `recuperacao_judicial` | Trecho que cita o pedido ou o andamento da recuperação judicial |

- **Informe Mensal.** A situação sai do XML, série a série; quando o XML não está no diretório, sai do JSON e o evento
  leva a nota "XML do Informe não lido". XML e JSON com situações diferentes recusam a importação. Os campos de
  direitos creditórios (`DirCredVencidosNaoPagos`, `VlrTotalParcelasAtraso`) são **da emissão**: quando o Informe tem
  mais de uma série, o evento leva a nota com as séries (Agro Norte: o Informe 1394582 cobre CRA0230060P, a do fundo,
  e CRA0230060Q; os R$ 90.481.279,17 vencidos e não pagos são das duas, com `<Situacao>Adimplente</Situacao>` nas duas).
- **Trechos.** Cada trecho destacado no levantamento tem de ter uma linha na classificação; trecho sem linha, recorte
  que não está no trecho ou linha sem trecho recusam a importação. Nada é classificado por palavra-chave. Trechos de
  pauta de assembleia (edital de convocação), de anuência para venda de imóvel ou de um banco depositário liquidado
  ficam como "documentos sem evento", com o motivo.
- **Datas.** `dataBase` ordena a linha do tempo: a competência no Informe; a data do fato quando o trecho a diz
  (Dacalda, resgate "a ser realizado em 24 de novembro de 2026"); senão a entrega no Fundos.NET. Cartas e DF do fundo
  não têm data de entrega no levantamento: a data-base é o fim do mês da carta ou a data da DF, escrita na
  classificação.
- **Situação informada e último evento não se misturam.** A lista mostra as duas coisas separadas: o `<Situacao>` do
  Informe mais recente de cada código, com a data-base, e o evento mais recente que não é do Informe. A Dacalda aparece
  com "Adimplente" no Informe de 10/2026 e, ao lado, o vencimento antecipado e o resgate anunciado de novembro; a
  data-base do Informe é anterior ao fato relevante de 23/11/2026.

Idempotência: reimportar os mesmos arquivos não grava evento nem trecho em dobro (chave natural: devedor, documento,
tipo, código e trecho). Identidade, linhas, atributos e divergências são o retrato do inventário importado por último;
eventos não são apagados por um inventário novo.

## Matriz de exposição

Fatores (as séries são as de `/api/fatores`):

| Fator | Séries |
|---|---|
| `enso` | `enso-roni` (fonte primária da fase), `enso-oni`, `enso-prob-*` (primeiro trimestre da previsão mais recente) |
| `soja`, `milho`, `algodao`, `acucar` | `pink-soja`, `pink-milho`, `pink-algodao`, `pink-acucar` (último mês e o anterior) |
| `fertilizantes` | `pink-ureia`, `pink-dap`, `pink-cloreto-potassio` |
| `diesel` | `anp-diesel-s10`, recorte = cada UF declarada |
| `safra` | `conab-producao`, recorte = UF · produto da cultura declarada; valores como a Conab imprime, sem conta (CC BY-ND) |

Brent fica fora da matriz: nenhum atributo documentado liga um devedor ao petróleo; o canal documentado é o diesel.

### Regras

Cada célula é **exposto** (regra e documento do atributo), **não exposto pela regra** ou **não dá para saber** (com o
que falta). As regras valem nesta ordem; a primeira que se aplica decide.

| Regra | Fator | Atributo que liga | Exposto | Não exposto pela regra | Não dá para saber |
|---|---|---|---|---|---|
| V0 | todos | Tipo = fundo | — | — | Sempre (falta: devedores finais do fundo investido) |
| E1 | enso | Setor de produtor rural ou cooperativa + cultura declarada + UF declarada | UF no Sul, Norte, Nordeste ou Centro-Oeste (a fonte: [Mapa, El Niño Agro](https://www.gov.br/agricultura/pt-br/campanhas/el-nino-agro): "Sul (RS, SC, PR) – excesso de chuvas"; "Norte e Nordeste – estiagem e risco de incêndios"; "Centro-Oeste – gestão de janela e estresse térmico") | Setor declarado de outra atividade | Sem cultura ou sem UF; UF só no Sudeste ("Sudeste – padrão variável", e a fonte separa "o norte do Sudeste": falta a localização dentro da UF) |
| G1 | soja, milho | Cultura declarada | Cultura = soja (milho) | Culturas declaradas sem soja (milho); setor sem cultura fora dos agrícolas | "Grãos" sem dizer quais (falta: qual grão); setor agrícola sem cultura |
| A1 | algodao | Cultura declarada | Cultura = algodão | Culturas declaradas sem algodão | Setor agrícola sem cultura |
| S1 | acucar | Setor declarado | Setor com "Açúcar" (Açúcar e Etanol) | Setor e culturas sem açúcar nem cana | Cultura cana sem setor de açúcar (falta: destino da cana); setor agrícola sem cultura |
| F1 | fertilizantes | Setor declarado | Setor = Insumos Agrícolas (a carta não separa fertilizantes de outros insumos) | — | — |
| F2 | fertilizantes | Setor + cultura | Setor de produtor rural com cultura declarada (fertilizante como custo; preço internacional não é custo contratado) | Outros setores | Produtor sem cultura; cooperativa e revenda (falta: o que produz ou revende) |
| D1 | diesel | UF declarada | Cada UF da coluna "Região" da carta | — | Região "Diversas" (falta: UF) |
| C1 | safra | Cultura + UF | Cultura do levantamento de grãos da Conab (algodão, soja, milho, arroz, feijão, trigo, sorgo) em UF declarada | Culturas fora do levantamento de grãos (uva, melão, citros, café, cacau, cana, eucalipto) | "Grãos" sem dizer quais; setor agrícola sem cultura; cultura sem UF |
| X0 | todos | — | — | Setor declarado que a regra não liga ao fator | Atributo ausente em setor em que ele importaria (produtor rural, cooperativa, trading, revenda) |

Nenhum documento diz se a lavoura é irrigada ou de sequeiro; E1 não distingue. "UF declarada" é a região da linha na
carta, não sede nem município. Uma célula exposta pode vir sem valor quando a série não tem ponto naquele recorte (a
Conab só tem as culturas e UFs do arquivo; o recorte de teste da ANP só tem AC, AP e MG).

### Resultado com o levantamento de 07/12/2026

Importação completa (57 devedores, num PostgreSQL de teste, `DossieDevedoresIT.levantamentoCompleto` com
`DEVEDORES_DADOS`):

| Fator | Exposto | Não exposto pela regra | Não dá para saber |
|---|---|---|---|
| enso | 10 | 23 | 24 |
| soja | 0 | 24 | 33 |
| milho | 0 | 24 | 33 |
| algodao | 4 | 29 | 24 |
| acucar | 8 | 24 | 25 |
| fertilizantes | 17 | 17 | 23 |
| diesel | 38 | 0 | 19 |
| safra | 4 | 24 | 29 |
| **Total (456 células)** | **81** | **165** | **210** |

Nenhum devedor declara soja ou milho: a carta escreve "Grãos" sem dizer quais (9 devedores). Busca no Fundos.NET: 34
localizados, 2 não localizados, 2 não pesquisados, 19 fora do escopo (5 pessoas físicas e 14 fundos; a Portal Agro,
que o inventário classifica como fundo, tem a emissão antiga localizada). 35 devedores têm ao menos um evento, 75 no total (35
Informes Adimplente, 3 Informes Em atraso, 14 não pagamentos, 11 waivers, 5 recuperações judiciais, 4 renegociações, 2
resgates antecipados, 1 vencimento antecipado); 14 trechos ficaram como documento sem evento. 62 divergências entre
fontes em 29 devedores. Reimportar gravou 0 evento novo.

## API

- `GET /api/devedores`: o aviso, os arquivos importados (SHA-256 e data de geração), os fatores, as regras, as
  contagens e, por devedor, a exposição (soma das linhas impressas, feita aqui, com as páginas), a busca no Fundos.NET,
  a situação informada de cada código, o último evento e o estado de cada célula. Ordem: do maior valor impresso para o
  menor.
- `GET /api/devedores/{chave}`: o dossiê. A chave é a mesma da linha do tempo (`/api/fundos/rura11/devedores/{chave}/
  linha-do-tempo`): o nome impresso sem acento, espaço nem pontuação. Chave fora do formato: 400; fora do inventário:
  404.

## Como rodar

```sh
FUNDO_DEVEDORES_DADOS=~/Documents/de-olho-no-fundo-dados/devedores-2026-12 ./scripts/importar-devedores.sh
```

Não vai à rede. Os fatores externos são importados à parte (`./scripts/importar-fatores.sh`); sem eles, as células
saem com o estado e sem valores. Na AWS: [deploy-aws.md](deploy-aws.md#próxima-atualização-v19-e-v20-fatores-externos-e-dossiê-de-devedores)
(não executado).

## Lacunas

- **CNPJ de devedor:** nenhum documento oficial lido o imprime (0 de 57).
- **Cultura:** declarada para 14 de 57 devedores; o resto fica "não dá para saber" nas regras que pedem cultura.
- **Leal e Solinftec:** emissão não localizada no Fundos.NET; os eventos da Leal vêm só das cartas do gestor.
- **Resgates anunciados:** Dacalda (24/11/2026) e a oferta de resgate da UISA não têm efetivação localizada nos
  documentos lidos; o primeiro fica como evento com a observação, a segunda como documento sem evento.
- **Devedores finais dos Fiagros investidos:** fora (regra V0).
- **Painel `/risco`:** o resumo usa `GET /api/devedores` e mostra a competência do inventário, mesmo que seja
  diferente da última carta. Para cada fator, lista até três posições documentadas pelo valor no fundo, com links
  aos dossiês. Não estima perda nem soma posições entre fatores. Sem inventário, o painel não inventa contagens.
