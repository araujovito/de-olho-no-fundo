// Dossiê do devedor (/api/devedores/{chave}, docs/matriz-exposicao.md): validação da resposta e formatos da página.
// A página mostra o que a API traz, como a API traz: estado da célula, regra e o documento de cada atributo; valores
// de fator só em célula exposta, com a fonte e a licença de cada um. Nenhuma conta sobre os valores (a Conab é CC
// BY-ND: valores como impressos).

export const TIPOS_EVENTO = ['em_atraso', 'adimplente_informado', 'nao_pagamento', 'vencimento_antecipado',
  'resgate_antecipado', 'renegociacao', 'waiver', 'recuperacao_judicial'];
export const ESTADOS = ['exposto', 'nao_exposto', 'nao_da_para_saber'];

const dataIso = /^\d{4}-\d{2}-\d{2}$/;
const id = v => Number.isSafeInteger(v) && v > 0;
const texto = v => typeof v === 'string' && v.length > 0;
const lista = v => Array.isArray(v);

/** Fonte de um número ou de um trecho: documento do Fundos.NET com link. */
export function fonteValida(f) {
  return !!f && id(f.documentoId) && texto(f.url) && f.url.startsWith('https://');
}

/** A forma mínima que a página usa; o resto (atributos, divergências) é opcional e cai em "não informado". */
export function dossieValido(d) {
  if (!d || !texto(d.chave) || !texto(d.nome) || !texto(d.aviso)) return false;
  if (![d.eventos, d.fatores, d.linhas, d.documentosSemEvento, d.regras].every(lista)) return false;
  if (!d.eventos.every(e => e && TIPOS_EVENTO.includes(e.tipo) && dataIso.test(e.dataBase) && fonteValida(e.fonte)
    && texto(e.trecho))) return false;
  if (!d.linhas.every(l => fonteValida(l?.fonte))) return false;
  return d.fatores.every(c => c && ESTADOS.includes(c.estado) && texto(c.estadoRotulo) && texto(c.regra) && lista(c.valores)
    && (c.estado === 'exposto' || c.valores.length === 0));
}

/** "2026-11-24" → "24/11/2026"; ausente fica dito. */
export function data(iso) {
  return typeof iso === 'string' && dataIso.test(iso) ? iso.slice(8, 10) + '/' + iso.slice(5, 7) + '/' + iso.slice(0, 4)
    : 'não informada';
}

/** Selo de cada estado: a palavra vem da API; a diferença visual é de textura (Selo), nunca só de cor. */
export function seloDoEstado(estado) {
  return estado === 'exposto' ? 'marca' : estado === 'nao_da_para_saber' ? 'ausente' : 'neutro';
}

const numero = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 10 });

/** Valor de fator como a fonte publica (só separadores do português; sem arredondar nem converter). */
export function valorFator(v) {
  return Number.isFinite(v.valor) ? numero.format(v.valor) + (v.unidade ? ' ' + v.unidade : '') : (v.rotulo ?? '–');
}

/** "2026M11" → "11/2026"; senão o período como veio. */
export function periodo(v) {
  const m = /^(\d{4})M(\d{2})$/.exec(v.periodo ?? '');
  return m ? m[2] + '/' + m[1] : v.periodo ?? data(v.referencia);
}

/** "documento 1390449, p. 3" ou o nó do XML, para o texto do link. */
export function localizador(f) {
  if (!f) return 'documento não informado';
  return 'documento ' + f.documentoId + (f.pagina ? ', p. ' + f.pagina : '') + (f.noXml ? ', ' + f.noXml : '');
}

/** O motivo da célula com o que falta, numa frase. */
export function motivoDaCelula(c) {
  return c.falta?.length && !c.motivo?.includes('Falta') ? (c.motivo ? c.motivo + ' ' : '') + 'Falta: ' + c.falta.join(', ') + '.'
    : c.motivo ?? '';
}

/** Regras citadas pelas células, na ordem da API, para a legenda da matriz. */
export function regrasCitadas(d) {
  const usadas = new Set(d.fatores.map(c => c.regra));
  return d.regras.filter(r => usadas.has(r.codigo));
}
