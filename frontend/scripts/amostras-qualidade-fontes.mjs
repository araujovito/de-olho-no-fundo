// Dados inteiramente sintéticos, sem valores financeiros. Exercitam a
// precedência de estados e a relação entre competência e instante de coleta.
import { FUNDOS_PAPEL } from '../app/fundos-papel.mjs';
import { FONTES } from '../app/qualidade-fontes.mjs';

function recorte(chave, estado = 'NA_META', extras = {}) {
  const mensal = ['mensal', 'cri', 'cra'].includes(chave);
  const competenciaAlvo = mensal ? '2026-10' : '2026-09';
  return { fonte: FONTES[chave], estado, competenciaAlvo,
    dataReferencia: mensal ? '2026-10-31' : '2026-09-30',
    coletadoEm: '2026-12-28T12:30:45.123456Z',
    fonteContestada: false, defasado: false, ...extras };
}
export function amostraQualidadeFontes(modo = 'mista') {
  const fundos = FUNDOS_PAPEL.map(({ ticker }) => ({ ticker, mensal: recorte('mensal'),
    trimestral: recorte('trimestral'), resultadoTrimestral: recorte('resultadoTrimestral') }));
  const dados = { avaliadoEm: '2026-12-29', atrasoMensalMeses: 2, atrasoTrimestralMeses: 2,
    situacao: 'RECORTES_NA_META', coberturaIntegralNaoVerificada: true, fundos,
    cri: recorte('cri'), cra: recorte('cra'), coberturaEventos: 'NAO_MEDIDA', coberturaDividendosGerenciais: 'NAO_MEDIDA' };
  const ausente = { dataReferencia: null, coletadoEm: null, defasado: null };
  if (modo === 'vazia') {
    for (const f of fundos) for (const k of ['mensal', 'trimestral', 'resultadoTrimestral']) f[k] = recorte(k, 'SEM_DADOS', ausente);
    dados.cri = recorte('cri', 'SEM_DADOS', ausente);
    dados.cra = recorte('cra', 'SEM_DADOS', ausente);
    dados.situacao = 'SEM_DADOS';
  }
  if (modo === 'mista') {
    fundos[0].mensal = recorte('mensal', 'DEFASADO', { dataReferencia: '2026-08-31', defasado: true });
    fundos[0].trimestral = recorte('trimestral', 'SEM_POSICOES');
    fundos[0].resultadoTrimestral = recorte('resultadoTrimestral', 'SEM_DADOS', ausente);
    fundos[1].trimestral = recorte('trimestral', 'FONTE_CONTESTADA',
      { dataReferencia: '2026-06-30', defasado: true, fonteContestada: true });
    fundos[1].resultadoTrimestral = recorte('resultadoTrimestral', 'FONTE_CONTESTADA', { ...ausente, fonteContestada: true });
    dados.cri = recorte('cri', 'DATA_FUTURA', { dataReferencia: '2027-01-31' });
    dados.cra = recorte('cra', 'DEFASADO', { dataReferencia: '2026-09-30', defasado: true });
    dados.situacao = 'ATENCAO';
  }
  return dados;
}
