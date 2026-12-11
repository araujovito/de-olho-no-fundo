// Testa a rota do piloto em um Next iniciado. Não usa a API do produto.
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import puppeteer from 'puppeteer-core';
import { FONTES_RISCO_SETORIAL, ROTA_RISCO_SETORIAL } from '../app/itausa/risco-setorial/modelo.mjs';
import { procurarNoNavegador } from './numeros-sem-fonte.mjs';

const require = createRequire(import.meta.url);
const base = process.argv[2] ?? 'http://127.0.0.1:3000';
const browser = await puppeteer.launch({ executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium', args: ['--no-sandbox'] });
try {
  const p = await browser.newPage();
  const excecoes = [];
  p.on('pageerror', e => excecoes.push(String(e)));
  for (const width of [375, 1366]) {
    await p.setViewport({ width, height: 900, isMobile: width === 375 });
    for (const direcao of ['atual', 'z']) {
      const response = await p.goto(base + ROTA_RISCO_SETORIAL + '?direcao=' + direcao, { waitUntil: 'networkidle0' });
      assert.equal(response.status(), 200);
      assert.equal(await p.$$eval('h1', e => e.length), 1);
      assert.ok(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), 'sem estouro horizontal');
      const el = await p.$eval('main', e => ({ text: e.innerText, sections: [...e.querySelectorAll('section')].map(s => s.id),
        links: [...e.querySelectorAll('a')].map(a => a.href) }));
      assert.deepEqual(el.sections, ['itau', 'motiva', 'aegea', 'cobertura']);
      for (const t of ['2,0%', '0,1 ponto percentual', 'R$ -2.645 mi', 'R$ -3.708 mi', 'R$ 5.187 mi', 'R$ 33.458 mi',
        '3,83×', '3,35×', '3,55×', 'R$ -2.538,0 mi', 'não têm fichas setoriais']) assert.ok(el.text.includes(t), t);
      const itau = await p.$eval('#itau', e => ({
        text: e.innerText, rows: [...e.querySelectorAll('dl[aria-label="Atrasos e novos atrasos no Itaú"] > div')].map(x => x.innerText),
        links: [...e.querySelectorAll('a')].map(a => a.href),
      }));
      assert.match(itau.text, /de 1,9% para 2,0%/);
      assert.match(itau.rows[0], /15 a 90 dias[\s\S]*1,7%[\s\S]*2T26: 1,8%/);
      assert.match(itau.rows[1], /empresas no Brasil[\s\S]*2,1%[\s\S]*2T26: 2,0%/);
      assert.match(itau.rows[2], /formação no trimestre[\s\S]*0,8%[\s\S]*2T26: 0,8%/);
      assert.ok(itau.links.includes(FONTES_RISCO_SETORIAL.itauFormacao.url));
      const motiva = await p.$eval('#motiva', e => e.innerText);
      for (const t of ['caixa após imobilizado, intangível e juros pagos', '10,8%', 'R$ 5.036 mi', 'R$ 5.579 mi',
        'R$ -7.471 mi', 'R$ -5.310 mi', 'As duas séries não se somam', 'venda dos aeroportos fica fora da conta'])
        assert.ok(motiva.includes(t), t);
      assert.doesNotMatch(motiva, /após obras e juros|caixa sem aeroportos/i);
      const aegea = await p.$eval('#aegea', e => ({
        text: e.innerText, links: [...e.querySelectorAll('a')].map(a => a.href),
      }));
      for (const t of ['4,00×', 'informou o cumprimento', 'Regenera Rio', 'e a um caixa mínimo',
        'não garante pagamento', 'não substitui a análise de cada contrato']) assert.ok(aegea.text.includes(t), t);
      assert.equal(await p.$eval('#aegea time', e => e.dateTime), '2026-09-30');
      assert.ok(aegea.links.includes(FONTES_RISCO_SETORIAL.aegeaCovenants.url));
      assert.ok(aegea.links.includes(FONTES_RISCO_SETORIAL.itausaRI.url));
      assert.doesNotMatch(aegea.text, /0,17×/);
      for (const fonte of Object.values(FONTES_RISCO_SETORIAL)) assert.ok(el.links.includes(fonte.url), fonte.url);
      assert.deepEqual(await p.evaluate(procurarNoNavegador), []);
      await p.addScriptTag({ path: require.resolve('axe-core/axe.min.js') });
      assert.deepEqual(await p.evaluate(async () => (await window.axe.run()).violations.map(v => v.id)), []);
      console.log(`OK ${width}px ${direcao}`);
    }
  }
  assert.deepEqual(excecoes, []);
} finally {
  await browser.close();
}
