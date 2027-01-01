import assert from 'node:assert/strict';
const base=process.argv[2]??'http://127.0.0.1:3000',api=base+'/api/devedores-declarados';
const get=async(q,status=200)=>{const r=await fetch(api+'?'+q);assert.equal(r.status,status,q);assert.equal(r.headers.get('cache-control'),'no-store');return r.json()};
const a=await get('periodo=2026-11&codigo=23H1250138');assert.equal(a.vinculos[0].devedoresDeclarados[0].cnpj,'49152919000190');assert.deepEqual(a.posicoes.map(p=>[p.ticker,p.valor]),[['KNCR11',142.8],['KNSC11',6.9]]);
assert.ok((await get('periodo=2026-11&cnpj=49152919000190')).vinculos.some(v=>v.codigo==='23H1250138'));
assert.equal((await get('periodo=2026-10&codigo=23H1250138')).estado,'sem-registro');
for(const [mes,c,e] of [['2026-11','26C4369733','conflito'],['2026-10','23D1175169','duplicado_mesmo_id'],['2026-11','26E4046156','sem_CNPJ_devedor_valido']]){
 const v=(await get('periodo='+mes+'&codigo='+c)).vinculos[0];assert.equal(v.estado,e);assert.equal(v.devedoresDeclarados.length,0);
}
const g=await get('periodo=2026-11&codigo=23L1538459');assert.equal(g.posicoes.length,1);assert.equal(g.posicoes[0].codigo,null);assert.equal(g.posicoes[0].valor,158.4);
await get('periodo=2026-11&cnpj=49152919000191',400);assert.equal((await fetch(api,{method:'POST'})).status,405);
for(const [q,t] of [['periodo=2026-11&codigo=23H1250138','OPQ Fundo de Investimento Imobiliário'],['periodo=2026-11&codigo=26C4369733','associação suspensa'],['periodo=2026-10&codigo=23H1250138','Nenhuma ligação encontrada'],['periodo=2026-11&codigo=23L1538459','Grupo inteiro']]){
 const r=await fetch(base+'/fundos-papel/devedores-declarados?'+q);assert.equal(r.status,200);assert.ok((await r.text()).includes(t),q);
}
console.log('CVM HTTP: CNPJ, código/mês, conflito, ausência, grupo e UI conferidos');

const novo=await get('periodo=2026-11&cnpj=12ABC34501DE35');assert.equal(novo.estado,'sem-registro');assert.deepEqual(novo.vinculos,[]);assert.deepEqual(novo.posicoes,[]);
for(const id of ['12ABC34501DE36','12АBC34501DE35','12ABC34501DE35\n','12.abc.345/01de-35'])await get('periodo=2026-11&cnpj='+encodeURIComponent(id),400);
for(const [id,mensagem] of [['12.abc.345/01de-35','Nenhuma ligação encontrada'],['12.abc.345/01de-36','Informe um mês e um código exato ou CNPJ válido.'],['12.Аbc.345/01de-35','Informe um mês e um código exato ou CNPJ válido.'],['49.152.919/0001-90','OPQ Fundo de Investimento Imobiliário']]){
 const r=await fetch(base+'/fundos-papel/devedores-declarados?periodo=2026-11&cnpj='+encodeURIComponent(id));assert.equal(r.status,200);const h=await r.text();assert.ok(h.includes(mensagem),id);
 if(id==='12.abc.345/01de-35')assert.ok(h.includes('value="12.ABC.345/01DE-35"'));
}
console.log('CVM HTTP: CNPJ alfanumérico, DV, Unicode, formato UI e legado conferidos');
