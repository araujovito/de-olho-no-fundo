# Acervo editorial de evidências de crédito — contrato v1

A primeira trilha do KNCR11 foi extraída para `frontend/app/dados/evidencias-credito.v1.json`. O arquivo é fonte de **evidências públicas conferidas manualmente**, não uma API de posição vigente e não um novo importador de informes. A versão do contrato (1), a revisão do acervo e a data de conferência seguem todas as respostas válidas. As fontes guardam identificadores, URLs oficiais e datas; a ata possui nome do arquivo e SHA-256. O arquivo não redistribui documentos.

## Contrato local somente leitura

- `GET /api/evidencias-credito/KNCR11`: identidade da classe (ticker/CNPJ) e lista de códigos e rótulos conferidos.
- `GET /api/evidencias-credito/KNCR11/26B4409996`: identidade, observações datadas, instrumento, devedor citado, eventos e catálogo das fontes referenciadas.
- Opcional: `?cnpjClasse=16706958000132`, exige identidade exata. Ticker e código são maiúsculos; a interface visual normaliza os códigos digitados, o contrato HTTP exige o identificador exato.
- 200 `documentado`; 404 `fora-escopo` ou `sem-registro`; 400 `entrada-invalida`; 503 `indisponivel` se o acervo não passar na validação. Respostas sem dados não contêm posição nem devedor. `Cache-Control: no-store`. Não há métodos de edição.
- Exemplos: `curl http://127.0.0.1:3000/api/evidencias-credito/KNCR11` ou `curl http://127.0.0.1:3000/api/evidencias-credito/KNCR11/26B4409996`.

A UI e as rotas Next compartilham o mesmo repositório e contrato, sem requisição HTTP interna. Observação contábil preserva valor em **milhares de reais**, data de referência e fonte; observações gerenciais preservam valor em **milhões de reais**, período, percentual da carteira conforme gestor e ressalva, quando documentada. A UI converte apenas a apresentação. O percentual não é recalculado sobre PL. Não se mistura data exata com período, saldo de emissão com posição, nem se presume valor atual.

O evento da 584ª emissão está registrado como `aprovacao-documentada-eficacia-nao-verificada`: condições são obrigatórias. A referência relacionada à 181ª não vira evento próprio. Sucessão documentada conserva data do documento e ausência da data exata de sucessão. A ausência de registro não comprova ausência de evento. Este contrato não implementa retificações ainda; novos estados, versões de contrato ou campos não reconhecidos são recusados até revisão explícita.

## Validação e limites

`acervo-evidencias.mjs` valida o recurso inteiro atomicamente: estrutura e tipos, fundo no cadastro conferido e identidade de classe, unicidade, unidades, datas, fontes HTTPS estritas (FNET, Opea, Vórtx), correspondência de fontes, períodos e localizadores exatos (linha e nota) por código, evento do próprio código e hash da ata. Uma falha suspende todo o acervo; não usa dados anteriores como alternativa. A validação é de estrutura/proveniência declarada, não uma verificação online de autenticidade, revisão ou atualidade dos documentos. As evidências originais e seus limites estão em [rastreio KNCR11](rastreio-credito-kncr11.md).

O teste `frontend/rastreio-papel.test.mjs` exercita a corrupção do recurso, o contrato e a imutabilidade. O teste de navegador existente usa a página de rastreio; `frontend/scripts/acervo-evidencias-http.mjs` consulta os GETs no build local.

A API é uma primeira fatia Next validável localmente. Java 21 estava disponível, mas Maven e dependências Spring não estavam instalados neste ambiente; por isso não foi criado backend Spring não testado. Migração do serviço e do contrato para Spring Boot, validação de atualizações/retificações, importação automática, roteamento público da API, homologação e implantação continuam pendentes. Nenhuma configuração de reverse proxy foi alterada nem se presume que o endpoint Next esteja acessível na produção.
