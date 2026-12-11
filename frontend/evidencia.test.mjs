import { test } from 'node:test';
import assert from 'node:assert/strict';
import { conciliarEvidencia, posicoesDocumentadas } from './app/evidencia.mjs';

test('código exato cruza posição, nota e quadro de emissão de Höhl', () => {
  const r = conciliarEvidencia('  cra02300lwz ');
  assert.equal(r.estado, 'DOCUMENTADO_NA_DF');
  assert.equal(r.linha.devedor, 'Höhl Máquinas Agrícolas Ltda.');
  assert.equal(r.linha.valor, 66_117_000);
  assert.match(r.linha.fonte, /id=1329258#page=22$/);
  assert.deepEqual(r.garantia.tipos, ['Aval', 'Alienação fiduciária']);
  assert.match(r.garantia.fonte, /id=1329258#page=25$/);
  assert.equal(r.quadro.emissao, 74);
  assert.equal(r.quadro.serie, 1);
  assert.match(r.quadro.fonte, /id=671448#page=177$/);
});

test('não atribui posições à série vizinha, a outro período ou a prefixo', () => {
  assert.deepEqual(conciliarEvidencia('CRA02300M2H'), { estado: 'NAO_CONFIRMADO' });
  assert.deepEqual(conciliarEvidencia('CRA02300LWZ', '2026-09-30'), { estado: 'NAO_CONFIRMADO' });
  assert.deepEqual(conciliarEvidencia('CRA02300'), { estado: 'CODIGO_INVALIDO' });
  assert.deepEqual(conciliarEvidencia('CRA02300L WZ'), { estado: 'CODIGO_INVALIDO' });
  assert.deepEqual(conciliarEvidencia('CRA02300LWſ'), { estado: 'CODIGO_INVALIDO' });
});

test('títulos do recorte são distintos e notas vagas não viram ausência de garantia', () => {
  assert.equal(posicoesDocumentadas.length, 9);
  for (const p of posicoesDocumentadas) assert.equal(conciliarEvidencia(p.codigo).linha, p);
  assert.equal(conciliarEvidencia('CRA026001JL').garantia.estado, 'SEM_GARANTIA_DECLARADA');
  assert.equal(conciliarEvidencia('CRA02300I7L').garantia.estado, 'SEM_DETALHE');
  assert.equal(conciliarEvidencia('CRA021005QS').linha.devedor, 'Usinas Itamarati S.A.');
  assert.match(conciliarEvidencia('CRA021005QS').garantia.fonte, /#page=29$/);
});

test('duas linhas para o mesmo código não escolhem devedor por ordem', () => {
  const p = posicoesDocumentadas[0];
  const base = { posicoes: [p, {...p, devedor: 'Empresa de teste'}], notas: [], quadros: [] };
  assert.deepEqual(conciliarEvidencia(p.codigo, p.dataBase, base), { estado: 'AMBIGUO' });
});

test('nota de outro documento ou data não confirma garantia; metadados conflitantes ficam de fora', () => {
  const p = posicoesDocumentadas[0];
  const resultado = conciliarEvidencia(p.codigo);
  const n = resultado.garantia;
  const q = resultado.quadro;
  const base = { posicoes: [p], notas: [{ ...n, documento: 'outro' }, { ...n, dataBase: '2025-06-30' }],
    quadros: [ { ...q, vencimento: '2033-10-18' } ] };
  const r = conciliarEvidencia(p.codigo, p.dataBase, base);
  assert.equal(r.garantia, null);
  assert.equal(r.quadro, null);
  assert.equal(r.quadroAmbiguo, true);
  const ambiguo = conciliarEvidencia(p.codigo, p.dataBase,
    { ...base, notas: [n, { ...n, tipos: ['Teste'] }], quadros: [q, {...q, serie: 2}] });
  assert.equal(ambiguo.garantia, null);
  assert.equal(ambiguo.garantiaAmbigua, true);
  assert.equal(ambiguo.quadro, null);
});

test('Consentini é documentado pelo código sem substituir os valores de cada fonte', () => {
  const r = conciliarEvidencia('CRA024002S4');
  assert.equal(r.linha.devedor, 'Pessoa física');
  assert.equal(r.quadro.operacao, 'Consentini');
  assert.equal(r.quadro.emissao, 89);
  assert.equal(r.quadro.serie, 1);
  assert.match(r.quadro.fonte, /cra024002s4$/);
  assert.equal(r.linha.valor, 72_218_000);
  assert.equal(r.quadro.leituraGestora.valor - r.linha.valor, 3_582_000);
  assert.match(r.quadro.evento.fonte, /1316908#page=4$/);
  assert.deepEqual(conciliarEvidencia('CRA024002S4', '2026-09-30'), { estado: 'NAO_CONFIRMADO' });
});

test('Dacalda mantém a posição de junho separada dos relatos posteriores', () => {
  const r = conciliarEvidencia('CRA02200AYH');
  assert.equal(r.linha.devedor, 'Dacalda Açúcar e Álcool Ltda.');
  assert.equal(r.linha.valor, 10_659_000);
  assert.equal(r.linha.dataBase, '2026-06-30');
  assert.match(r.linha.fonte, /id=1329258#page=23$/);
  assert.match(r.garantia.fonte, /id=1329258#page=28$/);
  assert.deepEqual(r.garantia.tipos, ['Fiança', 'Cessão fiduciária', 'Alienação fiduciária']);
  assert.deepEqual(r.cartas.map(c => c.competenciaCarta), ['2026-09', '2026-10', '2026-11']);
  assert.match(r.cartas[0].fonte, /id=1350030#page=4$/);
  assert.match(r.cartas[1].fonte, /id=1385016#page=4$/);
  assert.match(r.cartas[2].fonte, /id=1407698#page=4$/);
  assert.match(r.cartas[2].texto, /recebimento integral/);
  assert.doesNotMatch(r.cartas[2].texto, /8,3|0,8/);
  assert.equal(conciliarEvidencia('CRA021005QS').cartas.length, 0);
  assert.deepEqual(conciliarEvidencia('CRA02200AYH', '2026-09-30'), { estado: 'NAO_CONFIRMADO' });
  const outraDf = { ...r.linha, documento: 'outro documento' };
  assert.deepEqual(conciliarEvidencia(outraDf.codigo, outraDf.dataBase, {
    posicoes: [outraDf], notas: [], quadros: [], cartas: r.cartas,
  }).cartas, []);
});
