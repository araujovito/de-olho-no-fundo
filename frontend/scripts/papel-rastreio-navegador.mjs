import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
const base=process.argv[2]??'http://127.0.0.1:3000';
const rota='/fundos-papel/KNCR11/rastreio';
const browser=await puppeteer.launch({executablePath:process.env.CHROME_PATH??'/usr/bin/chromium',args:['--no-sandbox','--disable-gpu']});
try {
  for(const width of [1366,390]) {
    const p=await browser.newPage();await p.setViewport({width,height:900});
    assert.equal((await p.goto(base+'/fundos-papel/KNCR11',{waitUntil:'load'})).status(),200);
    assert.ok(await p.$('a[href="'+rota+'"]'));
    assert.equal((await p.goto(base+rota,{waitUntil:'load'})).status(),200);
    const texto=()=>p.$eval('#trilha',el=>el.innerText);
    assert.match(await texto(),/JHSF Malls S\.A\./);assert.match(await texto(),/425\.261\.000/);
    assert.match(await texto(),/417,0 milhões/);assert.match(await texto(),/Aprovação documentada; eficácia e implementação não verificadas/);
    assert.match(await texto(),/181, 182 e 183/);assert.ok(await p.$('a[href*="1329253#page=19"]'));assert.ok(await p.$('a[href*="1407672#page=7"]'));
    assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),true);
    assert.equal((await p.goto(base+rota+'?codigo=19E0322333',{waitUntil:'load'})).status(),200);
    assert.match(await texto(),/Mudança de emissor documentada/);assert.match(await texto(),/Não identificamos a data exata da sucessão/);
    assert.match(await texto(),/310,0 milhões/);assert.doesNotMatch(await texto(),/Aprovação documentada; eficácia e implementação não verificadas/);
    assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),true);
    await p.$eval('#rastreio-codigo',e=>{e.value='26B4409997';});
    await Promise.all([p.waitForNavigation({waitUntil:'load'}),p.click('form.recorte button[type=submit]')]);
    assert.match(await texto(),/Nenhum registro documental conferido/);assert.doesNotMatch(await texto(),/417,0 milhões|JHSF Malls S\.A\./);
    assert.equal((await p.goto(base+'/fundos-papel/MXRF11/rastreio',{waitUntil:'load'})).status(),404);
    console.log(width+'px: ficha, fontes, dois códigos, condição, ausência e fundo fora de escopo conferidos');
    await p.close();
  }
} finally {await browser.close();}
