// "Quem deve ao fundo?": número-resposta, barras dos maiores e a tabela de devedores com a sparkline de %PL por
// trimestre. Ordem das colunas pensada para a primeira tela do computador: o que se confere (valor, %PL, evolução,
// origem no relatório, divergência) vem antes do que se lê (securitizadora, setor, região, garantia).
import Aviso from './componentes/Aviso';
import LinhaDeFonte from './componentes/LinhaDeFonte';
import PainelOrigem from './componentes/PainelOrigem';
import Selo from './componentes/Selo';
import TabelaDados, { atributosDeBloco } from './componentes/TabelaDados';
import { casasDaColuna, numeroFixo } from './componentes/formato.mjs';
import { DevedoresMaiores, EscalaDaSparkline, Sparkline, devedoresDaExposicao } from './graficos/index.mjs';
import { competencia, divergenciasDoDevedor, linkPagina, milhoes, ordenar, pontos, reaisCda } from './devedores.mjs';
import { respostaQuemDeve } from './narrativa.mjs';

const VISIVEIS = 10;

/** O ativo da CDA ligado ao devedor: securitizadora/emissor num CRA ou CRI, fundo investido numa cota. */
function descreverAtivo(a) {
  const p = a.posicao ?? {};
  if (p.cnpjFundoInvestido) return 'Cotas do fundo CNPJ ' + p.cnpjFundoInvestido;
  const e = a.securitizadora ?? p.emissorDeclarado;
  if (e) return e.nome ?? 'CNPJ ' + e.cnpj;
  return 'Emissor não informado na CDA';
}

/** Endereço de uma linha do relatório no PDF. */
function origemDaLinha(l, relatorio, competenciaExposicao) {
  return { documento: 'Relatório Gerencial', competencia: competenciaExposicao, documentoId: l.origem?.documentoId,
    pagina: l.origem?.pagina, linha: l.ordem, retangulo: l.origem, coletadoEm: relatorio?.coletadoEm,
    sha256: relatorio?.arquivoSha256, url: linkPagina(l.origem) };
}

function ativosComoCampos(d) {
  const varios = d.ativosNaCda.length > 1;
  return d.ativosNaCda.flatMap((a, i) => {
    const n = varios ? ' (' + (i + 1) + ')' : '';
    return [{ rotulo: 'Nó do XML na CDA' + n, valor: a.posicao?.caminhoXml, href: a.posicao?.url, mono: true },
      { rotulo: 'Ligação' + n, valor: 'etapa ' + a.etapa + ', confiança ' + String(a.confianca).toLowerCase().replace('media', 'média') },
      // ATRIBUTOS_MUDARAM: o histórico achou a mesma chave, mas o título mudou de quantidade ou taxa (docs/conciliacao.md)
      ...(a.motivoHistorico ? [{ rotulo: 'Por que a confiança desceu' + n, valor: a.motivoHistorico, api: true }] : [])];
  });
}

function Linha({ d, posicao, ligacao, livro, competenciaExposicao, relatorio, casas, sparklines, ancora, b }) {
  const divergencias = divergenciasDoDevedor(livro, d, competenciaExposicao);
  const [primeira] = d.linhas;
  const href = linkPagina(primeira.origem);
  const pagina = primeira.origem?.pagina;
  return <tr {...b.linha}>
    <th scope="row" className="fixa quebra" {...b.cab}><span className="muted">{posicao}.</span> <a href={'/devedor/' + d.chave}>{d.nome}</a>
      <small>{d.instrumentos.join(', ')}</small></th>
    <td className="numero" {...b.cel('Valor (R$ mi)')}><a href={href} target="_blank" rel="noreferrer"
      aria-label={`${milhoes(d.valorMilhoes)}: abrir o Relatório Gerencial na página ${pagina}`}>{numeroFixo(d.valorMilhoes, casas.valor)}</a></td>
    <td className="numero" {...b.cel('% do PL')}><a href={href} target="_blank" rel="noreferrer"
      aria-label={`${pontos(d.percentualPl)} do PL: abrir o Relatório Gerencial na página ${pagina}`}>{numeroFixo(d.percentualPl, casas.pl)}</a></td>
    {sparklines && <td className="spark" {...b.cel('Por trimestre')}><Sparkline pontos={sparklines.series.get(d.chave)
      ?? sparklines.meses.map(m => ({ competencia: m, valor: null }))} escala={sparklines.escala} rotulo={d.nome} /></td>}
    <td {...b.cel('Origem')}>{d.linhas.map(l => <PainelOrigem key={l.ordem} rotulo={`p. ${l.origem?.pagina}, linha ${l.ordem}`}
      descricao={'ver origem de ' + d.nome} origem={origemDaLinha(l, relatorio, competenciaExposicao)}
      extras={ativosComoCampos(d)} />)}</td>
    {ligacao?.mesmoMes && <td {...b.cel('Divergência')}>{divergencias.length > 0
      ? <a href={ancora + '#divergencia-' + divergencias[0].ordem}><Selo tipo="divergencia">Sim{divergencias.length > 1 ? ' (' + divergencias.length + ')' : ''}</Selo></a>
      : <Selo>Não</Selo>}</td>}
    <td className="quebra-larga" {...b.cel('Na CDA')}>{d.ativosNaCda.length === 0 ? <span className="muted">Sem ativo ligado</span>
      : d.ativosNaCda.map(a => <span key={a.par + a.posicao?.caminhoXml} className="bloco">{descreverAtivo(a)}
        <small><a href={a.posicao?.url} target="_blank" rel="noreferrer"><code>{a.posicao?.caminhoXml}</code></a>
          {' · '}{reaisCda(a.posicao?.valor)} · etapa {a.etapa}, confiança {String(a.confianca).toLowerCase()}
          {a.concordanciaHistorico === 'ATRIBUTOS_MUDARAM' && ' (o título mudou de quantidade ou taxa desde o trimestre anterior)'}</small></span>)}</td>
    <td {...b.cel('Setor')}>{d.setores.join(', ')}</td>
    <td {...b.cel('Região')}>{d.regioes.join(', ')}</td>
    <td {...b.cel('Garantia')}>{d.garantias.join(', ') || 'Não informada'}</td>
  </tr>;
}

function Tabela({ lista, inicio, rotulo, ligacao, sparklines, papeis = false, ...comum }) {
  const b = atributosDeBloco(papeis);
  return <TabelaDados rotulo={rotulo} densa blocos={papeis}>
      <thead {...b.grupo}><tr {...b.linha}>
        <th scope="col" className="fixa" {...b.col}>Devedor (relatório)</th>
        <th scope="col" className="numero" {...b.col}>Valor (R$ mi)</th>
        <th scope="col" className="numero" {...b.col}>% do PL</th>
        {sparklines && <th scope="col" {...b.col}>% do PL por trimestre</th>}
        <th scope="col" {...b.col}>Origem no relatório</th>
        {ligacao?.mesmoMes && <th scope="col" {...b.col}>Divergência</th>}
        <th scope="col" {...b.col}>Securitizadora/emissor na CDA</th>
        <th scope="col" {...b.col}>Setor</th>
        <th scope="col" {...b.col}>Região</th>
        <th scope="col" {...b.col}>Garantia</th>
      </tr></thead>
      <tbody {...b.grupo}>{lista.map((d, i) => <Linha key={d.chave} d={d} posicao={inicio + i + 1} ligacao={ligacao}
        sparklines={sparklines} b={b} {...comum} />)}</tbody>
    </TabelaDados>;
}

/** A tabela de todos os devedores, sem a seção em volta: a alternativa em tabela da lista visual (app/ousado). */
export function TabelaDeDevedores({ exposicao, livro, sparklines = null, rotulo = 'Todos os devedores', papeis = false }) {
  const lista = ordenar(exposicao.devedores);
  const casas = { valor: casasDaColuna(lista.map(d => d.valorMilhoes), { minimo: 1 }),
    pl: casasDaColuna(lista.map(d => d.percentualPl), { minimo: 1 }) };
  return <Tabela lista={lista} inicio={0} rotulo={rotulo} ligacao={exposicao.ligacao} livro={livro}
    competenciaExposicao={exposicao.competencia} relatorio={exposicao.relatorio} casas={casas} sparklines={sparklines}
    ancora={'/divergencias?competencia=' + exposicao.competencia} papeis={papeis} />;
}

/** Barras dos maiores devedores do relatório, com a fonte. Na home fica no topo da página (abertura). */
export function GraficoDosMaiores({ exposicao, livro, fonte }) {
  const total = exposicao.devedores.length;
  return <DevedoresMaiores titulo={`${Math.min(VISIVEIS, total)} maiores exposições em ${competencia(exposicao.competencia)}, por % do PL`}
    competencia={exposicao.competencia} itens={devedoresDaExposicao(exposicao, livro)} limite={VISIVEIS} fonte={fonte}
    nota="% do PL e R$ como impressos no relatório. É a exposição informada pela gestora, isto é, quanto o fundo tem aplicado; não é uma estimativa do que o fundo vai receber. Divergência é a palavra escrita ao lado da barra; textura marca ligação à CDA de confiança média ou baixa. Não é nota de risco." />;
}

/**
 * estado: modo da consulta ('api' | 'sem-api' | 'ausente' | 'erro'); exposicao: GET /exposicao/{AAAA-MM}; livro:
 * GET /divergencias da CDA ligada; meses: relatórios aceitos; sparklines: { meses, series, escala } ou null.
 */
export default function Devedores({ estado, exposicao, livro, meses, selecionada, sparklines, todos = false, grafico = true }) {
  const cabecalho = <div className="secao-cab">
    <h2 id="titulo-devedores">Quem deve ao fundo?</h2>
    {exposicao && <span className="data-base">Relatório Gerencial <strong>{competencia(exposicao.competencia)}</strong>
      {exposicao.ligacao ? <> · CDA <strong>{competencia(exposicao.ligacao.competenciaCda)}</strong></> : ' · sem CDA'}</span>}
  </div>;
  if (!exposicao) return <section id="devedores" className="secao pergunta" aria-labelledby="titulo-devedores">
    {cabecalho}
    <Aviso>{estado === 'sem-api'
      ? 'A exposição por devedor vem da API do projeto, que não está configurada aqui. Nenhum devedor é mostrado sem fonte.'
      : estado === 'ausente' ? 'Não há Relatório Gerencial aceito nesta competência. Nenhum valor foi estimado.'
        : 'Não foi possível consultar a exposição por devedor agora. Nenhuma amostra foi usada no lugar.'}</Aviso>
  </section>;
  const lista = ordenar(exposicao.devedores);
  const { relatorio, ligacao } = exposicao;
  const resposta = respostaQuemDeve(exposicao);
  // Mesma precisão em toda a coluna, nas duas tabelas (maiores e demais), sem perder casa impressa.
  const casas = { valor: casasDaColuna(lista.map(d => d.valorMilhoes), { minimo: 1 }),
    pl: casasDaColuna(lista.map(d => d.percentualPl), { minimo: 1 }) };
  const comum = { ligacao, livro, competenciaExposicao: exposicao.competencia, relatorio, casas, sparklines,
    ancora: '/divergencias?competencia=' + exposicao.competencia };
  const fonte = <LinhaDeFonte documento="Relatório Gerencial" url={relatorio.url} id={relatorio.documentoId}
    competencia={exposicao.competencia} coletadoEm={relatorio.coletadoEm} />;
  return <section id="devedores" className="secao pergunta" aria-labelledby="titulo-devedores">
    {cabecalho}
    {resposta && <p className="resposta"><strong className="num-resposta">{resposta.total} nomes no relatório</strong>{' '}
      em {competencia(exposicao.competencia)}, entre devedores e fundos investidos. A maior exposição, <a href={'/devedor/' + resposta.maior.chave}>
      {resposta.maior.nome}</a>, tem {pontos(resposta.maior.percentualPl)} do PL ({milhoes(resposta.maior.valorMilhoes)}).</p>}
    {resposta && !todos && lista[0].linhas[0] && <div className="origem-exemplo">
      <PainelOrigem rotulo="De onde vem este número" descricao={'endereço da linha de ' + lista[0].nome + ' no relatório'}
        origem={origemDaLinha(lista[0].linhas[0], relatorio, exposicao.competencia)} extras={ativosComoCampos(lista[0])} /></div>}
    {meses.length > 1 && <form className="tools" method="get" action={todos ? '/devedores' : grafico ? '/#devedores' : '/#panorama'}>
      <div><label htmlFor="competencia">Competência (mês a que o relatório se refere)</label>
        <select id="competencia" name="competencia" defaultValue={selecionada}>
          {meses.map(m => <option key={m.competencia} value={m.competencia}>
            {competencia(m.competencia)}{m.temCda ? ' (com CDA)' : ''}</option>)}
        </select></div>
      <button type="submit" className="botao">Consultar</button>
    </form>}
    {!ligacao ? <Aviso>Não há conciliação com CDA até este mês: o relatório é mostrado sem ligação ao ativo.</Aviso>
      : !ligacao.mesmoMes && <Aviso role="note"><strong>Mês sem CDA.</strong> Valores do relatório de{' '}
        {competencia(exposicao.competencia)}; a ligação ao ativo vem da{' '}
        <a href={ligacao.cda.url} target="_blank" rel="noreferrer">CDA de {competencia(ligacao.competenciaCda)}</a>, o último
        trimestre com CDA{todos ? ', e não acompanha o que mudou depois dele. Devedor que entrou depois fica sem ativo ligado' : ''}.</Aviso>}
    {grafico ? <GraficoDosMaiores exposicao={exposicao} livro={livro} fonte={fonte} />
      : <p className="legenda">O gráfico dos {Math.min(VISIVEIS, lista.length)} maiores está no <a href="#panorama">topo da página</a>.</p>}
    {todos && <>
    <h3>Os {lista.length} nomes do relatório, com a origem de cada linha</h3>
    <p className="legenda">A lista segue o quadro de exposição do{' '}
      <a href={relatorio.url} target="_blank" rel="noreferrer">Relatório Gerencial de {competencia(exposicao.competencia)}</a>
. O documento {relatorio.documentoId} está no Fundos.NET, sistema em que os fundos publicam os documentos. Valor e % do PL
      abrem o documento na página da linha;
      "p. N, linha M" abre o endereço completo da linha.{sparklines && <> <EscalaDaSparkline escala={sparklines.escala}
        competencias={sparklines.meses} /></>}</p>
    <Tabela lista={lista} inicio={0}
      rotulo="Todas as exposições por nome" {...comum} />
    </>}
    {!todos && <p className="mais"><a href={'/devedores?competencia=' + exposicao.competencia}>
      As exposições por nome em {competencia(exposicao.competencia)}</a>, cada uma com a página e a linha do relatório
      (&quot;ver origem&quot;). A lista traz também a securitizadora declarada na CDA (empresa que emite o título), o setor, a
      garantia e o % do PL por trimestre.</p>}
    {todos && exposicao.linhasSemDevedor?.length > 0 && <p className="legenda">Linhas sem devedor (caixa e equivalentes):{' '}
      {exposicao.linhasSemDevedor.map((l, i) => <span key={l.ordem}>{i > 0 && '; '}
        <a href={linkPagina(l.origem)} target="_blank" rel="noreferrer">{l.setor}</a> {milhoes(l.valorMilhoes)}</span>)}.</p>}
    {todos && fonte}
    {todos && <p className="legenda">Securitizadora/emissor é quem a CDA declara como emissor do título; não é o devedor. Etapa e
      confiança dizem como a linha do relatório foi ligada à posição da CDA. Provisão para perda (valor que o fundo separa
      porque pode não receber tudo): o texto do relatório
      ainda não é extraído. Consulte o documento de cada mês.
      {ligacao?.mesmoMes ? ' Divergência: "Sim" quando o relatório e a CDA discordam sobre a linha (detalhe no livro de divergências).'
        : ' A coluna de divergência só aparece em mês com CDA.'}</p>}
  </section>;
}
