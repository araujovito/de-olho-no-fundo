# Testes opcionais: documentos oficiais e reprodutibilidade

A suíte padrão trabalha sem baixar documentos reais; os testes condicionais
por variáveis de ambiente **não são aprovados quando abortam** por ausência
de arquivos. Esta rodada investigou os 21 abortados da execução anterior
(29/12/2026, base de código aa75db2), sem consultar dados
privados, serviços pagos ou o banco de produção. Arquivos originais e
relatórios gerados permanecem fora do Git. Resultado: **14 dos 21 testes
anteriormente abortados foram reexecutados com sucesso, nenhum falhou na
rodada final e 7 continuam pendentes** pelos motivos abaixo.

## Amostras disponíveis

### CVM — FIIs históricos de 2021

Os dois arquivos já estavam no acervo anual. A ausência aparente vinha de
um teste que procurava apenas no diretório de papel de 2026. O teste
`ImportarFiisPapelIT#carregaAmostraHistoricaOficialComLacunaDeCompetencias`
agora procura o par completo tanto em `FUNDO_FIXTURE_CVM_PAPEL_DIR` quanto
em `FUNDO_FIXTURE_CVM_FII_DIR`, nessa ordem, sem misturar arquivos de pastas.

Fontes oficiais (arquivos sujeitos a atualização da CVM):

- [Mensal 2021](https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_2021.zip):
  SHA-256 `d7450231a77295b9f8a0daac94510062912f6ca8335b0dedc48571123526de0b`.
- [Trimestral 2021](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2021.zip):
  SHA-256 `a099a3504addc22228b0c20a8ba591f7f6dbe3414626c0161f159409288df600`.

Execute em um banco de teste descartável (Testcontainers padrão ou URL
local de teste separada conforme o próprio teste):

```sh
FUNDO_FIXTURE_CVM_FII_DIR=/acervo/cvm-anual \
FUNDO_FIXTURE_CVM_PAPEL_DIR=/acervo/papel-2026 \
mvn -f backend/pom.xml verify -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false \
-Dit.test='ImportarFiisPapelIT#carregaAmostraHistoricaOficialComLacunaDeCompetencias'
```

A execução de 29/12/2026 confirmou 8 mensais, 3 trimestrais e 4 lacunas do
IRIM11, a ausência do KNUQ11 nesse ano e a idempotência, com o banco
PostgreSQL descartável e as duas pastas separadas.

### CVM — informe mensal do FIAGRO em outubro/2026

Arquivo oficial obtido em 29/12/2026:
[inf_mensal_fiagro_202610.zip](https://dados.cvm.gov.br/dados/FIAGRO/DOC/INF_MENSAL/DADOS/inf_mensal_fiagro_202610.zip),
SHA-256 `f8a8534f1184a63490f6b3d301c470f6579ecd5bd6e479b320ff3bab66ed56df`.

```sh
FUNDO_FIXTURE_OUTUBRO_ZIP=/acervo/inf_mensal_fiagro_202610.zip \
mvn -f backend/pom.xml test -Dtest='InformeCvmTest#confereAmostraOficialSeDisponivel'
```

Teste executado com sucesso.

### RURA11 — CDA, relatórios gerenciais e demonstração financeira

As dez fontes abaixo, já identificadas nas páginas [conciliação](conciliacao.md)
e [auditoria da DF](auditoria-df-2026-06.md), foram recuperadas do Fundos.NET
em 29/12/2026, uma requisição por vez com pausa de 3 segundos. Os hashes
identificam os bytes efetivamente recebidos, não um certificado de autoria
ou prova de que a B3 nunca atualizará o arquivo. Se divergirem em nova coleta,
não substitua automaticamente os gabaritos; investigue a versão e a origem.
Os nomes são os exigidos por `FUNDO_FIXTURES`.

| Nome local | Documento público (ID) | SHA-256 |
|---|---|---|
| `cda-2025-12.xml` | [1078776](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1078776) | `2cdd4c7c5671e5991bad390aa4dcc9d854dd2550381b33620d401e87a6b8bb14` |
| `relatorio-2025-12.pdf` | [1082759](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1082759) | `a76a7e704fdfed01306df9917e0a4bf8a9f00292a5da524427aa554e4fd67b68` |
| `cda-2026-03.xml` | [1157777](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1157777) | `606a6f4a94ca9d6737a40eaf542dc77669e8e731a30a8e7bbf7b0bb0f8c830e0` |
| `relatorio-2026-03.pdf` | [1164713](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1164713) | `86db4ef9ada28a441ab42dba8e7a0c38f5ca6a86b111d9417c38dd1fafde671a` |
| `cda-2026-06.xml` | [1243612](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1243612) | `22cf1616ea5a3104c73e9e03cbaaa46f78664471c6e97e6eafb4f6e912de42cb` |
| `relatorio-2026-06.pdf` | [1244447](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1244447) | `c2f8c5c0caee77bbb18d75fafdba68e383383c79238cf54c7e88b2700b5a2d1e` |
| `df-2026-06.pdf` | [1329258](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258) | `182c85467b69840336327692ab501c352967dbe6ce2dae956a82bc1969bfb464` |
| `cda-2026-09.xml` | [1348746](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1348746) | `a6f02dd65e37df0e9cce8e3e83f67e20a97a6ed07c71cb307d82cf35abc7873e` |
| `relatorio-2026-09.pdf` | [1350030](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1350030) | `a8d804f6e939d7ccf52a32f520ea022a46f211553a8819ba7164979c6ae6d9f8` |
| `relatorio-2026-10.pdf` | [1385016](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1385016) | `00e7d35cca28fa8bb1b5bb33953351c02040be588083abf7ba2d10370c4711a4` |

```sh
FUNDO_FIXTURES=/acervo/rura11 mvn -f backend/pom.xml test \
-Dtest='ConciliacaoDocumentosOficiaisTest,AuditoriaDemonstracaoFinanceiraTest,ParTrocadoSet2026Test,CalibracaoTest,DemonstracaoFinanceiraOficialTest,LeitorCdaTest,ExtratorRelatorioGerencialTest'
```

O runner direto JUnit/ECJ da validação não criava `backend/target` porque
as classes compiladas estavam em pasta separada. Quatro testes calcularam
os relatórios, mas não conseguiram gravar a evidência para depois conferir
os assertivos. A criação do diretório de saída dentro dos próprios testes
foi corrigida; nenhum cálculo, expectativa de negócio ou tolerância mudou.
A reexecução restrita aos 12 testes RURA11 anteriormente abortados obteve
12 aprovações, sem abortos ou falhas.

## O que continua não verificado nesta rodada

| Quantidade | Teste(s) | Bloqueio ou escopo |
|---|---|---|
| 1 | `ImportarFiisPapelIT#atualizaEntreColetasOficiaisEReprocessaSomenteOFundoEPeriodoPedidos` | Exige duas coletas originais de 2026. Não encontramos o par de outubro pelos hashes documentados em [importação](importacao-fiis-papel.md#atualização-incremental-e-reprocessamento-por-competência). Os ZIPs atuais (mensal e trimestral) são uma coleta posterior, e uma cópia alterada local foi construída para teste de integridade; nenhum vale como snapshot oficial anterior. Não filtre/recomprima o ZIP atual para fingir uma coleta anterior. |
| 2 | `LookThroughDocumentosOficiaisTest` | A coleta completa (manifesto, listagens e 64 CDAs de fundos investidos e RURA11) não está no acervo local desta rodada. Veja [reprodução look-through](lookthrough.md#como-reproduzir), que prevê uma coleta dedicada pública, pausada, fora do repositório. |
| 1 | `ComparadorDocumentosOficiaisTest` | Falta a coleta completa dos fundos KNCA11 e XPAG11 dos quatro trimestres, além do RURA11 já obtido. Veja [reprodução do comparador](comparador.md#como-reproduzir). |
| 2 | `ColetarRelatoriosFiiPapelPostgresTest#entradaManualContraListagemEDownloadReaisDoFnet` e `#entradaKnscContraListagemEDownloadReaisDoFnet` | Dependem de rede pública viva e opt-in `FUNDO_FIXTURE_FNET_LIVE=true`, além do par de 2026 e PostgreSQL descartável. Não foram iniciados nesta rodada; uma amostra antiga não substitui a listagem viva. |
| 1 | `ColetaComparadorManualTest#coletar` | É a coleta manual opt-in de dados públicos, não uma asserção de conciliação financeira. Não foi iniciada nesta rodada. |

Não habilitamos os três testes de rede como exigência do CI padrão: isso
dependeria de disponibilidade do serviço público, versões e limites da
origem. Também não alteramos uma asserção para transformar um teste
abortado em verde. Quando o acervo oficial completo estiver disponível,
execute os testes correspondentes e registre data, hashes, contagens
aprovadas/falhas/abortadas separadamente.
