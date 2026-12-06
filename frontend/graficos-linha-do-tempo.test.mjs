// A palavra vertical de uma lacuna não pode cobrir o rótulo do último valor (achado na captura do celular de
// 06/12/2026: "3,7% em out/2026" sobre "sem relatório aceito" na linha do tempo do Hohl).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { LinhaDoTempoDevedor, lugarDoRotuloDaLacuna } from './app/graficos/LinhaDoTempoDevedor.mjs';

const coluna = { xc: 100, altura: 120, topo: 28, base: 196 };

test('sem rótulo final, a palavra fica no lugar de sempre, embaixo', () => {
  assert.equal(lugarDoRotuloDaLacuna(coluna, null), 'base');
});

test('rótulo final fora da coluna não muda nada', () => {
  assert.equal(lugarDoRotuloDaLacuna(coluna, { x0: 120, x1: 240, y0: 150, y1: 167 }), 'base');
});

test('rótulo final na metade de baixo da coluna: a palavra sobe para o topo', () => {
  assert.equal(lugarDoRotuloDaLacuna(coluna, { x0: 40, x1: 160, y0: 150, y1: 167 }), 'topo');
});

test('rótulo final cruzando as duas posições: a palavra não é desenhada', () => {
  assert.equal(lugarDoRotuloDaLacuna(coluna, { x0: 40, x1: 160, y0: 100, y1: 117 }), null);
});

test('encostar sem sobrepor não é colisão', () => {
  // coluna ocupa x de 92 a 108; caixa termina em 92
  assert.equal(lugarDoRotuloDaLacuna(coluna, { x0: 0, x1: 92, y0: 150, y1: 167 }), 'base');
});

test('linha do tempo como a do Hohl em 06/12/2026: a palavra da lacuna não fica sob o rótulo final', () => {
  const valores = { '2025-10': 4.5, '2025-11': 4.5, '2025-12': 4.4, '2026-01': 4.3, '2026-02': 4.3, '2026-03': 4.2,
    '2026-04': 4.1, '2026-05': 4.0, '2026-06': 4.0, '2026-08': 3.9, '2026-09': 3.8, '2026-10': 3.7 };
  const pontos = Object.entries(valores).map(([competencia, percentualPl]) =>
    ({ competencia, situacao: 'PRESENTE', percentualPl, valorMilhoes: percentualPl * 16 }));
  pontos.push({ competencia: '2026-07', situacao: 'SEM_RELATORIO' });
  const html = renderToStaticMarkup(h(LinhaDoTempoDevedor, { nome: 'Hohl', pontos, titulo: 'Hohl mês a mês' }));
  const svgs = html.match(/<svg[\s\S]*?<\/svg>/g);
  assert.equal(svgs.length, 2);
  const [larga, compacta] = svgs;
  const lugar = svg => svg.match(/data-lugar="(\w+)"[^>]*>sem relatório aceito/)?.[1] ?? null;
  // computador: cabe tudo, como antes
  assert.match(larga, />3,7% em out\/2026</);
  assert.equal(lugar(larga), 'base');
  // celular: o rótulo completo atravessaria a lacuna de jul/2026; fica o percentual e a palavra continua no lugar
  assert.doesNotMatch(compacta, /3,7% em out\/2026/);
  assert.match(compacta, />3,7%</);
  assert.equal(lugar(compacta), 'base', 'a palavra da lacuna continua desenhada no celular');
  // o mês do último valor segue na descrição, para quem não vê o eixo
  assert.match(html, /Último valor: 3,7% em 10\/2026/);
});
