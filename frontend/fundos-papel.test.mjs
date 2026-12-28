import test from 'node:test';
import assert from 'node:assert/strict';
import { FUNDOS_PAPEL, catalogoPapel, fichaPapel, filtrarFundosPapel, resumoPosicoes, fonteCvm, filtrarPosicoesPapel } from './app/fundos-papel.mjs';
const url = 'https://dados.cvm.gov.br/dados/FII/informe.zip';
const sha = 'a'.repeat(64);
const m = { competencia: '2026-11-01', versao: 2, fonteUrl:url, arquivoSha256:sha, patrimonioLiquido:12e9 };
const t = { dataReferencia:'2026-09-30', versao:1, fonteUrl:url, arquivoSha256:sha, posicoes:2 };
const [f] = FUNDOS_PAPEL;
const rel = { ...f, nome:'Kinea Rendimentos', mensal:m, trimestral:t, ativos:[{ordem:1,tipo:'CRI/CRA',valor:100,codigoTitulo:'26A1234567'},{ordem:2,tipo:'CRI/CRA',valor:50,codigoTitulo:null}] };
test('catálogo: recusa fundo indevido e nunca usa números artificiais ou mistura identidade',()=>{
  const dados = FUNDOS_PAPEL.map(i=>({...i,mensal:null,trimestral:null}));
  assert.equal(catalogoPapel({modo:'api',dados}).modo,'api');
  const erro = catalogoPapel({modo:'api',dados:[...dados.slice(0,2),{...dados[2],cnpjClasse:f.cnpjClasse}]});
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
