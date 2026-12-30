import assert from 'node:assert/strict';
import {test} from 'node:test';
import {cnpjValido} from './app/minha-lista.mjs';
import dados from './app/dados/raio-x-credito.v2.json' with {type:'json'};
import {criarRaioX,raioX,respostaRaioX,urlDocumento} from './app/fundos-papel/raio-x.mjs';
test('mesmo código, valores e origem separados por fundo',()=>{
 const r=raioX.consulta('23H1250138');assert.equal(r.status,200);
 assert.deepEqual(r.corpo.posicoes.map(p=>[p.ticker,p.observacoes[0].valor,p.observacoes[1].valor,p.observacoes[1].percentual]),[['KNCR11',142780,142.8,1.1],['KNSC11',6934,6.9,.3]]);
 assert.equal(r.corpo.posicoes[0].devedor.estado,'nao-verificado');
 assert.equal(urlDocumento(r.corpo.posicoes[1].observacoes[0].fonte),'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1329256#page=22');
 assert.equal(raioX.consulta('26E4046156').corpo.posicoes[0].observacoes[1].rotulo,'TRX - O Parque');
 assert.equal(raioX.consulta('26E4046156').corpo.posicoes[0].devedor.estado,'devedor-documentado');
 assert.equal(raioX.consulta('19E0311712').corpo.posicoes[0].devedor.estado,'identificacao-gerencial');
 assert.equal(raioX.consulta('19E0311712').corpo.posicoes[0].observacoes[0].valor,25922);
 assert.equal(raioX.consulta('19E0322333').status,404);
 assert.equal(raioX.consulta(['23H1250138']).status,400);
 assert.equal(raioX.consulta('23h1250138').status,400);
});
for(const [nome,mutar] of [
 ['fundo trocado',d=>d.posicoes[0].cnpjClasse=d.posicoes[1].cnpjClasse],
 ['fonte de outro fundo',d=>d.posicoes[0].observacoes[0].fonte=d.posicoes[1].observacoes[0].fonte],
 ['código de outro título',d=>d.posicoes[0].observacoes[0].fonte.codigo='23H1250138'],
 ['fundo duplicado',d=>d.posicoes.push(d.posicoes[0])],
 ['identidade conflitante',d=>d.posicoes[2].instrumento.emissao='outra emissão'],
 ['devedor inventado',d=>d.posicoes[1].devedor.nome='OPQ'],
 ['prova de devedor ausente',d=>d.posicoes[0].devedor.estado='devedor-documentado'],
 ['valor inválido',d=>d.posicoes[0].observacoes[0].valor=-1],
 ['percentual PL',d=>d.posicoes[0].observacoes[1].denominador='PL'],
 ['código inexistente',d=>d.posicoes[0].instrumento.fonte.codigo='26E4046156'],
 ['fundo excluído',d=>d.posicoes[0].ticker='KNIP11'],
 ['data impossível',d=>d.posicoes[0].instrumento.emitidoEm='2019-02-31'],
 ['período duplicado',d=>d.posicoes[0].observacoes.push(d.posicoes[0].observacoes[0])],
 ['versão inválida',d=>d.versaoContrato=3],
 ['fonte não identificada',d=>d.posicoes[0].observacoes[0].fonte.documento=0],
 ['nota divergente',d=>d.posicoes[0].instrumento.fonte.localizador=1],
])test('acervo inteiro suspenso: '+nome,()=>{const d=structuredClone(dados);mutar(d);const r=criarRaioX(d).consulta('23H1250138');assert.deepEqual(r,{status:503,corpo:{estado:'indisponivel'}})});
test('HTTP recusa troca de identidade e não permite cache',()=>{const r=respostaRaioX(new Request('http://localhost/api/raio-x-credito/23H1250138?cnpjClasse=16706958000132'),'23H1250138');assert.equal(r.status,400);assert.equal(r.headers.get('cache-control'),'no-store')});

test('filtro exato por classe não mistura posições',()=>{const r=raioX.consulta('23H1250138','KNSC11','35864448000138');assert.equal(r.status,200);assert.equal(r.corpo.posicoes.length,1);assert.equal(r.corpo.posicoes[0].observacoes[0].valor,6934);assert.equal(raioX.consulta('23H1250138','KNSC11','16706958000132').status,404);assert.equal(raioX.consulta('26E4046156','KNSC11').status,404)});

test('classe KNIP11 não é aceita mesmo com CNPJ formalmente válido e fontes espelhadas',()=>{
 const d=structuredClone(dados),p=d.posicoes[0];
 const id='11222333000181';assert.equal(cnpjValido(id),true);
 p.ticker='KNIP11';p.cnpjClasse=id;
 for(const f of [p.instrumento.fonte,...p.observacoes.map(o=>o.fonte)]){f.ticker=p.ticker;f.cnpjClasse=id;}
 assert.equal(criarRaioX(d).consulta('19E0311712').status,503);
});
test('estado jurídico não reconhecido suspende o acervo inteiro',()=>{
 const d=structuredClone(dados);d.posicoes[1].devedor.estado='possivelmente-confirmado';
 assert.deepEqual(criarRaioX(d).consulta('23H1250138'),{status:503,corpo:{estado:'indisponivel'}});
});
