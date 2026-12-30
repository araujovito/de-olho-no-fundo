# Descoberta de fundos: roteiro de evolução

Objetivo: facilitar a descoberta e comparação de fundos usando fontes oficiais, com utilidade pública, sem apresentar classificação como recomendação de investimento. Referências de produto: [github-rank](https://github.com/jaywcjlove/github-rank) (listas navegáveis e atualização declarada) e [Reference](https://github.com/jaywcjlove/reference) (guias rápidos). A inspiração é de experiência, não reaproveitamento de dados ou código. A cadência deve acompanhar as fontes oficiais, sem promessa de atualização diária.

1. **Descoberta por indicadores comprovados.** O catálogo `/fundos-papel` já permite busca, ordenação e filtro; o comparador já compara até quatro fundos. Acrescentar uma classificação explícita por PL e cotistas, limitada a uma competência mensal, com universo/ausências/fontes visíveis; sem substituir o comparador ou tratar posição como qualidade.
2. **Histórico e atualizações por competência.** Reusar ingestão CVM e o histórico existente. Expandir cobertura validada por mês, manter versão/coleta, identificar fontes contestadas ou atrasadas. Não preencher lacunas por aproximação; só habilitar ranking histórico quando houver série comparável do universo.
3. **Páginas de investigação.** Fichas de fundos, posições e radar já existentes: aprofundar navegação entre fundos, CRI/CRA, eventos e devedores com resolução documentada; emissor não é necessariamente devedor. Diferenciar cobertura, evidência e risco.
4. **Guias de consulta rápida.** Complementar glossário e documentação de leitura com exemplos de PL, cotistas, liquidez, dividendos, concentração e qualidade de cobertura; links estáveis, títulos e metadados; sem promessas de retorno.
5. **Dados reutilizáveis.** Explorar CSV/JSON e API documentada de indicadores públicos, preservando fontes, competência, licença, páginas vazias e limites; sem expor informações restritas.
6. **Distribuição e uso real.** README/demo reproduzíveis, navegação mobile/teclado, convidar voluntários ao piloto já documentado e medir tarefas completadas sem ajuda e intenção de retorno (sem coletar dados financeiros pessoais).
7. **Homologação.** CI e testes de dados, acessibilidade, segurança, recuperação e observabilidade; aprovação separada antes de merge/deploy. Nenhuma alegação de prontidão apenas pela aprovação de testes locais.

## Critério da primeira entrega

O catálogo exibe os **últimos informes mensais disponíveis por fundo**, não uma consulta à série histórica. Só compara aqueles com competência selecionada e indicador válido, excluindo fonte contestada e distinguindo ausência, outro período e valor indisponível. Empates usam a mesma posição e ticker como ordenação estável. As fichas preservam fonte, versão e coleta. A classificação nunca cobre automaticamente todo o mercado.
