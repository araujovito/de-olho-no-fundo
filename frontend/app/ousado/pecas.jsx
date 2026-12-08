// Peças das direções da rodada 2 (app/ousado): selo de situação, chips, nota de fonte numerada e a lista visual de
// devedores (barra de % do PL em HTML, no lugar do SVG, para o rótulo ter o tamanho do texto da página).
// Tudo é componente de servidor, sem estado: funciona sem JavaScript.
import { montarLinhaDeFonte } from '../componentes/formato.mjs';
import { devedoresDaExposicao } from '../graficos/index.mjs';
import { competencia, linkPagina, milhoes, ordenar, pontos } from '../devedores.mjs';
import { rotuloDoSelo } from './situacao.mjs';

/** Selo de situação: palavra + forma; link para a fonte quando há. */
export function SeloSituacao({ s }) {
  const classe = 'sit sit-' + s.nivel + (s.provavel ? ' sit-provavel' : '');
  const texto = <>{s.texto}{s.provavel && <span className="sit-mod"> · vínculo provável</span>}
    {s.quando && <span className="sit-quando"> {s.quando}</span>}</>;
  return s.href ? <a className={classe} href={s.href} target="_blank" rel="noreferrer" aria-label={rotuloDoSelo(s)}>{texto}</a>
    : <span className={classe}>{texto}</span>;
}

export const Chips = ({ itens }) => itens.filter(Boolean).map((c, i) => <span key={c + i} className="chip">{c}</span>);

/**
 * Notas de fonte numeradas da página: `nota(props)` registra a fonte (mesmas props do LinhaDeFonte) e devolve o
 * número; a mesma fonte não ganha dois números. Uma lista por página, criada no componente da página (sem estado
 * global entre requisições).
 */
export function criarNotas() {
  const lista = [];
  const nota = props => {
    const chave = [props.documento, props.id, props.competencia, props.url].join('|');
    let i = lista.findIndex(n => n.chave === chave);
    if (i < 0) { lista.push({ chave, props }); i = lista.length - 1; }
    return i + 1;
  };
  return { lista, nota };
}

/** Marcador [n] no texto: link para a nota, com o documento e a data-base no nome acessível. */
export function Ref({ notas, fonte }) {
  const n = notas.nota(fonte);
  const rotulo = `Fonte ${n}: ${fonte.documento}${fonte.competencia ? ' ' + competencia(fonte.competencia) : ''}`;
  return <sup className="ref"><a href={'#nota-' + n} aria-label={rotulo}>{n}</a></sup>;
}

/** Lista das notas de fonte, no fim da página. */
export function ListaDeNotas({ notas, id = 'notas', titulo = 'Fontes desta página' }) {
  if (!notas.lista.length) return null;
  return <section id={id} className="notas" aria-labelledby={id + '-titulo'}>
    <h2 id={id + '-titulo'}>{titulo}</h2>
    <ol>{notas.lista.map((n, i) => <li key={n.chave} id={'nota-' + (i + 1)}>
      {montarLinhaDeFonte(n.props).map((p, j) => <span key={p.chave}>{j > 0 && ' · '}{p.rotulo}:{' '}
        {p.href ? <a href={p.href} target="_blank" rel="noreferrer">{p.texto}</a> : p.texto}
        {p.chave === 'fonte' && p.detalhe && <> ({p.detalhe}{p.id && <> <code>{p.id}</code></>})</>}</span>)}
    </li>)}</ol>
  </section>;
}

/** Escala comum da lista: do zero ao próximo inteiro acima do maior % (barra sempre a partir do zero). */
export function escalaDaLista(devedores) {
  const max = Math.max(0, ...devedores.map(d => d.percentualPl).filter(Number.isFinite));
  return Math.max(1, Math.ceil(max));
}

/**
 * Lista visual de devedores: posição, nome, barra de % do PL (escala comum, do zero), valor como impresso (link para a
 * página da linha no relatório), chips de setor/UF/instrumento e selos de situação. variante: 'x' (uma linha por
 * devedor, barra larga sob o nome) ou 'y' (linha de razão: tudo numa linha no computador).
 */
export function ListaDeDevedores({ exposicao, livro, limite, selos, variante = 'x', rotulo, inicio = 0 }) {
  const todos = ordenar(exposicao.devedores);
  const lista = todos.slice(inicio, limite ? inicio + limite : undefined);
  const extras = new Map(devedoresDaExposicao(exposicao, livro).map(i => [i.chave, i]));
  const escala = escalaDaLista(todos);
  const comp = competencia(exposicao.competencia);
  return <ol className={'devs devs-' + variante} start={inicio + 1} aria-label={rotulo}>
    {lista.map(d => {
      const origem = d.linhas?.[0]?.origem;
      const href = linkPagina(origem);
      const e = extras.get(d.chave);
      const fraca = e?.confianca && e.confianca !== 'ALTA';
      const meus = selos?.get(d.chave) ?? [];
      const temPl = Number.isFinite(d.percentualPl);
      return <li key={d.chave} className={'dev' + (meus.some(s => s.nivel !== 'registro') ? ' dev-atencao' : '')}>
        <p className="dev-nome"><a href={'/devedor/' + d.chave}>{d.nome}</a></p>
        <p className="dev-num">{temPl && href ? <a href={href} target="_blank" rel="noreferrer"
          aria-label={`${pontos(d.percentualPl)} do PL: abrir o Relatório Gerencial ${comp} na página ${origem?.pagina}`}>{pontos(d.percentualPl)}</a>
          : <span className="num-ausente">{temPl ? pontos(d.percentualPl) : '% do PL não informado'}</span>}
          <span className="dev-mi">{milhoes(d.valorMilhoes)}</span></p>
        <span className="dev-trilho" aria-hidden="true">{temPl && <span className={'dev-barra' + (fraca ? ' dev-barra-fraca' : '')}
          style={{ '--v': Math.min(100, (d.percentualPl / escala) * 100).toFixed(2) + '%' }} />}</span>
        <p className="dev-meta"><Chips itens={[...(d.setores ?? []), ...(d.regioes ?? []), ...(d.instrumentos ?? [])]} />
          {fraca && <span className="dev-nota">ligação à CDA de confiança {e.confianca === 'MEDIA' ? 'média' : 'baixa'}</span>}
          {e?.divergencia && <span className="selo selo-divergencia"><span>Divergência: {e.divergencia}</span></span>}
          {meus.map(s => <SeloSituacao key={s.texto + s.quando} s={s} />)}</p>
      </li>;
    })}
  </ol>;
}

/** Escala e legenda da lista, uma vez, acima dela. */
export function LegendaDaLista({ exposicao }) {
  const escala = escalaDaLista(exposicao.devedores);
  return <p className="devs-legenda">% do PL como impresso no Relatório Gerencial de {competencia(exposicao.competencia)};
    barras na mesma escala, de 0 a {escala}%. Exposição informada pela gestora, não estimativa de perda. Barra listrada:
    ligação à CDA de confiança média ou baixa.</p>;
}
