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

test('3T25 e 3T26 preservam os documentos próprios e não escondem a reapresentação Aegea', async () => {
  const { historicoDaEmpresa } = await import('./app/itausa/historico.mjs');
  const [resultado, caixa] = historicoDaEmpresa('aegea');
  assert.deepEqual(resultado.pontos.map(x => x.valor), [244.403, -140.405, -246.441]);
  assert.deepEqual(caixa.pontos.map(x => x.valor), [876.138, 1116.433, 1233.548]);
  assert.ok(resultado.pontos[0].fonte.href.endsWith('152721'));
  assert.ok(resultado.pontos[1].fonte.href.endsWith('161978'));
  assert.deepEqual(resultado.pontos.map(x => x.data), ['05/11/2025', '04/11/2026', '04/11/2026']);
  assert.match(caixa.pontos[2].rotulo, /^9M26/);
});

test('gerencial ajustado da Itaúsa em 2025 não substitui base contábil', async () => {
  const { historicoDaEmpresa } = await import('./app/itausa/historico.mjs');
  const [cvm, gerencial] = historicoDaEmpresa('itausa');
  assert.deepEqual(cvm.pontos.map(p => p.valor), [4207, 4207, 4955]);
  assert.deepEqual(gerencial.pontos.map(p => p.valor), [4120, 4057, 5062]);
  assert.match(gerencial.nota, /4\.145/);
  assert.equal(cvm.pontos[2].valor, ITAUSA.resultado.contabil);
  assert.equal(gerencial.pontos[2].valor, ITAUSA.resultado.recorrente);
});

test('todas as fichas têm comparação com fonte e as bases gerenciais são identificadas', async () => {
  const { historicoDaEmpresa } = await import('./app/itausa/historico.mjs');
  const ids = ['itausa', ...EMPRESAS.map(e => e.id)];
  for (const id of ids) {
    const linhas = historicoDaEmpresa(id);
    assert.ok(linhas.length > 0, id);
    for (const l of linhas) {
      for (const p of l.pontos) {
        assert.ok(p.rotulo && Number.isFinite(p.valor) && p.fonte.nome);
        assert.equal(new URL(p.fonte.href).protocol, 'https:');
      }
    }
  }
  assert.deepEqual(historicoDaEmpresa('copa-energia').map(x => x.pontos.length), [2, 2]);
  assert.match(historicoDaEmpresa('copa-energia')[0].base, /não auditado/);
  assert.match(historicoDaEmpresa('itau-unibanco')[0].base, /BRGAAP/);
  assert.match(historicoDaEmpresa('nts')[0].base, /individual/);
  assert.deepEqual(historicoDaEmpresa('__proto__'), []);
});

test('a janela anual de DFC segue datas corretas e chaves de versão em ambas as bases', async () => {
  const { default: itr } = await import('./app/itausa/itr.json', { with: { type: 'json' } });
  assert.match(itr.zips['2025'].sha256, /^[a-f0-9]{64}$/);
  assert.match(itr.zips['2026'].sha256, /^[a-f0-9]{64}$/);
  assert.deepEqual(itr.identidades.aegea, { codigoCvm: '023396', cnpj: '08.827.501/0001-58' });
  assert.deepEqual(Object.keys(itr.identidades), Object.keys(itr.empresas));
  for (const empresa of Object.values(itr.empresas)) {
    for (const [metrica, pontos] of Object.entries(empresa)) {
      for (const [papel, p] of Object.entries(pontos)) {
        const ano = papel === 'publicado26' ? 2026 : 2025;
        assert.equal(p.inicio, ano + (metrica === 'resultado' ? '-07-01' : '-01-01'));
        assert.equal(p.fim, ano + '-09-30');
        assert.equal(p.dataBaseDocumento, (papel === 'publicado25' ? 2025 : 2026) + '-09-30');
        assert.equal(p.versao, 1);
        assert.ok(p.recebidoEm >= p.dataBaseDocumento);
      }
    }
  }
});

test('a linha do tempo distingue compra de CCR de quitação com XP', async () => {
  const { MARCOS } = await import('./app/itausa/historico.mjs');
  assert.match(MARCOS.find(x => x.data === '2021–22').texto, /R\$ 2,9 bi/);
  const quitacao = MARCOS.find(x => x.data === '2022–23');
  assert.match(quitacao.texto, /não troca de ações nem conversão/);
  assert.ok(quitacao.fontes.length > 1);
});

test('Aegea anual separa o total da parcela dos controladores e usa a base reapresentada', async () => {
  const { anualDaEmpresa } = await import('./app/itausa/anual.mjs');
  const [total, atribuivel] = anualDaEmpresa('aegea');
  assert.deepEqual(total.pontos.map(p => p.valor), [2048.870, 2396.851, 1803.468, 1280.100]);
  assert.deepEqual(atribuivel.pontos.map(p => p.valor), [483.199, 773.875, 104.025, 712.952]);
  assert.equal(total.variacao.toFixed(1), '-29.0');
  assert.equal(atribuivel.variacao.toFixed(1), '585.4');
  assert.deepEqual(total.pontos.map(p => p.recebidoEm), ['19/03/2025', '19/09/2025', '13/04/2026', '13/04/2026']);
  assert.deepEqual(total.pontos.map(p => p.fonte.href.split('=').at(-1)), ['145563', '151964', '156163', '156163']);
  assert.deepEqual([total.ajusteSetembro, total.ajusteComparativo, total.variacaoEmReais], [347.981, -593.383, -523.368]);
  assert.deepEqual([atribuivel.ajusteSetembro, atribuivel.ajusteComparativo, atribuivel.variacaoEmReais], [290.676, -669.850, 608.927]);
  for (const e of EMPRESAS.filter(x => x.id !== 'aegea')) assert.deepEqual(anualDaEmpresa(e.id), []);
});

test('a variação não mistura arquivos, períodos de coluna, escopos, contas ou bases não positivas', async () => {
  const { variacaoAnual } = await import('./app/itausa/anual.mjs');
  const base = { documento: 156163, versao: 2, dataBaseDocumento: '2025-12-31', conta: '3.11',
    inicio: '2024-01-01', fim: '2024-12-31', escopo: 'consolidado', ordemExercicio: 'PENÚLTIMO', valor: 100 };
  const atual = { ...base, inicio: '2025-01-01', fim: '2025-12-31', ordemExercicio: 'ÚLTIMO', valor: 125 };
  assert.equal(variacaoAnual(base, atual), 25);
  for (const diferente of [
    { ...base, documento: 151964 }, { ...base, conta: '3.11.01' },
    { ...base, escopo: 'individual' }, { ...base, valor: 0 },
    { ...base, valor: -100 }, { ...base, ordemExercicio: 'ÚLTIMO' },
  ]) assert.equal(variacaoAnual(diferente, atual), null);
  assert.equal(variacaoAnual(base, { ...atual, valor: -50 }), null);
});


test('ajuste contábil compara somente a mesma rubrica, escopo, exercício e entregas sucessivas', async () => {
  const { ajusteContabil } = await import('./app/itausa/anual.mjs');
  const { primeiraDfpAegea: primeira } = await import('./app/itausa/aegea-primeira-dfp.mjs');
  const base = primeira.lucroConsolidado;
  const revisto = { ...base, documento: 151964, recebidoEm: '2025-09-19', valor: 2396.851 };
  assert.equal(ajusteContabil(base, revisto), 347.981);
  for (const fora of [
    { ...revisto, conta: '3.11.01' }, { ...revisto, escopo: 'individual' },
    { ...revisto, inicio: '2025-01-01', fim: '2025-12-31' }, { ...revisto, inicio: '2024-07-01' },
    { ...revisto, recebidoEm: '2025-03-18' }, { ...revisto, documento: 145563 }, { ...revisto, valor: null },
  ]) assert.equal(ajusteContabil(base, fora), null);
  const miEmMil = x => Math.round(x.valor * 1000);
  assert.equal(miEmMil(primeira.atribuidoControladores) + miEmMil(primeira.atribuidoNaoControladores), miEmMil(base));
});
