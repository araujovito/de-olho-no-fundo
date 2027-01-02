// Teste real em navegador. Iniciar Next + API de amostras; CHROME_PATH=/caminho node scripts/calculadora-navegador.mjs [base] [dir capturas opcional]
import assert from 'node:assert/strict';
import { readFileSync, mkdirSync } from 'node:fs';
import { createRequire } from 'node:module';
import puppeteer from 'puppeteer-core';
const req = createRequire(import.meta.url);
const axe = readFileSync(req.resolve('axe-core/axe.min.js'),'utf8');
const [base='http://127.0.0.1:3000',capturas]=process.argv.slice(2);
if(capturas) mkdirSync(capturas,{recursive:true});
const b=await puppeteer.launch({executablePath:process.env.CHROME_PATH??'/usr/bin/chromium',args:['--no-sandbox','--disable-gpu']});
const fmt=n=>new Intl.NumberFormat('pt-BR',{style:'currency',currency:'BRL'}).format(n);
const expected=(ano,aporte=500,taxa=.08,inicial=0)=>{let saldo=inicial; for(let m=0;m<ano*12;m++) saldo=saldo*Math.pow(1+taxa,1/12)+aporte; return fmt(saldo)};
async function open(p,path){const r=await p.goto(base+path,{waitUntil:'networkidle0'});assert.equal(r.status(),200);}
async function click(p,selector){await p.waitForSelector(selector); await Promise.all([p.waitForNavigation({waitUntil:'networkidle0'}),p.click(selector)]);}
async function set(p,id,v){await p.click(id,{clickCount:3});await p.keyboard.press('Backspace');await p.type(id,String(v));}
async function checkPage(p,tag,width){
 const sizes=await p.evaluate(()=>({view:document.documentElement.clientWidth,body:document.documentElement.scrollWidth}));
 assert.equal(sizes.view,width,tag+' viewport'); assert.ok(sizes.body<=sizes.view+1,tag+' overflow '+JSON.stringify(sizes));
 await p.addScriptTag({content:axe});
 const violations=await p.evaluate(async()=> (await axe.run(document,{runOnly:{type:'tag',values:['wcag2a','wcag2aa','wcag21a','wcag21aa','wcag22aa','best-practice']}})).violations.map(v=>({id:v.id,impact:v.impact,targets:v.nodes.map(n=>n.target)})));
 console.log(width,tag,JSON.stringify(violations));
 assert.equal(violations.filter(v=>['serious','critical'].includes(v.impact)).length,0);
 if(capturas) await p.screenshot({path:capturas+'/'+width+'-'+tag+'.png'});
}
try{
for(const width of [320,360,390]){
 const p=await b.newPage();
 await p.setViewport({width,height:844,isMobile:true,hasTouch:true});
 const errors=[];p.on('pageerror',e=>errors.push(e.message));
 await open(p,'/'); await checkPage(p,'home',width);
 const editorial=await p.evaluate(()=>{
  const atalho=document.querySelector('main a.calc-atalho');
  const grafico=[...document.querySelectorAll('main svg[role="img"]')].find(e=>e.getBoundingClientRect().height>0);
  const links=document.querySelector('main .navegacao-editorial');
  const r=atalho.getBoundingClientRect();
  return {top:r.top,bottom:r.bottom,height:r.height,viewport:innerHeight,
    grafico:grafico?.getBoundingClientRect().top,links:links.getBoundingClientRect().top};
 });
 assert.ok(editorial.top>=0&&editorial.bottom<=editorial.viewport&&editorial.height>=44, width+' atalho do simulador fora da tela ou pequeno');
 assert.ok(editorial.grafico!=null&&editorial.links>editorial.grafico, width+' navegação secundária antes do gráfico');
 await click(p,'a[href="/devedor/copagri"]'); await checkPage(p,'dossie',width);
 const source=await p.evaluate(()=>[...document.querySelectorAll('a[href]')].map(a=>({href:a.href,text:a.innerText})).find(a=>a.href.includes('fnet.bmfbovespa.com.br')&&a.href.includes('id=')));
 assert.ok(source,'fonte FNET ausente'); console.log(width,'fonte',source);
 assert.match(await p.evaluate(()=>document.body.innerText),/competência|set\/2026|out\/2026|setembro|outubro/i);
 await open(p,'/'); await click(p,'a[href="/como-foi-feito"]'); await checkPage(p,'tecnica',width);
 await open(p,'/'); await click(p,'a[href="/calculadora"]'); await checkPage(p,'calc',width);
 const saldo=()=>p.$eval('.calc-resultados > div:last-child strong',n=>n.textContent);
 assert.equal(await saldo(),expected(30));
 for(const ano of [10,20,30]){await set(p,'#calc-anos',ano);assert.equal(await saldo(),expected(ano));}
 await set(p,'#calc-taxa',6); assert.equal(await saldo(),expected(30,500,.06));
 await set(p,'#calc-aporte',100);assert.equal(await saldo(),expected(30,100,.06));
 assert.equal(await p.$$eval('tbody tr',els=>els.length),31);
 const buttons=await p.$$('.calc-acoes button');
 await buttons[1].focus(); await p.keyboard.press('Enter'); await p.waitForSelector('input[readonly]');
 const shared=await p.$eval('input[readonly]',n=>n.value);assert.equal(new URL(shared).origin,new URL(base).origin);assert.equal([...new URL(shared).searchParams.keys()].length,4);
 await p.goto(shared,{waitUntil:'networkidle0'}); assert.equal(await saldo(),expected(30,100,.06));
 await p.$eval('.calc-acoes button',n=>n.focus()); await p.keyboard.press('Enter');assert.equal(await saldo(),expected(30));
 await set(p,'#calc-anos',51); await p.waitForSelector('[role="alert"]');assert.equal(await p.$eval('.calc-acoes button:last-child',n=>n.disabled),true);
 await p.$eval('.calc-acoes button',n=>n.focus());await p.keyboard.press('Enter');assert.equal(await saldo(),expected(30));
 await set(p,'#calc-taxa',-2);assert.equal(await saldo(),expected(30,500,-.02));
 assert.match(await p.evaluate(()=>document.body.innerText),/perda/i);
 await p.$eval('.calc-acoes button',n=>n.focus());await p.keyboard.press('Enter');assert.equal(await saldo(),expected(30));
 await open(p,'/fundos-papel/devedores-declarados'); await checkPage(p,'exportacao',width);
 const exportLink='a[href="/api/devedores-declarados/exportar"]';
 await p.waitForSelector(exportLink,{visible:true});
 assert.match(await p.$eval(exportLink,n=>n.textContent),/748 pares.*ODbL/);
 await p.$eval(exportLink,n=>n.focus());
 assert.equal(await p.$eval(exportLink,n=>document.activeElement===n),true);
 assert.deepEqual(errors,[]);
 console.log(width,'fluxo e cenários OK (teclado Enter em compartilhar e restaurar)');
 await p.close();
}
}finally{await b.close()}
