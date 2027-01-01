// E2E do catálogo ampliado e das fichas em desktop/celular; API usa amostras fictícias.
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
import { amostraFiisPapel } from './amostras-fiis-papel.mjs';
const base = process.argv[2] ?? 'http://127.0.0.1:3000';
const navegador = await puppeteer.launch({executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium', args:['--no-sandbox','--disable-gpu']});
try {
  for (const [width, height] of [[1366,900],[390,844],[320,640]]) {
    const p = await navegador.newPage();
    await p.setViewport({width,height});
    const ir = async path => (await p.goto(base+path,{waitUntil:'networkidle0'})).status();
    assert.equal(await ir('/fundos-papel'),200);
    assert.equal(await p.$eval('h1',e=>e.textContent.includes('FIIs de papel')),true);
    const esperados = ['HCTR11','IRIM11','KNCR11','KNSC11','KNUQ11','MCCI11','MXRF11','PCIP11','RECR11'];
    // O catálogo é um caderno de verbetes (não mais uma tabela) e mostra o que a API serve: os nove do cadastro
    // conferido têm de estar lá, e a lista inteira é a da API de amostras (que inclui um fundo fora do cadastro).
    const rotas = await p.$$eval('.verbetes .verbete a[href^="/fundos-papel/"]', els=>[...new Set(els.map(a=>a.getAttribute('href').split('/').at(-1)))].sort());
    for (const ticker of esperados) assert.ok(rotas.includes(ticker), ticker+' fora do catálogo');
    assert.deepEqual(rotas,amostraFiisPapel('/api/fundos/papel').map(f=>f.ticker).sort());
    await p.type('#busca-papel','KNCR11');
    await Promise.all([p.waitForNavigation({waitUntil:'networkidle0'}),p.click('form button[type=submit]')]);
    assert.equal(await p.$$('.verbetes .verbete').then(r=>r.length),1);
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
    for (const ticker of ['HCTR11','IRIM11','KNUQ11','MCCI11','PCIP11','RECR11']) {
      assert.equal(await ir('/fundos-papel/'+ticker),200);
      assert.ok(await p.$eval('h1',(e,t)=>e.textContent.includes(t),ticker));
      assert.ok(await p.$eval('#patrimonio',e=>e.textContent.includes('11/2026')));
      const largura = await p.evaluate(()=>document.documentElement.scrollWidth);
      assert.ok(largura<=width+1, `${ticker}: página com ${largura}px em viewport de ${width}px`);
      // Preserva a melhoria da revisão independente: falta de importação não é cobertura zero.
      const medidaAusente = await p.$eval('#credito .peca-radar .peca-conciliacao-medida p > .nd', e=>({
        texto: e.textContent, quebra: getComputedStyle(e).whiteSpace, direita: e.getBoundingClientRect().right,
        explicacao: e.parentElement.nextElementSibling?.textContent,
        barra: e.closest('.peca-conciliacao-medida').querySelector('[role="img"]') !== null,
      }));
      assert.equal(medidaAusente.texto,'não medida');
      assert.match(medidaAusente.explicacao,/Os informes de CRI e de CRA do mês não foram importados/);
      assert.equal(medidaAusente.quebra,'normal');
      assert.ok(medidaAusente.direita<=width+1, `${ticker}: explicação sem medição fora da tela`);
      assert.equal(medidaAusente.barra,false);
    }
    for (const ticker of ['KNIP11','KNHY11','CVBI11']) assert.equal(await ir('/fundos-papel/'+ticker),404);
    await p.close();
    console.log(width+' px: busca, navegação, competências, lacunas e 404 conferidos.');
  }
} finally { await navegador.close(); }
