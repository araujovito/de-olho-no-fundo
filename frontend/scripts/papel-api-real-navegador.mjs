// Verificação independente HTTP/navegador para os ZIPs oficiais de novembro/setembro de 2026.
// Execute somente contra Spring + PostgreSQL descartáveis e Next local, nunca produção.
// Não cria revisão, não altera o banco e não substitui dados por fixtures JavaScript.
// Uso: CHROME_PATH=/caminho/chrome node scripts/papel-api-real-navegador.mjs http://127.0.0.1:4352 http://127.0.0.1:4351
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
import {FUNDOS_PAPEL, resumoPosicoes} from '../app/fundos-papel.mjs';
const [site,api] = process.argv.slice(2);
assert.ok(site && api, 'Informe as URLs HTTP do Next e Spring locais');
for (const url of [site, api]) {
  const u = new URL(url);
  assert.ok(u.protocol === 'http:' && u.hostname === '127.0.0.1' && !u.username && !u.password && u.pathname === '/' && !u.search && !u.hash,
    'Teste restrito a servidores HTTP locais: 127.0.0.1');
}
const get = async path => {
  const r = await fetch(api+path);
  if (r.status===404) return null;
  assert.equal(r.status,200,path);
  return r.json();
};
const prefix='/api/fundos/papel';
const fundos=await get(prefix);
assert.deepEqual(fundos.map(f=>f.ticker).sort(),FUNDOS_PAPEL.map(f=>f.ticker).sort());
const dados=new Map();
for(const f of fundos){
  const [ficha,radar,conc]=await Promise.all([get(prefix+'/'+f.ticker),get(prefix+'/'+f.ticker+'/radar-credito'),get(prefix+'/'+f.ticker+'/conciliacao')]);
  assert.equal(ficha.cnpjClasse,FUNDOS_PAPEL.find(x=>x.ticker===f.ticker).cnpjClasse);
  assert.equal(ficha.mensal.competencia,'2026-11-01',f.ticker);
  assert.equal(ficha.trimestral.dataReferencia,'2026-09-30',f.ticker);
  assert.equal(ficha.trimestral.posicoes,ficha.ativos.length);
  const r=resumoPosicoes(ficha.ativos);
  assert.equal(radar.cnpjClasse,ficha.cnpjClasse);
  assert.equal(radar.fonteFii.dataReferencia,ficha.trimestral.dataReferencia);
  assert.equal(radar.fonteFii.versao,ficha.trimestral.versao);
  assert.equal(radar.fonteFii.arquivoSha256,ficha.trimestral.arquivoSha256);
  assert.equal(radar.cobertura.posicoesCriCra,r.credito);
  assert.equal(radar.situacaoFundo,'NAO_VERIFICADO');
  assert.equal(radar.fonteCri.competencia,'2026-09-01');
  assert.equal(radar.cobertura.posicoesLigadas,radar.posicoes.filter(x=>x.vinculo==='CONFIRMADO_CODIGO_CHAVE').length);
  assert.ok(Math.abs(radar.cobertura.valorCriCra-r.valorCredito)<.011);
  if(conc) assert.equal(conc.dataReferencia,ficha.trimestral.dataReferencia);
  if(conc?.situacao==='REVISADO'){
    assert.equal(conc.resumo.informe.versao,ficha.trimestral.versao);
    assert.equal(conc.resumo.informe.sha256,ficha.trimestral.arquivoSha256);
    assert.ok(Math.abs(conc.resumo.totalInformeReais-r.valorCredito)<.011);
  }
  dados.set(f.ticker,{ficha,radar,conc});
  console.log('API',f.ticker,'ativos',ficha.ativos.length,'crédito',r.credito,'sem código',r.semCodigo,'radar',radar.cobertura.posicoesLigadas,'conciliação',conc?.situacao??'404');
}
assert.equal(dados.get('KNCR11').radar.cobertura.posicoesLigadas,115);
assert.equal(dados.get('KNSC11').radar.cobertura.posicoesLigadas,119);
assert.equal(dados.get('MXRF11').radar.cobertura.posicoesLigadas,0);
assert.equal(dados.get('KNCR11').conc?.situacao,'REVISADO','A aprovação deve ser do fixture, em banco descartável');
assert.equal(dados.get('KNSC11').conc?.situacao,'PENDENTE_REVISAO');
const browser=await puppeteer.launch({executablePath:process.env.CHROME_PATH ?? '/usr/bin/chromium',args:['--no-sandbox','--disable-gpu']});
try{
  for(const [width,height] of [[1366,900],[390,844]]){
    const p=await browser.newPage(); const errors=[]; p.on('pageerror',e=>errors.push(String(e))); await p.setViewport({width,height}); p.setDefaultTimeout(120000);
    const ir=async caminho=>{const r=await p.goto(site+caminho,{waitUntil:'networkidle0'});return r.status()};
    const text=sel=>p.$eval(sel,e=>e.textContent);
    const semOverflow=async rota=>{const a=await p.evaluate(()=>({vw:innerWidth,sw:document.documentElement.scrollWidth,fora:[...document.querySelectorAll('main *')].filter(e=>{const b=e.getBoundingClientRect();return b.width>0 && b.right>innerWidth+1&&!e.closest('.table-wrap')}).slice(0,8).map(e=>({tag:e.tagName,classe:String(e.className),texto:e.textContent.slice(0,100),right:e.getBoundingClientRect().right}))})); assert.ok(a.sw<=width+1,rota+' '+JSON.stringify(a));};
    assert.equal(await ir('/fundos-papel'),200);
    assert.deepEqual(await p.$$eval('.verbetes .verbete a[href^="/fundos-papel/"]',els=>[...new Set(els.map(a=>a.getAttribute('href').split('/').at(-1)))].sort()),[...dados.keys()].sort());
    await semOverflow('catálogo');
    for(const [t,{ficha,radar,conc}] of dados){
      assert.equal(await ir('/fundos-papel/'+t),200);
      assert.match(await text('h1'),new RegExp(t));
      assert.match(await text('#patrimonio'),/11\/2026/);
      assert.match(await text('#carteira'),/30\/09\/2026/);
      assert.equal(await p.$$eval('#carteira tbody tr',r=>r.length),ficha.ativos.length,t+' posições na tabela');
      assert.equal(await p.$eval('#credito [data-estado]',e=>e.dataset.estado),'com-dados',t+' radar');
      if(radar.fonteCri && radar.cobertura.fracaoValorLigado!==null){
        assert.match(await text('#credito .peca-numero-grande'),new RegExp((radar.cobertura.fracaoValorLigado*100).toLocaleString('pt-BR',{minimumFractionDigits:2,maximumFractionDigits:2}).replace('.','\\.')+'%'));
      }else if(!radar.fonteCri) assert.match(await text('#credito'),/não medida/);
      if(conc?.situacao==='REVISADO') assert.equal(await p.$eval('#conciliacao [data-estado]',e=>e.dataset.estado),'com-dados');
      else assert.notEqual(await p.$eval('#conciliacao [data-estado]',e=>e.dataset.estado),'com-dados');
      assert.match(await text('#dividendos'),/Sem acompanhamento/i);
      await semOverflow(t);
      console.log('UI',width,t,'OK');
    }
    assert.equal(await ir('/fundos-papel/comparar?fundos=KNCR11,KNSC11,MXRF11,PCIP11'),200);
    assert.match(await text('h1'),/Comparar FIIs de papel/);
    assert.match(await text('#mensal'),/11\/2026/);
    assert.match(await text('#carteira'),/30\/09\/2026/);
    await semOverflow('comparador');
    for(const t of ['KNIP11','KNHY11','CVBI11','FICT11']) assert.equal(await ir('/fundos-papel/'+t),404,t);
    assert.deepEqual(errors,[]); await p.close();
  }
  console.log('INTEGRAÇÃO REAL 9 FUNDOS OK');
}finally{await browser.close()}
