// Contrato integrado: mesma unidade monetária não torna as bases metodológicas de gestores comparáveis.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { BASES, validarDistribuicao } from './app/componentes/papel/distribuicao.mjs';
import { validarComparacaoDividendos } from './app/fundos-papel/comparar-alinhado.mjs';

const perfis = JSON.parse(readFileSync(new URL('../backend/src/main/resources/dividendos/multigestor-2026.json', import.meta.url)));
const competencia = '2026-09';
function daFonte(ticker) {
  const perfil = perfis[ticker];
  const d = perfil.meses.find(m => m.competencia === competencia);
  const publicado = { ...d, resultado: Number(d.resultado), distribuicao: Number(d.distribuicao) };
  const mes = { competencia, demonstrativoGestor: { publicado, cobertura: publicado.resultado / publicado.distribuicao,
    diferenca: publicado.resultado - publicado.distribuicao }, lacunas: ['SEM_CAIXA_OPERACIONAL_DFC'] };
  const validado = validarDistribuicao({ ticker, baseResultado: perfil.baseResultado, de: competencia, ate: competencia,
    meses: [mes], competenciasSemDados: [] }, ticker, 'api');
  assert.equal(validado.estado, 'com-dados');
  assert.ok(Number.isFinite(validado.meses[0].cobertura));
  return { ticker, baseResultado: perfil.baseResultado, mes };
}
test('bases metodológicas distintas PCIP/MCCI não são comparáveis apesar de ambas em reais e com cobertura válida', () => {
  const fundos = ['PCIP11', 'MCCI11'].map(daFonte);
  const [primeiro, segundo] = fundos;
  assert.notEqual(primeiro.baseResultado, segundo.baseResultado);
  assert.equal(BASES[primeiro.baseResultado].chave, BASES[segundo.baseResultado].chave);
  const dado = { competencia, situacao: 'COMPARAVEL', baseComum: primeiro.baseResultado, fundos };
  assert.deepEqual(validarComparacaoDividendos({ modo: 'api', dados: dado }, ['PCIP11', 'MCCI11'], competencia),
    { estado: 'invalido', motivo: 'comparavel-sem-numeros' });
  dado.situacao = 'BASES_INCOMPATIVEIS'; dado.baseComum = null;
  assert.equal(validarComparacaoDividendos({ modo: 'api', dados: dado }, ['PCIP11', 'MCCI11'], competencia).estado,
    'bases-incompativeis');
});
