# Fontes e decisões | Fase 0

| Dado | Fonte inicial | Limite |
|---|---|---|
| Patrimônio, cotistas e valor patrimonial do RURA11 | [Informe Mensal FIAGRO, CVM](https://dados.cvm.gov.br/dataset/fiagro-doc-inf_mensal) | Dado patrimonial mensal; não preencher a série diária com valores repetidos. Validar os identificadores e o layout da competência usada. |
| Composição declarada | [CDA de fundos, CVM](https://dados.cvm.gov.br/dataset/fi-doc-cda) e [Anexo Normativo VI da Resolução CVM 175, art. 33](https://conteudo.cvm.gov.br/export/sites/cvm/legislacao/resolucoes/anexos/100/resol175consolid_Anexo06.pdf) | A obrigação do FIAGRO é trimestral, com prazo de 45 dias. O portal possui arquivos específicos para fundos estruturados. Não assumir que o Bloco 6 basta nem que ausência é exposição zero. |
| Detalhamento voluntário | [Relatório gerencial do RURA11 de outubro de 2026, publicado no Fundos.NET](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1385016#page=12) | Fonte complementar. Separar emissor/securitizadora, devedor/lastro, e investimento em cotas de outros fundos. Não somar versões ou fontes diferentes como posições independentes. |
| Preço negociado | [B3: Hub de Dados Públicos](https://www.b3.com.br/pt_br/dados/hub-de-dados-publicos/) | Planejar importação de arquivo licitamente obtido ou provedor autorizado. Sem robô no site, dado em tempo real ou precificação nesta fase. |

## Decisões de modelagem

- Manter cotação de bolsa, valor patrimonial mensal e cotas diárias em séries distintas.
- Preservar recorte de fundo/classe e fonte de cada observação. A regra exata de identificação da série será validada com o arquivo real, antes do primeiro importador.
- Guardar chaves da fonte, competência e exposição como decimais. Se emissor, devedor ou peso não forem confirmados, conservar o campo ausente.
- Antes de publicar agregações, tratar arquivos reapresentados e níveis de transparência: publicado, confidencial ou não disponível. Não inferir carteira atual a partir do período mais recente sem mostrar qual é a competência.

Para a etapa de cotação, a [série histórica COTAHIST](https://www.b3.com.br/pt_br/market-data-e-indices/servicos-de-dados/market-data/historico/mercado-a-vista/cotacoes-historicas/) deve manter preços e proventos separados: a variação de um fechamento não é retorno total.
