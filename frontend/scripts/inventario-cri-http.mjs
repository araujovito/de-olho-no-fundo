import assert from 'node:assert/strict';
const base=process.argv[2]??'http://127.0.0.1:3000';
const root=base+'/api/inventario-cri';
const consultar=async(q,status=200)=>{const r=await fetch(root+q);assert.equal(r.status,status,q);assert.equal(r.headers.get('cache-control'),'no-store');return r.json()};
const todos=await consultar('');assert.equal(todos.linhas.length,245);
assert.deepEqual(todos.cobertura.map(x=>[x.ticker,x.totalLinhas,x.codigosDeclarados,x.multiplos]),[['KNCR11',105,105,0],['KNSC11',89,79,10],['KNUQ11',51,36,15]]);
const mesmo=await consultar('?codigo=23H1250138');assert.deepEqual(mesmo.linhas.map(x=>[x.ticker,x.valor]),[['KNCR11',142.8],['KNSC11',6.9]]);
assert.equal((await consultar('?ticker=KNSC11&identificacao=multiplos')).linhas.length,10);
await consultar('?ticker=KNSC11&cnpjClasse=16706958000132',404);
await consultar('?ticker=KNIP11',404);await consultar('?codigo=TRX',400);
assert.equal((await consultar('?codigo=AAAAAAAAAA')).estado,'sem-registro');
assert.equal((await fetch(root,{method:'POST'})).status,405);
for(const q of ['', '?codigo=23H1250138','?ticker=KNSC11&identificacao=multiplos','?codigo=AAAAAAAAAA','?pagina=100']){
 const r=await fetch(base+'/fundos-papel/inventario'+q);assert.equal(r.status,200,q);
 const h=(await r.text()).replace(/<!--[^]*?-->/g,'');assert.ok(h.includes('Quais títulos o fundo declarou?'));if(!q)assert.match(h,/886\s+linhas declaradas/);else if(q.includes('AAAAAAAAAA'))assert.ok(h.includes('Nenhuma linha encontrada neste recorte'));else if(q.includes('pagina=100'))assert.ok(h.includes('Filtro ou página inválida'));else if(q.includes('23H1250138'))assert.ok(h.includes('142,8')&&h.includes('6,9'));else assert.match(h,/10\s+linhas declaradas/);
}
console.log('Inventário HTTP: 245 linhas, identidade exata, lacunas, filtros e HTML conferidos');
