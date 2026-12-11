# Homologação do piloto de crédito do Carteira Aberta

## Fluxo e salvaguardas

Da ficha do RURA11, o link **Painel de crédito: o que acompanhar** leva ao piloto com Dacalda, Copagri e Agro Norte.
Cada cartão mostra a exposição e a competência da carta, os códigos que constam no dossiê, a situação no Informe
Mensal e, em bloco separado, o último evento fora do Informe. Se o trecho não vincula um código, o cartão não o
atribui. A pergunta de acompanhamento não é prognóstico nem confirmação de pagamento.

- **Dacalda:** o anúncio da Opea permanece no dossiê. A carta de novembro do RURA11 confirma o recebimento integral no fundo em um registro separado, sem reescrever o Informe Mensal ou a posição de outubro.
- **Copagri:** separar andamento da recuperação judicial de pagamentos comprovados do CRA do fundo.
- **Agro Norte:** não imputar à série do fundo o montante reportado no nível da emissão.
- **Tempo:** data-base do evento e data de entrega quando conhecida são confrontadas com a data de revisão em Brasília.
  O mês da posição é sempre exibido ao lado do valor. A página histórica não herda os selos da branch experimental
  `design/ousado`; antes de reaproveitá-los, exigir estado por evento e corte de competência.
- **Fatores:** Pink Sheet e ENSO vêm da API, sem copiar preços em JSX. Diesel (ANP) e safra (Conab) aparecem no recorte
  que a matriz identifica. Ausências, fonte, licença e período ficam visíveis; não há previsão individual de calote.

## Verificação local com amostras

Com as dependências instaladas e em `frontend/`:

```sh
npm test
npm run build
node scripts/api-amostras.mjs 8797
# Em outro terminal, apontar o frontend para a API de amostras:
FUNDO_API_URL=http://127.0.0.1:8797 npm run start -- --port 3000
# Em outro terminal:
CHROME_PATH=/usr/bin/chromium node scripts/piloto-navegador.mjs http://127.0.0.1:3000
CHROME_PATH=/usr/bin/chromium node scripts/axe.mjs http://127.0.0.1:3000 '/,/risco,/divergencias,/devedor/dacalda,/devedor/copagri,/devedor/agronorte'
```

Os dossiês do teste usam respostas armazenadas da API; as leituras de fatores no servidor de amostras são sintéticas.
Não importar amostras em produção. O teste de navegador verifica links e presença de conteúdo, não mede compreensão
humana. No piloto real, pedir que alguém encontre a evidência do caso Dacalda em até 60 segundos no celular.

## Antes de promover para a AWS

1. Publicar a branch para revisão, sem mesclar PRs de base antiga em bloco. Conferir CI do SHA exato.
2. Em homologação com backup autorizado, seguir a [ordem V15–V20](deploy-aws.md), registrar o resultado do restore e
   testar a importação V19/V20. O inventário integral fica fora do Git. Conferir a versão do acervo e seu SHA-256; usar
   os originais autorizados, não reconstruir faltas com as amostras de frontend.
3. Validar `/api/fatores` e as três rotas `/api/devedores/{chave}` na instância de teste. A segunda carga do mesmo
   acervo não deve duplicar eventos. Rodar `piloto-navegador.mjs` contra a URL de homologação, inspecionar as três
   fichas e comparar com os documentos. HTTP 200 sem o dossiê populado não é aprovação.
4. Só após aprovação do ambiente e da carga, promover o SHA escolhido. Checar o resultado público de novo. Em caso de
   falha, não apagar o banco: usar o plano de recuperação ensaiado, preservando backup e registro do ponto que falhou.
