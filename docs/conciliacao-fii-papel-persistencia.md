# Persistência interna da conciliação de FIIs de papel

A V22 grava snapshots versionados da conciliação por código do piloto KNCR11. Não publica a conciliação,
não modifica a série histórica do RURA11 e não altera as tabelas legadas da conciliação de CDA/Fiagro.
O serviço `ConciliacoesFiiPapelGravadas.gravarKncr(dataReferencia, documentoId, agora)` é de uso interno,
sem rota HTTP, importação automática ou operação em produção nesta etapa.

## Pré-requisitos e recusa

1. Classe KNCR11 (CNPJ 16.706.958/0001-32) já cadastrada, com o informe trimestral CVM importado via
   `InformesFiiPapel`. Data deve ser o último dia de março, junho, setembro ou dezembro.
2. O relatório gerencial deve já estar armazenado em `documento_fundosnet`, com os metadados da listagem
   oficial, status AC, formato PDF, classe, competência e data de referência exata, e SHA-256 dos bytes.
   A maior versão **conhecida na base** precisa ser inequívoca; o serviço não garante a atualização da
   listagem no momento da gravação. Arquivo de origem divergente ou fonte incorreta impede a gravação.
3. A maior versão conhecida do informe é selecionada na data exata. Reconstrução dos ativos exige ordem
   contínua, registro CSV por posição (V21), código derivado consistente, total, contagem e hash de conteúdo
   iguais aos originalmente aceitos; a versão anterior não é recuperada silenciosamente se houver falhas.
4. Recalcular a conciliação com `ConciliarFiiPapel`, que valida capa, CNPJ, data, soma e estrutura do
   relatório. Verificar contabilização única de cada lote de crédito no resultado, inclusive os sem código
   e sem quantidade, e coerência dos totais e da fração ligada. Uma carteira sem posição de crédito
   validável ou relatório incompleto não gera snapshot. A ligação **por código** não certifica igualdade
   de valor ou identificação inequívoca de uma tranche.

## Versões, proveniência e publicação

- Trava transacional na linha do fundo, a mesma do importador, para serializar gravações e retificações.
- `conciliacao_fii_papel_versao` guarda CNPJ, data de referência, versão do informe, documento e versão do
  relatório, URLs de coleta e visualização, hashes, regra do motor e subtotais, além do conteúdo de auditoria
  com verificações, códigos identificados, grupos, tranches, divergências, lacunas e posição original.
- JSON canônico em texto UTF-8, para verificar o SHA-256 dos bytes persistidos, sem normalização do JSONB.
  A execução idêntica à versão vigente não cria outra versão nem altera o horário gravado; mudança de
  documento, versão ou resultado gera nova versão, preservando a anterior. A versão não equivale à versão
  das fontes. O método não aceita um resultado pronto vindo de fora.
- Vínculos de fonte por chaves estrangeiras incluem identidade, versão e hash; não admitem a associação a
  outra classe ou outro arquivo, mesmo por uma inserção SQL incorreta.
- `apto_publicacao` permanece falso e a restrição SQL da V22 não permite marcá-lo como verdadeiro.
  Snapshots com lacunas documentadas existem para auditoria, mas não são resultados públicos.
  A liberação deve ter migração explícita, revisão das fontes e contrato de leitura que indique vigência,
  cobertura e divergências. Não representar ausência de dado como ausência de risco.

## Testes

`ConciliacoesFiiPapelGravadasTest` tem teste unitário de guardas antes do banco e integração opcional em
PostgreSQL descartável via `FUNDO_PG_TEST_URL`, `FUNDO_FIXTURE_CVM_PAPEL_DIR` e `FUNDO_FIXTURE_KINEA_DIR`.
O caso real usa o ZIP trimestral CVM de 2026 e o relatório KNCR11 de setembro (Fundos.NET id 1345792,
versão 1), com metadados mínimos construídos no teste, não uma coleta automática da listagem.
A fração do valor CRI/CRA do informe ligada por código é 96,71010816025099%; duas linhas de CRI foram
agrupadas no relatório, preservadas separadamente. Casos de retificação, nova versão, referência incorreta,
classe divergente, rollback e bloqueio de publicação usam registros de teste sintéticos. O arquivo PDF e
o ZIP original não entram no Git; fontes e hashes constam em [fiis-de-papel.md](fiis-de-papel.md).

## Coleta manual do relatório gerencial KNCR11

O comando manual é desligado por padrão e exige o ticker KNCR11 e uma a doze datas de fechamento
trimestral explícitas (não assume datas nem percorre outras classes). Em ambiente **local/de teste**,
com a imagem backend atualizada:

```sh
# Guarda apenas os PDFs, sem tentar gravar conciliações.
./scripts/importar-relatorios-fii-papel.sh 2026-03-31 2026-06-30 2026-09-30

# Após importar os informes trimestrais CVM do mesmo fundo e datas:
./scripts/importar-relatorios-fii-papel.sh --conciliar 2026-03-31 2026-06-30 2026-09-30
```

O script invoca o runner Spring Boot com `--fundo.importar-relatorios-fii-papel=true`,
`--fundo.ticker=KNCR11`, uma opção `--fundo.data-referencia=AAAA-MM-DD` por trimestre e
`--fundo.conciliar-fii-papel=true` quando solicitada a conciliação. Nenhum cron/job/API é habilitado.

- Usa `ClienteFundosNet` para listagem completa por CNPJ, respeitando paginação, limite de tamanho,
  espera e retentativas já existentes. Filtra o tipo Relatório Gerencial, referência exatamente
  dd/MM/aaaa, maior versão **ativa** (AC), identidade do fundo na descrição da listagem e na capa
  (ticker, CNPJ e data patrimonial). Maior versão ativa ambígua ou ausente interrompe a coleta.
- Reconsulta e baixa somente o PDF escolhido em cada data; valida formato real, URL oficial e hash.
  Não tenta um PDF antigo se a versão vigente falhar. Mesmo hash/id só é tratado como idêntico quando
  a identidade guardada e os bytes originais conferem; conteúdo diferente para o mesmo ID vira
  divergência guardada, sem sobrescrever o original nem gravar conciliação nova. Uma situação IC/CC
  observada na listagem atual é refletida apenas no documento correspondente já guardado.
  Ausência de um ID na listagem não autoriza classificá-lo como cancelado.
- Se a opção de conciliação estiver ativa, o serviço V22 relê o informe CVM vigente na data exata
  e o PDF guardado e verificado. Se o informe estiver ausente, incoerente ou incompleto, o PDF fica
  preservado e o comando informa falha; não grava a conciliação. PDFs de datas anteriores já
  coletados e snapshots históricos continuam preservados. O gate de publicação da V22 continua fechado.

### Comprovação do piloto operacional

A listagem pública de KNCR11 por CNPJ 16.706.958/0001-32 em 28/12/2026 retornou 681 documentos,
com os seguintes gerenciais ativos na data exata (entregas no horário de Brasília):

| Trimestre | Fundos.NET | Versão/situação | Entrega |
|---|---:|---|---|
| 31/03/2026 | [1157297](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1157297) | 1 / AC | 08/04/2026 20:48 |
| 30/06/2026 | [1242367](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1242367) | 1 / AC | 08/07/2026 18:36 |
| 30/09/2026 | [1345792](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=1345792) | 1 / AC | 09/10/2026 18:46 |

`ColetarRelatoriosFiiPapelPostgresTest.entradaManualContraListagemEDownloadReaisDoFnet`
foi executado com `FUNDO_FIXTURE_FNET_LIVE=true`, conexão HTTP real do ClienteFundosNet,
paginação completa, três PDFs oficiais baixados (SHA-256 coincidentes com as amostras anteriores de
[fiis-de-papel.md](fiis-de-papel.md)), ZIP CVM trimestral e PostgreSQL 16.16 descartável:
três documentos guardados, três snapshots V22 e zero publicações. Esta integração não depende de
metadados fabricados; é opt-in para não repetir acesso à fonte pública por padrão no CI.
Testes separados usam mocks para falha de listagem/download, data e classe incorretas, documentos
inativos/cancelados, versão empatada, SHA/capa incompatíveis e falta de informe. O teste PostgreSQL
com retificação fictícia confirma reimportação idempotente, atualização da situação anterior,
preservação da divergência e isolamento de uma colisão de ID/hash com outra classe.

A V23 estende a mesma ingestão sob demanda ao KNSC11, com validação de março, junho e setembro
de 2026 ([evidência](fiis-de-papel-knsc11.md)). O JSON cru permanece não publicável. Existe um
gate separado de revisão manual e consulta sanitizada para cobertura/divergências: ver
[contrato do resumo revisado](conciliacao-fii-papel-resumo-revisado.md). Nenhuma revisão de produção
é feita automaticamente.
