// E2E do catálogo e da ficha, em desktop/celular; API de teste deve conter KNCR11 e MXRF11.
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
const base = process.argv[2] ?? 'http://127.0.0.1:3000';
const navegador = await puppeteer.launch({executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium', args:['--no-sandbox','--disable-gpu']});
try {
  for (const [width, height] of [[1366,900],[390,844]]) {
    const p = await navegador.newPage();
    await p.setViewport({width,height});
    const ir = async path => (await p.goto(base+path,{waitUntil:'networkidle0'})).status();
    assert.equal(await ir('/fundos-papel'),200);
    assert.equal(await p.$eval('h1',e=>e.textContent.includes('FIIs de papel')),true);
    assert.equal(await p.$$('table tbody tr').then(r=>r.length),3);
    await p.type('#busca-papel','KNCR11');
    await Promise.all([p.waitForNavigation({waitUntil:'networkidle0'}),p.click('form button[type=submit]')]);
    assert.equal(await p.$$('table tbody tr').then(r=>r.length),1);
    await Promise.all([p.waitForNavigation({waitUntil:'networkidle0'}),p.click('a[href="/fundos-papel/KNCR11"]')]);
    assert.equal(await p.$eval('h1',e=>e.textContent.includes('KNCR11')),true);
    assert.ok(await p.$eval('#patrimonio',e=>e.textContent.includes('11/2026')));
    assert.ok(await p.$eval('#carteira',e=>e.textContent.includes('30/09/2026')));
    assert.ok(await p.$eval('#carteira table tbody',e=>e.children.length>0));
    assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),true);
    assert.equal(await ir('/fundos-papel/MXRF11'),200);
    assert.ok(await p.$eval('#carteira',e=>e.textContent.includes('Código não identificado')));
    assert.equal(await ir('/fundos-papel/MXRF11?recorte=sem-codigo'),200);
    assert.ok(await p.$eval('#carteira',e=>e.textContent.includes('carteira completa')));
    assert.equal(await ir('/fundos-papel/MXRF11?busca=POSICAO_INEXISTENTE'),200);
    assert.ok(await p.$eval('#carteira',e=>e.textContent.includes('Nenhuma posição corresponde ao filtro')));
    assert.equal(await ir('/fundos-papel/KNIP11'),404);
    await p.close();
    console.log(width+' px: busca, navegação, competências, lacunas e 404 conferidos.');
  }
} finally { await navegador.close(); }
