import Moldura, { ultimaColeta } from '../../moldura';
import { consultar } from '../../api.mjs';
import { chaveValida, competencia, linkPagina, milhoes, montarLinhaDoTempo, pontos, posicaoNoPdf,
  situacaoNoMes } from '../../devedores.mjs';

export const dynamic = 'force-dynamic';

export const metadata = { title: 'Linha do tempo do devedor | RURA11 | De Olho no Fundo' };

const numero = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 2 });
const valor = v => Number.isFinite(v) ? numero.format(v) : '–';

function intervalo(i) {
  return i.de === i.ate ? competencia(i.de) : competencia(i.de) + ' a ' + competencia(i.ate);
}

function Linha({ i }) {
  const situacao = situacaoNoMes(i);
  if (i.situacao === 'PRESENTE') {
    const [linha] = i.linhas;
    return <tr>
      <th scope="row" className="fixa">{intervalo(i)}</th>
      <td className="numero">{linha ? <a href={linkPagina(linha.origem)} target="_blank" rel="noreferrer"
        aria-label={`${milhoes(i.valorMilhoes)} em ${competencia(i.de)}: abrir o relatório na página ${linha.origem?.pagina}`}>
        {valor(i.valorMilhoes)}</a> : valor(i.valorMilhoes)}</td>
      <td className="numero">{valor(i.percentualPl)}</td>
      <td>{situacao}</td>
      <td>{i.linhas.map(l => <span key={l.ordem} className="bloco">
        <a href={linkPagina(l.origem)} target="_blank" rel="noreferrer">Doc. {l.origem?.documentoId}, p. {l.origem?.pagina}, linha {l.ordem}</a>
        <span className="posicao-pdf bloco">{posicaoNoPdf(l.origem)}</span></span>)}</td>
      <td>Não extraída</td>
    </tr>;
  }
  return <tr className={i.situacao === 'SEM_RELATORIO' ? 'sem-relatorio' : undefined}>
    <th scope="row" className="fixa">{intervalo(i)}</th>
    <td className="numero">–</td><td className="numero">–</td>
    <td>{situacao}</td>
    <td className="quebra">{i.situacao === 'SEM_RELATORIO'
      ? (i.meses > 1 ? i.meses + ' meses: ' : '') + (i.motivo ?? 'motivo não informado') + '. Não quer dizer que o devedor saiu.'
      : i.relatorio ? <a href={i.relatorio.url} target="_blank" rel="noreferrer">Relatório, documento {i.relatorio.documentoId}</a> : '–'}</td>
    <td>–</td>
  </tr>;
}

export default async function LinhaDoTempo({ params }) {
  const { chave } = await params;
  const resposta = chaveValida(chave)
    ? await consultar('/api/fundos/rura11/devedores/' + chave + '/linha-do-tempo') : { modo: 'ausente' };
  const dados = resposta.dados;
  const itens = montarLinhaDoTempo(dados);
  const atualizacao = ultimaColeta((dados?.pontos ?? []).map(p => p.relatorio?.coletadoEm));
  return <Moldura atualizacao={atualizacao}>
    <div className="produto">
      <p className="tipo">RURA11 · linha do tempo do devedor</p>
      <h1>{dados?.nome ?? 'Devedor'}
        {dados?.nomesNoRelatorio?.length > 1 && <small>No relatório também como: {dados.nomesNoRelatorio.join(', ')}</small>}</h1>
    </div>
    <p><a href="/#devedores">Voltar à exposição por devedor</a></p>
    {!dados ? <p className="notice">{resposta.modo === 'sem-api' ? 'A linha do tempo vem da API do projeto, que não está configurada aqui.'
      : resposta.modo === 'ausente' ? 'Devedor não encontrado nos relatórios aceitos.'
        : 'Não foi possível consultar a linha do tempo agora.'}</p> : <section className="secao" aria-labelledby="titulo-tempo">
      <div className="secao-cab"><h2 id="titulo-tempo">Mês a mês</h2>
        <span className="data-base">Relatórios Gerenciais aceitos · {itens.length ? intervalo({ de: itens[0].de, ate: itens.at(-1).ate }) : ''}</span></div>
      <p className="muted">Valor e % do PL como impressos em cada Relatório Gerencial. Entrada e saída são as que a série de
        relatórios aceitos mostra; mês sem relatório aceito aparece como tal, não como ausência.</p>
      {dados.periodos?.map((p, n) => <p key={n} className="legenda">
        Período {n + 1}: {p.entradaObservada ? 'entrada em ' + competencia(p.entrada) + ' (fora do relatório em ' + competencia(p.ausenteAntesEm) + ')'
          : 'já estava no primeiro relatório lido (' + competencia(p.entrada) + ')'}; última presença em {competencia(p.ultimaPresenca)}
        {p.saida ? '; saída em ' + competencia(p.saida) : '; sem saída observada'}.</p>)}
      <div className="table-wrap" tabIndex={0} role="region" aria-label="Linha do tempo">
        <table className="densa">
          <thead><tr><th scope="col" className="fixa">Competência</th>
            <th scope="col" className="numero">Valor (R$ mi)</th><th scope="col" className="numero">% do PL</th><th scope="col">Situação</th>
            <th scope="col">Origem</th><th scope="col">Provisão</th></tr></thead>
          <tbody>{itens.map(i => <Linha key={i.de} i={i} />)}</tbody>
        </table>
      </div>
      <div className="notice" style={{ marginTop: 14 }}><strong>Provisão: não extraída.</strong>
        {(dados.pendencias ?? []).map(p => <p key={p}>{p}</p>)}</div>
    </section>}
  </Moldura>;
}
