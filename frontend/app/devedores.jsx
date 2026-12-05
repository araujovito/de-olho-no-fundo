import Aviso from './componentes/Aviso';
import LinhaDeFonte from './componentes/LinhaDeFonte';
import PainelOrigem from './componentes/PainelOrigem';
import Selo from './componentes/Selo';
import TabelaDados from './componentes/TabelaDados';
import { casasDaColuna, numeroFixo } from './componentes/formato.mjs';
import { competencia, divergenciasDoDevedor, linkPagina, milhoes, ordenar, pontos, reaisCda } from './devedores.mjs';

const VISIVEIS = 10;

/** O ativo da CDA ligado ao devedor: securitizadora/emissor num CRA ou CRI, fundo investido numa cota. */
function descreverAtivo(a) {
  const p = a.posicao ?? {};
  if (p.cnpjFundoInvestido) return 'Cotas do fundo CNPJ ' + p.cnpjFundoInvestido;
  const e = a.securitizadora ?? p.emissorDeclarado;
  if (e) return e.nome ?? 'CNPJ ' + e.cnpj;
  return 'Emissor não informado na CDA';
}

/** Endereço de uma linha do relatório no PDF e, quando há, da posição da CDA ligada a ela. */
function origemDaLinha(l, d, relatorio, competenciaExposicao) {
  return { documento: 'Relatório Gerencial', competencia: competenciaExposicao, documentoId: l.origem?.documentoId,
    pagina: l.origem?.pagina, linha: l.ordem, retangulo: l.origem, coletadoEm: relatorio?.coletadoEm,
    sha256: relatorio?.arquivoSha256, url: linkPagina(l.origem) };
}

function ativosComoCampos(d) {
  const varios = d.ativosNaCda.length > 1;
  return d.ativosNaCda.flatMap((a, i) => {
    const n = varios ? ' (' + (i + 1) + ')' : '';
    return [{ rotulo: 'Nó do XML na CDA' + n, valor: a.posicao?.caminhoXml, href: a.posicao?.url, mono: true },
      { rotulo: 'Ligação' + n, valor: 'etapa ' + a.etapa + ', confiança ' + String(a.confianca).toLowerCase().replace('media', 'média') }];
  });
}

function Linha({ d, posicao, ligacao, livro, competenciaExposicao, relatorio, casas }) {
  const divergencias = divergenciasDoDevedor(livro, d, competenciaExposicao);
  const [primeira] = d.linhas;
  const href = linkPagina(primeira.origem);
  const pagina = primeira.origem?.pagina;
  return <tr>
    <th scope="row" className="fixa quebra"><span className="muted">{posicao}.</span> <a href={'/devedor/' + d.chave}>{d.nome}</a>
      <small>{d.instrumentos.join(', ')}</small></th>
    <td className="numero"><a href={href} target="_blank" rel="noreferrer"
      aria-label={`${milhoes(d.valorMilhoes)}: abrir o Relatório Gerencial na página ${pagina}`}>{numeroFixo(d.valorMilhoes, casas.valor)}</a></td>
    <td className="numero"><a href={href} target="_blank" rel="noreferrer"
      aria-label={`${pontos(d.percentualPl)} do PL: abrir o Relatório Gerencial na página ${pagina}`}>{numeroFixo(d.percentualPl, casas.pl)}</a></td>
    <td>{d.setores.join(', ')}</td>
    <td>{d.regioes.join(', ')}</td>
    <td>{d.garantias.join(', ') || 'Não informada'}</td>
    <td className="quebra-larga">{d.ativosNaCda.length === 0 ? <span className="muted">Sem ativo ligado</span>
      : d.ativosNaCda.map(a => <span key={a.par + a.posicao?.caminhoXml} className="bloco">{descreverAtivo(a)}
        <small><a href={a.posicao?.url} target="_blank" rel="noreferrer"><code>{a.posicao?.caminhoXml}</code></a>
          {' · '}{reaisCda(a.posicao?.valor)} · etapa {a.etapa}, confiança {String(a.confianca).toLowerCase()}</small></span>)}</td>
    <td>{d.linhas.map(l => <PainelOrigem key={l.ordem} rotulo={`p. ${l.origem?.pagina}, linha ${l.ordem}`}
      descricao={'ver origem de ' + d.nome} origem={origemDaLinha(l, d, relatorio, competenciaExposicao)}
      extras={ativosComoCampos(d)} />)}</td>
    {ligacao?.mesmoMes && <td>{divergencias.length > 0
      ? <a href={'#divergencia-' + divergencias[0].ordem}><Selo tipo="divergencia">Sim{divergencias.length > 1 ? ' (' + divergencias.length + ')' : ''}</Selo></a>
      : <Selo>Não</Selo>}</td>}
  </tr>;
}

function Tabela({ lista, inicio, rotulo, ligacao, livro, competenciaExposicao, relatorio, casas }) {
  return <TabelaDados rotulo={rotulo} densa>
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
        competenciaExposicao={competenciaExposicao} relatorio={relatorio} casas={casas} />)}</tbody>
    </TabelaDados>;
}

export default function Devedores({ estado, exposicao, livro, meses, selecionada }) {
  const cabecalho = <div className="secao-cab">
    <h2 id="titulo-devedores">Exposição por devedor</h2>
    {exposicao && <span className="data-base">Relatório Gerencial <strong>{competencia(exposicao.competencia)}</strong>
      {exposicao.ligacao ? <> · CDA <strong>{competencia(exposicao.ligacao.competenciaCda)}</strong></> : ' · sem CDA'}</span>}
  </div>;
  if (!exposicao) return <section id="devedores" className="secao" aria-labelledby="titulo-devedores">
    {cabecalho}
    <Aviso>{estado === 'sem-api'
      ? 'A exposição por devedor vem da API do projeto, que não está configurada aqui. Nenhum devedor é mostrado sem fonte.'
      : estado === 'ausente' ? 'Não há Relatório Gerencial aceito nesta competência. Nenhum valor foi estimado.'
        : 'Não foi possível consultar a exposição por devedor agora. Nenhuma amostra foi usada no lugar.'}</Aviso>
  </section>;
  const lista = ordenar(exposicao.devedores);
  const { relatorio, ligacao, top5, top10 } = exposicao;
  // Mesma precisão em toda a coluna, nas duas tabelas (maiores e demais), sem perder casa impressa.
  const casas = { valor: casasDaColuna(lista.map(d => d.valorMilhoes), { minimo: 1 }),
    pl: casasDaColuna(lista.map(d => d.percentualPl), { minimo: 1 }) };
  const grupos = [top5, top10].filter(Boolean);
  const casasGrupo = { valor: casasDaColuna([...grupos.map(c => c.valorMilhoes), exposicao.totalRelatorioMilhoes], { minimo: 1 }),
    pl: casasDaColuna(grupos.map(c => c.percentualPl), { minimo: 1 }),
    total: casasDaColuna(grupos.map(c => c.percentualDoTotal), { minimo: 1 }) };
  const comum = { ligacao, livro, competenciaExposicao: exposicao.competencia, relatorio, casas };
  return <section id="devedores" className="secao" aria-labelledby="titulo-devedores">
    {cabecalho}
    <p className="muted">Devedor é o nome que a gestora dá a cada linha do{' '}
      <a href={relatorio.url} target="_blank" rel="noreferrer">Relatório Gerencial de {competencia(exposicao.competencia)}</a>
      {' '}(Fundos.NET, documento {relatorio.documentoId}). Valores como impressos, em R$ milhões. Valor e % do PL abrem o
      documento na página da linha; "p. N, linha M" abre o endereço completo da linha (posição no PDF, nó do XML, etapa e confiança).</p>
    {meses.length > 1 && <form className="tools" method="get" action="/#devedores">
      <div><label htmlFor="competencia">Competência do relatório</label>
        <select id="competencia" name="competencia" defaultValue={selecionada}>
          {meses.map(m => <option key={m.competencia} value={m.competencia}>
            {competencia(m.competencia)}{m.temCda ? ' (com CDA)' : ''}</option>)}
        </select></div>
      <button type="submit" className="credito-buscar">Consultar</button>
    </form>}
    {!ligacao ? <Aviso>Não há conciliação com CDA até este mês: o relatório é mostrado sem ligação ao ativo.</Aviso>
      : !ligacao.mesmoMes && <Aviso role="note"><strong>Mês sem CDA.</strong> Valores do relatório de{' '}
        {competencia(exposicao.competencia)}. A ligação ao ativo (securitizadora/emissor, nó do XML, etapa e confiança) vem da{' '}
        <a href={ligacao.cda.url} target="_blank" rel="noreferrer">CDA de {competencia(ligacao.competenciaCda)}</a>, o último
        trimestre com CDA, e não acompanha o que mudou depois dele. Devedor que entrou depois fica sem ativo ligado.</Aviso>}
    <h3>Concentração</h3>
    <TabelaDados rotulo="Concentração">
        <thead><tr><th scope="col">Grupo</th><th scope="col" className="numero">Valor (R$ mi)</th>
          <th scope="col" className="numero">% do PL</th><th scope="col" className="numero">% do total</th></tr></thead>
        <tbody>{grupos.map(c => <tr key={c.maiores}>
          <th scope="row">{c.maiores} maiores</th><td className="numero">{numeroFixo(c.valorMilhoes, casasGrupo.valor)}</td>
          <td className="numero">{numeroFixo(c.percentualPl, casasGrupo.pl)}</td>
          <td className="numero">{numeroFixo(c.percentualDoTotal, casasGrupo.total)}</td></tr>)}</tbody>
        <tfoot><tr><th scope="row">Total ({lista.length} devedores)</th>
          <td className="numero">{numeroFixo(exposicao.totalRelatorioMilhoes, casasGrupo.valor)}</td><td></td>
          <td className="numero">{numeroFixo(100, casasGrupo.total)}</td></tr></tfoot>
      </TabelaDados>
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
    <LinhaDeFonte documento="Relatório Gerencial" url={relatorio.url} id={relatorio.documentoId}
      competencia={exposicao.competencia} coletadoEm={relatorio.coletadoEm} />
    <p className="legenda">Securitizadora/emissor é quem a CDA declara como emissor do título; não é o devedor. Etapa e
      confiança dizem como a linha do relatório foi ligada à posição da CDA. Provisão para perda: o texto do relatório
      ainda não é extraído; consulte o documento de cada mês.
      {ligacao?.mesmoMes ? ' Divergência: "Sim" quando o relatório e a CDA discordam sobre a linha (detalhe na seção seguinte).'
        : ' A coluna de divergência só aparece em mês com CDA.'}</p>
  </section>;
}
