# Descoberta pública e privacidade no rastreamento

Este incremento prepara a descoberta do produto por buscadores, sem afirmar
que algum buscador indexou o site. Não ativa a publicação.

- Por padrão, `/robots.txt` pede que robôs não rastreiem o site e
  `/sitemap.xml` não anuncia URLs. A configuração é lida no servidor.
- Em homologação, mantenha o padrão e proteja o ambiente por autenticação e
  rede; robots **não** é recurso de segurança, não impede acessos e não
  garante remoção de páginas já indexadas.
- Antes do lançamento, aprove a política de indexação e configure
  `FUNDO_INDEXACAO_PUBLICA=true` junto da origem HTTPS pública
  `FUNDO_SITE_URL`. Não use o host recebido na requisição.
- O sitemap lista apenas home, catálogo, comparador, atualização das fontes, apresentação do
  projeto e as nove fichas conferidas. Sem parâmetros, dados pessoais,
  aliases, páginas de dossiês, datas de atualização artificiais ou
  divulgação de novas identidades não conferidas.
- O robots pede que não sejam rastreadas rotas de API, listas pessoais
  e detalhes de crédito/devedores/companhias. O comportamento depende
  do robô; a decisão de tornar dados restritos requer controles reais de
  acesso e uma estratégia de remoção/desindexação, se aplicável.
- Antes de ativar, confira a origem canônica, conteúdo das nove fichas,
  resposta HTTPS e função do sitemap no ambiente de publicação. Não
  submeta sitemap nem altere configuração de produção nesta revisão.
- Não se promete ranqueamento, tráfego ou usuários. Métricas de adoção
  exigem medição posterior e acordo de privacidade.

Testes: `cd frontend && node --test indexacao.test.mjs`.
