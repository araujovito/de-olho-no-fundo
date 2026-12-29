import assert from 'node:assert/strict';
import test from 'node:test';
import { agroSepac, contextoCotaItauba, dacaoAgrosepac, dacaoDocumentadaAgrosepac, itauBa, mostrarCadeia, santaColomba } from './app/lookthrough-cadeia.mjs';

test('os estudos aparecem apenas na competência das duas carteiras', () => {
  assert.equal(mostrarCadeia('2026-09'), true);
  for (const valor of ['2026-06', '2026-10', '2026-09-30', undefined, null])
    assert.equal(mostrarCadeia(valor), false);
});

test('o código literal do Agrosepac identifica uma rubrica a receber, não uma posição de título', () => {
  assert.equal(agroSepac.situacao, 'rubrica-confirmada');
  assert.equal(agroSepac.classe, 'Valores a receber');
  assert.equal(agroSepac.codigo, 'CRA02300F4I');
  assert.equal(agroSepac.rubricaReais, 2395745.16);
  assert.deepEqual([agroSepac.documentoRaiz, agroSepac.documentoInvestido], [1348746, 1371584]);
  assert.notEqual(agroSepac.emissor, agroSepac.devedor);
  assert.equal(new URL(agroSepac.notaDevedora).hash, '#page=13');
});

test('Itaúba conserva candidato distinto do código ausente na carteira', () => {
  assert.equal(itauBa.situacao, 'candidato');
  assert.equal(itauBa.codigoNaCda, null);
  assert.equal(itauBa.codigoCandidato, 'CRA02300GIH');
  assert.equal(itauBa.quantidade, 70000);
  assert.equal(itauBa.seriesMesmoVencimento, 1);
  assert.notEqual(itauBa.saldoInformeReais, itauBa.posicaoReais);
  assert.deepEqual([itauBa.documentoRaiz, itauBa.documentoInvestido], [1348746, 1348748]);
  assert.equal(new URL(itauBa.termo).hash, '#page=105');
});

test('CDA distingue as 250 mil cotas do RURA11 dos 70 mil certificados do CRA', () => {
  const set = itauBa.posicaoRuraSetembro;
  assert.deepEqual(set, {
    data: '2026-09-30', cotas: 250000, percentualPl: 15.44, serie: null, isin: null, prazoMeses: null,
  });
  assert.equal(itauBa.cotaReais, 254008918.75);
  assert.equal(itauBa.quantidade, 70000);
  assert.notEqual(set.data, contextoCotaItauba.data);
  assert.notEqual(set.percentualPl, contextoCotaItauba.percentualPlRuraNaCarta);
});

test('Caixa na carta de novembro é rótulo, não tipo do ativo ou identificação da série', () => {
  const c = contextoCotaItauba;
  assert.equal(c.data, '2026-11-30');
  assert.equal(c.rotuloNaCarta, 'Caixa Fiagro Itaúba');
  assert.equal(c.instrumento, 'cota de Fiagro fechado');
  assert.deepEqual([c.valorMilhoesNaCarta, c.percentualPlRuraNaCarta], [251.8, 15.3]);
  assert.deepEqual(c.exemplosDeSeries.map(s => [s.numero, s.percentualCdi, s.prazoMeses, new URL(s.fonte).hash]),
    [[3, 91, 48, '#page=51'], [4, 91, 60, '#page=56']]);
  assert.match(c.fonte, /id=1407698#page=12$/);
  assert.equal(c.percentualCdiNaCarta, 91);
  assert.equal(c.serieRura11, null);
  assert.equal(itauBa.cotaReais, 254008918.75);
  assert.equal(itauBa.situacao, 'candidato');
});

test('Santa Colomba mantém as duas séries distintas e a carteira indireta sem código', () => {
  const { emissao, vencimento, direta, carta, viaItauba } = santaColomba;
  assert.deepEqual([emissao, vencimento], [177, '2032-03-31']);
  assert.deepEqual([direta.codigo, direta.isin, direta.serie, direta.spreadCdi], ['CRA025001JM', 'BRRBRACRA6V4', 2, 3.25]);
  assert.deepEqual([viaItauba.codigoCandidato, viaItauba.isinCandidato, viaItauba.serieCandidata, viaItauba.spreadCdiCandidato],
    ['CRA025001JL', 'BRRBRACRA6U6', 1, 1.9]);
  assert.equal(viaItauba.qtd, 120000);
  assert.ok(viaItauba.qtd > direta.qtdEmissao);
  assert.equal(viaItauba.situacao, 'candidato');
  assert.equal(viaItauba.codigoNaCda, null);
  assert.equal(carta.codigo, null);
  assert.deepEqual([direta.data, viaItauba.data, carta.data], ['2026-06-30', '2026-09-30', '2026-11-30']);
});

test('Agrosepac distingue posições do RURA11 da dação aprovada da 53ª emissão', () => {
  const d = dacaoDocumentadaAgrosepac(agroSepac.codigo);
  assert.equal(d, dacaoAgrosepac);
  assert.deepEqual([d.codigo, d.emissao, d.lastro, d.fiagroCnpj],
    ['CRA02300F4I', 53, 'CPR-F 01/2023', '64.289.974/0001-10']);
  assert.deepEqual([d.craEmJunho.data, d.aprovacao.data, d.cotasEmAgosto.data, d.cotasEmNovembro.data],
    ['2026-06-30', '2026-08-07', '2026-08-31', '2026-11-30']);
  assert.equal(d.craEmJunho.valorReais, 34241000);
  assert.equal(d.cotasEmAgosto.valorReais, 38500000);
  assert.equal(d.cotasEmNovembro.valorReais, 40200000);
  assert.equal(d.cotasEmNovembro.percentualPl, 2.5);
  assert.notEqual(d.cotasEmNovembro.valorReais, agroSepac.cotaReais);
  assert.match(d.aprovacao.fonte, /16935\//);
});

test('ata da 74ª, com o mesmo devedor, não entra na linhagem da 53ª', () => {
  const outra = dacaoAgrosepac.outroCra;
  assert.deepEqual([outra.codigo, outra.emissao, outra.lastro], ['CRA02300VY2', 74, 'CPR-F 02/2023']);
  assert.match(outra.fonte, /17534\//);
  for (const chave of [outra.codigo, outra.lastro, agroSepac.devedor, agroSepac.emissor, null])
    assert.equal(dacaoDocumentadaAgrosepac(chave), null);
});
