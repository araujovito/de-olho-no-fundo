import test from 'node:test';
import assert from 'node:assert/strict';
import { agenda90, eventosPiloto, hojeEmBrasilia, COCARI_EVENTO } from './app/risco-agenda.mjs';

test('janela de 90 dias usa Brasília, inclui o último dia e separa pendências sem data', () => {
  const referencia = hojeEmBrasilia(new Date('2026-12-07T01:00:00Z'));
  assert.equal(referencia, '2026-12-06');
  const entradas = ['2026-12-05', '2026-12-06', '2027-03-06', '2027-03-07', '2027-02-29', null].map(data => ({ data }));
  const a = agenda90(entradas, referencia);
  assert.equal(a.ate, '2027-03-06');
  assert.deepEqual(a.naJanela.map(e => e.data), ['2026-12-06', '2027-03-06']);
  assert.deepEqual(a.datasPassadas.map(e => e.data), ['2026-12-05']);
  assert.deepEqual(a.semData.map(e => e.data), ['2027-02-29', null]);
});

test('o vencimento documentado pode passar sem mudar a situação nem atribuir o evento a Nativa MT', () => {
  const antes = agenda90(eventosPiloto, '2026-12-06');
  const depois = agenda90(eventosPiloto, '2026-12-31');
  const nativa = antes.naJanela.find(e => e.codigo === 'CRA022008C4');
  assert.equal(nativa.data, '2026-12-30');
  assert.ok(depois.datasPassadas.includes(nativa));
  assert.equal(depois.naJanela.length, 0);
  assert.match(nativa.rotulo, /cronograma vigente não confirmado/);
  for (const e of eventosPiloto.filter(e => e.codigo === 'CRA022008C4')) {
    assert.equal(e.nome, 'Nativa Agrícola (GO)');
    assert.ok(e.fontes.length > 0 && e.fontes.every(f => f.url.startsWith('https://')));
  }
});

test('Agrivale: separa amortização de dezembro, vencimento final e repasse histórico', () => {
  const itens = eventosPiloto.filter(e => e.codigo === 'CRA02200BKP');
  assert.equal(itens.length, 3);
  assert.equal(new Set(itens.map(e => e.id)).size, 3);
  assert.ok(itens.every(e => e.fontes.length && e.fontes.every(f => f.url.startsWith('https://'))));

  const [dez, fim, jul] = itens;
  const emDezembro = agenda90(itens, '2026-12-11');
  assert.deepEqual(emDezembro.naJanela, [dez]);
  assert.deepEqual(emDezembro.datasPassadas, [jul]);
  assert.equal(dez.data, '2026-12-29');
  assert.match(dez.rotulo, /50% do saldo nominal/);
  assert.match(dez.contexto, /Os 50% não se aplicam a esse valor/);
  assert.match(dez.contexto, /Não há confirmação de pagamento/);
  assert.ok(agenda90(itens, '2026-12-30').datasPassadas.includes(dez));

  assert.equal(fim.data, '2027-06-29');
  assert.match(fim.rotulo, /Vencimento final/);
  assert.deepEqual(agenda90(itens, '2027-04-01').naJanela, [fim]);
  assert.equal(jul.data, '2026-07-14');
  assert.match(jul.contexto, /principal pagos em julho, somando toda a série/);
  assert.match(jul.contexto, /não identificam quanto o RURA11 recebeu/);
});

test('Cocari: só a 5ª série entra na agenda e passar a data não confirma liquidação', () => {
  const itens = eventosPiloto.filter(e => e.nome === 'Cocari');
  assert.equal(itens.length, 1);
  const [evento] = itens;
  assert.equal(evento.codigo, 'CRA021005L2');
  assert.equal(evento.data, '2026-12-17');
  assert.match(evento.rotulo, /Vencimento informado para a 5ª série/);
  assert.match(evento.contexto, /provavelmente é da mesma série, mas o CDA não traz o código/);
  assert.match(evento.contexto, /CRA021005KY, tem a mesma data/);
  assert.match(evento.contexto, /Não há confirmação de posição em dezembro, liquidação da 5ª série ou recebimento pelo fundo/);
  assert.ok(evento.fontes.some(f => f.url.endsWith('/CRA021005L2')));
  assert.match(evento.contexto, /novembro mostra R\$ 2,0 mi em Cocari \(IPCA \+ 9,95%; 0,1% do PL\), sem identificar a série/);
  assert.ok(evento.fontes.some(f => f.url.endsWith('id=1407698#page=12') && f.titulo.includes('sem código da série')));
  assert.deepEqual(agenda90(itens, '2026-12-17').naJanela, [evento]);
  assert.deepEqual(agenda90(itens, '2026-12-18').datasPassadas, [evento]);
  assert.deepEqual(agenda90(itens, '2026-12-18').naJanela, []);
});

test('Cocari: registro do portal tem série, unidade, data de consulta e estado distintos do caixa', () => {
  const e = eventosPiloto.find(x => x.codigo === COCARI_EVENTO.codigo);
  assert.deepEqual([COCARI_EVENTO.emissao, COCARI_EVENTO.serie, COCARI_EVENTO.isin], [23, 5, 'BRRBRACRA181']);
  assert.deepEqual([COCARI_EVENTO.data, COCARI_EVENTO.conferidoEm, COCARI_EVENTO.status], ['2026-12-17', '2026-12-23', 'Iniciado']);
  assert.match(e.contexto, /R\$ 2,40184926.*R\$ 317,84682463.*por título.*R\$ 320,24867389/);
  assert.match(e.contexto, /PU.*zerado.*Nem o estado nem o PU comprovam liquidação, atraso do devedor ou crédito ao RURA11/);
  assert.ok(e.fontes.some(f => f.url === COCARI_EVENTO.fonte && f.titulo.includes('23/12/2026')));
});
