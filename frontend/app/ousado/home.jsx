// Abertura da home nas direções da rodada 2. A primeira tela responde a uma pergunta ("quem deve ao fundo?") com um
// número grande e a lista dos maiores devedores em largura total, com rótulos do tamanho do texto. As fontes saem do
// meio da leitura: cada número continua sendo link para o documento (página da linha), e um marcador [n] leva à nota
// de fonte no fim da página.
//   X (Manchete): página de jornal de dados; título em serifa, número de 64 px, lista larga, uma coluna.
//   Y (Dossiê): faixa marinho com três números (devedores, 10 maiores, PL) e a lista em linhas de razão logo abaixo.
import BotaoLista from '../componentes/BotaoLista';
import { NotaAuditoria, numerosDaAnalise } from '../abertura.mjs';
import { competencia } from '../componentes/formato.mjs';
import { Sigla } from '../glossario.mjs';
import { LegendaDaLista, ListaDeDevedores, Ref } from './pecas';

/** Número com a fonte (link com o documento e a data-base no nome acessível), ou "não informado". */
function N({ n }) {
  if (!n?.href) return <span className="num-ausente">{n?.texto ?? 'não informado'}</span>;
  return <a className="num-fonte" href={n.href} target="_blank" rel="noreferrer" aria-label={n.rotulo}>{n.texto}</a>;
}

function FormCompetencia({ meses, selecionada }) {
  if (!(meses?.length > 1)) return null;
  return <form className="tools abre-form" method="get" action="/#panorama">
    <div><label htmlFor="competencia">Competência do relatório</label>
      <select id="competencia" name="competencia" defaultValue={selecionada}>
        {meses.map(m => <option key={m.competencia} value={m.competencia}>{competencia(m.competencia)}{m.temCda ? ' (com CDA)' : ''}</option>)}
      </select></div>
    <button type="submit" className="botao">Consultar</button>
  </form>;
}

function fontesDoTopo(exposicao, informe, modoInforme) {
  return {
    rel: { documento: 'Relatório Gerencial', url: exposicao.relatorio?.url, id: exposicao.relatorio?.documentoId,
      competencia: exposicao.competencia, coletadoEm: exposicao.relatorio?.coletadoEm },
    inf: informe ? { documento: modoInforme === 'amostra' ? 'Informe Mensal FIAGRO (amostra)' : 'Informe Mensal FIAGRO',
      url: informe.fonteUrl, origem: 'CVM', competencia: informe.competencia, coletadoEm: informe.coletadoEm } : null,
  };
}

/** Frase sobre a CDA: a carteira trimestral não é a do mês do relatório. */
function FraseCda({ n }) {
  if (!n.competenciaCda) return 'Não há carteira declarada (CDA) ligada a este relatório.';
  return n.mesmoMesCda ? 'A carteira declarada à CVM (CDA) é do mesmo mês.'
    : <>A carteira declarada à <Sigla s="CVM" /> (<Sigla s="CDA" />, trimestral) mais recente é de {competencia(n.competenciaCda)};{' '}
      {competencia(n.competencia)} não tem CDA.</>;
}

function Resto({ exposicao, n, notas, f, meses, selecionada }) {
  const comp = competencia(exposicao.competencia);
  return <>
    <p className="abre-mais"><a href={'/devedores?competencia=' + exposicao.competencia}>Os {exposicao.devedores.length} devedores
      de {comp}, com a origem de cada linha</a></p>
    <FormCompetencia meses={meses} selecionada={selecionada} />
    <p className="abre-texto">
      {n.caixa && <>A maior linha sem devedor é {n.caixa.nome}, com <N n={n.caixa.pl} /> do PL<Ref notas={notas} fonte={f.rel} />. </>}
      O patrimônio líquido informado à Comissão de Valores Mobiliários em{' '}
      {n.competenciaInforme ? competencia(n.competenciaInforme) : 'competência não informada'} é de <N n={n.pl} />
      {f.inf && <Ref notas={notas} fonte={f.inf} />}. <FraseCda n={n} /></p>
    <NotaAuditoria exposicao={exposicao} />
    <p className="legenda aviso-legal">Não é recomendação de investimento nem avaliação de crédito. O site mostra o que os
      documentos oficiais declaram, com a fonte; não dá nota de risco e não mostra preço de bolsa. Os selos de situação dizem o
      que a carta da gestora ou a DF informam, com a data.</p>
  </>;
}

export function AberturaX({ exposicao, informe, modoInforme, livro, selos, notas, meses, selecionada, item }) {
  const n = numerosDaAnalise(exposicao, informe);
  const f = fontesDoTopo(exposicao, informe, modoInforme);
  const comp = competencia(exposicao.competencia);
  return <section id="panorama" className="abre abre-x" aria-labelledby="titulo-panorama">
    <h1 id="titulo-panorama" className="abre-titulo"><span className="abre-kicker">RURA11 · Itaú Asset Rural Fiagro</span>
      <span className="abre-display"><N n={n.devedores} /> devedores</span></h1>
    <p className="abre-deck">no Relatório Gerencial de {comp}<Ref notas={notas} fonte={f.rel} />. Os 10 maiores somam{' '}
      <N n={n.top10} /> do patrimônio líquido (<Sigla s="PL" />){n.maior && <>; o maior, <a href={'/devedor/' + n.maior.chave}>{n.maior.nome}</a>,
      tem <N n={n.maior.pl} /></>}.</p>
    <p className="abre-sub"><Sigla s="Fiagro" />: fundo do agronegócio com cotas em bolsa. <BotaoLista item={item} /></p>
    <figure className="abre-figura">
      <figcaption className="abre-figtit">Os 10 maiores devedores, por % do PL</figcaption>
      <ListaDeDevedores exposicao={exposicao} livro={livro} limite={10} selos={selos} variante="x"
        rotulo={'10 maiores devedores em ' + comp} />
      <LegendaDaLista exposicao={exposicao} />
    </figure>
    <Resto exposicao={exposicao} n={n} notas={notas} f={f} meses={meses} selecionada={selecionada} />
  </section>;
}

export function AberturaY({ exposicao, informe, modoInforme, livro, selos, notas, meses, selecionada, item }) {
  const n = numerosDaAnalise(exposicao, informe);
  const f = fontesDoTopo(exposicao, informe, modoInforme);
  const comp = competencia(exposicao.competencia);
  return <section id="panorama" className="abre abre-y" aria-labelledby="titulo-panorama">
    <div className="faixa-dossie"><div className="faixa-dossie-in">
      <p className="abre-kicker"><Sigla s="Fiagro" /> · Itaú Asset Rural Fiagro · <BotaoLista item={item} /></p>
      <h1 id="titulo-panorama" className="abre-titulo">RURA11: quem deve ao fundo</h1>
      <dl className="kpis">
        <div><dt>Devedores no Relatório Gerencial de {comp}<Ref notas={notas} fonte={f.rel} /></dt>
          <dd><N n={n.devedores} /></dd></div>
        <div><dt>Do patrimônio líquido (<Sigla s="PL" />) com os 10 maiores</dt><dd><N n={n.top10} /></dd></div>
        <div><dt>Patrimônio líquido no Informe Mensal de {n.competenciaInforme ? competencia(n.competenciaInforme) : '–'}
          {f.inf && <Ref notas={notas} fonte={f.inf} />}</dt><dd><N n={n.pl} /></dd></div>
      </dl>
    </div></div>
    <div className="abre-corpo">
      <h2 className="abre-figtit" id="titulo-maiores">Os 10 maiores, por % do PL{n.maior && <span className="abre-figsub">O maior,{' '}
        <a href={'/devedor/' + n.maior.chave}>{n.maior.nome}</a>, tem <N n={n.maior.pl} /></span>}</h2>
      <ListaDeDevedores exposicao={exposicao} livro={livro} limite={10} selos={selos} variante="y"
        rotulo={'10 maiores devedores em ' + comp} />
      <LegendaDaLista exposicao={exposicao} />
      <Resto exposicao={exposicao} n={n} notas={notas} f={f} meses={meses} selecionada={selecionada} />
    </div>
  </section>;
}
