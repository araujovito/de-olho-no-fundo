# Busca de identificação de devedores declarados

Fonte primária: [CVM, Informe Mensal de CRI](https://dados.cvm.gov.br/dataset/securit-doc-inf_mensal_cri),
licença [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/).
[Aviso dos dados derivados e arquivos abertos](../frontend/app/dados/CVM-ODbL-NOTICE.md);
a licença dos dados é separada da licença de código.
Arquivo 2026 de 5.625.225 bytes, SHA-256
46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a,
observado em 30/12/2026. O informe de novembro era parcial, não há
garantia de completude do mercado.

## Técnica de seleção
- Ler os membros inf_mensal_cri_classe_2026.csv, inf_mensal_cri_geral_2026.csv,
  inf_mensal_cri_cedente_devedor_2026.csv. Dicionário:
  [meta_inf_mensal_cri.zip](https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRI/META/meta_inf_mensal_cri.zip).
  No arquivo conferido, leitura classe Latin-1, delimitador ponto e vírgula,
  sem interpretar aspas literais (CSV QUOTE_NONE). Conferir cabeçalho,
  cardinalidade e rejeições; 50.132 linhas classe, 25.087 documentos geral,
  42.130 registros cedente/devedor. Parser CSV comum perdeu cerca de 24 mil
  linhas nesta fonte; não generalizar esta regra para outros CSV.
- Indexar classe por Código_CETIP literal e competência Data_Referencia
  (dia 01 de cada mês). Não substituir pelo mês anterior ou posterior.
  Identidade documental composta: emissora, identificador do certificado,
  referência e versão. Exigir classe/versão em geral e papel Devedor
  ligado à mesma chave. Identificador do certificado e da classe nem
  sempre são ISIN; preservar separadamente.
- Se classe não localizada: sem match. Se múltiplas candidatas ou duas
  linhas divergentes de mesma identidade: associação bloqueada, sem
  deduplicar por semelhança. Se classe única, guardar CNPJ numérico que
  passe dígito verificador apenas nas linhas do papel Devedor; não
  confundir cedente ou emissora. Não exportar CPF, nomes de pessoas
  físicas, valores do lastro, saldos do certificado ou percentuais cuja
  escala não foi confirmada. CNPJ do emissor não vira devedor.
- Preservar versão, entrega e corte. O arquivo consolidado pode conter
  retificações; atualização precisa de novo hash, preservação de snapshots
  e revisão explícita. Não misturar classe da versão 1 com devedor da 2.
- Seis arquivos JSON derivados: cada linha contém, em ordem, mês, código,
  estado, referências da posição (fundo/localizador/página/tipo),
  candidatos (emissora/identificador do certificado/versão/identificador
  classe/série/classe/emissão/entrega), lista de CNPJs válidos, quantidade
  de linhas de devedor. Retiramos percentuais brutos. A validação repete
  correspondência exata com o inventário v2 e hash da transcrição; não
  autentica novamente o documento remoto nem confirma contrato jurídico.

## Resultados
748 pares código/mês: 224 com um CNPJ válido, 16 com múltiplos,
232 classe localizada sem CNPJ válido, 274 sem correspondência, um
conflito e um registro duplicado divergente. Das 803 linhas individuais,
247 com um CNPJ válido e 19 com múltiplos, 247 sem CNPJ válido, 288 sem
correspondência e duas bloqueadas por divergência. As 81 linhas sem
lista de códigos e os dois grupos MCCI de dois códigos não são
posições individualizadas. A consulta deduplica a mesma linha dentro
do fundo/mês e não reparte valores de grupo nem soma carteiras.

23H1250138: mesma classe e mês, KNCR R$142,8 milhões e KNSC R$6,9 milhões.
O campo Devedor declara CNPJ 49.152.919/0001-90. Nome OPQ Fundo de
Investimento Imobiliário confirmado na
[DF PLT FNET 870513 p.21](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=870513#page=21),
que registra cisão efetiva em 12/01/2023. Isso prova nome/CNPJ, não a
obrigação atual. A classe está declarada pela emissora Opea, cujo CNPJ
não é usado como devedor. O 26E4046156 não tem CNPJ de devedor válido
no recorte, independentemente da etiqueta do relatório. Os dois
códigos de Pirelli e dois de JALGP continuam um único saldo por grupo.

GET /api/devedores-declarados?periodo=2026-11&codigo=23H1250138 ou
?periodo=2026-11&cnpj=49152919000190. Um filtro por consulta, mês
obrigatório. 200 resultado ou sem-registro; 400 entrada inválida,
503 acervo inconsistente, no-store. Nenhuma escrita ou fallback.
Página /fundos-papel/devedores-declarados. Pesquisa por nome geral
aguarda cadastro jurídico público verificado; não inferir por similaridade.
Nenhum cálculo de exposição do investidor, inadimplência ou recomendação.

### Suporte sintático a CNPJ alfanumérico

A Receita Federal publicou o [manual de cálculo dos dígitos verificadores](https://www.gov.br/receitafederal/pt-br/centrais-de-conteudo/publicacoes/documentos-tecnicos/cnpj/manual-dv-cnpj.pdf/%40%40download/file#page=3) com o exemplo 12.ABC.345/01DE-35, e [informou a primeira emissão alfanumérica em 31/07/2026](https://www.gov.br/receitafederal/pt-br/assuntos/noticias/2026/julho/receita-federal-gera-o-primeiro-cnpj-em-formato-alfanumerico). A busca da UI aceita o número compacto ou pontuado, em ASCII maiúsculo/minúsculo, e converte para 14 caracteres canônicos; a API continua exigindo esse formato canônico. O helper de DV já suporta os dois formatos. Caracteres Unicode visualmente parecidos, DV incorreto, múltiplos parâmetros e pontuação irregular são recusados. O exemplo do manual é apenas fixture de validação, não uma entidade real identificada: o resultado do recorte é sem-registro. O recorte original de 748 pares, seus hashes, as 886 linhas e suas classificações não mudaram. A coleta de origem do recorte foi numérica; aceitação sintática não comprova que o recorte inclui documentos alfanuméricos. Reauditar a origem antes de reclassificar qualquer lacuna.

## Exportação da projeção CVM (local, candidata)
Fonte e licença conferidas em 31/12/2026 no [catálogo da CVM filtrado por ODbL](https://dados.cvm.gov.br/dataset/?groups=securitizadoras&license_id=odc-odbl).
A ODbL 1.0, seções 2.4, 4.2, 4.4 e 4.6, trata os direitos sobre a base e
a oferta da base derivada em formato processável. Não autoriza por si só
o conteúdo de terceiros ou dados pessoais.

O GET sem parâmetros de `/api/devedores-declarados/exportar` oferece a projeção
CVM em JSON versionado, gratuita, sem login; carrega a atribuição, a URI da
licença, a fonte, o corte, as competências e o digest do ZIP original.
`integridade.sha256` verifica o array `vinculos` serializado por
`JSON.stringify` em UTF-8, sem quebra final. `Content-Digest` verifica
o corpo inteiro. O contrato v1 contém 748 pares selecionados de código e mês;
o denominador é uma contagem de consultas, não uma porcentagem do PL ou
do mercado. Os 886 registros gerenciais originais não são exportados.
Campos nulos e estados de conflito/ausência são preservados; não há rateio.
O hash da projeção v1 é
`f7c12ac56fbb5c0af3d45d588ac5789ff6388471444b3074d9d0f7167ed1dd2c`.
O endpoint recusa query strings e falha com 503 sem baixar acervo inválido.
O link aparece na seção Fonte e limites da pesquisa de devedores.

Escopo: exportação apenas dos campos estruturados derivados do informe CVM,
com CNPJ empresarial válido, sem CPF/nome de pessoa física, relatório PDF,
rótulo de gestor, nomes ou fontes do caso OPQ, posições de fundo, saldos,
percentuais, textos livres ou locadores gerenciais. A validação mantém
o vínculo de proveniência com as 886 linhas localmente, não altera a
lógica da consulta. A seleção por código/mês e a parte CVM são distintas
dos documentos de gestores. Não licencia nem redistribui a base gerencial
ou seus locadores; a revisão de direitos de qualquer conteúdo misto
continua bloqueio de lançamento. Este incremento não representa parecer
jurídico, autorização para publicação, ou garantia de conformidade de todo
o produto com ODbL. Exigir aprovação e revisão antes de publicar.

Teste isolado: `node --test exportacao-cvm.test.mjs devedores-cvm.test.mjs`
na pasta frontend. Teste da aplicação executada:
`node scripts/exportacao-cvm-http.mjs http://127.0.0.1:3000`.
