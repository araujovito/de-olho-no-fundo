# De Olho no Fundo

Projeto de portfólio independente: entender de onde vem o risco de um fundo, com fontes públicas, data de referência e distinção entre preço negociado e valor patrimonial. O primeiro recorte é o FIAGRO RURA11. Não é recomendação de investimento.

## Fase 0: fundação

Java 21 + Spring Boot, Maven, PostgreSQL 16, Flyway, Redis 7, Docker Compose e GitHub Actions. Nesta fase Redis fica disponível para a futura API; ainda não há cache, ingestão, tela ou dados financeiros publicados.
Nenhum dado pessoal, posição particular ou credencial de produção faz parte do projeto.

```sh
docker compose up -d --build --wait
curl -f http://127.0.0.1:8797/actuator/health
docker compose down
```

O Flyway aplica a primeira migração ao subir. O teste de integração usa um PostgreSQL isolado e exige Docker: `mvn -f backend/pom.xml verify`. O CI executa esse teste em ambiente com Docker.

## Próxima fase

Importar **um Informe Mensal FIAGRO do RURA11**, guardar a fonte e a data de referência e provar que repetir a carga não duplica registros. Validar o layout real do arquivo e distinguir fundo, classe ou subclasse antes de ampliar a watchlist. Ver [Fontes e decisões](docs/fontes.md).
