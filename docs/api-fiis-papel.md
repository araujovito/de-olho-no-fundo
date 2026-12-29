# API: catálogo piloto de FIIs de papel

A API de leitura utiliza apenas as declarações já importadas no PostgreSQL.
Consultar as rotas não baixa documentos, não grava dados e não recalcula risco ou distribuição.
Não representa acompanhamento em tempo real da CVM.

| Método | Rota | Resposta |
|---|---|---|
| GET | `/api/fundos/papel` | Lista dos nove fundos, ordenada por ticker, com os últimos informes importados |
| GET | `/api/fundos/papel/{ticker}` | Ficha de um piloto com os mesmos metadados da lista e os ativos declarados no último informe trimestral |

Os tickers permitidos são HCTR11, IRIM11, KNCR11, KNSC11, KNUQ11, MCCI11, MXRF11, PCIP11 e RECR11 (aceita letras minúsculas).
O CNPJ da classe vem do cadastro piloto fixo; ticker desconhecido, CNPJ na URL e RURA11 retornam 404.
Os endpoints históricos de RURA11 continuam independentes.

## Contrato

Cada objeto da lista (e a ficha) contém:

- `ticker` e `cnpjClasse` (identidade do cadastro piloto);
- `identidade`: origem do vínculo ticker/CNPJ, fotografia da triagem de público geral (novembro/2026), ordem na triagem, aliases históricos, ISIN de negociação confirmado quando disponível e observação; consulte [as fontes e limitações da expansão](expansao-fiis-papel-nove.md). CVBI11 é alias histórico de PCIP11, não uma rota ou uma segunda classe.
- `nome` (nome declarado no informe mensal selecionado, senão no trimestral; nulo se não houver informe);
- `mensal`: competência `AAAA-MM-DD`, versão, data de entrega, nome e ISIN informados, patrimônio líquido, valor
  patrimonial da cota, número de cotistas, cotas emitidas (decimal e representação exata em texto `cotasEmitidasTexto`), valor do ativo, data da informação de cotistas,
  indicador de coerência da cota declarada e observação (a cota não é substituída pelo cálculo);
- `trimestral`: data de referência, versão, data de entrega, nome informado, contagem e soma das posições,
  hash do conteúdo importado;
- `lacunas`: indicadores abaixo;
- nos dois informes: URL de origem, arquivos CSV, SHA-256 do ZIP, data e hora da coleta; as versões apresentadas são
  escolhidas **por data de competência/referência mais recente importada e, só nessa data, maior versão importada**.

Mensal e trimestral são independentes: não há alinhamento artificial de competências. A API pode mostrar, por exemplo,
mensal de novembro e trimestral de setembro. Cada valor monetário usa reais e não é cotação de mercado.
Campos que a fonte não forneceu permanecem nulos.

Na ficha, `ativos` inclui apenas as linhas do informe trimestral identificado pelo mesmo CNPJ, data e versão da ficha,
ordenadas pela ordem de leitura. Cada linha conserva valor, tipo, emissor, CNPJ informado e validado (se possível),
emissão, série, nome, código de ação, data de vencimento, quantidade, código do título e registro CSV quando
disponíveis. Emissor não equivale necessariamente a devedor. Código do título ausente não significa que o título não tenha
código; significa que não foi identificado na linha importada. Não há conciliação automática por similaridade.

### Lacunas

- `SEM_INFORME_MENSAL_IMPORTADO`: `mensal: null`, não existem dados mensais importados para o piloto.
- `SEM_INFORME_TRIMESTRAL_IMPORTADO`: `trimestral: null` e, na ficha, `ativos: []`.
- `INFORME_TRIMESTRAL_SEM_POSICOES`: informe importado sem linhas de posições declaradas, não prova carteira vazia.
- `FONTE_TRIMESTRAL_CONTESTADA`: manifesto de coleta apontou divergência, versão posterior ou competência posterior à última importada. Trimestral e respectivas posições continuam como declaração histórica, com `fonteContestada: true`; comparações e rankings deixam de usar o recorte.
- `FONTE_MENSAL_CONTESTADA`: conflito ou versão posterior observada para a competência mensal exibida, ou uma competência posterior observada e ainda não importada; a declaração importada fica disponível como histórico e não deve contar em rankings/indicadores comparáveis.

`lacunas: []` indica somente que os dois tipos de informe foram carregados, o trimestral contém linhas e nenhuma das divergências consultadas foi apontada pelos manifestos.
Isso **não** demonstra cobertura completa do período, atualização perante a CVM, ausência de inadimplência ou risco,
nem que todas as linhas foram conciliadas.

Sem carga de dados, o catálogo continua acessível. Exemplo de ficha sem informes:

```json
{
  "ticker": "KNCR11",
  "cnpjClasse": "16706958000132",
  "nome": null,
  "identidade": {
    "cnpjClasse": "16706958000132",
    "fonteTicker": "https://www.kinea.com.br/fundos/fundo-imobiliario-kinea-rendimentos-kncr11/",
    "competenciaTriagem": "2026-11-01",
    "publicoAlvoNaTriagem": "INVESTIDORES EM GERAL",
    "fonteTriagem": "https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_2026.zip",
    "ordemTriagem": 1,
    "aliases": [],
    "isinNegociacaoConfirmado": null,
    "observacao": null
  },
  "mensal": null,
  "trimestral": null,
  "lacunas": ["SEM_INFORME_MENSAL_IMPORTADO", "SEM_INFORME_TRIMESTRAL_IMPORTADO"],
  "ativos": []
}
```

## Teste

`CatalogoFiiPapelApiIT` exercita os endpoints com Spring Boot, MockMvc e PostgreSQL 16. Os casos sintéticos
verificam isolamento entre classes, versões, lacunas, procedência e inexistência de rotas de escrita. O caso adicional
usa os dois ZIPs oficiais de 2026 quando `FUNDO_FIXTURE_CVM_PAPEL_DIR` aponta para a pasta local dos arquivos
(não entra no Git). Em CI usa Testcontainers; sem Docker permite expressamente um PostgreSQL descartável
local em `127.0.0.1`, banco exclusivo `carteira_api_teste`, usando `FUNDO_PG_TEST_API_URL`.

## Carteira por competência

A [API v1 da carteira histórica](api-carteira-historica-fiis-papel.md) lista competências e versões importadas e apresenta posições paginadas, totais por tipo e cobertura de código do informe de uma data exata.
