# Descoberta de fundos: roteiro de evolução

Objetivo: responder “o que estou comprando?” pela descoberta das carteiras de crédito usando fontes oficiais, com utilidade pública, sem apresentar classificação como recomendação de investimento. Referências de produto: [github-rank](https://github.com/jaywcjlove/github-rank) (listas navegáveis e atualização declarada) e [Reference](https://github.com/jaywcjlove/reference) (guias rápidos). A inspiração é de experiência, não reaproveitamento de dados ou código. A cadência deve acompanhar as fontes oficiais, sem promessa de atualização diária.

1. **Descoberta por indicadores comprovados.** O catálogo `/fundos-papel` já permite busca, ordenação e filtro; o comparador já compara até quatro fundos. Acrescentar classificação explícita por exposição a CRI/CRA, parcela do crédito sem código informado e maior posição declarada, limitada à mesma data-base trimestral, com universo/ausências/fontes visíveis; sem substituir o comparador ou tratar posição como qualidade.
2. **Histórico e atualizações por competência.** Reusar ingestão CVM e o histórico existente. Expandir cobertura validada por mês, manter versão/coleta, identificar fontes contestadas ou atrasadas. Não preencher lacunas por aproximação; só habilitar ranking histórico quando houver série comparável do universo.
3. **Páginas de investigação.** Fichas de fundos, posições e radar já existentes: aprofundar navegação entre fundos, CRI/CRA, eventos e devedores com resolução documentada; emissor não é necessariamente devedor. Diferenciar cobertura, evidência e risco.
4. **Guias de consulta rápida.** Complementar glossário e documentação de leitura com exemplos de PL, cotistas, liquidez, dividendos, concentração e qualidade de cobertura; links estáveis, títulos e metadados; sem promessas de retorno.
5. **Dados reutilizáveis.** Explorar CSV/JSON e API documentada de indicadores públicos, preservando fontes, competência, licença, páginas vazias e limites; sem expor informações restritas.
6. **Distribuição e uso real.** README/demo reproduzíveis, navegação mobile/teclado, convidar voluntários ao piloto já documentado e medir tarefas completadas sem ajuda e intenção de retorno (sem coletar dados financeiros pessoais).
7. **Homologação.** CI e testes de dados, acessibilidade, segurança, recuperação e observabilidade; aprovação separada antes de merge/deploy. Nenhuma alegação de prontidão apenas pela aprovação de testes locais.

## Critério da primeira entrega

O catálogo exibe os **últimos informes trimestrais disponíveis por fundo**, não uma consulta à série histórica. Só compara aqueles com data-base selecionada e indicador válido, excluindo fonte contestada e distinguindo ausência, outro período e valor indisponível. Empates usam a mesma posição e ticker como ordenação estável. As fichas preservam fonte, versão e coleta. Percentuais de CRI/CRA e maior posição usam soma das posições; parcela sem código usa soma de CRI/CRA. Não são percentuais do PL, nem concentração por devedor. A tela mostra posição declarada, não risco, qualidade ou recomendação. A classificação nunca cobre automaticamente todo o mercado.

### Implementação inicial

- Rota `/fundos-papel/ranking`, acessível pelo catálogo, com três indicadores e link para a ficha ou arquivo da CVM. Reutiliza as fórmulas do comparador; confere identidade, data-base, versão, hash do arquivo e conteúdo e total declarado antes de calcular. A soma das posições deve reconciliar com o total declarado (tolerância de um centavo ou erro acumulado IEEE 754).
- As consultas de ficha ocorrem em lotes de quatro apenas nesta rota, até 40 fichas; se o limite for excedido, a classificação é suspensa em vez de omitir fundos arbitrariamente. A interface diz por que os demais fundos estão fora.
- Testes unitários em `frontend/ranking-papel.test.mjs`; teste de navegador em `frontend/scripts/papel-ranking-navegador.mjs`. Executar contra a API local de amostras e o build, conforme instruções no README do frontend: `CHROME_PATH=/usr/bin/chromium node scripts/papel-ranking-navegador.mjs http://127.0.0.1:3000`. A suíte axe existente inclui a nova rota.
- As amostras verificam o contrato, não a exposição atual de nenhum fundo. Antes de publicar dados em produção, homologar cobertura real das fontes oficiais.

### Primeira investigação de título

A ficha do KNCR11 passa a ter [rastreio histórico de dois títulos](rastreio-credito-kncr11.md). A primeira entrega documenta identidade, devedor citado, posição histórica e divergência de emissor, com as fontes específicas. O radar existente continua separado; não há cobertura completa, saldo atual ou evento presumido.

### Acervo reutilizável

A trilha passa a ler um [acervo editorial JSON versionado e contrato de consulta](api-evidencias-credito.md). A mesma validação atende UI e rotas GET Next locais, com falha explícita. Mantemos sem implementação a ingestão automática, revisão de fontes/retificações, migração do contrato para Java/Spring e homologação do acesso público. Não misturamos as evidências do acervo com o informe trimestral importado ou radar.
