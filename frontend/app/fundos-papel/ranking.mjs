// Ranking de composição e transparência: não mede risco, não identifica devedor e não consulta histórico.
import { fichaPapel, resumoPosicoes } from '../fundos-papel.mjs';
import { fonteContestada, metricasDoFundo } from '../papel-metricas.mjs';

export const INDICADORES = Object.freeze({
  fracaoCredito: '% da soma das posições em CRI/CRA',
  fracaoCreditoSemCodigo: '% do valor de CRI/CRA sem código informado',
  maiorPosicao: 'Maior posição (% da soma das posições)',
});
const LIMITE_FICHAS = 40;
const valido = d => typeof d === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(d)
  && Number.isFinite(Date.parse(d)) && new Date(d).toISOString().slice(0,10) === d;
const data = f => f.trimestral?.dataReferencia;
const semPosicoes = f => f.trimestral?.posicoes === 0
  || (Array.isArray(f.lacunas) && f.lacunas.includes('INFORME_TRIMESTRAL_SEM_POSICOES'));
const hashValido = h => typeof h === 'string' && /^[0-9a-f]{64}$/i.test(h);
// Soma de valores monetários em ponto flutuante: tolera um centavo ou erro acumulado de arredondamento IEEE 754.
const totalConfere = (a,b,n) => Number.isFinite(a) && Number.isFinite(b)
  && Math.abs(a-b) <= Math.max(0.01, Math.max(Math.abs(a),Math.abs(b))*Number.EPSILON*2*n);
export function recorteRanking(itens, params = {}) {
  const datas = [...new Set(itens.map(data).filter(valido))].sort().reverse();
  const solicitada = params.data;
  const invalida = solicitada !== undefined && !datas.includes(solicitada);
  const selecionada = datas.includes(solicitada) ? solicitada : datas[0] ?? null;
  const indicador = typeof params.indicador === 'string' && Object.hasOwn(INDICADORES, params.indicador)
    ? params.indicador : 'fracaoCredito';
  return { datas, selecionada, invalida, indicador };
}

export async function rankingCarteiras(itens, params, consultar) {
  const recorte = recorteRanking(itens, params);
  const { selecionada, indicador } = recorte;
  const fora = [], elegiveis = [], linhas = [];
  const excluir = (f, motivo) => fora.push({ ticker: f.ticker, data: valido(data(f)) ? data(f) : null, motivo });
  for (const f of itens) {
    if (fonteContestada(f, 'trimestral')) excluir(f, 'Fonte trimestral contestada');
    else if (!f.trimestral) excluir(f, 'Sem informe trimestral importado');
    else if (!valido(data(f))) excluir(f, 'Data-base não confirmada');
    else if (data(f) !== selecionada) excluir(f, 'Último informe de outra data-base');
    else if (semPosicoes(f))
      excluir(f, 'Informe sem posições: não prova carteira vazia');
    else elegiveis.push(f);
  }
  // A rota não consulta fichas parciais se o universo ultrapassar o limite.
  const limitado = elegiveis.length > LIMITE_FICHAS;
  if (limitado) for (const f of elegiveis) excluir(f, 'Consulta excede o limite de fichas; classificação suspensa');
  else for (let i = 0; i < elegiveis.length; i += 4) {
    await Promise.all(elegiveis.slice(i, i+4).map(async f => {
      const resposta = await consultar('/api/fundos/papel/' + f.ticker);
      const { modo, ficha } = fichaPapel(f.ticker, resposta);
      if (modo !== 'api') return excluir(f, 'Ficha indisponível ou inválida');
      if (fonteContestada(ficha, 'trimestral')) return excluir(f, 'Fonte trimestral contestada');
      const t = ficha.trimestral, origem = f.trimestral;
      if (ficha.cnpjClasse !== f.cnpjClasse || !t || data(ficha) !== selecionada
          || t.versao !== origem.versao || t.arquivoSha256 !== origem.arquivoSha256
          || t.fonteUrl !== origem.fonteUrl || t.posicoes !== origem.posicoes
          || !hashValido(t.conteudoSha256) || t.conteudoSha256 !== origem.conteudoSha256
          || !totalConfere(t.valorTotal, origem.valorTotal, t.posicoes))
        return excluir(f, 'Ficha e catálogo divergentes; tente novamente após atualização');
      if (!ficha.ativos.length || semPosicoes(ficha))
        return excluir(f, 'Informe sem posições: não prova carteira vazia');
      if (ficha.ativos.some(a => a.valor < 0)) return excluir(f, 'Posições com valores negativos: proporção não comparável');
      const totalPosicoes = ficha.ativos.reduce((s,a) => s + a.valor, 0);
      const totalCredito = resumoPosicoes(ficha.ativos).valorCredito;
      if (!totalConfere(totalPosicoes, t.valorTotal, t.posicoes) || !Number.isFinite(totalCredito))
        return excluir(f, 'Soma das posições diverge do total declarado');
      const m = metricasDoFundo(ficha).trimestral;
      const valor = m?.[indicador];
      if (!Number.isFinite(valor) || valor < 0 || valor > 1)
        return excluir(f, 'Indicador não calculável (denominador ausente ou zero)');
      linhas.push({ ticker: f.ticker, valor, informe: t, totalPosicoes, totalCredito });
    }));
  }
  linhas.sort((a,b) => b.valor - a.valor || a.ticker.localeCompare(b.ticker));
  fora.sort((a,b) => a.ticker.localeCompare(b.ticker));
  // Empates na precisão publicada recebem a mesma posição.
  let posicao = 0, anterior;
  const classificados = linhas.map((l,i) => {
    const publicado = Math.round(l.valor * 10000);
    if (i === 0 || publicado !== anterior) posicao = i+1;
    anterior = publicado;
    return { ...l, posicao };
  });
  return { ...recorte, linhas: classificados, fora, universo: itens.length, limitado };
}
