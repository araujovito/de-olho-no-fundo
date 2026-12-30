// Smoke E2E do ranking: executar contra o build e API de amostras local, não contra produção.
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
import { rankingCarteiras } from '../app/fundos-papel/ranking.mjs';
import { amostraFiisPapel } from './amostras-fiis-papel.mjs';
import { catalogoPapel } from '../app/fundos-papel.mjs';
const base = process.argv[2] ?? 'http://127.0.0.1:3000';
const api = async path => ({modo:'api',dados:amostraFiisPapel(path)});
const {itens} = catalogoPapel(await api('/api/fundos/papel'));
const browser = await puppeteer.launch({ executablePath:process.env.CHROME_PATH ?? '/usr/bin/chromium', args:['--no-sandbox','--disable-gpu'] });
try {
  for (const width of [1366,390]) {
    const p=await browser.newPage();
    await p.setViewport({width,height:900});
    assert.equal((await p.goto(base+'/fundos-papel',{waitUntil:'load'})).status(),200);
    assert.ok(await p.$('a[href="/fundos-papel/ranking"]'));
    assert.equal((await p.goto(base+'/fundos-papel/ranking',{waitUntil:'load'})).status(),200);
    for(const indicador of ['fracaoCredito','fracaoCreditoSemCodigo','maiorPosicao']) {
      if(indicador!=='fracaoCredito') {
        await p.select('#ranking-indicador',indicador);
        await Promise.all([p.waitForNavigation({waitUntil:'load'}),p.click('form.recorte button[type=submit]')]);
      }
      const r=await rankingCarteiras(itens,{indicador},api);
      assert.deepEqual(await p.$$eval('.ranking-linhas li>a',as=>as.map(a=>a.textContent.trim())),r.linhas.map(l=>l.ticker));
      assert.equal(await p.$$eval('.ranking-linhas li a[href^="https://dados.cvm.gov.br/"]',as=>as.length),r.linhas.length);
      assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),true,'sem rolagem horizontal');
      assert.ok(await p.$('details.ranking-fora'));
      assert.ok(await p.$eval('details.ranking-fora',e=>e.textContent.includes('Sem informe trimestral')));
    }
    await p.close();
    console.log(width+'px: navegação, indicadores, fontes, exclusões e largura OK');
  }
} finally {await browser.close();}
