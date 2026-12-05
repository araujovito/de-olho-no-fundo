/** Ficha técnica em pares chave-valor; duas colunas na tela larga, uma no celular. itens: [[chave, valor], ...] */
export default function FichaChaveValor({ itens, colunas = 2 }) {
  return <dl className={colunas === 1 ? 'ficha ficha-1' : 'ficha'}>
    {itens.filter(Boolean).map(([chave, valor]) => <div key={chave}><dt>{chave}</dt><dd>{valor ?? 'Não informado'}</dd></div>)}
  </dl>;
}
