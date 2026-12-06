// Contas dos gráficos: formatação pt-BR, escalas, ticks, afastamento de rótulos, quebra de série em lacuna e a
// repartição da barra 100%. Tudo puro (sem React, sem DOM), para ser testado com node:test.
// Nenhuma função aqui cria dado: as que recebem null devolvem null ou uma lacuna, nunca zero.

import { numeroFixo, competencia as competenciaDs } from '../componentes/formato.mjs';

/** Número pt-BR com casas fixas: 1645.126 → "1.645,13" (o numeroFixo do design system). */
export function numero(valor, n = 2) {
  return numeroFixo(valor, Math.min(6, Math.max(0, n)));
}

/** R$ milhões: 1645.13 → "R$ 1.645,13 mi". */
export function milhoes(valorMilhoes, n = 2) {
  return Number.isFinite(valorMilhoes) ? 'R$ ' + numero(valorMilhoes, n) + ' mi' : '–';
}

/** Reais (como a API do look-through serve) em R$ milhões. */
export function reaisEmMilhoes(reais, n = 2) {
  return Number.isFinite(reais) ? milhoes(reais / 1e6, n) : '–';
}

/** Percentual já em pontos: 53.98 → "53,98%". */
export function pct(valor, n = 2) {
  return Number.isFinite(valor) ? numero(valor, n) + '%' : '–';
}

/** Diferença em pontos percentuais, com sinal: 0.3 → "+0,3 p.p.". */
export function pp(valor, n = 1) {
  if (!Number.isFinite(valor)) return '–';
  const s = numero(Math.abs(valor), n);
  return (valor > 0 ? '+' : valor < 0 ? '−' : '') + s + ' p.p.';
}

/** Reais com centavos: "R$ 10,28". */
export function reais(valor, n = 2) {
  return Number.isFinite(valor) ? 'R$ ' + numero(valor, n) : '–';
}

const COMPETENCIA = /^(\d{4})-(0[1-9]|1[0-2])$/;
const MESES = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez'];

/** "2026-09" → "09/2026" (a do design system; fora do formato, "não informada"). */
export const competencia = competenciaDs;

/** "2026-09" → "set/2026". */
export function competenciaCurta(c) {
  const m = COMPETENCIA.exec(c ?? '');
  return m ? MESES[Number(m[2]) - 1] + '/' + m[1] : '–';
}

export function competenciaValida(c) {
  return typeof c === 'string' && COMPETENCIA.test(c);
}

/** Meses entre duas competências ("2026-09" − "2025-12" = 9). */
export function mesesEntre(de, ate) {
  const [a1, m1] = de.split('-').map(Number), [a2, m2] = ate.split('-').map(Number);
  return (a2 - a1) * 12 + (m2 - m1);
}

/** Competência seguinte ("2025-12" → "2026-01"). */
export function proximoMes(c) {
  const [a, m] = c.split('-').map(Number);
  return m === 12 ? `${a + 1}-01` : `${a}-${String(m + 1).padStart(2, '0')}`;
}

// ------------------------------------------------------------------ escalas e ticks

/** Escala linear de domínio para faixa, com o inverso. Domínio degenerado vira [d0, d0 + 1]. */
export function linear([d0, d1], [r0, r1]) {
  const dd = d1 === d0 ? 1 : d1 - d0;
  const f = v => r0 + ((v - d0) / dd) * (r1 - r0);
  f.inverso = y => d0 + ((y - r0) / (r1 - r0)) * dd;
  f.dominio = [d0, d1];
  f.faixa = [r0, r1];
  return f;
}

/** Passo "redondo" (1, 2, 2,5 ou 5 × 10^k) para cerca de n intervalos. */
export function passoRedondo(amplitude, n = 4) {
  if (!(amplitude > 0) || !Number.isFinite(amplitude)) return 1;
  const bruto = amplitude / Math.max(1, n);
  const potencia = 10 ** Math.floor(Math.log10(bruto));
  const r = bruto / potencia;
  const fator = r <= 1 ? 1 : r <= 2 ? 2 : r <= 2.5 ? 2.5 : r <= 5 ? 5 : 10;
  return fator * potencia;
}

/**
 * Ticks de 0 (ou do mínimo) até o primeiro múltiplo do passo que cobre o máximo. O último tick é o fim do domínio,
 * para a barra maior nunca passar do eixo.
 */
export function ticks(min, max, n = 4) {
  const lo = Math.min(0, min), hi = Math.max(max, lo === 0 ? 0 : min);
  const passo = passoRedondo(hi - lo || 1, n);
  const inicio = Math.floor(lo / passo) * passo, fim = Math.ceil(hi / passo) * passo || passo;
  const lista = [];
  for (let v = inicio; v <= fim + passo / 1e6; v += passo) lista.push(Number((Math.round(v / passo) * passo).toFixed(10)));
  return lista;
}

/** Casas decimais que um passo pede para não repetir rótulo (2,5 → 1). */
export function casasDoPasso(passo) {
  if (!Number.isFinite(passo) || passo <= 0) return 0;
  for (let n = 0; n < 4; n++) if (Math.abs(Math.round(passo * 10 ** n) - passo * 10 ** n) < 1e-9) return n;
  return 3;
}

/** Escala comum para uma coluna de sparklines: 0 até o tick redondo acima do maior valor de todas as linhas. */
export function escalaComum(series) {
  let maior = 0;
  for (const s of series ?? []) for (const p of s ?? []) if (Number.isFinite(p?.valor)) maior = Math.max(maior, p.valor);
  const t = ticks(0, maior, 2);
  return { min: 0, max: t.at(-1) };
}

// ------------------------------------------------------------------ texto

/**
 * Largura aproximada de um texto em IBM Plex Sans (média de 0,56 em da fonte, 0,6 nos algarismos tabulares). Serve
 * só para decidir se um rótulo cabe; o servidor não mede fonte.
 */
export function larguraTexto(texto, tamanho = 12) {
  let soma = 0;
  for (const ch of String(texto)) soma += /[0-9]/.test(ch) ? 0.6 : /[ .,:;|il']/.test(ch) ? 0.3 : /[A-ZMW]/.test(ch) ? 0.68 : 0.54;
  return soma * tamanho;
}

/** Corta um nome para caber em largura px, com reticências; o nome inteiro fica na tabela e no title da marca. */
export function encurtar(texto, largura, tamanho = 12) {
  const t = String(texto ?? '');
  if (larguraTexto(t, tamanho) <= largura) return t;
  let s = t;
  while (s.length > 1 && larguraTexto(s + '…', tamanho) > largura) s = s.slice(0, -1);
  return s.trimEnd() + '…';
}

// ------------------------------------------------------------------ afastamento de rótulos

/**
 * Afasta rótulos numa dimensão (o y de rótulos de uma coluna) para que dois deles fiquem a pelo menos `distancia`,
 * mexendo o mínimo: rótulos que se tocam viram um bloco centrado na média das posições desejadas, blocos que se
 * tocam se fundem, e o conjunto é preso entre `min` e `max`. A ordem original é mantida. Devolve as posições na
 * ordem da entrada.
 */
export function afastarRotulos(desejados, distancia, min = -Infinity, max = Infinity) {
  const itens = desejados.map((y, i) => ({ y, i })).sort((a, b) => a.y - b.y || a.i - b.i);
  const blocos = [];
  for (const it of itens) {
    blocos.push({ membros: [it], soma: it.y, inicio: it.y });
    while (blocos.length > 1) {
      const b = blocos.at(-1), a = blocos.at(-2);
      if (a.inicio + a.membros.length * distancia <= b.inicio + 1e-9) break;
      blocos.pop();
      // a soma guarda Σ(y desejado − deslocamento no bloco); o início ótimo é a média dela
      const n = a.membros.length;
      a.soma += b.soma - b.membros.length * n * distancia;
      a.membros.push(...b.membros);
      a.inicio = a.soma / a.membros.length;
    }
    const b = blocos.at(-1);
    b.inicio = b.soma / b.membros.length;
  }
  // limites: empurra para dentro sem desfazer o espaçamento
  const saida = new Array(desejados.length);
  let posicoes = [];
  for (const b of blocos) b.membros.forEach((m, k) => posicoes.push({ i: m.i, y: b.inicio + k * distancia }));
  const total = (posicoes.length - 1) * distancia;
  const cabe = max - min >= total;
  for (let k = 0; k < posicoes.length; k++) {
    if (posicoes[k].y < min + k * distancia) posicoes[k].y = min + k * distancia;
  }
  for (let k = posicoes.length - 1; k >= 0; k--) {
    const teto = max - (posicoes.length - 1 - k) * distancia;
    if (cabe && posicoes[k].y > teto) posicoes[k].y = teto;
  }
  for (let k = 1; k < posicoes.length; k++) {
    if (posicoes[k].y < posicoes[k - 1].y + distancia) posicoes[k].y = posicoes[k - 1].y + distancia;
  }
  for (const p of posicoes) saida[p.i] = p.y;
  return saida;
}

// ------------------------------------------------------------------ séries com lacuna

/**
 * Corta uma série em trechos contínuos: um ponto sem valor (null, undefined, NaN) encerra o trecho. Nunca devolve
 * zero no lugar da falta. Cada trecho é uma lista de {indice, valor, ...ponto}.
 */
export function trechos(pontos, valorDe = p => p?.valor) {
  const saida = [];
  let atual = null;
  (pontos ?? []).forEach((p, indice) => {
    const v = valorDe(p);
    if (v === null || v === undefined || !Number.isFinite(v)) { atual = null; return; }
    if (!atual) { atual = []; saida.push(atual); }
    atual.push({ ...p, indice, valor: v });
  });
  return saida;
}

/** Intervalos de índices sem valor: [{de, ate}] (inclusivos), para rotular a lacuna. */
export function lacunas(pontos, valorDe = p => p?.valor) {
  const saida = [];
  (pontos ?? []).forEach((p, i) => {
    const v = valorDe(p);
    if (v !== null && v !== undefined && Number.isFinite(v)) return;
    const u = saida.at(-1);
    if (u && u.ate === i - 1) u.ate = i; else saida.push({ de: i, ate: i });
  });
  return saida;
}

/** Caminho SVG de uma linha. */
export function caminhoLinha(pts) {
  return pts.map(([x, y], k) => (k ? 'L' : 'M') + arred(x) + ' ' + arred(y)).join(' ');
}

/**
 * Caminho em degraus: cada ponto vale do seu x até x + largura (o mês inteiro), e o degrau sobe ou desce na
 * fronteira entre dois meses do mesmo trecho.
 */
export function caminhoDegraus(pts, largura) {
  let d = '';
  pts.forEach(([x, y], k) => {
    d += (k ? ' L' : 'M') + arred(x) + ' ' + arred(y) + ' L' + arred(x + largura) + ' ' + arred(y);
  });
  return d;
}

export function arred(v) {
  return Math.round(v * 100) / 100;
}

// ------------------------------------------------------------------ barra 100%

/** Partes e larguras sempre referidas ao PL, nunca renormalizadas pela soma observada. */
export function barra100(partes, total, largura = 100, n = 2) {
  const valores = partes.map(p => p.valor);
  const completo = valores.length > 0 && valores.every(Number.isFinite);
  const soma = completo ? valores.reduce((s, v) => s + v, 0) : null;
  const baseValida = Number.isFinite(total) && total > 0;
  const somaConfere = completo && baseValida && Math.abs(soma - total) < 0.01;
  const percentual = valor => baseValida && Number.isFinite(valor) ? 100 * (valor / total) : null;
  const exibivel = completo && baseValida && valores.every(v => v >= 0) && (soma <= total || somaConfere);
  const diferenca = completo && baseValida && !somaConfere && soma < total ? total - soma : null;
  // Os centavos de ponto percentual que sobram vêm do arredondamento, não de um ajuste dos valores de origem.
  const escala = 10 ** n;
  const meta = somaConfere ? 100 * escala : Math.round(percentual(soma) * escala);
  const brutos = valores.map(v => (percentual(v) ?? 0) * escala);
  const pisos = brutos.map(Math.floor);
  let falta = meta - pisos.reduce((s, v) => s + v, 0);
  const ordem = brutos.map((b, i) => ({ i, resto: b - pisos[i] }))
    .filter(({ i }) => valores[i] > 0).sort((a, b) => b.resto - a.resto || a.i - b.i);
  if (exibivel) for (const { i } of ordem) {
    if (falta <= 0) break;
    pisos[i]++;
    falta--;
  }
  let acumulado = 0;
  return {
    somaConfere, soma, exibivel, diferenca,
    percentualSomado: percentual(soma),
    partes: partes.map((p, i) => {
      const x0 = exibivel ? Math.min(largura, (acumulado / total) * largura) : 0;
      if (exibivel) acumulado += valores[i];
      const x1 = exibivel ? Math.min(largura, (acumulado / total) * largura) : 0;
      return { ...p, x: x0, largura: x1 - x0, percentual: exibivel ? pisos[i] / escala : percentual(p.valor) };
    }),
  };
}
