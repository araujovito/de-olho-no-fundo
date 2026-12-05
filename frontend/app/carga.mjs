// Carga da exposição por devedor e do que a narrativa precisa em volta dela, usada pela home e por /devedores.
// Só consulta a API e escolhe meses; nada é estimado. Cada resposta guarda o modo ('api', 'ausente', 'erro',
// 'sem-api') para a página mostrar o estado certo.
import { consultar } from './api.mjs';
import { escalaComum, sparklinesPorDevedor } from './graficos/index.mjs';
import { competenciaValida, exposicaoValida, ordenar } from './devedores.mjs';
import { trimestresDaSparkline, trimestresParaComparar } from './narrativa.mjs';

const exposicaoDe = async c => {
  const r = await consultar('/api/fundos/rura11/exposicao/' + c);
  return r.modo === 'api' && exposicaoValida(r.dados) ? r.dados : null;
};

/**
 * Relatório escolhido (ou o mais recente aceito) e o que a narrativa precisa em volta dele: o livro e o look-through
 * da CDA ligada, os dois últimos trimestres com CDA (o que mudou) e os fins de trimestre da sparkline.
 */
export async function carregarDevedores(pedida) {
  const relatorios = await consultar('/api/fundos/rura11/relatorios-gerenciais');
  if (relatorios.modo !== 'api') return { estado: relatorios.modo, meses: [] };
  const meses = (Array.isArray(relatorios.dados) ? relatorios.dados : [])
    .filter(r => r?.situacao === 'ACEITO' && competenciaValida(r.competencia))
    .sort((a, b) => b.competencia.localeCompare(a.competencia));
  const selecionada = meses.some(m => m.competencia === pedida) ? pedida : meses[0]?.competencia;
  if (!selecionada) return { estado: 'ausente', meses };
  const exposicao = await consultar('/api/fundos/rura11/exposicao/' + selecionada);
  if (exposicao.modo !== 'api') return { estado: exposicao.modo, meses, selecionada };
  if (!exposicaoValida(exposicao.dados)) return { estado: 'erro', meses, selecionada };
  const cda = exposicao.dados.ligacao?.competenciaCda;
  const comparar = trimestresParaComparar(meses, selecionada);
  const sparkMeses = trimestresDaSparkline(meses, selecionada);
  const outros = [...new Set([...sparkMeses, comparar?.antes, comparar?.depois].filter(m => m && m !== selecionada))];
  const [livro, lookthrough, ltDevedores, ...exposicoes] = await Promise.all([
    competenciaValida(cda) ? consultar('/api/fundos/rura11/divergencias/' + cda) : { modo: 'ausente' },
    competenciaValida(cda) ? consultar('/api/fundos/rura11/lookthrough/' + cda) : { modo: 'ausente' },
    competenciaValida(cda) ? consultar('/api/fundos/rura11/lookthrough/' + cda + '/devedores') : { modo: 'ausente' },
    ...outros.map(exposicaoDe)]);
  const porMes = new Map([[selecionada, exposicao.dados], ...outros.map((m, i) => [m, exposicoes[i]])]);
  return { estado: 'api', meses, selecionada, exposicao: exposicao.dados, livro, lookthrough, ltDevedores,
    comparar: comparar && { antes: porMes.get(comparar.antes), depois: porMes.get(comparar.depois) },
    spark: sparkMeses.map(m => porMes.get(m)).filter(Boolean) };
}

/** Sparklines da tabela: uma série por devedor, escala comum a todas as linhas mostradas. */
export function montarSparklines(exposicoes, exposicao) {
  if (!exposicao || exposicoes.length < 2) return null;
  const series = sparklinesPorDevedor(exposicoes);
  const meses = exposicoes.map(e => e.competencia).sort();
  const escala = escalaComum(ordenar(exposicao.devedores).map(d => series.get(d.chave)).filter(Boolean));
  return escala ? { meses, series, escala } : null;
}

