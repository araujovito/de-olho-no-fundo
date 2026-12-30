import assert from 'node:assert/strict';
import {test} from 'node:test';
import dados from './app/dados/inventario-cri-novembro-2026.json' with {type:'json'};
import {criarInventario,inventarioCRI,respostaInventario} from './app/fundos-papel/inventario-cri.mjs';
test('todas as linhas CRI de 3 fundos; grupo não vira código ou título único',()=>{
 const r=inventarioCRI.consulta();assert.equal(r.status,200);assert.equal(r.corpo.linhas.length,245);
 assert.deepEqual(r.corpo.cobertura.map(f=>[f.ticker,f.totalLinhas,f.codigosDeclarados,f.multiplos,f.semCodigo]),[['KNCR11',105,105,0,0],['KNSC11',89,79,10,0],['KNUQ11',51,36,15,0]]);
 const grupos=inventarioCRI.consulta({identificacao:'multiplos'}).corpo.linhas;
 assert.equal(grupos.length,25);assert.ok(grupos.every(l=>l.codigo===null&&l.codigoOriginal==='Múltiplos³'&&l.evidencia===null));
 assert.equal(r.corpo.cobertura[1].sha256,null);
 assert.equal(new Set(r.corpo.linhas.map(l=>l.ticker+'/'+l.linha)).size,245);
});
test('busca exata mantém valores e fontes por fundo, não por nome',()=>{
 const r=inventarioCRI.consulta({c:'23H1250138'}).corpo.linhas;
 assert.deepEqual(r.map(l=>[l.ticker,l.valor,l.percentual,l.linha,l.documento]),[['KNCR11',142.8,1.1,22,1407672],['KNSC11',6.9,.3,75,1407678]]);
 assert.ok(r.every(l=>l.evidencia?.tipo==='raio-x'));
 assert.equal(inventarioCRI.consulta({ticker:'KNCR11',cnpjClasse:'35864448000138'}).status,404);
 assert.equal(inventarioCRI.consulta({ticker:'KNSC11',c:'26E4046156'}).corpo.estado,'sem-registro');
 assert.equal(inventarioCRI.consulta({ticker:'KNIP11'}).status,404);
 assert.equal(inventarioCRI.consulta({c:'TREF01DX27'}).corpo.linhas[0].ticker,'KNSC11');
 assert.equal(inventarioCRI.consulta({c:'23h1250138'}).status,400);
});
test('link de evidência exige correspondência exata de classe e título',()=>{
 const a=inventarioCRI.consulta({c:'19E0322333'}).corpo.linhas;
 assert.equal(a.find(l=>l.ticker==='KNCR11').evidencia.tipo,'rastreio');
 const b=inventarioCRI.consulta({c:'19E0311712'}).corpo.linhas;
 assert.equal(b.find(l=>l.ticker==='KNSC11').evidencia.tipo,'raio-x');
 assert.equal(inventarioCRI.consulta().corpo.linhas.find(l=>l.codigo==='24K2329024').evidencia,null);
});
for(const [nome,mutar] of [
 ['fundo ausente',d=>d.fundos.pop()],
 ['linha removida',d=>d.fundos[0].linhas.pop()],
 ['duplicada',d=>d.fundos[0].linhas[1]=d.fundos[0].linhas[0]],
 ['classe divergente',d=>d.fundos[0].cnpjClasse=d.fundos[1].cnpjClasse],
 ['documento trocado',d=>d.fundos[0].documento=1407678],
 ['hash falso',d=>d.fundos[1].sha256='a'.repeat(64)],
 ['página ausente',d=>d.fundos[0].linhas[0].pagina=10],
 ['valor divergente',d=>d.fundos[0].linhas[0].valor++],
 ['percentual divergente',d=>d.fundos[0].linhas[0].percentual++],
 ['identificação desconhecida',d=>d.fundos[1].linhas[0].identificacao='devedor-confirmado'],
 ['grupo recebe código inventado',d=>d.fundos[1].linhas[0].codigo='23H1250138'],
 ['literal alterado',d=>d.fundos[0].linhas[0].codigoOriginal='23H1250138'],
 ['competência divergente',d=>d.fundos[0].periodo='2026-10'],
])test('acervo completo suspenso: '+nome,()=>{const d=structuredClone(dados);mutar(d);assert.deepEqual(criarInventario(d).consulta(),{status:503,corpo:{estado:'indisponivel'}})});
test('HTTP valida filtros duplicados e no-store',async()=>{
 const r=respostaInventario(new Request('http://localhost/api/inventario-cri?ticker=KNCR11&ticker=KNSC11'));
 assert.equal(r.status,400);assert.equal(r.headers.get('cache-control'),'no-store');
});
