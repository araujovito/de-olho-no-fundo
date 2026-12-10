// Rotas da Itaúsa e investidas (docs/ROTEIRO-itausa.md, fase I9) que o axe, a leitura e o teclado percorrem no CI.
// Uma lista só, para as três ferramentas não divergirem: as telas da holding (equipe da página da Itaúsa), a
// governança, as oito fichas e, por último, três rotas na direção Z (a página grava o cookie de direção; por isso elas
// vêm no fim da lista de cada script, depois das rotas no visual atual).
export const ROTAS_ITAUSA = Object.freeze([
  '/itausa', '/itausa/cadeia', '/itausa/conciliacoes', '/itausa/soma-das-partes', '/itausa/proventos',
  '/itausa/governanca',
  '/itausa/holding', '/itausa/itau-unibanco', '/itausa/aegea', '/itausa/motiva', '/itausa/alpargatas', '/itausa/dexco',
  '/itausa/copa-energia', '/itausa/nts',
]);

// Na direção Z as tabelas viram blocos no celular; a da Aegea em 2024 é a que tem a ponte da reapresentação (a
// amostra gravada da rota de demonstrações é DRE consolidada de 31/12/2024).
export const ROTAS_ITAUSA_Z = Object.freeze([
  '/itausa/holding?direcao=z', '/itausa/aegea?periodo=2024-12-31&direcao=z', '/itausa/governanca?direcao=z',
]);
