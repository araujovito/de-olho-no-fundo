import test from 'node:test';
import assert from 'node:assert/strict';
import { FUNDOS_PAPEL, catalogoPapel, fichaPapel, filtrarFundosPapel, resumoPosicoes, fonteCvm, filtrarPosicoesPapel } from './app/fundos-papel.mjs';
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

test('nove fundos completos, excluindo qualificados e alias; filtros não truncam a carteira',()=>{
  const dados = FUNDOS_PAPEL.map(i=>({...i,mensal:null,trimestral:null}));
  assert.equal(catalogoPapel({modo:'api',dados}).itens.length,9);
  assert.equal(catalogoPapel({modo:'api',dados:dados.slice(0,3)}).modo,'erro');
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
