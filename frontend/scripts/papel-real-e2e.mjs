// Exercita apenas um site local de homologação, preparado com CVM/PG reais.
// Não inicia serviços, não escreve dados e não aceita domínios externos.
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
import axe from 'axe-core';

const url = new URL(process.argv[2] ?? 'http://127.0.0.1:3000');
if (url.protocol !== 'http:' || url.hostname !== '127.0.0.1' ||
    url.username || url.password || url.pathname !== '/' || url.search || url.hash)
  throw new Error('Use exclusivamente um site de homologação local em http://127.0.0.1:PORTA');
const base = url.origin;
const tickers = ['KNCR11','KNSC11','KNUQ11','MXRF11','PCIP11','IRIM11','MCCI11','RECR11','HCTR11'];
const routes = [
  ['/fundos-papel',tickers],
  ...tickers.map(t=>['/fundos-papel/'+t+'?historico=2026-09-30',[t]]),
  ['/fundos-papel/comparar?fundos=KNCR11,MXRF11,HCTR11&data=2026-09-30',['KNCR11','MXRF11','HCTR11']],
];
const browser = await puppeteer.launch({
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium',
  args: ['--no-sandbox','--disable-gpu'],
});
try {
  for (const width of [390,1366]) {
    const page = await browser.newPage();
    let errors = [], bad = [];
    page.on('pageerror', e=>errors.push(String(e)));
    page.on('response', r=>{ if(r.status()>=500) bad.push([r.status(),r.url()]); });
    await page.setViewport({width,height:844});
    for (const [route,expected] of routes) {
      errors = []; bad = [];
      const res = await page.goto(base+route,{waitUntil:'networkidle0',timeout:60000});
      assert.equal(res.status(),200,route);
      const txt = await page.$eval('body',e=>e.innerText);
      for (const t of expected) assert.ok(txt.includes(t),route+' '+t);
      assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth+1),false,route);
      assert.deepEqual(errors,[],route);
      assert.deepEqual(bad,[],route);
      await page.evaluate(axe.source);
      const violations = await page.evaluate(async()=> (await window.axe.run()).violations
        .map(v=>({id:v.id,impact:v.impact,nodes:v.nodes.length})));
      assert.deepEqual(violations,[],route+' '+width);
      console.log(JSON.stringify({width,route,ok:true,violations}));
    }
    await page.close();
  }
} finally { await browser.close(); }
