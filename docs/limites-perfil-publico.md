# Limites defensivos do perfil público

Somente o perfil `publico` recebe estes limites. O processo de importação/migração não compartilha a configuração deste perfil. São valores de laboratório, não dimensionamento de produção, SLA ou garantia de resposta. Nas 288 requisições com até 8 clientes simultâneos do [ensaio de capacidade](capacidade-fiis-papel.md), o aplicativo respondeu sem falhas; a amostra é insuficiente para uma previsão sob carga aberta.

| Variável | Default | Limita |
| --- | ---: | --- |
| PUBLICO_MAX_LEITURAS | 8 | GET/HEAD concorrentes por JVM, inclusive as consultas de comparação/radar |
| PUBLICO_POOL_MAX | 10 | Conexões do pool por JVM |
| PUBLICO_POOL_MIN | 2 | Conexões ociosas mantidas pelo pool |
| PUBLICO_POOL_ESPERA_MS | 3000 | Espera por conexão do Hikari |
| PUBLICO_POOL_VALIDACAO_MS | 1000 | Validação de conexão do Hikari |
| PUBLICO_PG_CONEXAO_S | 3 | Conexão inicial do driver PostgreSQL |
| PUBLICO_PG_SOCKET_S | 10 | Leitura do socket do driver |
| PUBLICO_PG_CANCELAMENTO_S | 2 | Envio do cancelamento pelo driver |
| PUBLICO_PG_STATEMENT_MS | 5000 | Execução de cada comando SQL no servidor PostgreSQL |
| PUBLICO_JDBC_QUERY_TIMEOUT | 5s | Timeout padrão do JdbcTemplate |
| PUBLICO_TRANSACAO_TIMEOUT | 10s | Timeout padrão de transações Spring |

A admissão é imediata e não cria fila de espera: com todas as permissões ocupadas, a próxima leitura retorna HTTP 503, `Retry-After: 1`, `Cache-Control: no-store` e JSON `{"estado":"SOBRECARGA_TEMPORARIA"}` (HEAD sem corpo). Não depende de IP, X-Forwarded-For, login nem sessão. A permissão é devolvida no final da cadeia de filtros, inclusive quando ocorre exceção. As rotas atuais são síncronas; se introduzir respostas assíncronas/streaming, reavaliar a política de duração da permissão.

As sondas diretas `/api/v1/operacao/vivo`, `/api/v1/operacao/prontidao` e `/actuator/health` (incluindo as variantes liveness/readiness) não concorrem pela permissão. Prontidão ainda depende do banco e pode retornar 503 honestamente; liveness não depende dele. Manter folga no pool: 8 leituras admitidas com pool de 10 é apenas uma configuração inicial, não reserva rígida de duas conexões. A execução das sondas ainda depende de threads disponíveis e de sua frequência, e não se deve expô-las ao tráfego indiscriminado na borda. O limite é local à JVM: réplicas multiplicam o total.

O statement_timeout da sessão JDBC complementa o timeout do JdbcTemplate (uma transação pode controlar o timeout JDBC) e limita inclusive comandos aguardando locks. Não alterar as opções de conexão sem conferir o timeout real com `SHOW statement_timeout`. A consulta de prontidão já usa timeout transacional próprio de 3s, e qualidade usa 5s. O timeout de transação não inclui necessariamente a aquisição da conexão. Nenhum é um deadline HTTP de fim a fim: várias etapas podem consumir tempos distintos, e serialização também custa tempo. O cancelamento pode falhar em caso de rede indisponível.

Antes de lançar: testar com DB/rede equivalentes, saturação e recuperação, CPU/memória, respostas grandes, carga aberta e soak; somar as conexões de réplicas, sondas, administração e importações e garantir orçamento de conexões. No proxy/cliente, impor limites de conexão, concorrência, taxa e tamanho, com retries limitados e jitter; o filtro não substitui proteção de borda contra abuso ou o limite de threads/conexões do servidor. Ajustar os valores e observar rejeições/espera/falhas antes de promover. Reverter via versão anterior do código/configuração; nenhuma alteração de schema.
