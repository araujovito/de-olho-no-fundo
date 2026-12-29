// Medição comum aos testes de navegador dos FIIs de papel: o tamanho, em px de TELA, de todo texto dos gráficos à
// vista. O texto do SVG é desenhado em unidades do viewBox e encolhe com a figura: o tamanho que o leitor vê é o
// font-size computado vezes a largura do SVG na tela sobre a largura do viewBox.
import assert from 'node:assert/strict';

/** Menor texto que um gráfico pode ter na tela, em px (regra do boletim: texto de 12 px ou mais). */
export const TEXTO_MINIMO = 12;

/** Roda na página: [{ grafico, texto, px }] de cada <text> à vista dentro de figure.gf (ou do seletor dado). */
export const textosDosGraficos = (pagina, seletor = 'figure.gf') => pagina.$$eval(seletor + ' svg', svgs => svgs.flatMap(svg => {
  const caixa = svg.getBoundingClientRect();
  if (!caixa.width || !svg.viewBox.baseVal.width) return []; // a versão que o CSS escondeu
  const escala = caixa.width / svg.viewBox.baseVal.width;
  return [...svg.querySelectorAll('text')].map(t => ({ grafico: svg.closest('figure')?.dataset.grafico ?? '',
    texto: t.textContent.trim().slice(0, 40), px: parseFloat(getComputedStyle(t).fontSize) * escala,
    // quanto o texto passa da borda do desenho, para os lados (o SVG deixa vazar; a página não pode rolar por isso)
    vaza: Math.max(0, caixa.left - t.getBoundingClientRect().left, t.getBoundingClientRect().right - caixa.right) }));
}));

/**
 * Falha se algum texto de gráfico à vista tem menos de TEXTO_MINIMO px de tela ou sai mais de 2 px da figura.
 * `minimo`: quantos textos a página tem de ter (para a asserção não passar por falta de gráfico). Devolve o menor.
 */
export async function conferirTextoDosGraficos(pagina, onde, { minimo = 1, seletor } = {}) {
  const textos = await textosDosGraficos(pagina, seletor);
  assert.ok(textos.length >= minimo, `${onde}: ${textos.length} textos de gráfico à vista, esperava pelo menos ${minimo}`);
  const pequenos = textos.filter(t => t.px < TEXTO_MINIMO - 0.01);
  assert.deepEqual(pequenos.map(t => `${t.grafico}: "${t.texto}" com ${t.px.toFixed(1)} px`), [], `${onde}: texto de gráfico abaixo de ${TEXTO_MINIMO} px`);
  const fora = textos.filter(t => t.vaza > 2);
  assert.deepEqual(fora.map(t => `${t.grafico}: "${t.texto}" sai ${t.vaza.toFixed(0)} px`), [], `${onde}: texto de gráfico fora da figura`);
  return Math.min(...textos.map(t => t.px));
}
