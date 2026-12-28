// Desenho comum das três peças dos FIIs de papel. Escrito com createElement (sem JSX) para o teste renderizar no Node
// (pecas-papel.test.mjs), como navegacao.mjs e os gráficos. Estilos em app/fundos-papel/pecas.css, sob .papel.
// As peças devolvem o CONTEÚDO de uma seção: quem usa embrulha em <Caderno> (app/fundos-papel/pecas.jsx).
import { createElement as h, Fragment } from 'react';
import { dia, diaDoInstante, plural, porcento } from './fontes.mjs';

export { h, Fragment };

/** Campo que a fonte não informou: a palavra, nunca zero nem traço (mesma classe do NaoDivulgado de pecas.jsx). */
export function NaoDivulgado({ children = 'não divulgado' }) { return h('span', { className: 'nd' }, children); }

/**
 * Situação em palavra, como carimbo: borda cheia, tracejada ou hachura. A textura distingue; não há cor de alerta.
 * textura: 'cheia' | 'tracejada' | 'hachura'.
 */
export function Situacao({ textura = 'cheia', children }) {
  return h('span', { className: 'peca-selo peca-selo-' + textura }, h('span', null, children));
}

/**
 * Link para o documento, com a origem, a versão, a página e a data do documento quando vieram. Leva a classe
 * linha-fonte do site: é metadado de proveniência, e a regra de leitura (scripts/leitura.mjs) trata assim o título do
 * documento, que vem pronto da fonte.
 */
export function LinkFonte({ fonte, rotulo }) {
  const detalhes = [fonte.origem, fonte.versao ? 'versão ' + fonte.versao : null, fonte.pagina ? 'p. ' + fonte.pagina : null,
    fonte.dataDocumento ? 'documento de ' + dia(fonte.dataDocumento) : null].filter(Boolean).join(', ');
  return h('span', { className: 'linha-fonte peca-fonte' }, rotulo ? rotulo + ': ' : null,
    h('a', { href: fonte.url, target: '_blank', rel: 'noreferrer' }, fonte.titulo), ' (', detalhes, ')');
}

/** Estado sem dados: carimbo com a situação em palavra e os parágrafos que dizem o que falta e por quê. */
export function EstadoSemDados({ estado, textos, textura, intro, children }) {
  const corpo = h('div', { className: 'peca-estado', 'data-estado': estado },
    h('p', { className: 'peca-estado-selo' },
      h(Situacao, { textura: textura ?? (estado === 'invalido' ? 'hachura' : 'tracejada') }, textos.carimbo)),
    h('div', { className: 'peca-estado-texto' }, textos.paragrafos.map((p, i) => h('p', { key: i }, p)), children));
  // intro: definição do termo que dá título à seção, antes da situação (regra de leitura: termo explicado na 1ª vez).
  return intro ? h(Fragment, null, h('p', { className: 'peca-intro' }, intro), corpo) : corpo;
}

/** O que foi lido e até quando: sem isso, "nenhum evento" não quer dizer nada. */
export function FontesLidas({ lidoAte, fontesLidas }) {
  return h('div', { className: 'peca-leitura' },
    h('p', null, 'Fontes lidas até ', h('time', { dateTime: lidoAte }, dia(lidoAte)), ':'),
    h('ul', null, fontesLidas.map(f => h('li', { key: f.url }, h(LinkFonte, { fonte: f })))));
}

/** Contagem do que foi recebido e não é exibido. Zero descartado não desenha nada. */
export function Descartados({ descartados, item = ['item', 'itens'], feminino = false }) {
  const frases = [];
  const naoExibido = (n, f = feminino) => 'não exibid' + (f ? 'a' : 'o') + (n === 1 ? '' : 's');
  if (descartados.semFonte) frases.push(plural(descartados.semFonte, item[0], item[1]) + ' sem fonte oficial ' + naoExibido(descartados.semFonte) + '.');
  if (descartados.malformados) frases.push(plural(descartados.malformados, item[0], item[1]) + ' com formato inesperado '
    + naoExibido(descartados.malformados) + '.');
  if (descartados.numerosSemFonte) frases.push(plural(descartados.numerosSemFonte, 'número', 'números') + ' sem fonte oficial '
    + naoExibido(descartados.numerosSemFonte, false) + '.');
  return frases.length ? h('p', { className: 'peca-descartados' }, frases.join(' ')) : null;
}

/**
 * Arquivo de origem com o que permite conferir: link, versão, data de entrega, coleta e SHA-256. Campo ausente não
 * aparece. fonte: { url, versao?, documentoId?, dataEntrega?, coletadoEm?, sha256? }.
 */
export function Proveniencia({ rotulo, titulo, origem, fonte }) {
  const detalhes = [origem, fonte.documentoId ? 'documento ' + fonte.documentoId : null, fonte.versao ? 'versão ' + fonte.versao : null,
    fonte.dataEntrega ? 'entregue em ' + dia(fonte.dataEntrega) : null,
    fonte.coletadoEm ? 'coletado em ' + diaDoInstante(fonte.coletadoEm) : null].filter(Boolean).join(', ');
  return h('li', { className: 'linha-fonte peca-fonte peca-proveniencia' }, rotulo + ': ',
    h('a', { href: fonte.url, target: '_blank', rel: 'noreferrer' }, titulo), ' (', detalhes, ')',
    fonte.sha256 ? h('span', { className: 'peca-sha' }, ' SHA-256 ', h('code', null, fonte.sha256)) : null);
}

/** Texto que vem pronto da API (aviso obrigatório do contrato): sempre à vista, junto das métricas. */
export function AvisoDaApi({ children }) {
  return h('p', { className: 'peca-aviso', 'data-origem': 'api' }, children);
}

/**
 * Barra de proporção: parte ligada cheia, parte não ligada hachurada, com os dois rótulos embaixo. É cobertura da
 * ligação documental, nunca medida de risco. fracao: 0 a 1.
 */
export function Proporcao({ fracao, ligada = 'ligado por código', resto = 'sem ligação' }) {
  const a = porcento(fracao), b = porcento(1 - fracao);
  return h('div', { className: 'peca-proporcao' },
    h('div', { className: 'peca-proporcao-barra', role: 'img', 'aria-label': `Barra de proporção: ${a} do valor ${ligada}, ${b} ${resto}.` },
      h('span', { className: 'peca-proporcao-ligada', style: { width: (fracao * 100).toFixed(4) + '%' } }),
      h('span', { className: 'peca-proporcao-resto' })),
    h('p', { className: 'peca-proporcao-rotulos', 'aria-hidden': 'true' },
      h('span', null, h('i', { className: 'peca-amostra peca-amostra-cheia' }), ligada + ' ', a),
      h('span', null, h('i', { className: 'peca-amostra peca-amostra-hachura' }), resto + ' ', b)));
}

/** Linha de livro-razão (dentro de <dl class="pontilhada">): rótulo, pontilhado, valor e nota opcional. */
export function Linha({ rotulo, valor, nota }) {
  return h('div', null, h('dt', null, h('span', null, rotulo)), h('dd', null, valor ?? h(NaoDivulgado), nota ? h('small', null, nota) : null));
}

/** Tabela rolável com a marcação do TabelaDados do site (região com rótulo e foco, caption, th com scope). */
export function TabelaPeca({ legenda, colunas, linhas, className }) {
  return h('div', { className: 'table-wrap', tabIndex: 0, role: 'region', 'aria-label': legenda },
    h('table', { className: 'densa' + (className ? ' ' + className : '') },
      h('caption', null, legenda),
      h('thead', null, h('tr', null, colunas.map((c, i) => h('th', { key: i, scope: 'col',
        className: [i === 0 ? 'fixa' : null, c.numero ? 'numero' : null].filter(Boolean).join(' ') || undefined }, c.titulo)))),
      h('tbody', null, linhas.map((l, r) => h('tr', { key: r }, l.map((cel, i) => i === 0
        ? h('th', { key: i, scope: 'row', className: 'fixa' }, cel)
        : h('td', { key: i, className: colunas[i].numero ? 'numero' : undefined }, cel)))))));
}
