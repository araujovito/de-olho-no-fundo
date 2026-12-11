// /itausa: visão geral da holding. Os números da carteira, do desconto, das conciliações e do caixa de proventos vêm
// da API (soma das partes, conciliações e cadeia, docs/ROTEIRO-itausa.md, seção 3); sem resposta da API, cada bloco
// mostra o aviso neutro e nenhum número no lugar. A ponte do recorrente ao contábil, o comparativo 3T25 × 3T26 e os
// marcos do portfólio continuam no recorte documental conferido (dados.mjs), com a página de cada fonte. Números do
// RI levam o rótulo "gerencial, RI".
import Moldura from '../moldura.jsx';
import { consultar } from '../api.mjs';
import { direcaoDaPagina } from '../ousado/direcao.mjs';
import { Abertura, HistoricoEmpresa, MarcosPortfolio, Referencia, dinheiro } from './blocos.jsx';
import { COLETA, EMPRESAS, ITAUSA } from './dados.mjs';
import { ROTA, ponte, urlDaEmpresa } from './modelo.mjs';
import { historicoDaEmpresa, MARCOS } from './historico.mjs';
import { API, ROTAS_HOLDING, cadeiaValida, conciliacoesValidas, data, etapa, linhasDaCadeia, partesDaSoma, pesoNoValorLiquido,
  resumoDosEstados, quadroNaData, valorEmTexto, ancoraDe, tituloDe, textoDoEstado } from './holding-dados.mjs';
import { COMPETENCIA, ORIGEM_COMPETENCIA } from './holding-competencia.mjs';
import { consultarCaixaDeProventos } from './proventos-periodo.mjs';
import { AvisoDaApi, NavHolding, Num, NumComOrigem, Origem, SeloEstado, TermosDaPagina } from './holding-blocos';
import './itausa.css';
import './holding.css';

export const dynamic = 'force-dynamic';
export const metadata = {
  title: 'Itaúsa e investidas',
  description: 'Valor das participações, cadeia societária, conciliações entre documentos e proventos da Itaúsa, com a fonte de cada número.',
  alternates: { canonical: ROTA },
  robots: { index: false, follow: false },
};

const SECOES = [
  ['#portfolio', 'Investidas'], ['#cadeia', 'Cadeia societária'], ['#conciliacoes', 'Conciliações'], ['#governanca', 'Governança'],
  ['#recorrencia', 'Lucro e ajustes'], ['#caixa', 'Proventos'], ['#desconto', 'Valor e desconto'],
  ['#historico', '3T25 × 3T26'], ['#estrategia', 'Estratégia'],
];
const DATAS_DO_QUADRO = ['2026-09-30', '2026-10-30'];

function Investidas({ soma, modo, fre }) {
  const porChave = new Map((soma ? partesDaSoma(soma) : []).filter(e => e.tipo === 'investida').map(e => [e.investida?.chave, e]));
  const linhas = EMPRESAS.map(emp => ({ emp, e: porChave.get(emp.id) ?? null }))
    .sort((a, b) => (b.e?.valor?.valor ?? -Infinity) - (a.e?.valor?.valor ?? -Infinity));
  return <section className="ita-secao" id="portfolio" aria-labelledby="titulo-portfolio">
    <header className="ita-cab"><div><p className="ita-chapeu">{soma ? 'Quadro de ' + data(soma.data) + ' · gerencial, RI' : 'Quadro do RI'}</p>
      <h2 id="titulo-portfolio">Sete investidas, sete análises</h2></div>
      {soma && <div><strong><Num n={soma.valorLiquido} /></strong><small>Valor líquido do portfólio (soma refeita)</small></div>}</header>
    {!soma && <AvisoDaApi modo={modo} oque="O valor das participações" />}
    <p>As barras mostram quanto cada participação pesa no valor líquido do portfólio, um cálculo desta página. O
      percentual de capital detido é outra medida e tem a própria data-base (dia a que o número se refere).</p>
    <ul className="ita-investidas z-itausa-investidas">{linhas.map(({ emp, e }) => {
      const peso = e ? pesoNoValorLiquido(e, soma) : null;
      const naFre = fre.get(emp.id);
      return <li key={emp.id}>
        <div><a href={urlDaEmpresa(emp.id)}>{emp.nome}</a><small>{emp.setor}</small></div>
        <div className="z-itausa-barra" aria-hidden="true">{Number.isFinite(peso?.valor)
          && <span style={{ width: Math.max(0, Math.min(100, peso.valor)) + '%' }} />}</div>
        <span className="z-itausa-peso">{peso ? <Num n={peso} casas={2} /> : <span className="z-itausa-ausente">Sem dado</span>}</span>
        <p className="z-itausa-sub">{e ? <>Valor <Num n={e.valor} />, participação <Num n={e.participacao} /> no RI (data-base{' '}
          {data(e.dataBase)})</> : 'Valor e participação no RI: sem resposta do servidor de dados do projeto'}
          {naFre ? <> · FRE: <Num n={naFre} /> (entregue em {data(naFre.origem?.entregaEm)})</> : null}</p>
      </li>;
    })}</ul>
    {soma && <>
      {partesDaSoma(soma).filter(x => x.tipo === 'ajuste').map(x => <p key={x.ordem} className="ita-nota">{x.rotulo}: <Num n={x.valor} />
        {x.nota && <> (<span data-origem="api">{x.nota}</span>)</>}.</p>)}
      <Origem origem={soma.valorLiquidoPublicado?.valor?.origem} prefixo="Quadro" />
      <p className="ita-nota z-itausa-mais"><a href={ROTAS_HOLDING.somaDasPartes}>Abrir a soma das partes, linha a linha</a></p>
    </>}
  </section>;
}

function Cadeia({ cadeia, modo }) {
  const v = cadeia?.vigente;
  const linhas = cadeia ? linhasDaCadeia(cadeia) : [];
  const indiretas = linhas.filter(l => l.indiretas.length);
  return <section className="ita-secao" id="cadeia" aria-labelledby="titulo-cadeia">
    <p className="ita-chapeu">FRE (Formulário de Referência), cadastro anual entregue à CVM (Comissão de Valores Mobiliários)</p>
    <h2 id="titulo-cadeia">Cadeia societária</h2>
    {!cadeia ? <AvisoDaApi modo={modo} oque="A cadeia societária" /> : <>
      <p>A Itaúsa declara {linhas.length} sociedades no FRE {v.dataReferencia?.slice(0, 4)}, versão {v.versao}, entregue em{' '}
        {data(v.entregaEm)}. {indiretas.length ? <>{indiretas.map(l => l.nome).join(' e ')} também são alcançadas por um caminho
          indireto; a participação efetiva desse caminho é cálculo e não se soma à direta.</> : null}</p>
      <p className="ita-nota z-itausa-mais"><a href={ROTAS_HOLDING.cadeia}>Abrir a cadeia societária, com diagrama e tabela</a></p>
    </>}
  </section>;
}

function Conciliacoes({ conc, modo }) {
  const diferentes = conc ? conc.conciliacoes.filter(c => /^divergente/.test(c.estado)) : [];
  return <section className="ita-secao" id="conciliacoes" aria-labelledby="titulo-conciliacoes">
    <p className="ita-chapeu">{conc ? 'Período ' + data(conc.periodo) : 'Motor da holding'}</p>
    <h2 id="titulo-conciliacoes">Conciliações entre documentos</h2>
    {!conc ? <AvisoDaApi modo={modo} oque="As conciliações" /> : <>
      <p>Participação, equivalência e proventos em caixa, comparados entre o FRE, a nota explicativa, os dados abertos e o
        relatório do RI (relações com investidores). São {conc.conciliacoes.length} comparações.</p>
      <ul className="z-itausa-resumo-estados">{resumoDosEstados(conc).map(e => <li key={e.estado}>
        <strong>{e.n ?? e.contadas}</strong>{e.texto}</li>)}</ul>
      {diferentes.length > 0 && <>
        <h3>Onde as fontes diferem</h3>
        <ul>{diferentes.map(c => <li key={ancoraDe(c)}><a href={ROTAS_HOLDING.conciliacoes + '#' + ancoraDe(c)}>{tituloDe(c)}</a>:{' '}
          <Num n={c.diferenca} /> <SeloEstado estado={c.estado}>{textoDoEstado(c.estado)}</SeloEstado></li>)}</ul>
      </>}
      <p className="ita-nota z-itausa-mais"><a href={ROTAS_HOLDING.conciliacoes}>Abrir as conciliações, com etapas e evidência</a></p>
    </>}
  </section>;
}

function Proventos({ caixa, modo }) {
  const lado = (rotulo, c) => <div><dt>{rotulo}</dt><dd>{c ? <>
    <NumComOrigem n={etapa(c, 1)?.valor} /><small>DFC (demonstração dos fluxos de caixa) individual, CVM</small>
    <NumComOrigem n={etapa(c, 2)?.valor} /><small>Fluxo de caixa do RI · gerencial, RI</small>
  </> : <span className="z-itausa-ausente">{`Sem dado de caixa para ${COMPETENCIA.periodo}`}</span>}</dd></div>;
  return <section className="ita-secao" id="caixa" aria-labelledby="titulo-caixa">
    <p className="ita-chapeu">Holding · {COMPETENCIA.periodo}</p><h2 id="titulo-caixa">Proventos: caixa e competência</h2>
    <p>Caixa conta o provento quando o dinheiro entra ou sai. Competência conta pelos meses a que ele se refere. As duas
      medidas ficam separadas e não se somam.</p>
    <h3>Caixa</h3>
    {!caixa ? <AvisoDaApi modo={modo} oque={`O caixa de proventos em ${COMPETENCIA.periodo}`} />
      : <dl className="ita-resumo">{lado('Recebido das investidas', caixa.recebidos)}{lado('Pago aos acionistas', caixa.pagos)}</dl>}
    <h3>Competência · gerencial, RI</h3>
    <dl className="ita-resumo">
      <div><dt>{COMPETENCIA.recebidos.rotulo}</dt><dd><Num n={COMPETENCIA.recebidos.total[0]} /></dd></div>
      <div><dt>{COMPETENCIA.pagos.rotulo}</dt><dd><Num n={COMPETENCIA.pagos.total[0]} /></dd></div>
    </dl>
    <Origem origem={ORIGEM_COMPETENCIA} />
    <p className="ita-nota z-itausa-mais"><a href={ROTAS_HOLDING.proventos}>Abrir proventos, investida por investida</a></p>
  </section>;
}

function Desconto({ somas, modo }) {
  const validas = somas.filter(Boolean);
  return <section className="ita-secao" id="desconto" aria-labelledby="titulo-desconto">
    <p className="ita-chapeu">Quadros do RI · gerencial, RI</p>
    <h2 id="titulo-desconto">Desconto da holding por data</h2>
    <p>Desconto é 1 menos o valor de mercado da Itaúsa dividido pelo valor líquido do portfólio. Cada data usa só
      números do mesmo quadro. O site não usa preço da bolsa.</p>
    {!validas.length ? <AvisoDaApi modo={modo} oque="O desconto" /> : <dl className="ita-resumo">{validas.map(s => <div key={s.data}>
      <dt>{data(s.data)}</dt>
      <dd><Num n={s.desconto} casas={2} />
        <small>Mercado: {valorEmTexto(s.valorMercadoHolding?.valor).texto} · Portfólio: {valorEmTexto(s.valorLiquido).texto}</small>
        <Origem origem={s.valorMercadoHolding?.valor?.origem} prefixo="Quadro" />
      </dd>
    </div>)}</dl>}
    {validas.length > 0 && <p className="ita-nota">A sensibilidade de cada linha, rotulada como cálculo e não como projeção, está na{' '}
      <a href={ROTAS_HOLDING.somaDasPartes}>soma das partes</a>.</p>}
  </section>;
}

export default async function PaginaItausa({ searchParams }) {
  const parametros = await searchParams;
  const [somaSet, somaOut, conc, cadeia, proventos, direcao] = await Promise.all([
    ...DATAS_DO_QUADRO.map(d => consultar(API.somaDasPartes(d))), consultar(API.conciliacoes()), consultar(API.cadeia()),
    consultarCaixaDeProventos(), direcaoDaPagina(parametros)]);
  const z = direcao === 'z';
  const ok = (r, valida) => (r.modo === 'api' && valida(r.dados) ? r.dados : null);
  const modo = r => (r.modo === 'api' ? 'erro' : r.modo);
  const [quadroSet, quadroOut] = [somaSet, somaOut].map((r, i) => quadroNaData(r, DATAS_DO_QUADRO[i]));
  const [set, out, cc, cd] = [quadroSet.dados, quadroOut.dados, ok(conc, conciliacoesValidas), ok(cadeia, cadeiaValida)];
  // Participação declarada no FRE da Itaúsa, por investida (chave das fichas), para mostrar ao lado do RI.
  const fre = new Map();
  for (const l of cd ? linhasDaCadeia(cd) : []) {
    const emp = EMPRESAS.find(e => e.nome && l.nome.startsWith(e.nome));
    if (emp) fre.set(emp.id, l.direta);
  }
  const p = ponte();
  return <Moldura atualizacao={COLETA} pagina="itausa" secoes={SECOES} direcao={z ? 'z' : null}>
    <article className={'ita-piloto z-itausa' + (z ? ' z-itausa-z' : '')}>
      <Abertura titulo="Itaúsa e investidas" linha="Pesquisa de companhias · ITSA3 / ITSA4"
        resumo="O que cada negócio vale, como a holding se liga a ele e o que os documentos dizem sobre lucro e caixa." />
      <NavHolding atual={ROTAS_HOLDING.inicio} />
      <TermosDaPagina termos={['RI', 'ITR', '3T26', '9M26', 'p.p.', 'equivalência', 'valor justo']} />
      <Investidas soma={out} modo={modo(quadroOut)} fre={fre} />
      <Cadeia cadeia={cd} modo={modo(cadeia)} />
      <Conciliacoes conc={cc} modo={modo(conc)} />
      <section className="ita-secao" id="governanca" aria-labelledby="titulo-governanca">
        <p className="ita-chapeu">FRE, CGVN, VLMO e recompras, formulários entregues à CVM</p>
        <h2 id="titulo-governanca">Governança</h2>
        <p>Quem controla a Itaúsa e cada investida com registro na CVM, com quem elas contratam e quanto pagam aos órgãos
          de administração. A tela traz ainda o auditor, as práticas do código de governança, as ações de controladores e
          administradores somadas por cargo e os programas de recompra. Pessoas físicas aparecem só somadas.</p>
        <p className="ita-nota z-itausa-mais"><a href={ROTAS_HOLDING.governanca}>Abrir a governança da Itaúsa e das investidas</a></p>
      </section>

      <section className="ita-secao" id="recorrencia" aria-labelledby="titulo-recorrencia">
        <p className="ita-chapeu">Resultado do 3T26 · gerencial, RI · divulgado em {ITAUSA.publicado}</p>
        <h2 id="titulo-recorrencia">Do recorrente ao contábil</h2>
        <dl className="ita-resumo">
          <div><dt>Recorrente divulgado</dt><dd>{dinheiro(ITAUSA.resultado.recorrente)}</dd></div>
          <div><dt>Itens não recorrentes divulgados</dt><dd>{dinheiro(p.ajusteOficial)}</dd></div>
          <div><dt>Lucro contábil atribuível</dt><dd>{dinheiro(ITAUSA.resultado.contabil)}</dd></div>
        </dl>
        <details className="ita-ponte"><summary>Ver itens já excluídos do recorrente</summary>
          <dl>{ITAUSA.naoRecorrente.map(([nome, valor]) => <div key={nome}><dt>{nome}</dt><dd>{dinheiro(valor)}</dd></div>)}</dl>
          <p>{p.conciliado ? 'O recorrente mais esses itens fecha com o lucro contábil.' : 'A soma não fecha com o lucro contábil divulgado.'}</p>
          <Referencia fonte={ITAUSA.resultado.fonte} />
        </details>
        <h3>Efeitos que ficaram dentro do recorrente divulgado</h3>
        <ul className="ita-ajustes">{ITAUSA.ajustesDentro.map(({ nome, classe, valor, fonte }) => <li key={nome}>
          <strong>{nome}</strong> · {dinheiro(valor)} <small>{classe}</small><Referencia fonte={fonte} />
        </li>)}</ul>
        <p className="ita-destaque"><strong>{dinheiro(p.sensibilidade)}</strong> na sensibilidade que retira só esses dois
          efeitos. O valor oficial continua {dinheiro(ITAUSA.resultado.recorrente)}. A sensibilidade não é lucro normalizado
          completo nem caixa.</p>
        <Referencia fonte={ITAUSA.resultado.fonte} />
      </section>

      <Proventos caixa={proventos.caixa} modo={proventos.modo} />
      <Desconto somas={[set, out]} modo={modo(quadroOut)} />
      <HistoricoEmpresa linhas={historicoDaEmpresa('itausa')} />
      <MarcosPortfolio marcos={MARCOS} />
    </article>
  </Moldura>;
}
