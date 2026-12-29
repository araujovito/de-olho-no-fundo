// Contas das telas de FIIs de papel (catálogo, ficha e comparador). Tudo puro, para node:test.
// Regras:
// - nenhuma função cria dado: o que a fonte não informou volta null (a tela escreve "não divulgado"), nunca zero;
// - toda fração diz o denominador no nome: a soma das posições do informe trimestral, que não é o patrimônio líquido;
// - "concentração" aqui é por posição declarada (linha do informe), não por devedor: o informe não diz quem deve;
// - nada aqui depende do ticker: serve para qualquer fundo que a API passe a servir.
import { tipoCredito } from './fundos-papel.mjs';

const finito = v => typeof v === 'number' && Number.isFinite(v);
const positivo = v => finito(v) && v > 0;
/** a / b só quando os dois existem e b > 0; senão null. */
export const razao = (a, b) => (finito(a) && positivo(b) ? a / b : null);
const soma = (itens, de = x => x.valor) => itens.reduce((s, x) => s + de(x), 0);

/** Rótulo de leitura de um tipo de ativo do informe; tipo vazio fica dito como tal. */
export const rotuloTipo = tipo => (typeof tipo === 'string' && tipo.trim() ? tipo.trim() : 'Tipo não informado');

/**
 * Carteira por tipo de ativo: [{ tipo, valor, posicoes, fracao }], do maior para o menor valor (empate: nome).
 * fracao é sobre a soma das posições; null quando a soma não é positiva.
 */
export function composicaoPorTipo(ativos) {
  const total = soma(ativos);
  const grupos = new Map();
  for (const a of ativos) {
    const tipo = rotuloTipo(a.tipo);
    const g = grupos.get(tipo) ?? { tipo, valor: 0, posicoes: 0 };
    g.valor += a.valor; g.posicoes += 1;
    grupos.set(tipo, g);
  }
  return [...grupos.values()].map(g => ({ ...g, fracao: razao(g.valor, total) }))
    .sort((a, b) => b.valor - a.valor || a.tipo.localeCompare(b.tipo, 'pt-BR'));
}

/** As n maiores posições por valor (empate: ordem do informe), cada uma com a fração da soma das posições. */
export function maioresPosicoes(ativos, n = 10) {
  const total = soma(ativos);
  return [...ativos].sort((a, b) => b.valor - a.valor || a.ordem - b.ordem).slice(0, Math.max(0, n))
    .map(a => ({ ...a, fracao: razao(a.valor, total) }));
}

/**
 * Concentração por posição declarada: quanto da soma das posições está nas 1, 5 e 10 maiores linhas.
 * Uma faixa maior que o número de posições volta null (não há "10 maiores" numa carteira de 6 linhas).
 * { posicoes, total, faixas: [{ n, valor, fracao }] }
 */
export function concentracaoPorPosicao(ativos, faixas = [1, 5, 10]) {
  const ordenados = [...ativos].sort((a, b) => b.valor - a.valor || a.ordem - b.ordem);
  const total = soma(ativos);
  return { posicoes: ativos.length, total, faixas: faixas.map(n => {
    if (ordenados.length < n) return { n, valor: null, fracao: null };
    const valor = soma(ordenados.slice(0, n));
    return { n, valor, fracao: razao(valor, total) };
  }) };
}

/**
 * Vencimentos declarados, por ano: { comData, semData, anos: [{ ano, valor, posicoes, fracao }] }.
 * Só entram posições com data de vencimento no informe; as demais ficam contadas em semData (valor e posições),
 * porque muitos tipos de ativo não têm vencimento e a falta da data não é um vencimento desconhecido "no futuro".
 */
export function vencimentosPorAno(ativos) {
  const total = soma(ativos);
  const anos = new Map();
  const semData = { valor: 0, posicoes: 0 };
  for (const a of ativos) {
    const m = /^(\d{4})-\d{2}-\d{2}$/.exec(a.dataVencimento ?? '');
    if (!m) { semData.valor += a.valor; semData.posicoes += 1; continue; }
    const g = anos.get(m[1]) ?? { ano: m[1], valor: 0, posicoes: 0 };
    g.valor += a.valor; g.posicoes += 1;
    anos.set(m[1], g);
  }
  const lista = [...anos.values()].sort((a, b) => a.ano.localeCompare(b.ano)).map(g => ({ ...g, fracao: razao(g.valor, total) }));
  return { comData: { valor: soma(lista), posicoes: soma(lista, g => g.posicoes) },
    semData: { ...semData, fracao: razao(semData.valor, total) }, anos: lista };
}

// Sem alterações no acervo: um informe contestado continua consultável, mas não disputa métricas/rankings.
export const fonteContestada = (fundo, grupo) => fundo?.[grupo]?.fonteContestada === true
  || (Array.isArray(fundo?.lacunas) && fundo.lacunas.includes('FONTE_' + grupo.toUpperCase() + '_CONTESTADA'));

/**
 * Métricas padronizadas de um fundo, as mesmas para todos (catálogo, ficha e comparador). Cada grupo leva a sua data:
 * o informe mensal e o trimestral têm calendários independentes e não são alinhados à força.
 * `fundo` é um item do catálogo ou uma ficha; as métricas de carteira que dependem das posições só existem com a
 * ficha (ativos) e voltam null com o resumo.
 */
export function metricasDoFundo(fundo) {
  const m = fundo?.mensal ?? null, t = fundo?.trimestral ?? null;
  const ativos = Array.isArray(fundo?.ativos) && t ? fundo.ativos : null;
  const credito = ativos?.filter(a => tipoCredito(a.tipo)) ?? null;
  const semCodigo = credito?.filter(a => !a.codigoTitulo) ?? null;
  const conc = ativos?.length ? concentracaoPorPosicao(ativos) : null;
  const total = ativos ? soma(ativos) : null;
  const n = v => (finito(v) ? v : null);
  return {
    ticker: fundo?.ticker ?? null,
    nome: fundo?.nome ?? null,
    mensal: m && {
      competencia: m.competencia, versao: m.versao,
      patrimonioLiquido: n(m.patrimonioLiquido), valorAtivo: n(m.valorAtivo), numeroCotistas: n(m.numeroCotistas),
      valorPatrimonialCota: n(m.valorPatrimonialCota),
      // cálculos do site, não números do informe
      patrimonioPorCotista: razao(m.patrimonioLiquido, m.numeroCotistas),
      ativoSobrePatrimonio: razao(m.valorAtivo, m.patrimonioLiquido),
    },
    trimestral: t && {
      dataReferencia: t.dataReferencia, versao: t.versao,
      posicoes: n(t.posicoes), valorTotal: n(t.valorTotal),
      // só com as posições da ficha
      posicoesCredito: credito ? credito.length : null,
      fracaoCredito: credito && razao(soma(credito), total),
      fracaoCreditoSemCodigo: credito && semCodigo && (credito.length ? razao(soma(semCodigo), soma(credito)) : null),
      maiorPosicao: conc?.faixas.find(f => f.n === 1)?.fracao ?? null,
      cincoMaiores: conc?.faixas.find(f => f.n === 5)?.fracao ?? null,
      dezMaiores: conc?.faixas.find(f => f.n === 10)?.fracao ?? null,
    },
  };
}

/**
 * As datas de um grupo de fundos são as mesmas? Para o comparador dizer, por grupo de métricas, se a linha compara a
 * mesma competência. { mensal: { datas: [...distintas, da mais recente para a mais antiga], iguais, ausentes },
 * trimestral: {...} }; `iguais` é false quando falta o informe de algum fundo.
 */
export function competenciasDoGrupo(fundos) {
  const grupo = (de) => {
    const datas = fundos.map(de);
    const distintas = [...new Set(datas.filter(Boolean))].sort().reverse();
    const ausentes = datas.filter(d => !d).length;
    return { datas: distintas, ausentes, iguais: distintas.length === 1 && ausentes === 0 };
  };
  return { mensal: grupo(f => f?.mensal?.competencia ?? null), trimestral: grupo(f => f?.trimestral?.dataReferencia ?? null) };
}

/** Limite do comparador: até quatro fundos, lado a lado, ainda cabem na tela do celular em blocos. */
export const MAXIMO_COMPARADOS = 4;

/**
 * Seleção do comparador a partir da URL (?fundos=KNCR11,MXRF11 ou ?fundos=KNCR11&fundos=MXRF11): tickers bem formados,
 * presentes no catálogo, sem repetição, na ordem pedida, no máximo MAXIMO_COMPARADOS.
 * { escolhidos: [ticker], recusados: [texto pedido e não aceito], excedentes: [ticker válido além do limite] }
 */
export function selecaoDoComparador(parametro, catalogo) {
  const pedidos = (Array.isArray(parametro) ? parametro : [parametro]).filter(v => typeof v === 'string')
    .flatMap(v => v.split(',')).map(v => v.trim().toUpperCase()).filter(Boolean).slice(0, 40);
  const conhecidos = new Set(catalogo.map(f => f.ticker));
  const escolhidos = [], recusados = [], excedentes = [];
  for (const p of pedidos) {
    if (escolhidos.includes(p) || excedentes.includes(p) || recusados.includes(p)) continue;
    if (!conhecidos.has(p)) recusados.push(p.slice(0, 12));
    else if (escolhidos.length >= MAXIMO_COMPARADOS) excedentes.push(p);
    else escolhidos.push(p);
  }
  return { escolhidos, recusados, excedentes };
}

/** Endereço do comparador com esta seleção (ordem preservada). */
export const paginaComparador = (tickers = []) => '/fundos-papel/comparar' + (tickers.length ? '?fundos=' + tickers.join(',') : '');

/**
 * Catálogo: filtros e classificação da lista. `filtro`: 'todos' | 'com-carteira' | 'sem-carteira' | 'sem-mensal'.
 * `ordem`: 'ticker' | 'patrimonio' | 'cotistas' | 'posicoes' | 'recente'. Nas ordens por número, quem não tem o número
 * vai para o fim, na ordem do ticker: ausência não é zero e não disputa posição.
 */
export const FILTROS_CATALOGO = Object.freeze({ todos: 'Todos', 'com-carteira': 'Com carteira trimestral importada',
  'sem-carteira': 'Sem carteira trimestral importada', 'sem-mensal': 'Sem informe mensal importado' });
export const ORDENS_CATALOGO = Object.freeze({ ticker: 'Ticker (A a Z)', patrimonio: 'Maior patrimônio líquido',
  cotistas: 'Mais cotistas', posicoes: 'Mais posições declaradas', recente: 'Informe mensal mais recente' });
export function classificarCatalogo(itens, { filtro = 'todos', ordem = 'ticker' } = {}) {
  const passa = { todos: () => true, 'com-carteira': f => !!f.trimestral, 'sem-carteira': f => !f.trimestral,
    'sem-mensal': f => !f.mensal }[filtro] ?? (() => true);
  const chave = { patrimonio: f => fonteContestada(f, 'mensal') ? null : f.mensal?.patrimonioLiquido,
    cotistas: f => fonteContestada(f, 'mensal') ? null : f.mensal?.numeroCotistas,
    posicoes: f => fonteContestada(f, 'trimestral') ? null : f.trimestral?.posicoes,
    recente: f => (f.mensal?.competencia ? Date.parse(f.mensal.competencia) : null) }[ordem];
  const lista = itens.filter(passa).sort((a, b) => a.ticker.localeCompare(b.ticker));
  if (!chave) return lista;
  const com = lista.filter(f => finito(chave(f))), sem = lista.filter(f => !finito(chave(f)));
  return [...com.sort((a, b) => chave(b) - chave(a) || a.ticker.localeCompare(b.ticker)), ...sem];
}

/**
 * Série mensal de um fundo (endpoint ainda não existente; contrato proposto em docs/fundos-papel-experiencia.md).
 * Aceita só pontos com competência válida, sem repetição; devolve em ordem crescente. Qualquer outra coisa: null.
 */
export function historicoPapel(resposta, ticker) {
  if (resposta?.modo !== 'api') return null;
  const d = resposta.dados;
  if (!d || d.ticker !== ticker || !Array.isArray(d.pontos)) return null;
  const pontos = d.pontos.filter(p => p && /^\d{4}-\d{2}-\d{2}$/.test(p.competencia ?? '') && Number.isInteger(p.versao));
  if (pontos.length !== d.pontos.length || new Set(pontos.map(p => p.competencia)).size !== pontos.length) return null;
  return [...pontos].sort((a, b) => a.competencia.localeCompare(b.competencia));
}
