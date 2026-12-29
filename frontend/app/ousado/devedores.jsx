// /devedores nas direções da rodada 2: a lista visual é a vista principal (barra de % do PL, chips de setor, UF e
// instrumento, selos de situação); a tabela densa com a origem de cada linha continua na página, como alternativa,
// num <details>.
//   X (Manchete): número grande, uma lista só, do maior ao menor.
//   Y (Dossiê): faixa marinho com os números; antes da lista, os devedores com situação informada em cartões (o cartão
//     existe porque carrega um fato de crédito com data e fonte); depois, todos em linhas de razão.
import Aviso from '../componentes/Aviso';
import { TabelaDeDevedores } from '../devedores.jsx';
import { competencia, linkPagina, milhoes, ordenar, pontos } from '../devedores.mjs';
import { LegendaDaLista, ListaDeDevedores, ListaDeNotas, Ref, SeloSituacao } from './pecas';

function Form({ d, todos }) {
  if (!(d.meses?.length > 1)) return null;
  return <form className="tools" method="get" action={todos}>
    <div><label htmlFor="competencia">Competência do relatório</label>
      <select id="competencia" name="competencia" defaultValue={d.selecionada}>
        {d.meses.map(m => <option key={m.competencia} value={m.competencia}>{competencia(m.competencia)}{m.temCda ? ' (com CDA)' : ''}</option>)}
      </select></div>
    <button type="submit" className="botao">Consultar</button>
  </form>;
}

function AvisoCda({ exposicao }) {
  const { ligacao } = exposicao;
  if (!ligacao) return <Aviso>Não há conciliação com CDA até este mês: o relatório é mostrado sem ligação ao ativo.</Aviso>;
  if (ligacao.mesmoMes) return null;
  return <Aviso role="note"><strong>Mês sem CDA.</strong> Valores do relatório de {competencia(exposicao.competencia)}; a ligação ao
    ativo vem da <a href={ligacao.cda.url} target="_blank" rel="noreferrer">CDA de {competencia(ligacao.competenciaCda)}</a>, o
    último trimestre com CDA, e não acompanha o que mudou depois dele.</Aviso>;
}

function Tabela({ exposicao, livro, sparklines }) {
  return <details className="como-tabela" id="tabela">
    <summary>Ver como tabela: valor, % do PL por trimestre, origem de cada linha, ativo na CDA, setor e garantia</summary>
    <TabelaDeDevedores exposicao={exposicao} livro={livro} sparklines={sparklines} />
  </details>;
}

function Rodape({ exposicao, notas, fonte }) {
  return <>
    {exposicao.linhasSemDevedor?.length > 0 && <p className="legenda">Linhas sem devedor (caixa e equivalentes):{' '}
      {exposicao.linhasSemDevedor.map((l, i) => <span key={l.ordem}>{i > 0 && '; '}
        <a href={linkPagina(l.origem)} target="_blank" rel="noreferrer">{l.setor}</a> {milhoes(l.valorMilhoes)}</span>)}
      <Ref notas={notas} fonte={fonte} />.</p>}
    <p className="legenda">Selos: o que a carta da gestora (Relatório Gerencial) ou a DF de 30/06/2026 informam sobre o devedor, com a
      data; &quot;vínculo provável&quot; quando a DF não nomeia o devedor e a ligação ao nome do relatório vem de valor, taxa e
      histórico. Não é nota de risco nem lista completa de casos; o <a href="/risco">painel de crédito</a> traz o texto de cada caso.</p>
    <ListaDeNotas notas={notas} />
  </>;
}

const fonteDo = e => ({ documento: 'Relatório Gerencial', url: e.relatorio?.url, id: e.relatorio?.documentoId,
  competencia: e.competencia, coletadoEm: e.relatorio?.coletadoEm });

export function DevedoresX({ d, livro, selos, notas, sparklines }) {
  const e = d.exposicao;
  const fonte = fonteDo(e);
  const comp = competencia(e.competencia);
  const comSelo = ordenar(e.devedores).filter(x => selos.get(x.chave)?.length).length;
  return <>
    <section className="abre abre-x" aria-labelledby="titulo-devs">
      <h1 id="titulo-devs" className="abre-titulo"><span className="abre-kicker">RURA11 · exposição por devedor</span>
        <span className="abre-display">{e.devedores.length} devedores</span></h1>
      <p className="abre-deck">no Relatório Gerencial de {comp}<Ref notas={notas} fonte={fonte} />, do maior ao menor.
        {' '}{comSelo} têm situação informada pela gestora ou provisão na DF.</p>
      <p className="abre-sub"><a href={'/?competencia=' + e.competencia + '#panorama'}>Voltar à ficha do RURA11</a> ·{' '}
        <a href="/risco">Painel de crédito</a> · <a href="#tabela">Ver como tabela</a></p>
      <Form d={d} todos="/devedores" />
      <AvisoCda exposicao={e} />
    </section>
    <section className="bloco-lista" aria-labelledby="titulo-lista">
      <h2 id="titulo-lista" className="so-leitor">Lista dos devedores</h2>
      <LegendaDaLista exposicao={e} />
      <ListaDeDevedores exposicao={e} livro={livro} selos={selos} variante="x" rotulo={'Devedores em ' + comp} />
      <Tabela exposicao={e} livro={livro} sparklines={sparklines} />
      <Rodape exposicao={e} notas={notas} fonte={fonte} />
    </section>
  </>;
}

export function DevedoresY({ d, livro, selos, notas, sparklines }) {
  const e = d.exposicao;
  const fonte = fonteDo(e);
  const comp = competencia(e.competencia);
  const lista = ordenar(e.devedores);
  const emCaso = lista.filter(x => (selos.get(x.chave) ?? []).some(s => s.nivel !== 'registro'));
  const top10 = e.top10?.maiores === 10 ? e.top10.percentualPl : null;
  return <>
    <section className="abre abre-y" aria-labelledby="titulo-devs">
      <div className="faixa-dossie"><div className="faixa-dossie-in">
        <p className="abre-kicker">RURA11 · exposição por devedor · <a href={'/?competencia=' + e.competencia + '#panorama'}>ficha do RURA11</a></p>
        <h1 id="titulo-devs" className="abre-titulo">Devedores do RURA11</h1>
        <dl className="kpis">
          <div><dt>Devedores no Relatório Gerencial de {comp}<Ref notas={notas} fonte={fonte} /></dt><dd>{e.devedores.length}</dd></div>
          <div><dt>Com situação informada nas cartas da gestora</dt><dd>{emCaso.length}</dd></div>
          <div><dt>Do PL com os 10 maiores</dt><dd>{Number.isFinite(top10) ? pontos(top10) : 'não informado'}</dd></div>
        </dl>
      </div></div>
    </section>
    <div className="abre-corpo">
      <Form d={d} todos="/devedores" />
      <AvisoCda exposicao={e} />
      {emCaso.length > 0 && <section className="casos-y" aria-labelledby="titulo-casos">
        <h2 id="titulo-casos">Em acompanhamento nas cartas da gestora</h2>
        <ul className="cartoes">{emCaso.map(x => {
          const meus = selos.get(x.chave);
          const caso = meus.find(s => s.nivel !== 'registro');
          return <li key={x.chave} className={'cartao cartao-' + caso.nivel}>
            <p className="cartao-nome"><a href={'/devedor/' + x.chave}>{x.nome}</a></p>
            <p className="cartao-num">{pontos(x.percentualPl)} do PL <span className="dev-mi">{milhoes(x.valorMilhoes)}</span></p>
            <p className="cartao-selos">{meus.map(s => <SeloSituacao key={s.texto + s.quando} s={s} />)}</p>
            <p className="cartao-fato">{caso.detalhe}</p>
          </li>;
        })}</ul>
      </section>}
      <section className="bloco-lista" aria-labelledby="titulo-lista">
        <h2 id="titulo-lista">Todos os {lista.length}, do maior ao menor</h2>
        <LegendaDaLista exposicao={e} />
        <p className="razao-cab" aria-hidden="true"><span>Devedor · setor, UF, instrumento e situação</span><span>% do PL · R$</span><span>% do PL, na escala comum</span></p>
        <ListaDeDevedores exposicao={e} livro={livro} selos={selos} variante="y" rotulo={'Devedores em ' + comp} />
        <Tabela exposicao={e} livro={livro} sparklines={sparklines} />
        <Rodape exposicao={e} notas={notas} fonte={fonte} />
      </section>
    </div>
  </>;
}
