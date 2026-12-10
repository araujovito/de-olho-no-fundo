import { montarLinhaDeFonte } from './formato.mjs';

function Partes({ partes }) {
  return partes.map(p => <span key={p.chave} data-parte={p.chave}>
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

/**
 * Duas ou mais fontes do mesmo bloco (relatório e CDA, ou o relatório de dois trimestres). No site, uma linha de fonte
 * por documento, como sempre. Sob a direção Z, uma linha só, como no rodapé de um relatório: os documentos juntos, e a
 * coleta e a licença uma vez quando são iguais. As duas formas vão no HTML e o CSS mostra uma (mesma técnica da linha
 * recolhida acima).
 */
export function FontesDoBloco({ linhas }) {
  const validas = linhas.filter(l => l && montarLinhaDeFonte(l).length);
  if (!validas.length) return null;
  const docs = validas.map(l => {
    const partes = montarLinhaDeFonte(l);
    return { fonte: partes.find(p => p.chave === 'fonte'), coleta: partes.find(p => p.chave === 'coleta')?.texto ?? null,
      licenca: partes.find(p => p.chave === 'licenca') ?? null };
  });
  const coletas = new Set(docs.map(d => d.coleta));
  const umaColeta = coletas.size === 1 ? docs[0].coleta : null;
  const licencas = [...new Map(docs.filter(d => d.licenca).map(d => [d.licenca.texto, d.licenca])).values()];
  return <>
    <div className="fontes-separadas">{validas.map((l, i) => <LinhaDeFonte key={i} {...l} />)}</div>
    <p className="linha-fonte fontes-juntas">{docs.length > 1 ? 'Fontes' : 'Fonte'}:{' '}
      {docs.map(({ fonte, coleta }, i) => <span key={i} className="fonte-doc-junta">
        {i > 0 && (i === docs.length - 1 ? ' e ' : ', ')}
        {fonte.href ? <a href={fonte.href} target="_blank" rel="noreferrer">{fonte.texto}</a> : fonte.texto}
        {fonte.detalhe && <> ({fonte.detalhe}{fonte.id && <> <code>{fonte.id}</code></>}{!umaColeta && coleta && <>, coletado em {coleta}</>})</>}
      </span>)}
      {umaColeta && <> · Coletado em: {umaColeta}</>}
      {licencas.length > 0 && <> · Licença: {licencas.map((x, i) => <span key={x.texto}>{i > 0 && '; '}
        {x.href ? <a href={x.href}>{x.texto}</a> : x.texto}</span>)}</>}
    </p>
  </>;
}
