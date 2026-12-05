import { competencia, linkPagina, tipoDivergencia, trecho } from './devedores.mjs';

function LadoRelatorio({ lado }) {
  if (!lado) return <p className="muted">Sem linha do relatório nesta entrada.</p>;
  return <>
    <p>{lado.informa}</p>
    <ul>{lado.linhas.map(l => <li key={l.ordem}>
      <a href={linkPagina(l.origem)} target="_blank" rel="noreferrer">Relatório Gerencial {competencia(lado.fonte?.competencia)}, linha {l.ordem}</a>
      <small>{trecho(l.origem)}</small>
    </li>)}</ul>
  </>;
}

function LadoCda({ lado }) {
  if (!lado) return <p className="muted">Sem posição da CDA nesta entrada.</p>;
  return <>
    <p>{lado.informa}</p>
    {lado.posicao && <ul><li>
      <a href={lado.posicao.url} target="_blank" rel="noreferrer">CDA {competencia(lado.fonte?.competencia)}, documento {lado.posicao.documentoId}</a>
      <small>Nó do XML: <code>{lado.posicao.caminhoXml}</code></small>
    </li></ul>}
  </>;
}

export default function Divergencias({ estado, livro, competenciaExposicao }) {
  return <section id="divergencias" className="secao" aria-labelledby="titulo-divergencias">
    <div className="section-head">
      <div><div className="rotulo">03 / Relatório × CDA</div><h2 id="titulo-divergencias">Onde as fontes discordam</h2></div>
      {livro && <span className="selo">CDA e relatório {competencia(livro.competencia)} · versão {livro.versao?.versao}</span>}
    </div>
    {!livro ? <p className="notice">{estado === 'sem-api'
      ? 'O livro de divergências vem da API do projeto, que não está configurada aqui.'
      : estado === 'ausente' ? 'Não há conciliação com CDA para comparar as fontes até esta competência.'
        : 'Não foi possível consultar o livro de divergências agora.'}</p> : <>
      <p className="muted">{livro.aviso}
        {competenciaExposicao && competenciaExposicao !== livro.competencia && <> Este livro é do trimestre de{' '}
          {competencia(livro.competencia)}, o último com CDA; as linhas do relatório de {competencia(competenciaExposicao)}{' '}
          não são comparadas com ele.</>}</p>
      <p className="result">{livro.divergencias.length} entradas: {Object.entries(livro.porTipo ?? {})
        .map(([t, n]) => tipoDivergencia(t).toLowerCase() + ' ' + n).join(' · ')}</p>
      <div className="divergencias">
        {livro.divergencias.map(d => <details key={d.ordem} id={'divergencia-' + d.ordem} className="divergencia">
          <summary><span className="selo-div">{tipoDivergencia(d.tipo)}</span>{' '}
            {d.relatorio?.linhas?.map(l => l.devedor).filter(Boolean).filter((v, i, a) => a.indexOf(v) === i).join(', ') || 'Entrada ' + d.ordem}</summary>
          <div className="lados">
            <div><h3 className="sub">O relatório informa</h3><LadoRelatorio lado={d.relatorio} /></div>
            <div><h3 className="sub">A CDA informa</h3><LadoCda lado={d.cda} /></div>
          </div>
        </details>)}
      </div>
    </>}
  </section>;
}
