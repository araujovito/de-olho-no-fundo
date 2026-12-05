/**
 * Faixa de indicadores, como num extrato: rótulo, valor e, embaixo, a data do dado ("as of") e uma nota.
 * itens: [{ rotulo, valor, asOf, nota, href, hrefTexto }]
 */
export default function FaixaIndicadores({ itens }) {
  return <dl className="indicadores">
    {itens.map(i => <Indicador key={i.rotulo} {...i} />)}
  </dl>;
}

export function Indicador({ rotulo, valor, asOf, nota, href, hrefTexto }) {
  return <div>
    <dt>{rotulo}</dt>
    <dd>{valor ?? '–'}</dd>
    {nota && <dd className="nota">{nota}</dd>}
    {(asOf || href) && <dd className="as-of">{asOf}{asOf && href && ' · '}
      {href && <a href={href} target="_blank" rel="noreferrer">{hrefTexto ?? 'documento'}</a>}</dd>}
  </div>;
}
