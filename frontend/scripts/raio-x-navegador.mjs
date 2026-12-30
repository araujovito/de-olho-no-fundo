import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
const base=process.argv[2]??'http://127.0.0.1:3000';
const rota='/fundos-papel/raio-x';
const browser=await puppeteer.launch({executablePath:process.env.CHROME_PATH??'/usr/bin/chromium',args:['--no-sandbox','--disable-gpu']});
try{
 for(const width of [1366,390]){
  const p=await browser.newPage();await p.setViewport({width,height:900,isMobile:width<500});
  assert.equal((await p.goto(base+'/fundos-papel',{waitUntil:'load'})).status(),200);
  assert.ok(await p.$('a[href="'+rota+'"]'));
  for(const modo of ['', '&direcao=z']){
   assert.equal((await p.goto(base+rota+'?codigo=23H1250138'+modo,{waitUntil:'load'})).status(),200);
   const cards=await p.$$eval('#posicoes .papel-cartao',els=>els.map(e=>({texto:e.innerText,links:[...e.querySelectorAll('a')].map(a=>a.href)})));
   assert.equal(cards.length,2);
   assert.match(cards[0].texto,/KNCR11/);assert.match(cards[0].texto,/142,8 milhões/);assert.doesNotMatch(cards[0].texto,/6,9 milhões/);
   assert.match(cards[1].texto,/KNSC11/);assert.match(cards[1].texto,/6,9 milhões/);assert.doesNotMatch(cards[1].texto,/142,8 milhões/);
   assert.ok(cards[0].links.some(a=>a.includes('1329253#page=16')));assert.ok(cards[1].links.some(a=>a.includes('1329256#page=22')));
   assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),true);
   await p.focus('#raio-x-codigo');await p.keyboard.down('Control');await p.keyboard.press('a');await p.keyboard.up('Control');await p.keyboard.type('19E0322333');
   await p.keyboard.press('Tab');
   assert.equal(await p.evaluate(()=>document.activeElement?.textContent?.trim()),'Consultar');
   await Promise.all([p.waitForNavigation({waitUntil:'load'}),p.keyboard.press('Enter')]);
   const texto=await p.$eval('#posicoes',e=>e.innerText);
   assert.match(texto,/Nenhuma posição documentada/);assert.doesNotMatch(texto,/142,8 milhões|6,9 milhões/);
   assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),true);
  }
  console.log(width+'px: títulos, valores por fundo, fonte, navegação de teclado e ausência (atual e Z)');await p.close();
 }
}finally{await browser.close()}
