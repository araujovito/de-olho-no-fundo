import { test } from 'node:test';
import assert from 'node:assert/strict';
import { amostra, posicoes, selecionar, validos, carteiraValida } from './app/dados.mjs';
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
     posicoesRestritas: 0, fonteUrl: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=123',
     posicoes: [p, {...p, ordem:2}] };
  assert.ok(carteiraValida(c));
  assert.equal(carteiraValida({...c, posicoes:[p,p]}),false);
  assert.equal(carteiraValida({...c, posicoes:[{...p, estadoDevedor:'CONFIRMADO'}]}),false);
  assert.equal(carteiraValida({...c, fonteUrl:'https://fnet.bmfbovespa.com.br.example/?id=123'}),false);
});
