import { test } from 'node:test';
import assert from 'node:assert/strict';
import { amostra, posicoes, selecionar, validos, carteiraValida, adaptarCarteira, tipoDoAtivo } from './app/dados.mjs';
test('as duas posições VERT continuam distintas e ordenáveis', () => {
  const rows = selecionar(posicoes, '  vert ', 'menor');
  assert.deepEqual(rows.map(x => x.id), ['vert-2','vert-1']);
  assert.equal(Math.round(rows.reduce((s,x) => s + x.valor, 0) * 100), 392394095);
  assert.deepEqual(selecionar(posicoes, 'nenhum', 'maior'), []);
});
test('a busca olha emissor e tipo, não o aviso de devedor não confirmado', () => {
  // o campo devedor de toda posição é o aviso "Não confirmado nesta ficha": buscar "nao" ou "confirmado" não pode
  // devolver a carteira inteira. O tipo segue na busca (no modo amostra ele é CRA ou CPR)
  const linhas = [
    { id: 'a', nome: 'Securitizadora Árvore', tipo: 'CRA', devedor: 'Não confirmado nesta ficha', valor: 20 },
    { id: 'b', nome: 'Companhia VERT', tipo: 'CPR', devedor: 'Não confirmado nesta ficha', valor: 10 },
  ];
  assert.deepEqual(selecionar(linhas, '  arvore ', 'maior').map(x => x.id), ['a']);
  assert.deepEqual(selecionar(linhas, 'vert', 'maior').map(x => x.id), ['b']);
  assert.deepEqual(selecionar(linhas, 'CRA', 'maior').map(x => x.id), ['a']);
  assert.deepEqual(selecionar(linhas, 'nao', 'maior'), []);
  assert.deepEqual(selecionar(linhas, 'confirmado', 'maior'), []);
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

test('tipo do título vem da Tabela C pela API: nome, ou o código, ou nada; nunca deduzido', () => {
  assert.equal(tipoDoAtivo({ codigo: 36, nome: 'CRA' }), 'CRA');
  assert.equal(tipoDoAtivo({ codigo: 31, nome: 'CPR' }), 'CPR');
  assert.equal(tipoDoAtivo({ codigo: 5, nome: null }), 'código 5');
  assert.equal(tipoDoAtivo({ codigo: 5, nome: '' }), 'código 5');
  assert.equal(tipoDoAtivo(null), null);
  assert.equal(tipoDoAtivo(undefined), null);
  assert.equal(tipoDoAtivo({ codigo: '36', nome: 'CRA' }), null);
});

test('a carteira adaptada leva o tipo e a busca por "CRA" encontra os CRAs', () => {
  const doc = { id: 123, versao: 1, status: 'AC', competencia: '2026-09',
    fonteUrl: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=123', arquivoSha256: 'a'.repeat(64) };
  const p = { ordem: 1, bloco: 'TIT_AGRO_CRED_PRIV', natureza: 'ATIVO', diasConfidencialidade: 0,
    caminhoXml: 'LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]', valor: 50, vencimento: null, emissor: { nome: 'VERT' },
    tipoAtivo: { codigo: 36, nome: 'CRA' } };
  const resposta = { resumo: { documento: doc, patrimonioLiquido: 1000, temRestricoes: false },
    posicoes: [p, { ...p, ordem: 2, tipoAtivo: { codigo: 31, nome: 'CPR' } }, { ...p, ordem: 3, tipoAtivo: null }] };
  const dados = adaptarCarteira(resposta);
  assert.deepEqual(dados.posicoes.map(x => x.tipo), ['CRA', 'CPR', null]);
  const itens = dados.posicoes.map(x => ({ id: x.ordem, nome: x.emissorNome, tipo: x.tipo ?? 'Tipo não informado', valor: x.valor }));
  assert.deepEqual(selecionar(itens, 'CRA', 'maior').map(x => x.id), [1]);
  assert.deepEqual(selecionar(itens, 'cpr', 'maior').map(x => x.id), [2]);
});
