# Observabilidade operacional: primeiro incremento

A API registra um Timer Micrometer (`carteira.api.requisicoes`) por duas etiquetas
de universo fechado: `familia` e `resultado`. Cada requisição HTTP síncrona que
chega ao filtro para `/api` tem uma atualização, inclusive a rejeição antes do
controller. Não há consulta ao banco para medir, nem serviço externo, nem logs
adicionados por este filtro.

| Família | Prefixo |
|---|---|
| fundos-papel | /api/fundos/papel e /api/v1/fundos/papel |
| fundos-rura | /api/fundos/rura11 |
| credito | /api/credito |
| devedores | /api/devedores |
| companhias | /api/companhias |
| fatores | /api/fatores |
| comparador | /api/comparador |
| alertas | /api/alertas |
| operacao | /api/v1/operacao |
| outras | demais /api |

Os resultados são `2xx`, `3xx`, `4xx` (exceto 429), `429`, `5xx` (exceto 503), `503`, `sobrecarga` (503 recusado pelo limitador) e `outro`.
Uma exceção não tratada que sai da cadeia conta como 5xx; as exceções já traduzidas
em resposta usam o status dessa resposta. A cardinalidade das duas etiquetas
é limitada a 80 combinações, independentemente de tickers, códigos, competência,
URLs, queries, cabeçalhos, IPs ou payloads. Nenhum desses identificadores é usado
como etiqueta. Tráfego fora de /api (incluindo health) não entra nessa métrica.
A medição não abrange rejeições no balanceador/proxy antes de chegar à aplicação
nem o processamento assíncrono após o retorno da cadeia (nenhum controller de
leitura atual é assíncrono).

## Como consultar sem abrir métricas públicas

Por padrão somente `/actuator/health` continua exposto por HTTP. Não há endpoint
HTTP de métricas operacionais. Ative o perfil adicional `metricas-locais` **apenas
no processo que deseja inspecionar**. Por exemplo, em ambiente público já
configurado corretamente, preserve todos os demais perfis/variáveis:

```sh
SPRING_PROFILES_ACTIVE=publico,metricas-locais java -jar backend.jar
```

O perfil habilita JMX, inclui apenas o endpoint operacional Actuator em JMX e
mantém health na mesma porta HTTP. O processo continua usando o banco e
privilégios normais do seu perfil; não use esse comando para contornar a
configuração de leitura ou as migrações separadas.

No host e com o mesmo usuário do processo Java, abra o JConsole (disponível no JDK),
selecione a JVM local e a aba **MBeans → org.springframework.boot → Endpoint →
Metricasoperacionais → Operations → ler**. A operação retorna as séries com
`familia`, `resultado`, `contagem`, `totalMs` e `maxMs`. Não use `jmxremote`,
não publique portas JMX, e não amplie a exposição web do Actuator. Essa é
inspeção diagnóstica local, não uma interface pública. Em container, a inspeção
exige acesso autorizado à JVM no seu namespace; não abra acesso remoto para
contornar isso. Desative o perfil ao concluir se a inspeção local não for necessária.

## Uso para linha de base e futuros SLOs

- Tire duas amostras da mesma instância em uma janela definida. Calcule
  `N = Δcontagem` por família, somando todos os resultados.
- Vazão observada: `N / duração_em_segundos`; latência média:
  `ΣΔtotalMs / N`. Separe as respostas 2xx das rejeições para que respostas
  rápidas de erro não escondam lentidão do atendimento real.
- Erros do servidor na janela: `Δcontagem_5xx / N`; acompanhe separadamente
  `Δcontagem_429 / N` e `Δcontagem_sobrecarga / N` para saturação; inclua
  também 503 e sobrecarga no numerador de erros totais do servidor. 4xx podem indicar requisição inválida ou
  rota ausente, não necessariamente falha do servidor.
- `maxMs` é o máximo recente da janela interna de Micrometer (não o máximo
  histórico nem p95/p99). O agregado não permite reconstruir percentis.
- Sem tráfego não existe taxa observada válida. Se a instância reiniciar ou o
  contador reduzir, descarte o delta que cruza o reinício. Os números são locais
  ao processo e não sobrevivem ao reinício. Um futuro coletor privado deverá
  tratar reinícios, agregar instâncias e guardar séries por janela.

Antes de pactuar objetivos de disponibilidade ou latência, faça medições com
dados e carga representativos, separe tráfego válido de sondagens/falhas e
estabeleça com o responsável os denominadores e janelas. Esta etapa não oferece
SLA, alertas persistentes, monitoramento do frontend ou percentis. Ela fornece a
base para decidir um SLO realista e instrumentar histogramas/monitor privado
depois.

## Verificação

`MetricasHttpTest` exercita MockMvc (sucesso, 429 antes do controller, 404,
500, 503, 503 por sobrecarga e exceção), verifica a soma da duração por relógio controlado e que valores
de rota e query não viram etiquetas. `MetricasExposicaoTest` sobe Tomcat real em
loopback e porta aleatória, confere health 200 e métricas HTTP 404 com e sem perfil
local, e executa de fato a operação do MBean no perfil habilitado.
