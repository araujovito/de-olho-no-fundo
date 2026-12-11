import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { CAIXA_INVESTIDAS_9M26 as dados, FONTES_CAIXA_INVESTIDAS as fontes, conferirCaixaInvestidas } from './app/itausa/caixa-investidas.mjs';

test('recebimentos individualizados fecham com a DFC; a diferença gerencial é não financeira', () => {
  assert.deepEqual(conferirCaixaInvestidas(), {
    financeiro: 4069, naoFinanceiro: 1434, total: 5503, resultado: 15039,
    diferencaFinanceira: 0, diferencaNaoFinanceira: 61, diferencaTotal: 61,
  });
  const csv = readFileSync(new URL('../backend/src/test/resources/itausa/i3-motor/itr_cia_aberta_DFC_MI_ind_2026.csv', import.meta.url), 'latin1');
  const [header, ...lines] = csv.trimEnd().split(/\r?\n/);
  const chaves = header.split(';');
  const registros = lines.map(l => Object.fromEntries(l.split(';').map((v, i) => [chaves[i], v])));
  const linha = registros.find(l => l.CD_CONTA === '6.02.07' && l.DT_FIM_EXERC === dados.fim && l.ORDEM_EXERC === 'ÚLTIMO');
  assert.equal(linha.ESCALA_MOEDA, 'MIL');
  assert.equal(Number(linha.VL_CONTA) / 1000, dados.dfc);
});

test('resultado por entidade é o mesmo do recorte da nota 12.2, sem o ativo financeiro NTS', () => {
  const csv = readFileSync(new URL('../backend/src/main/resources/holding/itausa-2026-09-30/nota-12-2-movimentacao.csv', import.meta.url), 'utf8');
  const [cabecalho, ...registros] = csv.split('\n').filter(l => l && !l.startsWith('#'));
  const resultado = registros.find(l => l.startsWith('resultado;')).split(';');
  const transcrita = Object.fromEntries(cabecalho.split(';').map((key, i) => [key, resultado[i]]));
  for (const linha of dados.linhas) {
    const raw = transcrita[linha.id];
    const valor = raw === undefined || raw === '-' ? null : Number(raw.replaceAll('.', '').replace('(', '-').replace(')', ''));
    assert.equal(linha.resultado, valor, linha.id);
  }
  assert.equal(dados.resultadoNota, Number(transcrita.total.replaceAll('.', '')));
  assert.equal(dados.linhas.find(l => l.id === 'nts').caixa, 280);
  assert.equal(dados.linhas.find(l => l.id === 'dexco').caixa, null);
});

test('rejeita dupla contagem, periodização incorreta e caixa diferente do documento', () => {
  for (const incoerente of [
    { ...dados, linhas: [...dados.linhas, dados.linhas[0]] },
    { ...dados, fim: '2026-12-31' },
    { ...dados, escopo: 'Consolidado' },
    { ...dados, dfc: 5564 },
    { ...dados, gerencial: { ...dados.gerencial, total: 5503 } },
    { ...dados, linhas: dados.linhas.map(l => l.id === 'motiva' ? { ...l, caixa: -l.caixa } : l) },
  ]) assert.equal(conferirCaixaInvestidas(incoerente), null);
});

test('efeitos do RI têm origem própria e não alteram os recebimentos', () => {
  assert.equal(dados.efeitosNoResultado.find(e => e.id === 'aegea-capital').classificacao, 'Incluído no recorrente do RI');
  assert.equal(dados.efeitosNoResultado.find(e => e.id === 'itautec-extra').valor, 851);
  assert.equal(dados.linhas.find(l => l.id === 'itautec').caixa, 911);
  for (const e of dados.efeitosNoResultado) assert.ok(fontes[e.fonte]?.pagina, e.id);
  for (const f of Object.values(fontes)) {
    assert.match(f.sha256, /^[0-9a-f]{64}$/);
    assert.equal(new URL(f.url).protocol, 'https:');
    assert.ok(f.pagina > 0);
  }
});
