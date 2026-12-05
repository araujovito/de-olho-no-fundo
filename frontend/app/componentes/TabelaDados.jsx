/**
 * Tabela de dados: região rolável com rótulo e foco por teclado (rolagem horizontal acessível no celular), caption e
 * classe densa opcional. A primeira coluna fica fixa com className="fixa" nas células; números com <ColunaNumero> no
 * cabeçalho e className="numero" nas células (à direita, algarismos tabulares, mesma precisão por coluna).
 */
export default function TabelaDados({ rotulo, legenda, legendaVisivel = false, densa = false, children }) {
  return <div className="table-wrap" tabIndex={0} role="region" aria-label={rotulo ?? legenda}>
    <table className={densa ? 'densa' : undefined}>
      {legenda && <caption className={legendaVisivel ? undefined : 'so-leitor'}>{legenda}</caption>}
      {children}
    </table>
  </div>;
}

/** Cabeçalho de coluna numérica: título e unidade, alinhados à direita como o dado. */
export function ColunaNumero({ titulo, unidade, className }) {
  return <th scope="col" className={className ? 'numero ' + className : 'numero'}>{titulo}
    {unidade && <> <span className="unidade-inline">({unidade})</span></>}</th>;
}
