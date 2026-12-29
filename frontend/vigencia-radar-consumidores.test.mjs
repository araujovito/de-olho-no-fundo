// Fixtures sintéticas; cobertura é documental, não estimativa de risco.
import test from 'node:test';
import assert from 'node:assert/strict';
import { validarRadar } from './app/componentes/papel/radar.mjs';
import { conferirEvento, validarEventos, textosDosEventos } from './app/componentes/papel/eventos.mjs';
import { amostraPecasPapel } from './scripts/amostras-fiis-papel-pecas.mjs';
import { amostraPecas2 } from './scripts/amostras-papel-pecas2.mjs';

test('radar rejeita ligação da fonte contestada e preserva valor documental sem evidência', () => {
  const d = structuredClone(amostraPecasPapel('/api/fundos/papel/KNCR11/radar-credito'));
  const p = d.posicoes.find(p => p.vinculo === 'CONFIRMADO_CODIGO_CHAVE' && !p.conciliacaoRevisada);
  d.lacunas.push('FONTE_TRIMESTRAL_CONTESTADA');
  assert.equal(validarRadar(d,'KNCR11').motivo,'ligada-fonte-contestada');
  d.posicoes = [{ ...p, vinculo: 'FONTE_CONTESTADA', evidencia: null, tipoInforme: null, conciliacaoRevisada: null }];
  d.cobertura = { posicoesCriCra: 1, posicoesLigadas: 0, valorCriCra: p.valorFii, valorLigado: 0, fracaoValorLigado: 0 };
  const r = validarRadar(d,'KNCR11');
  assert.equal(r.estado,'com-dados');
  assert.equal(r.ligadas.length,0);
  assert.equal(r.cobertura.valorCriCra,p.valorFii);
  assert.equal(r.lacunas.find(l=>l.codigo==='FONTE_TRIMESTRAL_CONTESTADA').reconhecida,true);
  d.posicoes[0].evidencia=p.evidencia;
  assert.equal(validarRadar(d,'KNCR11').estado,'invalido');
});

test('eventos não aceitam prova contestada como conferida nem associação a fundo', () => {
  const d = structuredClone(amostraPecas2('/api/fundos/papel/KNCR11/radar-credito/eventos'));
  const e=d.eventos[0].evento;
  e.identidadeContestada=true;
  assert.equal(conferirEvento(e),null);
  e.verificabilidade='FONTE_DIVERGENTE';
  const r=conferirEvento(e);
  assert.equal(r.motivoOculto,'identidade-contestada');
  assert.equal(r.declaracao,null);
  assert.equal(r.trecho,null);
  d.eventos=[d.eventos[0]];
  d.totalEventos=1;
  d.lacunas.push('EVENTO_COM_FONTE_IDENTIDADE_CONTESTADA');
  const v=validarEventos(d,'KNCR11');
  assert.equal(v.estado,'sem-eventos');
  assert.equal(v.descartados,1);
  assert.equal(v.lacunas.find(l=>l.codigo==='EVENTO_COM_FONTE_IDENTIDADE_CONTESTADA').reconhecida,true);
  d.eventos=[]; d.totalEventos=0; d.totalPaginas=0;
  assert.equal(textosDosEventos(validarEventos(d,'KNCR11')).carimbo,'Vínculos suspensos nesta consulta');
});
