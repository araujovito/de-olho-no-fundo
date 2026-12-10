import assert from 'node:assert/strict';
import test from 'node:test';
import { EMPRESAS, ITAUSA } from './app/itausa/dados.mjs';
import { carteira, cenario, desconto, ponte, procurarEmpresa, proventosComESemPontual, urlDaEmpresa } from './app/itausa/modelo.mjs';

test('as sete investidas são independentes e cada uma tem números, leitura e fonte próprias ou lacuna explícita', () => {
  assert.equal(EMPRESAS.length, 7);
  assert.equal(new Set(EMPRESAS.map(e => e.id)).size, 7);
  for (const e of EMPRESAS) {
    assert.equal(procurarEmpresa(e.id), e);
    assert.equal(urlDaEmpresa(e.id), '/itausa/' + e.id);
    assert.ok(e.numeros.length >= 4);
    assert.ok(e.acompanhar.length >= 3);
    for (const n of e.numeros) {
      assert.ok(n.periodo && n.base);
      if (n.valor === null) {
        assert.ok(n.motivo && !n.fonte);
      } else {
        assert.ok(Number.isFinite(n.valor));
        assert.ok(n.fonte.nome && n.fonte.local);
        assert.equal(new URL(n.fonte.href).protocol, 'https:');
      }
    }
  }
  assert.equal(procurarEmpresa('__proto__'), null);
});

test('Copa Energia não preenche trimestre com o dado anual e NTS usa escopo individual na CVM', () => {
  const copa = procurarEmpresa('copa-energia');
  const anual = copa.numeros.find(n => n.rotulo === 'Caixa operacional');
  const trimestral = copa.numeros.find(n => n.rotulo === 'Caixa operacional trimestral próprio');
  assert.equal(anual.periodo, '2025');
  assert.equal(trimestral.valor, null);
  assert.equal(trimestral.periodo, '3T26');
  const nts = procurarEmpresa('nts');
  assert.ok(nts.numeros.filter(n => n.fonte?.nome === 'CVM · ITR 2026').every(n => n.base === 'ITR individual'));
});

test('setembro e outubro não misturam valor de mercado e portfólio', () => {
  const [set, out] = ITAUSA.valores;
  assert.equal(Number(desconto(set.mercado, set.patrimonio).toFixed(2)), 17.87);
  assert.equal(Number(desconto(out.mercado, out.patrimonio).toFixed(2)), 20.15);
  assert.notEqual(desconto(set.mercado, out.patrimonio), desconto(out.mercado, out.patrimonio));
  assert.equal(desconto(out.mercado, null), null);
  assert.equal(desconto(out.mercado, 0), null);
  assert.equal(desconto(null, out.patrimonio), null);
  assert.equal(Number(desconto(101, 100).toFixed(2)), -1); // prêmio, não desconto positivo
});

test('portfólio fecha com os ajustes da holding; peso não é participação', () => {
  const { linhas, confere, fotografia } = carteira();
  assert.equal(fotografia.data, '30/10/2026');
  assert.equal(fotografia.patrimonio, 174734);
  assert.ok(confere);
  assert.equal(linhas[0].id, 'itau-unibanco');
  assert.equal(Number(linhas[0].peso.toFixed(2)), 91.57);
  assert.equal(linhas[0].participacao, 37.5);
});

test('ponte oficial inclui cada evento uma só vez e mantém sensibilidade separada', () => {
  const p = ponte();
  assert.deepEqual(p, {
    ajusteOficial: -107, excluidosDaSensibilidade: 227, reconstituido: 4955, conciliado: true, sensibilidade: 4835,
  });
  const linhasMotiva = ITAUSA.naoRecorrente.filter(([n]) => n.startsWith('Motiva'));
  assert.deepEqual(linhasMotiva.map(([, v]) => v), [278, -224]);
  assert.equal(ponte({ ...ITAUSA, resultado: { ...ITAUSA.resultado, contabil: 1 } }).conciliado, false);
});

test('sensibilidade dos proventos usa competência, sem alterar o caixa realizado', () => {
  const p = proventosComESemPontual();
  assert.equal(Number(p.com.toFixed(1)), 125.3);
  assert.equal(Number(p.sem.toFixed(1)), 100.9);
  assert.equal(ITAUSA.caixa.recebido, 5564);
  assert.equal(proventosComESemPontual({ declaradoPelasInvestidas: 1, itautec: 2, declaradoPelaHolding: 3 }), null);
});

test('cenários mantêm o valor de mercado fixo e variam apenas a participação pedida', () => {
  assert.equal(Number(cenario(-10).valor.toFixed(1)), 158733.9);
  assert.equal(Number(cenario(-10).desconto.toFixed(2)), 12.1);
  assert.equal(Number(cenario(0, -20).valor.toFixed(1)), 173487.4);
  assert.equal(cenario(-101), null);
});
