'use client';

/**
 * Barra de âncoras das seções da página, fixa sob a faixa, com a data de cada base à direita ("as of").
 * secoes: [[href, nome]]; asOf: [{ rotulo, valor }]
 *
 * No celular a lista rola na horizontal. Ao receber o foco pelo teclado, o navegador só rola a lista se o link estiver
 * todo fora da área visível: um link meio cortado continuava meio cortado (em /lookthrough, 2 de 6). O onFocus pede a
 * rolagem mínima que mostra o link inteiro, respeitando o scroll-padding-inline da lista (site.css), para o link não
 * ficar sob a sombra da borda. Sem JavaScript, fica o comportamento do navegador.
 */
export default function BarraDeAncoras({ secoes = [], asOf = [] }) {
  if (!secoes.length) return null;
  const datas = asOf.filter(d => d?.valor);
  const mostrar = e => {
    if (e.target instanceof HTMLAnchorElement && e.currentTarget.scrollWidth > e.currentTarget.clientWidth)
      e.target.scrollIntoView({ block: 'nearest', inline: 'nearest' });
  };
  return <nav className="ancoras" aria-label="Nesta página"><div className="shell">
    <ul onFocus={mostrar}>{secoes.map(([href, nome]) => <li key={href}><a href={href}>{nome}</a></li>)}</ul>
    {datas.length > 0 && <p className="as-of">Dados: {datas.map((d, i) => <span key={d.rotulo}>{i > 0 && ' · '}
      {d.rotulo} <strong>{d.valor}</strong></span>)}</p>}
  </div></nav>;
}
