import { competencia, divergenciasDoDevedor, emissores, linkDocumento, linkPagina, milhoes, ordenar, pontos,
  reaisCda, trecho } from './devedores.mjs';

const VISIVEIS = 10;

function Numero({ origem, children, rotulo }) {
  const href = linkPagina(origem);
  if (!href) return children;
  return <a className="num-link" href={href} target="_blank" rel="noreferrer"
    aria-label={`${rotulo}: abrir o Relatório Gerencial oficial na página ${origem.pagina}`}>{children}</a>;
}

/** O ativo da CDA ligado ao devedor: securitizadora/emissor num CRA ou CRI, fundo investido numa cota. */
function descreverAtivo(a) {
  const p = a.posicao ?? {};
  if (p.cnpjFundoInvestido) return 'Cotas do fundo CNPJ ' + p.cnpjFundoInvestido;
  const e = a.securitizadora ?? p.emissorDeclarado;
  if (e) return (a.securitizadora ? 'Securitizadora/emissor: ' : 'Emissor declarado: ') + (e.nome ?? 'CNPJ ' + e.cnpj);
  return 'Emissor não informado na CDA';
}

export function Origem({ devedor, ligacao, divergencias }) {
  return <details className="origem">
    <summary>Origem dos números{divergencias.length > 0 && ' e divergências'}</summary>
    <ul>
      {devedor.linhas.map(l => <li key={'l' + l.ordem}>
        <a href={linkPagina(l.origem)} target="_blank" rel="noreferrer">Relatório Gerencial, linha {l.ordem}</a>
        {': '}{milhoes(l.valorMilhoes)} · {pontos(l.percentualPl)} · {l.tipoInformado}
        {l.indexador && ' · ' + l.indexador + (l.taxa != null ? ' ' + pontos(l.taxa) : '')}
        <small>Trecho: {trecho(l.origem)}.</small>
      </li>)}
      {devedor.ativosNaCda.map(a => <li key={'a' + a.par + a.posicao?.caminhoXml}>
        <a href={a.posicao?.url ?? linkDocumento(a.posicao?.documentoId)} target="_blank" rel="noreferrer">
          CDA de {competencia(a.competenciaCda)}</a>
        {': '}{reaisCda(a.posicao?.valor)} · {descreverAtivo(a)}
        {a.posicao?.vencimento && ' · vence em ' + a.posicao.vencimento.split('-').reverse().join('/')}
        <small>Nó do XML: <code>{a.posicao?.caminhoXml}</code>. Ligação pela etapa {a.etapa} ({a.etapaDescricao}),
          confiança {String(a.confianca).toLowerCase()}{ligacao && !ligacao.mesmoMes && ', da conciliação de ' + competencia(ligacao.competenciaCda)}.</small>
      </li>)}
      {devedor.ativosNaCda.length === 0 && <li>Sem posição da CDA ligada a este devedor
        {ligacao ? ' na conciliação de ' + competencia(ligacao.competenciaCda) : ''}.</li>}
    </ul>
    {divergencias.map(d => <p key={d.ordem} className="muted">
      <a href={'#divergencia-' + d.ordem}>Divergência {d.ordem}</a>: {d.redacao}.
    </p>)}
  </details>;
}

function Devedor({ d, posicao, ligacao, livro, competenciaExposicao }) {
  const divergencias = divergenciasDoDevedor(livro, d, competenciaExposicao);
  const [linha] = d.linhas;
  const quem = emissores(d);
  return <li className="devedor">
    <div className="devedor-cab">
      <span className="rank" aria-label={'Posição ' + posicao}>{posicao}</span>
      <h3><a href={'/devedor/' + d.chave}>{d.nome}</a></h3>
      {divergencias.length > 0 && <a className="selo-div" href={'#divergencia-' + divergencias[0].ordem}>
        Fontes divergem{divergencias.length > 1 ? ' (' + divergencias.length + ')' : ''}</a>}
    </div>
    <dl className="devedor-num">
      <div><dt>Valor</dt><dd><Numero origem={linha.origem} rotulo={milhoes(d.valorMilhoes)}>{milhoes(d.valorMilhoes)}</Numero></dd></div>
      <div><dt>% do PL</dt><dd><Numero origem={linha.origem} rotulo={pontos(d.percentualPl) + ' do PL'}>{pontos(d.percentualPl)}</Numero></dd></div>
    </dl>
    <p className="devedor-meta">
      {[d.instrumentos.join(', '), d.setores.join(', '), d.regioes.join(', ')].filter(Boolean).join(' · ')}
      <br />Garantia (relatório): {d.garantias.join(', ') || 'não informada'}
      {quem.length > 0 && <><br />Securitizadora/emissor na CDA: {quem.join(', ')}</>}
    </p>
    <Origem devedor={d} ligacao={ligacao} divergencias={divergencias} />
  </li>;
}

export default function Devedores({ estado, exposicao, livro, meses, selecionada }) {
  const cabecalho = <div className="section-head">
    <div><div className="rotulo">02 / Relatório Gerencial</div><h2 id="titulo-devedores">Exposição por devedor</h2></div>
    {exposicao && <span className="selo">Relatório {competencia(exposicao.competencia)}
      {exposicao.ligacao ? ' · CDA ' + competencia(exposicao.ligacao.competenciaCda) : ' · sem CDA'}</span>}
  </div>;
  if (!exposicao) return <section id="devedores" className="secao" aria-labelledby="titulo-devedores">
    {cabecalho}
    <p className="notice">{estado === 'sem-api'
      ? 'A exposição por devedor vem da API do projeto, que não está configurada aqui. Nenhum devedor é mostrado sem fonte.'
      : estado === 'ausente' ? 'Não há Relatório Gerencial aceito nesta competência. Nenhum valor foi estimado.'
        : 'Não foi possível consultar a exposição por devedor agora. Nenhuma amostra foi usada no lugar.'}</p>
  </section>;
  const lista = ordenar(exposicao.devedores);
  const { relatorio, ligacao, top5, top10 } = exposicao;
  const item = (d, i) => <Devedor key={d.chave} d={d} posicao={i + 1} ligacao={ligacao} livro={livro}
    competenciaExposicao={exposicao.competencia} />;
  return <section id="devedores" className="secao" aria-labelledby="titulo-devedores">
    {cabecalho}
    <p className="muted">Quem deve ao fundo, pelo nome que a gestora dá a cada linha do Relatório Gerencial de{' '}
      <a href={relatorio.url} target="_blank" rel="noreferrer">{competencia(exposicao.competencia)}</a>
      {' '}(documento {relatorio.documentoId} no Fundos.NET). R$ e %PL como impressos (R$ milhões, uma casa).
      Toque num número para abrir o documento na página da linha.</p>
    {meses.length > 1 && <form className="tools" method="get" action="/#devedores">
      <div><label htmlFor="competencia">Competência do relatório</label>
        <select id="competencia" name="competencia" defaultValue={selecionada}>
          {meses.map(m => <option key={m.competencia} value={m.competencia}>
            {competencia(m.competencia)}{m.temCda ? ' · com CDA' : ''}</option>)}
        </select></div>
      <button type="submit" className="credito-buscar">Ver</button>
    </form>}
    {!ligacao ? <p className="notice">Não há conciliação com CDA até este mês: o relatório é mostrado sem ligação ao ativo.</p>
      : !ligacao.mesmoMes && <p className="notice" role="note"><strong>Mês sem CDA.</strong> Os valores são do relatório de{' '}
        {competencia(exposicao.competencia)}; a ligação ao ativo (securitizadora/emissor, nó do XML, etapa e confiança) vem da{' '}
        <a href={ligacao.cda.url} target="_blank" rel="noreferrer">CDA de {competencia(ligacao.competenciaCda)}</a>, o último
        trimestre com CDA, e não acompanha o que mudou depois dele. Devedor que entrou depois fica sem ativo ligado.</p>}
    <h3 className="sub">Concentração</h3>
    <dl className="metricas concentracao">
      {[top5, top10].filter(Boolean).map(c => <div key={c.maiores}>
        <dt>{c.maiores} maiores devedores</dt>
        <dd>{milhoes(c.valorMilhoes)}</dd>
        <dd className="nota">{pontos(c.percentualPl)} do PL somando o impresso · {pontos(c.percentualDoTotal)} do total da tabela</dd>
      </div>)}
    </dl>
    <p className="muted legenda">Total da tabela: {milhoes(exposicao.totalRelatorioMilhoes)}. {lista.length} devedores.
      Concentração é só a soma dos maiores; não é nota de risco.</p>
    <ol className="devedores" aria-label={'Devedores do relatório de ' + competencia(exposicao.competencia)}>
      {lista.slice(0, VISIVEIS).map(item)}
    </ol>
    {lista.length > VISIVEIS && <details className="historico">
      <summary>Ver os outros {lista.length - VISIVEIS} devedores</summary>
      <ol className="devedores" start={VISIVEIS + 1}>{lista.slice(VISIVEIS).map((d, i) => item(d, i + VISIVEIS))}</ol>
    </details>}
    {exposicao.linhasSemDevedor?.length > 0 && <p className="muted legenda">Linhas sem devedor (caixa e equivalentes):{' '}
      {exposicao.linhasSemDevedor.map((l, i) => <span key={l.ordem}>{i > 0 && '; '}
        <a href={linkPagina(l.origem)} target="_blank" rel="noreferrer">{l.setor}</a> {milhoes(l.valorMilhoes)}</span>)}.</p>}
    <p className="muted legenda">Securitizadora/emissor é quem a CDA declara como emissor do título; não é o devedor.
      Provisão para perda: o texto do relatório ainda não é extraído; veja o documento de cada mês.</p>
  </section>;
}
