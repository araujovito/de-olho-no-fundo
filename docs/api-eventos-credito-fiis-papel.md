# Eventos documentais de crédito de CRI e CRA

O cadastro complementa o [radar de informes mensais](api-radar-credito-fiis-papel.md). A V31 guarda
o PDF oficial, seu SHA-256, a data da coleta e as versões do evento. A entrada é opt-in por CLI.
A consulta usa PostgreSQL e não baixa documentos. Consulte o [OpenAPI 3.1 com exemplos sintéticos](openapi-radar-credito-fiis-papel.yaml).

## O que uma linha comprova

A identidade vem de exatamente uma classe no lote mensal CRI ou CRA da competência indicada pelo operador.
O registro traz código, tipo, CNPJ da securitizadora, certificado, emissão e série. A prova informa URL,
SHA-256, competência e números de registro dos CSVs usados. A página do PDF oficial do Fundos.NET
precisa trazer o mesmo código e o CNPJ da securitizadora. O trecho classificado deve ser literal e
estar na página. A identificação do lastro é opcional e, se indicada, também precisa constar literalmente
nessa página. Documento sem essa prova fica fora do cadastro.

A classificação é documental e feita pelo operador. `TRECHO_E_IDENTIDADE_CONFERIDOS` verifica
o vínculo e o trecho. As categorias são `ATRASO`, `WAIVER`, `RENEGOCIACAO`,
`RECUPERACAO_JUDICIAL`, `RECUPERACAO_EXTRAJUDICIAL`, `VENCIMENTO`, `VENCIMENTO_ANTECIPADO`,
`PAGAMENTO`, `AMORTIZACAO` e `RESGATE`. O registro diferencia escopo `CLASSE`, `EMISSAO` e `LASTRO`,
e natureza `PREVISTO` e `OCORRIDO`. Data futura ou trecho com marcador explícito de previsão
não passa como `OCORRIDO`. A classificação não é inferida a partir de saldo, da categoria do PDF
ou da situação do último informe mensal.

A consulta por fundo apresenta somente eventos de identidade coincidente com uma posição trimestral
com vínculo confirmado, na referência escolhida. O detalhamento da posição traz ordem, registro CSV
e saldo do próprio fundo na data trimestral. Eventos posteriores podem aparecer associados a essa
foto histórica e não demonstram posição atual, pagamento recebido ou inadimplência do fundo.
A consulta por ativo não atribui exposição a nenhum fundo. Resultado vazio ou cobertura parcial
não significa ausência de risco. Os dossiês existentes e RURA11 têm seus contratos próprios.

## Operação

1. Carregue o informe mensal CRI ou CRA oficial da competência usada para a identidade.
2. Confira a página do PDF oficial, a data do evento, a natureza, as condições descritas na fonte
   e o SHA-256 exato esperado. O escopo deve refletir o que a fonte descreve.
3. Registre com uma coleta nominal do documento no Fundos.NET.

Exemplo documental de validação em banco descartável: [fato relevante 1414602 da Opea, página 1](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1414602#page=1).
O documento prevê resgate para investidores alocados em uma opção do plano. O teste verifica
`PREVISTO` no código CRA020001P7, com identidade do lote mensal de setembro de 2026.
O teste de associação a um fundo usa exposição sintética.

```sh
java -jar backend/target/de-olho-no-fundo.jar \
  --spring.main.web-application-type=none \
  --fundo.operar-radar-evento=true \
  --radar-evento.acao=registrar \
  --radar-evento.codigo=CRA020001P7 --radar-evento.competencia-identidade=2026-09 \
  --radar-evento.documento-id=1414602 \
  --radar-evento.sha256=39057a6c9e5a7a79de410e5c575e24b3f10ca880eaa6f87de93de3969fc03148 \
  --radar-evento.pagina=1 '--radar-evento.trecho=<TRECHO_LITERAL_CONFERIDO>' \
  --radar-evento.categoria=RESGATE --radar-evento.data-evento=2026-12-16 \
  --radar-evento.natureza=PREVISTO --radar-evento.escopo=CLASSE
```

O trecho tem de 15 a 350 caracteres e até 25 palavras. O comando `retificar` recebe
`evento-id` e `versao-esperada` em vez de código e competência. Informe nova prova e
os campos da declaração corrigida. O comando `cancelar` recebe esses mesmos IDs e
uma nova prova do cancelamento, mantendo os dados da declaração cancelada no histórico.
A versão esperada evita a substituição de revisão concorrente. Reimportar a mesma declaração
e prova é idempotente. Uma mesma evidência literal do mesmo código não gera dois eventos.
A API de consulta corrente só considera a última versão. O histórico mostra todas as
versões e identifica a ação de cada uma.

A ação `conferir-fonte` recebe apenas `documento-id` e baixa novamente a fonte.
Dois hashes conhecidos para um ID geram a lacuna `FONTE_DIVERGENTE`, ocultando
o trecho e a declaração da versão afetada. A aplicação conhece os bytes coletados
pelo operador. A descoberta de atos posteriores, inclusive de um novo ID de documento,
depende de coleta e classificação explícitas. A simples rechecagem do ID antigo
não substitui esse acompanhamento.

## API

| Rota GET | Recorte |
|---|---|
| `/api/fundos/papel/{ticker}/radar-credito/eventos` | Identidades vinculadas ao FII. Aceita `dataReferencia` e `codigo` opcionais |
| `/api/fundos/papel/radar-credito/ativos/{codigo}/eventos` | Histórico corrente do código, sem exposição de fundo |
| `/api/fundos/papel/radar-credito/eventos/{id}/historico` | Versões do evento em ordem crescente |

As duas consultas correntes aceitam `categoria`, `de`, `ate`, `pagina` e `tamanhoPagina`.
Datas em `AAAA-MM-DD`, limites inclusivos e filtros combinados por interseção.
A categoria e os dias se aplicam à versão corrente. O padrão é página 1 com 50
eventos e o máximo é 100 por página. A ordenação por data do evento e ID é
decrescente. O total é calculado antes de paginar. A consulta por fundo informa
as fontes da posição, a cobertura documental e as lacunas do radar completo.

Para repetir o teste oficial, inclua `1414602.pdf` e `inf_mensal_cra_2026.zip`
no diretório `FUNDO_FIXTURE_CVM_CRA_DIR`. O PDF deve ter o SHA-256 acima.
`RadarEventosCreditoApiIT` também testa retificação, cancelamento, repetição
idempotente, fonte divergente e exposição sintética em PostgreSQL 16.

## Contestação da prova de identidade
Uma fonte mensal pendente ou divergente suspende a identidade dos eventos apoiados naquela competência/tipo. O histórico conserva identificador, fonte, hash e versão originais; retorna `FONTE_DIVERGENTE`, `identidadeContestada: true`, sem declaração ou trecho. A consulta do ativo/histórico não oferece esses dados como fatos confirmados; a consulta de fundo não associa evento com identidade contestada, mesmo quando outro mês tem posição com código igual. A lacuna `EVENTO_COM_FONTE_IDENTIDADE_CONTESTADA` identifica a omissão. A cobertura de carteira continua documental e segue as regras de vigência do radar.

Filtros de data e categoria operam após a conferência de fonte. Eventos ocultos não contam nos totais filtrados nem têm sua data privada usada para ordenar a resposta. A lacuna documental permanece, independentemente do filtro.
