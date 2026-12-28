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

## Série longa: informes do período FII

Fontes, baixadas em 05/12/2026 (um ZIP por ano, sem paralelismo; os ZIPs não entram no Git):

- [`FII/DOC/INF_MENSAL`](https://dados.cvm.gov.br/dataset/fii-doc-inf_mensal), `inf_mensal_fii_AAAA.zip`: o CSV `geral`
  traz versão, entrega, nome e ISIN; o `complemento` traz PL, cota patrimonial, cotistas, cotas emitidas e valor do ativo.
  Uma competência só é aceita com as duas linhas (mesma data e versão).
- [`FII/DOC/INF_TRIMESTRAL`](https://dados.cvm.gov.br/dataset/fii-doc-inf_trimestral), `inf_trimestral_fii_AAAA.zip`:
  `geral` (versão e entrega) e `ativo` (tipo, emissor, CNPJ do emissor, emissão, série, quantidade e valor, na ordem do arquivo).
- [`FIAGRO/DOC/INF_MENSAL`](https://dados.cvm.gov.br/dataset/fiagro-doc-inf_mensal), já importado na Fase 1.

| Fonte | RURA11 presente | Observações |
|---|---|---|
| FII mensal | fev/2022 a mai/2025 (40 meses, todos versão 1) | Nada em 2021 nem em 2026. Primeiro mês: PL R$ 600.311.737,55, cota 10,0052775023542, 5.097 cotistas, 59.999.509 cotas. |
| FII trimestral | 31/03/2022 a 31/03/2025 (13 informes) | 31/03/2022 foi entregue sem nenhum ativo listado (fica com zero posições, não "carteira vazia"). Depois: 17, 34, 49, 53, 60, 68, 94, 96, 96, 80, 83 e 84 ativos. Datas são o último dia útil (29/09/2023, 29/12/2023, 28/03/2024, 28/06/2024). |
| Fiagro mensal | jun/2025 a out/2026 (17 meses) | O ZIP de 05/2025 existe, mas só com 3 fundos, sem o RURA11; o de 04/2025 responde 404. jan a mai/2026 estão na versão 2, entregue em 25/06/2026. |

**Abril/2025 não é lacuna:** está no informe mensal FII (PL R$ 1.635.392.258,51, cota 10,2148486820781, 86.703 cotistas,
entregue em 12/05/2025). Mai/2025 também veio como FII (entregue em 09/06/2025); a troca de regime nos dados abertos é entre
mai e jun/2025, não entre abr e mai como o roteiro supunha. A série de fev/2022 a out/2026 tem 57 meses e nenhuma lacuna.

O que os arquivos ensinaram:

- **O arquivo anual só guarda a última versão.** Em 31/12/2023 o trimestral está na versão 4 (entregue em 24/10/2024) e em
  28/03/2024 na versão 2; as versões anteriores não estão nos dados abertos. O importador guarda o que encontrar e não
  apaga o que já tinha.
- **A CVM regera os ZIPs anuais** (os de 2025 têm CSVs datados de 28/11/2026). O SHA-256 do ZIP muda sem o dado mudar; por
  isso a reimportação compara valores (e, no trimestral, um resumo dos ativos), não o hash do ZIP.
- **Cota declarada igual ao PL** no Fiagro de jun, jul e ago/2025 (ex.: jun/2025, cota e PL ambos 1638848963.18). PL ÷ cotas
  dá 10,2364. A série mostra o valor da fonte, marca `cotaCoerente: false` e põe a conta ao lado; não corrige. A tolerância
  é 0,1% (o Fiagro publica a cota com duas casas).
- **Cota do FII com 13 casas** (10.1300449728425): guardada como veio, em `numeric(30,16)`.
- **CNPJ do emissor perde o zero à esquerda** em 309 das 814 linhas do RURA11 (Virgo `8769451000108`, Opea `2773542000122`,
  Caixa `360305000104`). Guarda-se o texto como veio e, à parte, os 14 dígitos recompostos só quando os dígitos verificadores
  conferem; nas 814 linhas todos conferiram.
- **Valor com resíduo de ponto flutuante:** um swap de 30/06/2023 vale `61161.420000003`. Guardado como veio, sem arredondar.
- Emissor do informe trimestral é quem emitiu o título (a securitizadora, no CRA). O informe não traz devedor.

## Companhias abertas (Fase 9)

O que os arquivos de `CIA_ABERTA` ensinaram está em [companhias.md](companhias.md#exceções-encontradas-nos-arquivos). Em
resumo: aspas soltas dentro do campo (o leitor com aspas dos fundos recusaria o arquivo), demonstração consolidada
entregue zerada, bloco de contas repetido no mesmo CSV, plano antigo de banco sem "Caixa e Equivalentes de Caixa",
índice com todas as versões e demonstrações só com a última, e duas linhas no índice para a mesma versão.

## Fundos.NET | condições de uso registradas em 04/12/2026 (Fase 2)

A CDA e o Relatório Gerencial do RURA11 só existem no [Fundos.NET](https://fnet.bmfbovespa.com.br/), o sistema da B3 em que administradores entregam os documentos de fundos à CVM. O que foi verificado antes de automatizar:

- **Não há termo de uso próprio** na página pública do sistema, e `robots.txt` responde 404. Os [termos do site institucional da B3](https://www.b3.com.br/pt_br/termos-de-uso-e-protecao-de-dados/termos-de-uso) dizem que o conteúdo pertence à B3 ou a terceiros que cederam o direito de uso; eles tratam do site institucional, não do Fundos.NET.
- **Os documentos são do administrador do fundo**, entregues por obrigação regulatória (Resolução CVM 175). O [manual do sistema](https://www.b3.com.br/data/files/CD/E1/F3/6B/D0CA2810F9BC5928AC094EA8/Manual%20do%20Sistema%20FundosNet%20-%2008.2022-a.pdf) descreve categorias, tipos e formatos (XML para estruturados, PDF para os demais).
- **As rotas usadas não são API documentada:** `publico/pesquisarGerenciadorDocumentosDados` (lista, JSON) e `publico/downloadDocumento?id=` (arquivo). Podem mudar sem aviso.

Decisões que decorrem disso:

1. **Não redistribuir o arquivo original.** O arquivo baixado fica só no PostgreSQL local (`documento_fundosnet.arquivo`, fora do Git) e no banco do servidor; o site mostra dado derivado e aponta para o documento no Fundos.NET. Guardar no banco, e não em `data/raw/`, mantém arquivo, hash e metadados na mesma transação e deixa o backup do banco cobrir tudo.
2. **Ritmo de pessoa, não de robô:** uma requisição por vez, intervalo mínimo entre chamadas (1,5 s), repetição com espera crescente (2 s, 4 s, 8 s; até 4 tentativas), e nunca baixar de novo um id já guardado. Se um id voltar com outro conteúdo, o original fica e o novo é registrado à parte. A listagem usa páginas de 100: em 04/12/2026, `l=400` devolveu HTTP 200 com corpo vazio.
3. **Identificação genérica:** o cliente HTTP se identifica pelo nome do projeto, sem nome ou e-mail pessoal.
4. **Falha alta:** mudança no formato da lista ou do arquivo interrompe a importação daquele documento e registra o motivo; nunca vira carteira vazia.
5. **Reavaliar antes de publicar** (Fase 7): se a B3 publicar condições específicas para o Fundos.NET, elas prevalecem sobre estas decisões.

### Documentos de securitizadora e de CRA (conferido em 07/12/2026)

A mesma listagem serve aos alertas por código ([alertas.md](alertas.md)), com outros parâmetros. O CNPJ de uma
securitizadora só lista com `paginaCertificados=true`, e devolve os documentos da companhia (atas, demonstrações). Os
documentos de cada CRA (informe mensal, fato relevante, assembleias) ficam sob o id interno da emissão:
`idFundo=<id>&paginaCertificados=true`. O CRA022007KK é o id 9082 (ISIN BRRBRACRA2J8). O ritmo, a identificação e a
regra de não redistribuir valem iguais; dos documentos verificados fica no banco só o texto extraído, e a página mostra
um trecho curto com o link.

### O que cada documento traz (conferido em dez/2025, mar, jun e set/2026)

| Documento | Formato | Traz | Não traz |
|---|---|---|---|
| Composição da Carteira (CDA) | XML `urn:cda`, trimestral | Cada CRA com CNPJ e nome da **securitizadora**, vencimento, indexador, taxa e valor; cotas de outros fundos por CNPJ; títulos públicos | Devedor do CRA |
| Relatório Gerencial | PDF, mensal | Tabela por **devedor**: setor, região, garantia, tipo, indexador, taxa, R$ mi e %PL; TOTAL igual ao PL | CNPJ de qualquer parte |

### O que a leitura das quatro CDAs mostrou (QA, 05/12/2026)

Achados que mudam a Fase 3 (conciliação):

- **Nome não é chave.** A CDA de set/2026 saiu de outro gerador e perdeu os acentos na origem: "SECURITIZAÇÃO" vira "SECURITIZA  O", "Dólar" vira "D lar". E o mesmo CNPJ aparece com dois nomes no mesmo documento (08769451000108 como VIRGO e como RIZA). Qualquer ligação entre trimestres ou entre fontes usa CNPJ, nunca o nome.
- **CNPJ do fundo investido também não é chave sozinho.** Em set/2026 dois fundos aparecem em duas linhas de COTAS cada (61080311000100 e 62871390000122), sem nada que distinga as linhas além de quantidade e valor. A chave de uma posição é documento + ordem; o relatório da gestora abre essas cotas em tranches, e é aí que a conciliação por soma de linhas entra.
- **"OUT" é ambíguo.** O indexador OUT aparece tanto em "100% + spread" quanto em "104,5% / 106,5% + 0". O leitor guarda o código bruto; o significado é trabalho da conciliação.
- **Emissor nem sempre é securitizadora.** Um título de crédito tem uma DTVM como emissor.
- **A diferença de R$ 17,3 mi entre saldo e PL em jun/2026 está no documento**, não na leitura: duas leituras independentes (Java e Python) chegam ao mesmo número.
- **Tipo de título (`COD_TP_ATIV`): Tabela C do padrão XML da CDA 3.0 da CVM.** O padrão foi localizado em 06/12/2026
  em [PadraoXMLCDANetV3](https://cvmweb.cvm.gov.br/SWB/Sistemas/SCW/PadroesXML/PadraoXMLCDANetV3.aspx) (sem data de
  atualização; as CDAs do RURA11 declaram `VERSAO` 3.0). A Tabela C está em `carteira.cda.TipoDeAtivo`, com as 88 linhas
  da página; a página chega com os acentos corrompidos, e os nomes têm a grafia restaurada. Conferência com os dados:
  em set/2026 o bloco `TIT_AGRO_CRED_PRIV` do RURA11 tem 45 posições com código 36 (CRA) e uma com 31 (CPR), como o
  CSV aberto da CVM. Código fora da tabela aparece como "código N", sem palpite. A Tabela B do mesmo padrão diz quais
  tipos de ativo cada tipo de aplicação admite (195, títulos do agronegócio: 31 a 37; 196, crédito privado: 15, 38,
  39 e 75; 193, debêntures: 6, 7, 79 e 80).
- **O XSD oficial da CDA não foi localizado.** (O padrão 3.0 acima foi achado depois; conferir os códigos de aplicação
  observados contra ele é pendência própria.) Os códigos de aplicação (`COD_TP_APLIC`) valem pelo que foi observado; em `TIT_PUB` os códigos 75 e 147 não são interpretados. Se 147 fosse operação compromissada, o vencimento gravado seria o do lastro (R$ 354,7 mi em jun/2026). Fica como pendência antes de qualquer cálculo por prazo.

### Relatório Gerencial: o que o layout ensinou

- A nota de rodapé é impressa **por cima** da tabela, na mesma altura de linhas dela e no mesmo tamanho de fonte (6 pt em set/2026). Ela é reconhecida por começar com marcador sobrescrito (¹ ²); nas células o marcador vem sempre no fim (`USD+¹`, `% CDI ²`). A cor também separa (nota cinza, tabela escura), mas foi preterida por ser mais frágil.
- Em dez/2025 o cabeçalho não tem a coluna "Taxa", e a garantia longa da Packem está em fonte menor na mesma linha. Por isso as colunas da direita são reconhecidas pelo formato do valor e as centralizadas pelo centro da célula inteira.
- Os cinco relatórios conferidos (dez/2025 a out/2026) fecham: soma das linhas dentro do arredondamento do TOTAL, e TOTAL igual ao PL da CDA nos quatro trimestres.

## Condições de reutilização e atribuição (Fase 7, consultadas em 05/12/2026)

Registro feito antes de publicar, como pede o roteiro. Não é parecer jurídico: é o que cada fonte declara, o que o
projeto faz com ela e o que fica em aberto.

| Fonte | O que a fonte declara | Uso no projeto | Atribuição |
|---|---|---|---|
| CVM, [Portal de Dados Abertos](https://dados.cvm.gov.br/): [`FIAGRO/DOC/INF_MENSAL`](https://dados.cvm.gov.br/dataset/fiagro-doc-inf_mensal), [`FII/DOC/INF_MENSAL`](https://dados.cvm.gov.br/dataset/fii-doc-inf_mensal), [`FII/DOC/INF_TRIMESTRAL`](https://dados.cvm.gov.br/dataset/fii-doc-inf_trimestral), [`FI/DOC/CDA`](https://dados.cvm.gov.br/dataset/fi-doc-cda) | Cada conjunto declara a licença "Licença Aberta para Bases de Dados (ODbL) do Open Data Commons" ([texto da ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/), [resumo](https://opendatacommons.org/licenses/odbl/summary/)). Autor dos conjuntos de Fiagro e FII: SSE (Superintendência de Supervisão de Securitização). | Série de PL, cota e cotistas e a carteira do período FII, gravadas com URL do ZIP, versão, data de entrega e SHA-256. Os ZIPs não vão para o Git. | A ODbL exige atribuição em todo uso público do banco ou de obra produzida a partir dele, e manter a indicação da licença. Texto sugerido para a página e o README: "Contém dados do Portal de Dados Abertos da CVM, disponibilizados sob a Open Database License (ODbL) 1.0", com os dois links. |
| CVM, Portal de Dados Abertos: [`CIA_ABERTA/CAD`](https://dados.cvm.gov.br/dataset/cia_aberta-cad) e [`CIA_ABERTA/DOC/DFP`](https://dados.cvm.gov.br/dataset/cia_aberta-doc-dfp) (consultados em 06/12/2026) | Os dois declaram "Licença Aberta para Bases de Dados (ODbL) do Open Data Commons". Autor: SEP (Superintendência de Relações com Empresas). | Universo de companhias e camada larga anual, gravados com URL, CSV, linha, versão, data de entrega e SHA-256 ([companhias.md](companhias.md)). Os arquivos não vão para o Git; o recorte dos testes vai, com atribuição no README dele. | A mesma da linha acima. |
| [Fundos.NET](https://fnet.bmfbovespa.com.br/) (B3): CDA em XML e Relatório Gerencial em PDF do RURA11 | A página pública do sistema não mostra termo de uso, licença nem aviso de direitos (reconferido em 05/12/2026 na [busca de documentos](https://fnet.bmfbovespa.com.br/fnet/publico/abrirGerenciadorDocumentosCVM)). Os [termos do site institucional da B3](https://www.b3.com.br/pt_br/termos-de-uso-e-protecao-de-dados/termos-de-uso) cobrem "o website institucional da B3", permitem uso "exclusivamente pessoal" e vedam reprodução, publicação e distribuição sem autorização; não tratam de citação de fonte. Os documentos são do administrador e da gestora do fundo, entregues por obrigação regulatória. | Coleta no ritmo descrito acima; o arquivo original fica só no banco (local e da instância), nunca no Git nem servido pelo site. O site mostra números derivados (pares, divergências, %PL) e aponta para o documento no Fundos.NET pelo id. | Cada número leva o nome do documento, a competência, o id no Fundos.NET e o link para ele, e a autoria (administrador ou gestora) que consta no documento. |
| B3, [COTAHIST](https://www.b3.com.br/pt_br/market-data-e-indices/servicos-de-dados/market-data/historico/mercado-a-vista/cotacoes-historicas/) | Os termos da B3 vedam a redistribuição de dados de mercado sem consentimento prévio e expresso. | Não usado: licença verificada na Fase 6, não permite publicar (seção seguinte e [`decisoes.md`](decisoes.md)). | Não se aplica. |

O que fica para o dono decidir antes de publicar:

1. **Compartilhamento pela mesma licença (ODbL).** Se uma versão adaptada do banco (a série longa, por exemplo) for
   usada publicamente, a ODbL pede que essa base adaptada seja oferecida sob a ODbL. Hoje a API não é publicada (só a
   página fala com ela, pela rede interna); a página mostra uma obra produzida a partir dos dados, que pede atribuição.
   Opções: manter assim, com a atribuição; ou oferecer a base derivada da CVM para download sob a ODbL junto do site.
2. **Fundos.NET.** Sem termo próprio, a leitura acima (dado derivado com link para o original, sem servir o arquivo)
   é a mais restrita das possíveis e é a que o código segue. Se a B3 publicar condições para o Fundos.NET, elas
   prevalecem (decisão 5 da seção anterior).
3. **A atribuição precisa aparecer na página** (rodapé ou seção "Fontes e método"), não só no README.

## Preços internacionais de commodities | licença consultada em 06/12/2026 (painel de risco)

O painel `/risco` cita poucos valores da Pink Sheet (Commodity Markets Outlook, Banco Mundial): ureia, DAP e Brent, com a página do PDF. O catálogo de dados do Banco Mundial declara **Creative Commons Attribution 4.0** para os conjuntos de preços de commodities ([Commodity Prices – History and Projections](https://datacatalog.worldbank.org/search/dataset/0038238/commodity-prices-history-and-projections), consultado em 06/12/2026; o espelho do conjunto "Commodity Markets" também lista cc-by). O PDF mensal da Pink Sheet não traz aviso de licença próprio; vale a do conjunto. A CC BY exige atribuição e a indicação da licença: a página escreve "Banco Mundial, licença CC BY 4.0" ao lado do link do documento. Nenhum arquivo do Banco Mundial é guardado no repositório.

## Fatores externos | licenças conferidas em 07/12/2026

Séries importadas por `./scripts/importar-fatores.sh` ([fatores-externos.md](fatores-externos.md)). Cada documento
guardado leva a licença na tabela `fator_documento`, e a API a devolve com cada ponto. Não é parecer jurídico: é o que
cada fonte declara e o que o projeto faz com ela.

| Fonte | O que a fonte declara | Uso no projeto | Atribuição |
|---|---|---|---|
| NOAA Climate Prediction Center: `oni.ascii.txt`, `RONI.ascii.txt`, página "Official NOAA CPC ENSO Probabilities" | O [aviso do National Weather Service](https://www.weather.gov/disclaimer) declara a informação das páginas do NWS em domínio público, de uso livre para qualquer fim lícito, desde que não se reivindique autoria, não se sugira endosso da NOAA/NWS e não se apresente conteúdo modificado como material oficial. | Anomalia e probabilidades como publicadas; a condição (El Niño/Neutro/La Niña) é calculada aqui pelo limiar oficial e identificada como tal. | "Fonte: NOAA Climate Prediction Center", com o link do arquivo. |
| Banco Mundial, `CMO-Historical-Data-Monthly.xlsx` (Pink Sheet) | CC BY 4.0, a licença do conjunto (seção anterior). | Oito preços mensais, unidade e especificação como impressas; o arquivo não vai para o Git (o recorte dos testes vai, com atribuição). | "Banco Mundial, Commodity Price Data (The Pink Sheet), CC BY 4.0", com o link. |
| ANP, Série Histórica de Preços de Combustíveis | A página publica os CSVs como "dados abertos". O rodapé do portal gov.br declara CC BY-ND 3.0 para "todo o conteúdo deste site"; os dados abertos do Executivo federal seguem o [Decreto 8.777/2016](https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2016/decreto/d8777.htm), que os define como de "livre utilização, consumo ou cruzamento, limitando-se a creditar a autoria ou a fonte" (art. 2º, III). A ficha do conjunto no dados.gov.br não foi lida: a API exige login (401). | Média mensal por UF calculada aqui a partir das coletas (é uma derivação), com o número de coletas e o link de cada arquivo. Lida sob o Decreto, que é a regra específica dos dados abertos. | "Fonte: ANP, Série Histórica de Preços de Combustíveis; média calculada pelo projeto". |
| Conab, Portal de Informações Agropecuárias, `LevantamentoGraos.txt` | A [página de dados abertos da Conab](https://www.gov.br/conab/pt-br/acesso-a-informacao/dados-abertos) informa que a Conab "não está no escopo" do Decreto 8.777/2016. A única licença declarada é a do rodapé do site: CC BY-ND 3.0 (atribuição, sem derivações). O Portal de Informações não mostra termo próprio (o link "termo de uso" leva à página inicial). | Valores como impressos, sem conta (área, produção, produtividade), só o levantamento mais recente de cada ano. A seleção de linhas e o recorte por UF/cultura não alteram nenhum número. O calendário de plantio, só em PDF, **não** foi transcrito: seria uma derivação. | "Fonte: Conab, Acompanhamento da Safra Brasileira de Grãos, CC BY-ND 3.0", com o link. |

Ficam para o dono decidir antes de publicar a página que use estas séries:

1. **Conab e CC BY-ND.** A leitura acima (valores como impressos, sem conta) é a mais restrita das possíveis. Se a
   página quiser somar UFs, calcular variação entre safras ou cruzar com a carteira num número novo, isso é derivação:
   pedir autorização à Conab ou deixar a conta para o leitor.
2. **ANP.** Se a ficha do dados.gov.br declarar outra licença, ela prevalece sobre a leitura pelo Decreto.
3. **Fontes descartadas.** A B3 veda a redistribuição de preços (seção seguinte); o Cepea (preços agrícolas no Brasil)
   ficou de fora pelo mesmo critério, sem conferência própria da licença. O INMET não
   publica o ENSO em formato de dados (lacuna em [fatores-externos.md](fatores-externos.md#lacunas)).

## Dossiê de devedores | fontes conferidas em 07/12/2026

[matriz-exposicao.md](matriz-exposicao.md). Os eventos de crédito vêm de documentos do Fundos.NET (Informes Mensais de
CRA/CRI, fatos relevantes, comunicados e atas das securitizadoras; cartas e DF do RURA11), sob as condições registradas
na seção do Fundos.NET acima: trecho literal, id do documento e link, sem reproduzir o documento inteiro. A ligação
entre região e fase do ENSO (regra E1) cita a página [El Niño Agro, do Ministério da Agricultura e
Pecuária](https://www.gov.br/agricultura/pt-br/campanhas/el-nino-agro), lida em 07/12/2026: "Sul (RS, SC, PR) –
excesso de chuvas", "Norte e Nordeste – estiagem e risco de incêndios", "Centro-Oeste – gestão de janela e estresse
térmico", "Sudeste – padrão variável". A página não traz data própria (cita um anúncio de 29/07/2026 e o relatório
final de um grupo de trabalho de 24/09/2026); o rodapé do gov.br declara CC BY-ND 3.0, e o projeto só cita as frases,
sem derivar números delas. Os valores da Conab entram no dossiê como impressos, sem conta (item 1 acima).

## Preço de bolsa | licença consultada em 05/12/2026 (Fase 6)

Pergunta: o fechamento diário das cotas (RURA11 e outros Fiagros) pode ser republicado num site público e gratuito?

| Fonte oficial | O que diz (citação curta) |
|---|---|
| [Cotações históricas (COTAHIST)](https://www.b3.com.br/pt_br/market-data-e-indices/servicos-de-dados/market-data/historico/mercado-a-vista/cotacoes-historicas/) | "Os dados e informações disponibilizados nesta página são de propriedade exclusiva da B3" e destinam-se "estritamente à consulta informativa"; "é expressamente vedada a coleta automatizada, inclusive por meio de ferramentas de inteligência artificial", "para quaisquer finalidades, comerciais ou não". |
| [Termos e condições de uso do site da B3](https://www.b3.com.br/pt_br/termos-de-uso-e-protecao-de-dados/termos-de-uso/) | "Não é permitida a reprodução, modificação, transmissão, comercialização, locação, publicação, distribuição" do conteúdo sem consentimento por escrito; uso dos dados do site para "uso exclusivamente pessoal"; sobre a difusão de dados de mercado, "É vedada a distribuição, redistribuição, transferência, transmissão, retransmissão, licença" sem consentimento expresso, "em instrumento contratual próprio". |
| [FAQ de distribuidores de Market Data](https://b3.com.br/en_us/market-data-and-indices/data-services/market-data/distributors/faq/) | "End-of-day and historical data from D-1 obtained through the B3 MARKET DATA Platforms may be distributed free of charge by distributors or redistributors without the need for prior authorization from B3." A mesma página cobra taxa fixa para dado com atraso em "open environments such as websites". |

Leitura: a permissão gratuita do FAQ é para distribuidores e redistribuidores, sobre dados recebidos pelas plataformas de Market Data. O COTAHIST é baixado do site institucional, cujos termos limitam o uso ao pessoal e vedam publicação. Para este projeto (site público, sem contrato com a B3), **não há permissão clara; a decisão é não publicar preço** ([`decisoes.md`](decisoes.md)). Isso confirma o que ficou registrado no projeto B3 Quant. A tabela da seção 5 do roteiro passa de "licença a verificar" para "não usar".

### Acentos ausentes na CDA de set/2026 (documento 1348746)

Conferido em 05/12/2026 nos bytes do arquivo baixado do Fundos.NET: a CDA de 09/2026 do RURA11 declara
`encoding="Windows-1252"`, mas os nomes chegam sem as letras acentuadas. "VIRGO COMPANHIA DE SECURITIZAÇÃO"
vem como `SECURITIZA` + dois espaços + `O`, e o arquivo inteiro não tem nenhum "Ç". As CDAs de 12/2025, 03/2026 e
06/2026 trazem `0xC7 0xC3` ("ÇÃ") no mesmo nome e são lidas corretamente. O defeito está no arquivo entregue, não na
leitura; a página mostra o nome como veio, pela regra de não corrigir a fonte.

### Auditoria manual de links das fichas e da agenda

`cd frontend && node scripts/verificar-fontes.mjs > relatorio-fontes.json`
verifica um recorte das fontes públicas do painel, da agenda e documentos
de referência de companhias. Não roda automaticamente na CI nem altera fontes
ou dados. A checagem de transporte não valida identidade, versão, conteúdo ou
a página do PDF. O fragmento `#page=11` não é enviado ao servidor.

- HTTP 404/410 pede revisão de fonte; 403/5xx/timeout é inconclusivo, não “link quebrado”.
- [Carta de outubro, PDF direto](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1385016#page=11):
  confira a carteira na página 11 do PDF (13 páginas). O
  [visualizador](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1385016#page=11)
  é HTML e não prova que o PDF chegou à página.
- [Informe mensal estruturado, id 1379676](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1379676):
  HTML é um formato válido nesse caso.
- [CVM, consulta da DFP da Petrobras, id 155122](https://www.rad.cvm.gov.br/ENET/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=155122):
  a consulta é alternativa para conferir identidade e versão se o link direto
  de download não responder no leitor, sem substituir automaticamente a origem.

### RURA11: saldos estruturados de outubro e novembro de 2026

Os informes mensais da Intrag de [outubro, doc. 1379676](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1379676)
e [novembro, doc. 1413105](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1413105) usam o CNPJ
do fundo 42.479.593/0001-60. O comparativo mostra os itens 11.5.1 + 11.5.2 (CRA + CRI), 11.6.6 (cotas de Fiagro) e
10.2 (títulos para liquidez), em R$ milhões, com o PL do próprio informe (item 2) como denominador.
Não soma exposição indireta: as cotas investidas não identificam seus ativos de origem. As diferenças entre as posições
não provam movimentações, resultado contábil, recebimento, dinheiro livre ou base tributável. O quadro não substitui
os indicadores e eventos das cartas gerenciais.
