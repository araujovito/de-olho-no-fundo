# Revisão independente dos contratos documentais

Escopo: frontend `3eac8ae0fb587242e6bb1440aa9ff9173ab532ac` contra backend
`73641246b5bd7837a7ba3a64b18ac611cd749621`. Revisão de lógica e DTO, não certificação
de fontes atualizadas/risco de crédito; a prova real de integração é uma frente separada.

- Radar: vínculo confirmado exige o código direto, CNPJ, emissão/série positivos coincidentes
  e registros de origem da prova. A resposta deve ter a mesma classe, referência, versão,
  URL e SHA do informe trimestral da ficha. A leitura do lote de CRI exige competência no
  primeiro dia, hash, coleta e arquivos. A soma dos lotes e a fração ligadas são conferidas,
  não recalculadas para exibição. Fração com posição negativa não é exibida. Carimbos
  incompatíveis com a declaração da classe ou com os campos do lastro são tratados como não
  verificados. Sem lote de CRI não foi medida cobertura, embora a carteira do FII seja conhecida.
- Conciliação: o resumo REVISADO precisa corresponder à versão dos dados da ficha.
  A comparação usa `resumo.informe.conteudoSha256` e `ficha.trimestral.conteudoSha256`,
  ambos hash do conteúdo do informe (não do snapshot de conciliação). Divergência de fonte
  ou referência recusa os números e explicita a possibilidade de mudança entre as consultas.
  O denominador do resumo revisado precisa ser positivo, como exige o backend.
  Revogação e os demais estados sem revisão continuam sem números.
- Testes sintéticos adversariais: sete grupos iniciais falharam com o código original; nove
  grupos aprovados na revisão (incluem renderização React). Nenhum dado sintético foi
  importado e nenhuma fonte simulada entra na página de produção.

## Ponto para próxima rodada: posições negativas

Os cálculos de composição/concentração em `frontend/app/papel-metricas.mjs` usam a soma líquida
das posições como denominador. Caso sintético reproduzido: CRI R$ 100 e swap −R$ 50; carteira
líquida R$ 50, maior posição e crédito viram 200%, swap −100%. Embora a base seja descrita
como soma, isso causa visualização de frações inválidas como peso da carteira (as barras
podem truncar ou recusar o sinal). Os nove FIIs na amostra oficial 30/09/2026 não tinham
posições negativas, portanto não é uma divergência comprovada nesses fundos. O modelo de
posição permite negativos e o radar já recusa fração com posição negativa.

Proposta: preservar os valores brutos declarados, suprimir proporções de composição,
concentração e barras de vencimento quando houver valor negativo no denominador daquele
universo, explicar a lacuna; não mudar automaticamente para soma absoluta ou PL. Adicionar
teste unitário com CRI 100 e swap −50, comprovar que a tabela mantém 100, −50 e total 50,
mas a concentração e a fração do crédito são nulas, sem barra ou percentuais enganosos.
Conferir o comparador e a ficha na mesma rodada (não alterados nesta revisão).
