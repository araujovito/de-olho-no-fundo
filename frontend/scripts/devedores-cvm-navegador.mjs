import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
const base=process.argv[2]??'http://127.0.0.1:3000',rota='/fundos-papel/devedores-declarados';
const b=await puppeteer.launch({executablePath:process.env.CHROME_PATH??'/usr/bin/chromium',args:['--no-sandbox','--disable-gpu']});
try{
 for(const width of [1366,390]){
  const p=await b.newPage();await p.setViewport({width,height:900,isMobile:width<500});
  assert.equal((await p.goto(base+rota,{waitUntil:'load'})).status(),200);
  assert.match(await p.$eval('#vinculos',e=>e.innerText),/OPQ Fundo de Investimento Imobiliário/);
  const linhas=await p.$$eval('#posicoes .ranking-linhas li',els=>els.map(e=>e.innerText));
  assert.equal(linhas.length,2);assert.match(linhas[0],/KNCR11.*[\s\S]*142,8 milhões/);assert.match(linhas[1],/KNSC11.*[\s\S]*6,9 milhões/);
  assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),true);
  await p.focus('#devedor-cnpj');await p.keyboard.type('49152919000190');await p.keyboard.press('Tab');
  assert.equal(await p.evaluate(()=>document.activeElement?.textContent?.trim()),'Buscar CNPJ');
  await Promise.all([p.waitForNavigation({waitUntil:'load'}),p.keyboard.press('Enter')]);
  assert.match(await p.$eval('#vinculos',e=>e.innerText),/OPQ Fundo de Investimento Imobiliário/);
  await p.focus('#devedor-cnpj');await p.keyboard.down('Control');await p.keyboard.press('KeyA');await p.keyboard.up('Control');
  await p.keyboard.type('12.abc.345/01de-35');await p.keyboard.press('Tab');
  await Promise.all([p.waitForNavigation({waitUntil:'load'}),p.keyboard.press('Enter')]);
  assert.match(await p.$eval('#vinculos',e=>e.innerText),/Nenhuma ligação encontrada/);
  assert.equal(await p.$eval('#devedor-cnpj',e=>e.value),'12.ABC.345/01DE-35');
  assert.equal(await p.$$eval('#posicoes .ranking-linhas li',els=>els.length),0);
  assert.equal((await p.goto(base+rota+'?periodo=2026-11&codigo=26C4369733',{waitUntil:'load'})).status(),200);
  assert.match(await p.$eval('#vinculos',e=>e.innerText),/associação suspensa/);
  assert.equal((await p.goto(base+rota+'?periodo=2026-10&codigo=23H1250138',{waitUntil:'load'})).status(),200);
  assert.match(await p.$eval('#vinculos',e=>e.innerText),/Nenhuma ligação encontrada/);
  assert.equal(await p.$$eval('#posicoes .ranking-linhas li',els=>els.length),0);
  await p.close();console.log(width+'px: busca por código e CNPJ, dois fundos, conflito e outro mês');
 }
}finally{await b.close()}
