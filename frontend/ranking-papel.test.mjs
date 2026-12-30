import test from 'node:test';
import assert from 'node:assert/strict';
import { rankingCarteiras, recorteRanking } from './app/fundos-papel/ranking.mjs';
import { catalogoPapel } from './app/fundos-papel.mjs';
import { metricasDoFundo } from './app/papel-metricas.mjs';
import { amostraFiisPapel } from './scripts/amostras-fiis-papel.mjs';

const amostra = catalogoPapel({ modo:'api', dados:amostraFiisPapel('/api/fundos/papel') }).itens;
const ficha = t => structuredClone(amostraFiisPapel('/api/fundos/papel/' + t));
const api = async path => ({ modo:'api', dados:amostraFiisPapel(path) });
const atual = recorteRanking(amostra).selecionada;
const elegivel = amostra.find(f => f.trimestral?.dataReferencia === atual && f.trimestral.posicoes > 0);

test('ranking só usa última data-base exata e métricas do comparador', async () => {
  for (const indicador of ['fracaoCredito','fracaoCreditoSemCodigo','maiorPosicao']) {
    const r = await rankingCarteiras(amostra, { indicador }, api);
    assert.ok(r.linhas.length > 0);
    assert.equal(r.linhas.length+r.fora.length, amostra.length);
    for(const l of r.linhas) {
      assert.equal(l.informe.dataReferencia, atual);
      assert.equal(l.valor, metricasDoFundo(ficha(l.ticker)).trimestral[indicador]);
      assert.equal(l.totalPosicoes, ficha(l.ticker).ativos.reduce((s,a)=>s+a.valor,0));
    }
    assert.ok(r.linhas.every((l,i)=>i===0 || r.linhas[i-1].valor >= l.valor));
    assert.ok(r.fora.some(f=>f.ticker==='KNSC11' && f.motivo.includes('Sem informe')));
  }
});

test('data desconhecida ou repetida sinalizada; indicador inválido retorna padrão', () => {
  const r = recorteRanking(amostra, { data:[atual,atual], indicador:'__proto__' });
  assert.equal(r.invalida,true);
  assert.equal(r.selecionada,atual);
  assert.equal(r.indicador,'fracaoCredito');
});

test('fonte contestada, outra data-base e ficha divergente ficam fora', async () => {
  const r = await rankingCarteiras([{...elegivel,lacunas:['FONTE_TRIMESTRAL_CONTESTADA']}],{},()=>{throw Error('não consultar');});
  assert.equal(r.linhas.length,0);
  assert.match(r.fora[0].motivo,/contestada/);
  const d = await rankingCarteiras([elegivel],{},async()=>{const f=ficha(elegivel.ticker);f.trimestral.versao++;return {modo:'api',dados:f};});
  assert.equal(d.linhas.length,0); assert.match(d.fora[0].motivo,/divergentes/);
  const o=await rankingCarteiras([elegivel],{},async()=>{const f=ficha(elegivel.ticker);f.trimestral.dataReferencia='2025-12-31';return {modo:'api',dados:f};});
  assert.equal(o.linhas.length,0);assert.match(o.fora[0].motivo,/divergentes/);
});

test('zero real no código ausente é elegível, mas denominador zero e ausência não', async () => {
  const f=ficha(elegivel.ticker);
  f.ativos = f.ativos.map(a=>({...a,tipo:'CRI',codigoTitulo:'EXEMPLO'}));
  const r=await rankingCarteiras([elegivel],{indicador:'fracaoCreditoSemCodigo'},async()=>({modo:'api',dados:f}));
  assert.equal(r.linhas[0].valor,0);
  f.ativos=f.ativos.map(a=>({...a,valor:0}));
  f.trimestral.valorTotal=0;
  const z=await rankingCarteiras([{...elegivel,trimestral:{...elegivel.trimestral,valorTotal:0}}],{indicador:'fracaoCreditoSemCodigo'},async()=>({modo:'api',dados:f}));
  assert.equal(z.linhas.length,0);assert.match(z.fora[0].motivo,/não calculável/);
  const e=await rankingCarteiras([elegivel],{},async()=>({modo:'erro'}));
  assert.equal(e.linhas.length,0);assert.match(e.fora[0].motivo,/indisponível/);
});

test('sem posições não equivale a carteira vazia; limite impede lista parcial',async()=>{
  const r=await rankingCarteiras([{...elegivel,trimestral:{...elegivel.trimestral,posicoes:0}}],{},()=>{throw Error('não consultar')});
  assert.match(r.fora[0].motivo,/não prova carteira vazia/);
  const lim=await rankingCarteiras(Array(41).fill(elegivel),{},()=>{throw Error('não consultar')});
  assert.equal(lim.limitado,true);assert.equal(lim.linhas.length,0);assert.equal(lim.fora.length,41);
});

test('hash de conteúdo e total devem conferir entre catálogo e ficha e com as linhas',async()=>{
  for(const alterar of [
    f=>{f.trimestral.conteudoSha256='c'.repeat(64);},
    f=>{f.trimestral.valorTotal+=100;},
    f=>{f.ativos[0].valor+=100;}
  ]) {
    const f=ficha(elegivel.ticker); alterar(f);
    const r=await rankingCarteiras([elegivel],{},async()=>({modo:'api',dados:f}));
    assert.equal(r.linhas.length,0);assert.match(r.fora[0].motivo,/diverg/);
  }
});
