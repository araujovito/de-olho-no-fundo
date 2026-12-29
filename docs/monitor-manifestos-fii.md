# Triagem operacional local de coletas FII

O importador opt-in já suporta recortes anuais ou por competência, reutilização
de hashes no mesmo mês de avaliação, transações e tentativas limitadas; ver
[importação](importacao-fiis-papel.md#atualização-incremental-e-reprocessamento-por-competência).
A triagem abaixo não cria outro importador. Detecta coletas que falharam,
recortes sem tentativa/aplicação, lacunas e histórico de contradições.

## Uso (somente laboratório)

Exporte os manifestos do ano a partir de um banco **descartável**, em uma
transação somente leitura. Use um usuário de leitura existente; não conceda
privilégios públicos novos. Escolha explicitamente o socket local, porta,
usuário e nome do banco de homologação. Sem URL de produção. A consulta
não lê posições financeiras nem modifica o banco. O modo quiet/tuples-only
gera uma linha JSON por registro, não o formato texto escapado de `COPY`.

```sh
umask 077
psql -X -qAt -v ON_ERROR_STOP=1 -h /tmp/socket-laboratorio -p 55432 \
  -U leitor_local -d carteira_homologacao > manifestos-2026.jsonl <<'SQL'
begin read only;
set local statement_timeout = '20s';
set local timezone = 'UTC';
select row_to_json(m)::text from (
  select id, ticker, cnpj_classe, ano, iniciado_em, resultado, detalhe
  from public.manifesto_coleta_fii
  where ano = 2026 and ticker in ('KNCR11', 'PCIP11')
  order by id
) m;
commit;
SQL
# Só use a exportação se o psql anterior terminou com código 0.
python3 scripts/monitorar_coleta_fii.py \
  --manifestos manifestos-2026.jsonl --ticker KNCR11 --ticker PCIP11 \
  --competencia 2026-09 --periodicidade trimestral \
  --avaliado-em 2026-12-29T12:00:00Z --limite-dias 45 > triagem.json
```

O limite de idade é explícito, em dias corridos, não um SLO oficial:
45 dias é ilustração, não prazo regulatório. Para competências históricas,
decida se uma nova coleta anual é necessária para pesquisar retificações.
O relógio de referência é explícito e usa o mês de São Paulo já encerrado.
O script trabalha somente com exportação local, limitada a 64 MiB. Não
abre conexões, não importa arquivos, não cria coleta fictícia nem agenda
alertas. Guarda o JSON onde o operador escolher por redirecionamento.

- Código 0: nenhum alerta **no recorte da exportação fornecida**.
- Código 1: há pendência; o JSON continua sendo emitido.
- Código 2: erro de leitura/contrato/seleção, sem conclusão.

Confira a integridade da extração (saída do psql e recorte solicitado);
JSONL incompleto ou exportação filtrada indevidamente não prova ausência
da fonte nem do informe na base. Arquivo vazio gera pendência em todos os
tickers pedidos. A identidade classe/ano não pode ser ambígua. O formato
exige manifestos v2; uma versão desconhecida falha de modo explícito.

## Leitura e triagem

| Sinal | Interpretação limitada | Próxima ação manual |
|---|---|---|
| `SEM_TENTATIVA` | Recorte não aparece no arquivo fornecido | Conferir escopo/ano da extração e selecionar recorte na CLI |
| `FALHA_NA_ULTIMA_TENTATIVA` | Falha de coleta/leitura/gravação ou par incompleto | Consultar manifesto pelo ID, conferir arquivo e preparar nova carga local |
| `CLASSE_AUSENTE_NA_ULTIMA_TENTATIVA` | Classe ausente nos ZIPs; não é sucesso de ingestão | Conferir registro/identidade, início de atividade e competência |
| `LACUNA` | A tentativa aplicada não encontrou o mês examinado | Verificar entrega e origem; não zerar posição nem remover evidência |
| `NAO_VERIFICADA` | Cobertura não prova o recorte | Conferir detalhes e origem do manifesto |
| `SEM_APLICACAO_REGISTRADA_DO_RECORTE` | Nenhuma aplicação cobre explicitamente o mês no material consultado | Selecionar competência de laboratório e validar fonte |
| `APLICACAO_ACIMA_LIMITE_OPERACIONAL` | Início da última aplicação cobre mês, mas excede limite escolhido | Conferir necessidade de nova coleta |
| `CONFLITOS_REGISTRADOS_REQUEREM_TRIAGEM` | Um ou mais conflitos históricos do recorte | Conferir versões e resolução no módulo de vigência, sem apagar trilha |

A última tentativa pode falhar e ainda existir aplicação antiga; os campos
são independentes. `APLICADA` em uma carga anual não implica aplicação de
todos os meses: somente um informe listado na cobertura do período conta
para `ultima_aplicacao_com_informe`. A reimportação idempotente pode
confirmar a mesma versão com zero inserções e traz `reutilizado_de`.
Uma tentativa seletiva de novembro não atualiza artificialmente setembro.
Tentativas anuais anteriores ao mês encerrado não são atribuídas a um
recorte futuro, salvo informe/lacuna explicitamente observados.

O manifesto traz início da tentativa e horário de coleta da fonte, mas
não horário de conclusão; a idade é medida do início da aplicação
registrada. Timestamps de coleta, hashes, origem e versões são apresentados
se registrados. O monitor conserva também conflitos anteriores a uma
aplicação posterior: aponta a necessidade de triagem, não declara
contradições atuais nem que versões posteriores resolvem automaticamente
todos os conflitos. Este relatório não substitui as regras de vigência do
backend, não mede completude integral dos ZIPs e não afirma pagamento,
retificação, inadimplência ou perda.

## Ainda necessário para produção

- Manifestações equivalentes e cobertura verificável para CRI/CRA, eventos,
  PDFs gerenciais e demais fontes, sem tratar ausência de documento como
  inexistência de evento.
- Runner com lock global, timeout de ponta a ponta e orçamento por rodada;
  distinguir morte do processo de falha já registrada em manifesto.
- Exportação supervisionada com identidade do recorte e horário de
  conclusão reais; telemetria, histórico de incidentes e alerta com
  tolerância definida; política de armazenamento e rotação dos artefatos.
- Separar atualização de dados e promoção de versão/ambiente após aceite;
  nenhum serviço de produção, perfil público ou agendamento foi alterado.

Testes: `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s scripts -p test_monitorar_coleta_fii.py -v`.
