import test from 'node:test';
import assert from 'node:assert/strict';
import { baseDosCasos, casos, fonteDaPosicao, linhasDoPainel, relatorios, situacoes } from './app/risco.mjs';

test('evento posterior à base de outubro exige carta identificada e conferência explícita', () => {
  assert.equal(new Set(casos.map(c => c.id)).size, casos.length);
  for (const c of casos) {
    assert.ok(situacoes[c.situacao]);
    assert.ok(c.acompanhar);
    assert.deepEqual(c.fatos.map(f => f.mes), c.fatos.map(f => f.mes).sort());
    for (const f of c.fatos) {
      if (f.mes > baseDosCasos) {
        assert.equal(c.id, 'dacalda');
        assert.equal(f.mes, '2026-11');
        assert.equal(f.conferidoEm, '2026-12-11');
        assert.equal(f.documentoId, 1407698);
      }
      assert.match(f.fonte, new RegExp('id=' + relatorios[f.mes] + '#page=4$'));
    }
  }
  assert.match(fonteDaPosicao, /id=1385016#page=11$/);
  assert.equal(casos.find(c => c.id === 'lot').fatos.at(-1).mes, '2026-09');
  assert.equal(casos.find(c => c.id === 'consentini').posicoes.length, 2);
});

test('posições transcritas da carta de outubro (p. 11 e 12) e a mudança de linhas da Portal Agro com a fonte de setembro', () => {
  const pl = Object.fromEntries(casos.map(c => [c.id, c.posicoes.map(p => [p.valor, p.pl])]));
  assert.deepEqual(pl, {
    leal: [[28.2, 1.7]], dacalda: [[8.3, 0.5]], 'portal-agro': [[5.9, 0.4], [0.8, 0.0]],
    consentini: [[50.2, 3.1], [11.8, 0.7]], lot: [[40.4, 2.5]],
  });
  const nota = casos.find(c => c.id === 'portal-agro').notaPosicao;
  assert.match(nota.fonte, /id=1350030#page=11$/);
  assert.match(nota.texto, /15,2.*5,8/);
  assert.match(nota.texto, /5,9 mi na p\. 11 e R\$ 0,8 mi na p\. 12 \(R\$ 6,7 mi/);
});

test('ordena exposição, mantém lacunas e não traz emissor do trimestre anterior', () => {
  assert.deepEqual(linhasDoPainel(undefined), []);
  const ativo = { securitizadora: { nome: 'Securitizadora' } };
  const devedores = [{ chave: 'sem-valor', valorMilhoes: null },
    { chave: 'maior', valorMilhoes: 8.3, ativosNaCda: [ativo], linhas: [
      { origem: { documentoId: 1385016, pagina: 11 } }, { origem: { documentoId: 1385016, pagina: 11 } }, {}] }];
  const linhas = linhasDoPainel({ devedores, ligacao: { mesmoMes: false } });
  assert.deepEqual(linhas.map(d => d.chave), ['maior', 'sem-valor']);
  assert.deepEqual(linhas[0].ativosDoMes, []);
  assert.deepEqual(linhas[0].fontes, [{ url: fonteDaPosicao, pagina: 11 }]);
  assert.deepEqual(linhas[1].fontes, []);
  assert.deepEqual(linhasDoPainel({ devedores, ligacao: { mesmoMes: true } })[0].ativosDoMes, [ativo]);
});
