import { test } from 'node:test';
import assert from 'node:assert/strict';
import { data, dossieValido, localizador, motivoDaCelula, periodo, regrasCitadas, seloDoEstado, valorFator }
  from './app/dossie.mjs';

const fonte = (documentoId, pagina = null) => ({ documentoId, pagina, noXml: null,
  url: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=' + documentoId + (pagina ? '#page=' + pagina : '') });
const minimo = () => ({ chave: 'dacalda', nome: 'Dacalda', aviso: 'Exposição não é impacto.',
  linhas: [{ ordem: 49, fonte: fonte(1385016, 11) }],
  eventos: [{ tipo: 'resgate_antecipado', dataBase: '2026-11-24', fonte: fonte(1390449), trecho: 'o Resgate Antecipado' }],
  fatores: [{ fator: 'acucar', estado: 'exposto', estadoRotulo: 'exposto', regra: 'S1', valores: [{ valor: 0.16 }] },
    { fator: 'soja', estado: 'nao_da_para_saber', estadoRotulo: 'não dá para saber', regra: 'G1', valores: [] }],
  documentosSemEvento: [], regras: [{ codigo: 'S1' }, { codigo: 'G1' }, { codigo: 'E1' }] });

test('dossiê mínimo passa; evento sem trecho, tipo fora da lista ou valor em célula não exposta não passam', () => {
  assert.ok(dossieValido(minimo()));
  for (const estragar of [
    d => { d.eventos[0].trecho = ''; },
    d => { d.eventos[0].tipo = 'impacto'; },
    d => { d.eventos[0].dataBase = '24/11/2026'; },
    d => { d.eventos[0].fonte.url = 'http://x'; },
    d => { d.linhas[0].fonte = null; },
    d => { d.fatores[1].valores = [{ valor: 1 }]; },
    d => { d.fatores[0].estado = 'impacto'; },
    d => { d.aviso = ''; },
    d => { delete d.regras; },
  ]) {
    const d = minimo();
    estragar(d);
    assert.equal(dossieValido(d), false, estragar.toString());
  }
  assert.equal(dossieValido(null), false);
});

test('datas, períodos e valores como a fonte publica, sem arredondar', () => {
  assert.equal(data('2026-11-24'), '24/11/2026');
  assert.equal(data(null), 'não informada');
  assert.equal(periodo({ periodo: '2026M11' }), '11/2026');
  assert.equal(periodo({ periodo: '2025/26' }), '2025/26');
  assert.equal(periodo({ referencia: '2026-11-01' }), '01/11/2026');
  assert.equal(valorFator({ valor: 1234.5678, unidade: '$/mt' }), '1.234,5678 $/mt');
  assert.equal(valorFator({ valor: 0.16 }), '0,16');
  assert.equal(valorFator({ valor: null, rotulo: 'El Niño' }), 'El Niño');
});

test('estado vira selo por textura; motivo junta o que falta; legenda só com as regras usadas', () => {
  assert.equal(seloDoEstado('exposto'), 'marca');
  assert.equal(seloDoEstado('nao_da_para_saber'), 'ausente');
  assert.equal(seloDoEstado('nao_exposto'), 'neutro');
  assert.equal(motivoDaCelula({ motivo: 'Cota de fundo.', falta: ['devedores finais'] }), 'Cota de fundo. Falta: devedores finais.');
  assert.equal(motivoDaCelula({ motivo: 'Falta: cultura.', falta: ['cultura'] }), 'Falta: cultura.');
  assert.equal(motivoDaCelula({ motivo: 'UF declarada: PR.', falta: [] }), 'UF declarada: PR.');
  assert.deepEqual(regrasCitadas(minimo()).map(r => r.codigo), ['S1', 'G1']);
  assert.equal(localizador(fonte(1385016, 11)), 'documento 1385016, p. 11');
  assert.equal(localizador({ documentoId: 1, noXml: 'LISTA_ATIV[14]' }), 'documento 1, LISTA_ATIV[14]');
});
