import assert from 'node:assert/strict';
import test from 'node:test';
import { carregarPilotoCredito, CASOS_PILOTO, resumirCasoPiloto } from './app/piloto-credito.mjs';
import { corpo } from './scripts/api-amostras.mjs';
import { baseDosCasos, casos, fonteDaPosicao, situacoes } from './app/risco.mjs';

const corte = '2026-12-09';
const resposta = chave => ({ modo: 'api', dados: JSON.parse(corpo('/api/devedores/' + chave)) });

test('Dacalda: distingue a posição de outubro, a situação no informe e o anúncio de novembro', () => {
  const r = resumirCasoPiloto(CASOS_PILOTO[0], resposta('dacalda'), corte);
  assert.equal(r.exposicao.competencia, '2026-10');
  assert.equal(r.exposicao.fontes[0].documentoId, 1385016);
  assert.deepEqual(r.codigos, ['CRA02200AYH']);
  assert.equal(r.evento.fonte.documentoId, 1390449);
  assert.match(r.evento.observacao, /efetivação não foi localizada/);
  assert.equal(r.evento.codigo, null); // não atribui ao evento o código que existe apenas na ficha
  assert.equal(r.informes[0].tipo, 'adimplente_informado');
  assert.equal(r.atualizacaoGestora, null);
});

test('confirmação da gestora não modifica dossiê nem transforma exposição em pagamento', () => {
  const c = CASOS_PILOTO[0];
  const r = resumirCasoPiloto(c, resposta('dacalda'), '2026-12-11');
  assert.equal(r.exposicao.competencia, '2026-10');
  assert.equal(r.evento.fonte.documentoId, 1390449);
  assert.equal(r.atualizacaoGestora.documentoId, 1407698);
  assert.match(r.atualizacaoGestora.texto, /recebimento integral/);
  const semApi = resumirCasoPiloto(c, { modo: 'erro' }, '2026-12-11');
  assert.equal(semApi.atualizacaoGestora, r.atualizacaoGestora);
  assert.equal('exposicao' in semApi, false);
  const outro = resumirCasoPiloto(CASOS_PILOTO[1], resposta('copagri'), '2026-12-11');
  assert.equal(outro.atualizacaoGestora, null);
});

test('se recuar ao mês de setembro, não leva a exposição de outubro nem eventos de novembro', () => {
  const r = resumirCasoPiloto(CASOS_PILOTO[0], resposta('dacalda'), '2026-09-30');
  assert.equal(r.exposicao, null);
  assert.equal(r.evento.dataBase, '2026-09-30');
  assert.equal(r.evento.fonte.documentoId, 1350030);
  assert.deepEqual(r.informes, []);
});

test('informe entregue depois do corte não aparece, ainda que a data-base já tenha passado', () => {
  const r = resumirCasoPiloto(CASOS_PILOTO[2], resposta('agronorte'), '2026-11-01');
  assert.equal(r.exposicao.competencia, '2026-10');
  assert.deepEqual(r.informes, []);
  assert.equal(r.evento.fonte.documentoId, 1316237);
});

test('Copagri e Agro Norte só carregam as séries com evidência da ficha do fundo', async () => {
  const [, copagri, agro] = await carregarPilotoCredito(corte, p => resposta(p.split('/').at(-1)));
  assert.deepEqual(copagri.codigos, ['CRA022007KK']);
  assert.equal(copagri.evento.tipo, 'recuperacao_judicial');
  assert.equal(copagri.informes[0].tipo, 'em_atraso');
  assert.deepEqual(agro.codigos, ['CRA0230060P']);
  assert.equal(agro.exposicao.valorMilhoesSoma, 39.2);
  assert.equal(agro.informes[0].tipo, 'adimplente_informado');
  assert.match(agro.verificar, /total da emissão não responde/);
});

test('dados de outro caso, lista malformada e falta de fonte não ganham valores substitutos', () => {
  const c = CASOS_PILOTO[0];
  assert.equal(resumirCasoPiloto(c, resposta('copagri'), corte).estado, 'indisponivel');
  const d = resposta(c.chave);
  d.dados.exposicao.fontes = [];
  assert.equal(resumirCasoPiloto(c, d, corte).exposicao, null);
  d.dados.eventos = [null];
  assert.equal(resumirCasoPiloto(c, d, corte).estado, 'indisponivel');
});

test('404, pane e caso válido coexistem sem travar o painel', async () => {
  const r = await carregarPilotoCredito(corte, p => {
    if (p.endsWith('/dacalda')) return { modo: 'ausente' };
    if (p.endsWith('/copagri')) throw Error('offline');
    return resposta('agronorte');
  });
  assert.deepEqual(r.map(c => c.estado), ['ausente', 'indisponivel', 'disponivel']);
  assert.equal('exposicao' in r[0], false);
  assert.equal('evento' in r[1], false);
});

test('painel fecha só Dacalda e conserva os valores da carta de outubro', () => {
  const dacalda = casos.find(c => c.id === 'dacalda');
  assert.equal(baseDosCasos, '2026-10');
  assert.match(fonteDaPosicao, /id=1385016#page=11$/);
  assert.equal(dacalda.posicoes[0].valor, 8.3);
  assert.deepEqual(dacalda.fatos.map(f => f.mes), ['2026-09', '2026-10', '2026-11']);
  assert.match(situacoes[dacalda.situacao], /Encerrado no fundo/);
  assert.ok(casos.filter(c => c.id !== 'dacalda').every(c => c.situacao !== 'encerrado'));
});
