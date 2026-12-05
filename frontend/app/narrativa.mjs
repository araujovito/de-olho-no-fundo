// Contas da narrativa da home (docs/design/briefing.md, "Páginas"): que meses consultar e o número-resposta de cada
// pergunta. Só escolhe, soma o que a API já deu e conta; nenhum valor novo é estimado. Sem dado, devolve null e a
// página mostra o estado neutro, nunca um zero.
import { competenciaValida, ordenar } from './devedores.mjs';

const aceitos = relatorios => (Array.isArray(relatorios) ? relatorios : [])
  .filter(r => r?.situacao === 'ACEITO' && competenciaValida(r.competencia));

/** Competências de relatório aceito que têm CDA no mesmo mês, da mais antiga para a mais recente. */
export function mesesComCda(relatorios) {
  return [...new Set(aceitos(relatorios).filter(r => r.temCda).map(r => r.competencia))].sort();
}

/**
 * Os dois últimos trimestres com CDA até a competência mostrada (inclusive), para o "O que mudou". Menos de dois →
 * null: não há o que comparar.
 */
export function trimestresParaComparar(relatorios, ate) {
  const meses = mesesComCda(relatorios).filter(m => !ate || m <= ate);
  return meses.length >= 2 ? { antes: meses.at(-2), depois: meses.at(-1) } : null;
}

/**
 * Fins de trimestre (03, 06, 09, 12) com relatório aceito até a competência mostrada, os `n` mais recentes, em
 * ordem: os pontos da sparkline de %PL na tabela de devedores. Um trimestre sem relatório aceito não entra na lista;
 * um devedor ausente de um relatório que entrou fica sem ponto (null), e a linha quebra.
 */
export function trimestresDaSparkline(relatorios, ate, n = 6) {
  return [...new Set(aceitos(relatorios).map(r => r.competencia))]
    .filter(m => /-(03|06|09|12)$/.test(m) && (!ate || m <= ate)).sort().slice(-n);
}

/** Número-resposta de "Quem deve ao fundo?": quantos devedores e o maior deles (pelo valor impresso). */
export function respostaQuemDeve(exposicao) {
  const lista = ordenar(exposicao?.devedores ?? []);
  if (!lista.length) return null;
  const [maior] = lista;
  return { total: lista.length, maior: { chave: maior.chave, nome: maior.nome, percentualPl: maior.percentualPl,
    valorMilhoes: maior.valorMilhoes } };
}

/**
 * Número-resposta de "Quanto está com os maiores?": os grupos de concentração que a API já soma (top 5 e top 10),
 * na ordem. Sem o top 5, null.
 */
export function respostaConcentracao(exposicao) {
  const grupos = [exposicao?.top5, exposicao?.top10].filter(g => g && Number.isFinite(g.percentualPl));
  return grupos.length && grupos[0].maiores === 5 ? { grupos, total: exposicao.devedores?.length ?? null } : null;
}

/**
 * Quanto do PL chega a um devedor nomeado (direta + indireta por devedor), conta feita nos valores em R$ da API e
 * arredondada a uma casa. `indiretaParaNoEmissor` é o achado de hoje: a indireta existe, mas nenhuma parte dela
 * chega a devedor (os fundos investidos não publicam Relatório Gerencial).
 */
export function respostaDoPl(lt) {
  const pl = lt?.patrimonioLiquido;
  const v = c => lt?.[c]?.valor;
  if (!Number.isFinite(pl) || pl <= 0 || ![v('diretaPorDevedor'), v('indiretaPorDevedor')].every(Number.isFinite)) return null;
  const chega = v('diretaPorDevedor') + v('indiretaPorDevedor');
  return {
    competencia: lt.competencia,
    percentual: Math.round((chega / pl) * 1000) / 10,
    indiretaParaNoEmissor: v('indiretaPorDevedor') === 0 && Number.isFinite(v('indiretaAteEmissor')) && v('indiretaAteEmissor') > 0,
    percentualAteEmissor: Number.isFinite(lt.indiretaAteEmissor?.percentualDoPl) ? lt.indiretaAteEmissor.percentualDoPl : null,
  };
}

/** Quantos entraram, saíram, subiram, caíram e ficaram iguais (linhas de compararTrimestres). */
export function contarMudancas(linhas) {
  const conta = { entrou: 0, saiu: 0, subiu: 0, caiu: 0, igual: 0 };
  for (const l of linhas ?? []) if (l?.classe in conta) conta[l.classe]++;
  return conta;
}

const normalizar = t => String(t ?? '').normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase()
  .replace(/\s+/g, ' ').trim();

/**
 * Nomes que provavelmente são o mesmo devedor escrito de outro jeito entre dois relatórios: um saiu, outro entrou, e
 * um nome contém o outro como palavra inteira ("Consentini" → "Fiagro Consentini"). Não junta nada: serve para a
 * página anotar o caso. Nome com menos de 4 letras não conta.
 */
export function nomesQueMudaram(antes, depois) {
  const chavesD = new Set((depois ?? []).map(d => d.chave));
  const chavesA = new Set((antes ?? []).map(d => d.chave));
  const sairam = (antes ?? []).filter(d => !chavesD.has(d.chave));
  const entraram = (depois ?? []).filter(d => !chavesA.has(d.chave));
  const contem = (longo, curto) => curto.length >= 4 && longo !== curto
    && new RegExp('(^| )' + curto.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '( |$)').test(longo);
  const pares = [];
  for (const a of sairam) for (const d of entraram) {
    const na = normalizar(a.nome), nd = normalizar(d.nome);
    if (contem(nd, na) || contem(na, nd)) pares.push({ antes: a.nome, depois: d.nome, chaveAntes: a.chave, chaveDepois: d.chave });
  }
  return pares;
}

/** Contagem do livro de divergências por tipo, maior primeiro (empate pelo nome do tipo). */
export function divergenciasPorTipo(livro) {
  return Object.entries(livro?.porTipo ?? {}).filter(([, n]) => Number.isSafeInteger(n) && n > 0)
    .sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]));
}

/** "1 entrada", "2 entradas". */
export function plural(n, um, varios) {
  return n + ' ' + (n === 1 ? um : varios);
}

/** "7 subiram e 3 caíram em % do PL." — partes com zero não entram. */
export function frasesDoSlope(conta) {
  const partes = [conta.subiu && plural(conta.subiu, 'subiu', 'subiram'), conta.caiu && plural(conta.caiu, 'caiu', 'caíram'),
    conta.igual && plural(conta.igual, 'ficou igual', 'ficaram iguais')].filter(Boolean);
  if (!partes.length) return '';
  return (partes.length > 1 ? partes.slice(0, -1).join(', ') + ' e ' + partes.at(-1) : partes[0]) + ' em % do PL.';
}

