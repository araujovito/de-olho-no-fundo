import test from 'node:test';
import assert from 'node:assert/strict';
import { compararPosicao, indicadoresMensais, mesesComparados, posicoesComparadas } from './app/risco-comparativo.mjs';

test('comparativo fixa as datas da carteira e os documentos de cada mês', () => {
  const { anterior, atual } = mesesComparados;
  assert.deepEqual([anterior.mes, anterior.data, atual.mes, atual.data], ['2026-10', '2026-10-30', '2026-11', '2026-11-30']);
  assert.equal(new URL(anterior.fonte).searchParams.get('id'), '1385016');
  assert.equal(new URL(atual.fonte).searchParams.get('id'), '1407698');
  assert.deepEqual(indicadoresMensais.map(i => [i.anterior, i.atual]), [[83, 82], [57, 56], [20, 20]]);
});

test('somar as duas linhas da Integrada não confunde nova posição com variação total', () => {
  const integrada = posicoesComparadas.find(i => i.id === 'integrada');
  assert.deepEqual(integrada.atual, [23.3, 20.1]);
  assert.deepEqual(compararPosicao(integrada), { anterior: 24.9, atual: 43.4, variacao: 18.5 });
});

test('não localizada não vira zero e não gera variação; zero publicado continua zero', () => {
  for (const id of ['terra-forte', 'dacalda', 'bortolozzo']) {
    const item = posicoesComparadas.find(i => i.id === id);
    const valores = compararPosicao(item);
    assert.equal(id === 'bortolozzo' ? valores.anterior : valores.atual, null);
    assert.equal(valores.variacao, null);
    assert.equal(item.evento.pagina, 4);
  }
  assert.deepEqual(compararPosicao({ anterior: [1], atual: [0] }), { anterior: 1, atual: 0, variacao: -1 });
  assert.equal(compararPosicao({ anterior: [1], atual: [undefined] }).variacao, null);
  assert.equal(compararPosicao({ anterior: [1], atual: [] }).variacao, null);
});

test('fonte da quitação é a carta, não a ausência; a venda não é atribuída a um código', () => {
  const dacalda = posicoesComparadas.find(i => i.id === 'dacalda');
  assert.match(dacalda.evento.rotulo, /Quitação confirmada pela gestão/);
  assert.match(dacalda.evento.detalhe, /Não detalhou o valor recuperado/);
  const terra = posicoesComparadas.find(i => i.id === 'terra-forte');
  assert.match(terra.evento.detalhe, /Não divulgou nessa carta a série, o código/);
  assert.equal(terra.codigo, undefined);
});

test('a posição do Lot não é a parcela em atraso nem a perda', () => {
  const lot = posicoesComparadas.find(i => i.id === 'lot');
  assert.deepEqual(compararPosicao(lot), { anterior: 40.4, atual: 40.7, variacao: 0.3 });
  assert.match(lot.evento.detalhe, /não mede parcela em atraso, caixa recebido ou perda/);
});
