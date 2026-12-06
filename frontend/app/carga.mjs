// Carga da exposição por devedor e do que a narrativa precisa em volta dela (home, /devedores, /divergencias), do
// Informe Mensal (home, /historico) e da carteira da CDA (home, /carteira). Só consulta a API e escolhe meses; nada é estimado. Cada resposta guarda o modo ('api', 'ausente', 'erro',
// 'sem-api') para a página mostrar o estado certo.
import { consultar } from './api.mjs';
import { adaptarCarteira, amostra, validos } from './dados.mjs';
import { escalaComum, sparklinesPorDevedor } from './graficos/index.mjs';
import { competenciaValida, exposicaoValida, normalizarExposicao, ordenar } from './devedores.mjs';
import { trimestresDaSparkline, trimestresParaComparar } from './narrativa.mjs';

const exposicaoDe = async c => {
  const r = await consultar('/api/fundos/rura11/exposicao/' + c);
  return r.modo === 'api' && exposicaoValida(r.dados) ? normalizarExposicao(r.dados) : null;
};

/** Relatório aceito mais recente (ou o escolhido), sem carregar séries, divergências ou look-through. */
export async function carregarExposicao(pedida) {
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
  return { estado: 'api', meses, selecionada, exposicao: normalizarExposicao(exposicao.dados) };
}

/**
 * Relatório escolhido (ou o mais recente aceito) e o que a narrativa precisa em volta dele: o livro e o look-through
 * da CDA ligada, os dois últimos trimestres com CDA (o que mudou) e os fins de trimestre da sparkline.
 */
export async function carregarDevedores(pedida) {
  const base = await carregarExposicao(pedida);
  const { exposicao, meses, selecionada } = base;
  if (!exposicao) return base;
  const cda = exposicao.ligacao?.competenciaCda;
  const comparar = trimestresParaComparar(meses, selecionada);
  const sparkMeses = trimestresDaSparkline(meses, selecionada);
  const outros = [...new Set([...sparkMeses, comparar?.antes, comparar?.depois].filter(m => m && m !== selecionada))];
  const [livro, lookthrough, ltDevedores, ...exposicoes] = await Promise.all([
    competenciaValida(cda) ? consultar('/api/fundos/rura11/divergencias/' + cda) : { modo: 'ausente' },
    competenciaValida(cda) ? consultar('/api/fundos/rura11/lookthrough/' + cda) : { modo: 'ausente' },
    competenciaValida(cda) ? consultar('/api/fundos/rura11/lookthrough/' + cda + '/devedores') : { modo: 'ausente' },
    ...outros.map(exposicaoDe)]);
  const porMes = new Map([[selecionada, exposicao], ...outros.map((m, i) => [m, exposicoes[i]])]);
  return { ...base, livro, lookthrough, ltDevedores,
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


/** Informes mensais do RURA11, do mais recente ao mais antigo. Sem API, a amostra oficial rotulada como tal. */
export async function carregarInformes() {
  const base = process.env.FUNDO_API_URL;
  if (!base) return { series: amostra, modo: 'amostra' };
  try {
    const resposta = await fetch(new URL('/api/fundos/rura11/informes-mensais', base), { cache: 'no-store', signal: AbortSignal.timeout(2500) });
    if (!resposta.ok) throw new Error('Falha de consulta');
    const series = await resposta.json();
    if (!validos(series)) throw new Error('Resposta inválida');
    return { series: [...series].sort((a, b) => b.competencia.localeCompare(a.competencia)), modo: 'api' };
  } catch {
    return { series: [], modo: 'erro' };
  }
}

/** CDA vigente mais recente, só o recorte de crédito e sem posição com prazo de confidencialidade (adaptarCarteira). */
export async function carregarCarteira() {
  const base = process.env.FUNDO_API_URL;
  if (!base) return { modo: 'amostra' };
  try {
    const resposta = await fetch(new URL('/api/fundos/rura11/carteiras/atual', base),
      { cache: 'no-store', signal: AbortSignal.timeout(2500) });
    if (resposta.status === 404) return { modo: 'sem-cda' };
    if (!resposta.ok) throw new Error('Carteira indisponível');
    const dados = adaptarCarteira(await resposta.json());
    if (!dados) throw new Error('Carteira inválida');
    return { modo: 'api', dados };
  } catch {
    return { modo: 'erro' };
  }
}

/** Parâmetro de busca como texto curto, ou o padrão (searchParams pode trazer lista ou nada). */
export function parametro(valor, padrao = '', limite = 64) {
  return typeof valor === 'string' ? valor.slice(0, limite) : padrao;
}
