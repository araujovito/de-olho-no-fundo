// O navegador rola até o elemento, mas não desconta a célula sticky que o cobre.
// A diferença é aplicada só à região horizontal, sem tocar no foco ou no scroll da página.
export function deslocamentoFoco(alvo, limite, fixa, margem = 4) {
  const esquerda = Math.max(limite.left, fixa.right) + margem;
  const direita = limite.right - margem;
  if (direita <= esquerda) return 0;
  // Se o link não cabe inteiro, prioriza o início do texto. Não oscila entre as duas pontas.
  if (alvo.right - alvo.left > direita - esquerda) return alvo.left - esquerda;
  if (alvo.left < esquerda) return alvo.left - esquerda;
  if (alvo.right > direita) return alvo.right - direita;
  return 0;
}

export function revelarFocoTabela(elemento) {
  const regiao = elemento.closest('.table-wrap');
  const celula = elemento.closest('td,th');
  const fixa = celula?.parentElement?.querySelector(':scope > .fixa');
  if (!regiao || !fixa || fixa === celula || fixa.contains(elemento)
      || fixa.closest('.table-wrap') !== regiao || regiao.scrollWidth <= regiao.clientWidth
      || getComputedStyle(fixa).position !== 'sticky') return;
  const caixa = regiao.getBoundingClientRect();
  const esquerda = caixa.left + regiao.clientLeft;
  const limite = { left: Math.max(0, esquerda), right: Math.min(innerWidth, esquerda + regiao.clientWidth) };
  const delta = deslocamentoFoco(elemento.getBoundingClientRect(), limite, fixa.getBoundingClientRect());
  if (delta) regiao.scrollLeft += delta;
}

export function ligarFocoTabelas(doc) {
  let quadro;
  const mover = ({ target }) => {
    if (!(target instanceof Element) || !target.matches(':focus-visible') || !target.closest('.table-wrap')) return;
    cancelAnimationFrame(quadro);
    revelarFocoTabela(target);
    // Mede após o scroll nativo de Tab/Shift+Tab; não intercepta teclas nem cliques.
    quadro = requestAnimationFrame(() => {
      if (doc.activeElement === target) revelarFocoTabela(target);
    });
  };
  doc.addEventListener('focusin', mover);
  return () => { doc.removeEventListener('focusin', mover); cancelAnimationFrame(quadro); };
}
