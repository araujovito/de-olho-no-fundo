import test from 'node:test';
import assert from 'node:assert/strict';
import { acervoRastreio, caminhoRastreio, selecionarRastreio, FONTES_RASTREIO } from './app/fundos-papel/rastreio.mjs';

test('link exige ticker e CNPJ da classe; outro fundo ou CNPJ não herda evidência', () => {
  assert.equal(caminhoRastreio('KNCR11','16706958000132'),'/fundos-papel/KNCR11/rastreio');
  assert.equal(caminhoRastreio('KNCR11','11222333000181'),null);
  assert.equal(caminhoRastreio('FICT11','16706958000132'),null);
  assert.equal(selecionarRastreio('MXRF11','26B4409996').estado,'fora-escopo');
});

test('código exato seleciona um único caso; vazio, repetido e nomes não herdam devedor', () => {
  assert.equal(selecionarRastreio('KNCR11').relato.codigo,'26B4409996');
  assert.equal(selecionarRastreio('KNCR11','26b4409996').relato.codigo,'26B4409996');
  for(const p of ['', ['26B4409996','19E0322333'], 'JHSF Malls', '__proto__'])
    assert.equal(selecionarRastreio('KNCR11',p).estado,'entrada-invalida');
  const desconhecido=selecionarRastreio('KNCR11','26B4409997');
  assert.equal(desconhecido.estado,'sem-registro');assert.equal(desconhecido.relato,null);
});

test('posição de junho em reais e setembro gerencial são observações independentes',()=>{
  const a=selecionarRastreio('KNCR11','26B4409996').relato;
  assert.equal(a.junho.data,'2026-06-30');assert.equal(a.junho.valor,425261000);
  assert.equal(a.setembro.periodo,'2026-09');assert.equal(a.setembro.valor,423800000);
  assert.equal(a.setembro.percentualCarteira,3.9);assert.equal(a.setembro.data,undefined);
  assert.equal(a.novembro.periodo,'2026-11');assert.equal(a.novembro.valor,417000000);assert.equal(a.novembro.percentualCarteira,3.3);
  assert.equal(a.valorAtual,undefined);assert.equal(a.percentualPL,undefined);
  assert.equal(a.instrumento.isin,'BRRBRACIR218');assert.equal(a.devedor.nome,'JHSF Malls S.A.');
  assert.notEqual(a.devedor.nome,a.junho.emissor);
  assert.match(a.devedor.fonte.url,/1329253#page=19$/);
});

test('emissor divergente conserva as duas declarações, sem transferência ou identidade atual presumida',()=>{
  const b=selecionarRastreio('KNCR11','19E0322333').relato;
  assert.equal(b.emissaoEstado,'sucessao-documentada-sem-data-exata');assert.equal(b.junho.emissor,'True Securitizadora S.A.');
  assert.equal(b.setembro.emissor,'Opea');assert.equal(b.instrumento.isin,null);
  assert.equal(b.emissorAtual,undefined);assert.equal(b.transferencia,undefined);
  assert.equal(b.sucessao.dataSucessao,null);assert.equal(b.sucessao.dataDocumento,'2026-11-25');
  assert.equal(b.sucessao.para,'Opea Securitizadora S.A.');assert.equal(b.sucessao.escopo,'Séries 181, 182 e 183 da 1ª emissão');
  assert.equal(b.junho.valor,323241000);assert.equal(b.setembro.valor,315500000);
  assert.equal(b.setembro.percentualCarteira,2.9);
  assert.equal(b.novembro.valor,310000000);assert.equal(b.novembro.percentualCarteira,2.4);
  assert.notEqual(b.codigo,selecionarRastreio('KNCR11').relato.codigo);
});

test('fontes primárias por página e registro, sem montante da emissão, evento ou agregação fabricados',()=>{
  for(const f of Object.values(FONTES_RASTREIO)) assert.equal(new URL(f.url).protocol,'https:');
  assert.match(FONTES_RASTREIO.saldoJunho.url,/1329253#page=15$/);
  assert.match(FONTES_RASTREIO.saldoSetembro.url,/1345792#page=7$/);
  assert.match(FONTES_RASTREIO.escopoSetembro.url,/1345792#page=1$/);
  assert.match(FONTES_RASTREIO.emissao584.url,/26B4409996$/);
  for(const r of acervoRastreio('KNCR11').relatos) {
    assert.equal(r.instrumento.valorEmissao,undefined);
    assert.equal(r.devedor.total,undefined);
  }
});

test('ata da 584 registra aprovação condicionada, não execução nem inadimplência; não herda evento para 181',()=>{
  const a=selecionarRastreio('KNCR11','26B4409996').relato;
  const b=selecionarRastreio('KNCR11','19E0322333').relato;
  assert.equal(a.evento.codigo,a.codigo);assert.equal(a.evento.data,'2026-11-25');
  assert.equal(a.evento.estado,'aprovacao-documentada-eficacia-nao-verificada');
  assert.match(a.evento.condicoes,/181, 182 e 183/);assert.match(a.evento.ressalva,/possível redução/);
  assert.equal(a.evento.implementado,undefined);assert.equal(a.evento.inadimplente,undefined);
  assert.equal(b.evento,undefined);assert.equal(b.sucessao.fonte,FONTES_RASTREIO.ata584);
});
