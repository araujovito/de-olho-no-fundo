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
em 2021 e vai ao ano corrente. Um ano permitido não garante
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
O KNUQ11 está ausente desse par. Se um fundo selecionado não tiver os dois
lotes, a CLI relata falha para o fundo e o ano, seguindo com as outras seleções.

| Arquivo | SHA-256 |
|---|---|
| `inf_mensal_fii_2021.zip` | `d7450231a77295b9f8a0daac94510062912f6ca8335b0dedc48571123526de0b` |
| `inf_trimestral_fii_2021.zip` | `a099a3504addc22228b0c20a8ba591f7f6dbe3414626c0161f159409288df600` |
