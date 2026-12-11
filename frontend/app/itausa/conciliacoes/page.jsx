// Conciliações da holding (fase I9 sobre a I3): participação, equivalência e proventos em caixa, cada comparação com
// as etapas, a evidência de cada número (documento, página ou linha), a diferença, a tolerância declarada e o estado.
// A diferença é mostrada como veio, nunca corrigida; a causa só aparece quando um documento a declara, com o trecho.
// As etapas são uma lista numerada, não uma tabela: não rolam de lado em tela nenhuma.
import Moldura from '../../moldura';
import { consultar } from '../../api.mjs';
import { direcaoDaPagina } from '../../ousado/direcao.mjs';
import { ultimaColeta } from '../../componentes/coleta.mjs';
import { API, ROTAS_HOLDING, ancoraDe, conciliacaoNoPeriodo, data, dataValida, gruposDeConciliacao, resumoDosEstados,
  textoDoEstado, tituloDe, valorEmTexto } from '../holding-dados.mjs';
import { AberturaHolding, AvisoDaApi, Num, Origem, SeloEstado, TermosDaPagina } from '../holding-blocos';
import '../holding.css';

export const dynamic = 'force-dynamic';
export const metadata = {
  title: 'Conciliações da Itaúsa',
  description: 'Participação, equivalência patrimonial e proventos da Itaúsa comparados entre FRE, nota explicativa, dados da CVM e relatório do RI, com etapa, evidência e estado.',
  alternates: { canonical: ROTAS_HOLDING.conciliacoes },
  robots: { index: false, follow: false },
};

function Diferenca({ c }) {
  const d = valorEmTexto(c.diferenca), t = valorEmTexto(c.tolerancia);
  return <p className="z-itausa-nota">
    <SeloEstado estado={c.estado}>{textoDoEstado(c.estado)}</SeloEstado>{' '}
    Diferença: {d.ausente ? d.texto.toLowerCase() : <strong>{d.texto}</strong>}
    {c.diferenca?.motivo && <span data-origem="api"> ({c.diferenca.motivo})</span>}.{' '}
    Tolerância: {t.ausente ? t.texto.toLowerCase() : t.texto}
    {c.tolerancia?.motivo && <span data-origem="api"> ({c.tolerancia.motivo})</span>}.
  </p>;
}

function Bloco({ c }) {
  const id = ancoraDe(c);
  return <article className="z-itausa-conc" id={id} aria-labelledby={'t-' + id}>
    <h3 id={'t-' + id}>{tituloDe(c)}</h3>
    <Diferenca c={c} />
    {c.etapas?.length > 0 ? <ol className="z-itausa-etapas" aria-label="Etapas">{c.etapas.map(e => <li key={e.ordem}>
      <div className="z-itausa-etapa-desc"><span data-origem="api">{e.descricao}</span>
        {e.data && <small> · data {data(e.data)}</small>}</div>
      <div className="z-itausa-etapa-valor"><Num n={e.valor} />
        {e.valor?.origem ? <Origem origem={e.valor.origem} prefixo="Evidência" />
          : e.valor?.estado === 'calculado' && e.valor?.motivo && <small className="z-itausa-formula" data-origem="api">{e.valor.motivo}</small>}</div>
    </li>)}</ol> : <p className="z-itausa-nota">Sem etapas: não há comparação a fazer.</p>}
    {c.causas?.length > 0 && <div className="z-itausa-causas">
      <p className="z-itausa-nota">Causa declarada no documento, citada como está:</p>
      {c.causas.map((x, k) => <div key={k}><blockquote data-origem="api">“{x.texto}”</blockquote><Origem origem={x.origem} prefixo="Trecho" /></div>)}
    </div>}
    {c.observacao && <p className="z-itausa-nota" data-origem="api">{c.observacao}</p>}
  </article>;
}

export default async function PaginaConciliacoes({ searchParams }) {
  const parametros = await searchParams;
  const solicitada = parametros?.periodo;
  const periodo = dataValida(solicitada);
  const consulta = solicitada && !periodo ? { modo: 'data-invalida' } : consultar(API.conciliacoes(periodo));
  const [r, direcao] = await Promise.all([consulta, direcaoDaPagina(parametros)]);
  const resposta = conciliacaoNoPeriodo(r, periodo);
  const z = direcao === 'z';
  const d = resposta.modo === 'api' ? resposta.dados : null;
  const grupos = d ? gruposDeConciliacao(d) : [];
  const secoes = d ? [['#resumo', 'Resumo'], ...grupos.filter(g => g.itens.length).map(g => ['#' + g.tipo, g.titulo]),
    ['#verificacoes', 'Verificações']] : [];
  return <Moldura atualizacao={ultimaColeta(d?.importadoEm)} pagina="itausa" secoes={secoes} direcao={z ? 'z' : null}>
    <div className={'z-itausa' + (z ? ' z-itausa-z' : '')}>
      <AberturaHolding atual={ROTAS_HOLDING.conciliacoes} chapeu="Itaúsa · motor da holding" titulo="Conciliações da holding"
        resumo="O mesmo número em dois documentos, lado a lado. Quando eles diferem, a diferença fica à vista, com a causa só se um documento a declara."
        datas={d ? `Período ${data(d.periodo)} · importado em ${data(d.importadoEm?.slice(0, 10))}` : null} />
      <p className="z-itausa-legenda">Fontes: o FRE (Formulário de Referência, cadastro anual da companhia), a nota
        explicativa do ITR (Informações Trimestrais) e os arquivos de dados abertos da CVM (Comissão de Valores
        Mobiliários). Do outro lado, o relatório do RI (relações com investidores), sempre rotulado
        &quot;gerencial, RI&quot;. A tolerância é o arredondamento de quem imprime o número. PL é o patrimônio líquido da investida; CNPJ, o número de
        registro na Receita Federal.</p>
      <TermosDaPagina termos={['DFC', 'p.p.', 'equivalência', 'valor justo']} />
      {!d ? <><AvisoDaApi modo={resposta.modo} oque="As conciliações" />
        {solicitada && <p><a href={ROTAS_HOLDING.conciliacoes + (z ? '?direcao=z' : '')}>Ver o último período disponível</a></p>}</> : <>
        {d.periodosDisponiveis?.length > 1 && <form className="z-itausa-form" method="get" action={ROTAS_HOLDING.conciliacoes}>
          <div><label htmlFor="periodo">Período</label>
            <select id="periodo" name="periodo" defaultValue={d.periodo}>{d.periodosDisponiveis.map(p =>
              <option key={p} value={p}>{data(p)}</option>)}</select></div>
          {z && <input type="hidden" name="direcao" value="z" />}
          <button type="submit" className="botao">Consultar</button>
        </form>}
        <section id="resumo" className="z-itausa-secao" aria-labelledby="titulo-resumo">
          <h2 id="titulo-resumo">Resumo: {d.conciliacoes.length} comparações em {data(d.periodo)}</h2>
          <ul className="z-itausa-resumo-estados">{resumoDosEstados(d).map(e => <li key={e.estado}>
            <strong>{e.n ?? e.contadas}</strong>{e.texto}{' '}<small className="z-itausa-nota">{e.descricao}</small></li>)}</ul>
          <ul className="z-itausa-nota">{d.avisos?.map(a => <li key={a} data-origem="api">{a}</li>)}</ul>
        </section>
        {grupos.filter(g => g.itens.length).map(g => <section key={g.tipo} id={g.tipo} className="z-itausa-secao"
          aria-labelledby={'titulo-' + g.tipo}>
          <h2 id={'titulo-' + g.tipo}>{g.titulo}</h2>
          <p>{g.descricao}</p>
          {g.tipo === 'proventos' && <p>Os dois lados são caixa do período. Proventos por competência, contados pelos meses a que se referem, estão em{' '}
            <a href={ROTAS_HOLDING.proventos}>Proventos</a>, num bloco separado: caixa e competência não se somam.</p>}
          {g.itens.map(c => <Bloco key={ancoraDe(c)} c={c} />)}
        </section>)}
        <section id="verificacoes" className="z-itausa-secao" aria-labelledby="titulo-verificacoes">
          <h2 id="titulo-verificacoes">Verificações da importação</h2>
          <p>Regras que o importador confere antes de gravar. Uma regra bloqueante reprovada barra a importação inteira.
            {' '}{d.verificacoes?.every(v => v.aprovada) ? `As ${d.verificacoes.length} passaram.`
              : `${d.verificacoes?.filter(v => !v.aprovada).length ?? 0} não passaram.`}</p>
          <details className="z-itausa-details"><summary>Ver as {d.verificacoes?.length ?? 0} regras</summary>
            <ul className="z-itausa-versoes">{d.verificacoes?.map(v => <li key={v.regra}>
              <code>{v.regra}</code> ({v.gravidade}, {v.aprovada ? 'aprovada' : 'reprovada'}): <span data-origem="api">{v.detalhe}</span></li>)}</ul>
          </details>
        </section>
      </>}
    </div>
  </Moldura>;
}
