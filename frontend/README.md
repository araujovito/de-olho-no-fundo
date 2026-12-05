# Ficha do RURA11

Next.js / React. A ficha padrão mostra um recorte oficial fixo de setembro e outubro de 2026, rotulado como amostra. Não usa cotação inventada. A carteira é uma amostra de três posições da CDA, não uma carteira completa; nenhum devedor é atribuído sem evidência.

```sh
npm ci
npm test
npm run dev -- --port 3000
```

Abra http://127.0.0.1:3000. Para ler a base patrimonial importada no backend Spring, rode
`FUNDO_API_URL=http://127.0.0.1:8797 npm run dev -- --port 3000`.
A chamada é feita pelo servidor Next. Com a API configurada e indisponível, a tela informa o erro, sem trocar silenciosamente os dados pela amostra.
Para produção local: `npm run build && npm start -- --port 3000`.

Referências de interface: justETF (estrutura de ficha), extraETF (tabela de posições) e Börse Frankfurt (data e unidade junto ao número).
