// Regra "nenhum número sem fonte na tela" (docs/ROTEIRO-itausa.md, fase I10), usada por verificar-itausa.mjs: cada
// valor em R$ ou em % no main precisa ter, perto dele, a fonte (linha "Fonte"/"Quadro"/"Documento" com link, a
// referência das fichas, um link para o documento) ou a fórmula do cálculo. "Perto" é o menor bloco que contém o
// número (item de lista, linha de tabela, par termo/definição, parágrafo, figura); se ele não tiver fonte, vale a fonte
// declarada logo antes ou logo depois do bloco maior (a tabela, a lista ou o quadro, até quatro irmãos), como em "Documento: …" abaixo de
// uma tabela que vem toda do mesmo arquivo. Um cálculo do site, rotulado "cálculo", passa se a seção mostra a fonte
// das entradas. Texto que só repete a regra ou explica um termo é marcado com data-sem-fonte e o
// motivo, e fica de fora: a marcação é explícita e aparece na revisão.
export const NUMERO = /(?:[−-]?R\$\s?[−-]?\d[\d.,]*(?:\s?(?:mi|bi|mil))?)|(?:[−+]?\d[\d.,]*\s?%)/g;

/** Roda no navegador: devolve [{ numero, trecho }] dos números sem fonte por perto. */
export function procurarNoNavegador() {
  const NUM = /(?:[−-]?R\$\s?[−-]?\d[\d.,]*(?:\s?(?:mi|bi|mil))?)|(?:[−+]?\d[\d.,]*\s?%)/g;
  const FONTE = '.z-itausa-origem, .z-itausa-formula, .ita-ref, .linha-fonte, a[href^="http"], a[href^="/itausa/"], details.origem, [data-origem="api"]';
  const BLOCO = 'li, tr, dl > div, dd, p, figcaption, figure, summary';
  const MAIOR = 'table, .table-wrap, dl, ul, ol, figure, details';
  const temFonte = e => !!e && (e.matches(FONTE) || !!e.querySelector(FONTE));
  // a fonte declarada logo antes ou logo depois do bloco (até quatro irmãos), como "Documento: …" junto da tabela
  const depois = maior => {
    for (const lado of ['nextElementSibling', 'previousElementSibling']) {
      let irmao = maior[lado];
      for (let i = 0; irmao && i < 4; i++, irmao = irmao[lado]) if (temFonte(irmao)) return true;
    }
    return false;
  };
  // cálculo do site, rotulado como tal, numa seção que mostra as fontes das entradas
  const calculoComEntradas = bloco => !!bloco.querySelector('.z-itausa-estado') && temFonte(bloco.closest('section'));
  const achados = [];
  const main = document.querySelector('main');
  const caminhante = document.createTreeWalker(main, NodeFilter.SHOW_TEXT);
  for (let n = caminhante.nextNode(); n; n = caminhante.nextNode()) {
    const texto = n.textContent;
    const numeros = texto.match(NUM);
    if (!numeros) continue;
    const pai = n.parentElement;
    if (!pai || pai.closest('[data-sem-fonte], nav, h1, h2, h3, h4, .so-leitor, [hidden], svg')) continue;
    if (pai.closest(FONTE)) continue;
    const bloco = pai.closest(BLOCO) ?? pai;
    if (temFonte(bloco) || calculoComEntradas(bloco)) continue;
    let ok = false;
    for (let m = bloco.closest(MAIOR); m && !ok; m = m.parentElement?.closest(MAIOR)) ok = temFonte(m) || depois(m);
    if (!ok && depois(bloco)) ok = true;
    // o pedaço da seção que contém o número (o quadro com a tabela, por exemplo) e a fonte logo ao lado dele
    const secao = bloco.closest('section');
    if (!ok && secao) {
      let filho = bloco;
      while (filho.parentElement && filho.parentElement !== secao) filho = filho.parentElement;
      if (filho.parentElement === secao) ok = depois(filho);
    }
    if (!ok) achados.push({ numero: numeros[0], trecho: (bloco.innerText ?? texto).replace(/\s+/g, ' ').slice(0, 140) });
  }
  return achados;
}
