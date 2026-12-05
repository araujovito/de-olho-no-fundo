# Decisões de stack

Um porquê curto para cada escolha (ROTEIRO, seção 6). As decisões sobre os dados e a conciliação estão em
[fontes.md](fontes.md), [conciliacao.md](conciliacao.md) e [qualidade.md](qualidade.md); as de publicação, em
[deploy-aws.md](deploy-aws.md).

## Em uso

| Escolha | Por quê |
|---|---|
| **Java 21** | Versão com suporte longo e a da vaga-alvo. *Records* dão tipos imutáveis para cada bloco da CDA e para o resultado da conciliação; a *sealed interface* `PosicaoCda` fecha o conjunto de tipos de posição, e o compilador aponta o `switch` que esquecer um. |
| **Spring Boot 3.5** (web, JDBC, Actuator) | API e comandos de importação no mesmo artefato: a importação é o mesmo jar com `--fundo.importar-...=true` e sem servidor web. Actuator só com `health`, que é o que o Compose e o CI consultam. |
| **JDBC, sem JPA** | As tabelas são poucas e as consultas, explícitas (versão vigente por competência, série com lacuna). SQL escrito à mão deixa a regra visível no código e no teste. |
| **PostgreSQL 16** | `numeric` guarda os valores como vieram (cota com 13 casas, resíduo de ponto flutuante), sem arredondar. `bytea` guarda o arquivo original de cada documento na mesma transação que o hash e os metadados. |
| **Flyway** | O esquema muda por migração versionada, aplicada na subida da API; local, CI e produção chegam ao mesmo banco pelo mesmo caminho. |
| **`BigDecimal`** | Dinheiro e percentual não passam por `double`. A vírgula decimal é tratada no leitor, nunca no domínio. |
| **Apache PDFBox 3** | Dá a posição de cada palavra no PDF, que é o que o extrator do Relatório Gerencial usa para separar colunas; e a página e o retângulo de cada linha ficam como proveniência. |
| **Algoritmo húngaro próprio** | Atribuição ótima dentro de cada etapa da conciliação; a gulosa da prova de conceito tomava a posição que servia a outra linha. É curto, testado contra força bruta, e evita uma dependência para um problema pequeno. |
| **JUnit 5** | Base dos testes; os documentos oficiais ficam fora do repositório e os testes que os usam são pulados sem eles. |
| **Testcontainers** | Os testes de integração (`*IT`) usam um PostgreSQL de verdade, descartável, em vez de um banco em memória com outro dialeto. |
| **jqwik** | Propriedades que valem para qualquer entrada: permutar linhas não muda o resultado, nenhum ativo da CDA é usado duas vezes, histórico vazio dá o mesmo que um trimestre só. |
| **PITest** | Mede se os testes conferem o comportamento, não só se passam pela linha. Limite de 91% no CI do `main` ([qualidade.md](qualidade.md)). |
| **Next.js 16 / React 19** | A página lê a API pelo servidor Next: o navegador não fala com a API, e um erro dela aparece como erro, sem troca silenciosa pela amostra. |
| **Docker Compose** | O mesmo arquivo sobe o projeto em casa, no CI e, com `compose.aws.yaml`, em produção. As importações rodam como `docker compose run` da mesma imagem. |
| **GitHub Actions** | Testes e build em cada push, subida pelo Compose com checagem de saúde, e mutação só no `main` para não atrasar cada push. |
| **AWS: EC2 + CloudFront, por Terraform** | Mesmo desenho do De Olho no Deputado: o menor custo que mantém API, banco e página juntos, HTTPS sem domínio próprio, nenhuma porta aberta à internet. Instância própria pela conta de memória em [deploy-aws.md](deploy-aws.md). |

## Previsto no roteiro, ainda fora do código

| Item | Situação |
|---|---|
| **Redis** | Sobe no Compose local desde a Fase 0, mas o código não usa cache. Fica fora da produção (`compose.aws.yaml`). |
| **ArchUnit** | Previsto para as fronteiras entre coleta, extração, conciliação e API (Fase 0); não configurado. |
| **Mockito** | Vem no `spring-boot-starter-test`, mas nenhum teste o usa: as regras são funções sobre dados, testadas com dados. |
