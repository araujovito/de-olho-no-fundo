# Gate interno de conciliação PCIP11 (V34)

A integração é operacional e **não pública**. Não adiciona endpoint, menu, resumo publicado, evento ou vínculo automático de radar. Não aprova automaticamente nenhum snapshot. Utiliza apenas os dois perfis documentais conferidos: junho e setembro/2026, CNPJ 28.729.197/0001-13, FII v1, relatório FNET v1 e cadastro CRI da mesma competência. A revisão de cada data é independente.

A revisão adicional dos CSVs identificou dois registros de classe para 24D3314338 no mesmo certificado/chave/versão, com valores/rendimentos contraditórios. O adaptador agora recusa o grupo inteiro, sem escolher registro. O resultado inicialmente candidato não foi publicado no radar/API; a auditoria offline anterior está na branch autorizada. Os hashes do gate são **os novos**:

| Competência | JSON auditado SHA-256 | PDF FNET | Candidatos / lotes | Valor direto candidato |
|---|---|---:|---:|---:|
| 2026-06 | `8248108eff10e66556da328c88dbca7bd1308376eb13c14c99e7e7eb6f79d8d1` | 1261593 | 67 / 116 | R$ 1.003.030.993,57 |
| 2026-09 | `60f9bd3a93000fdc0404ab2384ba05d61672a7ef68c4baca8baee564d1e223da` | 1356052 | 72 / 118 | R$ 1.009.901.235,97 |

As lacunas permanecem; não há atribuição de devedor. Não é uma análise de inadimplência nem um selo de exposição.

## Operação explícita

1. Em banco descartável, aplicar migrações até V34 e carregar os dois informes trimestrais PCIP11 e cadastros CRI correspondentes, com os ZIPs oficiais com hashes exatos das auditorias [junho](auditoria-conciliacao-pcip11-junho-2026.md) e [setembro](auditoria-conciliacao-pcip11-setembro-2026.md).
2. Gerar o JSON de cada data via `scripts/auditar_conciliacao_pcip11.py --competencia=...` com fontes locais originais e conferir os hashes acima.
3. Usar o artefato backend apenas com credenciais de desenvolvimento/teste; o runner só é ativado por `fundo.operar-conciliacao-pcip=true`.

```shell
java -jar backend/target/de-olho-no-fundo.jar \
  --spring.main.web-application-type=none \
  --fundo.operar-conciliacao-pcip=true \
  --pcip.acao=importar --pcip.competencia=2026-06 \
  --pcip.resultado=/pasta/pcip-06.json
```

O runner consulta FNET, exige uma única versão ativa conhecida e id/data exatos, recusa bytes divergentes e guarda o PDF. O manifesto usa a regra versionada `pcip-codigo-chave-classe-mtm-v2` (a v2 inclui a guarda de classe duplicada). Na transação da classe, o snapshot exige perfil e quatro hashes pré-fixados, FKs com CNPJ/data/versão/conteúdo do informe e id/versão/arquivo do documento, cadastro CRI no mesmo mês, origem oficial, ausência de manifestação de conflito ou retificação, reconstituição de todas as posições e do hash trimestral. Para os candidatos revalida código literal, CNPJ/emissão/série, somas e uma única classe correspondente no cadastro nos dois sentidos, registro geral/classe, versão/certificado e margem do MTM. Os números e evidências do JSON fixado não são substituídos por um resultado fornecido pelo operador. A carga idêntica é idempotente.

`--pcip.acao=situacao` mostra apenas estado e hash do snapshot interno. `PENDENTE_REVISAO` não é aprovação. `--pcip.acao=verificar-fontes` consulta FNET e invalida o snapshot se houver substituição, duplicidade ativa ou divergência de bytes. Em erro transitório a operação falha, sem inferir que o documento foi excluído.

A decisão de revisão exige nova ação explícita `--pcip.acao=aprovar` com os quatro argumentos `--pcip.sha256-snapshot`, `--pcip.sha256-informe`, `--pcip.sha256-relatorio`, `--pcip.sha256-cri` e `--pcip.parecer` (20–2000 caracteres). O procedimento verifica novamente FNET e as fontes locais; nenhum parecer é fornecido automaticamente. A revisão grava registro próprio, idempotente, sem tornar o dado publicável. Revogação: `--pcip.acao=revogar --pcip.sha256-snapshot=...`. Uma revisão revogada não pode ser reativada pelo mesmo perfil. A situação consulta as fontes locais novamente, incluindo manifestos de coleta conflitante; não pretende detectar alterações remotas ainda não coletadas.

Reparo de precisão deve recusar versões com qualquer snapshot Kinea/MXRF/PCIP. Não reparar e manter certificado antigo; revisar de forma independente.

**Limite de implantação:** manter V34 e o runner exclusivamente interno e sem ativação em produção até teste PostgreSQL fresco/migrado e revisão independente; nenhuma aprovação ou alteração de publicação faz parte desta rodada.

## Validação da implementação

- Audit Python: 9 testes reais e sintéticos aprovados, ambos PDFs e ZIPs oficiais e novo bloqueio de classe duplicada (sem skips).
- PostgreSQL **16.16 descartável**: validação independente das 33 migrações V1–34 existentes (sem V5) e 13 rejeições de constraints/FKs do gate; nenhum dado de produção.
- Compilação integral das fontes Java do backend em Java 21 com Eclipse Compiler for Java 3.41.0, dependências obtidas da fonte Maven Central com SHA-1 conferido e versões do BOM Spring Boot 3.5.16. As classes de testes do gate e reparo também compiladas. O ambiente tinha apenas JRE; Maven regular não concluiu restauração das dependências e não foi declarado aprovado.
- Após formatação Palantir Java Format 2.75.0 dos arquivos alterados, nova compilação e execução via JUnit Platform Console: **7 testes, 7 aprovados, nenhum skip**, incluindo os quatro negativos do runner, a integração completa usando a CLI e PostgreSQL real e dois testes de reparo de precisão. Na integração somente o transporte Fundos.NET foi simulado com os bytes originais; o importador CVM, cadastro CRI, migrações Flyway, serviços transacionais e runner real foram exercitados. Replays, dois períodos independentes, revisão por quatro hashes, adulterações de arquivo/posição/prova/URL/CSV/total, versão posterior observada, conflito de mesma versão e revogação sem reativação foram verificados. As aprovações da suíte foram sintéticas, exclusivamente no schema de teste, descartado ao fim.
- Não se afirma suíte Maven/CI integral, teste de coleta remota do runner ou migração/ativação em produção. Gate continua interno, sem link automático, sem publicação.
