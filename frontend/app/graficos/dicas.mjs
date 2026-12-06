// Camada de dica dos gráficos, no navegador: a caixa com o valor no hover e no foco de teclado. Uma só para a página
// inteira, por delegação de eventos no document; os gráficos continuam sendo SVG do servidor e só trazem
// data-atributos (figura.mjs: ATRIBUTOS_COM_DICA, dica, Acerto, mira). Sem este arquivo o gráfico fica igual, e a
// tabela equivalente de cada figura continua sendo o caminho para todos os números.
//
// Texto entra na caixa só por textContent: título e rótulos vêm de nomes de devedor e de documento, dado de fora.
// As funções puras de cima são testadas em node:test (dicas.test.mjs); ligarDicas é a parte que mexe no DOM.

const COR_PERMITIDA = /^var\(--cor-[a-z0-9-]+\)$/;

/** data-dica-linhas → [{ valor, rotulo, cor }]. JSON inválido ou fora do formato vira lista vazia; cor só var(--cor-…). */
export function lerLinhas(texto) {
  let bruto;
  try { bruto = JSON.parse(texto ?? '[]'); } catch { return []; }
  if (!Array.isArray(bruto)) return [];
  return bruto.filter(l => Array.isArray(l) && typeof l[0] === 'string').map(([valor, rotulo, cor]) => ({
    valor, rotulo: typeof rotulo === 'string' ? rotulo : '',
    cor: typeof cor === 'string' && COR_PERMITIDA.test(cor) ? cor : null,
  }));
}

/** Grupos na ordem em que aparecem, sem repetir (a ordem das setas do teclado). */
export function gruposEmOrdem(grupos) {
  return [...new Set(grupos.filter(g => typeof g === 'string' && g !== ''))];
}

/** Próximo índice para a tecla, ou null se a tecla não navega. Não dá a volta: no fim, fica no fim. */
export function proximoIndice(atual, tecla, total) {
  if (total <= 0) return null;
  const i = Number.isInteger(atual) && atual >= 0 && atual < total ? atual : 0;
  switch (tecla) {
    case 'ArrowRight': case 'ArrowDown': return Math.min(total - 1, i + 1);
    case 'ArrowLeft': case 'ArrowUp': return Math.max(0, i - 1);
    case 'Home': return 0;
    case 'End': return total - 1;
    default: return null;
  }
}

/**
 * Onde pôr a caixa (left, top em px da janela): à direita da âncora, senão à esquerda, senão embaixo, senão em cima;
 * e sempre dentro da janela. A âncora é o ponteiro (um ponto) ou o retângulo das marcas do alvo.
 */
export function posicionar({ ancora, caixa, janela, margem = 12 }) {
  const cabeX = x => x >= margem / 2 && x + caixa.largura <= janela.largura - margem / 2;
  const cabeY = y => y >= margem / 2 && y + caixa.altura <= janela.altura - margem / 2;
  const prender = (v, max) => Math.max(margem / 2, Math.min(v, max - margem / 2));
  const yLado = prender(ancora.top, janela.altura - caixa.altura);
  const candidatos = [
    { left: ancora.right + margem, top: yLado },
    { left: ancora.left - margem - caixa.largura, top: yLado },
    { left: prender(ancora.left, janela.largura - caixa.largura), top: ancora.bottom + margem },
    { left: prender(ancora.left, janela.largura - caixa.largura), top: ancora.top - margem - caixa.altura },
  ];
  const escolhido = candidatos.find(c => cabeX(c.left) && cabeY(c.top)) ?? candidatos[0];
  return { left: prender(escolhido.left, janela.largura - caixa.largura), top: prender(escolhido.top, janela.altura - caixa.altura) };
}

/** A frase da dica para leitor de tela (só no foco de teclado): "Hohl: 5,0% do PL; R$ 82,3 mi no Relatório Gerencial". */
export function textoCorrido(titulo, linhas) {
  return `${titulo}: ` + linhas.map(l => [l.valor, l.rotulo].filter(Boolean).join(' ')).join('; ');
}

const TECLAS = new Set(['ArrowRight', 'ArrowDown', 'ArrowLeft', 'ArrowUp', 'Home', 'End']);

/**
 * Liga a camada de dica no documento. Devolve a função que desliga (o efeito do componente de cliente a chama ao
 * desmontar). Pointer events cobrem mouse, caneta e toque; o toque mostra a dica do alvo tocado.
 */
export function ligarDicas(doc) {
  const janela = doc.defaultView;
  const caixa = doc.createElement('div');
  caixa.className = 'gf-dica';
  caixa.hidden = true;
  caixa.setAttribute('aria-hidden', 'true'); // a voz abaixo é que fala, e só no teclado
  const voz = doc.createElement('div');
  voz.className = 'gf-dica-voz';
  voz.setAttribute('aria-live', 'polite');
  doc.body.append(caixa, voz);

  const indicePorSvg = new WeakMap();
  let ativo = null; // { svg, grupo, teclado }

  const doGrupo = (svg, grupo) => [...svg.querySelectorAll('[data-dica-grupo]')]
    .filter(e => e.getAttribute('data-dica-grupo') === grupo);
  const alvoDoGrupo = (svg, grupo) => doGrupo(svg, grupo).find(e => e.hasAttribute('data-dica-linhas')) ?? null;
  const grupos = svg => gruposEmOrdem([...svg.querySelectorAll('.gf-alvo')].map(e => e.getAttribute('data-dica-grupo')));

  function apagar() {
    if (!ativo) return;
    ativo.svg.classList.remove('gf-com-dica');
    for (const e of ativo.svg.querySelectorAll('.gf-ativo')) e.classList.remove('gf-ativo');
    ativo = null;
    caixa.hidden = true;
  }

  function preencher(titulo, linhas) {
    const filhos = [];
    if (titulo) {
      const t = doc.createElement('div');
      t.className = 'gf-dica-titulo';
      t.textContent = titulo;
      filhos.push(t);
    }
    for (const l of linhas) {
      const linha = doc.createElement('div');
      linha.className = 'gf-dica-linha';
      if (l.cor) {
        const chave = doc.createElement('span');
        chave.className = 'gf-dica-chave';
        chave.style.setProperty('--gf-chave', l.cor);
        linha.append(chave);
      }
      const valor = doc.createElement('strong');
      valor.textContent = l.valor;
      linha.append(valor);
      if (l.rotulo) {
        const rotulo = doc.createElement('span');
        rotulo.textContent = l.rotulo;
        linha.append(' ', rotulo);
      }
      filhos.push(linha);
    }
    caixa.replaceChildren(...filhos);
  }

  function retanguloDasMarcas(svg, grupo, alvo) {
    const marcas = doGrupo(svg, grupo).filter(e => e.hasAttribute('data-marca') || e.classList.contains('gf-mira'));
    const rets = (marcas.length ? marcas : [alvo]).map(e => e.getBoundingClientRect()).filter(r => r.width || r.height);
    if (!rets.length) return alvo.getBoundingClientRect();
    return { left: Math.min(...rets.map(r => r.left)), right: Math.max(...rets.map(r => r.right)),
      top: Math.min(...rets.map(r => r.top)), bottom: Math.max(...rets.map(r => r.bottom)) };
  }

  function mostrar(svg, grupo, ponto, teclado) {
    const alvo = alvoDoGrupo(svg, grupo);
    if (!alvo) { apagar(); return; }
    if (!ativo || ativo.svg !== svg || ativo.grupo !== grupo || ativo.teclado !== teclado) {
      apagar();
      svg.classList.add('gf-com-dica');
      for (const e of doGrupo(svg, grupo)) e.classList.add('gf-ativo');
      const titulo = alvo.getAttribute('data-dica-titulo') ?? '';
      const linhas = lerLinhas(alvo.getAttribute('data-dica-linhas'));
      preencher(titulo, linhas);
      if (teclado) voz.textContent = textoCorrido(titulo, linhas);
      ativo = { svg, grupo, teclado };
      const lista = grupos(svg);
      indicePorSvg.set(svg, lista.indexOf(grupo));
    }
    caixa.hidden = false;
    const ancora = ponto ? { left: ponto.x, right: ponto.x, top: ponto.y, bottom: ponto.y } : retanguloDasMarcas(svg, grupo, alvo);
    const { left, top } = posicionar({ ancora, caixa: { largura: caixa.offsetWidth, altura: caixa.offsetHeight },
      janela: { largura: janela.innerWidth, altura: janela.innerHeight } });
    caixa.style.left = `${Math.round(left)}px`;
    caixa.style.top = `${Math.round(top)}px`;
  }

  function aoMoverPonteiro(e) {
    const el = e.target instanceof janela.Element ? e.target.closest('[data-dica-grupo]') : null;
    const svg = el?.closest('svg[data-dicas]');
    if (el && svg) mostrar(svg, el.getAttribute('data-dica-grupo'), { x: e.clientX, y: e.clientY }, false);
    else if (ativo && !ativo.teclado) apagar();
  }

  function aoFocar(e) {
    const svg = e.target;
    if (!(svg instanceof janela.Element) || !svg.matches('svg[data-dicas]')) return;
    const lista = grupos(svg);
    if (!lista.length) return;
    const i = indicePorSvg.get(svg);
    mostrar(svg, lista[Number.isInteger(i) && i >= 0 && i < lista.length ? i : 0], null, true);
  }

  function aoDesfocar(e) {
    if (ativo?.teclado && e.target === ativo.svg) apagar();
  }

  function aoTeclar(e) {
    if (e.key === 'Escape') { apagar(); return; } // a dica some com Esc (WCAG 1.4.13)
    const svg = doc.activeElement;
    if (!TECLAS.has(e.key) || !(svg instanceof janela.Element) || !svg.matches('svg[data-dicas]')) return;
    const lista = grupos(svg);
    const i = proximoIndice(indicePorSvg.get(svg), e.key, lista.length);
    if (i === null) return;
    e.preventDefault();
    mostrar(svg, lista[i], null, true);
  }

  function aoRolar() {
    if (!ativo) return;
    if (ativo.teclado) mostrar(ativo.svg, ativo.grupo, null, true);
    else apagar();
  }

  doc.addEventListener('pointermove', aoMoverPonteiro);
  doc.addEventListener('pointerdown', aoMoverPonteiro);
  doc.addEventListener('focusin', aoFocar);
  doc.addEventListener('focusout', aoDesfocar);
  doc.addEventListener('keydown', aoTeclar);
  janela.addEventListener('scroll', aoRolar, { passive: true, capture: true });
  janela.addEventListener('resize', aoRolar);
  return function desligar() {
    apagar();
    doc.removeEventListener('pointermove', aoMoverPonteiro);
    doc.removeEventListener('pointerdown', aoMoverPonteiro);
    doc.removeEventListener('focusin', aoFocar);
    doc.removeEventListener('focusout', aoDesfocar);
    doc.removeEventListener('keydown', aoTeclar);
    janela.removeEventListener('scroll', aoRolar, { capture: true });
    janela.removeEventListener('resize', aoRolar);
    caixa.remove();
    voz.remove();
  };
}
