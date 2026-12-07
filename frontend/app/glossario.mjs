// Siglas do site e a regra "toda sigla explicada na primeira vez" (docs/ROTEIRO-leitura.md, princípio 3 e glossário).
// A explicação conta se aparece antes da primeira ocorrência da sigla na ordem de leitura, ou logo depois dela (até
// 80 caracteres: "CRAs (certificados de recebíveis do agronegócio)"). Pura, sem React: o teste (node --test) e o script
// de leitura do CI (scripts/leitura.mjs, sobre o texto da página no navegador) usam a mesma função.
import { createElement as h } from 'react';

/**
 * extenso: o nome por extenso (vai no title do <abbr>); explica: as formas aceitas como explicação no texto;
 * variantes: outras grafias da mesma sigla (plural); semCaixa: casa sem diferenciar maiúsculas.
 */
export const SIGLAS = Object.freeze({
  Fiagro: { extenso: 'Fundo de Investimento nas Cadeias Produtivas Agroindustriais',
    explica: ['cadeias produtivas agroindustriais', 'fundo do agronegócio'] },
  PL: { extenso: 'patrimônio líquido', explica: ['patrimônio líquido'] },
  CVM: { extenso: 'Comissão de Valores Mobiliários', explica: ['Comissão de Valores Mobiliários'] },
  CDA: { extenso: 'Composição e Diversificação das Aplicações',
    explica: ['Composição e Diversificação das Aplicações', 'carteira declarada'], variantes: ['CDAs'] },
  DF: { extenso: 'demonstrações financeiras', explica: ['demonstrações financeiras'] },
  CRA: { extenso: 'certificado de recebíveis do agronegócio',
    explica: ['certificado de recebíveis do agronegócio', 'certificados de recebíveis do agronegócio'], variantes: ['CRAs'] },
  CDI: { extenso: 'Certificado de Depósito Interbancário', explica: ['taxa de juros de referência entre bancos'] },
  'look-through': { extenso: 'abrir a carteira de cada fundo investido',
    explica: ['abre a carteira de cada fundo investido', 'abrir a carteira de cada fundo investido'], semCaixa: true },
});

/** Siglas que a home explica e o CI confere (Etapa 1). FII fica de fora: na home só aparece em nome de fundo. */
export const SIGLAS_DA_HOME = Object.freeze(['Fiagro', 'PL', 'CVM', 'CDA', 'DF', 'CRA', 'CDI', 'look-through']);

const JANELA = 80;
const escapar = s => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
// tira acento sem mudar o comprimento de um texto em NFC: as posições continuam valendo no texto original
const simples = s => s.normalize('NFC').normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();

/** Posição da primeira ocorrência da sigla como palavra inteira (código como "CRA024002S4" não conta), ou -1. */
export function primeiraOcorrencia(texto, sigla) {
  const s = SIGLAS[sigla];
  if (!s) throw new Error('sigla fora do glossário: ' + sigla);
  const formas = [...(s.variantes ?? []), sigla].map(escapar).join('|');
  const m = new RegExp(`(^|[^\\p{L}\\d])(${formas})(?![\\p{L}\\d])`, s.semCaixa ? 'iu' : 'u').exec(texto);
  return m ? m.index + m[1].length : -1;
}

/**
 * Siglas que aparecem no texto sem explicação antes da primeira ocorrência ou logo depois dela. texto: o que o leitor
 * vê, na ordem de leitura (innerText da página, ou o texto renderizado). Devolve [{ sigla, trecho }].
 */
export function siglasSemExplicacao(texto, siglas = SIGLAS_DA_HOME) {
  const plano = String(texto ?? '').normalize('NFC').replace(/\s+/g, ' ');
  const busca = simples(plano);
  const faltando = [];
  for (const sigla of siglas) {
    const i = primeiraOcorrencia(plano, sigla);
    if (i < 0) continue;
    const limite = i + sigla.length + JANELA;
    const explicada = SIGLAS[sigla].explica.some(e => {
      const j = busca.indexOf(simples(e));
      return j >= 0 && j < limite;
    });
    if (!explicada) faltando.push({ sigla, trecho: plano.slice(Math.max(0, i - 40), i + 40) });
  }
  return faltando;
}

/** <abbr> com o nome por extenso no title (dica no computador); o texto à volta continua trazendo a explicação. */
export function Sigla({ s, children }) {
  return h('abbr', { title: SIGLAS[s].extenso }, children ?? s);
}
