import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
const base=process.argv[2]??'http://127.0.0.1:3000',rota='/fundos-papel/inventario';
const b=await puppeteer.launch({executablePath:process.env.CHROME_PATH??'/usr/bin/chromium',args:['--no-sandbox','--disable-gpu']});
try{
 for(const width of [1366,390]){
  const p=await b.newPage();await p.setViewport({width,height:900,isMobile:width<500});
  for(const modo of ['', '&direcao=z']){
   assert.equal((await p.goto(base+rota+'?codigo=23H1250138'+modo,{waitUntil:'load'})).status(),200);
   const lin=await p.$$eval('#resultados .ranking-linhas li',els=>els.map(x=>x.innerText));
   assert.ok(lin.length>=2);assert.match(lin[0],/KNCR11/);assert.match(lin[0],/142,8 milhões/);
   assert.match(lin[1],/KNSC11/);assert.match(lin[1],/6,9 milhões/);
   assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),true);
   assert.equal((await p.goto(base+rota+'?ticker=KNUQ11&identificacao=multiplos'+modo,{waitUntil:'load'})).status(),200);
   assert.equal(await p.$$eval('#resultados .ranking-linhas li',els=>els.length),15);
   assert.equal(await p.$$eval('#resultados .ranking-linhas li',els=>els.some(e=>e.textContent.includes('Ver evidências'))),false);
   assert.equal((await p.goto(base+rota+'?ticker=KNCR11'+modo,{waitUntil:'load'})).status(),200);
   assert.equal(await p.$$eval('#resultados .ranking-linhas li',els=>els.length),30);
   await Promise.all([p.waitForNavigation({waitUntil:'load'}),p.click('#resultados a[href*="pagina=2"]')]);
   assert.match(await p.$eval('#resultados',e=>e.innerText),/Página 2 de 4/);
   assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),true);
   await p.focus('#inventario-codigo');await p.keyboard.type('AAAAAAAAAA');
   await p.keyboard.press('Tab');await p.keyboard.press('Tab');
   assert.equal(await p.evaluate(()=>document.activeElement.textContent.trim()),'Consultar');
   await Promise.all([p.waitForNavigation({waitUntil:'load'}),p.keyboard.press('Enter')]);
   assert.match(await p.$eval('#resultados',e=>e.innerText),/Nenhuma linha encontrada/);
  }
  assert.equal((await p.goto(base+rota+'?ticker=MCCI11&codigo=23L1538459',{waitUntil:'load'})).status(),200);
  assert.match(await p.$eval('#resultados',e=>e.innerText),/Valor e percentual do grupo inteiro/);
  assert.equal(await p.$$eval('#resultados .ranking-linhas li',els=>els.length),1);
  assert.equal((await p.goto(base+rota+'?ticker=IRIM11',{waitUntil:'load'})).status(),200);
  assert.match(await p.$eval('#resultados',e=>e.innerText),/Valor não divulgado/);
  await p.close();console.log(width+'px: inventário, código, grupo, paginação e ausência (atual e Z)');
 }
}finally{await b.close()}
