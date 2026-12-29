# Perfil público de leitura: separação do escritor

## Achado e primeira entrega

Os controladores HTTP existentes oferecem somente leitura. Importações,
conciliações, revisões e reparos são runners administrativos ativados por
propriedades. Isso não torna seguro executar o processo HTTP com o mesmo login
que possui as tabelas e migra a base: uma falha de aplicação poderia usar os
privilégios do proprietário.

O perfil Spring `publico` é **opt-in**, não modifica a configuração atualmente
implantada. Neste perfil:

- Flyway fica desligado; a inicialização falha antes da criação dos beans de
  migração se a propriedade for reativada.
- Hikari inicia conexões em leitura, e a inicialização recusa desabilitar esse
  modo. Isso é apenas defesa adicional, não autorização.
- Qualquer `ApplicationRunner` ou `CommandLineRunner` registrado (inclusive
  futuro) é recusado antes da execução e antes de servir HTTP.
- A verificação de PostgreSQL exige login dedicado sem membership de outro
  papel (`SET ROLE`), atributos administrativos, propriedade de banco/esquema/
  objetos de usuário, CREATE no banco/esquema, escrita em tabela/coluna,
  USAGE/UPDATE em sequência ou execução de função SECURITY DEFINER de usuário.
  Privilégios herdados de PUBLIC também são detectados. Esquemas internos do
  PostgreSQL não são tratados como objetos do aplicativo.

Uma falha fecha a inicialização em vez de aceitar tráfego com uma credencial
incompatível. Não se emite nome, senha ou DSN nos erros da guarda.

## Preparação de homologação (operador autorizado, sem mudar a produção)

1. Em banco separado e com o proprietário/migrador, aplicar as migrations e
   validar as fontes. Criar um novo login leitor sem privilégios administrativos
   ou associação a outros papéis.
2. Conceder CONNECT à base, USAGE no esquema de aplicação e SELECT nas relações
   necessárias. Na primeira fase, SELECT nas tabelas da aplicação, incluindo
   fontes necessárias à revalidação documental; mapear permissões por tabela/
   coluna antes de diminuir este conjunto. Não conceder DML, CREATE ou
   privilégios de sequência. Revisar privilégios default e grants a PUBLIC;
   não executar REVOKE global em outros serviços sem avaliação.
3. Configurar a senha fora do Git/argumentos/logs, via mecanismo de segredos
   aprovado. O login leitor não substitui a identidade administrativa dos
   importadores. Não expor PostgreSQL ou a credencial de leitura à internet.
4. Iniciar somente o processo HTTP com `SPRING_PROFILES_ACTIVE=publico` e
   `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`,
   `SPRING_DATASOURCE_PASSWORD` fornecidos pelo ambiente aprovado. Não enviar as
   flags de ingestão/revisão nesse processo.
5. Verificar no ambiente isolado a inicialização com o leitor e a rejeição do
   proprietário, das flags administrativas, do Flyway reativado e de qualquer
   grant indevido. Conferir catálogo/ficha/carteira em HTTP e os testes de
   integridade e comportamento das demais rotas. Migração/importação em
   processo separado deve continuar funcionando; só então planejar troca com
   autorização.

Consultas legítimas podem exigir SELECT de arquivos de prova para verificar
hashes e ordinais antes da publicação. O controle desta entrega é de privilégio
de escrita; não representa isolamento por linha, autenticação HTTP, revisão
de dados publicáveis, nem prevenção de todo abuso de leitura. O papel leitor
não deve ser utilizado diretamente por terceiros. Separação de autenticação
administrativa, auditoria/acesso, limites e timeouts de tráfego, configurações
de rede/TLS, backup independente e rotação de segredos são portões separados.
Uma alteração posterior de grants ou DDL exige nova validação do ambiente;
a guarda não é um monitor contínuo de privilégios.

## Evidências desta entrega

- Testes unitários: guardas de Flyway, pool de leitura e ambos tipos de runner.
- PostgreSQL 16.16 descartável: leitor consultou tabela, teve INSERT/UPDATE/
  DELETE/CREATE rejeitados; guardas recusaram UPDATE só de coluna, grants de
  sequência, associação a papel, CREATE no esquema e login proprietário.
  Após revogar os grants experimentais, a leitura voltou a ser aceita.
- Aplicação Spring Boot real: migração e carga KNCR11 de 2026 por processo
  administrativo; depois perfil público com login separado retornou health,
  ficha e carteira setembro/2026 via HTTP. Três inícios incorretos (Flyway
  reativado, runner de importação ligado e login proprietário) falharam na
  inicialização. Três testes JUnit aprovados, sem skips ou falhas.
- Todos os processos e banco descartável foram encerrados, sem acesso a
  infraestrutura ou credenciais de produção. A alteração real de papéis,
  migrações, configuração e separação de segredos permanece pendente de
  homologação/autorização.
