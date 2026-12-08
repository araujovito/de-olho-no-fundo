'use client';

// Índice "Nesta página": as seções da página, fora do cabeçalho do site (que só leva às outras páginas).
// - Computador (≥ 1100 px): coluna lateral à esquerda, fixa ao rolar (sticky, abaixo da faixa, sem cobrir o
//   conteúdo); a seção em leitura fica marcada (aria-current="location"), calculada com IntersectionObserver.
// - Telas estreitas: botão "Nesta página" no início do conteúdo, que abre a mesma lista (componentes/Revelar.mjs).
// Sem JavaScript, a coluna é uma lista de links e o botão é um <details>; só a marcação da seção atual depende de JS.
// As duas versões estão no HTML; o CSS mostra uma.
import { createElement as h, useEffect, useState } from 'react';
import Revelar from './Revelar.mjs';

/**
 * Seção em leitura: a última, na ordem da página, cujo topo já passou da linha de leitura (topoDe(href) ≤ linha).
 * Antes da primeira, nenhuma. Exportada para o teste.
 */
export function secaoAtual(hrefs, topoDe, linha) {
  let atual = null;
  for (const href of hrefs) {
    const topo = topoDe(href);
    if (topo === null) continue;
    if (topo <= linha) atual = href;
    else break;
  }
  return atual;
}

/** secoes: [[href, nome]] na ordem da página; rotulo: nome do índice ("Nesta página" / "On this page"). */
export default function IndiceDaPagina({ secoes = [], rotulo = 'Nesta página' }) {
  const [atual, setAtual] = useState(null);
  const chave = secoes.map(([href]) => href).join(' ');
  useEffect(() => {
    if (typeof IntersectionObserver === 'undefined') return undefined;
    const hrefs = chave.split(' ');
    const alvos = hrefs.map(href => document.getElementById(decodeURIComponent(href.slice(1)))).filter(Boolean);
    if (!alvos.length) return undefined;
    // linha de leitura: um terço da janela abaixo do cabeçalho fixo
    const faixa = () => Math.max(0, document.querySelector('.topo')?.getBoundingClientRect().bottom ?? 0);
    const linha = () => faixa() + window.innerHeight / 3;
    const atualizar = () => setAtual(secaoAtual(hrefs, href => {
      const alvo = document.getElementById(decodeURIComponent(href.slice(1)));
      return alvo ? alvo.getBoundingClientRect().top : null;
    }, linha()));
    // A área observada vai da base do cabeçalho até a linha de leitura: o observador avisa quando o topo de uma seção
    // cruza a linha (nos dois sentidos), e a escolha da atual usa a posição de todas. Recriado se a janela mudar.
    let observador;
    const observar = () => {
      observador?.disconnect();
      const baixo = Math.max(0, Math.round(window.innerHeight - linha()));
      observador = new IntersectionObserver(atualizar, { rootMargin: `-${Math.round(faixa())}px 0px -${baixo}px 0px` });
      alvos.forEach(a => observador.observe(a));
      atualizar();
    };
    observar();
    window.addEventListener('resize', observar);
    return () => { window.removeEventListener('resize', observar); observador.disconnect(); };
  }, [chave]);
  if (!secoes.length) return null;
  const lista = () => h('ul', null, secoes.map(([href, nome]) =>
    h('li', { key: href }, h('a', { href, 'aria-current': atual === href ? 'location' : undefined }, nome))));
  return h('nav', { className: 'nesta-pagina', 'aria-label': rotulo },
    h('div', { className: 'nesta-pagina-lateral' }, h('p', { className: 'nesta-pagina-titulo', 'aria-hidden': true }, rotulo), lista()),
    h(Revelar, { rotulo: [rotulo, h('span', { key: 's', className: 'seta', 'aria-hidden': true })], id: 'indice-painel',
      className: 'nesta-pagina-celular' }, lista()));
}
