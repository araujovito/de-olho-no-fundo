// "Onde as fontes divergem?": contagem do livro por tipo e as maiores diferenças de valor em dumbbell (os dois lados,
// sem escolher um). Na home para aí e liga para /divergencias, que acrescenta o livro inteiro, com os dois lados de
// cada entrada.
import Aviso from './componentes/Aviso';
import { FontesDoBloco } from './componentes/LinhaDeFonte';
import { Divergencias as GraficoDivergencias, divergenciasDeValor, tipoCurto } from './graficos/index.mjs';
import { competencia, linkPagina, tipoDivergencia, trecho } from './devedores.mjs';
import { divergenciasPorTipo } from './narrativa.mjs';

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

/** O primeiro documento citado de cada lado do livro, para a linha de fonte do gráfico. */
function fonteDoLado(livro, lado) {
  return (livro?.divergencias ?? []).map(d => d[lado]?.fonte).find(f => f?.documentoId) ?? null;
}

export default function Divergencias({ estado, livro, competenciaExposicao, plMilhoes, completo = false,
  titulo = 'Onde as fontes divergem?', papeis = false }) {
  const tipos = divergenciasPorTipo(livro);
  const rel = fonteDoLado(livro, 'relatorio'), cda = fonteDoLado(livro, 'cda');
  const itens = divergenciasDeValor(livro);
  return <section id="divergencias" className="secao pergunta" aria-labelledby="titulo-divergencias">
    <div className="secao-cab">
      <h2 id="titulo-divergencias">{titulo}</h2>
      {livro && <span className="data-base">Relatório Gerencial × CDA · <strong>{competencia(livro.competencia)}</strong>
        {livro.versao?.versao ? ' · conciliação versão ' + livro.versao.versao : ''}</span>}
    </div>
    {!livro ? <Aviso>{estado === 'sem-api'
      ? 'O livro de divergências vem da API do projeto, que não está configurada aqui.'
      : estado === 'ausente' ? 'Não há conciliação com CDA para comparar as fontes até esta competência.'
        : 'Não foi possível consultar o livro de divergências agora.'}</Aviso> : <>
      <p className="resposta"><strong className="num-resposta">{livro.divergencias.length} {livro.divergencias.length === 1 ? 'entrada' : 'entradas'}</strong>{' '}
        no livro de {competencia(livro.competencia)}: casos em que o relatório da gestora e a CDA entregue à CVM não dizem a
        mesma coisa.{tipos.length ? ' Por tipo: ' + tipos.map(([t, n]) => tipoCurto(t) + ' (' + n + ')').join('; ') + '.' : ''}</p>
      {completo && livro.aviso && <p className="muted">{livro.aviso}</p>}
      {competenciaExposicao && competenciaExposicao !== livro.competencia && <p className="muted">Este livro é do trimestre
        de {competencia(livro.competencia)}, o último com CDA; as linhas do relatório de {competencia(competenciaExposicao)}{' '}
        não são comparadas com ele.</p>}
      <GraficoDivergencias titulo={`${completo ? 'Maiores' : 'As 3 maiores'} diferenças de valor entre relatório e CDA em ${competencia(livro.competencia)}`}
        competencia={livro.competencia} itens={itens} plMilhoes={plMilhoes} limite={completo ? 5 : 3} papeis={papeis}
        fonte={<FontesDoBloco linhas={[
          rel && { documento: 'Relatório Gerencial', url: rel.url, id: rel.documentoId, competencia: livro.competencia,
            coletadoEm: rel.coletadoEm },
          cda && { documento: 'CDA', url: cda.url, id: cda.documentoId, competencia: livro.competencia, coletadoEm: cda.coletadoEm },
        ]} />} />
      {!completo && <p className="mais"><a href={'/divergencias?competencia=' + livro.competencia}>
        O livro inteiro de {competencia(livro.competencia)}</a>: as {livro.divergencias.length} entradas, com o que cada fonte
        informa, a linha do relatório e o nó do XML.</p>}
      {completo && <>
      <h3>O livro inteiro</h3>
      <p className="legenda">Cada entrada mostra o que o relatório informa e o que a CDA informa, com a linha e o nó do
        XML. O texto não diz qual lado está certo. Nas taxas, CDI é a taxa de juros de referência entre bancos. O emissor
        é a securitizadora, empresa que emite o título, ou o fundo investido, identificado pelo CNPJ, o número de registro
        na Receita Federal.</p>
      <div className="divergencias">
        {livro.divergencias.map(d => <details key={d.ordem} id={'divergencia-' + d.ordem} className="divergencia">
          <summary><span className="tipo-div">{tipoDivergencia(d.tipo)}:</span>{' '}
            {d.relatorio?.linhas?.map(l => l.devedor).filter(Boolean).filter((v, i, a) => a.indexOf(v) === i).join(', ') || 'Entrada ' + d.ordem}</summary>
          <div className="lados">
            <div><h4 className="sub">O relatório informa</h4><LadoRelatorio lado={d.relatorio} /></div>
            <div><h4 className="sub">A CDA informa</h4><LadoCda lado={d.cda} /></div>
          </div>
        </details>)}
      </div>
      </>}
    </>}
  </section>;
}
