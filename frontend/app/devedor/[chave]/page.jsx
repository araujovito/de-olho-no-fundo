import Moldura from '../../moldura';
import { consultar } from '../../api.mjs';
import { chaveValida, competencia, linkPagina, milhoes, montarLinhaDoTempo, pontos, trecho } from '../../devedores.mjs';

export const dynamic = 'force-dynamic';

export const metadata = { title: 'Linha do tempo do devedor | RURA11 | De Olho no Fundo' };

function intervalo(i) {
  return i.de === i.ate ? competencia(i.de) : competencia(i.de) + ' a ' + competencia(i.ate);
}

const marcos = { entrada: 'Entrada', saida: 'Saída', 'desde-o-inicio': 'Já no primeiro relatório lido' };

function Item({ i }) {
  if (i.situacao === 'PRESENTE') {
    const [linha] = i.linhas;
    return <li className="tempo-item presente">
      <span className="tempo-mes">{intervalo(i)}</span>
      {i.marco && <span className="selo">{marcos[i.marco]}</span>}
      <span className="tempo-valor">
        {linha ? <a href={linkPagina(linha.origem)} target="_blank" rel="noreferrer"
          aria-label={`${milhoes(i.valorMilhoes)}, ${pontos(i.percentualPl)} do PL em ${competencia(i.de)}: abrir o relatório na página ${linha.origem?.pagina}`}>
          {milhoes(i.valorMilhoes)} · {pontos(i.percentualPl)} do PL</a>
          : <>{milhoes(i.valorMilhoes)} · {pontos(i.percentualPl)} do PL</>}
      </span>
      <small>{i.relatorio ? 'Relatório Gerencial, documento ' + i.relatorio.documentoId : ''}
        {linha ? ', ' + trecho(linha.origem) : ''}{i.linhas.length > 1 ? ` (${i.linhas.length} linhas somadas)` : ''}.
        Provisão: não extraída.</small>
    </li>;
  }
  if (i.situacao === 'AUSENTE') return <li className="tempo-item ausente">
    <span className="tempo-mes">{intervalo(i)}</span>
    {i.marco && <span className="selo">{marcos[i.marco]}</span>}
    <span>Não aparece no relatório{i.relatorio && <> (<a href={i.relatorio.url} target="_blank" rel="noreferrer">documento {i.relatorio.documentoId}</a>)</>}.</span>
  </li>;
  return <li className="tempo-item sem-relatorio">
    <span className="tempo-mes">{intervalo(i)}</span>
    <span className="selo">Sem relatório</span>
    <span>{i.meses > 1 ? i.meses + ' meses sem' : 'Sem'} relatório aceito: {i.motivo ?? 'motivo não informado'}. Não quer dizer que o devedor saiu.</span>
  </li>;
}

export default async function LinhaDoTempo({ params }) {
  const { chave } = await params;
  const resposta = chaveValida(chave)
    ? await consultar('/api/fundos/rura11/devedores/' + chave + '/linha-do-tempo') : { modo: 'ausente' };
  const dados = resposta.dados;
  const itens = montarLinhaDoTempo(dados);
  return <Moldura>
    <div className="intro">
      <p className="rotulo">RURA11 / Linha do tempo do devedor</p>
      <h1 className="h1-menor">{dados?.nome ?? 'Devedor'}</h1>
      {dados?.nomesNoRelatorio?.length > 1 && <p className="nome">No relatório também como: {dados.nomesNoRelatorio.join(', ')}</p>}
    </div>
    <p><a href="/#devedores">Voltar à exposição por devedor</a></p>
    {!dados ? <p className="notice">{resposta.modo === 'sem-api' ? 'A linha do tempo vem da API do projeto, que não está configurada aqui.'
      : resposta.modo === 'ausente' ? 'Devedor não encontrado nos relatórios aceitos.'
        : 'Não foi possível consultar a linha do tempo agora.'}</p> : <section className="secao" aria-labelledby="titulo-tempo">
      <h2 id="titulo-tempo">Mês a mês</h2>
      <p className="muted">Valor e %PL como impressos em cada Relatório Gerencial. Entrada e saída são as que a série de
        relatórios aceitos mostra; mês sem relatório aceito aparece como tal, não como ausência.</p>
      {dados.periodos?.map((p, n) => <p key={n} className="muted legenda">
        Período {n + 1}: {p.entradaObservada ? 'entrou em ' + competencia(p.entrada) + ' (ausente em ' + competencia(p.ausenteAntesEm) + ')'
          : 'já estava no primeiro relatório lido (' + competencia(p.entrada) + ')'}; última presença em {competencia(p.ultimaPresenca)}
        {p.saida ? '; saiu em ' + competencia(p.saida) : '; sem saída observada'}.</p>)}
      <ol className="tempo">{itens.map(i => <Item key={i.de} i={i} />)}</ol>
      <div className="notice"><strong>Provisão: não extraída.</strong> {dados.provisao ?? ''}
        {(dados.pendencias ?? []).map(p => <p key={p} className="muted">{p}</p>)}</div>
    </section>}
  </Moldura>;
}
