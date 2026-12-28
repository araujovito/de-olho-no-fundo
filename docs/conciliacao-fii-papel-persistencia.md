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
