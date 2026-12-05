// 4b. Como um devedor evoluiu: %PL mês a mês em degraus. O mês sem relatório aceito (ou fora da série) quebra a
// linha e leva rótulo; nunca é desenhado como zero.
import { h, Figura, Tabela, Hachura, Texto, useIdGrafico } from './figura.mjs';
import { caminhoDegraus, casasDoPasso, competencia, competenciaCurta, linear, numero, pct, proximoMes,
  ticks, trechos, lacunas, mesesEntre, larguraTexto } from './base.mjs';

const SITUACAO = {
  PRESENTE: 'no relatório',
  AUSENTE: 'fora do relatório',
  SEM_RELATORIO: 'sem relatório aceito',
  SEM_DADO: 'sem dado na resposta',
};

/**
 * Meses contínuos do primeiro ao último, na ordem. Mês que a resposta não traz vira SEM_DADO (sem valor), para a
 * lacuna aparecer em vez de os vizinhos se ligarem.
 */
export function mesesContinuos(pontos) {
  const lista = [...(pontos ?? [])].filter(p => p && typeof p.competencia === 'string')
    .sort((a, b) => a.competencia.localeCompare(b.competencia));
  if (lista.length === 0) return [];
  const porMes = new Map(lista.map(p => [p.competencia, p]));
  const saida = [];
  for (let c = lista[0].competencia; c <= lista.at(-1).competencia; c = proximoMes(c)) {
    const p = porMes.get(c);
    saida.push(p ? { ...p, valor: p.situacao === 'PRESENTE' && Number.isFinite(p.percentualPl) ? p.percentualPl : null }
      : { competencia: c, situacao: 'SEM_DADO', valor: null });
    if (saida.length > 600) break;
  }
  return saida;
}

/**
 * @param {object} props
 * @param {string} props.nome devedor
 * @param {Array<{competencia: string, situacao: 'PRESENTE'|'AUSENTE'|'SEM_RELATORIO', percentualPl?: number,
 *   valorMilhoes?: number, motivo?: string}>} props.pontos como /devedores/{chave}/linha-do-tempo
 */
export function LinhaDoTempoDevedor({ nome, pontos, titulo, fonte, nota, mostrarTitulo = true, maximo }) {
  const id = useIdGrafico('linhadotempo');
  const meses = mesesContinuos(pontos);
  if (meses.length === 0) return null;
  const partes = trechos(meses);
  const buracos = lacunas(meses);
  const presentes = meses.filter(m => m.valor !== null);
  const ultimo = presentes.at(-1);
  const descricao = `${nome}: % do PL de ${competencia(meses[0].competencia)} a ${competencia(meses.at(-1).competencia)}. `
    + (ultimo ? `Último valor: ${pct(ultimo.valor, 1)} em ${competencia(ultimo.competencia)}. ` : 'Nenhum mês com valor. ')
    + (buracos.length ? `Meses sem valor: ${buracos.map(b => b.de === b.ate ? competencia(meses[b.de].competencia)
      : `${competencia(meses[b.de].competencia)} a ${competencia(meses[b.ate].competencia)}`).join(', ')}.` : 'Sem lacunas.');

  const desenho = (largura, ids) => {
    const compacto = largura < 500;
    const esquerda = 36, direita = compacto ? 8 : 16, topo = 22, alturaPlot = compacto ? 150 : 180;
    const n = meses.length;
    const sx = linear([0, n], [esquerda, largura - direita]);
    const passoMes = sx(1) - sx(0);
    const t = ticks(0, maximo ?? Math.max(...presentes.map(m => m.valor), 0.1), 4);
    const sy = linear([0, t.at(-1)], [topo + alturaPlot, topo]);
    const conteudo = [h('defs', { key: 'd' }, h(Hachura, { id: ids.padrao + '-h', angulo: 45, passo: 6 }))];
    t.forEach((v, k) => {
      conteudo.push(h('line', { key: 'g' + k, x1: esquerda, x2: largura - direita, y1: sy(v), y2: sy(v),
        stroke: 'var(--cor-filete)', strokeWidth: 1 }));
      conteudo.push(h(Texto, { key: 'gt' + k, x: esquerda - 6, y: sy(v), tam: 12, ancora: 'end', classe: 'gf-t2' },
        numero(v, casasDoPasso(t[1] - t[0])) + '%'));
    });
    // lacunas: faixa com hachura e a palavra, do tamanho dos meses que faltam
    buracos.forEach((b, k) => {
      const x0 = sx(b.de), x1 = sx(b.ate + 1);
      const situacoes = new Set(meses.slice(b.de, b.ate + 1).map(m => m.situacao));
      const rotulo = situacoes.size === 1 ? SITUACAO[[...situacoes][0]] : 'sem valor';
      conteudo.push(h('rect', { key: 'l' + k, x: x0 + 1, y: topo, width: Math.max(1, x1 - x0 - 2), height: alturaPlot,
        fill: `url(#${ids.padrao}-h)`, fillOpacity: 0.55, 'data-marca': 'lacuna' },
      h('title', null, `${competencia(meses[b.de].competencia)}${b.ate > b.de ? ' a ' + competencia(meses[b.ate].competencia) : ''}: ${rotulo}`)));
      const cabe = x1 - x0 >= 14;
      if (cabe) conteudo.push(h(Texto, { key: 'lt' + k, x: (x0 + x1) / 2, y: topo + alturaPlot - 6, tam: 12, ancora: 'start',
        halo: 'var(--cor-dado-fundo)', transform: `rotate(-90 ${(x0 + x1) / 2} ${topo + alturaPlot - 6})`, base: 'central' },
      rotulo));
    });
    partes.forEach((p, k) => conteudo.push(h('path', { key: 'p' + k,
      d: caminhoDegraus(p.map(m => [sx(m.indice), sy(m.valor)]), passoMes), fill: 'none', stroke: 'var(--cor-dado-1)',
      strokeWidth: 2, strokeLinejoin: 'round', strokeLinecap: 'butt', 'data-marca': 'serie' })));
    if (ultimo) {
      const i = meses.indexOf(ultimo);
      const x = sx(i + 1), y = sy(ultimo.valor);
      conteudo.push(h('circle', { key: 'u', cx: x, cy: y, r: 4, fill: 'var(--cor-dado-1)', stroke: 'var(--cor-dado-fundo)', strokeWidth: 2 }));
      conteudo.push(h(Texto, { key: 'ut', x: Math.min(x, largura - direita), y: y + 18, tam: 13, peso: 600, ancora: 'end' },
        `${pct(ultimo.valor, 1)} em ${competenciaCurta(ultimo.competencia)}`));
    }
    // eixo de tempo: janeiros (ou a cada 3 meses se a série é curta), sem amontoar
    // o menor intervalo (1, 3, 6 ou 12 meses) em que os rótulos "mmm/aaaa" não se encostam
    const cada = [1, 3, 6, 12].find(c => c * passoMes >= 72) ?? 12;
    meses.forEach((m, i) => {
      const mesNum = Number(m.competencia.slice(5));
      const marca = cada === 12 ? mesNum === 1 : (mesesEntre(meses[0].competencia, m.competencia) % cada === 0);
      if (!marca) return;
      conteudo.push(h('line', { key: 'xt' + i, x1: sx(i), x2: sx(i), y1: topo + alturaPlot, y2: topo + alturaPlot + 4,
        stroke: 'var(--cor-texto-2)', strokeWidth: 1 }));
      const rotulo = cada === 12 ? m.competencia.slice(0, 4) : competenciaCurta(m.competencia);
      const cabe = sx(i) + larguraTexto(rotulo, 12) <= largura;
      conteudo.push(h(Texto, { key: 'x' + i, x: cabe ? sx(i) : largura, y: topo + alturaPlot + 14, tam: 12, classe: 'gf-t2',
        ancora: cabe ? 'start' : 'end' }, rotulo));
    });
    conteudo.push(h('line', { key: 'base', x1: esquerda, x2: largura - direita, y1: topo + alturaPlot, y2: topo + alturaPlot,
      stroke: 'var(--cor-texto-2)', strokeWidth: 1 }));
    return { altura: topo + alturaPlot + 26, conteudo };
  };

  const tabela = h(Tabela, { legenda: `${titulo} (% do PL e R$ mi como impressos no Relatório Gerencial)`,
    colunas: [{ titulo: 'Mês' }, { titulo: '% do PL', numero: true }, { titulo: 'R$ mi', numero: true }, { titulo: 'Situação' }],
    linhas: meses.map(m => [competencia(m.competencia), m.valor === null ? '–' : pct(m.valor, 1),
      Number.isFinite(m.valorMilhoes) && m.valor !== null ? numero(m.valorMilhoes, 1) : '–',
      SITUACAO[m.situacao] + (m.motivo ? `: ${m.motivo}` : '')]) });
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, fonte, tabela,
    cabecalho: `${nome} · % do PL por mês, como impresso no Relatório Gerencial`,
    nota: [nota, 'Faixa hachurada: mês sem valor (sem relatório aceito ou devedor fora do relatório); a linha para ali e não cai a zero.']
      .filter(Boolean).join(' ') });
}

