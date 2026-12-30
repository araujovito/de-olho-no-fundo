import assert from 'node:assert/strict';
const base=process.argv[2]??'http://127.0.0.1:3000',root=base+'/api/inventario-cri/v2';
const get=async(q,status=200)=>{const r=await fetch(root+q);assert.equal(r.status,status,q);assert.equal(r.headers.get('cache-control'),'no-store');return r.json()};
const todos=await get('');assert.equal(todos.linhas.length,886);assert.equal(todos.cobertura.length,9);
assert.equal((await get('?periodo=2026-11')).linhas.length,742);
assert.equal((await get('?periodo=2026-10')).linhas.length,144);
const a=await get('?ticker=MCCI11&codigo=23L1538459'),b=await get('?ticker=MCCI11&codigo=25A1296532');
assert.deepEqual(a.linhas,b.linhas);assert.equal(a.linhas[0].codigo,null);assert.equal(a.linhas[0].valor,158.4);
assert.equal((await get('?ticker=IRIM11')).linhas[0].valor,null);
assert.equal((await get('?ticker=PCIP11')).linhas.length,222);
assert.equal((await get('?ticker=MXRF11&codigo=14B0058368')).referenciasSemLinha.length,1);
await get('?ticker=KNIP11',404);await get('?periodo=2026-12',400);
assert.equal((await fetch(root,{method:'POST'})).status,405);
for(const [q,termos] of [
 ['', ['886 linhas declaradas']],
 ['?ticker=IRIM11',['150 linhas declaradas','Valor não divulgado']],
 ['?ticker=MCCI11&codigo=23L1538459',['Valor e percentual do grupo inteiro','Fonte do percentual']],
 ['?ticker=PCIP11',['222 linhas declaradas','aba Carteira, célula D7']],
 ['?ticker=HCTR11&periodo=2026-11',['Nenhuma linha encontrada']],
 ['?ticker=HCTR11&periodo=2026-10',['56 linhas declaradas','Estado declarado pelo gestor']],
 ['?ticker=MXRF11&codigo=14B0058368',['citado no relatório de outubro']],
]){
 const r=await fetch(base+'/fundos-papel/inventario'+q);assert.equal(r.status,200,q);
 const h=(await r.text()).replace(/<!--[^]*?-->/g,'');
 for(const t of termos)assert.ok(h.includes(t),q+': '+t);
}
console.log('Inventário v2 HTTP: 9 fundos, períodos, grupo, fontes, valores ausentes e estados validados');
