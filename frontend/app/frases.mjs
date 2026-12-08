// Contagem de frases e palavras do texto corrido (docs/ROTEIRO-leitura.md, Etapa 4: "uma frase com mais de 30
// palavras vira duas"). Pura: o teste (node --test) e o script de leitura do CI (scripts/leitura.mjs, sobre o texto
// de p, li, dd, figcaption e summary da página no navegador) usam a mesma função.

/** Limite que o CI cobra (frase acima disso falha) e alvo de redação (até 25 palavras). */
export const LIMITE_PALAVRAS = 30;
export const ALVO_PALAVRAS = 25;

// Fim de frase: ponto, exclamação ou interrogação seguidos de espaço e de letra maiúscula, aspas, parêntese ou
// número. Abreviações comuns do site ("pp. 2", "p. 3", "n. 5", "art. 4", "S.A. e", "Ltda.") não terminam frase.
const ABREVIACAO = /(?:^|\s)(?:pp?|n|nº|art|arts|inc|al|ex|aprox|cf|vs|Sr|Sra|Dr|Dra)\.$/i;

/** Divide um bloco de texto em frases. */
export function frases(texto) {
  const plano = String(texto ?? '').replace(/\s+/g, ' ').trim();
  if (!plano) return [];
  const partes = [];
  let inicio = 0;
  const fim = /[.!?…](?:["”’)]*)\s+(?=["“(]?[\p{Lu}\d])/gu;
  let m;
  while ((m = fim.exec(plano))) {
    const ate = m.index + m[0].trimEnd().length;
    if (ABREVIACAO.test(plano.slice(inicio, ate))) continue;
    partes.push(plano.slice(inicio, ate).trim());
    inicio = m.index + m[0].length;
  }
  partes.push(plano.slice(inicio).trim());
  return partes.filter(f => /[\p{L}\d]/u.test(f));
}

/** Palavras de uma frase: sequências com ao menos uma letra ou dígito ("R$ 1,2 mi" são duas: "1,2" e "mi"). */
export function palavras(frase) {
  return String(frase ?? '').split(/\s+/).filter(p => /[\p{L}\d]/u.test(p)).length;
}

/** Frases acima do limite, com o número de palavras: [{ frase, palavras }]. */
export function frasesLongas(textos, limite = LIMITE_PALAVRAS) {
  const longas = [];
  for (const t of [].concat(textos)) {
    for (const f of frases(t)) {
      const n = palavras(f);
      if (n > limite) longas.push({ frase: f, palavras: n });
    }
  }
  return longas;
}
