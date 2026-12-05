import { montarLinhaDeFonte } from './formato.mjs';

/**
 * Linha de fonte sob tabela, gráfico ou bloco de números: Fonte (documento, id no Fundos.NET, link) · Competência ·
 * Coletado em · Licença. Sem documento não desenha nada: número sem fonte não ganha uma linha que pareça fonte.
 */
export default function LinhaDeFonte(props) {
  const partes = montarLinhaDeFonte(props);
  if (!partes.length) return null;
  return <p className="linha-fonte">{partes.map(p => <span key={p.chave}>
    {p.rotulo}:{' '}
    {p.href ? <a href={p.href} target="_blank" rel="noreferrer">{p.texto}</a> : <strong>{p.texto}</strong>}
    {p.chave === 'fonte' && p.detalhe && <> ({p.detalhe}{p.id && <> <code>{p.id}</code></>})</>}
  </span>)}</p>;
}
