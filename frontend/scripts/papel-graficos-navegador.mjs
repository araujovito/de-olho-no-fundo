// Texto dos gráficos dos FIIs de papel no catálogo e nas fichas, em 320, 390 e 1366 px, contra o site rodando com a
// API de amostras: nenhum texto de gráfico à vista com menos de 12 px de tela, nenhum texto saindo da figura e
// nenhuma rolagem horizontal da página. O comparador tem a mesma asserção em papel-comparar-navegador.mjs.
// Uso (da pasta frontend/): CHROME_PATH=/usr/bin/chromium node scripts/papel-graficos-navegador.mjs http://127.0.0.1:3000
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
import { amostraFiisPapel } from './amostras-fiis-papel.mjs';
import { conferirTextoDosGraficos } from './papel-texto-graficos.mjs';

const base = process.argv[2] ?? 'http://127.0.0.1:3000';
const navegador = await puppeteer.launch({ executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium', args: ['--no-sandbox', '--disable-gpu'] });

// Duas fichas da amostra com os quatro gráficos da carteira: uma de carteira longa e uma de carteira curta (faixa de
// concentração que não se aplica, menos anos de vencimento). O teste confere que a amostra ainda as serve com carteira.
const FICHAS = ['KNCR11', 'MXRF11'];
for (const t of FICHAS) assert.ok(amostraFiisPapel('/api/fundos/papel/' + t)?.trimestral?.posicoes > 0, 'a amostra precisa da carteira de ' + t);
const fichas = FICHAS.map(t => '/fundos-papel/' + t);
// [rota, quantos gráficos a página tem de mostrar]
const PAGINAS = [['/fundos-papel', 1], ...fichas.map(rota => [rota, 4])];

try {
  for (const [rota, graficos] of PAGINAS) for (const largura of [320, 390, 1366]) {
    const p = await navegador.newPage();
    await p.setViewport({ width: largura, height: 844 });
    const erros = [];
    p.on('pageerror', e => erros.push(String(e)));
    const resposta = await p.goto(base + rota + '?direcao=atual', { waitUntil: 'networkidle0' });
    assert.equal(resposta.status(), 200, rota);
    const onde = `${rota} em ${largura} px`;
    const aVista = await p.$$eval('figure.gf', l => l.filter(f => f.checkVisibility()).map(f => [...f.querySelectorAll(':scope > svg')].filter(s => s.getBoundingClientRect().width > 0).length));
    assert.ok(aVista.length >= graficos, `${onde}: ${aVista.length} gráficos, esperava pelo menos ${graficos}`);
    assert.ok(aVista.every(n => n === 1), `${onde}: cada figura mostra uma versão do desenho, e só uma`);
    const menor = await conferirTextoDosGraficos(p, onde, { minimo: 8 * graficos });
    assert.equal(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), true, `${onde}: a página rola na horizontal`);
    assert.deepEqual(erros, []);
    console.log(`${onde}: ${aVista.length} gráficos, menor texto com ${menor.toFixed(1)} px.`);
    await p.close();
  }
} finally { await navegador.close(); }
console.log('Texto dos gráficos dos FIIs de papel: ok');
