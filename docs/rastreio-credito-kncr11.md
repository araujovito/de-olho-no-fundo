# Rastreio documental de crédito: KNCR11

Primeira fatia da investigação "o que estou comprando?". A ficha do KNCR11 (CNPJ da classe 16.706.958/0001-32) dá acesso a `/fundos-papel/KNCR11/rastreio`. A pesquisa seleciona o código exato do título. Não consulta por nome nem agrega os dois títulos. O resultado é um acervo editorial histórico, separado do informe trimestral importado, não uma conciliação ou nova API de eventos.

## Evidências

- [Demonstrações financeiras auditadas de 30/06/2026, p. 15](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1329253#page=15): tabela em milhares de reais. Linha 1, 26B4409996: Opea, JHSF Malls II, R$425.261 mil. Linha 2, 19E0322333: True, JHSF Malls, R$323.241 mil.
- [Notas explicativas, p. 19](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1329253#page=19): nota 1 identifica 584ª emissão/série única da Opea e JHSF Malls S.A. como devedora; nota 2 identifica a 1ª emissão/181ª série da True e cita JHSF Malls como devedora. A segunda nota não prova identidade jurídica completa atual nem a data de sucessão.
- [Relatório gerencial de setembro/2026, p. 7](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1345792#page=7): 26B4409996 R$423,8 milhões marcados a mercado e 3,9% da carteira; 19E0322333 R$315,5 milhões e 2,9%. Ambas linhas indicam Opea. [Página 1](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1345792#page=1) ressalva aquisição de algumas operações nos dois primeiros dias úteis de outubro. O percentual é o da carteira conforme a fonte; não é recalculado sobre PL. Não afirmar data exata de 30/09, variação transacional ou perda.
- [Relatório gerencial de novembro/2026, p. 7](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1407672#page=7): 26B4409996 R$417,0 milhões e 3,3% da carteira; 19E0322333 R$310,0 milhões e 2,4%. Opea nas duas linhas. Não atribuir variação à assembleia, perda ou caixa.
- [Opea](https://app.opea.com.br/pt/emissoes/26B4409996) e [Vórtx](https://www.vortx.com.br/investidor/dcm/operacao?id=97009): registros específicos da 584ª emissão/única, IF 26B4409996, ISIN BRRBRACIR218. Identidade confirmada na fonte de emissão; não equivale a saldo atual da carteira.
- Conferência documental em 30/12/2026; nenhuma revisão posterior é presumida. As fontes primárias são vinculadas, não redistribuídas.

- [Opea](https://app.opea.com.br/pt/emissoes/26B4409996), botão Ata da Assembleia de 25/11/2026, arquivo `CRI.584.CIA.1 AEI 20261125_Ocultado.pdf`, SHA-256 `b1eef5ddca9fbd27f8854d701b08ebc3f16341f3cba6bf4f2457b57774eae0ef`. Pp. 2–4, itens 5(i), 7(i–ii), 8.2: titulares aprovaram liberar parcialmente recebíveis dados em garantia compartilhada. O objeto é a fração da devedora de uma parcela mensal total de R$800 mil ligada à amortização de melhoria de loja. Eficácia condicionada à aprovação das séries 181–183 da 1ª emissão e assinatura dos instrumentos. O agente fiduciário ressalvou possível redução de garantias e insuficiência em vencimento antecipado, sem quantificação do risco naquela data. Não verificamos a implementação, o atendimento das condições nem inadimplência.

O caso 19E0322333 guarda a divergência histórica entre True (junho) e Opea (setembro). A ata de novembro registra a Opea como sucessora legal da True por incorporação de acervo cindido referente às séries 181–183 da 1ª emissão; a nota 2 de junho associa este título à série 181. A data exata da sucessão não foi confirmada. A ata refere-se à decisão da 584ª emissão e não comprova que a série 181 tenha aprovado a condição. Emissor não é devedor; o nome citado não autoriza soma por sociedade ou grupo. A ficha contém radar e comunicados importados, consultados em separado; ausência de registro no acervo não significa ausência de evento, pagamento ou atraso.

## Próxima etapa

Ampliar o acervo e fazer resolução de identidade por datas e documentos específicos. Só conciliar valor e eventos com a posição do informe trimestral quando identificadores, período, proveniência e conteúdo forem confirmados. Nunca usar esse exemplo para preencher automaticamente valores do CDA ou lacunas do radar.

## Testes

`frontend/rastreio-papel.test.mjs` verifica escopo exato do fundo e do código, fontes, datas, ausência de união por nome, sucessão e decisão condicionada. O script `frontend/scripts/papel-rastreio-navegador.mjs`, contra o build servido com API de amostras local, verifica os dois casos, consulta não encontrada, fundo fora do escopo, navegação e largura desktop/mobile. As suítes axe e leitura incluem os dois casos; não houve afrouxamento de verificações.
