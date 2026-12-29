import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { consultar } from './app/api.mjs';
import { qualidadeDasFontes, ROTA_QUALIDADE_FONTES } from './app/qualidade-fontes.mjs';
import { amostraQualidadeFontes } from './scripts/amostras-qualidade-fontes.mjs';

const validar = dados => qualidadeDasFontes({ modo: 'api', dados });
const indisponivel = { modo: 'indisponivel' };

test('estados e fontes conservam referência, coleta, flags e escopo; campos extras não vazam', () => {
  const d = amostraQualidadeFontes();
  d.segredo = 'ficticio';
  d.fundos[0].mensal.segredo = 'ficticio';
  const resposta = validar(d);
  assert.equal(resposta.modo, 'api');
  assert.equal(resposta.dados.fundos[0].trimestral.estado, 'SEM_POSICOES');
  assert.equal(resposta.dados.fundos[1].trimestral.fonteContestada, true);
  assert.equal(resposta.dados.fundos[1].trimestral.defasado, true);
  assert.equal(resposta.dados.fundos[1].resultadoTrimestral.dataReferencia, null);
  assert.equal(resposta.dados.fundos[0].mensal.coletadoEm, '2026-12-28T12:30:45.123456Z');
  assert.equal(resposta.dados.cri.estado, 'DATA_FUTURA');
  assert.equal(resposta.dados.cra.estado, 'DEFASADO');
  assert.equal(resposta.dados.coberturaIntegralNaoVerificada, true);
  assert.ok(!JSON.stringify(resposta).includes('ficticio'));
  assert.equal(validar(amostraQualidadeFontes('vazia')).dados.situacao, 'SEM_DADOS');
  assert.equal(validar(amostraQualidadeFontes('meta')).dados.situacao, 'RECORTES_NA_META');
});

test('falha fechada: contrato parcial, enums desconhecidos, truncamento e contradições', () => {
  for (const r of [null, undefined, { modo: 'sem-api' }, { modo: 'erro' }, { modo: 'ausente' },
    { modo: 'api', dados: {} }, { modo: 'api', dados: [] }]) assert.deepEqual(qualidadeDasFontes(r), indisponivel);
  for (const mudar of [
    d => d.situacao = 'RECORTES_NA_META', d => d.situacao = 'constructor', d => d.situacao = { toString: null },
    d => d.coberturaIntegralNaoVerificada = false, d => d.coberturaEventos = 'MEDIDA',
    d => d.coberturaDividendosGerenciais = null, d => d.fundos.pop(),
    d => d.fundos[1].ticker = d.fundos[0].ticker, d => d.fundos.push({ ...d.fundos[0], ticker: 'RURA11' }),
    d => d.fundos[0].mensal.fonte = 'CVM_INFORME_CRA_MENSAL',
    d => d.fundos[0].mensal.estado = 'toString', d => d.fundos[0].mensal.estado = { toString: null }, d => d.fundos[0].mensal.estado = 'NA_META',
    d => d.fundos[0].mensal.defasado = false, d => d.fundos[0].mensal.defasado = 'true',
    d => d.fundos[1].trimestral.fonteContestada = false,
    d => d.cri.estado = 'SEM_POSICOES',
    d => d.cri.competenciaAlvo = '2026-09',
    d => d.fundos[0].mensal.dataReferencia = '2026-02-31',
    d => d.fundos[0].mensal.coletadoEm = '2026-02-30T12:30:45Z',
    d => d.fundos[0].mensal.coletadoEm = '2026-12-28T12:30:45',
    d => d.fundos[0].mensal.coletadoEm = '2026-12-28T12:30:45+18:30',
    d => delete d.fundos[0].resultadoTrimestral.defasado,
    d => d.fundos[0].resultadoTrimestral.coletadoEm = '2026-12-28T12:30:45Z',
    d => d.atrasoMensalMeses = 13, d => d.avaliadoEm = '2026-12-32',
  ]) {
    const d = amostraQualidadeFontes();
    mudar(d);
    assert.deepEqual(validar(d), indisponivel, String(mudar));
  }
});

test('alvos atravessam dezembro e trimestre, sem confundir competência e coleta', () => {
  const d = amostraQualidadeFontes('meta');
  d.avaliadoEm = '2027-01-02';
  for (const f of d.fundos) {
    // janeiro menos dois meses -> novembro; trimestre anterior -> setembro
    f.mensal.competenciaAlvo = '2026-11';
    f.mensal.dataReferencia = '2026-11-30';
  }
  for (const i of [d.cri, d.cra]) {
    i.competenciaAlvo = '2026-11';
    i.dataReferencia = '2026-11-30';
  }
  assert.equal(validar(d).modo, 'api');
});

test('consulta HTTP ao endpoint novo, uma só chamada e sem fallback em 503/JSON inválido', async () => {
  let codigo = 200, corpo = JSON.stringify(amostraQualidadeFontes()), chamadas = [];
  const servidor = createServer((req, res) => {
    chamadas.push(req.url);
    res.writeHead(req.url === ROTA_QUALIDADE_FONTES ? codigo : 404, { 'Content-Type': 'application/json' });
    res.end(corpo);
  });
  await new Promise(r => servidor.listen(0, '127.0.0.1', r));
  const antes = process.env.FUNDO_API_URL;
  process.env.FUNDO_API_URL = 'http://127.0.0.1:' + servidor.address().port;
  try {
    assert.equal(qualidadeDasFontes(await consultar(ROTA_QUALIDADE_FONTES)).modo, 'api');
    assert.deepEqual(chamadas, [ROTA_QUALIDADE_FONTES]);
    codigo = 503;
    assert.deepEqual(qualidadeDasFontes(await consultar(ROTA_QUALIDADE_FONTES)), indisponivel);
    codigo = 200; corpo = '{malformado';
    assert.deepEqual(qualidadeDasFontes(await consultar(ROTA_QUALIDADE_FONTES)), indisponivel);
    assert.deepEqual(chamadas, Array(3).fill(ROTA_QUALIDADE_FONTES));
  } finally {
    if (antes === undefined) delete process.env.FUNDO_API_URL; else process.env.FUNDO_API_URL = antes;
    await new Promise(r => servidor.close(r));
  }
});
