import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { fichaDoCodigo, historico, hojeEmBrasilia, inadimplencia, instrumento, liquidacao, provisaoAtribuivel,
  vencimento } from './app/ficha-credito.mjs';

const ficha = fichaDoCodigo(' cra022007kk ');
const amostra = m => JSON.parse(readFileSync(new URL('./scripts/amostras/exposicao-' + m + '.json', import.meta.url)));
const meses = ['2025-12', '2026-03', '2026-06', '2026-09', '2026-10'];
const daApi = meses.map(m => ({ competencia: m, modo: 'api', exposicao: amostra(m) }));

test('instrumento vem da DF pelo código, com garantia da nota 29 e emissão/série do fato relevante', () => {
  const { linha, garantia } = instrumento(ficha);
  assert.equal(linha.codigo, 'CRA022007KK');
  assert.equal(linha.emissor, 'Opea Securitizadora S.A.');
  assert.equal(linha.devedor, 'Copagri Comercial Paranaesnse Agrícola S.A.');
  assert.equal(linha.valor, 12_305_000);
  assert.equal(linha.dataBase, '2026-06-30');
  assert.match(linha.fonte, /id=1329258#page=23$/);
  assert.deepEqual(garantia.tipos, ['Aval', 'Cessão fiduciária']);
  assert.match(garantia.fonte, /id=1329258#page=28$/);
  assert.equal(ficha.emissaoSerie.emissao, 55);
  assert.equal(ficha.emissaoSerie.serie, 'Série única');
  assert.match(ficha.emissaoSerie.fonte, /id=1353804#page=1$/);
  assert.match(ficha.emissaoSerie.ressalva, /CRA023004S9/);
  assert.equal(fichaDoCodigo('CRA02300LWZ'), null);
  assert.equal(fichaDoCodigo(undefined), null);
});

test('os três estados são independentes: inadimplência documentada, vencimento informado, liquidação não confirmada', () => {
  const inad = inadimplencia(ficha);
  assert.equal(inad.estado, 'DOCUMENTADA');
  assert.equal(inad.fontes.length, 1);
  assert.match(inad.fontes[0].fonte, /id=1329258#page=62$/);
  assert.equal(inad.fontes[0].dataBase, '2026-06-30');
  assert.match(inad.fontes[0].texto, /inadimplente/);

  const venc = vencimento(ficha);
  assert.equal(venc.estado, 'INFORMADO');
  assert.equal(venc.data, '2026-11-18');
  assert.match(venc.fontes[0].fonte, /id=1329258#page=23$/);

  assert.equal(liquidacao(ficha, '2026-11-18').estado, 'A_VENCER');
  const liq = liquidacao(ficha, '2026-12-07');
  assert.equal(liq.estado, 'NAO_CONFIRMADA');
  assert.equal(liq.vencidoEm, '2026-11-18');
  assert.ok(liq.documentosRevisados.length > 0);
});

test('nenhum estado é deduzido de outro', () => {
  // Sem o fato de inadimplência, a liquidação continua só "não confirmada" e a inadimplência fica "não informado".
  const semInadimplencia = { ...ficha, eventos: ficha.eventos.filter(e => e.tipo !== 'INADIMPLENCIA') };
  assert.equal(inadimplencia(semInadimplencia).estado, 'NAO_INFORMADA');
  assert.equal(liquidacao(semInadimplencia, '2026-12-07').estado, 'NAO_CONFIRMADA');
  // Vencido não vira inadimplente: o vencimento sozinho não cria evento.
  assert.equal(inadimplencia({ ...semInadimplencia, provisao: ficha.provisao }).estado, 'NAO_INFORMADA');
  // Pagamento documentado confirma a liquidação sem apagar a inadimplência registrada na data-base anterior.
  const pago = { ...ficha, liquidacoes: [{ fonte: 'x', documento: 'teste', documentoId: 1 }] };
  assert.equal(liquidacao(pago, '2026-12-07').estado, 'CONFIRMADA');
  assert.equal(inadimplencia(pago).estado, 'DOCUMENTADA');
  // Sem vencimento informado não há "não confirmada": não há data para vencer.
  assert.equal(liquidacao(ficha, '2026-12-07', { estado: 'NAO_INFORMADO' }).estado, 'SEM_VENCIMENTO');
  assert.equal(vencimento(ficha, { linha: null }).data, null);
});

test('provisão não individualizada não é provisão zero nem fração do total', () => {
  const p = provisaoAtribuivel(ficha);
  assert.equal(p.estado, 'NAO_INDIVIDUALIZADA');
  assert.equal(p.valor, null);
  assert.notEqual(p.valor, 0);
  assert.equal(p.totalDaNota, 48_160_000);
  assert.equal(p.quantidadeDeCodigos, 4);
  assert.deepEqual([...p.nota.codigos], ['CRA023006BT', 'CRA024002S4', 'CRA0240058Y', 'CRA022007KK']);
  assert.match(p.nota.fonte, /id=1329258#page=61$/);

  const foraDaNota = provisaoAtribuivel({ ...ficha, provisao: { ...ficha.provisao, codigos: ['CRA023006BT'] } });
  assert.equal(foraDaNota.estado, 'SEM_PROVISAO_ATRIBUIVEL');
  assert.equal(foraDaNota.valor, null);

  const individual = provisaoAtribuivel({ ...ficha, provisao: { ...ficha.provisao, valoresPorCodigo: { CRA022007KK: 1_000 } } });
  assert.equal(individual.estado, 'INDIVIDUALIZADA');
  assert.equal(individual.valor, 1_000);

  assert.equal(provisaoAtribuivel({ ...ficha, provisao: null }).valor, null);
});

test('histórico por data-base separa código, nome no relatório e vínculo provável da conciliação', () => {
  const h = historico(ficha, daApi);
  const df = h.filter(l => l.origem === 'DF');
  assert.deepEqual(df.map(l => [l.dataBase, l.vinculo, l.valor]),
    [['2025-06-30', 'POR_CODIGO', 12_305_000], ['2026-06-30', 'POR_CODIGO', 12_305_000]]);

  const cda = h.filter(l => l.origem === 'CDA');
  assert.deepEqual(cda.map(l => l.dataBase), ['2025-12-31', '2026-03-31', '2026-06-30', '2026-09-30']);
  // Em set/2026 a quantidade e o spread do título mudaram além da tolerância: o histórico não confirma a
  // continuidade e a confiança desce para média (docs/conciliacao.md, "Atributos do título").
  assert.deepEqual(cda.map(l => l.confianca), ['ALTA', 'ALTA', 'ALTA', 'MEDIA']);
  for (const l of cda) {
    assert.equal(l.vinculo, 'PROVAVEL');
    assert.equal(l.etapa, 2);
    assert.equal(l.vencimentoNaCda, '2026-11-18');
  }
  assert.equal(cda.at(-1).remuneracao, 'OUT 100% + 13%');

  const rel = h.filter(l => l.origem === 'RELATORIO');
  assert.ok(rel.every(l => l.vinculo === 'NOME_NO_RELATORIO' && l.valor === null));
  // Set e out/2026 imprimem duas linhas com o nome; as duas aparecem, sem soma.
  assert.equal(rel.filter(l => l.dataBase === '2026-10-31').length, 2);
  assert.deepEqual(rel.filter(l => l.dataBase === '2026-10-31').map(l => l.valorMilhoes), [12.3, 0.1]);
  // Outubro não tem CDA: a posição de setembro não é repetida em outubro.
  assert.equal(h.filter(l => l.dataBase === '2026-10-31' && l.origem === 'CDA').length, 0);
  assert.deepEqual(h.map(l => l.dataBase), h.map(l => l.dataBase).sort());
});

test('posição da CDA de outro emissor ou vencimento não é tratada como este título', () => {
  const e = structuredClone(amostra('2026-06'));
  const d = e.devedores.find(x => x.chave === 'copagri');
  d.ativosNaCda[0].posicao.vencimento = '2027-01-01';
  const [linha] = historico(ficha, [{ competencia: '2026-06', modo: 'api', exposicao: e }]).filter(l => l.origem === 'CDA');
  assert.equal(linha.vinculo, 'DEVEDOR_SEM_TITULO');
});

test('competência não servida pela API (sigilo V12, ausência ou erro) fica "não informado", sem valor', () => {
  const h = historico(ficha, [{ competencia: '2026-09', modo: 'ausente', exposicao: null },
    { competencia: '2026-06', modo: 'erro', exposicao: null }]);
  const nao = h.filter(l => l.vinculo === 'NAO_SERVIDO');
  assert.equal(nao.length, 2);
  for (const l of nao) { assert.equal(l.valor, null); assert.equal(l.valorMilhoes, null); }
  // Só a DF (pública, por código) aparece com valor; nada da CDA.
  assert.ok(h.filter(l => Number.isFinite(l.valor)).every(l => l.origem === 'DF'));
});

test('a ficha não guarda valor nem caminho da CDA: tudo da CDA passa pela API, que aplica o sigilo', () => {
  const texto = JSON.stringify(ficha);
  assert.doesNotMatch(texto, /12305276|12386836|TIT_AGRO_CRED_PRIV|1243612|1348746/);
});

test('data de consulta em Brasília', () => {
  assert.equal(hojeEmBrasilia(new Date('2026-12-08T02:00:00Z')), '2026-12-07');
});
