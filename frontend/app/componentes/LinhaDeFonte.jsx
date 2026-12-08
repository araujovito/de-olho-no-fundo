import { montarLinhaDeFonte } from './formato.mjs';

function Partes({ partes }) {
  return partes.map(p => <span key={p.chave}>
    {p.rotulo}:{' '}
    {p.href ? <a href={p.href} target="_blank" rel="noreferrer">{p.texto}</a> : <strong>{p.texto}</strong>}
    {p.chave === 'fonte' && p.detalhe && <> ({p.detalhe}{p.id && <> <code>{p.id}</code></>})</>}
  </span>);
}

/**
 * Linha de fonte sob tabela, gráfico ou bloco de números: Fonte (documento, id no Fundos.NET, link) · Competência ·
 * Coletado em · Licença. Sem documento não desenha nada: número sem fonte não ganha uma linha que pareça fonte.
 *
 * Duas formas no HTML: a linha aberta (a do site) e a recolhida ("Fonte · documento", que abre a mesma linha), usada
 * pelas direções da rodada 2 (app/ousado) para tirar o bloco de três linhas do meio da leitura. O CSS mostra uma e
 * esconde a outra com display: none, que também a tira da árvore de acessibilidade.
 */
export default function LinhaDeFonte(props) {
  const partes = montarLinhaDeFonte(props);
  if (!partes.length) return null;
  const fonte = partes.find(p => p.chave === 'fonte');
  return <>
    <p className="linha-fonte fonte-aberta"><Partes partes={partes} /></p>
    <details className="fonte-recolhida"><summary>Fonte <span className="fonte-doc">{fonte.texto}</span></summary>
      <p className="linha-fonte"><Partes partes={partes} /></p></details>
  </>;
}
