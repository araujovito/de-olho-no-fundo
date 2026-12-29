# Triagem de incidentes — Carteira Aberta

Guia para homologação e futura operação. Não instala monitoramento,
não agenda processos, não atribui responsáveis nem autoriza mudanças de
infraestrutura. O objetivo é identificar a falha antes de decidir se
devemos bloquear uma publicação ou somente sinalizar falta de dados.

## 1. Separar disponibilidade, dados e observação

| Evidência | Diagnóstico inicial | Próxima verificação |
| --- | --- | --- |
| Liveness não responde | Processo ou transporte indisponível | Verificar instância e processo com acesso autorizado. Readiness também deve ser conferida. |
| Liveness 200 e readiness 503 | API viva, dependência ou schema sem prontidão | Conferir conexão, papel leitor, pool e versão das migrations. Não repetir gravações nem usar papel administrador para mascarar o problema. |
| Backend pronto e frontend 503 | Falha entre frontend e API, ou contrato de prontidão incompatível | Conferir destino de API autorizado e versão dos dois serviços. |
| Readiness 200 e qualidade 503 | Não foi possível medir atualização | Não publicar o painel como saudável; investigar a consulta e seu limite. |
| Qualidade 200 com ATENCAO, SEM_DADOS ou recorte contestado | Lacuna ou divergência financeira, não necessariamente indisponibilidade da aplicação | Abrir competência, origem, manifesto e vigência exata. Preservar a indicação pública de lacuna. |
| Última amostra de métricas ausente, lacuna ou reinício | Observação inconclusiva | Conferir o coletor local e continuidade das amostras, sem inferir zero erro. |
| 503 de saturação e sondas disponíveis | Limite de leituras simultâneas atingido | Acompanhar taxa e duração com volume observado; conferir recuperação. Não elevar limites antes de medir o banco e a borda. |

As quatro sondas e sua interpretação estão em
[Operação de leitura](operacao-prontidao.md). Os testes de falha devem
usar apenas homologação isolada. Um HTTP 200 isolado não prova conteúdo
correto, cobertura, disponibilidade histórica nem ausência de falha.

## 2. Triagem de atualização e documentos

1. Conferir o horário esperado do ciclo, o estado do
   [runner local](runner-ciclos-coleta.md) e a última tentativa.
   Se não há início/fim ou o prazo foi excedido, não disparar outro
   processo enquanto a exclusão ou a identidade do processo forem incertas.
2. Se o runner informa sucesso, conferir também o
   [manifesto financeiro](monitor-manifestos-fii.md). Código zero do
   subprocesso não prova que o período foi importado.
3. Se há arquivo novo ou metadado diferente, usar o
   [planejamento offline](planejamento-atualizacao-fii.md) e confirmar
   os bytes da origem. Data de coleta e competência são conceitos
   diferentes. Um ZIP íntegro não prova validade econômica.
4. Se houve conflito da mesma versão, manter a fonte contestada e a
   trilha original; o replay de um arquivo anterior não é resolução.
   Encaminhar identidade ambígua e divergência documental à revisão
   humana. Não ajustar, remover ou arredondar valores para fechar totais.
5. Se um PDF não pôde ser lido ou a fonte não respondeu, registrar a
   lacuna. Não contar ausência de evento, ausência de pagamento ou
   valor zero. Exposição do fundo, saldo do lastro e perda não são
   intercambiáveis.

A avaliação pública pode mostrar recortes disponíveis com ressalvas
mesmo quando outro recorte está pendente. Decidir interdição com base
no contrato afetado, não apenas na existência de uma falha de origem.

## 3. Release, backup e recuperação

- Interromper uma **promoção planejada** se o SHA não for o aprovado,
  CI obrigatório falhar, o smoke de conteúdo falhar, ou a recuperação
  aceita estiver indisponível. Consulte
  [portão de release](portao-release-producao.md); não contornar um gate.
- Se houve migração parcial/incompatível, preservar banco original,
  evidências e arquivo de backup. Não rodar downgrade destrutivo,
  apagar migrations, remover constraints ou restaurar no mesmo banco.
- Ensaiar em destino novo e isolado conforme
  [backup e recuperação](ensaio-backup-recuperacao.md); exigir
  fingerprint, validação de Flyway, permissões separadas e smoke.
  Hash igual do dump não autentica origem nem garante ACL/papéis.
- A troca efetiva, reconciliação de escritas, janela de manutenção,
  retorno ou correção para frente dependem do responsável e de uma
  autorização de produção separada. Sem essa decisão, parar antes
  de modificar serviço, credencial, configuração ou tráfego.

## 4. Evidência mínima do incidente

Registrar em local de acesso restrito, com retenção aprovada:

- início e última observação com fuso; ambiente, componente e SHA;
- sonda, estado, competência e fonte afetados, quando aplicável;
- extensão confirmada e o que ainda não pôde ser medido;
- ação e responsável, sem copiar segredos, IP de visitantes, URLs
  privadas, extratos de carteira, dumps ou logs brutos para o Git;
- verificação após a ação e critério objetivo de encerramento.

O fechamento exige evidência correspondente à falha: prontidão e
conteúdo recuperados, nova aplicação com manifesto íntegro, resolução
documental autorizada ou medição voltou a ser contínua. Não fechar por
um alerta isolado que deixou de aparecer. Para métricas, uma janela
sem tráfego/limiares não é comprovante de recuperação; veja
[avaliação local](monitoramento-metricas-locais.md).

## 5. Decisões antes de ativar monitoramento de produção

Definir explicitamente RPO/RTO, janela e volume mínimos de métricas,
SLOs/limiares, cadência e tolerância por fonte, retenção, canal de
alerta, política de escalonamento, responsável e suplente, capacidade
e orçamento. Ensaiar uma ocorrência simulada por classe acima e
documentar o resultado. Não inventar SLA, impor carga agressiva a
terceiros ou habilitar JMX remoto para tornar a coleta acessível.
