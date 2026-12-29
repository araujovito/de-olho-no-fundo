// Cabeçalho único do site: a faixa da marca com a navegação entre páginas, numa linha só.
// - Computador: marca, as quatro páginas principais, "Mais" (as páginas de aprofundamento e o "Sobre") e "Minha
//   lista" à direita.
// - Celular (≤ 760 px): marca e o botão "Menu", que abre a lista inteira.
// As duas versões estão no HTML e o CSS mostra uma (a outra fica com display:none, fora da ordem de Tab e da árvore de
// acessibilidade). Sem JavaScript, "Mais" e "Menu" são <details>; com JavaScript, botões com aria-expanded
// (componentes/Revelar.mjs). As seções da página não ficam aqui: vão para o índice "Nesta página"
// (componentes/IndiceDaPagina.mjs). Decisão e medidas em docs/ROTEIRO-leitura.md (seção 7) e docs/design/sistema.md.
import { createElement as h } from 'react';
import Revelar from './componentes/Revelar.mjs';
import { SITE } from './metadados.mjs';

// [id da página, endereço, nome, complemento que só aparece em tela larga]
// Principais: as quatro perguntas de primeira visita (o fundo, a quem ele empresta, o que ele declara ter, as
// companhias devedoras). "Mais": aprofundamentos de uma pergunta da ficha (Divergências e Look-through são seções da
// ficha abertas em página própria), a comparação com outros Fiagros e o "Sobre". "Minha lista" fica à direita porque
// é da pessoa, não do fundo.
export const PAGINAS = Object.freeze({
  pt: {
    principais: [['ficha', '/', 'Ficha', ' do RURA11'], ['devedores', '/devedores', 'Devedores'],
      ['carteira', '/carteira', 'Carteira'], ['companhias', '/companhias', 'Companhias']],
    mais: [['fundos-papel', '/fundos-papel', 'FIIs de papel'], ['risco', '/risco', 'Painel de crédito'], ['divergencias', '/divergencias', 'Divergências'], ['lookthrough', '/lookthrough', 'Look-through'],
      ['comparador', '/comparador', 'Comparador'], ['sobre', '/sobre', 'Sobre']],
    lista: ['minha-lista', '/minha-lista', 'Minha lista'],
  },
  // A versão em inglês só tem quatro páginas: cabem na linha, sem "More".
  en: {
    principais: [['ficha', '/', 'RURA11', ' fact sheet (PT)'], ['lookthrough', '/lookthrough', 'Look-through'],
      ['comparador', '/comparador', 'Comparison'], ['sobre', '/en/about', 'About']],
    mais: [],
    lista: null,
  },
});

export const ROTULOS = Object.freeze({
  pt: { site: 'Site', menu: 'Menu', mais: 'Mais', pular: 'Pular para o conteúdo', nestaPagina: 'Nesta página', dados: 'Dados' },
  en: { site: 'Site', menu: 'Menu', mais: 'More', pular: 'Skip to content', nestaPagina: 'On this page', dados: 'Data' },
});

/** Todas as páginas na ordem do menu do celular: principais, "Mais" e "Minha lista". */
export function todasAsPaginas(idioma = 'pt') {
  const p = PAGINAS[idioma === 'en' ? 'en' : 'pt'];
  return [...p.principais, ...p.mais, ...(p.lista ? [p.lista] : [])];
}

const seta = () => h('span', { className: 'seta', 'aria-hidden': true });
const tresLinhas = () => h('span', { className: 'tres-linhas', 'aria-hidden': true }, h('span'), h('span'), h('span'));

function Item({ pagina, item: [id, href, nome, longo], completo = false }) {
  return h('li', null, h('a', { href, 'aria-current': pagina === id ? 'page' : undefined },
    nome, longo && h('span', { className: completo ? undefined : 'longo' }, longo)));
}

/** pagina: id da página atual (aria-current="page"); idioma: 'pt' ou 'en'. */
export default function Cabecalho({ pagina, idioma = 'pt' }) {
  const en = idioma === 'en';
  const p = PAGINAS[en ? 'en' : 'pt'];
  const r = ROTULOS[en ? 'en' : 'pt'];
  const lista = itens => itens.map(item => h(Item, { key: item[0], pagina, item }));
  return h('header', { className: 'topo', lang: en ? 'en' : undefined },
    h('div', { className: 'shell-largo topo-linha' },
      h('a', { className: 'marca', href: '/' }, SITE),
      h('nav', { className: 'site-nav', 'aria-label': r.site },
        h('ul', { className: 'nav-linha' },
          lista(p.principais),
          p.mais.length > 0 && h('li', { className: 'nav-mais' },
            h(Revelar, { rotulo: [r.mais, h(seta, { key: 's' })], id: 'nav-mais', className: 'menu-mais', flutuante: true,
              marcado: p.mais.some(([id]) => id === pagina) }, h('ul', null, lista(p.mais)))),
          p.lista && h('li', { className: 'nav-lista' }, h('a', { href: p.lista[1],
            'aria-current': pagina === p.lista[0] ? 'page' : undefined }, p.lista[2]))),
        h(Revelar, { rotulo: [h(tresLinhas, { key: 'i' }), r.menu], id: 'nav-menu', className: 'menu-celular', flutuante: true },
          h('ul', null, todasAsPaginas(idioma).map(item => h(Item, { key: item[0], pagina, item, completo: true })))))));
}
