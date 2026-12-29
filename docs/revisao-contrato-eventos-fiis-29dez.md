# Revisão independente dos contratos de crédito da ficha

Base frontend `138bce359cf6090d98e87c5667b4e866976b406f`; backend comparado
`c06661afe545bef59420306c3ce4a02e890ed3a7`. A correção 76116e5 que conserva lacunas
desconhecidas e distingue eventos descartados de consulta vazia permanece intacta.

- Radar: confere CNPJ, código direto (CRI/CRA), chave positiva e registros de origem antes de aceitar vínculo,
  competência e hash do lote mensal. Não mistura CRA com CRI. Se o código veio da associação de três
  documentos, exige o snapshot revisado corrente, página/linha e registro de classe coincidentes, e o
  mesmo lote de CRI. Soma os valores somente para conferir a cobertura servida; não fabrica métricas.
  Contradições de classe/lastro são tratadas como não verificadas. Lacunas sem vínculo podem ter
  `tipoInforme=null`, como no DTO vigente.
- Eventos: verifica documento/ID, página, hashes, data e prova de identidade. Na ficha, exige que todos os
  registros/ordens/valores ligados ao evento correspondam aos lotes confirmados no radar e coincidam
  código, tipo, emissora, certificado, emissão e série. Se a prova de origem é do mesmo mês, exige também
  SHA e números de registros daquele lote. Prova histórica legítima do mesmo título conserva sua
  competência própria (não compara números de linha de arquivos diferentes). Fonte divergente continua
  sem trecho/declaração; previsão não vira ocorrência.
- Conciliação por competência: os dois mapas devem descrever as mesmas categorias, com valores e
  contagens coerentes; soma, parcela ligada e fração têm a mesma unidade. Não há fração revisada de
  denominador zero. Categorias novas coerentes continuam visíveis como desconhecidas.
- A ficha pede radar e eventos na data do informe trimestral e recusa números quando outra leitura
  retorna referência, versão, URL ou SHA diferentes. A conciliação geral confere também
  `resumo.informe.conteudoSha256` contra o hash do conteúdo do informe da ficha, nunca contra o hash
  do snapshot da conciliação. Nenhuma seção usa outra referência sem dizer o que mudou.

## Reproduções

Seis grupos adversariais falharam na base congelada e passaram com as correções.
A suíte Node completa passou 484/484 com o recorte opcional abaixo. Não foram executados Java/PG,
ingestão ou deploy nesta frente. A integração de navegador contra o backend real pertence à rodada
coordenada pelo responsável da revisão.

```sh
cd frontend
FUNDO_FIXTURE_MXRF_AUDIT=/caminho/2026-09.json node --test prova-papel.test.mjs
```

O último teste é opcional e lê o resultado local da auditoria MXRF. As três identidades e valores do
informe são os da auditoria, mas o DTO de ensaio é reduzido artificialmente a três posições e não
atribui situação de crédito (classe/lastro não verificados). O registro 38506 é colisão de código do
cadastro: Opea 174/1, candidatos 23F2356215 e 23I1696564, nenhum associado. Um comunicado por ativo
não basta para ligá-lo à posição do fundo. Os registros Riza 38594 (174/1, 24F2269312, classe 27467)
e 38488 (174/2, 24F2269311, classe 27468) são distintos; o teste troca os registros e o snapshot,
recusa a associação errada, aceita a identidade correta e preserva a resposta de eventos
legitimamente vazia. Isto não comprova pagamento, risco ou perda de nenhum título ou fundo.
