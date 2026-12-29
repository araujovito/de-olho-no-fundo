// Lógica pura da ficha de um FII de papel (/fundos-papel/[ticker]): o que a página decide antes de desenhar. Sem React
// e sem DOM, para node:test. Regras da casa: nada aqui cria número; o que a fonte não informou volta null (a tela
// escreve "não divulgado"), e nada depende do ticker.
import { tipoCredito } from '../fundos-papel.mjs';

const finito = v => typeof v === 'number' && Number.isFinite(v);

/** "16706958000132" → "16.706.958/0001-32"; o que não tem 14 algarismos volta como veio. */
export function cnpjFormatado(cnpj) {
  const s = String(cnpj ?? '');
  return /^\d{14}$/.test(s) ? s.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, '$1.$2.$3/$4-$5') : s;
}

/** Filtros da tabela "Carteira declarada" a partir da URL (?busca=&recorte=&ordem=); valor estranho vira o padrão. */
export function filtrosDaCarteira(q) {
  const busca = typeof q?.busca === 'string' ? q.busca.slice(0, 100) : '';
  const recorte = ['credito', 'sem-codigo'].includes(q?.recorte) ? q.recorte : 'todos';
  const ordem = q?.ordem === 'valor' ? 'valor' : 'declarada';
  return { busca, recorte, ordem, ativos: busca.trim() !== '' || recorte !== 'todos' || ordem !== 'declarada' };
}

/**
 * Como uma posição é identificada na tela: { texto, semCodigo }.
 * CRI/CRA com código reconhecido: o código. CRI/CRA sem código: "Código não identificado" (semCodigo: a linha ganha
 * hachura; não quer dizer que o título não tenha código, só que ele não foi reconhecido na linha importada).
 * Demais tipos: o código de ação ou o nome do ativo declarados; sem nenhum dos dois, "Sem código individual".
 */
export function identificacaoDaPosicao(ativo) {
  if (tipoCredito(ativo?.tipo)) {
    return ativo.codigoTitulo ? { texto: ativo.codigoTitulo, semCodigo: false, codigo: true }
      : { texto: 'Código não identificado', semCodigo: true, codigo: false };
  }
  const texto = ativo?.codigoAcao || ativo?.nomeAtivo;
  return { texto: texto || 'Sem código individual', semCodigo: false, codigo: Boolean(ativo?.codigoAcao) };
}

/**
 * O que a ficha tem para mostrar da carteira:
 * - 'indisponivel': a API não respondeu ou a resposta não passou na conferência (só a identidade do cadastro);
 * - 'sem-trimestral': nenhum informe trimestral importado (não é carteira vazia);
 * - 'sem-posicoes': informe trimestral importado sem linhas de posição (também não prova carteira vazia);
 * - 'com-posicoes': há posições declaradas.
 */
export function estadoDaCarteira(modo, ficha) {
  if (modo !== 'api') return 'indisponivel';
  if (!ficha?.trimestral) return 'sem-trimestral';
  return Array.isArray(ficha.ativos) && ficha.ativos.length > 0 ? 'com-posicoes' : 'sem-posicoes';
}

/**
 * Índice "Nesta página", na ordem da tela. Só entram as seções que a página desenha: sem posições, composição,
 * concentração, principais títulos e vencimentos não existem; vencimentos só existe com ao menos uma data declarada;
 * identidade só existe quando a API manda o campo; pecas liga os três cadernos de acompanhamento.
 */
export function secoesDaFicha({ carteira, vencimentos = false, identidade = false, pecas = false, contestada = false }) {
  if (carteira === 'indisponivel') return [];
  const comPosicoes = carteira === 'com-posicoes' && !contestada;
  return [
    ['#patrimonio', 'Patrimônio'],
    comPosicoes && ['#composicao', 'Composição'],
    comPosicoes && ['#concentracao', 'Concentração'],
    comPosicoes && ['#principais', 'Principais títulos'],
    comPosicoes && vencimentos && ['#vencimentos', 'Vencimentos'],
    // radar de crédito, conciliação e dividendo (app/componentes/papel): cada um diz o próprio estado, com ou sem dados
    pecas && ['#credito', 'Radar de crédito'],
    pecas && ['#conciliacao', 'Conciliação'],
    pecas && ['#dividendos', 'Dividendos'],
    ['#historico', 'Histórico'],
    ['#carteira', 'Carteira declarada'],
    identidade && ['#identidade', 'Identidade'],
  ].filter(Boolean);
}

/** Nome de uma faixa de concentração: 1 → "Maior posição"; 5 → "5 maiores posições". */
export const rotuloDaFaixa = n => (n === 1 ? 'Maior posição' : n + ' maiores posições');

/**
 * Faixas de concentração prontas para a tela: [{ n, rotulo, valor, fracao, aplica, motivo }].
 * A faixa maior que a carteira não tem número: aplica é false e motivo diz por quê ("carteira com 4 posições").
 */
export function faixasDeConcentracao(concentracao) {
  const posicoes = concentracao?.posicoes ?? 0;
  return (concentracao?.faixas ?? []).map(f => {
    const aplica = finito(f.valor) && finito(f.fracao);
    return { n: f.n, rotulo: rotuloDaFaixa(f.n), valor: aplica ? f.valor : null, fracao: aplica ? f.fracao : null, aplica,
      // faixa maior que a carteira não se aplica; faixa que cabe mas ficou sem número é conta sem base (soma não positiva)
      motivo: aplica ? null : posicoes < f.n ? 'não se aplica (carteira com ' + posicoes + (posicoes === 1 ? ' posição)' : ' posições)')
        : 'não calculado (a soma das posições não é positiva)' };
  });
}

/** Fração (0 a 1) em percentual pt-BR: 0,1234 → "12,3%"; sem fração, null (a tela escreve o que falta). */
export function percentual(fracao, casas = 1) {
  return finito(fracao) ? (fracao * 100).toLocaleString('pt-BR', { minimumFractionDigits: casas, maximumFractionDigits: casas }) + '%' : null;
}

/** A série mensal só é consultada quando o ambiente liga FUNDO_PAPEL_HISTORICO=1: o endpoint ainda não existe na API. */
export const historicoHabilitado = (ambiente = process.env) => ambiente?.FUNDO_PAPEL_HISTORICO === '1';

const LIMITE_MESES = 360;
const mesDe = competencia => /^(\d{4})-(0[1-9]|1[0-2])(-\d{2})?$/.exec(competencia ?? '');

/**
 * Meses contínuos da série, do primeiro ao último ponto: [{ mes: 'AAAA-MM', ponto | null }]. Mês sem informe entra
 * com ponto null, para o gráfico quebrar a linha ali; nunca se interpola. Entrada vazia ou fora do formato: [].
 */
export function mesesDaSerie(pontos) {
  const validos = (pontos ?? []).filter(p => mesDe(p?.competencia));
  if (validos.length === 0 || validos.length !== (pontos ?? []).length) return [];
  const porMes = new Map(validos.map(p => [p.competencia.slice(0, 7), p]));
  const ordenados = [...porMes.keys()].sort();
  const meses = [];
  let [ano, mes] = ordenados[0].split('-').map(Number);
  const fim = ordenados.at(-1);
  for (let i = 0; i < LIMITE_MESES; i++) {
    const chave = ano + '-' + String(mes).padStart(2, '0');
    meses.push({ mes: chave, ponto: porMes.get(chave) ?? null });
    if (chave === fim) return meses;
    if (++mes > 12) { mes = 1; ano++; }
  }
  return []; // série mais longa que o limite: não se desenha um pedaço como se fosse o todo
}

/** Valor de um campo num mês da série; ausente ou não numérico volta null (lacuna), nunca zero. */
export const valorDoMes = (m, campo) => (finito(m?.ponto?.[campo]) ? m.ponto[campo] : null);

/**
 * A série dá para um gráfico de linha deste campo? Só com ao menos dois meses com valor: um ponto só não é série.
 */
export function serieDesenhavel(meses, campo) {
  return (meses ?? []).filter(m => valorDoMes(m, campo) !== null).length >= 2;
}

/**
 * Histórico da ficha: { meses, campos } quando há o que desenhar (ao menos um dos campos com dois meses), senão null.
 * `pontos` é o que historicoPapel (app/papel-metricas.mjs) devolve: já conferido, em ordem crescente, ou null.
 */
export function historicoDaFicha(pontos, campos = ['patrimonioLiquido', 'numeroCotistas']) {
  if (!Array.isArray(pontos) || pontos.length < 2) return null;
  const meses = mesesDaSerie(pontos);
  const desenhaveis = campos.filter(c => serieDesenhavel(meses, c));
  return desenhaveis.length ? { meses, campos: desenhaveis } : null;
}

/** Só link https bem formado (sem usuário e senha) vira href; qualquer outra coisa volta null e a tela não cria link. */
export function linkHttps(url) {
  try {
    const u = new URL(url);
    return u.protocol === 'https:' && !u.username && !u.password ? u.href : null;
  } catch { return null; }
}

/**
 * Decimal exato que a API manda em texto ("16622231.0000") em pt-BR, sem passar por Number: "16.622.231". Zeros à
 * direita da vírgula saem; o que não for um decimal simples volta null.
 */
export function decimalEmTexto(texto) {
  const m = typeof texto === 'string' && /^(\d+)(?:\.(\d+))?$/.exec(texto.trim());
  if (!m) return null;
  const inteiro = m[1].replace(/^0+(?=\d)/, '').replace(/\B(?=(\d{3})+$)/g, '.');
  const fracao = (m[2] ?? '').replace(/0+$/, '');
  return fracao ? inteiro + ',' + fracao : inteiro;
}

/** Cotas emitidas do informe mensal: o texto exato quando a API manda; senão o número inteiro; senão null. */
export function cotasEmitidas(mensal) {
  return decimalEmTexto(mensal?.cotasEmitidasTexto)
    ?? (Number.isSafeInteger(mensal?.cotasEmitidas) && mensal.cotasEmitidas >= 0 ? mensal.cotasEmitidas.toLocaleString('pt-BR') : null);
}

const texto = v => (typeof v === 'string' && v.trim() ? v.trim() : null);
const dataIso = v => (typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v) ? v : null);

/**
 * Bloco "Identidade" da ficha, a partir do campo opcional `identidade` da API. Sem o campo: null (a ficha não desenha
 * o bloco e não inventa nada). Links só https. A ordem da triagem não entra: é fotografia histórica, não ranking.
 * { fonteTicker, competenciaTriagem, publicoAlvo, fonteTriagem, aliases: [{ ticker, fimExclusivo, fonteUrl }], isin, observacao }
 */
export function identidadeDaFicha(identidade) {
  if (!identidade || typeof identidade !== 'object' || Array.isArray(identidade)) return null;
  const aliases = (Array.isArray(identidade.aliases) ? identidade.aliases : [])
    .filter(a => /^[A-Z]{4}\d{2}$/.test(a?.ticker ?? ''))
    .map(a => ({ ticker: a.ticker, fimExclusivo: dataIso(a.fimExclusivo), fonteUrl: linkHttps(a.fonteUrl) }));
  return { fonteTicker: linkHttps(identidade.fonteTicker), competenciaTriagem: dataIso(identidade.competenciaTriagem),
    publicoAlvo: texto(identidade.publicoAlvoNaTriagem), fonteTriagem: linkHttps(identidade.fonteTriagem), aliases,
    isin: texto(identidade.isinNegociacaoConfirmado), observacao: texto(identidade.observacao) };
}
