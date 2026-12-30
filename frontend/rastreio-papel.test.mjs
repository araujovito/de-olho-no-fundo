import test from 'node:test';
import assert from 'node:assert/strict';
import dados from './app/dados/evidencias-credito.v1.json' with {type:'json'};
import { validarAcervo, criarRepositorioEvidencias } from './app/fundos-papel/acervo-evidencias.mjs';
import { acervoRastreio, caminhoRastreio, selecionarRastreio, respostaEvidencias, repositorioEvidencias } from './app/fundos-papel/rastreio.mjs';
const a=()=>selecionarRastreio('KNCR11','26B4409996').corpo;
const b=()=>selecionarRastreio('KNCR11','19E0322333').corpo;
const novo=()=>structuredClone(dados);
const req=url=>new Request('http://localhost'+url);
test('contrato editorial versionado; identidade precisa incluir ticker e CNPJ',()=>{
  const r=acervoRastreio('KNCR11');
  assert.equal(r.status,200);assert.equal(r.corpo.versaoContrato,1);assert.equal(r.corpo.origem,'EDITORIAL_MANUAL');
  assert.equal(r.corpo.relatos.length,2);assert.equal(r.corpo.relatos[0].observacoes,undefined);
  assert.equal(caminhoRastreio('KNCR11','16706958000132'),'/fundos-papel/KNCR11/rastreio');
  assert.equal(caminhoRastreio('KNCR11','11222333000181'),null);
  assert.equal(caminhoRastreio('KNCR11',undefined),null);
  assert.equal(selecionarRastreio('MXRF11','26B4409996').status,404);
  assert.equal(repositorioEvidencias.consulta('KNCR11','26B4409996','11222333000181').status,404);
});
test('seleção por código exato; nomes, repetições e código parecido não herdam dados',()=>{
  assert.equal(selecionarRastreio('KNCR11').corpo.relato.codigo,'26B4409996');
  assert.equal(selecionarRastreio('KNCR11','26b4409996').corpo.relato.codigo,'26B4409996');
  for(const p of ['', ['26B4409996','19E0322333'], 'JHSF Malls', '__proto__'])
    assert.equal(selecionarRastreio('KNCR11',p).status,400);
  const r=selecionarRastreio('KNCR11','26B4409997');
  assert.equal(r.status,404);assert.equal(r.corpo.estado,'sem-registro');assert.equal(r.corpo.relato,undefined);
});
test('unidade original, datas e denominador distintos; sem posição atual ou percentual PL',()=>{
  const r=a(),l=r.relato,[jun,set,nov]=l.observacoes;
  assert.deepEqual([jun.dataReferencia,jun.unidade,jun.valor],['2026-06-30','BRL_MIL',425261]);
  assert.deepEqual([set.periodo,set.unidade,set.valor,set.percentual,set.denominador],['2026-09','BRL_MILHOES',423.8,3.9,'CARTEIRA_CONFORME_GESTOR']);
  assert.equal(set.dataReferencia,undefined);assert.match(r.fontes[set.fonteRessalva].url,/1345792#page=1$/);
  assert.deepEqual([nov.periodo,nov.valor,nov.percentual],['2026-11',417,3.3]);
  assert.equal(l.valorAtual,undefined);assert.equal(l.percentualPL,undefined);
  assert.equal(l.instrumento.isin,'BRRBRACIR218');assert.equal(l.devedor.nome,'JHSF Malls S.A.');assert.equal(l.devedor.nota,1);assert.equal(jun.linha,1);
  assert.notEqual(l.devedor.nome,jun.emissor);assert.match(r.fontes[l.devedor.fonte].url,/1329253#page=19$/);
});
test('sucessão histórica não transfere evento nem afirma data ou emissor atuais',()=>{
  const r=b(),l=r.relato;
  assert.equal(l.emissaoEstado,'sucessao-documentada-sem-data-exata');assert.equal(l.observacoes[0].emissor,'True Securitizadora S.A.');
  assert.equal(l.observacoes[1].emissor,'Opea');assert.equal(l.instrumento.isin,null);assert.equal(l.devedor.nota,2);
  assert.equal(l.sucessao.dataSucessao,null);assert.equal(l.sucessao.dataDocumento,'2026-11-25');
  assert.equal(l.sucessao.para,'Opea Securitizadora S.A.');assert.equal(l.sucessao.escopo,'Séries 181, 182 e 183 da 1ª emissão');
  assert.deepEqual(l.observacoes.map(o=>o.valor),[323241,315.5,310]);
  assert.equal(l.eventos.estado,'nao-verificado');assert.deepEqual(l.eventos.registros,[]);
  assert.equal(l.eventos.referenciaRelacionada.codigo,'26B4409996');
  assert.equal(l.emissorAtual,undefined);assert.equal(l.devedor.total,undefined);
});
test('ata e código próprio, condições, data e fonte hash; sem efeito presumido',()=>{
  const r=a(),l=r.relato,e=l.eventos.registros[0];
  assert.equal(l.eventos.estado,'documentado');assert.equal(e.codigo,l.codigo);assert.equal(e.data,'2026-11-25');
  assert.equal(e.estado,'aprovacao-documentada-eficacia-nao-verificada');assert.match(e.condicoes,/181, 182 e 183/);
  assert.match(e.ressalva,/possível redução/);assert.match(r.fontes[e.fonte].sha256,/^[a-f0-9]{64}$/);
  assert.equal(e.implementado,undefined);assert.equal(e.inadimplente,undefined);
});
test('acervo inválido é atomicamente indisponível, inclusive registros intactos',()=>{
  const corruptores=[
    x=>x.versaoContrato=2,
    x=>x.versaoAcervo='2026-12-30X1',
    x=>x.fundos[0].cnpjClasse='11222333000181',
    x=>x.fundos[0].relatos.push(x.fundos[0].relatos[0]),
    x=>x.fontes.saldoJunho.url='http://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1329253#page=15',
    x=>x.fontes.saldoJunho.url='https://fnet.bmfbovespa.com.br.evil.test/fnet/publico/exibirDocumento?id=1329253#page=15',
    x=>x.fontes.saldoJunho.url='https://usuario@fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1329253#page=15',
    x=>x.fontes.saldoJunho.url='https://fnet.bmfbovespa.com.br/outro?id=1329253#page=15',
    x=>x.fontes.ata584.sha256='x',
    x=>x.fontes.ata584.codigo='19E0322333',
    x=>x.fontes.saldoJunho.dataReferencia='2026-02-31',
    x=>x.fontes.saldoSetembro.cnpjClasse='35864448000138',
    x=>x.fundos[0].relatos[0].observacoes[1].periodo='2026-11',
    x=>x.fundos[0].relatos[0].observacoes[0].dataReferencia='2026-06-29',
    x=>x.fundos[0].relatos[0].observacoes[0].unidade='BRL',
    x=>x.fundos[0].relatos[0].observacoes[1].denominador='PATRIMONIO_LIQUIDO',
    x=>x.fundos[0].relatos[0].observacoes[1].percentual=101,
    x=>x.fundos[0].relatos[0].observacoes[0].valor=-1,
    x=>x.fundos[0].relatos[0].observacoes[1].valor=NaN,
    x=>x.fundos[0].relatos[0].observacoes[0].fonte='fantasma',
    x=>x.fundos[0].relatos[0].observacoes.push(x.fundos[0].relatos[0].observacoes[0]),
    x=>x.fundos[0].relatos[0].devedor.fonte='saldoJunho',
    x=>x.fundos[0].relatos[0].observacoes[0].linha=2,
    x=>x.fundos[0].relatos[0].instrumento.nota=2,
    x=>x.fundos[0].relatos[0].devedor.nota=2,
    x=>x.fontes.saldoJunho.localizadores['26B4409996']=2,
    x=>x.fundos[0].relatos[0].eventos.registros[0].codigo='19E0322333',
    x=>x.fundos[0].relatos[0].eventos.registros[0].data='2026-11-24',
    x=>x.fundos[0].relatos[0].eventos.registros[0].estado='eficacia-confirmada',
    x=>x.fundos[0].relatos[0].eventos.registros[0].condicoes='',
    x=>x.fundos[0].relatos[0].eventos.registros[0].implementado=true,
    x=>x.fundos[0].relatos[1].eventos.estado='documentado',
    x=>x.fundos[0].relatos[1].sucessao.dataSucessao='2026-09-30',
    x=>x.fundos[0].relatos[1].eventos.referenciaRelacionada.codigo='26B4409997',
  ];
  for(const corromper of corruptores){
    const d=novo();corromper(d);assert.throws(()=>validarAcervo(d));
    const repo=criarRepositorioEvidencias(d);
    for(const codigo of [undefined,'19E0322333','26B4409996','26B4409997']){
      const r=repo.consulta('KNCR11',codigo);
      assert.deepEqual(r,{status:503,corpo:{estado:'indisponivel'}});
    }
  }
});
test('validação cria registro imutável e não consome alteração de chamador',()=>{
  const d=novo(),repo=criarRepositorioEvidencias(d);
  d.fundos[0].relatos[0].rotulo='MUTADO';
  const l=repo.consulta('KNCR11','26B4409996').corpo.relato;
  assert.equal(l.rotulo,'JHSF Malls II');assert.throws(()=>l.rotulo='MUTADO');
});
test('resposta HTTP distinta para documentado, ausência, entrada inválida e corrupção; no-store',async()=>{
  const ok=respostaEvidencias(req('/api'), 'KNCR11','26B4409996');
  assert.equal(ok.status,200);assert.equal(ok.headers.get('cache-control'),'no-store');assert.deepEqual(await ok.json(),a());
  for(const [r,status,estado] of [
    [respostaEvidencias(req('/api'),'KNCR11','26B4409997'),404,'sem-registro'],
    [respostaEvidencias(req('/api?cnpjClasse=11222333000181'),'KNCR11','26B4409996'),404,'fora-escopo'],
    [respostaEvidencias(req('/api?cnpjClasse=x&cnpjClasse=y'),'KNCR11'),400,'entrada-invalida'],
    [respostaEvidencias(req('/api?extra=1'),'KNCR11'),400,'entrada-invalida'],
    [respostaEvidencias(req('/api'),'KNCR11','26B4409996',criarRepositorioEvidencias(null)),503,'indisponivel'],
  ]) {
    assert.equal(r.status,status);assert.equal((await r.json()).estado,estado);assert.equal(r.headers.get('cache-control'),'no-store');
  }
});
