# Carga operacional dos informes CVM — piloto de FIIs de papel

A API de leitura não faz downloads. A carga agora tem um comando local, explicitamente ativado pelo operador;
não existe tarefa agendada nem carga automática ao iniciar o backend. O comando não publica devedores
conciliados ou analisa risco, e não altera a série do RURA11.

## Executar em desenvolvimento

Use o banco local descartável/de desenvolvimento e um artefato que contenha o importador. Exemplo com
Docker Compose **local**, a partir da raiz do projeto:

```sh
docker compose up -d --wait postgres
docker compose build backend
docker compose run --rm --no-deps backend \
  --spring.main.web-application-type=none \
  --fundo.importar-fiis-papel=true \
  --fiis-papel.ano=2026 \
  --fiis-papel.ticker=HCTR11,IRIM11,KNCR11,KNSC11,KNUQ11,MCCI11,MXRF11,PCIP11,RECR11
```

Ou, depois de compilar o backend (`mvn -f backend/pom.xml package -DskipTests`), execute o jar com as
credenciais e URL do **seu banco de teste local** já configuradas, nunca com as de produção:

```sh
java -jar backend/target/de-olho-no-fundo.jar \
  --spring.main.web-application-type=none \
  --fundo.importar-fiis-papel=true \
  --fiis-papel.ano=2026 \
  --fiis-papel.ticker=KNCR11
```

O ano e pelo menos um ticker são obrigatórios. É possível repetir `--fiis-papel.ano=AAAA` e
`--fiis-papel.ticker=TICKER` ou separar tickers por vírgula, em maiúsculas ou minúsculas. Duplicatas
são removidas; o processamento usa anos e tickers ordenados. Nesta fase o alcance permitido começa
em 2016 e vai ao ano corrente. Um ano permitido não garante
arquivo disponível nem presença do fundo na CVM. HCTR11, IRIM11, KNCR11, KNSC11, KNUQ11, MCCI11, MXRF11, PCIP11 e RECR11 são a única whitelist. Comprove novamente o público alvo antes de atualizar esta seleção; CVBI11 é alias histórico, não um ticker de carga. Consulte [a seleção documental](expansao-fiis-papel-nove.md).
Não existe opção que implique a carga de todos os fundos ou todos os anos.

### ZIPs locais / execução sem rede

Com `--fiis-papel.dir=/pasta`, o comando só lê arquivos já baixados. A pasta deve conter **os dois ZIPs
oficiais para cada ano pedido**:

- `inf_mensal_fii_AAAA.zip` de [informes mensais da CVM](https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/);
- `inf_trimestral_fii_AAAA.zip` de [informes trimestrais da CVM](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/).

No Compose local, monte a pasta como volume somente leitura e use o caminho no contêiner:

```sh
docker compose run --rm --no-deps \
  -v "$PWD/dados/cvm:/dados/cvm:ro" backend \
  --spring.main.web-application-type=none \
  --fundo.importar-fiis-papel=true \
  --fiis-papel.ano=2026 \
  --fiis-papel.ticker=HCTR11,IRIM11,KNCR11,KNSC11,KNUQ11,MCCI11,MXRF11,PCIP11,RECR11 \
  --fiis-papel.dir=/dados/cvm
```

Não há fallback de arquivo local ausente para a rede. O operador é responsável por usar arquivos obtidos da fonte
oficial. A URL de proveniência é a URL CVM daquele ano, o SHA-256 é calculado sobre os bytes efetivamente lidos,
e a coleta local usa a data de modificação do arquivo (que pode diferir da data do download original após cópia).

## Controle de carga e falhas

- A configuração dos anos, tickers e diretório é verificada antes de baixar, ler ZIPs ou gravar informes.
- O coletor obtém só um ZIP mensal e um trimestral por ano, reutilizando os bytes em todos os tickers solicitados.
  Em rede, usa HTTPS da CVM, não segue redirecionamentos, pausa entre requisições, limita a conexão a 12 segundos,
  o download inteiro a 90 segundos e o corpo a 16 MiB (inclusive se não houver Content-Length).
  O leitor mantém seu limite de conteúdo expandido.
- A unidade transacional é o **par de lotes do mesmo ticker e ano**: ambos são lidos por inteiro e validados por
  CNPJ antes de entrar na transação do gravador. Mensal e trimestral são gravados com a trava da classe. Um
  conflito de versão ou erro na gravação de um lote desfaz o outro. Não se abre transação durante downloads.
- Duplicatas idênticas não alteram o histórico nem as fontes já aceitas. Datas e versões novas entram separadamente;
  versões de mesmo identificador com conteúdo divergente são recusadas, sem sobrescrita.
- Se um dos ZIPs anuais falhar, nenhuma carga desse ano é feita. Se um fundo estiver ausente ou um dos seus lotes
  estiver inválido, outros fundos e anos continuam. O comando termina com erro caso alguma carga tenha falhado,
  indicando os pares não aplicados no log. As cargas anteriores válidas não são apagadas.
- A exigência do par de ZIPs pode impedir a carga de um ano novo antes que o primeiro trimestral esteja disponível.
  Não supre lacunas com dados inventados; essa condição exige repetir o comando quando houver fonte adequada.
  Os calendários de informes continuam separados nas respostas da API.

Após carga, consulte `GET /api/fundos/papel` e `GET /api/fundos/papel/KNCR11`.
Datas/versões são as mais recentes importadas por tipo de informe, não uma promessa de que sejam
a publicação mais recente disponível naquele instante na CVM. O comando não altera a visibilidade de
conciliações nem configura publicação em produção.

## Testes

`ImportarFiisPapelTest`: argumentos e opt-in, downloads únicos, falhas isoladas, limite de leitura e limite/timeout
do HTTP também após seus cabeçalhos. `ImportarFiisPapelIT`: PostgreSQL real, teste do rollback do par em
conflito, idempotência e isolamento do RURA11. Em CI, o PostgreSQL é criado pelo Testcontainers.
Para o caso adicional de ZIPs oficiais 2026, use `FUNDO_FIXTURE_CVM_PAPEL_DIR`.
Para testes sem Docker, a variável `FUNDO_PG_TEST_IMPORT_URL` aceita somente um PostgreSQL
descartável em 127.0.0.1, banco exclusivo `carteira_import_teste`, usuário `testador`.

### Regressão com a amostra oficial de 2026

O teste `ImportarFiisPapelIT` usa os ZIPs locais quando
`FUNDO_FIXTURE_CVM_PAPEL_DIR` está definido. A amostra usada neste incremento
tem os seguintes SHA-256:

| Arquivo | SHA-256 |
|---|---|
| `inf_mensal_fii_2026.zip` | `560adc15b4ac316057b70ec9200816fb4ffcc244004582e5ad9707fafd81c91d` |
| `inf_trimestral_fii_2026.zip` | `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe` |

A CVM pode atualizar esses arquivos. Compare os hashes antes de reproduzir o
recorte. O teste confere a proveniência gravada, as cotas decimais do HCTR11 e a
igualdade de todos os informes e posições trimestrais após a segunda carga.

Para validar o histórico, adicione o par de 2021 ao mesmo diretório.
A amostra disponível trouxe oito informes mensais e três trimestrais do IRIM11.
O KNUQ11 está ausente desse par. Se um fundo selecionado tiver somente um dos
lotes, a CLI relata falha para o fundo e o ano, seguindo com as outras seleções.

| Arquivo | SHA-256 |
|---|---|
| `inf_mensal_fii_2021.zip` | `d7450231a77295b9f8a0daac94510062912f6ca8335b0dedc48571123526de0b` |
| `inf_trimestral_fii_2021.zip` | `a099a3504addc22228b0c20a8ba591f7f6dbe3414626c0161f159409288df600` |

## Manifesto de coleta e lacunas históricas

A V26 cria `manifesto_coleta_fii`. Cada tentativa concluída registra uma linha
por ticker e ano, inclusive na reimportação. Os documentos financeiros mantêm
suas chaves e sua proveniência original. O resultado aplicado e os novos
informes ficam na mesma transação. Falhas são registradas após o rollback.

O JSON em `detalhe` registra versão do formato, URLs oficiais, origem local ou
HTTP, hashes dos ZIPs que chegaram, horário de coleta e resultado de leitura.
A cobertura lista competência, versão, entrega, contagem de posições por
informe trimestral e meses sem registro em cada periodicidade. Um trimestre
entregue com zero linhas permanece identificável pela contagem de posições.
O manifesto informa quantas versões foram inseridas e o motivo de falhas.

A referência para lacunas é o mês encerrado anterior à data de execução em
São Paulo. O recorte mensal usa janeiro a dezembro e o trimestral usa março,
junho, setembro e dezembro. Lacuna indica ausência no ZIP examinado. Ela
pode resultar de início de atividade, atraso, ou da data da coleta. Os meses
ainda abertos ficam fora do cálculo, e a cobertura fica nula se a fonte não
pôde ser validada.

- `APLICADA`: ambos os lotes foram validados, inclusive quando inseriram zero versões.
- `CLASSE_AUSENTE`: os dois ZIPs válidos não contêm a classe. A CLI segue com sucesso.
- `PAR_INCOMPLETO`: somente um lote contém a classe. A CLI sinaliza falha para o par.
- `FALHA_COLETA`, `FALHA_LEITURA`, `FALHA_GRAVACAO`: falha de obtenção, conteúdo ou persistência.
  O processamento continua para os outros recortes quando o banco está disponível.

Consulta operacional para revisão:

```sql
select id, ticker, ano, iniciado_em, resultado, detalhe
from manifesto_coleta_fii
where ticker = 'IRIM11' and ano = 2021
order by id desc;
```

### ZIPs históricos de 2016 a 2020

A CVM usa `CNPJ_Fundo` e `Nome_Fundo` nestes ZIPs. O leitor mapeia os dois
nomes ao contrato interno, rejeitando cabeçalhos em que o nome antigo e o
atual aparecem juntos para a mesma coluna. O CNPJ completo, a data, a
versão, o registro CSV e os bytes originais do ZIP continuam identificando
a evidência. Os arquivos a partir de 2021 continuam sujeitos ao cabeçalho
atual.

A carga anual dos dois ZIPs oficiais de 2016 registra os trimestres de
31/12/2016 do KNCR11 v1 (63 linhas) e do MXRF11 v2 (27 linhas). Os CSVs
mensais válidos de 2016 não trazem nenhum registro dessas duas classes. A
cobertura mensal registra as competências ausentes, com zero mensais
inseridos. A comparação registra ausência no ZIP examinado. Essa exceção
é exclusiva para as duas classes e o ano de 2016. ZIP ausente, fonte inválida,
pendência em recorte explícito ou par incompleto fora desse caso continuam
seguindo as regras de falha do importador.

| Ano | Versões mensais importáveis | Versões trimestrais importáveis | Linhas declaradas |
|---|---:|---:|---:|
| 2016 | 0 | 2 | 90 |
| 2017 | 27 | 9 | 450 |
| 2018 | 39 | 13 | 573 |
| 2019 | 62 | 21 | 828 |
| 2020 | 75 | 25 | 1.582 |
| Total | 203 | 70 | 3.523 |

Os números se referem aos nove tickers do catálogo nos ZIPs oficiais
conferidos. IRIM11 e KNUQ11 não aparecem nesse recorte pelo CNPJ atual.
A V32 permite armazenar o ano histórico no manifesto.

Para reproduzir o teste com PostgreSQL descartável, configure
`FUNDO_FIXTURE_CVM_FII_2016_2020_DIR` com os ZIPs abaixo e execute
`mvn -f backend/pom.xml -Dit.test=ImportarFiisPapelIT verify`.

| Ano | SHA-256 mensal | SHA-256 trimestral |
|---|---|---|
| 2016 | `241371adbb9279811fc91dc9cb9ba8dfb6d9f23106b5f7c87b5bb5d810ee1594` | `042079e6bd359145c723987732e1ffe2dd77fc192ec50134d0aec7e869ab5827` |
| 2017 | `4d24ef325dce8a532b9ae65f69ab19c47a01d2c78be136ea9d74d4490fea1f29` | `18edef574db9d35f9620eedcb3123322c86931dbb2d25190205e3a703fe8c289` |
| 2018 | `8ecca5956b4cec26c8c85b6ebcd12d5d78bd31697f8cdc54273187db46907695` | `61406daef4cdf406a8b205d4e70ef90c313fe5219412c1276f63e76bac39459d` |
| 2019 | `ba542efca10362e6ab5a49b56add4374748f6f4eb81c0a2bedb107d144e385b9` | `533551809790a518b2948993088aeaa249c5ddca741606293a253c98602db2fe` |
| 2020 | `aec2dbc88d324d002517e96cc2cf74f404bfe038c1a254f6935ef0af5c411ba5` | `30baf63f9534f49c0b1014eb5eb8dd527ac1835dad6490504088478295916965` |

### Validação em PostgreSQL 16

A carga pelo JAR partiu de um banco descartável migrado até V25. Na sequência,
o Flyway aplicou V26 e o comando processou os nove tickers para os seis anos
de 2021 a 2026. O par de 2026 desta rodada histórica é a coleta anterior, com
mensais até outubro. O teste de integração de 2026 usou a coleta até novembro
documentada acima.

A primeira execução registrou 53 pares aplicados e uma ausência bilateral
(KNUQ11 em 2021), com 603 versões mensais, 199 trimestrais e 22.405 linhas de
posições. A segunda adicionou o manifesto da rodada, com zero novas versões
financeiras e a mesma contagem de posições.

Hashes dos pares adicionais usados na rodada histórica:

| Ano | SHA-256 mensal | SHA-256 trimestral |
|---|---|---|
| 2022 | `a011a17270fadb7cf028bdbb44e134825915954b410977370f4b95957c40aa6a` | `dbc1d45bbe6c57fd36243b97c6a26c513425cd0c81378018839918e9797454e2` |
| 2023 | `8bb50fdb32c3e121a75eff6a4ff2d4efb98dad1b2cfd89957a285d5f0ff7ae16` | `b13bb89ead3e1a6105e0f614016517531cff056380af8a5884690e243fcb4545` |
| 2024 | `b9a8b16336e08658e0a1141622e57f4a31c853b85d0505d5c2ba1c670f66c64d` | `ca4cb41ce9543b3bcbcf581a298adfbc8955af46882b23115902ad61bf29a6c6` |
| 2025 | `9cf39f5e43b5b2ff1fe2798f516f640cea0c8ec9d70f36f9782c3a52f7d52dc7` | `88135a821e9bca6c509c821835a5fbf05dc123928fe399cd2dd05c78fb0a87cc` |
| 2026 até outubro | `ad8b3eeaf642b0f8bc0886050a4367dd2893f25865ef4b8d04393b38e1729e4f` | `4aebd41e4f25c9b59b28f3968fd0f0e4a46b375fb1cc52fb93142308e7f2660b` |

## Atualização incremental e reprocessamento por competência

Para atualizar um ano, repita a carga com `--fiis-papel.ano=AAAA` e os tickers
desejados. A CVM distribui ZIPs anuais. O comando lê ou baixa o par para conferir
os hashes. Se ambos corresponderem a uma carga anual aplicada para aquela classe
no mesmo mês de avaliação, a CLI reutiliza a cobertura anterior, pula o parsing
e registra uma nova tentativa com `detalhe.reutilizadoDe` e zero inserções.
Na virada do mês, a leitura é refeita para atualizar a lista de lacunas.
Um ZIP diferente é lido por inteiro: uma retificação pode afetar qualquer
competência do ano. A chave de persistência continua sendo classe, competência
e versão. A nova versão entra como uma nova linha e a evidência anterior fica
preservada. Divergência de dados na mesma versão provoca rollback da carga do
fundo. Se o ZIP apenas reordenar as posições trimestrais, o comando compara
todas as linhas e suas multiplicidades e mantém a ordem e a proveniência
da coleta original. A ausência de uma versão antiga no ZIP novo não remove dados já gravados.

Para reler somente determinados meses, use `--fiis-papel.competencia=AAAA-MM`
(repetível) com os tickers e sem a seleção por ano. Por padrão, o comando
inclui o mensal do mês solicitado e o trimestral quando o mês encerra um
trimestre. Use `--fiis-papel.periodicidade=mensal` ou
`--fiis-papel.periodicidade=trimestral` para pedir apenas um tipo. O trimestral
aceita março, junho, setembro e dezembro. O comando abre somente os ZIPs
necessários, relê as versões disponíveis nas competências solicitadas e
registra a seleção em `detalhe.recorte`. Cada tentativa é atômica por fundo e
ano. Se faltar uma competência solicitada, a tentativa registra
`PAR_INCOMPLETO` e nenhum dos lotes daquele recorte é aplicado.

```sh
java -jar backend/target/de-olho-no-fundo.jar \
  --spring.main.web-application-type=none \
  --fundo.importar-fiis-papel=true \
  --fiis-papel.ticker=PCIP11 \
  --fiis-papel.competencia=2026-09 \
  --fiis-papel.periodicidade=trimestral \
  --fiis-papel.dir=/dados/cvm
```

Para reproduzir o teste entre coletas, aponte
`FUNDO_FIXTURE_CVM_PAPEL_ANTERIOR_DIR` para o par de 2026 documentado como
“2026 até outubro” e `FUNDO_FIXTURE_CVM_PAPEL_DIR` para o par até novembro.
O teste valida a inclusão de novembro do HCTR11, a preservação integral dos
registros já gravados e o reprocessamento de setembro do PCIP11. O teste
de retificação usa um fixture sintético com versões 1 e 2 para comprovar
a coexistência das versões e a preservação das posições da versão 1.

Downloads CVM de FII, CRI e CRA repetem falhas transitórias de rede e
respostas HTTP 408, 429, 500, 502, 503 ou 504 por até três tentativas.
As esperas crescem de 2 para 4 segundos. Se o servidor pedir uma espera
maior pelo cabeçalho `Retry-After`, o comando a respeita até 30 segundos.
Acima do limite, a execução registra a falha sem insistir. Erros definitivos
como HTTP 404 e corpos que excedem o limite encerram o download. A opção
local continua usando apenas os arquivos selecionados.

### Evidência observada e conciliações revisadas

O manifesto conserva a referência e versão estruturadas em `conflitoTrimestral`
quando o mesmo informe trimestral existente diverge. O rollback preserva o
histórico financeiro, mas não elimina essa evidência. O resumo KNCR/KNSC não
é servido nem re-aprovado se a fonte vigente conflita, ou se uma tentativa
identificou versão mais nova (ou trimestre posterior) ainda não aplicada.
Reimportar os bytes antigos não resolve um conflito. Apenas uma versão superior
validada, com nova conciliação e revisão explícita, permite voltar ao resumo.
Uma falha genérica de coleta ou mensal não equivale por si a contradição
trimestral. Manifestos históricos anteriores a essa evidência estruturada
exigem conferência manual dos conflitos já registrados; mensagens de texto
não são convertidas retroativamente em fatos.

A aquisição e a leitura das fontes solicitadas são independentes. Uma falha
mensal não faz desaparecer uma fonte trimestral válida, mas a atomicidade da
carga continua: nenhuma versão é inserida se o par exigido estiver incompleto.
Ao registrar uma tentativa não aplicada, compara-se cada versão trimestral
validamente lida contra sua versão existente, sob a trava da classe. A lista
`conflitosTrimestrais` registra todas as divergências comprovadas, com data,
versão, SHA do arquivo anterior, SHA do conteúdo anterior/recebido e motivo;
o campo singular legado conserva a primeira divergência. O SHA do novo ZIP
fica em `fonteTrimestral.sha256`. A mera troca da ordem física não configura
conflito: preservam-se as multiplicidades, posições e fonte já armazenadas.
Uma versão nova observada, mesmo recusada por lacuna, fica na cobertura.
Não se infere conflito quando a fonte trimestral não foi validada, nem apenas
porque o SHA do ZIP anual se alterou. A ausência de mensal, um arquivo mensal
ilegível, uma falha de gravação mensal, duas divergências trimestrais no mesmo
lote, reordenação e replay foram testados por `ObservacoesFiiPapelTest` com
cópias variantes dos ZIPs oficiais de 2026; as variantes são adversariais,
não novos arquivos oficiais. O recorte preserva apenas os meses solicitados.

O gate MXRF11 aplica a mesma verificação por competência (não por data mais
recente do fundo), rejeitando nova aprovação ou leitura de uma amostra cuja
fonte trimestral foi contradita em coleta posterior. Reconfere bytes do PDF,
hash das posições persistidas e os registros CSV, chaves, valores e provas
CRI dos vínculos inequívocos do JSON auditado. Eventos continuam disponíveis
pelo código documental, mas o radar do fundo perde códigos derivados da
conciliação bloqueada; o histórico não apresenta comparação se um dos
períodos estiver bloqueado. Junho e setembro são perfis independentes:
a confirmação mensal de outubro não cria um perfil trimestral de outubro.
O teste `ConciliacaoMxrfVigenciaTest` usa as três fontes oficiais, prova
rollback, v2 observada com lacuna, replay de v1, adulterações de bytes e
linhas, histórico e JFL (colisão real, sem vínculo confirmado com o fundo).
O gate não reconstitui o ZIP CRI de todas as posições, nem autoriza um
perfil adicional; os registros consultados são provas de identidade dos
vínculos inequívocos, não uma análise de risco.

### Próxima avaliação: observações de lotes CRI/CRA

`InformesCriGuardados` preserva o lote aceito por competência, mas uma nova
cópia do ZIP anual com outro SHA provoca rejeição e não registra a observação
de retificação. O gate que consome esse lote verifica o hash aceito e as
provas dos vínculos. A simples diferença do ZIP não prova retificação na
competência: outra emissão, versão ou mês pode ter mudado. É necessário
um manifesto próprio de CRI/CRA com periodicidade, competência, hashes de
arquivo e conteúdo, versão por certificado/classe, resultado e inconsistências;
comparar semanticamente os dados do mês antes de classificar uma divergência
ou versão posterior, preservar lotes e revisões anteriores, e integrar essa
evidência aos gates e radar com regressões de reordenação, retificação
observada não aplicada e replay. Não bloquear por erro de rede nem substituir
o lote aceito automaticamente. Esta é uma mudança de contrato mais ampla,
não incluída nesta revisão. Nenhuma lacuna autoriza inferir risco ou devedores.

### Observações mensais conflitantes (etapas finais)

Além da observação trimestral, o manifesto registra `conflitosMensais` com a
competência (primeiro dia do mês), versão, SHA do arquivo anterior e campos
divergentes; o SHA recebido continua em `fonteMensal`. A comparação usa os
mesmos campos e precisão decimal da gravação. Outra compactação do ZIP, por si
só, não constitui conflito. Mesmo se a coleta trimestral falhar ou a transação
anual for revertida, a tentativa registra toda divergência nos meses efetivamente
interpretados. Um replay do arquivo anterior não apaga a evidência. Uma versão
posterior observada mas ainda não aplicada também suspende a vigência da versão
atual; uma versão posterior efetivamente aplicada supera evidências de versões
inferiores. Ausência de mês ou falha de leitura não prova retificação.

A consulta interna `VigenciaInformeFii.evidenciaMensalDivergente` usa a identidade
da classe e a competência literal; uma observação não é propagada para um
fundo ou mês diferente. Os manifestos anteriores continuam válidos. Nenhuma
mudança estrutural de banco foi necessária para o novo campo aditivo.
