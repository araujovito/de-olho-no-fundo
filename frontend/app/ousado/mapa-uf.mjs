// Grade de UFs (aproximação da posição no mapa do Brasil): [coluna, linha], 1 a 6 × 1 a 8.
export const GRADE = {
  RR: [2, 1], AP: [4, 1], AM: [2, 2], PA: [3, 2], MA: [4, 2], CE: [5, 2], RN: [6, 2],
  AC: [1, 3], RO: [2, 3], TO: [3, 3], PI: [4, 3], PE: [5, 3], PB: [6, 3],
  MT: [2, 4], GO: [3, 4], BA: [4, 4], SE: [5, 4], AL: [6, 4],
  MS: [2, 5], DF: [3, 5], MG: [4, 5], ES: [5, 5], SP: [3, 6], RJ: [4, 6], PR: [3, 7], SC: [3, 8], RS: [2, 8],
};
// Cada devedor entra em um único grupo. Não ratear uma posição entre UFs.
// Uma soma só é publicável se todos os percentuais do grupo estiverem informados.
export function agruparExposicaoUF(devedores) {
  const uma = new Map(), varias = new Map();
  const semUf = { somaConhecida: 0, n: 0, falta: 0 };
  const novo = () => ({ somaConhecida: 0, n: 0, falta: 0 });
  for (const d of devedores) {
    let grupo;
    if (!d.regioes?.length) grupo = semUf;
    else {
      const regiao = d.regioes.join(' / ');
      const alvo = Object.hasOwn(GRADE, regiao) ? uma : varias;
      grupo = alvo.get(regiao) ?? novo();
      alvo.set(regiao, grupo);
    }
    grupo.n++;
    if (Number.isFinite(d.percentualPl) && d.percentualPl >= 0) grupo.somaConhecida += d.percentualPl;
    else grupo.falta++;
  }
  const concluir = ({ somaConhecida, n, falta }) => ({
    soma: n > 0 && falta === 0 ? somaConhecida : null, n, falta,
  });
  const concluirMapa = mapa => new Map([...mapa].map(([k, v]) => [k, concluir(v)]));
  return { uma: concluirMapa(uma), varias: concluirMapa(varias), semUf: concluir(semUf) };
}
