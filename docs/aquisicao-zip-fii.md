# Aquisição controlada de pares CVM FII

A etapa de aquisição prepara um **staging novo e local**, não escreve no
banco, não executa o importador Java e não promove conteúdo divulgado.
É complementar ao [planejador](planejamento-atualizacao-fii.md) e ao
[importador](importacao-fiis-papel.md). O ZIP é anual, por isso o recorte
selecionado consiste em pares mensal/trimestral de anos inteiros.

## Entrada e comandos

Use a fotografia de catálogo v1 do planejador, com o instante da
observação e os nomes/mtime observados; não forneça URLs ou cabeçalhos
externos. Se faltar um dos dois nomes do ano pretendido, nenhum download
é iniciado, inclusive na janela esperada do início do ano. Cabe ao
planejador interpretar eventual ausência esperada.

```sh
# Ensaio sem rede: diretório de saída deve ser novo, com pai já existente
python3 scripts/adquirir_zip_fii.py --catalogo catalogo.json \
  --ano 2024 --ano 2025 --fixtures /dados/fixtures-laboratorio \
  --saida /dados/staging/ensaio-001

# Somente quando explicitamente autorizada uma coleta real das fontes oficiais:
python3 scripts/adquirir_zip_fii.py --catalogo catalogo.json \
  --ano 2024 --ano 2025 --baixar --saida /dados/staging/coleta-001
```

A origem HTTPS é construída pelo código, exatamente nas duas rotas
`https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_AAAA.zip`
e `https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_AAAA.zip`.
Não aceita URLs do catálogo, proxies de ambiente, redirecionamentos (nem
dentro do domínio), downgrade HTTP ou validação TLS desativada. O código
interrompe diante de resposta não esperada em vez de contornar a origem.

### Limites por rodada

- Até 4 anos distintos / 8 ZIPs; anos entre 2016 e o ano atual em São Paulo.
- Máx. 180 segundos de parede (CLI POSIX, incluindo leitura e validação),
  15 segundos de timeout de operação de rede, até 3 tentativas por arquivo
  em erros transitórios. Sem paralelismo.
- HTTP 408/429/500/502/503/504 ou falha transitória de transporte; backoff
  de 2 e 4 segundos, respeita `Retry-After` até 30 segundos. Acima desse
  limite encerra sem insistir. HTTP 404, redirect e TLS inválido não são
  repetidos. Corpo vazio, tamanho incorreto ou ZIP inválido não são
  convertidos em sucesso.
- Até 16 MiB comprimidos por ZIP (como importador existente), 96 MiB
  expandidos e 128 entradas por ZIP; confere Content-Length quando enviado,
  lê em blocos e calcula SHA-256. Limite máximo teórico de tentativas da
  rodada: 24 solicitações, sujeito ao timeout global.
- Valida central directory, nomes CSV relativos no padrão do ano e tipo,
  unicidade, presença de geral e complemento/ativo conforme o importador,
  tamanho e CRC de todos os membros, incluindo não usados no parser.
  Rejeita symlinks/special files, path traversal, entradas criptografadas
  e compressões inesperadas. Não extrai arquivos nem interpreta CSV.

Um lock exclui outra execução cooperativa para o **mesmo destino**.
O par ou conjunto solicitado é recebido em diretório temporário privado
no mesmo filesystem e renomeado de uma vez para o destino novo apenas
depois de toda a validação. Arquivos de staging anteriores não são
sobrescritos. Uma falha limpa o temporário e lock em encerramento normal;
SIGKILL, falha de disco ou queda de máquina podem deixar diretório/lock
órfão, devendo ser triados manualmente antes de retomar. Confira manifesto
completo e códigos de saída; não force remoção automática do lock alheio.
O caminho pai deve ser uma área controlada pelo operador, não pública.
Renomeação atômica não é garantia de persistência contra perda de energia.

## Evidência para o planejador

O staging contém os ZIPs originais e `manifesto_aquisicao.json`: hash,
tamanho, número de entradas, CRC validado, tentativas, origem declarada,
horário de conferência, recorte e início/fim da rodada. O modo HTTPS
também gera `conferencia.json` compatível com o plano v1 e nova origem
`DOWNLOAD_CVM_HTTPS`, vinculada à fotografia e à URL oficial de cada nome.
No modo fixture, a origem é `FIXTURE_LOCAL`; **não** se gera conferência
remota, mesmo se os arquivos locais originalmente vieram da CVM.

```sh
python3 scripts/planejar_atualizacao_fii.py --catalogo catalogo.json \
  --catalogo-anterior catalogo-anterior.json \
  --conferencia /dados/staging/coleta-001/conferencia.json \
  --dir /dados/staging/coleta-001 --manifestos manifestos.jsonl \
  --ano-inicial 2022 --ticker KNCR11 --avaliado-em <instante-ISO-com-fuso>
```

Na execução, substitua o último argumento por instante atual posterior
à coleta. Para fixture, omita a conferência. O plano continua a exigir
reconferência quando metadado mudou e não há bytes confirmados, sem
confundir aquisição com aplicação. SHA igual não avança competência.
O manifesto não afirma versão, retificação, entrega do mês, pagamento,
vigência, cobertura integral ou consistência de linhas CSV. Essas
validações permanecem no importador e módulos existentes. O staging
contém uma fotografia dos bytes na obtenção, não garantia de estabilidade
remota depois dela. Nenhum scheduler, runner de banco, deploy ou promoção
foi ativado.

Retorno 0 significa staging completo no recorte solicitado; 2 sinaliza
falha/entrada inválida ou prazo interrompido. Não automatizar a promoção
a partir desse código. Se um prazo expirar precisamente após a renomeação,
o staging integral pode já existir; verifique o manifesto/hashes antes de
decidir nova rodada.

## Validação reproduzível

`PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s scripts -p test_adquirir_zip_fii.py -v`.

Foram ensaiados o entrypoint com fixtures locais (sucesso, par incompleto,
ZIP truncado, não sobrescrita), transporte injetado (origem oficial,
retry, limites, CRC, redirects, timeout/limpeza, lock e integração da
conferência ao entrypoint do planejador). Não foi feita chamada real à
CVM. Em laboratório, arquivos oficiais congelados 2022–2025 (8 ZIPs,
13.631.499 bytes comprimidos e 101.062.180 expandidos) foram adquiridos
pelo modo fixture e validados sem extrair; não foram importados nem
reclassificados dados. O catálogo usado nessa prova é sintético e não
comprova a listagem atual.

Na integração, o mesmo entrypoint validou os 22 ZIPs oficiais congelados
de 2016 a 2026, em três rodadas de até quatro anos:
25.971.872 bytes comprimidos e 191.560.752 expandidos, CRC conferido para
todas as entradas. A rodada que recebeu fixtures por symlink foi recusada;
a repetição usou os arquivos regulares originais em uma pasta de ensaio.
Nenhuma das três rodadas válidas gerou confirmação de download remoto.
