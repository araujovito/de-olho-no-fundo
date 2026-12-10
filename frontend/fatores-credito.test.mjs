import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { catalogoValido, carregarFatoresCredito, carregarMatrizCredito, resumirMatriz, resumirPontos } from './app/fatores-credito.mjs';
import { responder } from './scripts/api-amostras.mjs';

const dados = p => responder(p);
const ler = async p => {
  const r = dados(new URL(p, 'http://localhost').pathname);
  return r ? { modo: 'api', dados: r } : { modo: 'ausente' };
};
const inventario = () => JSON.parse(readFileSync(new URL('./scripts/amostras/dossie-devedores.json', import.meta.url)));
test('referências vêm da API, com janela curta, fonte e licença de cada ponto', async () => {
  const chamadas = [];
  const { catalogo, destaques } = await carregarFatoresCredito(p => { chamadas.push(p); return ler(p); });
  assert.ok(catalogoValido(catalogo));
  assert.equal(chamadas.length, 5);
  assert.ok(chamadas.slice(1).every(p => p.endsWith('?desde=2026-09')));
  const [roni, ureia] = destaques;
  assert.equal(roni.variacao, null);
  assert.equal(ureia.ultimo.valor, 390);
  assert.equal(ureia.ultimo.documento.licenca, 'CC BY 4.0');
  assert.equal(ureia.ultimo.versao, 2);
  assert.equal(ureia.variacao.toFixed(1), '-2.5');
  assert.ok(catalogo.lacunas.length);
});
test('lacuna interrompe comparação mensal; JSON inválido ou indisponível não vira número', async () => {
  const r = structuredClone(dados('/api/fatores/pink-ureia'));
  r.pontos[0].referencia = '2026-09-01';
  assert.equal(resumirPontos(r.serie, r).variacao, null);
  r.pontos[0].documento.url = 'javascript:void(0)';
  assert.equal(resumirPontos(r.serie, r).estado, 'erro');
  assert.equal(resumirPontos(r.serie, { ...r, pontos: [] }).estado, 'sem-dados');
  const catalogo = structuredClone(dados('/api/fatores'));
  catalogo.series[0].ultimaReferencia = '2026-02-30';
  assert.equal(catalogoValido(catalogo), false);
  const sem = await carregarFatoresCredito(async () => ({ modo: 'erro' }));
  assert.deepEqual(sem, { catalogo: null, destaques: [] });
});
test('matriz preserva data, status e a ordem por valor aplicado; não duplica a posição', () => {
  const m = resumirMatriz(inventario());
  assert.equal(m.competencia,'2026-10');
  assert.equal(m.total, 57);
  const por = new Map(m.linhas.map(l => [l.codigo, l]));
  assert.deepEqual(m.linhas.map(l => l.quantidade), [10,0,0,4,8,17,38,4]);
  assert.equal(por.get('soja').semEvidencia, 33);
  assert.equal(m.linhas.reduce((n,l) => n+l.semEvidencia, 0), 210);
  assert.ok(m.linhas.every(l => l.quantidade + l.semVinculo + l.semEvidencia === m.total));
  assert.ok(m.linhas.every(l => l.maiores.every((p,i,a) => i === 0 || p.exposicao.valorMilhoesSoma <= a[i-1].exposicao.valorMilhoesSoma)));
});
test('fator ausente é desconhecido e inventário incomparável não aparece como contagem', async () => {
  const d = inventario();
  assert.equal(await carregarMatrizCredito(async () => ({ modo: 'ausente' })), null);
  assert.equal(resumirMatriz({ ...d, devedores: [] }), null);
  const p = d.devedores.find(p => p.fatores.enso === 'exposto');
  delete p.fatores.enso;
  const enso = resumirMatriz(d).linhas.find(l => l.codigo === 'enso');
  assert.equal(enso.quantidade, 9); assert.equal(enso.semEvidencia, 25);
  p.exposicao.competencia = '2026-11';
  assert.equal(resumirMatriz(d), null);
});
