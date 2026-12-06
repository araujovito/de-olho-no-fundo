// Paleta dos gráficos: os valores dos tokens em site.css e as contas que dá para refazer aqui sem a skill (contraste
// WCAG e distância OKLab em visão normal). A simulação de daltonismo fica com o validate_palette.js da skill de
// visualização; a saída dele está resumida em docs/design/graficos.md.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { ESTILO_DAS_PARTES } from './app/graficos/DecomposicaoPl.mjs';

const css = readFileSync(new URL('./app/site.css', import.meta.url), 'utf8');
const token = nome => css.match(new RegExp(`--${nome}:\\s*(#[0-9a-fA-F]{3,6})\\s*;`))?.[1]?.toLowerCase() ?? null;

const linear = c => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4);
const rgb = hex => {
  const h = hex.length === 4 ? hex.slice(1).split('').map(c => c + c).join('') : hex.slice(1);
  return [0, 2, 4].map(i => parseInt(h.slice(i, i + 2), 16) / 255);
};
const luminancia = hex => { const [r, g, b] = rgb(hex).map(linear); return 0.2126 * r + 0.7152 * g + 0.0722 * b; };
const contraste = (a, b) => { const [x, y] = [luminancia(a), luminancia(b)].sort((p, q) => q - p); return (x + 0.05) / (y + 0.05); };
const oklab = hex => {
  const [r, g, b] = rgb(hex).map(linear);
  const l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
  const m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
  const s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
  return [0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s, 1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
    0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s];
};
const deltaE = (a, b) => Math.hypot(...oklab(a).map((v, i) => v - oklab(b)[i])) * 100;
const croma = hex => { const [, a, b] = oklab(hex); return Math.hypot(a, b); };

test('tokens de dado: duas séries e um neutro, com os valores validados', () => {
  assert.equal(token('cor-dado-1'), '#3d6ea8');
  assert.equal(token('cor-dado-2'), '#e76624');
  assert.equal(token('cor-neutro'), '#7a8594');
  assert.equal(token('cor-dado-fundo'), '#e3e7ec');
  assert.doesNotMatch(css, /--cor-dado-3\b/, 'o grafite saiu: era a terceira "série" sem croma');
});

test('nenhum arquivo do site usa um token de dado que não existe mais', () => {
  const pastas = ['./app/', './app/graficos/', './app/componentes/'];
  for (const pasta of pastas) for (const nome of readdirSync(new URL(pasta, import.meta.url))) {
    if (!/\.(mjs|jsx|css)$/.test(nome)) continue;
    const texto = readFileSync(new URL(pasta + nome, import.meta.url), 'utf8');
    assert.doesNotMatch(texto, /--cor-dado-3\b/, `${pasta}${nome}`);
  }
});

test('as séries passam nas contas do validador que não dependem de simulação', () => {
  const [s1, s2] = [token('cor-dado-1'), token('cor-dado-2')];
  for (const s of [s1, s2]) {
    const [L] = oklab(s);
    assert.ok(L >= 0.43 && L <= 0.78, `${s}: luminosidade OKLCH ${L.toFixed(3)} fora de 0,43–0,78`);
    assert.ok(croma(s) >= 0.1, `${s}: croma ${croma(s).toFixed(3)} abaixo do piso`);
    for (const fundo of ['#ffffff', token('cor-fundo')]) assert.ok(contraste(s, fundo) >= 3, `${s} sobre ${fundo}`);
  }
  assert.ok(deltaE(s1, s2) >= 15, `ΔE normal ${deltaE(s1, s2).toFixed(1)} entre as séries`);
  // o neutro não é série: reprova o croma de propósito, e por isso nunca fica sozinho como identidade
  assert.ok(croma(token('cor-neutro')) < 0.1);
  assert.ok(deltaE(s1, token('cor-neutro')) < 15, 'azul × cinza continua perto: por isso o cinza não é série');
  assert.ok(deltaE(s2, token('cor-neutro')) >= 15, 'laranja × cinza, vizinhos na barra do PL');
});

test('o texto dentro de cada segmento da barra do PL tem 4,5:1 contra o preenchimento', () => {
  const valor = v => token(v.match(/var\(--([a-z0-9-]+)\)/)[1]);
  for (const [chave, e] of Object.entries(ESTILO_DAS_PARTES)) {
    const c = contraste(valor(e.tinta), valor(e.cor));
    assert.ok(c >= 4.5, `${chave}: ${c.toFixed(2)}:1`);
  }
});
