import test from 'node:test';
import assert from 'node:assert/strict';
import { classificarMovimentacao, compararPosicao, indicadoresMensais, informesMensais, mesesComparados, posicoesComparadas, rubricasDosInformes, saldoNoInforme } from './app/risco-comparativo.mjs';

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
  const evento = classificarMovimentacao(integrada.evento);
  assert.equal(evento.tipo, 'compra');
  assert.match(evento.detalhe, /R\$ 20,1 mi são saldo da nova posição, não o valor pago/);
});

test('não localizada não vira zero e não gera variação; zero publicado continua zero', () => {
  for (const id of ['terra-forte', 'dacalda', 'bortolozzo']) {
    const item = posicoesComparadas.find(i => i.id === id);
    const valores = compararPosicao(item);
    assert.equal(id === 'bortolozzo' ? valores.anterior : valores.atual, null);
    assert.equal(valores.variacao, null);
    assert.equal(item.evento.pagina, 4);
    assert.match(classificarMovimentacao(item.evento).fonte.href, /id=1407698#page=4$/);
  }
  assert.deepEqual(compararPosicao({ anterior: [1], atual: [0] }), { anterior: 1, atual: 0, variacao: -1 });
  assert.equal(compararPosicao({ anterior: [1], atual: [undefined] }).variacao, null);
  assert.equal(compararPosicao({ anterior: [1], atual: [] }).variacao, null);
});

test('fonte da quitação é a carta, não a ausência; a venda não é atribuída a um código', () => {
  const dacalda = posicoesComparadas.find(i => i.id === 'dacalda');
  assert.equal(classificarMovimentacao(dacalda.evento).tipo, 'quitacao');
  assert.match(dacalda.evento.detalhe, /Não detalhou o valor recuperado/);
  const terra = posicoesComparadas.find(i => i.id === 'terra-forte');
  assert.equal(classificarMovimentacao(terra.evento).tipo, 'venda');
  assert.match(terra.evento.detalhe, /sem divulgar a série, o código/);
  assert.equal(terra.codigo, undefined);
});

test('a posição do Lot mudou sem causa comprovada na carta', () => {
  const lot = posicoesComparadas.find(i => i.id === 'lot');
  assert.deepEqual(compararPosicao(lot), { anterior: 40.4, atual: 40.7, variacao: 0.3 });
  assert.deepEqual(classificarMovimentacao(lot.evento), {
    tipo: null, rotulo: 'Motivo não informado', detalhe: null, fonte: null,
  });
});

test('rejeita categoria sem evidência completa da mesma competência', () => {
  const testemunho = { tipo: 'amortizacao', competencia: '2026-11', pagina: 4, detalhe: 'Confirmação de teste' };
  assert.equal(classificarMovimentacao(testemunho).rotulo, 'Amortização de principal');
  assert.equal(classificarMovimentacao({ ...testemunho, tipo: 'mudanca_de_valor' }).rotulo, 'Mudança no valor da posição');
  for (const lacuna of [
    null, {}, { ...testemunho, tipo: 'constructor' }, { ...testemunho, pagina: 0 },
    { ...testemunho, pagina: 1.5 }, { ...testemunho, competencia: '2026-10' }, { ...testemunho, detalhe: '  ' },
  ]) assert.equal(classificarMovimentacao(lacuna).tipo, null);
  assert.equal(classificarMovimentacao(testemunho, null).tipo, null);
  assert.equal(classificarMovimentacao(testemunho, { ...mesesComparados.atual, fonte: 'http://inválido' }).tipo, null);
  // A existência da categoria não significa que ela aconteceu no piloto.
  const tipos = posicoesComparadas.map(item => classificarMovimentacao(item.evento).tipo);
  assert.deepEqual(tipos, ['compra', 'compra', 'venda', 'quitacao', null]);
});

test('informes de outubro e novembro separam exposição direta, cotas e ativos para liquidez', () => {
  assert.deepEqual(informesMensais.map(d => [d.mes, new URL(d.fonte).searchParams.get('id')]),
    [['2026-10', '1379676'], ['2026-11', '1413105']]);
  const saldos = informesMensais.map(d => rubricasDosInformes.map(r => saldoNoInforme(d, r.campos)));
  assert.deepEqual(saldos.map(linhas => linhas.map(l => l.centavos)),
    [[84368794329, 68609124363, 10344921602], [83100092501, 69709645886, 10954421205]]);
  assert.deepEqual(saldos.map(linhas => linhas[0].parcelaDoPL.toFixed(4)), ['0.5152', '0.5061']);
});

test('saldo distingue valor ausente de zero e não substitui PL por total do ativo', () => {
  assert.equal(saldoNoInforme({ cra: 100, pl: 200 }, ['cra', 'cri']), null);
  assert.deepEqual(saldoNoInforme({ cra: 0, pl: 200 }, ['cra']), { centavos: 0, parcelaDoPL: 0 });
  assert.deepEqual(saldoNoInforme({ cra: 100, pl: 0, ativo: 200 }, ['cra']),
    { centavos: 100, parcelaDoPL: null });
});
