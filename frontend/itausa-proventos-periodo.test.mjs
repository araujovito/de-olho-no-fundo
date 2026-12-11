import assert from 'node:assert/strict';
import test from 'node:test';
import { COMPETENCIA } from './app/itausa/holding-competencia.mjs';
import { API } from './app/itausa/holding-dados.mjs';
import { consultarCaixaDeProventos, linkDeConciliacaoDeCaixa } from './app/itausa/proventos-periodo.mjs';
import { corpo } from './scripts/api-amostras.mjs';

const dezembro = '2026-12-31';
const url = new URL(API.conciliacoes(COMPETENCIA.dataBase), 'http://amostras');
const setembro = () => JSON.parse(corpo(url.pathname, url.search));
const api = dados => ({ modo: 'api', dados });

test('proventos pedem setembro mesmo se a conciliação mais recente for dezembro', async () => {
  const chamadas = [];
  const resultado = await consultarCaixaDeProventos(async caminho => {
    chamadas.push(caminho);
    return api(caminho === API.conciliacoes() ? { ...setembro(), periodo: dezembro } : setembro());
  });
  assert.deepEqual(chamadas, [url.pathname + '?periodo=2026-09-30']);
  assert.equal(resultado.modo, 'api');
  assert.equal(resultado.caixa.recebidos.etapas[0].valor.valor, 5503);
  assert.equal(resultado.caixa.pagos.etapas[0].valor.valor, -3330);
  assert.match(linkDeConciliacaoDeCaixa(resultado.caixa.recebidos),
    /^\/itausa\/conciliacoes\?periodo=2026-09-30#proventos-recebidos-holding-cvm-x-ri$/);
});

test('resposta de outro período não substitui o caixa de setembro', async () => {
  const resultado = await consultarCaixaDeProventos(async () => api({ ...setembro(), periodo: dezembro }));
  assert.deepEqual(resultado, { modo: 'ausente', caixa: null });
});

test('etapa fora do período invalida só a comparação afetada', async () => {
  const dados = setembro();
  dados.conciliacoes.find(c => c.tipo === 'proventos-recebidos').etapas[1].data = dezembro;
  const resultado = await consultarCaixaDeProventos(async () => api(dados));
  assert.equal(resultado.modo, 'api');
  assert.equal(resultado.caixa.recebidos, null);
  assert.equal(resultado.caixa.pagos.etapas[0].valor.valor, -3330);
});

test('falta de dados de caixa não vira zero nem dispara consulta ao último período', async () => {
  const chamadas = [];
  const consulta = async caminho => {
    chamadas.push(caminho);
    return { modo: 'ausente' };
  };
  assert.deepEqual(await consultarCaixaDeProventos(consulta), { modo: 'ausente', caixa: null });
  assert.deepEqual(chamadas, [url.pathname + url.search]);

  const semCaixa = { ...setembro(), conciliacoes: [] };
  assert.deepEqual(await consultarCaixaDeProventos(async () => api(semCaixa)), { modo: 'ausente', caixa: null });
  assert.deepEqual(await consultarCaixaDeProventos(async () => api({ periodo: setembro().periodo })),
    { modo: 'erro', caixa: null });
});
