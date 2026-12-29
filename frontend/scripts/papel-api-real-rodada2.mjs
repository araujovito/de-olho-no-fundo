// Independent integration test. Requires disposable PostgreSQL with official 2026 FII/CRI/CRA inputs,
// synthetic approval of the June/September MXRF snapshots and a test-only JFL event (FNET 1416270).
// Do not run against production. This test does not approve or register anything.
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
const [siteArg, apiArg] = process.argv.slice(2);
function loopback(v) { const u = new URL(v); assert.equal(u.protocol,'http:'); assert.equal(u.hostname,'127.0.0.1'); assert.equal(u.pathname,'/'); return u.origin; }
const site = loopback(siteArg), api = loopback(apiArg), tickers = ['HCTR11','IRIM11','KNCR11','KNSC11','KNUQ11','MCCI11','MXRF11','PCIP11','RECR11'];
async function json(path, status=200) { const r=await fetch(api+path); assert.equal(r.status,status,path); return status===200 ? r.json() : null; }
const root='/api/fundos/papel/', v1='/api/v1/fundos/papel/';
const mx=await json(root+'MXRF11/radar-credito?dataReferencia=2026-09-30');
assert.equal(mx.fonteFii.dataReferencia,'2026-09-30'); assert.equal(mx.cobertura.posicoesCriCra,98); assert.equal(mx.cobertura.posicoesLigadas,46);
assert.equal(mx.posicoes.find(x=>x.registroCsv===38506)?.vinculo,'SEM_CODIGO_DIRETO','JFL cannot be attached through an ambiguous key');
for(const [registro,codigo] of [[38594,'24F2269312'],[38488,'24F2269311']]) { const p=mx.posicoes.find(x=>x.registroCsv===registro); assert.equal(p?.codigo,codigo); assert.equal(p?.vinculo,'CONFIRMADO_CODIGO_CHAVE'); assert.equal(p?.evidencia?.cnpjEmissora,'08769451000108'); }
const ev=await json(root+'radar-credito/ativos/23I1696564/eventos'); assert.equal(ev.totalEventos,1); assert.equal(ev.eventos[0].evento.ativo.codigo,'23I1696564'); assert.equal(ev.eventos[0].evento.declaracao.natureza,'PREVISTO'); assert.equal(ev.eventos[0].evento.evidencia.documentoId,1416270); assert.equal(ev.eventos[0].posicoesTrimestrais.length,0);
for(const codigo of ['23I1696564','24F2269311','24F2269312']) { const e=await json(root+`MXRF11/radar-credito/eventos?dataReferencia=2026-09-30&codigo=${codigo}`); assert.equal(e.totalEventos,0,`No fund event for ${codigo}`); }
for(const [mes,n] of [['2026-06',null],['2026-09',46]]) { const a=await json(root+`MXRF11/conciliacao/${mes}`); assert.equal(a.situacao,'REVISADO'); if(n!==null) assert.equal(a.resumo.lotesLigados,n); }
await json(root+'MXRF11/conciliacao/2026-10',404);
const h=await json(root+'MXRF11/carteira/comparacao?de=2026-06&ate=2026-09'); assert.equal(h.comparacao.codigosComparaveis,43);
const c=await json(v1+'comparacao-carteira?tickers=MXRF11,KNCR11&dataReferencia=2026-06-30'); assert.equal(c.dataReferencia,'2026-06-30'); assert.equal(c.fundosComparaveis,2);
const d=await json(v1+'comparacao-dividendos?tickers=MXRF11,KNCR11&competencia=2026-09'); assert.equal(d.situacao,'BASES_INCOMPATIVEIS');
for(const t of tickers) {const f=await json(root+t); assert.equal(f.ticker,t); const tr=await json(v1+t+'/dividendos/trimestral?de=2026-03&ate=2026-09'); assert.equal(tr.ticker,t); }
console.log('HTTP oficial: nove fundos, conciliações 06/09, outubro 404, histórico, resultado trimestral, JFL sem vínculo, Riza distintos e bases de dividendos incompatíveis.');
const browser=await puppeteer.launch({executablePath:process.env.CHROME_PATH,args:['--no-sandbox','--disable-dev-shm-usage'],headless:true});
try { const pageErrors=[];
 for(const width of [390,1366]) { const page=await browser.newPage(); page.on('pageerror',e=>pageErrors.push(String(e))); await page.setViewport({width,height:900});
  for(const t of tickers) { const url=site+'/fundos-papel/'+t; const resp=await page.goto(url,{waitUntil:'domcontentloaded',timeout:60000}); assert.equal(resp.status(),200,url); await page.waitForSelector('.peca-radar',{timeout:15000});
    const s=await page.evaluate(()=>({title:document.title,body:document.body.innerText,overflow:document.documentElement.scrollWidth>innerWidth,invalid:[...document.querySelectorAll('[data-estado="invalido"]')].map(x=>x.innerText),radar:document.querySelector('.peca-radar')?.dataset.estado,historico:document.querySelector('.peca-historico')?.dataset.estado,trimestral:document.querySelector('.peca-trimestral')?.dataset.estado}));
    assert.equal(s.overflow,false,`${t} ${width}: overflow`); assert.equal(s.invalid.length,0,`${t} ${width}: ${s.invalid.join('; ')}`); assert.equal(s.radar,'com-dados',`${t} radar`); assert.equal(s.historico,'com-dados',`${t} histórico`); assert.ok(s.trimestral,`${t} resultado trimestral`);
    if(t==='MXRF11') { assert.equal(await page.$eval('.peca-conciliacao-mes',el=>el.dataset.estado),'com-dados'); assert.equal(await page.$eval('.peca-eventos',el=>el.dataset.estado),'sem-eventos'); assert.ok(!s.body.includes('23I1696564'),'JFL must not appear as verified event in fund'); }
    console.log(`${t} ${width}px: radar/histórico/resultado sem erro ou overflow`);
  }
  for(const url of ['/fundos-papel/MXRF11?historico=2026-06-30','/fundos-papel/comparar?fundos=MXRF11,KNCR11&data=2026-06-30&mes=2026-09']) { const resp=await page.goto(site+url,{waitUntil:'domcontentloaded',timeout:60000}); assert.equal(resp.status(),200,url); await page.waitForSelector(url.includes('historico=')?'.historico-informe':'#data-base',{timeout:15000}); const s=await page.evaluate(()=>({overflow:document.documentElement.scrollWidth>innerWidth,invalid:[...document.querySelectorAll('[data-estado="invalido"]')].map(x=>x.innerText),historico:document.querySelector('.historico-informe')?.dataset.referencia,compare:!!document.querySelector('#data-base'),mes:!!document.querySelector('#mesmo-mes')})); assert.equal(s.overflow,false,url); assert.equal(s.invalid.length,0,`${url}: ${s.invalid.join('; ')}`); if(url.includes('historico=')) assert.equal(s.historico,'2026-06-30'); else {assert.ok(s.compare);assert.ok(s.mes);} console.log(`${url} ${width}px: OK`); }
  await page.close();
 }
 assert.deepEqual(pageErrors,[]);
} finally {await browser.close();}
