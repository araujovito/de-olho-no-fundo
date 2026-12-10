// Tabelas de /risco que, sob Z, viram blocos no celular (ousado/relatorio-risco-celular.css). O Safari tira o papel de
// tabela de quem perde display:table, então essas levam role explícito; no painel padrão nada muda no HTML.

/** papel(z)('row') → { role: 'row' } sob Z, {} no padrão. */
export const papel = z => nome => (z ? { role: nome } : {});

/** Envolve a tabela na classe que o CSS do celular procura; fora de Z devolve a tabela como está. */
export const Blocos = ({ z, classe, children }) => (z ? <div className={'z-risco-blocos ' + classe}>{children}</div> : children);
