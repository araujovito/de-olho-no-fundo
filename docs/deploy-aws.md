# Publicação na AWS

**Situação (06/12/2026): publicada** em <https://dtzljvdhpfcyx.cloudfront.net>, na opção B (t3.small própria,
`i-06c3cc8afa2b40ebe`). O `apply` criou os 12 recursos previstos; depois entrou o alerta de orçamento (13º). A instância
do De Olho no Deputado foi **desligada** (`stop-instances`), não apagada: disco e IPv4 dela seguem cobrados (~US$ 5,25
por mês) e ela volta com `aws ec2 start-instances`. A medição de memória da seção 1.4 não foi feita; com o Deputado
desligado, ela só importa se os dois voltarem a dividir uma máquina.

Conferido após a publicação: `canonical` com o endereço do CloudFront; o IP da instância não responde de fora (grupo de
segurança); carga inicial pelo Run Command do SSM com o mesmo resultado do uso local (série FII de 02/2022 a 10/2026,
60 documentos do Fundos.NET baixados, 6 CDAs importadas, nenhuma recusa ou falha). A primeira versão do passo 5 parava
na carteira e deixava quatro páginas vazias; o passo completo está na seção 3.

Conta: projeto AWS do plano gratuito, região única `us-east-2` para tudo o que é regional. CloudFront é global e pode
ser usado. Nada de Lambda@Edge, StackSets nem replicação entre regiões.

## 1. Cabe na mesma t3.small do Deputado?

### 1.1 O que roda em cada projeto

| | De Olho no Deputado (no ar desde 03/12/2026) | De Olho no Fundo (`compose.aws.yaml`) |
|---|---|---|
| API | Spring Boot (JDBC, Redis, SDK da AWS para SQS e S3, agendador), pool de 8 conexões | Spring Boot (JDBC, Flyway, PDFBox), sem agendador, pool padrão de 10 |
| Heap máximo | **sem limite de container**; o `ENTRYPOINT` passa `-XX:MaxRAMPercentage=75`, que vem depois do `JAVA_TOOL_OPTIONS` (40%) e, pela regra da JVM, prevalece: até ~1,4 GiB numa máquina de 1,9 GiB (a confirmar na instância) | limite de 768 MiB no container, heap em 60% dele (~460 MiB) |
| Página | Next.js `standalone` | Next.js `next start`, limite 256 MiB |
| PostgreSQL | 17, configuração padrão (`shared_buffers` 128 MB) | 16, `shared_buffers` 64 MB, limite 256 MiB; banco com 57 MB após a carga |
| Redis | 7, `maxmemory` 64 MB | não sobe (o código não usa) |
| Trabalho em segundo plano | sincronização diária com a API da Câmara | importação manual (`docker compose run`), um processo Java a mais enquanto dura |
| Build das imagens | na própria instância (Maven e Next), com 2 GiB de swap | igual |

### 1.2 Conta

Uma t3.small tem 2 GiB; o Linux deixa cerca de 1,9 GiB para os processos.

| Parcela | Origem do número | MiB |
|---|---|---|
| Amazon Linux 2023, `dockerd`/`containerd`, agente do SSM | hipótese (instalação típica) | 250 a 350 |
| Deputado: API Java | hipótese; heap pode crescer até ~1,4 GiB antes de o coletor de lixo devolver memória | 400 a 700 |
| Deputado: página, PostgreSQL e Redis | hipótese | 200 a 400 |
| **Deputado + sistema** | | **850 a 1.450** |
| Fundo em repouso: API 180, página 45 a 90, PostgreSQL 65 a 130 | **medido** nesta máquina com o `compose.aws.yaml`, `docker stats`, 05/12/2026 | 290 a 400 |
| Fundo durante importação: processo Java extra | **medido** (pico de 260 na carga da série FII e das 60 peças do Fundos.NET); PostgreSQL subiu a 130 | +260 |
| **Fundo no pico** | | **550 a 660** |
| **Os dois juntos** | | **1.400 a 2.110** |

A medição do Fundo foi feita fora da EC2 (outra CPU e outro número de núcleos, o que muda threads e coletor de lixo); os
limites de memória dos containers são os mesmos.

Leitura da conta:

- **Em repouso, os dois provavelmente cabem**, se o Deputado estiver na metade de baixo da faixa.
- **Sem folga para o resto:** uma importação do Fundo, a sincronização diária do Deputado e, principalmente, o build de
  uma imagem (o Maven sozinho passa de 500 MiB) empurram a máquina para o swap. Quando a memória acaba, o kernel encerra
  o processo que mais usa, e o candidato natural é a API do Deputado, que não tem limite e já está no ar.
- A API do Deputado com heap de até 75% da máquina não foi pensada para dividir espaço. Dividir exigiria pôr limite
  nela, o que é uma mudança no projeto que está publicado.

### 1.3 Opções e custo mensal

Preços sob demanda, Linux, `us-east-2`, consultados em 05/12/2026 na
[página de preços do EC2](https://aws.amazon.com/ec2/pricing/on-demand/) (arquivo público da página para Ohio),
na [de IPv4 público](https://aws.amazon.com/vpc/pricing/) (US$ 0,005/h, em uso ou ocioso, inclusive IP elástico) e na
[do EBS](https://aws.amazon.com/ebs/pricing/) (gp3: US$ 0,08 por GB-mês em Ohio). 730 horas por mês. O CloudFront fica de
fora: no modelo por uso, os primeiros 1 TB e 10 milhões de requisições por mês são gratuitos, sem prazo, e o tráfego da
EC2 para o CloudFront não é cobrado ([preços do CloudFront](https://aws.amazon.com/cloudfront/pricing/pay-as-you-go/),
[nível gratuito](https://aws.amazon.com/free/networking/)).

| Opção | Instância | Custo **a mais** por mês | Observações |
|---|---|---|---|
| A. Mesma t3.small do Deputado | t3.small, US$ 0,0208/h | **US$ 0,00** | Conta acima: sem folga para build e importação; exige limite de memória no Deputado, a página do Fundo em outra porta (8081, por exemplo), uma segunda distribuição do CloudFront e uma regra a mais no grupo de segurança do Deputado. |
| **B. t3.small própria (recomendada)** | t3.small, US$ 0,0208/h | **US$ 20,43** (instância 15,18 + IPv4 3,65 + disco de 20 GB 1,60) | Projetos isolados: build, importação ou erro de um não afeta o outro. É o que o Terraform de `infra/` cria. |
| C. Deputado passa para t3.medium e recebe os dois | t3.medium (4 GiB), US$ 0,0416/h | **US$ 15,18** (diferença entre t3.medium e t3.small; IPv4 e disco já existem) | Mais barata que B por US$ 5,25, com o dobro de memória para os dois. Mexe na instância que está no ar (parar, trocar o tipo, ligar) e no Terraform dela, e um defeito na máquina derruba os dois sites. |
| D. t3.micro própria | t3.micro (1 GiB), US$ 0,0104/h | **US$ 12,84** (7,59 + 3,65 + 1,60) | Fundo em pico (~0,65 GiB) mais sistema (~0,3 GiB) fica no limite de 1 GiB; o build depende de swap. O desempenho de base de CPU é a metade do da t3.small, e no modo ilimitado (padrão da família t3) o build pode gerar cobrança de créditos excedentes. |
| E. t4g.small própria (ARM) | t4g.small, US$ 0,0168/h | **US$ 17,51** (12,26 + 3,65 + 1,60) | Exige trocar a imagem do sistema e os binários do Compose e do buildx para arm64 no Terraform, e confirmar que as imagens base (`eclipse-temurin:21-jre-alpine`, `maven`, `node:22-alpine`, `postgres:16-alpine`) existem para arm64. Não testado. |

Total da conta por mês, sob demanda: hoje (só o Deputado) cerca de US$ 20,43; com a opção B, US$ 40,87; com a C, US$ 35,62.

**Plano gratuito.** Pela [página do nível gratuito](https://aws.amazon.com/free/) (05/12/2026), a conta nova recebe
US$ 100 de crédito (até US$ 200 com as atividades sugeridas) e o plano gratuito termina em 6 meses ou quando o crédito
acaba, o que vier primeiro. O consumo de EC2 sai do crédito. Ao fim do plano é preciso migrar para o plano pago para
manter os sites. O alerta de orçamento do Terraform **avisa, não bloqueia**: não existe trava automática de gasto por ele.

### 1.4 Recomendação e medição pendente

**Recomendação: B, instância própria t3.small**, a menos que a medição abaixo mostre folga no Deputado. A diferença
para A é de US$ 20,43 por mês; a diferença para C, de US$ 5,25, compra isolamento entre um site no ar e outro que ainda
vai ter importações e builds frequentes.

O que falta é medir o Deputado de verdade. O dono roda, só leitura, de preferência logo depois da sincronização diária:

```sh
aws ssm start-session --region us-east-2 --target <id da instância do Deputado>
# dentro da sessão:
free -m
swapon --show
sudo docker stats --no-stream --format 'table {{.Name}}\t{{.MemUsage}}'
cat /proc/pressure/memory
sudo journalctl -k --since -7days | grep -i -E 'out of memory|oom' | tail
```

Como decidir com o resultado: o Fundo precisa de ~0,65 GiB no pico, mais uma margem para o build. Se `free -m` mostrar
a coluna *available* acima de ~1.000 MiB, swap quase sem uso e nenhum registro de falta de memória, a opção A passa a
ser viável (com limite de memória na API do Deputado). Abaixo disso, B ou C.

## 2. Desenho

```mermaid
flowchart LR
    U[Navegador] -->|HTTPS| CF[CloudFront + certificado padrão]
    CF -->|HTTP, porta 80, só a lista de prefixos do CloudFront| EC2
    subgraph EC2[EC2 t3.small · Docker Compose]
        F[Next.js :3000] --> B[Spring Boot :8080]
        B --> P[(PostgreSQL)]
    end
    B -.->|importação manual| CVM[(CVM dados abertos)]
    B -.->|importação manual| FN[(Fundos.NET)]
    ADM[Dono] -->|Session Manager| EC2
```

- **Sem porta aberta à internet.** A única entrada é a porta 80, aceita só da lista de prefixos gerenciada do CloudFront
  (`com.amazonaws.global.cloudfront.origin-facing`). Não há porta 22; a manutenção é pelo Session Manager.
- **API e banco sem porta publicada**: a página fala com a API pela rede interna do Docker (`FUNDO_API_URL`).
- **Um segredo**, a senha do banco: gerada no `apply`, guardada no Parameter Store (`SecureString`) e escrita no `.env`
  da instância na primeira subida. O papel da instância lê só esse parâmetro.
- **Sem SQS nem S3**, ao contrário do Deputado: as importações são manuais e o arquivo original de cada documento fica
  no PostgreSQL (`docs/fontes.md`). O backup do banco cobre tudo.
- **IMDSv2 com um salto**: os containers não usam a AWS, então não precisam alcançar o serviço de metadados.

O que aprendemos no primeiro `apply` do Deputado já está no código: nome da política de cache sem o prefixo `Managed-`,
instalação do `buildx` no script de subida.

## 3. Publicar (primeira vez)

Os passos marcados com **(aprovação)** criam recurso cobrado ou chamam fonte externa, e dependem do dono.

1. Rodar a medição da seção 1.4 e escolher a opção. Se for A ou C, o Terraform deste repositório não se aplica como
   está (seção 5).
2. Conferir no AWS Settings o plano da conta (gratuito ou pago), o crédito que resta e, se houver, o limite de gasto.
3. **(aprovação)** Criar a infraestrutura, com as credenciais do projeto na máquina do dono:

   ```sh
   cd infra
   terraform init
   terraform plan -out plano.tfplan        # conferir: 12 recursos (13 com o e-mail do alerta)
   terraform apply plano.tfplan
   ```

   Para o alerta de cobrança: `terraform plan -var email_do_alerta=... -out plano.tfplan`. O e-mail não vai para o Git.
   O orçamento conta o gasto **antes do crédito** (`include_credit = false`): no padrão da AWS o crédito é descontado e,
   no plano gratuito, o gasto ficaria em zero e o alerta nunca dispararia. Limite padrão de US$ 35 para a conta inteira,
   aviso em 80% (US$ 28), acima dos ~US$ 26 esperados com o Fundo ligado e o Deputado desligado.
   O `terraform.tfstate` gerado contém a senha do banco: fica só na máquina de quem aplicou (está no `.gitignore`).
4. A instância se configura sozinha (`infra/subida.sh.tftpl`): Docker, Compose, buildx, 2 GiB de swap, clone do
   repositório em `/opt/deolhofundo`, `.env` e `docker compose up -d --build --wait`. O build leva alguns minutos.
   Acompanhar pelo Session Manager: `sudo tail -f /var/log/cloud-init-output.log`.
5. **(aprovação)** Carga inicial, que chama a CVM e o Fundos.NET a partir do IP da AWS, no mesmo ritmo do uso local:

   ```sh
   aws ssm start-session --region us-east-2 --target <saída "instancia">
   sudo -i
   cd /opt/deolhofundo
   ./scripts/importar-serie-fii.sh
   for m in 2025-06 2025-07 2025-08 2025-09 2025-10 2025-11 2025-12 2026-01 2026-02 2026-03 \
            2026-04 2026-05 2026-06 2026-07 2026-08 2026-09 2026-10; do ./scripts/importar-informe.sh "$m"; done
   ./scripts/importar-carteira.sh
   # sem os passos abaixo, devedores, divergências, look-through e comparador ficam vazios
   ./scripts/importar-conciliacao.sh          # não vai à rede: extrai os relatórios guardados e concilia
   mkdir -p /opt/deolhofundo-dados/fundosnet && chmod 777 /opt/deolhofundo-dados/fundosnet
   cli() { docker compose run --rm --no-deps -v /opt/deolhofundo-dados/fundosnet:/dados --entrypoint java backend \
     -Dloader.main=br.dev.deolho.fundo.lookthrough.ColetaLookThroughCli -cp /app/app.jar \
     org.springframework.boot.loader.launch.PropertiesLauncher "$@"; }
   cli cdas /dados 42479593000160 2025-12,2026-03,2026-06,2026-09 3 1000000   # CDAs dos investidos (Fundos.NET)
   cli baixar /dados 42479593000160 1082759 1350030 1385016                     # relatórios dos casos de recuperação
   FUNDO_LOOKTHROUGH_DADOS=/opt/deolhofundo-dados/fundosnet ./scripts/importar-lookthrough.sh
   docker compose run --rm --no-deps backend --spring.main.web-application-type=none --fundo.importar-comparador=true
   ```

   A coleta do look-through usa a própria imagem do backend (a classe está no JAR; o `PropertiesLauncher` do Spring Boot
   troca a classe principal), sem Maven na instância. O diretório fica fora do repositório e do banco, no disco da
   instância: o backup do banco não o cobre, mas a coleta pode ser refeita.

   Resultado em 06/12/2026, igual ao uso local: conciliação de 100% (dez/25 e mar/26), 94,54% (jun/26) e 99,99%
   (set/26); coleta com 63 downloads e 24 listagens; look-through gravado nos quatro trimestres; comparador com os
   três Fiagros. Tudo levou cerca de 13 min. Durante a coleta, o container aparece como `unhealthy`: o teste de saúde
   chama a API web, que fica desligada no modo de importação.

   Os scripts usam o `compose.aws.yaml` porque o `.env` da instância define `COMPOSE_FILE`. No teste local de
   05/12/2026 com este arquivo, a carteira trouxe 60 documentos e 6 CDAs aceitas, como no uso local de sempre.
6. Abrir o endereço da saída `endereco_publico` e conferir a ficha.

### Endereço público (`FUNDO_SITE_URL`)

A página usa `FUNDO_SITE_URL` como base do `canonical` e das URLs do Open Graph e do Twitter. Sem ela, apontam para
`http://127.0.0.1:3000`, o que quebra a prévia de link e o `canonical` em produção.

- O Terraform grava o endereço no parâmetro `/deolhofundo/endereco-do-site` (tipo `String`, não é segredo): o domínio
  do CloudFront (`https://dxxxx.cloudfront.net`), `https://<dominio>` com a variável `dominio` (seção "Domínio
  próprio", abaixo) ou, se definida, a variável `endereco_do_site`. A saída `endereco_do_site` mostra o valor.
- O parâmetro só existe depois que o CloudFront fica pronto, minutos depois da instância. Ele não vai no `user_data`
  porque a instância, o IP elástico e o CloudFront dependem uns dos outros nessa ordem (seria um ciclo): o script de
  subida espera o parâmetro por até 30 minutos e escreve `FUNDO_SITE_URL=...` no `.env`. O papel da instância lê esse
  parâmetro pelo nome.
- O `compose.aws.yaml` passa a variável ao build (as páginas estáticas, `/sobre`, `/en/about` e a 404, saem prontas
  dele) e ao servidor (as dinâmicas leem o valor a cada requisição).
- Se o parâmetro não apareceu a tempo, ou depois de trocar de domínio, pelo Session Manager:

  ```sh
  sudo -i
  cd /opt/deolhofundo
  site=$(aws ssm get-parameter --region us-east-2 --name /deolhofundo/endereco-do-site --query Parameter.Value --output text)
  sed -i '/^FUNDO_SITE_URL=/d' .env && echo "FUNDO_SITE_URL=$site" >> .env
  docker compose up -d --build --wait frontend
  curl -s http://127.0.0.1/ | grep -o '<link rel="canonical"[^>]*>'   # deve mostrar o endereço público
  ```

  Mudar `endereco_do_site` no Terraform atualiza só o parâmetro; a instância não é substituída.

### Domínio próprio (preparado, ainda sem domínio)

O Terraform já aceita `-var dominio=carteiraaberta.com.br` (nome sem `https://`). Com a variável vazia, o plano não
muda nada: o CloudFront segue com o certificado `*.cloudfront.net`. Preenchida, ela cria o certificado no ACM em
**us-east-1** (o CloudFront só aceita certificado dessa região; é a única exceção à região do projeto), põe o domínio
como alias da distribuição (SNI, TLS 1.2 no mínimo) e troca o endereço canônico para `https://<dominio>`. A instância,
o disco, o IP elástico, o grupo de segurança e a origem do CloudFront não mudam. Os testes sem AWS ficam em
`infra/tests/` (`terraform test`, provedores simulados) e em `frontend/dominio.test.mjs`.

Passos, quando o domínio existir:

1. **(aprovação)** Registrar o domínio (Registro.br para `.com.br`). Duas formas de cuidar do DNS:
   - **no registrador** (sem custo extra): seguir com `zona_route53_id` vazio e criar os registros à mão (passo 3);
   - **no Route 53** (US$ 0,50/mês por zona): criar a zona, apontar os NS do registrador para ela e passar
     `-var zona_route53_id=Z...`; o Terraform cria a validação e o apontamento, e os passos 3 e 4 se juntam num só.
2. Emitir só o certificado e ver os registros pedidos:

   ```sh
   terraform plan -var dominio=carteiraaberta.com.br -target=aws_acm_certificate.site -out cert.tfplan
   terraform apply cert.tfplan
   terraform output registros_dns_a_criar
   ```

3. No registrador, criar o CNAME de validação (`_xxxx.carteiraaberta.com.br` → `_yyyy.acm-validations.aws.`). Conferir
   com `dig +short CNAME _xxxx.carteiraaberta.com.br` antes de seguir.
4. Plano completo e conferência: deve **criar** só a validação do certificado e **alterar no lugar** o CloudFront
   (alias e certificado) e o parâmetro `/deolhofundo/endereco-do-site`. Qualquer substituição ou remoção de instância,
   volume, EIP, grupo de segurança ou origem: parar.

   ```sh
   terraform plan -var dominio=carteiraaberta.com.br -out plano.tfplan
   terraform apply plano.tfplan     # espera o ACM emitir; o CloudFront leva alguns minutos para propagar
   ```

5. No registrador, apontar o domínio para o CloudFront (registro `site` da saída: no domínio raiz, ALIAS/ANAME se o
   registrador aceitar; senão usar `www.` e redirecionar a raiz no próprio registrador).
6. Atualizar `FUNDO_SITE_URL` na instância (comando da seção anterior) e rebuildar a página: `/sobre` e `/en/about` são
   estáticas e só pegam o endereço novo no build.
7. Testar:

   ```sh
   curl -sI https://carteiraaberta.com.br/ | head -1                      # HTTP/2 200
   curl -sI http://carteiraaberta.com.br/ | grep -i location               # https://carteiraaberta.com.br/
   for p in / /sobre; do curl -s https://carteiraaberta.com.br$p \
     | grep -oE '<link rel="canonical"[^>]*>|<meta property="og:(url|image)"[^>]*>'; done
   ```

   Todos devem começar por `https://carteiraaberta.com.br/`, sem `http://` nem `//` no caminho. A prévia de
   compartilhamento pode ser conferida em <https://www.opengraph.xyz> ou no inspetor de cada rede.
8. Opcional, depois do passo 7: `-var redirecionar_para_dominio=true` liga uma CloudFront Function (não Lambda@Edge,
   proibido nesta conta) que responde 301 do `*.cloudfront.net` para o domínio, com caminho e query string. Ligada
   antes de o domínio responder, ela tira o site do ar pelo endereço antigo.

### O que conferir depois do primeiro apply

- Grupo de segurança `deolhofundo-site`: só a porta 80, só da lista de prefixos do CloudFront.
- Na instância, `sudo docker compose ps`: três serviços `healthy`, e só a página com porta publicada (`0.0.0.0:80`).
- `grep FUNDO_SITE_URL /opt/deolhofundo/.env` mostra o endereço da saída `endereco_do_site`, e o `<link rel="canonical">`
  da home começa por ele.
- `curl -I http://<IP elástico>` de fora da AWS deve falhar (o grupo de segurança barra); pelo endereço do CloudFront
  deve responder 200.

## 4. Atualizar

Há um deploy automático pelo GitHub Actions, desligado até o dono ligar (seção "Deploy automático", abaixo). À mão,
pelo Session Manager, na instância:

```sh
sudo -i
cd /opt/deolhofundo
git pull --ff-only
docker compose up -d --build --wait
docker image prune -f
```

O Flyway aplica as migrações novas na subida da API. O volume do banco continua.

- **Mudar `infra/subida.sh.tftpl` faz o Terraform substituir a instância** no próximo `apply` (`user_data_replace_on_change`),
  e o banco está no disco dela: antes, tirar um backup (abaixo) e prever refazer a carga inicial.
- A janela de 12 meses (`./scripts/importar-informe.sh --janela`) pode ir para o cron da instância depois de homologada
  (README, Fase 1). Nada é agendado por padrão.

### Atualização de 06/12/2026 (migrações V11 a V14, site "Carteira Aberta")

Feita pelo Run Command do SSM, nesta ordem, com o site no ar:

1. Backup antes das migrações (`/root/fundos-2026-12-06-antes-v11-v14.dump`, 194 MB, 36 tabelas lidas pelo
   `pg_restore -l`).
2. `git pull --ff-only` e `docker compose up -d --build --wait`: o Flyway aplicou V11 (companhias), V12 (publicação
   segura da conciliação), V13 (ITR) e V14 (IPE).
3. Reimportação exigida pela V12 ([sigilo-conciliacao.md](sigilo-conciliacao.md)), sem ir à rede:
   `./scripts/importar-conciliacao.sh`, o look-through com `FUNDO_LOOKTHROUGH_DADOS=/opt/deolhofundo-dados/fundosnet`
   e o comparador (comandos do passo 5 da seção 3). Entre os passos 2 e 3 a home caiu com `TypeError` (ligação sem
   conciliação liberada); corrigido no frontend em 5988a8c, e a página agora mostra "sem ligação" nesse intervalo.
4. Companhias: `./scripts/importar-companhias.sh dfp` com o limite padrão, e ITR e IPE com
   `FUNDO_LIMITE_BACKEND=1536m ./scripts/importar-companhias.sh itr ipe`. Com 768m, o ITR de 2023 (ZIP de 32 MB)
   estourou o heap (`OutOfMemoryError`); o limite maior vale só para essa execução, a API continua com 768m.
   Resultado igual ao uso local: 307 companhias, ITR 903/918/918/889 trimestres (2023 a 2026), IPE 6.662/6.398/5.843.
5. Invalidação `/*` no CloudFront: a `/sobre` e as imagens de `/og/` estavam em cache com o nome antigo.

### Atualização de 09/12/2026 (migrações V15 a V20, commit 6e051dc)

Feita pelo Run Command do SSM, com o site no ar, seguindo as duas seções abaixo numa subida só (a instância estava em
65590c7, schema V14):

1. Backup antes das migrações (`/root/fundos-2026-12-09-antes-v15-v20.dump`, 197 MB, 44 tabelas com dados).
2. `git pull --ff-only` e `docker compose up -d --build --wait`: o Flyway aplicou V15 a V20, todas com sucesso.
3. DF 1329258 baixada e importada: `NOVO, 69 títulos, 2 itens de provisão; divergências informativas [tabela-sem-total]`.
4. Conciliação (versão 3 de jun e set/2026: 94,54% e 99,99%, os mesmos números de antes), look-through (exposição
   por devedor versão 3) e comparador.
5. Alertas: 540 documentos listados, 6 baixados, 1 alerta novo, 0 falhas.
6. Dossiê enviado em 3 partes (SHA-256 `a3f06b02…8446` igual nos dois lados); fatores importados com o limite de
   1536m; dossiê: 57 devedores, 75 eventos novos, 14 trechos, e as três linhas "Fora do inventário" previstas.
7. Invalidação `/*` no CloudFront. Conferido no ar: `/devedor/dacalda`, `/devedor/copagri` e `/devedor/agronorte` com
   o dossiê disponível, os três casos do piloto em `/risco` e a DF na ficha `/credito/CRA022007KK`.

As duas seções seguintes ficam como referência da ordem; a base no ar já está na V20.

### Próxima atualização: V15 a V18 numa sequência só

Esta atualização traz quatro migrações, que o Flyway aplica nesta ordem na mesma subida:

- **V15:** demonstração financeira e `/api/credito` ([evidencias-credito.md](evidencias-credito.md)).
- **V16:** alertas por código ([alertas.md](alertas.md)).
- **V17:** continuidade do crédito na conciliação, com o estado ATRIBUTOS_MUDARAM ([conciliacao.md](conciliacao.md#atributos-do-título-continuidade-do-crédito)).
- **V18:** documento de alerta que não pôde ser lido fica registrado e não é baixado de novo; altera a
  tabela da V16 ([alertas.md](alertas.md#ritmo-e-falhas)).

Uma base que já tenha V17 e ainda não tenha V15 ou V16 recusa essas duas como fora de ordem: recriar a base ou
aplicar na ordem. O deploy automático (abaixo), quando ligado, faz o backup e os passos 1 e 2. Os passos 3 a 7 são
cargas e continuam manuais.

Pelo Session Manager, na instância, sempre nesta ordem:

```sh
sudo -i
cd /opt/deolhofundo
# 1. backup antes das migrações
docker compose exec -T postgres pg_dump -U fundo -d fundos -Fc > /root/fundos-$(date +%F)-antes-v15-v18.dump
# 2. código novo; o Flyway aplica V15 a V18 na subida da API
git pull --ff-only
docker compose up -d --build --wait
docker image prune -f
# 3. baixar a DF de 30/06/2026 (consulta ao Fundos.NET; ela ainda não está no diretório da coleta)
cli() { docker compose run --rm --no-deps -v /opt/deolhofundo-dados/fundosnet:/dados --entrypoint java backend \
  -Dloader.main=br.dev.deolho.fundo.lookthrough.ColetaLookThroughCli -cp /app/app.jar \
  org.springframework.boot.loader.launch.PropertiesLauncher "$@"; }
cli baixar /dados 42479593000160 1329258     # grava 42479593000160/1329258.pdf e a linha no manifesto.tsv
# 4. importar a DF (não vai à rede)
FUNDO_DF_DADOS=/opt/deolhofundo-dados/fundosnet ./scripts/importar-demonstracao-financeira.sh
# 5. reconciliar (regra da V17), depois o look-through, depois o comparador; nenhum vai à rede
./scripts/importar-conciliacao.sh
FUNDO_LOOKTHROUGH_DADOS=/opt/deolhofundo-dados/fundosnet ./scripts/importar-lookthrough.sh
docker compose run --rm --no-deps backend --spring.main.web-application-type=none --fundo.importar-comparador=true
# 6. alertas por código (consulta ao Fundos.NET)
./scripts/verificar-alertas.sh
```

7. Invalidar `/*` no CloudFront.

**Passo 4, a DF (V15)**

- **Saída esperada:** `DF 1329258 (2026-06-30): NOVO, 69 títulos, 2 itens de provisão; divergências informativas
  [tabela-sem-total]`. A tabela de CPR (nota 5(c), p. 21) não tem linha Total na própria DF; isso fica registrado e não
  impede a importação.
- **Se a DF for recusada,** o comando termina com erro e nada é gravado nas tabelas `df_*`. A verificação que falhou
  fica em `verificacao_documento`.
- **Rodar de novo** responde `IGUAL` e não duplica nada. Sem `FUNDO_DF_DADOS`, o script relê só as DFs já guardadas
  no banco.
- **Conferência:** `docker compose exec -T backend wget -qO- http://127.0.0.1:8080/api/credito/CRA022007KK` e a
  página `/credito` no site.

**Passo 5, a conciliação (V17)**

- V17 só mexe em `conciliacao_par`. Até a reconciliação, os pares já gravados ficam com `motivo_historico` nulo e a
  concordância antiga.
- A regra da versão cita as tolerâncias novas, então os quatro trimestres ganham versão nova. Só a Copagri de
  set/2026 muda: de confirma/alta para atributos mudaram/média, com o motivo.
- O look-through vem depois porque a versão do look-through por devedor aponta para a versão da conciliação
  (`lookthrough_devedor_versao.conciliacao_versao_id`). O comparador vem por último.
- A ligação da DF à CDA (`/api/credito`) é calculada na consulta, sobre as conciliações liberadas. Ela não precisa de
  reimportação, e a ordem entre os passos 4 e 5 não altera o resultado. Depois do passo 5, a ficha da Copagri mostra
  set/2026 com confiança média e o motivo.

**Passo 6, os alertas (V16)**

O resultado aparece em `/api/alertas` e na seção "Documentos novos" da ficha por código.

### Próxima atualização: V19 e V20 (fatores externos e dossiê de devedores)

Executado em 09/12/2026 (acima). Vem depois da V15 a V18. O Flyway aplica a V19 (fatores externos,
[fatores-externos.md](fatores-externos.md)) e a V20 (dossiê de devedores, [matriz-exposicao.md](matriz-exposicao.md))
na mesma subida; as duas só criam tabelas novas.

O dossiê lê um diretório que não está no repositório nem na instância: `inventario.json`, `documentos.json` e os 40
Informes Mensais (`<id>.xml`), cerca de 90 KB em `.tgz`. A instância não tem SSH nem bucket; o envio é pelo Run
Command, em partes de 40 KB de base64, da máquina do dono:

```sh
dados=~/Documents/de-olho-no-fundo-dados/devedores-2026-12
tar -czf /tmp/devedores.tgz -C "$dados" inventario.json documentos.json $(cd "$dados" && ls *.xml)
sha256sum /tmp/devedores.tgz                       # anotar para conferir na instância
base64 -w0 /tmp/devedores.tgz | split -b 40000 - /tmp/devedores.b64.
enviar() {
  id=$(aws ssm send-command --profile deolho --region us-east-2 --document-name AWS-RunShellScript \
    --instance-ids i-06c3cc8afa2b40ebe --comment "dossiê de devedores" \
    --parameters "{\"commands\":[\"$1\"]}" --query Command.CommandId --output text)
  aws ssm wait command-executed --profile deolho --region us-east-2 --command-id "$id" \
    --instance-id i-06c3cc8afa2b40ebe
}
enviar "rm -f /root/devedores.b64"
for parte in /tmp/devedores.b64.*; do enviar "printf %s $(cat "$parte") >> /root/devedores.b64"; done
enviar "mkdir -p /opt/deolhofundo-dados/devedores-2026-12 && base64 -d /root/devedores.b64 > /root/devedores.tgz && sha256sum /root/devedores.tgz && tar -xzf /root/devedores.tgz -C /opt/deolhofundo-dados/devedores-2026-12"
```

Conferir o SHA-256 impresso pelo último comando (`aws ssm get-command-invocation ... --query StandardOutputContent`)
contra o anotado. Depois, pelo Session Manager, na instância:

```sh
sudo -i
cd /opt/deolhofundo
# 1. backup antes das migrações
docker compose exec -T postgres pg_dump -U fundo -d fundos -Fc > /root/fundos-$(date +%F)-antes-v19-v20.dump
# 2. código novo; o Flyway aplica V19 e V20 na subida da API
git pull --ff-only
docker compose up -d --build --wait
docker image prune -f
# 3. fatores externos (vai à rede: NOAA, Banco Mundial, ANP, Conab; alguns minutos)
./scripts/importar-fatores.sh
# 4. dossiê de devedores (não vai à rede)
FUNDO_DEVEDORES_DADOS=/opt/deolhofundo-dados/devedores-2026-12 ./scripts/importar-devedores.sh
```

5. Invalidar `/*` no CloudFront.

- **Saída esperada do passo 4:** `Dossiê de devedores: 57 devedor(es), 75 evento(s) novo(s), 0 igual(is) ao já
  gravado, 14 trecho(s) citado(s) novo(s)`, e três linhas "Fora do inventário" (Agrológica, Agrosecpac, Tecnomyl).
  Rodar de novo: 0 novo, 75 iguais.
- **Se a importação for recusada** (trecho sem classificação, recorte que não está no trecho, situação do Informe
  diferente entre o XML e o JSON), nada é gravado: a transação inteira volta.
- **Conferência:** `docker compose exec -T backend wget -qO- http://127.0.0.1:8080/api/devedores/dacalda` e a página
  `/devedor/dacalda` no site.
- **Ordem:** o passo 4 não depende do 3; sem os fatores, as células saem com o estado e sem valores.

Backup manual do banco, guardado fora da instância pelo dono:

```sh
sudo docker compose exec -T postgres pg_dump -U fundo -d fundos -Fc > /root/fundos-$(date +%F).dump
```

Para desfazer tudo: `terraform destroy` (apaga a instância e o banco junto).

### Deploy automático (preparado, desligado)

Com ele ligado, cada push no `main` que passa na CI ("Testes e build") é publicado sozinho pelo
`.github/workflows/deploy.yml`, sem chave de acesso no GitHub e sem SSH. O passo a passo manual acima continua valendo.

**Como funciona**

1. A CI termina com sucesso num push ao `main`. O `workflow_run` dispara o deploy com o SHA exato que foi testado
   (`head_sha`), não o `main` da hora. Um deploy por vez (`concurrency`), sem cancelar o que está rodando.
2. O job assume o papel `deolhofundo-deploy-github` pelo OIDC do GitHub (token de uma hora, só para o ramo `main`).
3. `scripts/deploy-ssm.sh` manda pelo Run Command do SSM o `scripts/deploy-na-instancia.sh` daquele commit. Na
   instância, ele:
   - faz `git fetch` e `git merge --ff-only <sha>`, em vez de `git pull`. Assim a instância fica no ramo `main`,
     exatamente no commit testado, e recusa andar para trás (CI atrasada de um commit antigo vira "nada a fazer") ou
     publicar commit fora do `main`. Na primeira vez, o clone raso da subida vira completo;
   - decide pelo diff entre o commit no ar e o novo: `frontend/` ou `infra/frontend.Dockerfile` reconstroem a página;
     `backend/` reconstrói a API; `compose.aws.yaml` reconstrói tudo; o resto (docs, scripts) só atualiza o código;
   - com migração nova em `backend/src/main/resources/db/migration/`, tira antes um `pg_dump` em
     `/root/fundos-<data>-antes-deploy-<sha>.dump` (guarda os três últimos desse tipo);
   - roda `docker compose up -d --build --wait` só nos serviços afetados e `docker image prune -f`. O build vai para
     `/var/log/deolhofundo-deploy/`, porque o log do Actions deste repositório é público.
   O comando tem `executionTimeout` de 40 minutos (quatro vezes a pior subida vista) e o script espera até 45, para
   receber sempre um status final. A espera é medida no relógio (`$SECONDS`), não em número de consultas, porque cada
   consulta da AWS CLI também leva tempo. O script se dá 55 minutos no total (o job tem 60 e a credencial do OIDC, uma
   hora, emitida logo antes dele). Se ainda assim não houver status final, termina com erro dizendo "tempo esgotado, comando ainda em andamento", sem
   invalidar nem reverter nada: o deploy pode estar terminando, e o resultado se confere pelo Session Manager. Se a
   AWS CLI falhar em todas as consultas do status (credencial, permissão, rede), o erro aparece no log de cada consulta
   e o resumo diz "status desconhecido (erro da AWS CLI)", com a última mensagem, também sem invalidar nem reverter.
4. Com o comando em `Success`, invalida `/*` no CloudFront, espera a invalidação e testa HTTP 200 em `/`, `/sobre`,
   `/credito` e `/api/saude`. As três páginas respondem 200 com o banco vazio: a ficha `/credito/<código>` é 404 até a
   DF ser importada (passo manual acima), e um deploy correto não pode ser revertido por falta de carga. A conferência
   da ficha fica no passo da importação da DF. Como as páginas também respondem 200 com a API fora (mostram um aviso),
   `/api/saude` cobre a API: é uma rota do Next, porque a distribuição só tem o comportamento padrão, que vai para o
   Next, e a API não tem porta pública. Ela consulta `/api/credito` na API e responde 503 se a API falha, responde 404
   ou devolve algo fora do formato. A lista vazia, sem DF importada, é 200.

Disparo manual: aba Actions, "Deploy na AWS", "Run workflow" no `main`, com um SHA opcional (exige CI verde nele). Da
máquina do dono, o mesmo script: `scripts/deploy-ssm.sh --profile deolho deploy <sha de 40 caracteres>`.

**O que o dono precisa fazer para ligar**

```sh
cd infra
terraform plan -var deploy_github=true -var email_do_alerta=... -out plano.tfplan
# conferido em 07/12/2026: 3 a criar (provedor OIDC, papel, política), 0 a alterar, 0 a remover
terraform apply plano.tfplan
gh variable set AWS_DEPLOY_ROLE_ARN --repo araujovito/de-olho-no-fundo --body "$(terraform output -raw papel_deploy_github)"
```

Sem a variável `AWS_DEPLOY_ROLE_ARN` o job é pulado (não falha). A conta não tinha provedor OIDC do GitHub em
07/12/2026; se outro projeto criar um antes, passe `-var oidc_github_arn=<ARN>`, porque a AWS aceita um só por URL.
Instância, distribuição e endereço têm padrão no script; as variáveis do repositório `DEPLOY_INSTANCIA`,
`DEPLOY_DISTRIBUICAO` e `DEPLOY_SITE` os trocam, se a instância for recriada.

**Como desligar**

- Na hora: `gh variable delete AWS_DEPLOY_ROLE_ARN --repo araujovito/de-olho-no-fundo` (ou desativar o workflow na
  aba Actions). O próximo push não publica nada.
- De vez: `terraform apply -var deploy_github=false` remove papel, política e provedor OIDC. Nada mais muda.

**Rollback**

- Automático, sem migração: se o build ou a saúde dos containers falha, a instância volta sozinha ao commit anterior.
  Se o teste de fumaça falha depois, o workflow manda `rollback` para o commit que estava no ar, invalida e testa de
  novo. O rollback recebe como `executionTimeout` o que sobra dos 55 minutos, menos 5 de folga do SSM e 10 para
  invalidar e testar depois dele (no máximo 40). Se sobrar menos de 15 minutos de execução, ele não é enviado: o resumo
  diz "tempo insuficiente para rollback" e o comando para fazê-lo à mão, porque um rollback cortado no meio do build
  deixaria a instância pior. O resumo do job mostra o que aconteceu.
- Com migração não há volta automática: o Flyway não desfaz migração, e o código antigo sobre o banco novo pode quebrar
  de outro jeito. O site fica no commit novo. Pelo Session Manager: corrigir para a frente (um commit novo) ou voltar o
  código e restaurar o backup:

  ```sh
  sudo -i
  cd /opt/deolhofundo
  git reset --hard <sha anterior>     # o DEPLOY_ANTERIOR do log do job
  docker compose stop backend frontend
  docker compose exec -T postgres pg_restore -U fundo -d fundos --clean --if-exists < /root/fundos-<...>-antes-deploy-<sha>.dump
  docker compose up -d --build --wait
  ```

- À mão, sem migração no caminho: `scripts/deploy-ssm.sh --profile deolho rollback <sha anterior>`. Depois de um
  rollback, o próximo push no `main` publica de novo (o `merge --ff-only` volta a andar para a frente).

**Modelo de ameaça (o que um workflow comprometido faria com esse papel)**

- Quem consegue rodar um job no `main` (push com permissão de escrita, ou uma action de terceiro adulterada) executa
  qualquer comando como root **nesta instância**: lê a senha do banco, altera ou apaga dados e troca o site. Mitigações:
  actions fixadas por SHA, só duas actions de terceiros, proteção do ramo `main` no GitHub.
- Não alcança o resto da conta: o `SendCommand` só vale com o `AWS-RunShellScript` e só nesta instância (o Deputado
  fica de fora); não cria nem apaga recurso, não mexe em IAM, S3 ou Parameter Store, e o papel da instância só lê os
  dois parâmetros dela.
- Pode ler a saída de qualquer comando do Run Command em `us-east-2` (`GetCommandInvocation` não aceita recurso
  específico): não passar segredo em comando do SSM nesta conta.
- Pode invalidar o cache desta distribuição à vontade (custo de invalidação acima da cota gratuita e mais carga na
  instância). Outros ramos, pull requests e forks não assumem o papel: o `sub` do token precisa ser o do `main`.

## 5. Se a escolha for dividir a instância (A ou C)

O Terraform deste repositório cria instância própria e não deve ser aplicado. O que muda:

1. No `compose.aws.yaml`, a página publica em outra porta (`"8081:3000"`), já que a 80 é do Deputado, e o nome do
   projeto Compose continua `de-olho-no-fundo` (volumes separados dos do Deputado).
2. No Terraform do Deputado: uma regra de entrada para a porta 8081 com a mesma lista de prefixos do CloudFront, uma
   segunda distribuição do CloudFront com origem no mesmo IP elástico e `http_port = 8081`, e o parâmetro da senha do
   banco do Fundo com leitura liberada ao papel da instância.
3. No Deputado: limite de memória na API (`mem_limit`) e o `MaxRAMPercentage` do `ENTRYPOINT` coerente com ele.
4. Na opção C, trocar `tipo_da_instancia` para `t3.medium`. A troca de tipo para e liga a instância (alguns minutos fora
   do ar), sem substituí-la.

São mudanças no projeto que está publicado e ficam para o dono decidir.

### Teste da pilha sem AWS

Com Docker Compose, curl e jq, rode `bash scripts/testar-pilha-aws.sh`. O teste usa
as imagens de produção e um banco descartável com dados sintéticos. Só a página é
publicada, em `127.0.0.1:18799` (ajustável com `FUNDO_SMOKE_PORT`). Confere a ficha
sem dados e depois com a CDA, a série de dois regimes pela API e a exclusão de uma
posição restrita. O volume de teste é removido ao final. O GitHub Actions roda o
mesmo teste no job `pilha-aws`. Isso não valida EC2, CloudFront nem custos.
