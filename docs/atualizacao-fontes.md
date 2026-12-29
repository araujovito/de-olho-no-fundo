# Atualização pública das fontes

A página `/atualizacao-fontes` está vinculada ao cabeçalho do catálogo `/fundos-papel`. A consulta ao backend ocorre somente na nova página, uma vez por visita, sem cache; nenhuma chamada extra foi adicionada ao catálogo, às fichas ou à navegação compartilhada.

Ela distingue data de referência original, instante de coleta (horário de São Paulo) e competência-alvo operacional. A API pode marcar uma fonte contestada também como defasada; esse estado não é apagado. Ausência, ausência de posições, data futura, contestação, defasagem e competência na meta são apresentados em texto, sem semáforo de crédito. A cobertura integral permanece não verificada, e eventos e dividendos gerenciais permanecem não medidos. Datas não disponíveis não viram zeros ou valores calculados.

O validador rejeita a resposta inteira se houver fonte trocada, ticker duplicado/fora do escopo, ausência de fundo conhecido, estado não reconhecido, competência-alvo inconsistente com a configuração, data/instante inválidos, flags que contradizem a precedência do backend ou situação global incompatível. Aceita novos tickers bem formados e fora da lista de exclusões desde que o catálogo conhecido permaneça presente. A resposta de erro, ausência de API ou contrato inválido resulta em aviso sem dados estimados. Campos adicionais do servidor não são renderizados.

Não se mede prazo legal, risco de crédito, cobertura integral da CVM, disponibilidade técnica nem frequência de atualização externa; a página apenas representa metadados dos recortes locais. Ver [Operação de leitura](operacao-prontidao.md) para as metas e limites do backend.

## Validação local

```sh
cd frontend
npm test
npm run build
CHROME_PATH=/caminho/do/chromium node scripts/qualidade-fontes-navegador.mjs
```

O teste de navegador inicia o frontend Next buildado e uma API **sintética**, ambos em loopback, com portas livres; exercita a navegação a partir do catálogo (nenhuma consulta extra no catálogo, uma na página), os seis estados, resposta vazia, meta cumprida, 503 e JSON semanticamente inválido, viewport 1366 e 375 px sem transbordamento e análise axe. Não depende de fontes externas e não pode escrever dados financeiros.

Em 29/12/2026, o validador também aceitou o JSON real emitido pelo backend com os 22 ZIPs oficiais e CRI/CRA importados na amostra integrada: nove fundos, situação `ATENCAO`, recortes CRI e CRA `DEFASADO`. O payload real não é versionado neste repositório. Isso valida o contrato da amostra e não garante cobertura de publicações externas futuras.
