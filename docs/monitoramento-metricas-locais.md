# Histórico e avaliação local das métricas operacionais

Complementa [Métricas operacionais](metricas-operacionais.md) sem mudar as
rotas, a exposição HTTP do Actuator nem a infraestrutura. O coletor é
**opcional e local**; não é iniciado pela API. Não há instalação, serviço
externo, envio de alertas nem alteração de produção nesta etapa.

## Requisitos e segurança

- Linux, Python 3 com SQLite da biblioteca padrão e JDK 21 com módulo
  `jdk.attach` e compilador de código-fonte (um JRE mínimo não basta).
- JVM da aplicação no mesmo host, usuário do sistema e namespace de PID do
  coletor, com autorização de Attach e perfil adicional `metricas-locais`
  ativo. Deve continuar com os perfis existentes, inclusive `publico` quando
  aplicável.
- O coletor usa o PID escolhido pelo operador, o Attach API do JDK e apenas o
  agente de gestão **local** da JVM (sem endereço JMX arbitrário, configuração
  de porta remota ou credenciais). O perfil habilita somente o MBean
  `Metricasoperacionais`. Não habilite JMX remoto nem relaxe isolamento de
  processos para rodar o coletor.
- Use um diretório privado por instância lógica da API, fora do checkout e de
  pastas compartilhadas. O operador deve usar um único coletor por diretório.
  Diretório 0700, banco 0600, ambos pertencentes ao usuário atual; links
  simbólicos no diretório ou arquivo final são recusados. Não publique nem
  versione esse banco. Proteger o host e sua conta continua necessário.
- Uma amostra aceita no máximo 80 séries e somente os rótulos fixos já
  existentes, contagem, duração total e máximo recente. Também armazena hora
  UTC da amostra e momento de início da JVM para detectar reinício; não
  armazena PID, IP, URL, código de ativo, usuário, corpo, cabeçalhos, mensagem
  de exceção ou saída JMX bruta. Falha também gera registro, sem detalhes
  arbitrários. Não lê dados financeiros.

## Execução

Em uma instância de teste com o perfil já ativado, escolha o PID correto e
use o diretório privado desejado (o pai precisa existir):

```sh
python3 scripts/monitorar_metricas.py --estado "$HOME/carteira-metricas" coletar --pid "$PID" --retencao-dias 30
```

Cada execução tenta somente uma coleta, com prazo máximo de 30 segundos, e
retorna JSON simples e código de saída 0 (obtida), 1 (indisponível,
registrada no histórico) ou 2 (erro de estado/configuração). A retenção é de
1 a 365 dias, padrão 30: cada coleta, inclusive mal-sucedida, remove
logicamente as amostras antigas e suas séries na mesma transação SQLite.
O arquivo pode preservar páginas livres para reutilização; não é mecanismo
de eliminação forense. Se parar de coletar, a expiração não ocorre
automaticamente. O banco é local e não agrega instâncias.

A avaliação lê o último par de amostras consecutivas e não escreve no
histórico. Código de saída 0 significa intervalo observável sem alerta
configurado/ultrapassado ou sem tráfego (não prova saúde); 1 indica alerta,
falta de base, falha de coleta, atraso, lacuna, reinício ou perda de continuidade;
2 indica erro de estado/configuração. Informe o intervalo máximo aceitável entre coletas e entre a
última coleta e o horário de avaliação (parâmetro diagnóstico, não SLA):

```sh
python3 scripts/monitorar_metricas.py --estado "$HOME/carteira-metricas" avaliar --max-intervalo-s 180
```

Exemplo apenas para ensaio, **não uma proposta de SLO ou limiar real**: se o
operador estiver testando uma política de limiares, informe-os explicitamente,
em porcentagem absoluta e milissegundos, e volume mínimo para avaliação:

```sh
python3 scripts/monitorar_metricas.py --estado "$HOME/carteira-metricas" avaliar \
  --max-intervalo-s 180 --min-requisicoes 30 --erro-pct 5 --sobrecarga-pct 2 --latencia-ms 500
```

Sem limiares explícitos a lista de alertas fica vazia; isso **não** significa
que o serviço está saudável. A opção `--min-requisicoes` exige volume
suficiente na família, e também volume mínimo de respostas 2xx para um
alerta de latência. Limiares são ultrapassados estritamente, sem arredondamento.
Alertas são avaliações locais no JSON, não notificações nem histórico de
incidentes; o histórico persistido é o das métricas necessárias para
reconstruir avaliações. Não há monitoramento em segundo plano nesta entrega.
Caso uma coleta seja agendada futuramente, o operador define cadência e
limite de lacuna compatíveis, evita execuções simultâneas e revisa o espaço
disponível.

## O que o relatório distingue

Para cada família com tráfego, usa diferenças de contagem e duração total
no intervalo para vazão, médias (incluindo média separada de 2xx), percentual
de erro do servidor (5xx + 503 + sobrecarga), percentual de sobrecarga e 429.
O máximo recente persistido é apenas diagnóstico: não é usado para deduzir
p95/p99. As contagens e tempos de cada Timer são lidos durante o tráfego,
portanto não são um snapshot simultâneo de toda a JVM.

| Situação | Significado |
|---|---|
| `observado` | Há delta válido com tráfego; alertas explícitos podem ser calculados |
| `sem_base` | Menos de duas amostras |
| `sem_trafego` | Zero novas requisições; não calcular disponibilidade |
| `coleta_indisponivel` | Última tentativa de leitura falhou |
| `lacuna` | Tentativa anterior falhou ou intervalo é excessivo |
| `amostra_atrasada_ou_relogio` | Última amostra não é recente ou relógio regrediu |
| `reinicio` | Início da JVM mudou, mesmo se contador novo superar o antigo |
| `contador_reduzido` | Contagem ou duração acumulada reduziu; descartar intervalo |
| `serie_ausente` | Série observada antes desapareceu; descartar intervalo |

Uma série nova pode partir de zero, porque Micrometer registra Timers
sob demanda; uma série que desapareceu nunca é preenchida com zero.
Nenhum intervalo cruza reinício, indisponibilidade, lacuna ou redução de
contador. A avaliação de uma política real depende de carga representativa,
volume, janela, origem das falhas e operação de todas as instâncias; este
incremento não afirma prontidão, percentis nem disponibilidade pública.

## Teste e evidência

```sh
python3 -m unittest discover -s scripts -p 'test_monitorar_metricas.py' -v
```

Os testes cobrem protocolo fechado, deltas, alertas só com limiares e volume,
reinício, redução, série ausente, ausência de tráfego, lacunas, retenção,
permissões e entrypoint no caminho de falha. A leitura real foi ensaiada
com Boot/Tomcat local, invocando o MBean real e serializando duas respostas
no formato do cliente; a persistência e avaliação dessas duas amostras
reproduziram os deltas esperados. O Attach entre processos no sandbox de
teste não completou a conexão (socket de Attach ausente); o caminho de
falha foi comprovado. Antes de habilitar o coletor em um host alvo, valide
duas coletas pelo PID real nesse ambiente, sem alterar a segurança do host.
