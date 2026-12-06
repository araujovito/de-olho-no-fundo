// 4a. Sparkline de %PL por devedor, do tamanho de uma palavra, para a célula da tabela. A escala é comum à coluna
// inteira (declarada uma vez com <EscalaDaSparkline/>) e o trimestre sem número quebra a linha.
import { h, ATRIBUTOS_COM_DICA, Acerto, dica, mira } from './figura.mjs';
import { competencia, linear, pct, trechos, caminhoLinha } from './base.mjs';

/**
 * @param {object} props
 * @param {Array<{competencia: string, valor: number|null}>} props.pontos %PL por competência, em ordem; null = sem
 *   número (não vira zero)
 * @param {{min: number, max: number}} props.escala a mesma em todas as linhas (ver escalaComum)
 * @param {string} props.rotulo nome do devedor, para o texto alternativo
 */
export function Sparkline({ pontos, escala, rotulo, largura = 96, altura = 24 }) {
  const lista = pontos ?? [];
  if (lista.length === 0 || !escala || !(escala.max > escala.min)) return null;
  const n = lista.length;
  const sx = linear([0, Math.max(1, n - 1)], [4, largura - 4]);
  const sy = linear([escala.min, escala.max], [altura - 3, 3]);
  const partes = trechos(lista);
  const texto = lista.map(p => `${competencia(p.competencia)} ${Number.isFinite(p.valor) ? pct(p.valor, 1) : 'sem número'}`)
    .join('; ');
  const ultimo = [...lista].reverse().find(p => Number.isFinite(p.valor));
  const iUltimo = ultimo ? lista.lastIndexOf(ultimo) : -1;
  // dica: uma faixa por trimestre, ladrilhando a sparkline (com 4 trimestres em 96 px, 24 px cada), e o ponto do valor
  const limite = i => (i <= 0 ? 0 : i >= n ? largura : (sx(i - 1) + sx(i)) / 2);
  const alvos = lista.map((p, i) => {
    const grupo = 's' + i;
    const valor = Number.isFinite(p.valor);
    return [
      valor ? h('circle', { key: 'm' + i, cx: sx(i), cy: sy(p.valor), r: 3, fill: 'var(--cor-dado-1)',
        stroke: 'var(--cor-superficie)', strokeWidth: 1.5, ...mira(grupo) }) : null,
      h(Acerto, { key: 'a' + i, x: limite(i), y: 0, largura: limite(i + 1) - limite(i), altura, minLargura: 0,
        dados: dica(grupo, `${rotulo ?? '% do PL'} · ${competencia(p.competencia)}`,
          [[valor ? pct(p.valor, 1) : 'sem número', valor ? 'do PL' : 'neste trimestre']]) }),
    ];
  });
  return h('svg', { className: 'gf-spark', viewBox: `0 0 ${largura} ${altura}`, width: largura, height: altura,
    role: 'img', 'aria-label': `${rotulo ?? '% do PL'}: ${texto}. Escala de ${pct(escala.min, 0)} a ${pct(escala.max, 0)}.`,
    style: { display: 'inline-block', verticalAlign: 'middle', overflow: 'visible' }, ...ATRIBUTOS_COM_DICA },
  h('line', { x1: 0, x2: largura, y1: sy(escala.min), y2: sy(escala.min), stroke: 'var(--cor-filete)', strokeWidth: 1 }),
  partes.map((t, k) => t.length > 1
    ? h('path', { key: 't' + k, d: caminhoLinha(t.map(p => [sx(p.indice), sy(p.valor)])), fill: 'none',
      stroke: 'var(--cor-dado-1)', strokeWidth: 1.5, strokeLinejoin: 'round', strokeLinecap: 'round' })
    : h('circle', { key: 't' + k, cx: sx(t[0].indice), cy: sy(t[0].valor), r: 1.75, fill: 'var(--cor-dado-1)' })),
  // trimestre sem número: um tique curto no chão, sem valor (lacuna visível, não zero)
  lista.map((p, i) => Number.isFinite(p.valor) ? null
    : h('line', { key: 'f' + i, x1: sx(i), x2: sx(i), y1: altura - 1, y2: altura - 5, stroke: 'var(--cor-texto-2)',
      strokeWidth: 1 })),
  iUltimo >= 0 ? h('circle', { cx: sx(iUltimo), cy: sy(ultimo.valor), r: 2.5, fill: 'var(--cor-dado-1)' }) : null,
  alvos);
}

/** A declaração da escala comum, para o cabeçalho da coluna ou a nota da tabela. */
export function EscalaDaSparkline({ escala, competencias }) {
  if (!escala) return null;
  const periodo = competencias?.length ? ` · ${competencia(competencias[0])} a ${competencia(competencias.at(-1))}` : '';
  return h('span', { className: 'gf-spark-escala' },
    `Escala de ${pct(escala.min, 0)} a ${pct(escala.max, 0)} do PL, igual em todas as linhas${periodo}; tique no chão = sem número.`);
}

