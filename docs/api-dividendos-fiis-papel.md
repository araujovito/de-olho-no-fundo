# Qualidade da distribuição dos FIIs de papel

## Série financeira mensal do MXRF11

Primeiro recorte validado com os relatórios gerenciais oficiais e o informe
mensal da CVM. As quatro competências têm a mesma definição de resultado
financeiro na tabela de fluxo de caixa da gestora. O resultado gerencial inclui
as rubricas descritas na página 4, entre elas ganhos e perdas de capital. A
série mantém lacunas explícitas de DFC, resultado contábil, reservas, declaração
separada e itens não recorrentes.

| Mês | Relatório oficial | Versão | Resultado financeiro (R$) | Distribuição na tabela (R$) | Cobertura financeira |
|---|---|---:|---:|---:|---:|
| Jun/2026 | [1277999, p. 4](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1277999#page=4) | 1 | 50.484.717 | 46.026.953 | 109,69% |
| Jul/2026 | [1307338, p. 4](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1307338#page=4) | 2 | 42.295.763 | 46.478.894 | Indisponível |
| Ago/2026 | [1339341, p. 4](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1339341#page=4) | 1 | 53.197.849 | 56.720.627 | 93,79% |
| Set/2026 | [1367646, p. 4](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1367646#page=4) | 1 | 56.371.759 | 56.720.627 | 99,38% |

Em julho, a tabela mostra média de R$ 0,1010 por cota, e o texto informa um
pagamento de R$ 0,100 por cota em 14/08/2026. A quantidade de cotas na ficha e
na CVM também não reconcilia o evento com o total da tabela. Os dois registros
são preservados e a cobertura e a diferença ficam nulas.

A definição da cobertura é resultado financeiro dividido pelo total
distribuído da tabela para a mesma competência. O cálculo exige distribuição
positiva e corroboração do denominador pelo evento descrito e pelas cotas de
encerramento, com tolerância de R$ 1 no total inteiro do relatório. O resultado
por cota é uma normalização explícita pelo número de cotas de encerramento
corroborado pelo [informe mensal da CVM](https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_2026.zip).
O valor normalizado usa oito casas decimais. O pagamento descrito é um evento
reportado pela gestora, com data-base e data de pagamento separadas.

## Contrato

`GET /api/v1/fundos/papel/{ticker}/dividendos?de=2026-06&ate=2026-09`

A resposta retorna `ticker`, `de`, `ate`, `baseResultado`, `meses` e
`competenciasSemDados`. Cada mês contém fatos publicados em
`declaradoNoRelatorio`, as duas fontes e suas versões, além de
`resultadoFinanceiroPorCotaEncerramento`, `coberturaFinanceira`,
`diferencaFinanceiraReais` e `lacunas`. A cobertura é uma razão sem unidade
e os campos monetários indicam reais ou reais por cota no nome.

Sem parâmetros, o recorte padrão é junho a setembro de 2026. É possível pedir
outro intervalo de até 36 meses, com as duas datas. Cada competência sem
fonte validada entra em `competenciasSemDados`. O catálogo inteiro responde
a esta rota. O recorte financeiro do MXRF11 e o recorte por cota da Kinea têm bases diferentes. Ticker fora do catálogo
retorna 404 e intervalo inválido retorna 400. O contrato Fiagro do RURA11 é
independente.

## Reprodução

A listagem pública do Fundos.NET filtrada pelo CNPJ 97.521.225/0001-25
confirmou as versões ativas usadas. O arquivo [de fatos e fontes](../backend/src/main/resources/dividendos/mxrf11-2026-jun-set.json)
é um recorte editorialmente fixado. A extração local confere os cinco hashes,
o mês da coluna, a identidade, as datas do evento e as cotas da ficha.
Uma nova edição precisa de validação antes de entrar nesse recorte.

```sh
python3 scripts/extrair_dividendos_mxrf11.py \
  --relatorios /caminho/com/os/quatro/pdfs \
  --mensal-cvm /caminho/inf_mensal_fii_2026.zip > /tmp/mxrf11-dividendos.json
cmp /tmp/mxrf11-dividendos.json backend/src/main/resources/dividendos/mxrf11-2026-jun-set.json
```

## Resultado trimestral CVM dos nove FIIs

A V29 guarda os campos financeiros e contábeis do CSV
`inf_trimestral_fii_resultado_contabil_financeiro_AAAA.csv` do
[conjunto de dados trimestral da CVM](https://dados.cvm.gov.br/dataset/fii-doc-inf_trimestral).
Os registros se juntam ao informe geral pela classe, data de referência e
versão. A fonte inclui SHA-256 do ZIP, nome de CSV, número de registro e
horário de coleta. Campos em branco ficam nulos e o sinal publicado é
preservado. A versão nova entra como outra linha e a anterior fica guardada.

A série trimestral não calcula cobertura. No mesmo CSV, o resultado líquido
do trimestre, o financeiro acumulado e as rubricas de distribuição podem
usar janelas diferentes. Por exemplo, junho de 2026 do MXRF11 informa
R$ 143.357.920,64 de resultado financeiro trimestral, R$ 275.654.609,51 de
resultado financeiro acumulado e R$ 273.964.792,86 de rendimentos declarados.
A parcela retida está vazia neste registro. O valor assinado publicado na
rubrica de pagamentos antecipados é preservado como tal.

### Carga e contrato

```sh
java -jar backend/target/de-olho-no-fundo.jar \
  --spring.main.web-application-type=none \
  --fundo.importar-resultados-fii=true \
  --fiis-papel.ano=2026 \
  --fiis-papel.ticker=HCTR11,IRIM11,KNCR11,KNSC11,KNUQ11,MCCI11,MXRF11,PCIP11,RECR11 \
  --fiis-papel.dir=/dados/cvm
```

O comando grava a carteira trimestral e as linhas de resultado do mesmo
arquivo por fundo, na mesma transação. Ele aceita vários anos explícitos e
lê um ZIP trimestral por ano. Uma versão existente com valores divergentes
interrompe a carga daquela classe. O arquivo local deve conter o CSV de
resultado oficial do ano. O teste de integração usa o [ZIP de 2026](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip)
de hash `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe`.

`GET /api/v1/fundos/papel/{ticker}/dividendos/trimestral?de=2026-03&ate=2026-09`

O intervalo usa meses de fechamento (março, junho, setembro e dezembro) e
aceita até 12 trimestres. O retorno `{ticker, unidade, trimestres}` usa BRL,
ordem crescente, um item por mês de fechamento e a versão mais recente
conhecida para cada data literal. O início inclui o primeiro dia do mês.
A data original da CVM é preservada (por exemplo, KNCR11 em 2017-12-29,
registro 644), sem substituir por 2017-12-31. Cada item
contém `dataReferencia`, `versao`, `situacao`, `valores` e `fonte`.
`valores` e `fonte` são nulos em `SEM_INFORME` ou
`SEM_RESULTADO_NA_VERSAO_VIGENTE` ou `DATAS_DIVERGENTES_NO_MES`.
Se houver mais de uma data vigente no mesmo mês, o item é uma lacuna
`DATAS_DIVERGENTES_NO_MES`, sem versão, números ou fonte escolhida.
As linhas e versões permanecem guardadas no banco; datas diferentes
não são consideradas retificações entre si, e seus valores não são somados.
Em `SEM_INFORME` e `DATAS_DIVERGENTES_NO_MES`, a data civil do último
dia é apenas o marcador do mês, não uma data do informe. Uma retificação sem o CSV correspondente
não reaproveita valores de uma versão anterior na resposta.

## Resultado e distribuição por cota da Kinea

Os relatórios de setembro de 2026 de [KNCR11](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1345792#page=5),
[KNSC11](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1345803#page=4)
e [KNUQ11](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1345808#page=5)
contêm 12 competências, de outubro de 2025 a setembro de 2026. A série adota
uma única edição de cada fundo para toda a janela. Edições anteriores podem
conter valores diferentes para um mesmo mês. Exemplo disso é o resultado
unitário de junho de KNCR11, que aparece como R$ 1,16 na edição de junho e
R$ 1,18 na edição de setembro.

Para esses fundos, `baseResultado` é `RESULTADO_GERENCIAL_KINEA_POR_COTA`.
A forma mensal expõe a competência no próprio item, com `porCotaKinea`
preenchido e os campos gerenciais específicos do MXRF11 nulos. Nessa forma
são retornados o resultado publicado por cota, a distribuição publicada por
cota, a fonte da tabela e a reserva acumulada por cota quando publicada na
edição para o mês. Cobertura gerencial por cota é a razão entre resultado e
distribuição da tabela na mesma competência. A diferença por cota subtrai
os dois valores publicados.

Em setembro, as notas de KNSC11 e KNUQ11 informam valores diferentes
conforme o grupo de cotistas. Preservamos o valor impresso e o indicador
`distribuicaoRestritaAoGrupoDaNota`. A cobertura e a diferença ficam nulas
nesses dois casos. A parcela de reserva publicada pela gestora fica identificada
por cota. Ela não é apresentada como saldo bancário nem como fluxo de caixa.

Os hashes e páginas estão no [arquivo de fatos e fontes Kinea](../backend/src/main/resources/dividendos/kinea-2026-set.json).
Para reproduzir, guarde os três PDFs no mesmo diretório, execute
`python3 scripts/extrair_dividendos_kinea.py --relatorios /caminho/dos/pdfs`
e compare a saída com o arquivo versionado.

## Comparação mensal alinhada

`GET /api/v1/fundos/papel/comparacao-dividendos?competencia=2026-08&tickers=KNCR11,KNSC11`

A resposta contém `competencia`, `situacao`, `baseComum` e `fundos`.
Cada fundo guarda o respectivo mês e fonte no mesmo contrato da ficha.
A ordenação segue a seleção do cliente. `COMPARAVEL` exige a mesma base de
resultado e uma cobertura calculável para todos os fundos. Se as fontes
tiverem bases distintas, a situação é `BASES_INCOMPATIVEIS` e a base comum
fica nula. Ausência de dados, nota de grupo de cotistas ou base de distribuição
divergente resulta em `DADOS_INSUFICIENTES`. Os fatos individuais continuam
disponíveis para explicar a recusa. O cliente só deve ordenar coberturas
como comparação quando a situação for `COMPARAVEL`.

## Recortes dos demais gestores (etapa 5)

O mesmo endpoint mensal agora retorna sete competências adicionais, com
`meses[].demonstrativoGestor` (os campos específicos MXRF/Kinea são nulos).
Os cinco PDFs oficiais foram conferidos localmente, com hashes fixados e
reprodução independente por página/coluna. São recortes editoriais da edição
indicada, não uma coleta contínua de todas as retificações ou avisos de pagamento.

| Fundo | Competência | Base literal | Resultado | Distribuição | Cobertura da própria base |
|---|---|---|---:|---:|---:|
| PCIP11 | jun/2026 | resultado distribuível, R$ | 18.903.779 | 18.202.526 | 103,85% |
| PCIP11 | set/2026 | resultado distribuível, R$ | 11.071.213 | 11.057.610 | 100,12% |
| IRIM11 | set/2026 | resultado distribuível, R$/cota | 0,66 | 0,75 | 88,00% |
| MCCI11 | jul/2026 | rendimento final, R$ | 16.204.180 | 16.960.024 | 95,54% |
| MCCI11 | ago/2026 | rendimento final, R$ | 20.619.158 | 16.960.024 | 121,58% |
| MCCI11 | set/2026 | rendimento final, R$ | 16.868.810 | 16.960.024 | 99,46% |
| RECR11 | set/2026 | distribuição prevista, R$/cota | não identificado | 0,6182 | não calculada |

Provas (a primeira página de cada enlace é a da rubrica; os dados do contexto
têm página própria no JSON):

- PCIP11: [junho, documento 1261593, pp. 8 e 5](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1261593#page=8)
  e [setembro, documento 1356052, pp. 10 e 8](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1356052#page=10).
  Valores totais do mês, reservas publicadas por cota R$ 0,61 e R$ 0,72,
  pagamentos reportados pelo gestor em 15/07 (R$ 1,07) e 16/10 (R$ 0,65),
  respectivamente. Receita extraordinária publicada -R$ 1.125.945 e R$ 4.470.
  Não confundimos o resultado financeiro líquido da tabela com o distribuível.
- IRIM11: [setembro, documento 1349876, p. 2](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1349876#page=2).
  O saldo de resultado acumulado no semestre, R$ 0,10/cota, não é caixa bancário.
  O gestor relata uso do ganho de capital não recorrente de agosto para
  distribuir em setembro; o montante usado não é isolado. A edição junho
  informa corte em 29/06 e permanece fora da série de fechamento.
- MCCI11: [documento 1360873, p. 7](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1360873#page=7).
  A referência no protocolo é 28/10, e a tabela da edição outubro
  identifica explicitamente as colunas Jul26, Ago26 e Set26; não são dados
  de outubro nem uma conciliação de carteira em 30/09. O resultado caixa
  acumulado reportado em setembro de R$ 0,25/cota é registrado sem inferir
  saldo bancário. Ganhos de capital de crédito e de FIIs são rubricas
  independentes; o traço de julho no crédito vira nulo, não zero.
- RECR11: [documento 1342523, p. 2](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1342523#page=2),
  provento **previsto** pelo relatório, não confirmação de pagamento nem
  resultado gerado comparável nessa página. A cobertura permanece nula.

As bases gerenciais têm identificadores distintos mesmo quando suas unidades
coincidem. Não ranqueamos coberturas de bases diferentes. A cobertura
`resultado / distribuicao` e a diferença só existem para duas rubricas
comparáveis no mesmo mês com denominador positivo. Não anualizamos, não
somamos períodos descontínuos e não deduzimos a qualidade futura. O estado
`situacaoDistribuicao` informa se há pagamento relatado, distribuição
relatada/tabela ou somente previsão. Nenhuma é confirmação bancária.

As novas fontes não validam resultado contábil mensal, distribuição em aviso
separado, fluxo de caixa operacional da DFC ou isolamento completo de
itens não recorrentes. As lacunas continuam explícitas, inclusive para
HCTR11, ainda sem série mensal revisada. A série trimestral preserva os
números CVM sem cobertura entre rubricas que podem cobrir janelas diferentes.
Se a fonte trimestral já teve conflito observado para a competência,
`FONTE_TRIMESTRAL_CONTESTADA` suprime números e fonte vigentes, sem apagar
o histórico e sem revogar outro trimestre.

Reprodução:

```sh
python scripts/extrair_dividendos_multigestor.py --relatorios /pasta/com/pdfs/patria /pasta/outros/pdfs > /tmp/multigestor.json
cmp /tmp/multigestor.json backend/src/main/resources/dividendos/multigestor-2026.json
FUNDO_FIXTURE_DIVIDENDOS_MULTIGESTOR_DIRS=/pasta/com/pdfs/patria:/pasta/outros/pdfs \
  python -m unittest discover -s scripts -p test_extrair_dividendos_multigestor.py
```

Os arquivos brutos não entram no Git. O contrato OpenAPI v1 é aditivo; o
novo objeto só é preenchido nesses perfis.

Para MXRF11, a cobertura gerencial exige corroboração de cotas da versão
da CVM fixada no recorte. Se houver manifesto que observe conflito na versão
fixada ou uma versão superior, ou se a carga já tiver versão superior ou
quantidade diferente na versão fixada, a lacuna
`FONTE_COTAS_CVM_CONTESTADA` suspende cobertura, diferença e resultado
normalizado por cota. Os valores do relatório histórico e a prova original
continuam identificados: não os reclassificamos como vigentes. Outra
competência e alteração do hash anual sem observação de conflito não revogam
a prova. A reimportação da mesma versão não apaga a observação. A ausência
de carga no banco, isoladamente, não invalida a prova editorial já conferida.

### Vigência no importador de resultados

A CLI anual de resultados também preserva a evidência de tentativas não aplicadas.
Após o rollback, compara as linhas efetivamente lidas com os resultados
de mesma classe, data e versão já gravados, sob a trava da classe, e registra
no manifesto `conflitosResultados` com o hash anterior e a origem observada.
A consulta trimestral suspende o resultado correspondente, mesmo após replay,
com `FONTE_TRIMESTRAL_CONTESTADA`. Se apenas as rubricas de resultado divergirem,
não são suspensas automaticamente as métricas da carteira ou do radar.
O informe trimestral geral lido na mesma tentativa registra separadamente
cobertura, versões superiores observadas e conflitos de carteira; ausência
ou erro de leitura sem linha verificável não comprova uma divergência.
Uma mudança de embalagem ZIP com mesmos valores numéricos também não
constitui conflito. A transação de consulta usa snapshot consistente.
