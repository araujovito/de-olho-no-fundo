# Executor local e monitor de ciclos de coleta (opt-in)

Estes comandos não agendam, não disparam coletas automaticamente e não mudam o deploy. O executor roda um comando existente escolhido explicitamente pelo operador. O monitor lê metadados locais, independentemente da coleta e sem acessar banco, CVM ou FNET. Ambos exigem Linux/POSIX, Python 3 e um diretório **local, privado, persistente e exclusivo por ciclo lógico/fonte**, sob uma única conta operacional (incluindo ancestrais confiáveis do caminho); não usar NFS, buckets nem diretórios graváveis por terceiros. Usar caminhos diferentes para ciclos com independência deliberada (mas o lock não controla concorrência entre diretórios distintos). Compartilhar o mesmo diretório entre todas as chamadas do ciclo que devam excluir umas às outras.

## Ensaio sem banco ou rede

O horário esperado identifica uma ocorrência do ciclo, não a competência financeira. Use o mesmo timestamp explícito, com fuso, no executor e no monitor. No exemplo, a ocorrência passada está em UTC para facilitar a reprodução:

```sh
estado=$(mktemp -d)
previsto=2026-01-01T00:00:00Z

python3 scripts/executar_ciclo_coleta.py monitorar \
  --estado-dir "$estado" --previsto-em "$previsto" --tolerancia-segundos 300

python3 scripts/executar_ciclo_coleta.py executar \
  --estado-dir "$estado" --previsto-em "$previsto" --timeout-segundos 10 \
  -- python3 -c 'print("execucao de ensaio")'

python3 scripts/executar_ciclo_coleta.py monitorar \
  --estado-dir "$estado" --previsto-em "$previsto" --tolerancia-segundos 300
```

A primeira verificação acusa `SEM_INICIO` (código 1); a execução e a segunda verificação retornam `SUCESSO_PROCESSO` (código 0). A opção `--agora 2026-01-01T00:00:01Z` do monitor simula um relógio anterior à janela tolerada. Não usar essa opção em monitoramento real.

## Fase seguinte: integração sob autorização específica

1. Em ambiente isolado, selecionar a coleta no [procedimento de importação multifundo](importacao-fiis-papel.md), com fontes, anos/recortes, opt-in, banco e conta corretos. Não usar o perfil público para gravar.
2. Ensaiar o **processo diretamente rastreável** (por exemplo, Java em primeiro plano com a opção documentada), e usar o executável e os argumentos já conferidos após `--`. Não usar shell intermediário com redirecionamento/log não autorizado, serviços via daemon, containers iniciados por Docker Compose, comandos assíncronos ou programas que criem outra sessão/grupo; encerrar somente o cliente Docker não garante encerrar o container.
3. Medir duração de cargas e replay representativos antes de definir timeout, periodicidade e tolerância. `--timeout-segundos` (1–86.400) e `--tolerancia-segundos` (1–86.400) são explícitos; encerramento recebe até `--graca-termino-segundos` (default experimental 3, máximo 30) antes de SIGKILL. Guardar capacidade de recuperação; não interpretar como SLA.
4. O escalonador futuro deverá calcular o horário esperado de forma consistente, inclusive fuso e mudanças de calendário, passar o mesmo instante em ambos os comandos e evitar ciclos duplicados. O monitor deve rodar fora do próprio comando de coleta: aguardar a janela de tolerância, alertar sobre ausência/falha/travamento e recuperação, deduplicar alertas e monitorar também o próprio processo supervisor. Este executor **não é** um agendador.
5. Antes de produção: rodar ensaio de indisponibilidade da origem e do banco, recuperação após kill/crash, reconciliação/rollback de recorte e saturação de disco, validar que não há tarefas remotas órfãs. Definir responsável, orçamento de tempo, retenção de histórico e procedimento manual de interrupção/reprocessamento. Nenhum scheduler, serviço, cron, custo, credencial, endpoint ou mudança de infraestrutura é criado aqui.

## Contrato operacional

O arquivo `ciclo.lock` permanece no diretório; nunca remover/renomear durante uso. A aquisição exclusiva é não bloqueante. Uma execução recusada por concorrência sai com código 75, estado `CONCORRENTE_RECUSADO`, e não substitui tentativa/sucesso anteriores. O próximo processo poderá iniciar quando o descritor for liberado. O filho direto herda o descritor para manter a exclusão se o executor morrer, enquanto conservar o FD. Não há exclusão distribuída entre máquinas, volume externo ou comandos executados fora do runner.

O executor e monitor exigem que o diretório e os arquivos sejam do UID efetivo e não tenham permissões para grupo/outros; recusam links simbólicos, arquivos não regulares e aliases por hardlink. A abertura do diretório e as operações por descritor evitam seguir symlinks de estado. Se o diretório não existir, somente o executor poderá criá-lo (modo 0700).

Cada tentativa tem UUID e três registros: `<uuid>.inicio.json`, `<uuid>.fim.json` e `status.json` (última tentativa e último processo com código zero). Todos são escritos com temporário no mesmo diretório, modo 0600, flush/fsync, rename atômico e fsync de diretório. A transição para execução é registrada antes de criar o processo. O fim é gravado antes da atualização do status e pode ser recuperado pelo monitor/runner se houver queda nessa janela. Não há garantia transacional entre arquivos ou após perda/corrupção de volume; estado inválido é erro operacional, não sucesso. O histórico de início/fim cresce a cada execução; não existe limpeza automática.

Código do executor: 0 processo finalizou com zero, 1 falha do subprocesso/timeout/interrupção, 2 erro operacional/argumento, 75 concorrência. O subprocesso roda numa nova sessão/grupo POSIX, com timeout de espera real (relógio monotônico do Python) seguido de TERM/KILL de todo o grupo; descendentes que permaneçam no grupo também recebem os sinais. O encerramento de um líder bem-sucedido também limpa descendentes restantes daquele grupo. Identificadores numéricos POSIX de processos/grupos podem ser reutilizados pelo sistema; a limpeza imediata utiliza o grupo recém-iniciado, mas não fornece identidade global persistente nem garantia contra uma corrida extrema de reutilização de PID após o reap do líder. Evitar pressão artificial de PIDs e usar supervisor/cgroup próprio antes de produção. O limite não é proteção contra processos que escapem para outra sessão/grupo, tarefas no kernel sem resposta ou trabalho já delegado a outro serviço. SIGTERM/INT do executor tentam fazer limpeza e registrar interrupção; SIGKILL, queda da máquina ou perda do disco podem impedir qualquer limpeza/registro. Sem supervisor externo, um órfão pode continuar após SIGKILL do executor; o lock herdado reduz o risco de overlap, mas não impede que o órfão feche esse FD ou escape do grupo. O monitor sinaliza atraso, não mata PIDs e não substitui o supervisor.

Estados do monitor:

| Estado | Significado |
| --- | --- |
| AGUARDANDO_INICIO | Ocorrência ainda dentro da janela; início não registrado |
| SEM_INICIO | Ocorrência esperada sem tentativa após a janela |
| EM_EXECUCAO | Há início sem fim, lock ocupado e dentro do prazo tolerado |
| EXECUCAO_SEM_CONCLUSAO | Há início sem fim e lock livre; queda/crash ou conclusão não registrada |
| EXECUCAO_ACIMA_PRAZO | Há início sem fim, lock ocupado além do prazo + tolerância |
| SUCESSO_PROCESSO | Processo da ocorrência esperada encerrou com código zero |
| TIMEOUT / INTERROMPIDO / FALHA_PROCESSO / FALHA_INICIO | Encerramento não bem-sucedido |
| CICLO_ESPERADO_NAO_E_O_ULTIMO | A consulta não se refere à ocorrência atual mais recente |
| RELOGIO_INCONSISTENTE / ERRO_OPERACIONAL | Relógio incompatível ou estado impossível de validar |

O monitor retorna 0 para aguardando, em execução dentro do prazo e sucesso; 1 para situações anômalas; 2 para erro de leitura/validação/argumento. Ele verifica uma ocorrência esperada atual; não certifica o calendário histórico e não pode detectar instantaneamente SIGKILL do executor enquanto o filho ainda conserva o lock. Após expirar o prazo, sinaliza atraso mesmo que a exclusão se mantenha.

`SUCESSO_PROCESSO` não quer dizer que todos os informes foram encontrados, aplicados ou estão vigentes, nem que os dados foram reconciliados: os ciclos existentes podem registrar falhas parciais apesar do código zero. Usar a [triagem de manifestos de coleta](monitor-manifestos-fii.md), os manifestos financeiros de importação e a [qualidade operacional](operacao-prontidao.md) em paralelo. O último sucesso do **processo** é preservado após falha, não promovido a novo resultado financeiro.

Por segurança, argumentos, ambiente, caminho de executável, mensagens de exceção e stdout/stderr de comandos não entram no status, histórico ou saída do executor. O subprocesso tem stdin/stdout/stderr redirecionados a /dev/null; isso prioriza metadados seguros, mas reduz diagnóstico. Não passar credenciais em argumentos (também visíveis à tabela de processos/shell); usar os mecanismos de autenticação já aprovados no processo e, se necessário, provisionar logs próprios protegidos e redigidos. Arquivos de diagnóstico produzidos pelo comando em si estão fora desta garantia.

## Teste local

```sh
python3 -m unittest discover -s scripts -p test_executar_ciclo_coleta.py -v
```

As fixtures são subprocessos sintéticos, sem banco, sem rede. Verificam código de saída, preservação de último sucesso, lock, detecção de ausência/crash, recuperação da janela de gravação, encerramento de descendente resistente a TERM e ausência de credencial sintética nos manifestos. O teste de kill usa exclusivamente os PIDs que ele mesmo iniciou.
