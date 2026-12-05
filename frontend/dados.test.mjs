import { test } from 'node:test';
import assert from 'node:assert/strict';
import { amostra, posicoes, selecionar, validos, carteiraValida, adaptarCarteira } from './app/dados.mjs';
test('as duas posições VERT continuam distintas e ordenáveis', () => {
  const rows = selecionar(posicoes, '  vert ', 'menor');
  assert.deepEqual(rows.map(x => x.id), ['vert-2','vert-1']);
  assert.equal(Math.round(rows.reduce((s,x) => s + x.valor, 0) * 100), 392394095);
  assert.deepEqual(selecionar(posicoes, 'nenhum', 'maior'), []);
});
test('a resposta patrimonial recusa datas, nulos e links fora das fontes', () => {
  assert.ok(validos(amostra));
  assert.ok(validos([]));
  assert.equal(validos([{ ...amostra[0], patrimonioLiquido:null }]), false);
  assert.equal(validos([{ ...amostra[0], competencia:'2026-13-01' }]), false);
  assert.equal(validos([{ ...amostra[0], fonteUrl:'https://dados.cvm.gov.br.example' }]), false);
});

test('carteira preserva linhas distintas e não aceita devedor confirmado sem contrato', () => {
  const p = { ordem: 1, caminhoXml: 'LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]', emissorNome: null,
     emissorCnpj: null, vencimento: null, valor: 100, estadoDevedor: 'NAO_CONFIRMADO' };
  const c = { documentoId: 123, competencia: '2026-09-01', versao: 1, patrimonioLiquido: 1000,
     temRestricoes: false, fonteUrl: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=123',
     posicoes: [p, {...p, ordem:2}] };
  assert.ok(carteiraValida(c));
  assert.equal(carteiraValida({...c, posicoes:[p,p]}),false);
  assert.equal(carteiraValida({...c, posicoes:[{...p, estadoDevedor:'CONFIRMADO'}]}),false);
  assert.equal(carteiraValida({...c, fonteUrl:'https://fnet.bmfbovespa.com.br.example/?id=123'}),false);
});

test('a ficha de evidência tem fonte e competência próprias, sem alterar a lista de posições', async () => {
  const { evidenciaHohl: e } = await import('./app/evidencia.mjs');
  assert.equal(e.codigo, 'CRA02300LWZ');
  assert.equal(e.competenciaDf, '2026-06-30');
  assert.equal(e.estado, 'DOCUMENTADO_NA_DF');
  assert.equal(e.valorNaDf, 66117000);
  assert.match(e.fonteDf, /id=1329258#page=22$/);
  assert.ok(posicoes.every(p => !p.devedor.includes('Höhl')));
});

test('adapta API plural sem confundir CDA, cotas, emissores e posições restritas', () => {
  const doc = { id: 123, versao: 2, status: 'AC', competencia: '2026-09',
    fonteUrl: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=123', arquivoSha256: 'a'.repeat(64) };
  const p = { ordem: 1, bloco: 'TIT_AGRO_CRED_PRIV', natureza: 'ATIVO', diasConfidencialidade: 0,
    caminhoXml: 'LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]', valor: 50, vencimento: null, emissor: { nome: 'Emissor' } };
  const resposta = { resumo: { documento: doc, patrimonioLiquido: 1000, temRestricoes: true },
    posicoes: [p, {...p, ordem: 2}, {...p, ordem: 3, bloco: 'COTAS'}] };
  assert.deepEqual(adaptarCarteira(resposta).posicoes.map(x => x.ordem), [1, 2]);
  assert.equal(adaptarCarteira(resposta).posicoes[0].estadoDevedor, 'NAO_CONFIRMADO');
  assert.equal(adaptarCarteira(resposta).temRestricoes, true);
  assert.equal(adaptarCarteira({...resposta, posicoes: [{...p, diasConfidencialidade: 12}]}), null);
  assert.equal(adaptarCarteira({...resposta, resumo: {...resposta.resumo, documento: {...doc, status: 'IC'}}}), null);
});
