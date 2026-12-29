// Teste sintético de renderização: fonte trimestral contestada, sem dados de classe/lastro.
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { spawn } from 'node:child_process';
import { once } from 'node:events';
import puppeteer from 'puppeteer-core';
import axe from 'axe-core';
import { corpo } from './api-amostras.mjs';
import { codigoDireto } from '../app/componentes/papel/prova-papel.mjs';
const apiPort = Number(process.env.VIGENCIA_API_PORT ?? 18797);
const webPort = Number(process.env.VIGENCIA_WEB_PORT ?? 13000);
const api = 'http://127.0.0.1:' + apiPort, web = 'http://127.0.0.1:' + webPort;
const rota = '/api/fundos/papel/KNCR11/radar-credito';
const radar = JSON.parse(corpo(rota));
radar.posicoes = radar.posicoes.map(p => ({ ...p, codigo: codigoDireto(p) ? p.codigo : null,
  vinculo:'FONTE_CONTESTADA', tipoInforme:null, evidencia:null, conciliacaoRevisada:null }));
radar.cobertura = { ...radar.cobertura, posicoesLigadas:0, valorLigado:0, fracaoValorLigado:0 };
radar.lacunas.push('FONTE_TRIMESTRAL_CONTESTADA');
radar.aviso += ' Fontes contestadas: posições arquivadas históricas, sem prova de exposição atual.';
const eventos = JSON.parse(corpo(rota + '/eventos'));
Object.assign(eventos, { cobertura: radar.cobertura, eventos: [], totalEventos: 0, totalPaginas: 0,
  lacunas: ['FONTE_TRIMESTRAL_CONTESTADA','EVENTO_COM_FONTE_IDENTIDADE_CONTESTADA','SEM_EVENTO_VIGENTE_VERIFICADO_NO_RECORTE'] });
const server=createServer((req,res)=>{
  const u=new URL(req.url,api);
  const value=u.pathname===rota?JSON.stringify(radar):u.pathname===rota+'/eventos'?JSON.stringify(eventos):corpo(u.pathname,u.search);
  res.writeHead(value?200:404,{'content-type':'application/json'}).end(value??'{}');
}).listen(apiPort,'127.0.0.1');
await once(server,'listening');
const site=spawn(process.execPath, ['node_modules/next/dist/bin/next','start','--hostname','127.0.0.1','--port',String(webPort)],
  { env:{...process.env,FUNDO_API_URL:api,NEXT_TELEMETRY_DISABLED:'1'}, stdio:'inherit' });
let browser;
try {
  for(let i=0;i<30;i++){
    try { if((await fetch(web+'/sobre')).ok)break; } catch {}
    if(i===29)throw Error('site não iniciou');
    await new Promise(r=>setTimeout(r,500));
  }
  browser=await puppeteer.launch({executablePath:process.env.CHROME_PATH??'/usr/bin/chromium',args:['--no-sandbox','--disable-gpu']});
  for(const width of [390,1366]){
    const page=await browser.newPage();
    const errors=[]; page.on('pageerror',e=>errors.push(String(e)));
    await page.setViewport({width,height:844});
    const resp=await page.goto(web+'/fundos-papel/KNCR11?direcao=atual',{waitUntil:'networkidle0'});
    assert.equal(resp.status(),200);
    const text=await page.$eval('#credito',e=>e.innerText);
    assert.match(text,/Fontes contestadas: os dados arquivados são históricos/);
    assert.match(text,/Fonte contestada: vínculo suspenso/);
    assert.match(text,/Vínculos suspensos nesta consulta/i);
    assert.ok(!text.includes('Declarada adimplente'));
    assert.deepEqual(errors,[]);
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),true);
    await page.evaluate(axe.source);
    const violations=await page.evaluate(async()=> (await window.axe.run('#credito')).violations.map(x=>({id:x.id,impact:x.impact})));
    assert.deepEqual(violations,[]);
    console.log(`Fonte contestada: HTTP 200, aviso, vínculo suspenso, evento omitido, axe ok em ${width}px.`);
    await page.close();
  }
} finally {
  if(browser)await browser.close();
  site.kill('SIGTERM'); server.close();
}
