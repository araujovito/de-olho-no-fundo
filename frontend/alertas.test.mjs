import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { alertasDoCodigo, diaEmBrasilia, respostaValida } from './app/alertas.mjs';

const CODIGO = 'CRA022007KK';
const acompanhado = (documentosVerificados, extra = {}) => ({
  codigo: CODIGO, descricao: 'd', criterios: ['INADIMPLENCIA_DOCUMENTADA', 'VENCIDO_SEM_LIQUIDACAO_CONFIRMADA'],
  evidencia: 'https://fnet.bmfbovespa.com.br/x', desde: '2026-11-18', origens: ['Opea', 'RURA11'],
  documentosVerificados, ultimaVerificacao: documentosVerificados ? '2026-12-07T23:10:00Z' : null, ...extra,
});
const alerta = (extra = {}) => ({
  documentoId: 1396708, codigo: CODIGO, categoria: 'Informes Periódicos', tipo: 'Informe Mensal de CRA',
  dataReferencia: '10/2026', dataEntrega: '2026-11-30T18:45:00Z', versao: 1, status: 'AC', cnpj: '02773542000122',
  origem: 'certificado:9082', descricaoOrigem: 'CRA', ocorrencias: 1,
  trecho: '<CodigoNegociacaoMercadoSec>CRA022007KK</CodigoNegociacaoMercadoSec>', vistoEm: '2026-12-07T23:10:00Z',
  fonte: 'http://127.0.0.1:9999/fnet/publico/downloadDocumento?id=1396708', ...extra,
});
const api = (acompanhados, alertas) => ({ modo: 'api', dados: { criterio: 'Critério público.', acompanhados, alertas } });

test('documento que cita o código vira aviso com trecho literal e link público pelo id', () => {
  const r = alertasDoCodigo(api([acompanhado(3)], [alerta(), alerta({ documentoId: 9, codigo: 'OUTRO000001' })]), CODIGO);
  assert.equal(r.estado, 'com-citacao');
  assert.equal(r.alertas.length, 1);
  const [a] = r.alertas;
  assert.equal(a.documento, 'Informes Periódicos · Informe Mensal de CRA');
  assert.equal(a.entrega, '30/11/2026');
  assert.equal(a.status, 'Ativo');
  assert.equal(a.substituida, false);
  assert.equal(a.trecho, '<CodigoNegociacaoMercadoSec>CRA022007KK</CodigoNegociacaoMercadoSec>');
  // o link ignora a base da API e aponta para o Fundos.NET
  assert.equal(a.fonte, 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1396708');
  assert.deepEqual(r.criterios, ['inadimplência documentada', 'vencido sem liquidação confirmada']);
  assert.deepEqual(r.origens, ['Opea', 'RURA11']);
  assert.equal(r.ultimaVerificacao, '07/12/2026');
});

test('versão substituída e categoria sem tipo aparecem como vieram', () => {
  const r = alertasDoCodigo(api([acompanhado(1)], [alerta({ status: 'IC', tipo: '', categoria: 'Fato Relevante' })]), CODIGO);
  assert.equal(r.alertas[0].status, 'Versão substituída');
  assert.equal(r.alertas[0].substituida, true);
  assert.equal(r.alertas[0].documento, 'Fato Relevante');
  assert.equal(alertasDoCodigo(api([acompanhado(1)], [alerta({ status: 'XX' })]), CODIGO).alertas[0].status, 'XX');
});

test('nenhuma citação é diferente de nada verificado, e os dois são diferentes de erro', () => {
  assert.equal(alertasDoCodigo(api([acompanhado(5)], []), CODIGO).estado, 'sem-citacao');
  assert.equal(alertasDoCodigo(api([acompanhado(0)], []), CODIGO).estado, 'nada-verificado');
  assert.equal(alertasDoCodigo(api([acompanhado(0, { codigo: 'OUTRO000001' })], []), CODIGO).estado, 'fora-da-lista');
  assert.equal(alertasDoCodigo({ modo: 'ausente' }, CODIGO).estado, 'fora-da-lista');
  assert.equal(alertasDoCodigo({ modo: 'sem-api' }, CODIGO).estado, 'sem-api');
  assert.equal(alertasDoCodigo({ modo: 'erro' }, CODIGO).estado, 'erro');
  assert.equal(alertasDoCodigo(undefined, CODIGO).estado, 'erro');
  // forma estranha é erro, não lista vazia
  assert.equal(alertasDoCodigo({ modo: 'api', dados: { alertas: [] } }, CODIGO).estado, 'erro');
  assert.equal(alertasDoCodigo(api([acompanhado(1)], [alerta({ trecho: '' })]), CODIGO).estado, 'erro');
  assert.equal(alertasDoCodigo(api([acompanhado(1)], [alerta({ versao: 0 })]), CODIGO).estado, 'erro');
  assert.equal(respostaValida(null), false);
  assert.equal(respostaValida(api([{ codigo: CODIGO }], []).dados), false);
});

test('datas da API viram o dia de Brasília', () => {
  // 01:30 UTC de 01/12 ainda é 30/11 em Brasília
  assert.equal(diaEmBrasilia('2026-12-01T01:30:00Z'), '30/11/2026');
  assert.equal(diaEmBrasilia('2026-12-01T01:30:00-03:00'), '01/12/2026');
  assert.equal(diaEmBrasilia('não é data'), 'Não informado');
  assert.equal(diaEmBrasilia(null), 'Não informado');
});

test('nenhum texto da seção interpreta o documento como pagamento ou inadimplência', () => {
  // A seção mudou para app/credito/pecas.jsx, usada pela ficha padrão e pelas direções da rodada 2 (app/ousado).
  const pagina = readFileSync(new URL('./app/credito/pecas.jsx', import.meta.url), 'utf8');
  const inicio = pagina.indexOf('function SecaoAlertas');
  assert.ok(inicio >= 0, 'SecaoAlertas em app/credito/pecas.jsx');
  const secao = pagina.slice(inicio, pagina.indexOf('export function SecaoHistorico'));
  assert.match(secao, /Documento novo cita o código/);
  assert.doesNotMatch(secao, /\b(pag[oa]u|inadimpl|default|calote|quitad)/i);
});
