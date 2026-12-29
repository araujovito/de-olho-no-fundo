# Peças reutilizáveis dos FIIs de papel: radar de crédito, conciliação de carteira e qualidade do dividendo

Três componentes em `frontend/app/componentes/papel/`, para a ficha de qualquer fundo de papel. Nenhum traz ticker,
número ou nome fixo no código: tudo sai de `dados`. Os equivalentes do RURA11 (`app/risco/**`, `app/risco-*.mjs`,
`app/divergencias.jsx`) não foram alterados.

| Componente | De onde vem `dados` | Situação |
|---|---|---|
| `RadarCredito` | `GET /api/fundos/papel/{ticker}/radar-credito` | **contrato existente** ([api-radar-credito-fiis-papel.md](api-radar-credito-fiis-papel.md)) |
| `ConciliacaoCarteira` | `GET /api/fundos/papel/{ticker}/conciliacao` | **contrato existente** ([conciliacao-fii-papel-resumo-revisado.md](conciliacao-fii-papel-resumo-revisado.md)) |
| `QualidadeDividendo` | não há endpoint | **proposta** (seção 3); hoje a peça só mostra o estado "sem acompanhamento" |

## Como usar

```jsx
import RadarCredito from '../../componentes/papel/RadarCredito.mjs';
import ConciliacaoCarteira from '../../componentes/papel/ConciliacaoCarteira.mjs';
import QualidadeDividendo from '../../componentes/papel/QualidadeDividendo.mjs';

const radar = await consultar('/api/fundos/papel/' + ticker + '/radar-credito');
const conciliacao = await consultar('/api/fundos/papel/' + ticker + '/conciliacao');

<Caderno id="credito" titulo="Radar de crédito"><RadarCredito ticker={ticker} dados={radar.dados ?? null} modo={radar.modo} /></Caderno>
<Caderno id="conciliacao" titulo="Conciliação de carteira"><ConciliacaoCarteira ticker={ticker} dados={conciliacao.dados ?? null} modo={conciliacao.modo} /></Caderno>
<Caderno id="dividendos" titulo="Qualidade do dividendo"><QualidadeDividendo ticker={ticker} dados={null} /></Caderno>
```

- Cada componente devolve o **conteúdo** de uma seção (sem `<section>` nem `h2`); quem usa embrulha em `Caderno`.
  Subtítulos internos são `h3`.
- Os arquivos são `.mjs` com `createElement` (como `navegacao.mjs` e os gráficos), para o teste renderizar no Node.
  São componentes de servidor; não têm JavaScript de cliente. As tabelas longas ficam em `<details>`.
- `modo` é o de `consultar()` (`app/api.mjs`): `'api' | 'ausente' | 'erro' | 'sem-api'`. Sem `modo`, `dados` nulo
  vale como `'ausente'`.
- Estilos em `frontend/app/fundos-papel/pecas.css`, sob `.papel`. Situação é palavra dentro de carimbo, com três
  texturas: borda cheia, borda tracejada e hachura. Não há cor de alerta, ícone, cartão nem gráfico de pizza.
- A lógica de cada peça é pura e fica ao lado (`radar.mjs`, `conciliacao.mjs`, `dividendo.mjs`, `fontes.mjs`): uma
  função `validar…(dados, ticker[, modo])` devolve um estado discriminado e o componente só desenha a partir dele.

### Regras comuns de validação (`fontes.mjs`)

- `ticker` pedido malformado, resposta que não é objeto ou `dados.ticker` diferente do ticker pedido → `invalido`.
  Nada é desenhado: nenhum número, nome ou link.
- Fonte só é aceita com URL `https`, sem usuário e senha, em `dados.cvm.gov.br` ou `fnet.bmfbovespa.com.br`
  (`DOMINIOS_OFICIAIS`). Na conciliação e no radar, cada documento tem o seu domínio: informe no portal da CVM,
  relatório no Fundos.NET. Páginas de securitizadora, gestora ou imprensa não entram.
- Enum que a tela não conhece nunca é tratado como estado bom: vira "não verificado" ou "não reconhecido".
- Campo ausente aparece como "não divulgado", nunca como zero. Zero só aparece quando a fonte declarou zero.
- Estados comuns: `erro-consulta` ("Consulta não respondeu": "Não foi possível consultar esta seção agora. Nenhum
  valor foi estimado, e nenhuma amostra substituiu a fonte."), `sem-api` ("Consulta não configurada") e `invalido`
  ("Dados recusados": "Os dados recebidos para esta seção não passaram na conferência de identidade e de formato.
  Por isso nada é exibido, e nenhum número foi estimado no lugar.").

## 1. `RadarCredito`: contrato existente

`dados` é exatamente a resposta de `GET /api/fundos/papel/{ticker}/radar-credito` (DTO
`RadarCreditoFiiPapel.Radar`). A tela não pede `dataReferencia`: usa o último informe trimestral importado.

### O que a tela usa de cada campo

| Campo | Uso |
|---|---|
| `ticker` | conferido contra o ticker pedido; diferente → `invalido` |
| `aviso` | **obrigatório**; texto da API à vista logo abaixo das datas (`data-origem="api"`). Ausente → `invalido` |
| `fonteFii.dataReferencia`, `.versao` | "Carteira do fundo: informe trimestral de DD/MM/AAAA, versão N" |
| `fonteFii.fonteUrl`, `.dataEntrega`, `.coletadoEm`, `.arquivoSha256` | linha de proveniência; URL fora de `dados.cvm.gov.br` → `invalido` |
| `fonteCri.competencia` | "Declarações dos títulos: informes mensais de CRI de MM/AAAA"; mês diferente do trimestre → `invalido` |
| `fonteCri.fonteUrl`, `.coletadoEm`, `.arquivoSha256` | linha de proveniência; `fonteCri` nulo → "informes de CRI do mês não importados" |
| `situacaoFundo` | **não é lido**: a tela mostra sempre "Não verificado", qualquer que seja o valor |
| `cobertura.posicoesCriCra`, `.posicoesLigadas` | contagens; têm de bater com a lista de `posicoes`, senão `invalido` |
| `cobertura.valorCriCra`, `.valorLigado` | valores das posições do fundo, em reais |
| `cobertura.fracaoValorLigado` | número grande e barra (cheia = ligada, hachura = não ligada); nulo → "fração não calculada pela fonte"; fora de 0–1 → `invalido` |
| `posicoes[].ordem`, `.codigo`, `.tipo`, `.emissor`, `.valorFii`, `.vinculo` | tabelas recolhidas; `vinculo` desconhecido → "Vínculo não reconhecido" (conta como não ligada) |
| `posicoes[].evidencia.classe.estado` | só nas ligadas; desconhecido → "Não verificado" |
| `posicoes[].evidencia.lastro.estado` e os sete montantes | só nas ligadas; montantes numa tabela à parte, dita como "da emissão inteira" |
| `lacunas[]` | lista "Lacunas informadas pela fonte", uma frase por código; código desconhecido aparece dito como não reconhecido |
| `cnpjClasse`, `dataReferenciaSolicitada`, `registroCsv`, `cnpjEmissor`, `emissao`, `serie`, `evidencia.certificado`, `.registroGeral`, `classe.codigoIsin`, `classe.situacaoDeclarada`, `fonteFii.arquivosCsv`, `fonteCri.emissoes`, `.classes` | não exibidos nesta versão |

Evidência que venha numa posição não ligada é descartada. Posição ligada sem o lote mensal do seu tipo (`fonteCri` ou `fonteCra`, conforme `tipoInforme`) → `invalido`.

Desde a evolução do backend (`feat/backend-fiis-papel-evolucao`): `fonteCra` tem o mesmo formato de `fonteCri` e a sua própria linha de data e de proveniência; `conciliacaoRevisada` (código comprovado pela conciliação revisada do fundo) aparece na coluna "Declaração" da tabela de ligadas, com página e linha do relatório; resposta com `paginacao` não nula é recorte e vira `invalido` (a peça pede sempre o informe inteiro, sem filtro).

### Palavras de cada enum (textura do carimbo)

| `vinculo` | Palavra | Textura |
|---|---|---|
| `CONFIRMADO_CODIGO_CHAVE` | Ligada por código e chave | cheia |
| `SEM_CODIGO_DIRETO` | Sem código direto no informe | tracejada |
| `SEM_LOTE_CRA` | Sem informes de CRA importados no mês | tracejada |
| `SEM_REGISTRO_CRA` | Código sem registro nos informes de CRA | tracejada |
| `SEM_LOTE_CRI` | Sem informes de CRI importados no mês | tracejada |
| `SEM_REGISTRO_CRI` | Código sem registro nos informes de CRI | tracejada |
| `CODIGO_AMBIGUO` | Código em mais de um registro | hachura |
| `IDENTIDADE_DIVERGENTE` | Identidade divergente entre os documentos | hachura |

| `classe.estado` | Palavra | Textura |
|---|---|---|
| `ADIMPLENTE_DECLARADO` | Declarada adimplente | cheia |
| `EM_ATRASO_DECLARADO` | Declarada em atraso | hachura |
| `NAO_VERIFICADO` | Não verificado | tracejada |

| `lastro.estado` | Palavra | Textura |
|---|---|---|
| `SINAL_DECLARADO` | Sinal declarado no lastro | hachura |
| `SEM_SINAL_NOS_CAMPOS` | Sem sinal nos campos consultados | cheia |
| `NAO_VERIFICADO` | Não verificado | tracejada |
| `NAO_VERIFICADO_DIVERGENCIA` | Não verificado: campos divergentes | tracejada |

A textura separa "declarado", "não verificado" e "divergente ou com sinal". Não é escala de gravidade.

### Como a tela cumpre as regras do contrato

- **Duas datas à vista**, lado a lado, e a frase "Os dois documentos são do mesmo mês, mas não são uma medição
  simultânea. A declaração do título não é a situação de hoje."
- **Montantes do lastro são da emissão**: ficam só na tabela "Montantes declarados do lastro, por emissão", com a
  nota "Montantes da emissão inteira, em reais: não são do fundo nem da posição. Não se somam, e nenhum percentual é
  calculado." O código do radar não soma nenhum valor (há teste que varre o arquivo).
- **"Sem sinal" não é adimplência** e **declaração não prova pagamento ao fundo**: ditos nas notas das contagens.
- **Sem agregação por emissor ou devedor**: as três contagens são de posições (lotes do informe), por vínculo, por
  estado da classe e por estado do lastro. O emissor só aparece na linha da posição, com "Emissor informado não é
  devedor".
- **Cobertura não é risco**: "É cobertura da ligação documental, não medida de risco."
- **Lista longa**: resumo à vista; três tabelas em `<details>` fechados (ligadas, montantes do lastro, sem vínculo).

### Estados e textos

| Estado | Quando | Carimbo e texto |
|---|---|---|
| `nao-disponivel` | 404 (`modo='ausente'`) ou `dados` nulo | "Radar não disponível para este fundo". "O radar documental de crédito não está disponível para este fundo. Ele cruza a carteira que o fundo declara à Comissão de Valores Mobiliários (CVM) com as declarações mensais dos títulos. A falta do radar não indica que os títulos estão em dia nem que deixaram de pagar." |
| `sem-informe` | `fonteFii` nulo | "Sem informe trimestral importado". "Não há informe trimestral importado para este fundo, por isso o radar não tem posições para cruzar. O informe trimestral é a carteira que o fundo declara à Comissão de Valores Mobiliários (CVM). Nenhuma posição, cobertura ou declaração é exibida, e nada foi estimado." Mais o `aviso` e as lacunas |
| `com-dados` | resposta conferida | resumo e tabelas (acima) |
| `erro-consulta`, `sem-api`, `invalido` | ver regras comuns | |

### O que falta no contrato (não bloqueia a tela)

- **Lista de datas disponíveis**: o endpoint aceita `dataReferencia`, mas nada informa quais existem. Para um
  histórico do radar, sugiro `GET /api/fundos/papel/{ticker}/radar-credito/datas` → `["2026-09-30", …]`.
- **Link do documento de cada emissão**: `evidencia` traz certificado e registro, mas não a URL do informe de CRI
  daquela emissão. Hoje a tela aponta só para o ZIP mensal.

## 2. `ConciliacaoCarteira`: contrato existente

`dados` é exatamente a resposta de `GET /api/fundos/papel/{ticker}/conciliacao`:
`{ ticker, dataReferencia, situacao, resumo }`, com `resumo` nulo fora de `REVISADO`.

### Situações e mensagens (as sugeridas pelo backend)

| `situacao` | Carimbo | Textura | Números |
|---|---|---|---|
| `SEM_INFORME` | Sem informe trimestral importado | tracejada | nenhum |
| `SEM_CONCILIACAO` | Conciliação ainda não importada para esta data | tracejada | nenhum |
| `PENDENTE_REVISAO` | Conciliação aguardando revisão explícita | tracejada | nenhum |
| `REVOGADO` | Revisão revogada; resumo indisponível | hachura | nenhum |
| `FONTES_DIVERGENTES_OU_DESATUALIZADAS` | Fontes ou resultado alterados; nova verificação necessária | hachura | nenhum |
| `REVISADO` | Resumo revisado das fontes coletadas | cheia | resumo |
| qualquer outro valor | Situação não reconhecida; resumo não exibido | tracejada | nenhum |

Fora de `REVISADO` o estado é `sem-resumo`: a tela mostra a definição de conciliação, o carimbo, a data de
referência ("Data de referência: DD/MM/AAAA." ou "Não há data de referência: falta o informe trimestral.") e "O
resumo só aparece depois de uma revisão explícita das fontes. Nesta situação, nenhum número é exibido nem estimado."
Um `resumo` que venha junto é ignorado. **Nenhum zero aparece.**

`nao-disponivel` (404 ou `dados` nulo): carimbo "Conciliação não disponível para este fundo"; "A conciliação da
carteira não está disponível para este fundo. Ela depende de um leitor próprio para o relatório de cada gestor, que
ainda não existe para este fundo. Sem ela, esta seção não diz quanto da carteira declarada aparece no relatório." É
um estado diferente de `erro-consulta`.

Em todos os estados a peça começa com a definição: "Conciliação é a ligação de cada linha do relatório do gestor a um
título da carteira que o fundo declara à Comissão de Valores Mobiliários (CVM)."

### O que a tela usa de cada campo do resumo

| Campo | Uso |
|---|---|
| `resumo.ticker`, `.dataReferencia` | conferidos contra a resposta; diferentes → `invalido` |
| `fracaoInformeLigada` (0–1) | número grande ("82,00%") e barra: parte ligada cheia, parte não ligada hachurada |
| `aviso` | **obrigatório**; texto da API logo abaixo da barra, junto das métricas |
| `totalInformeReais`, `valorInformeLigadoReais`, `valorInformeNaoLigadoReais` | bloco "No informe trimestral, em reais"; as partes têm de fechar o total (1 centavo) e a fração tem de bater com elas |
| `lotesLigados`, `lotesSemChave`, `lotesSemLinha` | mesmo bloco |
| `totalRelatorioMilhoes`, `linhasAgrupadas`, `valorLinhasAgrupadasMilhoes` | bloco "No relatório do gestor, em milhões de reais" |
| `tranchesPorClasse` | "Tranches por classificação"; chave desconhecida soma em "Classe não reconhecida" |
| `divergencias[]` | tabela "Tranches divergentes": ordem no relatório, código, valor no relatório (R$ milhões) e no informe (R$); mais de 12 linhas → `<details>`. O tamanho da lista tem de ser igual a `tranchesPorClasse.DIVERGE` |
| `informe {versao,url,sha256,coletadoEm}` | proveniência; URL fora de `dados.cvm.gov.br` → `invalido` |
| `relatorio {documentoId,versao,url,sha256,coletadoEm}` | proveniência; URL fora de `fnet.bmfbovespa.com.br` → `invalido` |
| `versaoConciliacao`, `conteudoSha256`, `revisadoEm` | "Conciliação: versão N, SHA-256 …" e "Revisado em DD/MM/AAAA" |
| `informe.conteudoSha256` | não exibido |

Qualquer campo fora do contrato recusa o resumo inteiro (`invalido`).

- **Unidades distintas**: os valores do relatório (milhões de reais) e do informe (reais) ficam em blocos separados,
  cada um com a unidade no título. A tela diz "Os totais não são somados nem comparados aqui" e não calcula
  diferença entre as duas colunas da tabela de divergências.
- **Cobertura não é risco**: além do `aviso` da API, a frase fixa "Ligação por código não confirma igualdade de
  valor nem ausência de risco. Cobertura não é medida de risco." e a nota "A fração é sobre o valor em CRI e CRA do
  informe, que não é o patrimônio líquido do fundo."
- Sem divergência: "Nenhuma tranche classificada como divergente neste resumo. Isso não confirma igualdade de valor
  nas demais."

### O que falta no contrato (não bloqueia a tela)

- **Histórico**: o endpoint serve só a maior data trimestral. Para "datas anteriores", sugiro
  `GET /api/fundos/papel/{ticker}/conciliacao?dataReferencia=AAAA-MM-DD` ou uma lista de resumos revisados.
- **Motivo dos lotes sem linha** (`COMPROMISSADA`, `CODIGO_FORA_DO_RELATORIO`): existe no motor e não está no resumo.

## 3. `QualidadeDividendo`: PROPOSTA de contrato (não existe endpoint)

**Nada desta seção existe no backend.** O handoff lista "qualidade da distribuição" como frente futura. O formato
abaixo é o que o componente já aceita, para o responsável pelo backend decidir; hoje o uso real é `dados={null}`.

Proposta: `GET /api/fundos/papel/{ticker}/distribuicoes`.

| Campo | Tipo | Obrigatório | Uso |
|---|---|---|---|
| `ticker` | texto | sim | conferido contra o ticker pedido |
| `publicado` | booleano | sim | só `true` desenha números; qualquer outro valor → `nao-publicado` |
| `lidoAte` | data `AAAA-MM-DD` | sim | "fontes lidas até DD/MM/AAAA" |
| `fontesLidas[]` | `{ titulo, url, dataDocumento?, pagina? }` | ao menos uma com URL oficial | o que foi lido; sem isso "nenhum número" não quer dizer nada |
| `competencias[]` | lista | sim (pode ser vazia) | uma linha por mês |
| `competencias[].competencia` | `AAAA-MM` | sim | repetida ou malformada → linha descartada e contada |
| `competencias[].resultadoContabil` | `{ valor, fonte }` ou nulo | não | R$ por cota; pode ser negativo |
| `competencias[].caixa` | `{ valor, fonte }` ou nulo | não | R$ por cota; pode ser negativo |
| `competencias[].proventoDeclarado` | `{ valor, fonte }` ou nulo | não | R$ por cota; não pode ser negativo |
| `fonte` de cada número | `{ titulo, url, pagina?, dataDocumento? }` | sim | URL oficial; número sem fonte é descartado e contado |

Regras já implementadas: as três medidas não se somam e nenhuma razão entre elas é calculada; não há preço de bolsa,
rendimento percentual nem projeção; número sem fonte oficial não aparece e entra em "N números sem fonte oficial não
exibidos"; competência sem nenhum número com fonte é descartada e contada; ausente é "não divulgado".

O gráfico `frontend/app/graficos/papel/PecasGeradoDistribuido.mjs` mostra, por competência, resultado contábil (barra
cheia) e provento declarado (hachura), com tabela alternativa. O caixa fica só na tabela da peça.

| Estado | Quando | Carimbo e texto |
|---|---|---|
| `sem-fonte` | `dados` nulo (**hoje, em todos os fundos**) | "Sem acompanhamento". "O acompanhamento do que o fundo gerou e do que distribuiu ainda não existe para este fundo. Nenhum resultado, caixa ou provento foi lido para esta seção, e nada foi estimado. As fontes seriam as demonstrações financeiras, os avisos de rendimentos e os relatórios do gestor no Fundos.NET, o sistema em que os fundos publicam os documentos. Esta seção não mostra preço da cota em bolsa, rendimento percentual nem projeção." |
| `nao-publicado` | `publicado` diferente de `true` | "Em conferência, não publicado". "Existe coleta para este fundo, mas ela ainda está em conferência e não foi publicada. Nenhum número aparece aqui antes da revisão das fontes, e nada foi estimado no lugar." |
| `vazio-conferido` | lista vazia, ou todas as linhas descartadas | "Fontes lidas, sem números". "Nenhum resultado, caixa ou provento por cota encontrado nas fontes lidas até DD/MM/AAAA. Isso não significa que o fundo deixou de gerar resultado nem que deixou de distribuir." Mais as fontes lidas e a contagem de descartados |
| `com-dados` | ao menos uma competência com número e fonte | gráfico, tabela, descartados e fontes lidas |
| `invalido` | outro fundo, formato inesperado, sem `lidoAte` ou sem fonte lida | "Dados recusados" |

O que existe hoje e poderia alimentar a proposta: o informe mensal de FII da CVM já importado (não traz o resultado
por cota nem o provento por competência nos campos lidos). O que falta: leitura dos avisos de rendimentos e das
demonstrações financeiras no Fundos.NET, com página e documento de cada número, e a decisão sobre a unidade.

## Testes e conferência visual

- `frontend/pecas-papel.test.mjs` (`npm test`): lógica de todos os estados; recusa de dados de outro fundo; enum
  desconhecido; resposta malformada; ausência que não vira zero; render com `react-dom/server` conferindo que, sem
  dados, não há número, nome, link nem palavra de alarme; frases de até 30 palavras e siglas do glossário explicadas;
  links só para domínio oficial; nenhum ticker literal nos componentes.
- `frontend/scripts/amostras-fiis-papel-pecas.mjs`: respostas **fictícias** no formato real dos dois endpoints
  (`amostraPecasPapel(caminho)`: objeto, `null` para 404, `undefined` quando o caminho não é destas rotas), mais o
  conjunto fictício do dividendo no formato proposto.
- `frontend/scripts/papel-pecas-estatico.mjs <pasta> [--navegador]`: gera um HTML estático **fora do site**, com a
  faixa "DADOS FICTÍCIOS DE TESTE", os três componentes em 19 casos, capturas em 1366 e 390 px nos layouts atual e Z
  e o axe-core. Não existe rota pública com dados fictícios.

```sh
cd frontend
node --test pecas-papel.test.mjs
NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox node scripts/papel-pecas-estatico.mjs /tmp/pecas --navegador
```

## Limitações

- O radar e a conciliação só foram exercitados com respostas fictícias no formato do contrato; falta a conferência
  contra a API real com os arquivos oficiais.
- As tabelas do radar não têm filtro por texto: a separação é por grupo (ligadas, montantes, sem vínculo), sem
  JavaScript.
- A peça de dividendo nunca recebeu dado real.

## Três peças sobre contratos já servidos (rodada 2)

Resultado trimestral, eventos de crédito e conciliação por competência. As três recebem `{ ticker, dados, modo }`
como as outras, devolvem o conteúdo de uma seção e aceitam `nivel` (3 ou 4), o nível dos subtítulos internos: 3 num
caderno próprio, 4 quando entram sob um `h3` de outro caderno. Nenhuma fixa ticker. A verdade do formato é o record
Java citado em cada uma.

### Resultado trimestral (`ResultadoTrimestral.mjs` + `resultado-trimestral.mjs`)

`GET /api/v1/fundos/papel/{ticker}/dividendos/trimestral?de=AAAA-MM&ate=AAAA-MM`
(`ResultadosTrimestraisFii.Serie`). `de` e `ate` são obrigatórios, em meses de fechamento, até 12 trimestres. A
resposta não repete o intervalo: `caminhoDoResultadoTrimestral(ticker, referencia, quantos = 8)` monta a consulta sem
relógio, a partir de uma data que a ficha já tem (a do informe trimestral).

| Campo | Uso na tela |
|---|---|
| `ticker` | conferido contra o ticker pedido; outro fundo → "Dados recusados" |
| `unidade` | tem de ser `BRL`; outra unidade → "Dados recusados" |
| `trimestres[].dataReferencia` | linha da tabela; tem de ser fim de trimestre e não pode repetir |
| `trimestres[].versao` | "versão N" ao lado do documento e na lacuna |
| `trimestres[].situacao` | `DECLARADO` entra na tabela; `SEM_INFORME` e `SEM_RESULTADO_NA_VERSAO_VIGENTE` vão para "Trimestres sem resultado", por extenso; valor desconhecido → "situação não reconhecida", sem número |
| `trimestres[].valores.*` (sete rubricas) | uma coluna cada, em reais; nulo é "em branco no informe"; o sinal publicado é mantido |
| `trimestres[].fonte.url` | link do documento (só `dados.cvm.gov.br`); sem ele o trimestre é descartado e contado |
| `trimestres[].fonte.registro`, `.arquivo`, `.sha256`, `.coletadoEm` | registro ao lado do link; arquivo, SHA-256 e coleta na lista de fontes |

Descarta: `valores` e `fonte` que venham junto de situação sem resultado. Não calcula cobertura, soma entre
trimestres nem valor por cota. O texto diz que esta tabela e a série mensal (`DistribuicaoMensal`) vêm de documentos
diferentes e que os números de uma não se somam nem se comparam com os da outra.

| Estado | Quando | O que aparece |
|---|---|---|
| `com-dados` | ao menos um trimestre declarado com arquivo oficial | tabela, lacunas por trimestre, descartados, arquivo com SHA-256 |
| `sem-resultado` | nenhum trimestre declarado | "Sem resultado trimestral declarado" e a lista de trimestres com o motivo; nenhum valor |
| `nao-disponivel` | 404 | "Sem resultado trimestral" |
| `invalido`, `erro-consulta`, `sem-api` | como nas outras peças | texto comum, sem número |

### Eventos de crédito (`EventosCredito.mjs` + `eventos.mjs`)

`GET /api/fundos/papel/{ticker}/radar-credito/eventos` (`EventosCreditoFiiPapel.Consulta`). A peça pede a consulta
sem filtro: página 1, 50 eventos.

| Campo | Uso na tela |
|---|---|
| `aviso` | obrigatório; reproduzido como veio, com a linha do site que explica "exposição" |
| `fontePosicoes` | "Carteira considerada: informe trimestral de DD/MM/AAAA, versão N" e a proveniência; nulo → estado `sem-informe` |
| `cobertura.posicoesCriCra`, `.posicoesLigadas` | "N de M posições com vínculo confirmado": só essas entram na busca |
| `filtro`, `totalEventos` | ditos quando há filtro ou quando a página traz menos eventos que o total |
| `eventos[].evento.declaracao` | data, categoria, natureza (ocorrido ou previsto), alcance e lastro como o documento o escreve |
| `eventos[].evento.acao`, `.versao` | "Registro original", "Retificado" ou "Cancelado", com a versão, em carimbo com textura |
| `eventos[].evento.verificabilidade` | `FONTE_DIVERGENTE` (ou valor desconhecido) esconde data, categoria e trecho, mesmo que venham |
| `eventos[].evento.ativo` | código, tipo, emissão, série e registro da securitizadora na Receita Federal |
| `eventos[].evento.evidencia` | link do documento (só `fnet.bmfbovespa.com.br`), página, coleta, SHA-256 e o trecho literal |
| `eventos[].evento.provaIdentidade` | link do lote mensal que deu a identidade do título, com a competência |
| `eventos[].posicoesTrimestrais` | ordem e valor da posição do fundo no informe; foto daquela data |
| `lacunas[]` | em frase; código desconhecido aparece como veio |

Descarta: `cobertura.valor*` e `fracaoValorLigado` (ficam no radar), `registroCsv`, `registroGeral`, `registroClasse`,
`certificado`, `registradoEm`, `totalPaginas`. Evento sem documento oficial, sem identidade, sem posição do fundo ou
conferido sem trecho é descartado e contado. Não há cor de alerta, ordenação por gravidade, contagem por categoria nem
soma de posições. As rotas por ativo e de histórico de versões não têm tela: `conferirEvento` é exportada para elas.

| Estado | Quando | O que aparece |
|---|---|---|
| `com-dados` | ao menos um evento exibível | eventos do mais recente para o mais antigo; os de declaração oculta, à parte |
| `sem-eventos` | há informe e nenhum evento | "Nenhum evento cadastrado nesta consulta" e "Isso não quer dizer que nada ocorreu com os títulos" |
| `sem-informe` | `fontePosicoes` nulo | "Sem informe trimestral importado", o aviso e as lacunas |
| `nao-disponivel` | 404 | "Eventos não disponíveis para este fundo" |
| `invalido`, `erro-consulta`, `sem-api` | como nas outras peças | texto comum, sem número |

### Conciliação por competência (`ConciliacaoCompetencia.mjs` + `conciliacao-competencia.mjs`)

`GET /api/fundos/papel/{ticker}/conciliacao/{competencia}` (`ConciliacaoMxrf11.Consulta`). Peça irmã da
`ConciliacaoCarteira`, que continua lendo `/conciliacao`: o resumo desta rota tem outro formato. Recebe também
`competencia` ("AAAA-MM"), o mês pedido.

| Campo | Uso na tela |
|---|---|
| `ticker`, `dataReferencia` | conferidos contra o ticker e o mês pedidos; outro fundo ou outro mês → "Dados recusados" |
| `situacao` | carimbo por palavra; só `REVISADO` desenha número; valor desconhecido → "não reconhecida" |
| `resumo.fracaoInformeLigada` | o percentual em destaque e a barra; é o do backend, conferido contra as parcelas em reais |
| `resumo.totalInformeReais`, `.valorInformeLigadoReais`, `.valorInformeSemVinculoReais`, `.lotes*` | bloco "No informe trimestral, em reais" |
| `resumo.totalRelatorioMilhoes`, `.linhasRelatorio`, `.linhasRelatorioSemVinculo` | bloco "No relatório do gestor"; milhões de reais, sem comparar com o informe |
| `resumo.lotesPorEstado`, `.valorInformePorEstadoReais` | tabela por estado da ligação; estado desconhecido fica à vista como "não reconhecido" |
| `resumo.informe`, `.relatorio`, `.cadastroCri` | três linhas de proveniência com link, versão ou documento e SHA-256 |
| `resumo.conteudoSha256`, `.revisadoEm` | hash do resultado conferido e data da revisão |

Descarta: um `resumo` que venha fora de `REVISADO`. O detalhe por posição e o parecer não são servidos.

| Estado | Quando | O que aparece |
|---|---|---|
| `com-dados` | `REVISADO` com resumo no formato | resumo completo |
| `sem-resumo` | qualquer outra situação | carimbo com a situação, o mês, a data e o que a situação quer dizer; nenhum número |
| `nao-disponivel` | 404: fundo fora do contrato ou mês sem fontes validadas (a API não distingue) | "Conciliação não disponível para este mês" |
| `invalido`, `erro-consulta`, `sem-api` | como nas outras peças | texto comum, sem número |

### Testes e conferência visual destas três

- `frontend/pecas2-papel.test.mjs`: contrato aceito, resposta malformada recusada, estado sem dado sem número, enum
  desconhecido, leitura (frases e glossário) em todos os estados.
- `frontend/scripts/amostras-papel-pecas2.mjs`: respostas **fictícias** das três rotas (`amostraPecas2(caminho)`),
  ligadas em `api-amostras.mjs`.
- `node scripts/papel-pecas-estatico.mjs <pasta> --navegador --so=trimestral,eventos,mes`: só os quinze casos destas
  peças na página estática (sem `--so`, os 34 casos de todas).

Limitações: nenhuma das três foi conferida contra a API real, e nenhuma está montada na ficha.
