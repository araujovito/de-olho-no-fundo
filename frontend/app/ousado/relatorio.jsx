// Direção Z, "Relatório" (docs/design/direcoes-2026-12.md, "Rodada 3"). Referência: a linguagem de um relatório mensal
// de gestora (cabeçalho corrido, seções numeradas, ficha técnica em linhas rótulo | valor, tabela densa com cabeçalho
// em faixa, "Fonte:" pequena no pé de cada bloco, faixa de números). Identidade própria: Public Sans 300/400/500,
// petróleo e um ocre só para situação de crédito; nada da marca, da cor ou da fonte da gestora.
// Peças de servidor, sem estado: funcionam sem JavaScript.
import TabelaDados, { ColunaNumero } from '../componentes/TabelaDados';
import { GLOSSARIO } from '../glossario.mjs';
import { devedoresDaExposicao } from '../graficos/index.mjs';
import { competencia, linkPagina, milhoes, ordenar, pontos } from '../devedores.mjs';
import { rotuloDoSelo } from './situacao.mjs';

/** Link discreto para a fonte: sublinhado fino e claro, cheio no foco e no hover. */
export function Q({ href, rotulo, children }) {
  if (!href) return <span className="num-ausente">{children}</span>;
  return <a className="zq" href={href} target="_blank" rel="noreferrer" aria-label={rotulo}>{children}</a>;
}

/** Linha corrida no topo do conteúdo, como o cabeçalho de página de um relatório. */
export function Corrido({ dados }) {
  return <p className="z-corrido"><span>Carteira Aberta · RURA11</span><span>{dados}</span></p>;
}

/** Seção numerada (o número vem do CSS, na ordem do índice). */
export function Secao({ id, titulo, canto, children, className = '' }) {
  return <section id={id} className={'z-secao ' + className} aria-labelledby={'titulo-' + id}>
    <div className="z-secao-cab"><h2 id={'titulo-' + id}>{titulo}</h2>{canto && <p className="z-canto">{canto}</p>}</div>
    {children}
  </section>;
}

/** "Fonte:" pequena no pé do bloco. partes: [{ texto, href }] */
export function Fonte({ partes, nota }) {
  const ok = partes.filter(Boolean);
  if (!ok.length) return null;
  return <p className="linha-fonte z-fonte">Fonte: {ok.map((p, i) => <span key={i}>{i > 0 && '; '}
    {p.href ? <a href={p.href} target="_blank" rel="noreferrer">{p.texto}</a> : p.texto}</span>)}{nota && <>. {nota}</>}</p>;
}

/** Selo de situação discreto: quadradinho + texto, com a data e o link para o documento. */
export function SeloZ({ s }) {
  const classe = 'zs zs-' + s.nivel + (s.provavel ? ' zs-provavel' : '');
  const texto = <>{s.texto}{s.provavel && ', vínculo provável'} <span className="zs-quando">{s.quando}</span></>;
  return s.href ? <a className={classe} href={s.href} target="_blank" rel="noreferrer" aria-label={rotuloDoSelo(s).replace(' · vínculo provável', ', vínculo provável')}>{texto}</a>
    : <span className={classe}>{texto}</span>;
}

/** Faixa de números-chave no pé de um bloco, separados por filete vertical. itens: [{ rotulo, valor, unidade }] */
export function Numeros({ itens, rotulo }) {
  return <dl className="z-numeros" aria-label={rotulo}>{itens.map(i => <div key={i.rotulo}>
    <dt>{i.rotulo}</dt><dd><span className="z-numero">{i.valor}</span>{i.unidade && <span className="z-unidade"> {i.unidade}</span>}</dd>
  </div>)}</dl>;
}

const UF_NAO = 'UF não informada';
/** UFs da linha como impressas ("GO - TO"), ou "UF não informada". */
export const ufDe = d => (d.regioes?.length ? d.regioes.join(' / ') : UF_NAO);

function taxaDe(d) {
  const t = [...new Set((d.linhas ?? []).filter(l => l.indexador || Number.isFinite(l.taxa))
    .map(l => [l.indexador, Number.isFinite(l.taxa) ? l.taxa.toLocaleString('pt-BR') + '%' : null].filter(Boolean).join(' ')))];
  if (!t.length) return 'Não informada';
  return t.length === 1 ? t[0] : `${t.length} taxas (uma por linha)`;
}

/** Explica as siglas dos tipos de instrumento que aparecem na tabela, antes dela (regra das siglas). */
export function LegendaDosTipos({ devedores }) {
  const tipos = [...new Set(devedores.flatMap(d => d.instrumentos ?? []))].filter(t => GLOSSARIO[t]?.tipo === 'sigla');
  const temCdi = devedores.some(d => (d.linhas ?? []).some(l => /CDI/.test(l.indexador ?? '')));
  return <p className="z-legenda">{tipos.length > 0 && <>Tipos: {tipos.map((t, i) => <span key={t}>{i > 0 && '; '}{t} ({GLOSSARIO[t].curta})</span>)}. </>}
    {temCdi && <>Taxa: CDI (taxa de juros de referência entre bancos) mais o percentual ao ano. </>}
    Barra: % do PL na mesma escala para todos, a partir do zero.</p>;
}

const ORDENS = {
  pl: { rotulo: '% do PL', f: (a, b) => (b.percentualPl ?? -Infinity) - (a.percentualPl ?? -Infinity) },
  nome: { rotulo: 'Devedor', f: (a, b) => String(a.nome).localeCompare(String(b.nome), 'pt-BR') },
  setor: { rotulo: 'Setor', f: (a, b) => String(a.setores?.[0] ?? '~').localeCompare(String(b.setores?.[0] ?? '~'), 'pt-BR') },
  uf: { rotulo: 'UF', f: (a, b) => ufDe(a).localeCompare(ufDe(b), 'pt-BR') },
};
export const ordemValida = o => (Object.hasOwn(ORDENS, o) ? o : 'pl');

/**
 * Tabela densa de devedores: posição pelo valor, devedor, % do PL (link discreto para a página da linha), barra
 * (SVG com nome acessível), R$, situação, setor, UF, garantia, tipo e taxa. ordenar: { ordem, href(o) } liga a ordenação
 * por link (sem JavaScript); sem ele, a ordem é a do valor.
 */
export function TabelaZ({ exposicao, livro, selos, limite, rotulo, ordenacao, resumida = false }) {
  const porValor = ordenar(exposicao.devedores);
  const posicao = new Map(porValor.map((d, i) => [d.chave, i + 1]));
  const ordem = ordenacao ? ordemValida(ordenacao.ordem) : 'pl';
  const lista = (ordem === 'pl' ? porValor : [...porValor].sort((a, b) => ORDENS[ordem].f(a, b) || posicao.get(a.chave) - posicao.get(b.chave)))
    .slice(0, limite ?? undefined);
  const extras = new Map(devedoresDaExposicao(exposicao, livro).map(i => [i.chave, i]));
  const escala = Math.max(1, Math.ceil(Math.max(0, ...porValor.map(d => d.percentualPl).filter(Number.isFinite))));
  const comp = competencia(exposicao.competencia);
  const Cab = ({ o, children, className }) => {
    if (!ordenacao || !ORDENS[o]) return <th scope="col" role="columnheader" className={className}>{children}</th>;
    const ativa = ordem === o;
    return <th scope="col" role="columnheader" className={className} aria-sort={ativa ? (o === 'pl' ? 'descending' : 'ascending') : undefined}>
      {ativa ? <>{children} <span aria-hidden="true">▾</span></> : <a href={ordenacao.href(o)}>{children}<span className="so-leitor">: ordenar por esta coluna</span></a>}</th>;
  };
  return <div className="z-tabela-devedores"><TabelaDados rotulo={rotulo} papeis>
    <caption className="so-leitor">{rotulo}, Relatório Gerencial {comp}{ordem !== 'pl' ? ', em ordem de ' + ORDENS[ordem].rotulo : ''}</caption>
    <thead role="rowgroup"><tr role="row">
      <th scope="col" role="columnheader" className="numero fixa-n">Nº</th>
      <Cab o="nome" className="fixa">Devedor</Cab>
      <Cab o="pl" className="numero">% do PL</Cab>
      <th scope="col" role="columnheader" className="z-col-barra"><span className="so-leitor">Barra de </span>0 a {escala}%</th>
      <ColunaNumero titulo="Valor" unidade="R$ mi" role="columnheader" />
      <th scope="col" role="columnheader">Situação</th>
      <Cab o="setor">Setor</Cab>
      <Cab o="uf">UF</Cab>
      <th scope="col" role="columnheader">Garantia</th>
      {!resumida && <><th scope="col" role="columnheader">Tipo</th><th scope="col" role="columnheader">Taxa</th></>}
    </tr></thead>
    <tbody role="rowgroup">{lista.map(d => {
      const origem = d.linhas?.[0]?.origem;
      const href = linkPagina(origem);
      const e = extras.get(d.chave);
      const fraca = e?.confianca && e.confianca !== 'ALTA';
      const meus = selos?.get(d.chave) ?? [];
      const temPl = Number.isFinite(d.percentualPl);
      const w = temPl ? Math.min(100, (d.percentualPl / escala) * 100) : 0;
      return <tr key={d.chave} role="row" className={meus.some(s => s.nivel !== 'registro') ? 'z-atencao' : undefined}>
        <td role="cell" className="numero fixa-n">{posicao.get(d.chave)}</td>
        <th scope="row" role="rowheader" className="fixa"><a href={'/devedor/' + d.chave}>{d.nome}</a></th>
        <td role="cell" className="numero">{temPl ? <Q href={href} rotulo={`${pontos(d.percentualPl)} do PL: abrir o Relatório Gerencial ${comp} na página ${origem?.pagina}`}>{pontos(d.percentualPl)}</Q>
          : <span className="num-ausente">Não informado</span>}</td>
        <td role="cell" className="z-col-barra">{temPl && <svg className="zb" role="img" viewBox="0 0 100 8" preserveAspectRatio="none"
          aria-label={`Barra: ${pontos(d.percentualPl)} do PL${fraca ? ', ligação à CDA de confiança ' + (e.confianca === 'MEDIA' ? 'média' : 'baixa') : ''}`}>
          <rect width="100" height="8" className="zb-trilho" />
          <rect width={w.toFixed(2)} height="8" className={fraca ? 'zb-fraca' : 'zb-barra'} />
        </svg>}</td>
        <td role="cell" className="numero">{Number.isFinite(d.valorMilhoes) ? d.valorMilhoes.toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 }) : 'Não informado'}</td>
        <td role="cell" className="z-sit">{meus.length ? meus.map(s => <SeloZ key={s.texto + s.quando} s={s} />)
          : e?.divergencia ? <span className="zs zs-registro">Divergência: {e.divergencia}</span> : <span className="z-traco">–</span>}</td>
        <td role="cell" className="z-setor">{d.setores?.join(' · ') || 'Não informado'}</td>
        <td role="cell" className={d.regioes?.length ? undefined : 'num-ausente'}>{ufDe(d)}</td>
        <td role="cell" className="z-setor">{d.garantias?.join(' · ') || 'Não informada'}</td>
        {!resumida && <><td role="cell">{d.instrumentos?.join(' · ') || 'Não informado'}</td><td role="cell" className="z-setor">{taxaDe(d)}</td></>}
      </tr>;
    })}</tbody>
  </TabelaDados></div>;
}

// Grade de UFs (aproximação da posição no mapa do Brasil): [coluna, linha], 1 a 6 × 1 a 8.
const GRADE = {
  RR: [2, 1], AP: [4, 1], AM: [2, 2], PA: [3, 2], MA: [4, 2], CE: [5, 2], RN: [6, 2],
  AC: [1, 3], RO: [2, 3], TO: [3, 3], PI: [4, 3], PE: [5, 3], PB: [6, 3],
  MT: [2, 4], GO: [3, 4], BA: [4, 4], SE: [5, 4], AL: [6, 4],
  MS: [2, 5], DF: [3, 5], MG: [4, 5], ES: [5, 5], SP: [3, 6], RJ: [4, 6], PR: [3, 7], SC: [3, 8], RS: [2, 8],
};
const DEGRAUS = [0, 1, 3, 6, 10];
const degrau = v => (v > 0 ? DEGRAUS.filter(d => v >= d).length : 0);

/**
 * Exposição por UF. Só devedor com uma UF entra no mapa; devedor com mais de uma UF ("GO - TO") ou "Diversas" fica
 * numa lista à parte, como impresso, porque o relatório não divide o valor entre as UFs. Devedor sem UF aparece como
 * "UF não informada", nunca some. A soma é dos percentuais impressos, sem recálculo.
 */
export function MapaUF({ exposicao, fonte }) {
  const lista = ordenar(exposicao.devedores);
  const uma = new Map(), varias = new Map();
  const semUf = { soma: 0, n: 0 };
  for (const d of lista) {
    if (!d.regioes?.length) { semUf.n++; if (Number.isFinite(d.percentualPl)) semUf.soma += d.percentualPl; continue; }
    const r = d.regioes.join(' / ');
    const alvo = Object.hasOwn(GRADE, r) ? uma : varias;
    const atual = alvo.get(r) ?? { soma: 0, n: 0, falta: 0 };
    if (Number.isFinite(d.percentualPl)) atual.soma += d.percentualPl; else atual.falta++;
    atual.n++;
    alvo.set(r, atual);
  }
  const fmt = v => pontos(Math.round(v * 10) / 10);
  const ufs = [...uma].sort((a, b) => b[1].soma - a[1].soma);
  const outras = [...varias].sort((a, b) => b[1].soma - a[1].soma);
  return <>
    <div className="z-mapa-bloco">
      <div className="z-mapa" aria-hidden="true">{Object.entries(GRADE).map(([uf, [c, l]]) => {
        const v = uma.get(uf)?.soma ?? 0;
        return <span key={uf} className={'z-uf z-d' + degrau(v)} style={{ gridColumn: c, gridRow: l }}
          data-uf={uf} data-v={v > 0 ? fmt(v) : ''} />;
      })}</div>
      <div className="z-mapa-tabela">
        <TabelaDados rotulo="Exposição por UF, só devedores com uma UF" densa>
          <thead><tr><th scope="col">UF</th><ColunaNumero titulo="% do PL" unidade="soma" /><ColunaNumero titulo="Devedores" /></tr></thead>
          <tbody>{ufs.map(([uf, x]) => <tr key={uf}><th scope="row">{uf}</th><td className="numero">{fmt(x.soma)}</td><td className="numero">{x.n}</td></tr>)}</tbody>
        </TabelaDados>
        <p className="z-legenda z-escala" aria-hidden="true">{[['z-d1', 'até 1%'], ['z-d2', '1 a 3%'], ['z-d3', '3 a 6%'], ['z-d4', '6 a 10%'],
          ['z-d5', '10% ou mais']].map(([c, t]) => <span key={c}><span className={'z-uf-amostra ' + c} />{t}</span>)}</p>
      </div>
    </div>
    <h3 className="z-h3">Mais de uma UF, como impresso</h3>
    <p className="z-legenda">O relatório não divide o valor entre as UFs; por isso estes devedores ficam fora do mapa.</p>
    <ul className="z-lista-uf">{outras.map(([r, x]) => <li key={r}><span>{r}</span><span className="numero">{fmt(x.soma)}</span>
      <span className="z-n">{x.n} {x.n === 1 ? 'devedor' : 'devedores'}</span></li>)}
      <li><span>{UF_NAO}</span><span className="numero">{semUf.n ? fmt(semUf.soma) : '–'}</span><span className="z-n">{semUf.n} {semUf.n === 1 ? 'devedor' : 'devedores'}</span></li>
    </ul>
    {fonte}
  </>;
}
