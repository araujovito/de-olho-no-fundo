# Conciliação Kinea: coleta, revisão explícita e contrato de resumo

A conciliação Kinea cobre KNCR11 (16.706.958/0001-32), KNSC11 (35.864.448/0001-38)
e [KNUQ11](conciliacao-knuq11.md) (42.754.362/0001-18). A V23 admite KNSC11 e a V30 admite
KNUQ11. A restrição da V22 mantém `conciliacao_fii_papel_versao.apto_publicacao=false` e
o JSON integral permanece interno. Uma tabela separada registra revisão para o resumo factual, sem devedores, parecer,
texto de relatório ou outras inferências. Não há publicação automática em coleta/atualização,
não há inferência de risco, e não há endpoint de escrita.

## Operação local/teste

Importar primeiro os informes trimestrais CVM dos respectivos fundos, na versão conhecida vigente.
A coleta manual exige ticker e data de fechamento trimestral exata:

```sh
./scripts/importar-relatorios-fii-papel.sh --ticker=KNCR11 --conciliar 2026-03-31 2026-06-30 2026-09-30
./scripts/importar-relatorios-fii-papel.sh --ticker=KNSC11 --conciliar 2026-03-31 2026-06-30 2026-09-30
./scripts/importar-relatorios-fii-papel.sh --ticker=KNUQ11 --conciliar 2026-03-31 2026-09-30
```

Sem `--conciliar`, guarda apenas o PDF. A ausência de `--ticker` no wrapper preserva o piloto KNCR11
legado; no runner Spring o ticker é obrigatório e não há coleta de outras classes. Ver
[coleta e persistência](conciliacao-fii-papel-persistencia.md).

Para revisar, o responsável deve conferir as fontes oficiais, a cobertura, as divergências e as
lacunas. A partir do banco local, pode inspeccionar o último snapshot e seus hashes, por exemplo:

```sql
SELECT id, cnpj_classe, data_referencia, versao, regra,
       conteudo_sha256, sha256_informe, sha256_relatorio,
       total_cri_informe_reais, valor_informe_ligado_reais,
       fracao_informe_ligada, lotes_sem_chave, lotes_sem_linha, linhas_agrupadas
FROM conciliacao_fii_papel_versao
WHERE cnpj_classe = '35864448000138'
ORDER BY data_referencia DESC, versao DESC LIMIT 1;
```

O parecer humano e os três hashes **exatos** conferidos são indispensáveis. Com a imagem backend
atualizada, o runner condicional `--fundo.revisar-resumo-fii-papel=true` aceita:

```sh
docker compose run --rm --no-deps backend \
  --spring.main.web-application-type=none \
  --fundo.revisar-resumo-fii-papel=true --fundo.acao-revisao=aprovar \
  --fundo.ticker=KNSC11 --fundo.data-referencia=2026-09-30 \
  --fundo.sha256-snapshot=<HASH_EXATO_REVISADO> \
  --fundo.sha256-informe=<HASH_EXATO_REVISADO> \
  --fundo.sha256-relatorio=<HASH_EXATO_REVISADO> \
  '--fundo.parecer-revisao=<REGISTRO_DA_REVISAO_HUMANA>'
```

Substituir os marcadores por valores reais; não usar parecer genérico, não aprovar automaticamente
e não executar em produção sem autorização. A revisão exige a maior data trimestral local,
última versão do snapshot, reprocessamento determinístico que coincida com o hash revisado e fontes
vigentes exatas (AC e versão inequívoca do PDF, bytes/SHA do PDF e ausência de divergência
de arquivo, identidade e conteúdo/ordem/código/registro CVM). Os códigos, totais e a contabilização
dos lotes do snapshot são rechecados, inclusive as classificações e lacunas. Divergência de saldo
documentada não é erro de leitura; continua explícita, e nunca é tratada como igualdade.
Referência, versão, hash ou resultado novos exigem nova revisão. Não há fallback para versões anteriores.

A revogação explícita usa `--fundo.acao-revisao=revogar` com ticker, data e
`--fundo.sha256-snapshot=<HASH_EXATO>`, sem os outros hashes/parecer. Uma revisão revogada não é
reativada automaticamente.

## Contrato de API para o frontend

`GET /api/fundos/papel/{ticker}/conciliacao` atende KNCR11, KNSC11 e KNUQ11. Retorna 404 para os outros tickers.
HTTP 200 tem `{ticker, dataReferencia, situacao, resumo}`. `dataReferencia` é a maior data
trimestral conhecida, ou null na ausência do informe. `resumo` é null salvo quando
`situacao=REVISADO`.

| Situação | Mensagem sugerida |
|---|---|
| SEM_INFORME | Sem informe trimestral importado |
| SEM_CONCILIACAO | Conciliação ainda não importada para esta data |
| PENDENTE_REVISAO | Conciliação aguardando revisão explícita |
| REVOGADO | Revisão revogada; resumo indisponível |
| FONTES_DIVERGENTES_OU_DESATUALIZADAS | Fontes ou resultado alterados; nova verificação necessária |
| REVISADO | Resumo revisado das fontes coletadas |

**Nunca exibir zeros para situações sem resumo.** Consultar validade por identidade/data/versão
e fonte atual conhecida a cada leitura; se o informe/relatório mudou ou foi inativado,
se o arquivo divergiu ou o conteúdo/resultado não confere, o resumo deixa de ser servido.

Campos do resumo revisado:

- `ticker`, `dataReferencia`, `versaoConciliacao`, `conteudoSha256`, `revisadoEm`;
- `informe {versao,url,sha256,conteudoSha256,coletadoEm}` e
  `relatorio {documentoId,versao,url,sha256,coletadoEm}`;
- `totalInformeReais` (todos os CRI/CRA), `totalRelatorioMilhoes` (somente CRI/CRA, incluindo agrupadas),
  `valorInformeLigadoReais`, `valorInformeNaoLigadoReais` e
  `fracaoInformeLigada` (0–1; multiplicar por 100 para mostrar %);
- `lotesLigados`, `lotesSemChave`, `lotesSemLinha`, `linhasAgrupadas`,
  `valorLinhasAgrupadasMilhoes`, `tranchesPorClasse` (mapa do enum para contagem;
  IGUAL, DESLOCAMENTO_COMUM, REPARTICAO_ENTRE_CODIGOS, DIVERGE, SEM_LOTE_NO_INFORME, NAO_REPARTIDA);
- `divergencias` contém apenas as tranches classificadas DIVERGE, com
  `{codigo, ordemRelatorio, relatorioMilhoes, informeReais}`. Não exibe devedor, garantia ou
  explicação inferida; uma mesma posição por código pode ter múltiplas tranches.
- `aviso` deve permanecer legível junto das métricas e discrepâncias.

Unidades são deliberadamente distintas, saldo do relatório em **milhões de reais** e informe
em **reais**. Cobertura significa ligação individual por código sobre todo o valor declarado
no informe de CRI/CRA, não igualdade de forma/valor nem percentagem de carteira inadimplente.
`DESLOCAMENTO_COMUM` é classificação descritiva, não prova de causa. Não usar a fração de
cobertura para produzir score de risco, nome de devedor ou ausência de alerta.
