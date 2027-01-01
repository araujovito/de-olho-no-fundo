import assert from 'node:assert/strict';
import {test} from 'node:test';
import dados from './app/dados/cvm-cri-devedores.mjs';
import {buscaDevedores,criarBuscaDevedores,respostaBuscaDevedores,normalizarCnpjBusca,formatarCnpjBusca} from './app/fundos-papel/devedores-cvm.mjs';
test('OPQ: mesmo código e mês, duas posições próprias e nome fonte',()=>{
 const r=buscaDevedores.consulta({m:'2026-11',c:'23H1250138'});assert.equal(r.status,200);
 const v=r.corpo.vinculos[0];assert.equal(v.devedoresDeclarados[0].cnpj,'49152919000190');assert.equal(v.devedoresDeclarados[0].identidadeDocumentada.nome,'OPQ Fundo de Investimento Imobiliário');
 assert.equal(v.documentos[0].cnpjEmissora,'02773542000122');assert.equal(v.documentos[0].versao,'1');
 assert.deepEqual(r.corpo.posicoes.map(p=>[p.ticker,p.valor]),[['KNCR11',142.8],['KNSC11',6.9]]);
 const sr=buscaDevedores.consulta({m:'2026-11',cnpj:'49152919000190'}).corpo;assert.ok(sr.vinculos.some(v=>v.codigo==='23H1250138'));
 assert.equal(buscaDevedores.consulta({m:'2026-10',c:'23H1250138'}).corpo.estado,'sem-registro');
});
test('conflitos e sem CNPJ jamais viram identidade confirmada',()=>{
 for(const [m,c,e] of [['2026-11','26C4369733','conflito'],['2026-10','23D1175169','duplicado_mesmo_id'],['2026-11','26E4046156','sem_CNPJ_devedor_valido']]){
  const v=buscaDevedores.consulta({m,c}).corpo.vinculos[0];assert.equal(v.estado,e);assert.deepEqual(v.devedoresDeclarados,[]);
 }
 const r=buscaDevedores.consulta({m:'2026-11',c:'26A2041608'}).corpo;assert.equal(r.posicoes.length,1);assert.equal(r.posicoes[0].codigo,null);assert.equal(r.posicoes[0].codigosDeclarados.length,2);
 const b=buscaDevedores.consulta({m:'2026-11',c:'26A2042089'}).corpo;assert.equal(b.posicoes.length,1);assert.equal(r.posicoes[0].valor,b.posicoes[0].valor);
});
test('múltiplos CNPJs não rateiam a posição',()=>{
 const r=buscaDevedores.consulta({m:'2026-11',c:'16L0194496'}).corpo;
 assert.equal(r.vinculos[0].devedoresDeclarados.length,2);assert.equal(r.posicoes.length,1);
 const json=JSON.stringify(r.vinculos);assert.ok(!json.includes('percentualBruto'));assert.ok(!json.includes('0.500000'));
});
for(const [n,mutar] of [['mês trocado',d=>d[0][0]='2026-11'],['CNPJ emissor como devedor',d=>d[1][5][0]=d[1][4][0][0]],['registro de posição alterado',d=>d[0][3][0][1]++],['classe extra',d=>d[0][4].push(d[0][4][0])],['estado desconhecido',d=>d[0][2]='confirmado'],['CNPJ inválido',d=>d[1][5][0]='00000000000000'],['duplicado',d=>d[1]=d[0]],['registro ausente',d=>d.pop()]])test('recorte suspenso: '+n,()=>{const d=structuredClone(dados);mutar(d);assert.deepEqual(criarBuscaDevedores(d).consulta({m:'2026-11',c:'23H1250138'}),{status:503,corpo:{estado:'indisponivel'}})});
test('filtros exatos; ausência não inventa resultado',()=>{
 for(const args of [{m:'2026-12',c:'23H1250138'},{m:'2026-11',c:'23h1250138'},{m:'2026-11',cnpj:'49152919000191'},{m:'2026-11',c:'23H1250138',cnpj:'49152919000190'}])assert.equal(buscaDevedores.consulta(args).status,400);
 assert.equal(buscaDevedores.consulta({m:'2026-11',c:'AAAAAAAAAA'}).corpo.estado,'sem-registro');
 const r=respostaBuscaDevedores(new Request('http://localhost/api/devedores-declarados?periodo=2026-11&codigo=23H1250138&codigo=23H1250138'));assert.equal(r.status,400);assert.equal(r.headers.get('cache-control'),'no-store');
});

// Fixture de cálculo do manual oficial da Receita Federal: exemplo, não entidade real identificada.
test('CNPJ alfanumérico oficial: UI normaliza ASCII e mantém DV, API pesquisa canônico sem inventar entidade',()=>{
 const fixture='12ABC34501DE35';
 for(const entrada of [fixture,'12abc34501de35','12.ABC.345/01DE-35','12.abc.345/01de-35'])assert.equal(normalizarCnpjBusca(entrada),fixture);
 assert.equal(formatarCnpjBusca(fixture),'12.ABC.345/01DE-35');
 const r=buscaDevedores.consulta({m:'2026-11',cnpj:fixture});
 assert.equal(r.status,200);assert.equal(r.corpo.estado,'sem-registro');assert.deepEqual(r.corpo.vinculos,[]);assert.deepEqual(r.corpo.posicoes,[]);
 assert.equal(normalizarCnpjBusca('49.152.919/0001-90'),'49152919000190');
 assert.equal(formatarCnpjBusca('49152919000190'),'49.152.919/0001-90');
});
test('CNPJ rejeita DV inválido, formato irregular, Unicode, LF e parâmetros duplicados',()=>{
 for(const x of ['12ABC34501DE36','12.abc.345/01de-36','12ABC34501DE35\n','12АBC34501DE35','１２ABC34501DE35','12ABC34501DK35','12ABC34501DE3A','12-ABC.345/01DE.35','12ABC34501DE35 ' ,['12ABC34501DE35']]){
   assert.equal(normalizarCnpjBusca(x),null,String(x));
   assert.equal(buscaDevedores.consulta({m:'2026-11',cnpj:x}).status,400,String(x));
 }
 for(const x of ['12.abc.345/01de-35','12abc34501de35'])assert.equal(buscaDevedores.consulta({m:'2026-11',cnpj:x}).status,400);
});
