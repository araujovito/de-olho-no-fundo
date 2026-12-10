/**
 * Tabela de dados: região rolável com rótulo e foco por teclado (rolagem horizontal acessível no celular), caption e
 * classe densa opcional. A primeira coluna fica fixa com className="fixa" nas células; números com <ColunaNumero> no
 * cabeçalho e className="numero" nas células (à direita, algarismos tabulares, mesma precisão por coluna).
 * papeis: role="table" explícito, para a tabela que o CSS transforma em blocos no celular (o Safari tira o papel de
 * tabela de quem perde display:table); as linhas e células dela levam role também.
 */
export default function TabelaDados({ rotulo, legenda, legendaVisivel = false, densa = false, papeis = false, children }) {
  return <div className="table-wrap" tabIndex={0} role="region" aria-label={rotulo ?? legenda}>
    <table className={densa ? 'densa' : undefined} role={papeis ? 'table' : undefined}>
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
