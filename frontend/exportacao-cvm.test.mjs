import assert from 'node:assert/strict';
import {test} from 'node:test';
import {createHash} from 'node:crypto';
import dados from './app/dados/cvm-cri-devedores.mjs';
import {criarBuscaDevedores,buscaDevedores,respostaExportacaoCvm} from './app/fundos-papel/devedores-cvm.mjs';
import {GET} from './app/api/devedores-declarados/exportar/route.js';
const url='http://localhost/api/devedores-declarados/exportar';
const sha256=s=>createHash('sha256').update(s).digest('hex');
test('download reproduz projeção CVM, metadados, estados e hash',async()=>{
 const r=GET(new Request(url)),body=await r.text(),v=JSON.parse(body);
 assert.equal(r.status,200);
 assert.equal(r.headers.get('content-disposition'),'attachment; filename="cvm-cri-devedores-2026-12-30-v1.json"');
 assert.match(r.headers.get('content-type'),/^application\/json/);
 assert.equal(r.headers.get('cache-control'),'no-store');
 assert.equal(r.headers.get('content-digest'),'sha-256=:'+createHash('sha256').update(body).digest('base64')+':');
 assert.equal(v.versaoContrato,1);
 assert.equal(v.fonte.licenca,'ODbL 1.0');
 assert.equal(v.fonte.sha256,'46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a');
 assert.equal(v.vinculos.length,748);
 assert.equal(new Set(v.vinculos.map(x=>x.competencia+'/'+x.codigo)).size,748);
 assert.equal(v.integridade.sha256,sha256(JSON.stringify(v.vinculos)));
 assert.equal(v.integridade.sha256,'f7c12ac56fbb5c0af3d45d588ac5789ff6388471444b3074d9d0f7167ed1dd2c');
 assert.equal(await GET(new Request(url)).text(),body);
 const cont={};
 for (const [i,x] of v.vinculos.entries()){
   assert.deepEqual(Object.keys(x),['competencia','codigo','estado','documentos','devedoresDeclarados','quantidadeLinhasDevedor']);
   let [m,c,e,,docs,devs,n]=dados[i];
   assert.deepEqual([x.competencia,x.codigo,x.estado,x.devedoresDeclarados.map(d=>d.cnpj),x.quantidadeLinhasDevedor],[m,c,e,devs,n]);
   assert.deepEqual(x.documentos.map(d=>Object.values(d)),docs);
   for (const d of x.devedoresDeclarados) {
     assert.deepEqual(Object.keys(d),['cnpj']);
     assert.match(d.cnpj,/^\d{14}$/);
     assert.ok(!x.documentos.some(doc=>doc.cnpjEmissora===d.cnpj));
   }
   cont[e]=(cont[e]??0)+1;
 }
 assert.deepEqual(cont,v.cobertura.estados);
 for(const termo of ['KNCR11','MCCI11','OPQ Fundo','fnet.bmfbovespa','fonteValor','percentualBruto','identidadeDocumentada','posicoes'])assert.ok(!body.includes(termo),termo);
});
test('ausência não vira zero e conflito não vira devedor',()=>{
 const rows=buscaDevedores.extrairCvm().corpo.vinculos;
 for(const e of ['sem_match','conflito','duplicado_mesmo_id']){
  const x=rows.find(r=>r.estado===e);
  assert.equal(x.quantidadeLinhasDevedor,null);
  assert.deepEqual(x.devedoresDeclarados,[]);
 }
 assert.equal(rows.find(x=>x.codigo==='26E4046156').estado,'sem_CNPJ_devedor_valido');
});
test('exportação bloqueia corrupção e query ambígua',async()=>{
 const mut=structuredClone(dados);mut.pop();
 const b=criarBuscaDevedores(mut);
 assert.deepEqual(b.extrairCvm(),{status:503,corpo:{estado:'indisponivel'}});
 const bad=respostaExportacaoCvm(new Request(url),b);
 assert.equal(bad.status,503);assert.equal(bad.headers.get('content-disposition'),null);assert.deepEqual(await bad.json(),{estado:'indisponivel'});
 for(const q of ['?periodo=2026-11','?foo=','?periodo=2026-11&periodo=2026-10']) {
  const r=GET(new Request(url+q));
  assert.equal(r.status,400);
  assert.equal(r.headers.get('content-disposition'),null);
 }
});
test('consulta original mantém valores de cada fundo, não é alterada pelo download',()=>{
 const a=buscaDevedores.consulta({m:'2026-11',c:'23H1250138'});
 buscaDevedores.extrairCvm();
 const b=buscaDevedores.consulta({m:'2026-11',c:'23H1250138'});
 assert.deepEqual(a,b);
 assert.deepEqual(b.corpo.posicoes.map(p=>[p.ticker,p.valor]),[['KNCR11',142.8],['KNSC11',6.9]]);
});
