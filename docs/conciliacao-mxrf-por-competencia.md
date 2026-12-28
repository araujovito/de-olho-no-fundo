# Conciliação documental do MXRF11 por competência

A V27 persiste os resultados validados de junho e setembro de 2026. Cada
snapshot referencia a classe do MXRF11, a versão e o arquivo trimestral do
FII, o PDF do Fundos.NET e o lote mensal CRI da mesma competência. O JSON
interno preserva todas as posições, as lacunas e as referências aos registros
das fontes. A associação exige a mesma chave positiva de emissora, emissão
e série nas três fontes, com unicidade do código. Consulte a [auditoria e os
hashes dos documentos](fiis-de-papel-mxrf11.md).

## Importar um resultado interno

Use as cópias oficiais com os hashes documentados e um banco de desenvolvimento
ou teste. Carregue os informes CVM do MXRF11 pelo [importador de FIIs](importacao-fiis-papel.md).
Carregue também o [lote mensal CRI](api-radar-credito-fiis-papel.md) para o mês
do snapshot. Gere o JSON local com `scripts/auditar_chave_mxrf11.py`, com
`--competencia` explícita e as três fontes da competência. Preserve os bytes da
saída, incluindo a quebra de linha final.

```sh
java -jar backend/target/de-olho-no-fundo.jar \
  --spring.main.web-application-type=none \
  --fundo.operar-conciliacao-mxrf=true \
  --mxrf.acao=importar \
  --mxrf.competencia=2026-06 \
  --mxrf.resultado=/dados/auditoria-mxrf11-junho.json
```

O comando consulta a listagem oficial, baixa o PDF vigente, valida o documento
e confere os bytes do resultado e os hashes das três fontes. Repetir a mesma
importação mantém o snapshot e sua situação de revisão. Um novo arquivo ou
competência fora dos perfis validados exige conferência documental e atualização
do perfil. Como o vínculo usa o ZIP trimestral exato, o operador deve conferir
o hash antes da carga inicial. Os documentos originais ficam fora do Git.

| Competência | Hash SHA-256 do snapshot gerado pela auditoria |
|---|---|
| 2026-06 | `6f4223265170220baf412c1827a9f5b2ffebdf7968f8035885a8f7d89966703f` |
| 2026-09 | `bf922ecc832284e772bf241a50eefb908aab1fbc25694927a739fd77bb7e08fe` |

## Revisão e revogação

O responsável confere evidências, resultados e lacunas antes de executar
`--mxrf.acao=aprovar`. A aprovação é independente para cada competência.
Junto com `--fundo.operar-conciliacao-mxrf=true` e `--mxrf.competencia=AAAA-MM`,
informe os quatro hashes conferidos e o parecer:

- `--mxrf.sha256-snapshot`
- `--mxrf.sha256-informe`
- `--mxrf.sha256-relatorio`
- `--mxrf.sha256-cri`
- `--mxrf.parecer`, com 20 a 2.000 caracteres e o registro da revisão humana.

A aprovação verifica novamente o Fundos.NET. A ação `verificar-fontes` permite
repetir essa checagem sem aprovar. Se o relatório tiver sido substituído,
inativado ou seus bytes divergirem, o snapshot deixa de ser publicável.
A API verifica as fontes conhecidas no banco a cada leitura. Essa checagem
local inclui versão trimestral mais recente, hash do lote CRI, situação e
divergências registradas do PDF e integridade do snapshot. Uma falha de rede
durante a verificação do Fundos.NET é propagada. A API consulta apenas o banco.

Para revogar, use `--mxrf.acao=revogar` com a competência e
`--mxrf.sha256-snapshot`. O registro revogado fica no histórico.

## Contrato para o frontend

`GET /api/fundos/papel/MXRF11/conciliacao/{competencia}` aceita `AAAA-MM`.
Erro de formato retorna 400. Competência fora dos perfis ou outro ticker
retorna 404. A rota trimestral sem seleção de competência continua sendo o
contrato da Kinea.

O objeto 200 contém `ticker`, `dataReferencia`, `situacao` e `resumo`.
O resumo é nulo em `SEM_CONCILIACAO`, `PENDENTE_REVISAO`, `REVOGADO` e
`FONTES_DIVERGENTES_OU_DESATUALIZADAS`. Em `REVISADO`, inclui:

- `conteudoSha256` e `revisadoEm`;
- `informe`, `relatorio` e `cadastroCri`, com URL, SHA-256, referência de
  competência e, conforme a fonte, versão ou ID do documento;
- `lotesInforme`, `lotesLigados`, `lotesSemVinculo`, `linhasRelatorio` e
  `linhasRelatorioSemVinculo`;
- `totalInformeReais`, `valorInformeLigadoReais`, `valorInformeSemVinculoReais`,
  `fracaoInformeLigada` de 0 a 1 e `totalRelatorioMilhoes` impresso no PDF;
- `lotesPorEstado` e `valorInformePorEstadoReais`, com classificações e
  lacunas do algoritmo. As chaves aparecem quando há posições nessa categoria.

O detalhamento de cada posição e o parecer são internos. A cobertura mede
identificação documental. Uma divergência de saldo ou lacuna deve permanecer
visível como tal. `resumo=null` fica em estado de ausência de dados na interface.

## Reprodução dos testes de integração

Em `FUNDO_FIXTURE_MXRF_CONCILIACAO_DIR`, coloque os dois ZIPs oficiais, os
PDFs `1277999.pdf` e `1367646.pdf` e as saídas de auditoria
`2026-06.json` e `2026-09.json`. Os hashes esperados estão nesta página e
na auditoria. Execute `mvn -f backend/pom.xml -Dit.test=CatalogoFiiPapelApiIT verify`.
O teste usa PostgreSQL 16, lê os bytes oficiais e simula a listagem do Fundos.NET
para reproduzir uma fonte que deixa de estar disponível após a revisão.
