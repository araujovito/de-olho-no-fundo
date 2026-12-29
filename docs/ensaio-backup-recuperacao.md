# Backup e recuperação — primeira fatia operacional

**Escopo:** PostgreSQL local de homologação, sem acesso a contas, redes, armazenamento remoto ou ambiente de produção. Esta ferramenta não substitui a política de continuidade. Não restaure um dump que não tenha origem confiável: o SHA-256 detecta alteração em relação ao manifesto, mas não autentica quem o criou.

## Operação opt-in e reprodução

Use binários PostgreSQL compatíveis, uma instância de teste isolada e um usuário local já autorizado. A conexão é fixada em loopback; nenhuma configuração de conexão libpq é herdada, nenhuma senha é aceita ou exibida. Não use o ensaio contra um encaminhamento de porta de outro ambiente. O PostgreSQL deve aceitar o usuário local sem prompt de senha, conforme a configuração isolada.

O diretório de saída deve **não existir**; é criado com modo 0700 e os arquivos são privados (umask 077). Escolha um caminho sem sincronização pública, fora do repositório, com espaço para o dump e SQL temporário. Não versione dumps, manifestos de dados reais, credenciais ou identificadores de infraestrutura.

Exemplo exclusivamente de laboratório (porta e nomes fictícios):

```sh
python scripts/ensaio_backup_pg.py --porta 55432 --usuario testador \
  backup --origem carteira_teste --pasta /tmp/ensaio-carteira-01

python scripts/ensaio_backup_pg.py --porta 55432 --usuario testador \
  restaurar --pasta /tmp/ensaio-carteira-01 --destino carteira_ensaio_01
```

Use `--bin` para indicar o diretório local dos binários PostgreSQL; `--timeout` limita cada processo. Não há execução automática, agendamento, upload, exclusão, conexão a serviço pago ou alteração de deploy.

O backup custom é fechado pelo manifesto (bytes, SHA-256 integral e SHA-256 da representação SQL data-only extraída do próprio arquivo). A restauração confere uma cópia privada antes da criação do destino, exige nome prefixado `carteira_ensaio_` e usa a criação atômica de um banco novo, com template vazio. Um destino já existente é erro. Não há `--clean`, `--create`, DROP nem fallback para sobrescrever. O restore usa `--single-transaction --exit-on-error`. Um novo dump data-only do destino deve ser idêntico ao original, salvo as guardas aleatórias geradas pelo cliente PostgreSQL, preservando linhas COPY e valores de tabela/sequência. Diferença de representação, inclusive ordem diferente de linhas, reprova conservadoramente. O destino de ensaio permanece para validação adicional, mesmo se houver falha. Limpeza somente por uma operação separada e autorizada.

A checagem não prova equivalência completa de proprietário, ACL, papéis, extensão externa, credenciais, configuração do servidor, WAL ou replicação. O dump lógico usa `--no-owner --no-privileges`; a restauração de permissões mínimas e o teste Flyway no commit correspondente permanecem portões separados. A comparação de dados pode consumir disco/tempo proporcional ao volume; não aprovar escala de produção com base em bases pequenas.

## Evidência desta rodada

- PostgreSQL 16.16 local, cluster temporário iniciado e encerrado; CLI backup/restore real com FK, identidade, bytes e valores decimais, fingerprints iguais. Colisão com banco existente, adulteração do arquivo e destino fora do prefixo foram recusados; banco original e restauração válida permaneceram íntegros.
- Repetição com as **35 migrations reais até V36** e três registros sintéticos de observação, bytes revisados e revisão explícita. Dump 249.315 bytes; backup 0,2s, restore 0,5s neste laboratório pequeno. Fingerprint data-only idêntico e Flyway 11.7.2 validou as 35 migrations no banco novo. Não é uma medição de desempenho de produção nem um selo de revisão de fonte.
- 3/3 testes Python sem skips neste ensaio (2 unitários e integração CLI com PostgreSQL descartável). O teste real é opt-in:

```sh
CARTEIRA_TEST_PG_SERVER_BIN=/caminho/bin-do-servidor \
CARTEIRA_TEST_PG_CLIENT_BIN=/caminho/bin-do-cliente \
  python -m unittest discover -s scripts -p test_ensaio_backup_pg.py -v
```

## Portões para produção (ainda não atendidos)

1. Definir RPO e RTO com o responsável, volume projetado e orçamento; medir recuperação em base representativa, incluindo tráfego interrompido e espaço adicional de restauração. O ensaio não fixa esses objetivos.
2. Cópia verificável em domínio de falha independente do banco e do disco principal, criptografada, com controles de acesso separados e proteção contra exclusão indevida. Selecionar armazenamento e custos somente com autorização. O manifesto deve ter trilha confiável, não ficar apenas ao lado do arquivo.
3. Escolher periodicidade e retenção conforme o RPO, janelas de migração e regras legais aplicáveis; ensaiar expiração, nunca excluir a única geração válida. Registrar inventário, alertar se última cópia verificável envelhecer, falhar ou faltar espaço. Não implementar expiração automática sem política aprovada.
4. Validar restore periódico do backup independente em banco novo e isolado, versão do Flyway, permissões, contagens/hashes, consultas e smoke funcional, comparando duração com o RTO. Registrar aceite e falha sem expor dados brutos.
5. Manter original preservado, congelar/reconciliar escritas e preparar troca controlada e retorno; nenhuma restauração in-place de base migrada. Autorizar intervenção separadamente. Complementar dump lógico com estratégia de recuperação temporal (WAL/PITR), quando o RPO exigir, testada e observável.

A entrega é um mecanismo local verificável, não uma afirmação de backup remoto, criptografia em repouso, retenção ativa, RPO/RTO atendidos ou ambiente aprovado. Ver também [prontidão V36](prontidao-operacional-v36.md).

## Portão adicional: equivalência funcional antes de promover

Em banco descartável, carregue os nove fundos da amostra CVM congelada
(documentada em [Etapa 2](etapa2-revisao-historico-fiis-2026-12-28.md)) com
os importadores existentes. Execute a QA HTTP **com o perfil público** e
banco de origem, antes do backup:

```sh
python scripts/qa_http_fiis_papel.py --api http://127.0.0.1:18080 \
  --repeticoes 1 --fingerprints > /tmp/origem-http.json
```

Encerre o processo HTTP. Faça backup e restauração em banco novo pelas
instruções anteriores, sem alterar a origem. Compare o histórico Flyway e
valide as migrations com a versão da aplicação; restaure os grants
mínimos (não são parte do dump). Inicie uma instância isolada do mesmo
commit com o perfil público e a credencial de leitura, apontando
exclusivamente para o banco restaurado. A prontidão deve responder com
HTTP 200. Execute novamente:

```sh
python scripts/qa_http_fiis_papel.py --api http://127.0.0.1:18081 \
  --repeticoes 1 --comparar-com /tmp/origem-http.json > /tmp/restore-http.json
```

A QA conserva as asserções existentes (fundos, fichas, fontes, somas de
valores, paginação, radar, eventos, dividendos trimestrais, comparação
histórica e erros esperados). O novo portão exige também igualdade do
conjunto de consultas e dos SHA-256 de cada resposta JSON e status HTTP;
não inclui latências, headers, nem corpos de erros esperados. A
canonicalização ordena somente chaves de objetos, preservando a ordem de
arrays, precisão decimal e tipos. A mesma consulta com duas respostas
diferentes falha. Sem o relatório da origem, ou com consulta ausente ou
divergente, a comparação falha. O relatório contém hashes, contagens e
latências, não os corpos das respostas. Não comprova completude de
determinados ativos, aprovação de documentos ou autenticidade do
manifesto.

A equivalência funcional mede somente o recorte congelado e pressupõe que
não ocorram escritas concorrentes durante a obtenção do baseline ou a
comparação. Não é uma troca real de serviço, teste de recuperação temporal,
reconciliação de operações entre o backup e a indisponibilidade ou teste
da capacidade produtiva. A promoção e eventual retorno exigem decisão
operacional, com origem preservada.

### Evidência do ensaio com dados oficiais

- PostgreSQL 16.16 descartável; importadores reais, ZIPs públicos CVM
  congelados de 2016–2026 (nove FIIs e resultados trimestrais).
- Backup de 883.737 bytes em 0,6 s e restauração transacional em banco novo
  em 0,8 s, incluindo a validação do hash data-only. Esses tempos são
  locais, não RPO/RTO; não incluem o tempo de importação, inicialização da
  aplicação, autorização, rede ou troca de serviço.
- A aplicação real, com o perfil público e grants de leitura recriados,
  respondeu PRONTO antes e depois. A QA HTTP aprovou os dois bancos e
  comparou **167 consultas distintas**, com os mesmos hashes e status;
  nove fundos comparáveis e 1.330 posições de crédito em 30/09/2026.
  Histórico Flyway idêntico; o mesmo backup foi restaurado novamente
  em outro cluster descartável e Flyway 11.7.2 validou 35 migrations.
- Testes unitários da comparação rejeitam consulta ausente, alteração de
  valor decimal, ordem de arrays e alteração de status/resposta repetida.
  A integração existente testa adulteração e preservação de banco já
  existente. Ambos os clusters foram encerrados.
- Não foram ensaiados backups externos, acesso sob TLS, tráfego real,
  recuperação de transações posteriores ao dump, troca de instância
  produtiva, interface browser neste recorte ou tempos de indisponibilidade.
