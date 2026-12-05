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

### Amostra conferida para o Informe Mensal

- [Dicionário oficial de classe e subclasse](https://dados.cvm.gov.br/dados/FIAGRO/DOC/INF_MENSAL/META/meta_inf_mensal_fiagro.zip).
- [ZIP de outubro de 2026](https://dados.cvm.gov.br/dados/FIAGRO/DOC/INF_MENSAL/DADOS/inf_mensal_fiagro_202610.zip) e [ficha Fundos.NET](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1379676):
  classe 42479593000160, competência 01/10/2026, entrega 12/11/2026, versão 1.
  Patrimônio 1637532924.20, cota patrimonial 10.23, cotistas 112101, cotas 160099509.
  O ZIP conferido tinha SHA-256 `e3dbbfc143caae674dfe32874f2b630b51f1b1371576e20ee2cea5209a017a5e`; a CVM pode atualizá-lo.
- O informe declara BRRURAR01M16, que o [comunicado do administrador](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=273573)
  identifica como o recibo RURA13 da primeira emissão. O mesmo aviso identifica a cota de bolsa como RURA11 / BRRURACTF004.
  O importador guarda o ISIN bruto como evidência, sem equiparar os dois instrumentos.
