import test from 'node:test';
import assert from 'node:assert/strict';
import { CORTE_RADAR, comPrazosNoRadar } from './app/risco-radar.mjs';
import { historicoDesfechos, medirDesfecho } from './app/risco-desfechos.mjs';

const porCaso = id => historicoDesfechos.find(caso => caso.id === id);

test('Lot: datas e escopos de inadimplemento, novo prazo e repasse não se confundem', () => {
  const caso = porCaso('lot');
  const [atraso, decisao, devedor, repasse, devedorNaoPagou, repasseNaoRealizado] = caso.eventos;
  assert.deepEqual([atraso.dataFato, atraso.dataDocumento, atraso.registro.data],
    ['2026-11-27', '2026-11-30', '2026-12-08']);
  assert.equal(atraso.dataDivulgacao, undefined);
  assert.equal(decisao.dataFato, '2026-12-09');
  assert.deepEqual([devedor.ambito, devedor.prazo], ['Devedor à securitizadora', '2026-12-11']);
  assert.deepEqual([repasse.ambito, repasse.prazo], ['Repasse aos titulares', '2026-12-15']);
  assert.equal(caso.eventos.some(e => e.tipo === 'recebimento-confirmado'), false);
  assert.deepEqual([devedorNaoPagou, repasseNaoRealizado].map(e => [e.ambito, e.dataFato, e.dataDocumento, e.tipo]), [
    ['Devedor à securitizadora', '2026-12-11', '2026-12-16', 'nao-pagamento'],
    ['Repasse aos titulares', '2026-12-15', '2026-12-16', 'nao-pagamento'],
  ]);
  assert.equal(new Set([atraso, devedorNaoPagou, repasseNaoRealizado].map(e => e.parcelaId)).size, 1);
  for (const e of [devedorNaoPagou, repasseNaoRealizado]) {
    assert.match(e.fonte.url, /id=1414580#page=1$/);
    assert.equal(e.dataDivulgacao, undefined);
    assert.equal(e.registro.data, '2026-12-18');
  }
  assert.equal(comPrazosNoRadar(CORTE_RADAR).find(e => e.id === 'lot').estado, 'repasse-nao-realizado');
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
    assert.deepEqual(medirDesfecho(caso, evento), semMedicao);
  }
});

// Datas, IDs e SHA desta seção são sintéticos; nunca entram no histórico real.
const semMedicao = { atrasoCapturaDias: null, diferencaCartaDias: null };
const soCaptura = { atrasoCapturaDias: 1, diferencaCartaDias: null };
const casoSintetico = { codigo: 'CRA000000X1' };
const eventoSintetico = {
  id: 'credito-sintetico', tipo: 'recebimento-confirmado', ambito: 'Crédito ao fundo',
  dataFato: '2026-11-15', dataDivulgacao: '2026-11-18',
  fonte: { url: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=100#page=1', documentoId: 'emissor:lote-123' },
  registro: {
    meio: 'Registro do projeto', retrospectiva: false, data: '2026-11-19',
    evidencia: {
      url: 'https://github.com/araujovito/de-olho-no-fundo/commit/' + 'a'.repeat(40),
      documentoId: 'radar:lote-123',
    },
  },
};
const cartaSintetica = {
  codigo: casoSintetico.codigo, eventoId: eventoSintetico.id, tipo: eventoSintetico.tipo,
  ambito: eventoSintetico.ambito, dataDivulgacao: '2026-11-30',
  fonte: { url: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=200#page=4', documentoId: 'gestora:2026-11' },
};

test('captura e diferença para a carta têm bases distintas; sem previsão no exemplo 15/18/19/30', () => {
  const medir = carta => medirDesfecho(casoSintetico, eventoSintetico, carta);
  assert.deepEqual(medir(cartaSintetica), { atrasoCapturaDias: 1, diferencaCartaDias: 11 });
  assert.deepEqual(medir(null), soCaptura);
  assert.deepEqual(medir({ ...cartaSintetica, dataDivulgacao: '2026-11-19' }),
    { atrasoCapturaDias: 1, diferencaCartaDias: 0 });
  assert.deepEqual(medir({ ...cartaSintetica, dataDivulgacao: '2026-11-17' }),
    { atrasoCapturaDias: 1, diferencaCartaDias: -2 });
  const mesmoDia = { ...eventoSintetico, dataDivulgacao: eventoSintetico.registro.data };
  assert.deepEqual(medirDesfecho(casoSintetico, mesmoDia, null),
    { atrasoCapturaDias: 0, diferencaCartaDias: null });
});

test('carta exige o mesmo título, fato, camada e um documento independente', () => {
  for (const falsoPar of [
    { ...cartaSintetica, codigo: 'CRA000000X2' },
    { ...cartaSintetica, eventoId: 'outro-fato' },
    { ...cartaSintetica, ambito: 'Repasse aos titulares' },
    { ...cartaSintetica, tipo: 'previsto' },
    { ...cartaSintetica, fonte: null },
    { ...cartaSintetica, dataDivulgacao: '2026-02-30' },
    { ...cartaSintetica, dataDivulgacao: '2026-11-14' },
    { ...cartaSintetica, fonte: eventoSintetico.fonte },
    { ...cartaSintetica, fonte: eventoSintetico.registro.evidencia },
    { ...cartaSintetica, fonte: { ...cartaSintetica.fonte, documentoId: eventoSintetico.fonte.documentoId } },
    { ...cartaSintetica, fonte: { ...cartaSintetica.fonte,
      url: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=0100&cvm=true#page=6' } },
  ]) assert.deepEqual(medirDesfecho(casoSintetico, eventoSintetico, falsoPar), soCaptura);
});

test('captura exige publicação, prova pública e cronologia; não aceita leitura retroativa ou previsão', () => {
  const { registro, fonte } = eventoSintetico;
  for (const semProva of [
    { registro: null }, { registro: { ...registro, retrospectiva: true } },
    { registro: { ...registro, retrospectiva: undefined } }, { registro: { ...registro, meio: 9 } },
    { tipo: 'previsto' }, { dataDivulgacao: undefined }, { dataDivulgacao: '2026-02-30' },
    { dataDivulgacao: '2026-11-20' }, { dataFato: '2026-11-20' }, { dataFato: 'data inválida' },
    { fonte: { ...fonte, documentoId: 123 } }, { fonte: { ...fonte, url: 'http://example.org/aviso' } },
    { registro: { ...registro, evidencia: null } },
    { registro: { ...registro, evidencia: { ...registro.evidencia,
      url: 'https://github.com/araujovito/de-olho-no-fundo/blob/main/README.md' } } },
    { registro: { ...registro, evidencia: fonte } },
  ]) assert.deepEqual(medirDesfecho(casoSintetico, { ...eventoSintetico, ...semProva }, cartaSintetica), semMedicao);
});
