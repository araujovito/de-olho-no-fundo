// Teste do contrato HTTP real, contra o build local.
import assert from 'node:assert/strict';
const base=process.argv[2]??'http://127.0.0.1:3000';
const raiz=base+'/api/evidencias-credito/';
const obter=async(path,status,estado)=>{
  const r=await fetch(raiz+path);
  assert.equal(r.status,status,path);assert.equal(r.headers.get('cache-control'),'no-store');
  const d=await r.json();assert.equal(d.estado,estado,path);return d;
};
const i=await obter('KNCR11',200,'documentado');
assert.equal(i.versaoContrato,1);assert.equal(i.origem,'EDITORIAL_MANUAL');
assert.deepEqual(i.relatos.map(x=>x.codigo),['26B4409996','19E0322333']);
const a=await obter('KNCR11/26B4409996?cnpjClasse=16706958000132',200,'documentado');
assert.equal(a.relato.eventos.registros[0].estado,'aprovacao-documentada-eficacia-nao-verificada');
const b=await obter('KNCR11/19E0322333',200,'documentado');
assert.equal(b.relato.eventos.estado,'nao-verificado');assert.equal(b.relato.sucessao.dataSucessao,null);
assert.equal((await obter('KNCR11/26B4409997',404,'sem-registro')).relato,undefined);
await obter('KNCR11/26B4409996?cnpjClasse=11222333000181',404,'fora-escopo');
await obter('MXRF11/26B4409996',404,'fora-escopo');
await obter('KNCR11/26B4409996?cnpjClasse=foo&cnpjClasse=bar',400,'entrada-invalida');
await obter('KNCR11/invalido',400,'entrada-invalida');
assert.equal((await fetch(raiz+'KNCR11/26B4409996',{method:'POST'})).status,405);
console.log('GET real: índice/detalhe/fonte, ausência, identidade, entrada e método de escrita conferidos');
