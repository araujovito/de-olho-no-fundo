import test from 'node:test';
import assert from 'node:assert/strict';
import { FUNDOS_PAPEL, tickerDaRota, fichaExiste, catalogoPapel, fichaPapel, filtrarFundosPapel, resumoPosicoes, fonteCvm, filtrarPosicoesPapel } from './app/fundos-papel.mjs';
const url = 'https://dados.cvm.gov.br/dados/FII/informe.zip';
const sha = 'a'.repeat(64);
const m = { competencia: '2026-11-01', versao: 2, fonteUrl:url, arquivoSha256:sha, patrimonioLiquido:12e9 };
const t = { dataReferencia:'2026-09-30', versao:1, fonteUrl:url, arquivoSha256:sha, posicoes:2 };
const f = FUNDOS_PAPEL.find(i => i.ticker === 'KNCR11');
const rel = { ...f, nome:'Kinea Rendimentos', mensal:m, trimestral:t, ativos:[{ordem:1,tipo:'CRI/CRA',valor:100,codigoTitulo:'26A1234567'},{ordem:2,tipo:'CRI/CRA',valor:50,codigoTitulo:null}] };
test('catálogo: recusa fundo indevido e nunca usa números artificiais ou mistura identidade',()=>{
  const dados = FUNDOS_PAPEL.map(i=>({...i,mensal:null,trimestral:null}));
  assert.equal(catalogoPapel({modo:'api',dados}).modo,'api');
  const erro = catalogoPapel({modo:'api',dados:dados.map(i => i.ticker === "PCIP11" ? {...i,cnpjClasse:f.cnpjClasse} : i)});
  assert.equal(erro.modo,'erro'); assert.equal(erro.itens[0].mensal,undefined);
  assert.equal(catalogoPapel({modo:'sem-api'}).modo,'sem-api');
});
test('ficha: não troca a competência, não substitui ausência por zero; rejeita parcial incoerente',()=>{
  const validado=fichaPapel(f.ticker,{modo:'api',dados:rel});
  assert.equal(validado.ficha.mensal.competencia,'2026-11-01'); assert.equal(validado.ficha.trimestral.dataReferencia,'2026-09-30');
  assert.equal(fichaPapel(f.ticker,{modo:'api',dados:{...rel,ativos:rel.ativos.slice(0,1)}}).modo,'erro');
  assert.equal(fichaPapel('RURA11',{modo:'api',dados:rel}).modo,'ausente');
  assert.equal(fichaPapel(f.ticker,{modo:'api',dados:{...rel,mensal:null,trimestral:null,ativos:[]}}).ficha.mensal,null);
});
test('resumo mantém valor sem código no total da carteira de crédito; filtra por ticker ou nome',()=>{
  assert.deepEqual(resumoPosicoes(rel.ativos),{credito:2,semCodigo:1,valorCredito:150,valorSemCodigo:50});
  assert.deepEqual(filtrarFundosPapel([rel],'rendimentos'),[rel]);
  assert.deepEqual(filtrarFundosPapel([rel],'KNIP11'),[]);
  assert.equal(fonteCvm('https://dados.cvm.gov.br.evil.example/x'),null);
  assert.equal(fonteCvm(url),url);
});

test('filtros de títulos não confundem emissor com devedor e preservam carteira completa',()=>{
  const a = [...rel.ativos, {ordem:3,tipo:'FII',valor:999,nomeAtivo:'Investido',emissor:'Fundo de teste'}];
  const copia = a.map(x=>x.ordem);
  assert.deepEqual(filtrarPosicoesPapel(a,{recorte:'sem-codigo'}).map(x=>x.ordem),[2]);
  assert.deepEqual(filtrarPosicoesPapel(a,{recorte:'credito',ordem:'valor'}).map(x=>x.ordem),[1,2]);
  assert.deepEqual(filtrarPosicoesPapel(a,{busca:'INVESTIDO'}).map(x=>x.ordem),[3]);
  assert.deepEqual(filtrarPosicoesPapel(a,{busca:'INEXISTENTE'}),[]);
  assert.deepEqual(filtrarPosicoesPapel(a,{ordem:'valor'}).map(x=>x.ordem),[3,1,2]);
  assert.deepEqual(a.map(x=>x.ordem),copia);
  assert.equal(resumoPosicoes(a).valorCredito,150);
});

test('catálogo sem lista fixa: fundo novo servido pela API entra; identidade trocada ou repetida derruba tudo',()=>{
  const novo = { ticker:'FICT11', cnpjClasse:'11222333000181', nome:'Fundo novo', mensal:m, trimestral:null };
  const dados = [...FUNDOS_PAPEL.map(i=>({...i,mensal:null,trimestral:null})), novo];
  const c = catalogoPapel({modo:'api',dados});
  assert.equal(c.modo,'api');
  assert.deepEqual(c.itens.map(i=>i.ticker),['FICT11',...FUNDOS_PAPEL.map(i=>i.ticker)]);
  assert.equal(catalogoPapel({modo:'api',dados:[]}).itens.length,0);
  // ticker novo com o CNPJ de um fundo conferido, ticker conferido com outro CNPJ, CNPJ com dígito errado, ticker malformado, fonte fora da CVM
  for (const ruim of [{...novo,cnpjClasse:f.cnpjClasse},{...novo,ticker:f.ticker},{...novo,cnpjClasse:'11222333000182'},
    {...novo,ticker:'fict11'},{...novo,ticker:'FICT'},{...novo,mensal:{...m,fonteUrl:'https://exemplo.com/x.zip'}}])
    assert.equal(catalogoPapel({modo:'api',dados:[ruim]}).modo,'erro',JSON.stringify(ruim));
  assert.equal(catalogoPapel({modo:'api',dados:[novo,novo]}).modo,'erro');
  // sem API, o cadastro conferido aparece sem números
  assert.deepEqual(catalogoPapel({modo:'erro'}).itens,FUNDOS_PAPEL);
});
test('ficha de fundo fora do cadastro: só existe se a API confirmar a identidade pedida',()=>{
  const novo = { ticker:'FICT11', cnpjClasse:'11222333000181', nome:'Fundo novo', mensal:m, trimestral:null, ativos:[] };
  assert.equal(tickerDaRota('fict11'),'FICT11'); assert.equal(tickerDaRota('../x'),null); assert.equal(tickerDaRota(undefined),null);
  const ok = fichaPapel('FICT11',{modo:'api',dados:novo});
  assert.equal(ok.modo,'api'); assert.ok(fichaExiste(ok));
  for (const r of [{modo:'ausente'},{modo:'erro'},{modo:'sem-api'},{modo:'api',dados:{...novo,ticker:'OUTR11'}},{modo:'api',dados:rel}])
    assert.equal(fichaExiste(fichaPapel('FICT11',r)),false,JSON.stringify(r.modo));
  // fundo conferido continua com página (sem números) quando a API falha, e não aceita ficha de outro fundo
  for (const r of [{modo:'ausente'},{modo:'erro'},{modo:'api',dados:novo}]) {
    const x = fichaPapel(f.ticker,r);
    assert.ok(fichaExiste(x)); assert.notEqual(x.modo,'api'); assert.equal(x.ficha.mensal,undefined);
  }
  // posições incoerentes: a página existe, mas sem nenhum número da resposta
  const parcial = fichaPapel('FICT11',{modo:'api',dados:{...novo,trimestral:t,ativos:[]}});
  assert.equal(parcial.modo,'erro'); assert.deepEqual(parcial.ficha,{ticker:'FICT11',cnpjClasse:'11222333000181'});
});

test('nove fundos completos, excluindo qualificados e alias; filtros não truncam a carteira',()=>{
  const dados = FUNDOS_PAPEL.map(i=>({...i,mensal:null,trimestral:null}));
  assert.equal(catalogoPapel({modo:'api',dados}).itens.length,9);
  // a lista é a que a API serve: parte do cadastro é aceita como veio, mas fundo fora do escopo derruba a resposta
  assert.deepEqual(catalogoPapel({modo:'api',dados:dados.slice(0,3)}).itens.map(i=>i.ticker),['HCTR11','IRIM11','KNCR11']);
  for (const ticker of ['CVBI11','KNIP11','KNHY11','RURA11'])
    assert.equal(catalogoPapel({modo:'api',dados:[...dados,{ticker,cnpjClasse:'11222333000181',mensal:null,trimestral:null}]}).modo,'erro',ticker);
  assert.equal(filtrarFundosPapel(dados,'').length,9);
  assert.equal(filtrarFundosPapel(dados,'PCIP11').length,1);
  for (const ticker of ['CVBI11','KNIP11','KNHY11','RURA11']) assert.equal(fichaPapel(ticker,{modo:'api'}).modo,'ausente');
  const ativos = Array.from({length:301},(_,i)=>({ordem:i+1,tipo:'CRI/CRA',valor:i+1,codigoTitulo:'COD'+(i+1)}));
  assert.equal(filtrarPosicoesPapel(ativos).length,301);
  assert.deepEqual(filtrarPosicoesPapel(ativos,{busca:'COD301'}).map(a=>a.ordem),[301]);
});

test('ficha mantém texto decimal exato declarado, sem depender da precisão Number',()=>{
  const f = FUNDOS_PAPEL.find(i => i.ticker === 'HCTR11');
  const dados = {...f,mensal:{...m,cotasEmitidas:22084202.904,cotasEmitidasTexto:'22084202.904'},trimestral:null,ativos:[]};
  assert.equal(fichaPapel(f.ticker,{modo:'api',dados}).ficha.mensal.cotasEmitidasTexto,'22084202.904');
  dados.mensal.cotasEmitidas = Number('999999999999999999.123456789');
  dados.mensal.cotasEmitidasTexto = '999999999999999999.123456789';
  assert.equal(fichaPapel(f.ticker,{modo:'api',dados}).ficha.mensal.cotasEmitidasTexto,'999999999999999999.123456789');
});
