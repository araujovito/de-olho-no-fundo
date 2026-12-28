# Alertas por código | piloto (dez/2026)

O CRA da Copagri (CRA022007KK, Opea Securitizadora, CNPJ 02773542000122) venceu em 18/11/2026 e nenhuma fonte
revisada confirma a liquidação ([evidencias-credito.md](evidencias-credito.md#ficha-do-cra-da-copagri-cra022007kk)).
Até aqui, saber se saiu algum comunicado dependia de alguém lembrar de abrir o Fundos.NET. O piloto troca isso por
uma verificação que pode rodar sozinha: ela procura o código nos documentos novos e grava um alerta quando algum
documento o cita.

O alerta diz só **"documento novo cita o código"**, com o trecho literal e o link. Não diz que o título foi pago, nem
que deixou de ser: essa leitura é de quem abre o documento, e entra na ficha só depois de revisada.

## Lista de acompanhamento

Arquivo versionado, não tabela: `backend/src/main/resources/alertas/acompanhamento.json`. Entrar ou sair da lista é um
commit, com o motivo ao lado. Cada código traz:

| Campo | Para quê |
|---|---|
| `codigo` | O código de negociação (6 a 20 letras maiúsculas e dígitos). |
| `criterios` | `INADIMPLENCIA_DOCUMENTADA` e/ou `VENCIDO_SEM_LIQUIDACAO_CONFIRMADA`. Não existe critério que dependa de quem detém o título. |
| `evidencia` | O documento que justifica a entrada (para o CRA022007KK, a nota 21 (b.4) da DF de 30/06/2026). |
| `desde` | Ponto de partida: documentos entregues antes desta data (dia de Brasília) não são baixados. |
| `origens` | Onde procurar no Fundos.NET (abaixo). |

**Critério (público):** entram títulos da carteira declarada do RURA11 com inadimplência documentada em fonte pública
revisada, ou com o vencimento informado já passado e nenhuma liquidação registrada em documento revisado. Sai o título
cuja liquidação ou renegociação for registrada em documento revisado.

Um arquivo inválido (código fora do padrão, critério desconhecido, evidência sem https, CNPJ sem 14 dígitos) impede a
aplicação de subir. É de propósito: uma lista ilegível não pode virar "nada a vigiar".

### Onde ficam os documentos de um CRA (conferido em 07/12/2026)

A listagem pública (`publico/pesquisarGerenciadorDocumentosDados`) tem três formas, e só uma delas traz os documentos
do título:

| Origem | Parâmetros | O que volta |
|---|---|---|
| `FUNDO` | `cnpjFundo=<CNPJ>` | Documentos do fundo (é o que o coletor do RURA11 já usava). 304 documentos do RURA11 em 07/12/2026. |
| `EMISSORA` | `cnpjFundo=<CNPJ>&paginaCertificados=true` | Documentos **da companhia** securitizadora: atas, demonstrações, formulários. 130 da Opea. Sem `paginaCertificados`, o mesmo CNPJ devolve zero. |
| `CERTIFICADO` | `idFundo=<id>&paginaCertificados=true` | Documentos **do CRA**: informe mensal, fato relevante, assembleias, aditamentos. 106 para o CRA022007KK. |

O id do certificado é interno do Fundos.NET e aparece na busca de certificados da página pública
(`publico/listarFundos?term=...&paraCerts=true`), ao lado do ISIN: `RBCAPITALRES CRA Emissão:55 Série:1 COPAGRI
COMERCIAL PA 11/2022 BRRBRACRA2J8` é o id **9082**. O nome é o da RB Capital, incorporada pela Opea; o ISIN
BRRBRACRA2J8 e o código CRA022007KK aparecem no próprio informe mensal da emissão, o que confere a ligação. Por isso o
piloto vigia as três origens: o CRA (onde o comunicado de pagamento ou de não pagamento sairia), a Opea e o RURA11.

## Verificação

```sh
./scripts/verificar-alertas.sh       # = --fundo.verificar-alertas=true, sem servidor web
```

Para cada origem: lista os documentos, atualiza versão e status dos já guardados, escolhe os pendentes, baixa o que
falta, extrai o texto e procura cada código. PDF vira o texto do PDFBox; XML fica como veio, com as marcações, para o
trecho mostrar em que campo o código apareceu (`<CodigoNegociacaoMercadoSec>CRA022007KK</...>`). O código precisa
aparecer inteiro (não casa com `CRA022007KK2`); maiúsculas e minúsculas não importam.

### Deduplicação

A chave é **id do documento + código** (`alerta_verificacao`, chave primária da V16).

1. Um par já verificado, com ou sem ocorrência, não é verificado de novo. Reexecutar não baixa nada nem grava nada
   (teste `AlertasIT.reexecutarNaoBaixaNemAlertaDeNovo`: três execuções seguidas, cada id baixado uma vez).
2. O documento baixado guarda o **texto extraído** (`alerta_documento.texto`), não o arquivo. É o cache: um código que
   entra na lista depois é procurado nos documentos já vistos sem novo download. O texto não é servido pela API.
3. **Versões.** O Fundos.NET dá id novo a cada reapresentação e marca a anterior como `IC` (inativa). Regra:
   - só a versão ativa (`AC`) é baixada; `IC` e `CC` (cancelado) nunca vistos ficam de fora;
   - a reapresentação é um documento novo: é verificada e, se citar o código, gera alerta próprio, com a versão;
   - o alerta da versão anterior fica, e o status dela é atualizado a cada listagem, sem novo download. A ficha mostra
     "Versão substituída" ao lado.

   O Fundos.NET não liga explicitamente a versão 2 à versão 1 (ids diferentes, mesmo tipo e data de referência). O
   piloto não tenta adivinhar o par: mostra as duas, cada uma com versão e status.
4. CDA não é verificada: não traz código de ativo e pode ter posições sob sigilo
   ([sigilo-conciliacao.md](sigilo-conciliacao.md)).

### Ritmo e falhas

O cliente é o mesmo do coletor ([fontes.md](fontes.md#fundosnet--condições-de-uso-registradas-em-04122026-fase-2)):
uma chamada por vez, 1,5 s entre chamadas, repetição com espera crescente, User-Agent com o nome do projeto. Além
disso, no máximo 40 downloads por execução (`alertas.limite-downloads`): o resto fica para a execução seguinte, na
fila do id mais antigo para o mais novo. Listagem que falha deixa a origem para depois. Um documento que falha não é
gravado e é tentado de novo: download que falha, que devolve página HTML ou arquivo vazio, ou gravação que o banco
recusa. A exceção é o arquivo que chegou e não pôde ser lido (PDF que o PDFBox não lê, inclusive quando a biblioteca
lança exceção de execução): ler o mesmo arquivo dá o mesmo erro, então ele conta como falha uma vez e fica registrado
em `alerta_documento` com `texto` nulo e o motivo em `falha_na_leitura` (V18). Nas execuções seguintes não é baixado
de novo e aparece no resumo como "ilegíveis de antes", sem contar como falha. Nenhuma verificação é gravada para ele:
o código fica sem cobertura nesse documento, em vez de "não citado". Para tentar de novo, apagar a linha dele. A falha
de um documento não impede os seguintes. Nos dois casos o comando termina com erro, depois de verificar todo o resto e de
registrar o resumo da execução no log.

### Cobertura da rodada

O log distingue origens listadas com sucesso do total configurado e informa as pendências conhecidas nas listas obtidas
(contagem por origem, não documentos únicos). Uma listagem falha tem quantidade desconhecida, não zero. Documento adiado
ou previamente ilegível aparece com id, origem e data de entrega; o motivo da falha de leitura permanece no registro V18.

A rodada é **parcial** se alguma origem não foi listada, se houve falha, ou se restam documentos não verificados, inclusive
por limite de downloads ou leitura anterior. Um alerta válido não elimina essas lacunas. Sem falha nova, o comando conserva
o código de saída anterior (inclusive nos casos de adiamento/ilegível antigo); consulte o aviso de cobertura, não só o exit code.
Só quando a fila é atendida e todas as origens listadas é registrado **sem pendências conhecidas na janela e origens configuradas**.
Isso não prova ausência de menções fora da lista, antes do corte, em documentos excluídos ou sem texto extraível; tampouco
confirma pagamento. A API continua apresentando o histórico de verificações, não uma medida de cobertura de todas as fontes.

## Saída

- `GET /api/alertas` (opcional `?codigo=` e `?limite=`, 1 a 200, padrão 50): o critério, os códigos acompanhados com
  quantos documentos já foram verificados e quando, e os alertas do documento entregue mais recentemente para o mais
  antigo. Código fora da lista responde 404. "Nenhum documento verificado" e "nenhum documento cita o código" são
  respostas diferentes.
- Ficha `/credito/CRA022007KK`, seção "Documentos novos que citam o código": categoria, data de entrega, versão, trecho
  literal e link para o Fundos.NET. O link é montado pelo id (`downloadDocumento?id=`), sempre o endereço público.

## Execução real de 07/12/2026

Leitura pública, numa base PostgreSQL descartável (nada gravado no banco local nem no da AWS), com a lista versionada
(`desde` = 18/11/2026):

- **Primeira execução:** 3 listagens, 540 documentos listados (106 do CRA, 130 da Opea, 304 do RURA11), 6 pendentes,
  6 baixados, 0 falhas, **1 alerta**. **Segunda execução:** 0 pendentes, 0 downloads, 0 gravações.
- **O único documento entregue depois de 18/11/2026 que cita o CRA022007KK** é o
  [Informe Mensal de CRA de 10/2026](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1396708)
  (Fundos.NET **1396708**, entregue em 30/11/2026, versão 1, origem: o próprio CRA). O código aparece duas vezes; o
  trecho literal do campo da série é
  `<CodigoNegociacaoMercadoSec>CRA022007KK</CodigoNegociacaoMercadoSec> <CodigoISIN>BRRBRACRA2J8</CodigoISIN>
  <DataVencimento>2026-11-18</DataVencimento> <Situacao>Em atraso</Situacao>`, e a outra ocorrência é
  `<OutrasConsideracoesRelevantes>Fato Relevante publicado em 16/10/2026. Detalhes em:
  https://app.opea.com.br/pt/pt/emissoes/CRA022007KK</OutrasConsideracoesRelevantes>`. É o informe da **competência
  de outubro**, anterior ao vencimento: não registra pagamento nem falta de pagamento no vencimento.
- **Nenhum comunicado de pagamento ou de não pagamento** do CRA foi entregue entre 18/11 e 07/12/2026: na origem do CRA
  o único documento novo é esse informe; a Opea não entregou documento de companhia desde 15/07/2026; os cinco
  documentos novos do RURA11 (comunicados de 19/11 e 26/11, informe anual v2, aviso de rendimentos de 30/11 e ata da
  AGO de 27/11) não citam o código, nem "Copagri", "Safras" ou "Opea".
- Conferência do caminho do PDF (lista temporária com `desde` = 01/10/2026, só a origem do CRA): o
  [fato relevante de 16/10/2026](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1353804) (1353804)
  foi encontrado com o trecho "OPEA SECURITIZADORA S.A. CNPJ nº 02.773.542/0001-22 FATO RELEVANTE (IF CRA022007KK) A
  OPEA SECURITIZADORA S.A. (“Emissora”) vem a público comunicar aos investidores da Série Única de sua 55ª Emissão…",
  e o informe mensal de 09/2026 (1366142) também.

Achado da execução: os comunicados 1388915 (19/11, "Outros comunicados", versão 2) e 1392657 (26/11, "Esclarecimentos de
consulta B3 / CVM") do RURA11 têm o **mesmo arquivo** (SHA-256 igual), entregue duas vezes em categorias diferentes. A
deduplicação é por id; se um arquivo repetido citasse um código, geraria dois alertas. O SHA-256 fica gravado, e a
regra pode ganhar esse segundo nível se o caso aparecer com um código vigiado.

## Na AWS

Depois do deploy com a V16 (o Flyway aplica na subida da API; ver [deploy-aws.md](deploy-aws.md)):

```sh
aws ssm start-session --region us-east-2 --target <instância>
sudo -i
cd /opt/deolhofundo
./scripts/verificar-alertas.sh
curl -s http://127.0.0.1:8797/api/alertas | jq '.acompanhados, .alertas[0]'
```

Sugestão de agendamento (não configurado): uma vez por dia útil, fora do horário de pico de entregas, com o log
guardado. O ritmo por execução já é baixo (3 listagens e, num dia comum, nenhum ou poucos downloads).

```cron
# /etc/cron.d/deolhofundo-alertas
40 7 * * 1-5 root cd /opt/deolhofundo && ./scripts/verificar-alertas.sh >> /var/log/deolhofundo-alertas.log 2>&1
```

O cron só grava; ninguém é avisado. Notificar (e-mail, SNS) fica como próximo passo, se o piloto se mostrar útil.

## Limitações conhecidas

- Código partido em duas linhas pelo PDF, com hífen ou espaço no meio, não é encontrado. PDF digitalizado (imagem,
  sem texto) também não.
- O trecho é o da primeira ocorrência; o número de ocorrências vai junto.
- A lista vigia o código, não o devedor: um comunicado que cite só o nome da devedora não gera alerta.
- O id interno do certificado é conferido à mão (busca de certificados + ISIN no informe mensal), não automaticamente.
- O mesmo arquivo entregue com dois ids gera dois alertas (ver o achado acima).
- O trecho tem até 140 caracteres de cada lado; num XML denso o valor do campo seguinte pode ficar cortado ("Em…"). O link leva ao documento inteiro.
