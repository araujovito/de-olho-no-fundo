import test from 'node:test';
import assert from 'node:assert/strict';
import { CORTE_RADAR, comPrazosNoRadar } from './app/risco-radar.mjs';
import { historicoDesfechos, diferencaAteCarta } from './app/risco-desfechos.mjs';

const porCaso = id => historicoDesfechos.find(caso => caso.id === id);

test('Lot: datas e escopos de inadimplemento, novo prazo e repasse não se confundem', () => {
  const caso = porCaso('lot');
  const [atraso, decisao, devedor, repasse] = caso.eventos;
  assert.deepEqual([atraso.dataFato, atraso.dataDocumento, atraso.registro.data],
    ['2026-11-27', '2026-11-30', '2026-12-08']);
  assert.equal(atraso.dataDivulgacao, undefined);
  assert.equal(decisao.dataFato, '2026-12-09');
  assert.deepEqual([devedor.ambito, devedor.prazo], ['Devedor à securitizadora', '2026-12-11']);
  assert.deepEqual([repasse.ambito, repasse.prazo], ['Repasse aos titulares', '2026-12-15']);
  assert.equal(caso.eventos.some(e => e.tipo === 'recebimento-confirmado'), false);
  assert.equal(comPrazosNoRadar('2026-12-16').find(e => e.id === 'lot').estado, 'repasse-nao-confirmado');
});

test('Dacalda: dia previsto não vira dia de crédito ao fundo', () => {
  const { eventos } = porCaso('dacalda');
  const [atraso, anuncio, credito] = eventos;
  assert.deepEqual([atraso.dataFato, atraso.dataDivulgacao, atraso.registro.data], ['2026-11-19', '2026-11-23', '2026-12-06']);
  assert.equal(anuncio.prazo, '2026-11-24');
  assert.equal(credito.tipo, 'recebimento-confirmado');
  assert.equal(credito.ambito, 'Crédito ao fundo');
  assert.equal(credito.dataFato, undefined);
  assert.equal(credito.dataDivulgacao, '2026-12-10');
  assert.match(credito.fonte.url, /id=1407698#page=4$/);
});

test('Agrivale: leitura retrospectiva de julho não encerra dezembro nem identifica caixa do fundo', () => {
  const { eventos } = porCaso('agrivale');
  assert.equal(eventos[0].registro.retrospectiva, true);
  assert.equal(eventos[1].registro.retrospectiva, true);
  assert.deepEqual([eventos[1].tipo, eventos[1].competenciaFato], ['fluxo-da-emissao', '2026-07']);
  assert.equal(eventos[2].prazo, '2026-12-29');
  assert.equal(eventos[2].dataFato, undefined);
  assert.equal(eventos.some(e => e.ambito === 'Crédito ao fundo'), false);
});

test('histórico só publica fontes oficiais e não transforma pares diferentes em dias antecipados', () => {
  const chaves = new Set();
  for (const caso of historicoDesfechos) for (const evento of caso.eventos) {
    assert.ok(!chaves.has(evento.id), evento.id);
    chaves.add(evento.id);
    assert.ok(['fnet.bmfbovespa.com.br', 'dados.cvm.gov.br', 'ecoagro.agr.br'].includes(new URL(evento.fonte.url).hostname));
    for (const data of [evento.dataFato, evento.dataDivulgacao, evento.registro?.data]) if (data) {
      assert.ok(data <= CORTE_RADAR);
    }
    assert.equal(diferencaAteCarta(caso, evento), null);
  }
});

test('métrica exige mesmo CRA, mesmo fato, duas datas, fonte e evidência de que não foi revisão posterior', () => {
  const caso = porCaso('lot');
  const evento = caso.eventos[0];
  const carta = { codigo: caso.codigo, eventoId: evento.id, dataDivulgacao: '2026-12-10', fonte: evento.fonte };
  assert.equal(diferencaAteCarta(caso, evento, carta), 2);
  assert.equal(diferencaAteCarta(caso, evento, { ...carta, dataDivulgacao: '2026-12-08' }), 0);
  assert.equal(diferencaAteCarta(caso, evento, { ...carta, dataDivulgacao: '2026-12-05' }), -3);
  for (const falsoPar of [
    { ...carta, codigo: 'CRA02200AYH' }, { ...carta, eventoId: 'recebimento-do-fundo' },
    { ...carta, fonte: null }, { ...carta, dataDivulgacao: '2026-02-30' },
    { ...carta, dataDivulgacao: '2026-11-26' },
  ]) assert.equal(diferencaAteCarta(caso, evento, falsoPar), null);
  for (const eventoSemProva of [
    { ...evento, registro: null }, { ...evento, tipo: 'previsto' },
    { ...evento, registro: { ...evento.registro, retrospectiva: true } },
    { ...evento, registro: { ...evento.registro, retrospectiva: undefined } },
    { ...evento, dataDivulgacao: '2026-12-09' },
  ]) assert.equal(diferencaAteCarta(caso, eventoSemProva, carta), null);
});
