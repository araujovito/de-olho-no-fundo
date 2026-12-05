/**
 * Barra de âncoras das seções da página, fixa sob a faixa, com a data de cada base à direita ("as of").
 * secoes: [[href, nome]]; asOf: [{ rotulo, valor }]
 */
export default function BarraDeAncoras({ secoes = [], asOf = [] }) {
  if (!secoes.length) return null;
  const datas = asOf.filter(d => d?.valor);
  return <nav className="ancoras" aria-label="Nesta página"><div className="shell">
    <ul>{secoes.map(([href, nome]) => <li key={href}><a href={href}>{nome}</a></li>)}</ul>
    {datas.length > 0 && <p className="as-of">Dados: {datas.map((d, i) => <span key={d.rotulo}>{i > 0 && ' · '}
      {d.rotulo} <strong>{d.valor}</strong></span>)}</p>}
  </div></nav>;
}
