# Auditoria operacional de coleta de eventos (etapa 4)

A auditoria é **local e somente leitura**. Não há conexão com banco, API de produção,
rede, carteira, classificação automática de eventos ou gravação de revisão. O operador
informa o conjunto finito de IDs de documentos, códigos e competências; só se conclui
sobre esse universo solicitado (e nunca sobre todos os documentos da CVM/Fundos.NET).

`AuditoriaColetaEventos` reutiliza o leitor mensal CRI/CRA do backend, preservando
a versão vigente, o CNPJ da securitizadora, certificado, emissão, série e registros
de origem. Não usa o CNPJ da emissora como identidade do devedor. O arquivo
recebido fica identificado por SHA-256 calculado, o SHA esperado (se fornecido) e a
URL nominal de coleta. A URL é construída a partir do ID informado, não certifica
que um arquivo entregue localmente foi baixado dessa URL. Não se confunde o instante
da auditoria local com a data real de disponibilização ou coleta oficial.

## Executar

Prepare um JSON com uma lista de objetos. Exemplo de recorte oficial efetivamente
investigado nesta rodada:

```json
[
  {
    "documentoId": 1414580,
    "codigo": "CRA023006BT",
    "competencia": "2026-09",
    "sha256Esperado": "d857b6da5873b07c43a90f7e88e16fb00af1dc2a687959b21412e0b60c3b7770",
    "coleta": "BAIXADO"
  }
]
```

Os PDFs devem estar em `documentos/<ID>.pdf` e os ZIPs oficiais anuais em `fontes/`
(com nome `inf_mensal_cra_2026.zip`, por exemplo). Para uma lista de tentativas
já conhecida, use `FALHA_ACESSO` ou `LIMITE_DOWNLOAD` explicitamente na entrada,
sem substituir o estado por "nenhuma citação". O mesmo ID pode ser pesquisado
por códigos distintos, mas um par documento/código/competência repetido é recusado,
assim como estados de coleta conflitantes para o mesmo documento.

```sh
cd backend
mvn -q -DskipTests compile dependency:build-classpath -Dmdep.outputFile=target/auditoria-classpath
java -cp "target/classes:$(cat target/auditoria-classpath)" \
  br.dev.deolho.fundo.AuditoriaColetaEventos /caminho/pedidos.json \
  /caminho/documentos /caminho/fontes > /caminho/manifesto.json
```

O comando não inicia o Spring. Não aponte para diretórios de dados privados ou de
produção. O manifesto não contém o texto integral dos documentos. Registra as
páginas com texto extraído, páginas sem texto, páginas com o código literal e
páginas com o código e CNPJ do candidato na mesma página. O campo
`leituraTextualSemPaginaVazia` significa que todas as páginas produziram algum
texto, não que todo o conteúdo visual foi lido. Não há OCR nem interpretação
de imagens; páginas mistas ainda podem ter informação fora da camada textual.

Estados:

| Estado | Interpretação |
| --- | --- |
| `FONTE_INACESSIVEL` | Falha informada de acesso, PDF local ausente ou falha de leitura do arquivo. |
| `LIMITE_ATINGIDO` | Coleta limitada ou limites locais excedidos; corpus não exaustivo. |
| `HASH_DIVERGENTE` | Bytes locais distintos da referência esperada. |
| `PDF_ILEGIVEL` | Falha de extração ou nenhuma página com texto. |
| `LEITURA_PARCIAL` | Páginas sem texto, sem citação literal nas páginas que puderam ser examinadas. |
| `SEM_CITACAO_NO_TEXTO_EXAMINADO` | Não foi achado o código literal no texto disponível; não significa ausência de eventos. |
| `FONTE_IDENTIDADE_INDISPONIVEL` | Lote mensal não pôde ser conferido. |
| `IDENTIDADE_AMBIGUA` | Mais de uma classe CVM corresponde ao código naquele mês; nenhuma é escolhida. |
| `IDENTIDADE_NAO_COMPROVADA` | Classe ausente ou atributos inválidos, ou código/CNPJ não estão na mesma página. |
| `CANDIDATO_REVISAO_MANUAL` | Página e identidade candidatas; ainda não há declaração de evento, escopo, natureza ou data aprovada. |

A contagem agrega **recortes solicitados**, distinguindo o número de IDs distintos.
O processamento faz cache limitado de até quatro PDFs e quatro lotes; limita
1.000 recortes, PDF a 16 MiB, 1.000 páginas e cinco milhões de caracteres extraídos.
Trata-se de operação documental local, não um serviço de OCR ou sandbox de PDF
não confiável. Não há timeout por página nem medida de latência de produção.

## Rodada de conferência com fontes oficiais em 29/12/2026

Downloads reais, URLs no padrão `https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=<ID>`:

| Documento | SHA-256 do PDF | Resultado operacional |
| --- | --- | --- |
| [1414580](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1414580) | `d857b6da5873b07c43a90f7e88e16fb00af1dc2a687959b21412e0b60c3b7770` | Citação/identidade p. 1; atraso da parcela prevista para 15/12 em teste isolado. |
| [1418843](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1418843) | `cc6d3ad77156e4996a319e963940782054eb0ab523c086bea88bc350fc77ba1f` | Citação/identidade p. 1; informação do repasse em p. 2 sem a mesma identidade literal. |
| [1419245](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1419245) | `304d4760081029415b47f8ea1b4e476ca075a3eb19c93565fd42e918be84d8fa` | Seis páginas sem texto extraível. Lacuna. |
| [1308646](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1308646) | `0ecc14f1b9724f0a58bd7fd5859a0635bdee1f1d5e9b4371cd2710900d84b73f` | Seis páginas sem texto extraível. Lacuna. |

Resultado do comando: quatro IDs e quatro recortes (três Lot, um Leal), dois
candidatos à revisão, dois PDFs ilegíveis. O CRA Lot `CRA023006BT` tem a classe
única `BRRBRACRA348`, Opea, 70ª emissão/1ª série no recorte CVM setembro. O
sumário da assembleia descreve repasse da parcela Novembro em dezembro, com
novo percentual, mas não prova caixa recebido no RURA11. A regra atual de
cadastro é deliberadamente conservadora, não transfere a identificação da
primeira página para a página da declaração. Uma futura prova multipágina deve
ter revisão explícita, fonte única e referências de ambas as páginas; não relaxar
o requisito na ausência de mecanismo versionado.

Testes realizados: compilação de todo backend (Java21/ECJ), dois testes JUnit
do manifesto (fontes oficiais + casos negativos sintéticos) aprovados, sem
skips, em 2,75 s; um teste adicional de integração (CLI, PDF real, CVM oficial,
PG16.16 com 34 migrações Flyway até V35 e MockMvc) aprovado em 5 s, sem skips.
O teste de integração registra uma declaração de atraso na base descartável,
confirma replay idempotente e recusa repasse sem prova na mesma página, PDF
sem texto e lastro inventado. A consulta por ativo não atribui nenhuma posição
de fundo; o filtro PAGAMENTO mantém lacuna (não afirma que nenhum pagamento
ocorreu). Nenhum documento foi cadastrado em produção.

Reproduzir com `FUNDO_FIXTURE_EVENTOS_OFICIAIS_DIR` e
`FUNDO_FIXTURE_CVM_CRA_DIR` (ZIPs CRI/CRA oficiais), e PG descartável conforme
`FUNDO_PG_TEST_URL`. Os testes oficiais só são habilitados quando essas fixtures
são fornecidas; teste sintético também roda sem elas. PDFs, ZIPs e manifesto
bruto de execução não devem entrar no Git. O manifesto local mantém as lacunas
do universo de coleta, não adiciona automaticamente lacunas de associação à API
pública. Nenhum resultado desta rodada constitui recomendação de investimento,
calote estimado ou saldo atual.
