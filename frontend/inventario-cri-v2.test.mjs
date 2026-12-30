import assert from 'node:assert/strict';
import {test} from 'node:test';
import d from './app/dados/inventario-cri-complementar.v2.mjs';
import {inventarioV2,criarInventarioV2,respostaInventarioV2} from './app/fundos-papel/inventario-cri-v2.mjs';
import {inventarioCRI} from './app/fundos-papel/inventario-cri.mjs';
test('9 fundos, 886 linhas, 3 primeiras fontes e contrato v1 preservados',()=>{
 const r=inventarioV2.consulta();assert.equal(r.status,200);assert.equal(r.corpo.linhas.length,886);assert.equal(r.corpo.cobertura.length,9);
 assert.equal(r.corpo.linhas.filter(x=>x.identificacao==='codigo-declarado').length,803);
 assert.equal(r.corpo.linhas.filter(x=>x.identificacao==='multiplos').length,27);
 assert.equal(r.corpo.linhas.filter(x=>x.identificacao==='nao-informado').length,56);
 assert.equal(inventarioCRI.consulta().corpo.linhas.length,245);assert.equal(inventarioCRI.consulta().corpo.versaoContrato,1);
 assert.equal(inventarioV2.consulta({periodo:'2026-10'}).corpo.linhas.length,144);
 assert.equal(inventarioV2.consulta({periodo:'2026-11'}).corpo.linhas.length,742);
 assert.equal(inventarioV2.consulta({ticker:'HCTR11',periodo:'2026-11'}).corpo.estado,'sem-registro');
 assert.equal(inventarioV2.consulta({ticker:'KNIP11'}).status,404);
});
test('IRIM sem valor, RECR BRL/ativo e PCIP exato com fonte de planilha',()=>{
 const i=inventarioV2.consulta({ticker:'IRIM11'}).corpo.linhas;assert.equal(i.length,150);assert.ok(i.every(l=>l.valor===null&&l.emissor===null&&l.denominador==='PL'));
 const r=inventarioV2.consulta({ticker:'RECR11'}).corpo.linhas;assert.equal(r.length,98);assert.ok(r.every(l=>l.unidade==='BRL'&&l.denominador==='ATIVO_TOTAL'&&l.metodo==='NAO_ESPECIFICADO'));
 const p=inventarioV2.consulta({ticker:'PCIP11'}).corpo.linhas;assert.equal(p.length,222);assert.ok(p.every(l=>l.metodo==='MTM'&&l.fonteValor.localizador.celula.startsWith('D')&&l.fontePercentual.localizador.celula.startsWith('E')));
 assert.equal(p[0].valor,150.60997114);assert.equal(p[0].fracaoOriginal,.031538923981340936);
});
test('grupo MCCI não se desdobra em posições de códigos',()=>{
 const a=inventarioV2.consulta({ticker:'MCCI11',c:'23L1538459'}).corpo.linhas,b=inventarioV2.consulta({ticker:'MCCI11',c:'25A1296532'}).corpo.linhas;
 assert.equal(a.length,1);assert.deepEqual(a,b);assert.equal(a[0].codigo,null);assert.equal(a[0].valor,158.4);assert.equal(a[0].identificacao,'multiplos');assert.equal(a[0].fonteValor.localizador.pagina,9);assert.equal(a[0].fontePercentual.localizador.pagina,12);
 assert.equal(inventarioV2.consulta({ticker:'MCCI11',identificacao:'multiplos'}).corpo.linhas.length,2);
});
test('MXRF citações sem linha não recebem saldo, HCTR status histórico sem código',()=>{
 const r=inventarioV2.consulta({ticker:'MXRF11',c:'14B0058368'}).corpo;assert.equal(r.linhas.length,0);assert.equal(r.referenciasSemLinha.length,1);
 const m=inventarioV2.consulta({ticker:'MXRF11'}).corpo.linhas;assert.ok(m.every(l=>l.periodo==='2026-10'&&l.metodo==='VOLUME_DECLARADO'));
 const h=inventarioV2.consulta({ticker:'HCTR11'}).corpo.linhas;assert.equal(h.length,56);assert.ok(h.every(l=>l.codigo===null&&l.emissor===null&&l.periodo==='2026-10'&&l.metodo==='VALOR_MERCADO_DECLARADO'&&l.statusGerencial));assert.equal(h.filter(l=>l.statusGerencial==='Inadimplente').length,32);
});
for(const [nome,mutar] of [['fundo ausente',d=>d.fundos.pop()],['alteração de percentual',d=>d.fundos[0].linhas[0].percentual++],['valor inventado',d=>d.fundos[1].linhas[0].valor=10],['método alterado',d=>d.fundos[4].linhas[0].metodo='MTM'],['código agrupado inventado',d=>d.fundos[2].linhas[0].codigo='23L1538459'],['mês trocado',d=>d.fundos[5].periodo='2026-11'],['fonte trocada',d=>d.fundos[3].url='https://example.org'],['localizador trocado',d=>d.fundos[3].linhas[0].localizador.celula='D8']])test('acervo inteiro suspenso: '+nome,()=>{const c=structuredClone(d);mutar(c);assert.deepEqual(criarInventarioV2(c).consulta(),{status:503,corpo:{estado:'indisponivel'}})});
test('filtro e HTTP sem cache',()=>{assert.equal(inventarioV2.consulta({ticker:'PCIP11',cnpjClasse:'16706958000132'}).status,404);const r=respostaInventarioV2(new Request('http://localhost/api/inventario-cri/v2?periodo=2026-13'));assert.equal(r.status,400);assert.equal(r.headers.get('cache-control'),'no-store')});
