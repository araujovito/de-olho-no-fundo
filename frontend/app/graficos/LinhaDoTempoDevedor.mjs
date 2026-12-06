// 4b. Como um devedor evoluiu: %PL mês a mês em degraus. O mês sem relatório aceito (ou fora da série) quebra a
// linha e leva rótulo; nunca é desenhado como zero.
import { h, Acerto, Figura, Tabela, Hachura, Texto, dica, mira, useIdGrafico } from './figura.mjs';
import { caminhoDegraus, casasDoPasso, competencia, competenciaCurta, linear, milhoes, numero, pct, proximoMes,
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
 * Onde escrever a palavra vertical de uma lacuna sem cobrir o rótulo do último valor. A palavra ocupa uma coluna de
 * `altura` px centrada em `xc`; tenta de baixo para cima (o lugar de sempre) e depois de cima para baixo, que dentro da
 * lacuna está livre porque a linha não passa ali. Se as duas posições colidem, devolve null: a hachura, o `title` e a
 * nota do gráfico continuam dizendo o que é a faixa.
 * @param {{xc: number, altura: number, topo: number, base: number}} coluna `base` é o y onde a palavra começa embaixo
 * @param {{x0: number, x1: number, y0: number, y1: number} | null} caixa rótulo do último valor
 * @returns {'base' | 'topo' | null}
 */
export function lugarDoRotuloDaLacuna({ xc, altura, topo, base }, caixa) {
  const meia = 8;
  const colide = (y0, y1) => caixa !== null && xc + meia > caixa.x0 && xc - meia < caixa.x1 && y1 > caixa.y0 && y0 < caixa.y1;
  if (!colide(base - altura, base)) return 'base';
  if (!colide(topo, topo + altura)) return 'topo';
  return null;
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
    // rótulo do último valor: medido antes das lacunas, para a palavra vertical delas desviar dele. Se o rótulo
    // completo atravessa a coluna da palavra de alguma lacuna, fica só o percentual: o mês está no eixo logo abaixo
    // e na descrição do gráfico. No celular a palavra ocupa quase a altura toda, e mudar a palavra de lugar não basta.
    let rotuloUltimo = null;
    if (ultimo) {
      const i = meses.indexOf(ultimo);
      const x = sx(i + 1), y = sy(ultimo.valor);
      const xTexto = Math.min(x, largura - direita), yTexto = y + 18;
      // peso 600 em 13 px: a medida de larguraTexto é do peso normal, com folga de 10%
      const caixaDe = texto => ({ x0: xTexto - larguraTexto(texto, 13) * 1.1, x1: xTexto, y0: yTexto - 13, y1: yTexto + 4 });
      const colunas = buracos.filter(b => sx(b.ate + 1) - sx(b.de) >= 14).map(b => (sx(b.de) + sx(b.ate + 1)) / 2);
      const atravessa = c => colunas.some(xc => xc + 8 > c.x0 && xc - 8 < c.x1);
      const completo = `${pct(ultimo.valor, 1)} em ${competenciaCurta(ultimo.competencia)}`;
      const texto = atravessa(caixaDe(completo)) ? pct(ultimo.valor, 1) : completo;
      rotuloUltimo = { x, y, texto, xTexto, yTexto, caixa: caixaDe(texto) };
    }
    // lacunas: faixa com hachura e a palavra, do tamanho dos meses que faltam
    buracos.forEach((b, k) => {
      const x0 = sx(b.de), x1 = sx(b.ate + 1);
      const situacoes = new Set(meses.slice(b.de, b.ate + 1).map(m => m.situacao));
      const rotulo = situacoes.size === 1 ? SITUACAO[[...situacoes][0]] : 'sem valor';
      conteudo.push(h('rect', { key: 'l' + k, x: x0 + 1, y: topo, width: Math.max(1, x1 - x0 - 2), height: alturaPlot,
        fill: `url(#${ids.padrao}-h)`, fillOpacity: 0.55, 'data-marca': 'lacuna' }));
      const xc = (x0 + x1) / 2;
      const lugar = x1 - x0 >= 14 ? lugarDoRotuloDaLacuna({ xc, altura: larguraTexto(rotulo, 12), topo: topo + 6,
        base: topo + alturaPlot - 6 }, rotuloUltimo?.caixa ?? null) : null;
      // rotate(-90): âncora "start" sobe a partir da base; "end" desce a partir do topo
      const y = lugar === 'topo' ? topo + 6 : topo + alturaPlot - 6;
      if (lugar) conteudo.push(h(Texto, { key: 'lt' + k, x: xc, y, tam: 12, ancora: lugar === 'topo' ? 'end' : 'start',
        halo: 'var(--cor-superficie)', transform: `rotate(-90 ${xc} ${y})`, base: 'central', 'data-lugar': lugar },
      rotulo));
    });
    partes.forEach((p, k) => conteudo.push(h('path', { key: 'p' + k,
      d: caminhoDegraus(p.map(m => [sx(m.indice), sy(m.valor)]), passoMes), fill: 'none', stroke: 'var(--cor-dado-1)',
      strokeWidth: 2, strokeLinejoin: 'round', strokeLinecap: 'butt', 'data-marca': 'serie' })));
    if (rotuloUltimo) {
      const { x, y, texto, xTexto, yTexto } = rotuloUltimo;
      conteudo.push(h('circle', { key: 'u', cx: x, cy: y, r: 4, fill: 'var(--cor-dado-1)', stroke: 'var(--cor-superficie)', strokeWidth: 2 }));
      // halo: o rótulo pode cair sobre a hachura de uma lacuna
      conteudo.push(h(Texto, { key: 'ut', x: xTexto, y: yTexto, tam: 13, peso: 600, ancora: 'end',
        halo: 'var(--cor-superficie)' }, texto));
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
    // dica: uma coluna por mês, ladrilhando o gráfico, então o ponteiro sempre cai num mês e a mira encaixa nele.
    // A mira é um fio no meio do mês e o ponto do valor; o mês sem valor diz a situação e o motivo da API.
    meses.forEach((m, i) => {
      const grupo = 't' + i, xm = sx(i) + passoMes / 2;
      conteudo.push(h('line', { key: 'mf' + i, x1: xm, x2: xm, y1: topo, y2: topo + alturaPlot, stroke: 'var(--cor-texto-2)',
        strokeWidth: 1, ...mira(grupo) }));
      if (m.valor !== null) conteudo.push(h('circle', { key: 'mp' + i, cx: xm, cy: sy(m.valor), r: 4, fill: 'var(--cor-dado-1)',
        stroke: 'var(--cor-superficie)', strokeWidth: 2, ...mira(grupo) }));
      conteudo.push(h(Acerto, { key: 'a' + i, x: sx(i), y: topo, largura: passoMes, altura: alturaPlot, minLargura: 0,
        dados: dica(grupo, competencia(m.competencia), m.valor !== null
          ? [[pct(m.valor, 1), 'do PL'], Number.isFinite(m.valorMilhoes) ? [milhoes(m.valorMilhoes, 1), ''] : null]
          : [[SITUACAO[m.situacao], m.motivo ?? '']]) }));
    });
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

