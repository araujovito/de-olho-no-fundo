/**
 * Tabela de dados: região rolável com rótulo e foco por teclado (rolagem horizontal acessível no celular), caption e
 * classe densa opcional. A primeira coluna fica fixa com className="fixa" nas células; números com <ColunaNumero> no
 * cabeçalho e className="numero" nas células (à direita, algarismos tabulares, mesma precisão por coluna).
 * papeis: role="table" explícito, para a tabela que o CSS transforma em blocos no celular (o Safari tira o papel de
 * tabela de quem perde display:table); as linhas e células dela levam role também.
 * blocos: papeis e a classe z-blocos, a tabela genérica de blocos da direção Z (ousado/relatorio-tabelas-restantes.css);
 * as partes levam os atributos de atributosDeBloco.
 */
export default function TabelaDados({ rotulo, legenda, legendaVisivel = false, densa = false, papeis = false, blocos = false, children }) {
  return <div className="table-wrap" tabIndex={0} role="region" aria-label={rotulo ?? legenda}>
    <table className={[densa && 'densa', blocos && 'z-blocos'].filter(Boolean).join(' ') || undefined}
      role={papeis || blocos ? 'table' : undefined}>
      {legenda && <caption className={legendaVisivel ? undefined : 'so-leitor'}>{legenda}</caption>}
      {children}
    </table>
  </div>;
}

/** Cabeçalho de coluna numérica: título e unidade, alinhados à direita como o dado. */
export function ColunaNumero({ titulo, unidade, className, role }) {
  return <th scope="col" role={role} className={className ? 'numero ' + className : 'numero'}>{titulo}
    {unidade && <> <span className="unidade-inline">({unidade})</span></>}</th>;
}

/**
 * Atributos das partes de uma tabela com blocos: role explícito em cada uma e, na célula, o rótulo da coluna, que o
 * CSS escreve antes do valor quando a linha vira bloco. Desligado, tudo vem vazio e o HTML fica como sempre foi.
 */
export function atributosDeBloco(ligado) {
  if (!ligado) return { grupo: {}, linha: {}, col: {}, cab: {}, cel: () => ({}) };
  return { grupo: { role: 'rowgroup' }, linha: { role: 'row' }, col: { role: 'columnheader' }, cab: { role: 'rowheader' },
    cel: rotulo => ({ role: 'cell', 'data-rotulo': rotulo }) };
}
