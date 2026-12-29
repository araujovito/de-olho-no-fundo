# Validação operacional dos FIIs de papel

## Carga histórica e preservação de evidências

A auditoria independente foi executada com o JAR do commit `3d299ca`, Java 21
e PostgreSQL 16 descartável. Usou os 22 ZIPs oficiais de 2016 a 2026, incluindo
o mensal de 2026 com dados até novembro. Os hashes e as regras de lacuna estão
na [documentação operacional](importacao-fiis-papel.md). Nenhum documento bruto
foi versionado no Git.

| Verificação | Resultado |
|---|---:|
| Pares fundo/ano solicitados | 99 |
| Pares aplicados | 75 |
| Ausências bilaterais registradas | 24 |
| Versões mensais | 815, de janeiro de 2017 a novembro de 2026 |
| Versões trimestrais | 269, de dezembro de 2016 a setembro de 2026 |
| Posições declaradas | 25.928 |
| Carga inicial com Flyway e partida da JVM | 31,096 s |
| Reimportação | 15,079 s |

A reimportação reaproveitou 75 aplicações. As contagens e os fingerprints
das linhas completas de informes mensais, trimestrais e posições foram
idênticos. A migração V31 → V32 também foi aplicada sobre uma base já
populada com KNCR11 de 2026. Os 11 mensais, 3 trimestrais e 463 posições
mantiveram seus fingerprints. As lacunas mensais em 2016 para
KNCR11 e MXRF11 continuaram explícitas após a reimportação.

### Reprodução da carga

Execute duas vezes contra um banco descartável, com o diretório dos ZIPs
locais. Compare as tabelas financeiras ordenadas pela chave de origem e as
contagens do manifesto antes e depois de cada rodada.

```bash
anos=()
for ano in $(seq 2016 2026); do anos+=("--fiis-papel.ano=$ano"); done
java -jar backend/target/de-olho-no-fundo.jar \
  --spring.main.web-application-type=none \
  --fundo.importar-fiis-papel=true "${anos[@]}" \
  --fiis-papel.ticker=HCTR11,IRIM11,KNCR11,KNSC11,KNUQ11,MCCI11,MXRF11,PCIP11,RECR11 \
  --fiis-papel.dir=/dados/cvm
```

## Consultas medidas

| Consulta | Mediana | p95 |
|---|---:|---:|
| Comparação de nove fundos em 30/09/2026 | 15,0 ms | 22,3 ms |
| Carteira RECR11 com página de 50 posições | 7,4 ms | 46,3 ms |
| Carteira RECR11 com página de 200 posições | 8,7 ms | 39,4 ms |
| Comparação histórica em 31/12/2016 | 8,3 ms | 30,6 ms |

A comparação encontrou nove fichas comparáveis em setembro de 2026 e duas em
dezembro de 2016. A carteira RECR11 retornou páginas de 200, 129 e zero
posições, com total declarado constante de 329.

A medição usou Ryzen 7 7735HS, contêineres limitados a duas CPUs cada e
memória de 768 MiB para PostgreSQL e 1,5 GiB para o processo Java, com heap
de até 768 MiB. Foram feitos sete aquecimentos e 50 requisições sequenciais
locais por rota, sem TLS nem concorrência. Os ZIPs estavam em armazenamento
local. Os números descrevem esse ambiente e esse recorte.
