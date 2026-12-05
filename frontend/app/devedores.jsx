import { competencia, divergenciasDoDevedor, linkPagina, milhoes, ordenar, pontos, posicaoNoPdf,
  reaisCda } from './devedores.mjs';

const VISIVEIS = 10;
const numero = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 2 });
const valor = v => Number.isFinite(v) ? numero.format(v) : '–';

/** O ativo da CDA ligado ao devedor: securitizadora/emissor num CRA ou CRI, fundo investido numa cota. */
function descreverAtivo(a) {
  const p = a.posicao ?? {};
  if (p.cnpjFundoInvestido) return 'Cotas do fundo CNPJ ' + p.cnpjFundoInvestido;
  const e = a.securitizadora ?? p.emissorDeclarado;
  if (e) return e.nome ?? 'CNPJ ' + e.cnpj;
  return 'Emissor não informado na CDA';
}

function Linha({ d, posicao, ligacao, livro, competenciaExposicao }) {
  const divergencias = divergenciasDoDevedor(livro, d, competenciaExposicao);
  const [primeira] = d.linhas;
  const href = linkPagina(primeira.origem);
  const pagina = primeira.origem?.pagina;
  return <tr>
    <th scope="row" className="fixa quebra"><span className="muted">{posicao}.</span> <a href={'/devedor/' + d.chave}>{d.nome}</a>
      <small>{d.instrumentos.join(', ')}</small></th>
    <td className="numero"><a href={href} target="_blank" rel="noreferrer"
      aria-label={`${milhoes(d.valorMilhoes)}: abrir o Relatório Gerencial na página ${pagina}`}>{valor(d.valorMilhoes)}</a></td>
    <td className="numero"><a href={href} target="_blank" rel="noreferrer"
      aria-label={`${pontos(d.percentualPl)} do PL: abrir o Relatório Gerencial na página ${pagina}`}>{valor(d.percentualPl)}</a></td>
    <td>{d.setores.join(', ')}</td>
    <td>{d.regioes.join(', ')}</td>
    <td>{d.garantias.join(', ') || 'Não informada'}</td>
    <td className="quebra-larga">{d.ativosNaCda.length === 0 ? <span className="muted">Sem ativo ligado</span>
      : d.ativosNaCda.map(a => <span key={a.par + a.posicao?.caminhoXml} className="bloco">{descreverAtivo(a)}
        <small><a href={a.posicao?.url} target="_blank" rel="noreferrer"><code>{a.posicao?.caminhoXml}</code></a>
          {' · '}{reaisCda(a.posicao?.valor)} · etapa {a.etapa}, confiança {String(a.confianca).toLowerCase()}</small></span>)}</td>
    <td>{d.linhas.map(l => <span key={l.ordem} className="bloco">
      <a href={linkPagina(l.origem)} target="_blank" rel="noreferrer">p. {l.origem?.pagina}, linha {l.ordem}</a>
      <span className="posicao-pdf bloco">{posicaoNoPdf(l.origem)}</span></span>)}</td>
    {ligacao?.mesmoMes && <td>{divergencias.length > 0
      ? <a href={'#divergencia-' + divergencias[0].ordem}>Sim{divergencias.length > 1 ? ' (' + divergencias.length + ')' : ''}</a>
      : 'Não'}</td>}
  </tr>;
}

function Tabela({ lista, inicio, rotulo, ligacao, livro, competenciaExposicao }) {
  return <div className="table-wrap" tabIndex={0} role="region" aria-label={rotulo}>
    <table className="densa">
      <thead><tr>
        <th scope="col" className="fixa">Devedor (relatório)</th>
        <th scope="col" className="numero">Valor (R$ mi)</th>
        <th scope="col" className="numero">% do PL</th>
        <th scope="col">Setor</th>
        <th scope="col">Região</th>
        <th scope="col">Garantia</th>
        <th scope="col">Securitizadora/emissor na CDA</th>
        <th scope="col">Origem no relatório</th>
        {ligacao?.mesmoMes && <th scope="col">Divergência</th>}
      </tr></thead>
      <tbody>{lista.map((d, i) => <Linha key={d.chave} d={d} posicao={inicio + i + 1} ligacao={ligacao} livro={livro}
        competenciaExposicao={competenciaExposicao} />)}</tbody>
    </table>
  </div>;
}

export default function Devedores({ estado, exposicao, livro, meses, selecionada }) {
  const cabecalho = <div className="secao-cab">
    <h2 id="titulo-devedores">Exposição por devedor</h2>
    {exposicao && <span className="data-base">Relatório Gerencial <strong>{competencia(exposicao.competencia)}</strong>
      {exposicao.ligacao ? <> · CDA <strong>{competencia(exposicao.ligacao.competenciaCda)}</strong></> : ' · sem CDA'}</span>}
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
  const comum = { ligacao, livro, competenciaExposicao: exposicao.competencia };
  return <section id="devedores" className="secao" aria-labelledby="titulo-devedores">
    {cabecalho}
    <p className="muted">Devedor é o nome que a gestora dá a cada linha do{' '}
      <a href={relatorio.url} target="_blank" rel="noreferrer">Relatório Gerencial de {competencia(exposicao.competencia)}</a>
      {' '}(Fundos.NET, documento {relatorio.documentoId}). Valores como impressos, em R$ milhões. Valor e % do PL abrem o
      documento na página da linha; a posição da linha na página vem na última coluna.</p>
    {meses.length > 1 && <form className="tools" method="get" action="/#devedores">
      <div><label htmlFor="competencia">Competência do relatório</label>
        <select id="competencia" name="competencia" defaultValue={selecionada}>
          {meses.map(m => <option key={m.competencia} value={m.competencia}>
            {competencia(m.competencia)}{m.temCda ? ' (com CDA)' : ''}</option>)}
        </select></div>
      <button type="submit" className="credito-buscar">Consultar</button>
    </form>}
    {!ligacao ? <p className="notice">Não há conciliação com CDA até este mês: o relatório é mostrado sem ligação ao ativo.</p>
      : !ligacao.mesmoMes && <p className="notice" role="note"><strong>Mês sem CDA.</strong> Valores do relatório de{' '}
        {competencia(exposicao.competencia)}. A ligação ao ativo (securitizadora/emissor, nó do XML, etapa e confiança) vem da{' '}
        <a href={ligacao.cda.url} target="_blank" rel="noreferrer">CDA de {competencia(ligacao.competenciaCda)}</a>, o último
        trimestre com CDA, e não acompanha o que mudou depois dele. Devedor que entrou depois fica sem ativo ligado.</p>}
    <h3>Concentração</h3>
    <div className="table-wrap">
      <table>
        <thead><tr><th scope="col">Grupo</th><th scope="col" className="numero">Valor (R$ mi)</th>
          <th scope="col" className="numero">% do PL</th><th scope="col" className="numero">% do total</th></tr></thead>
        <tbody>{[top5, top10].filter(Boolean).map(c => <tr key={c.maiores}>
          <th scope="row">{c.maiores} maiores</th><td className="numero">{valor(c.valorMilhoes)}</td>
          <td className="numero">{valor(c.percentualPl)}</td><td className="numero">{valor(c.percentualDoTotal)}</td></tr>)}</tbody>
        <tfoot><tr><th scope="row">Total ({lista.length} devedores)</th>
          <td className="numero">{valor(exposicao.totalRelatorioMilhoes)}</td><td></td><td className="numero">100,0</td></tr></tfoot>
      </table>
    </div>
    <p className="legenda">% do PL soma os percentuais impressos; % do total é R$ ÷ total da tabela. Concentração é a soma dos maiores valores; não é nota de risco.</p>
    <h3>Maiores devedores</h3>
    <Tabela lista={lista.slice(0, VISIVEIS)} inicio={0} rotulo={'Os ' + VISIVEIS + ' maiores devedores'} {...comum} />
    {lista.length > VISIVEIS && <details className="historico">
      <summary>Demais devedores ({lista.length - VISIVEIS})</summary>
      <Tabela lista={lista.slice(VISIVEIS)} inicio={VISIVEIS} rotulo="Demais devedores" {...comum} />
    </details>}
    {exposicao.linhasSemDevedor?.length > 0 && <p className="legenda">Linhas sem devedor (caixa e equivalentes):{' '}
      {exposicao.linhasSemDevedor.map((l, i) => <span key={l.ordem}>{i > 0 && '; '}
        <a href={linkPagina(l.origem)} target="_blank" rel="noreferrer">{l.setor}</a> {milhoes(l.valorMilhoes)}</span>)}.</p>}
    <p className="legenda">Securitizadora/emissor é quem a CDA declara como emissor do título; não é o devedor. Etapa e
      confiança dizem como a linha do relatório foi ligada à posição da CDA. Provisão para perda: o texto do relatório
      ainda não é extraído; consulte o documento de cada mês.
      {ligacao?.mesmoMes ? ' Divergência: "Sim" quando o relatório e a CDA discordam sobre a linha (detalhe na seção seguinte).'
        : ' A coluna de divergência só aparece em mês com CDA.'}</p>
  </section>;
}
