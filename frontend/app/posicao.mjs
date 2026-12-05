// Posição pessoal: a quantidade de cotas fica só no navegador (localStorage). Nada daqui vai ao servidor, à URL ou a
// log; o armazenamento é recebido como parâmetro para os testes usarem um simulado.
export const CHAVE = 'deolho-fundo:rura11:cotas';
const MAXIMO = 1e9;

/**
 * Quantidade de cotas digitada: inteiro positivo, com ou sem ponto de milhar ("1.250" ou "1250"). Cota de Fiagro em
 * bolsa não é fracionária; vírgula, sinal ou letra são recusados em vez de adivinhados.
 */
export function lerQuantidade(texto) {
  if (typeof texto !== 'string') return null;
  const t = texto.trim();
  if (!/^(\d{1,3}(\.\d{3})+|\d+)$/.test(t)) return null;
  const n = Number(t.replaceAll('.', ''));
  return Number.isSafeInteger(n) && n > 0 && n <= MAXIMO ? n : null;
}

export function carregarCotas(armazenamento) {
  try {
    return lerQuantidade(armazenamento?.getItem(CHAVE) ?? '');
  } catch {
    return null;
  }
}

/** Grava só o número, sem data nem identificação. Devolve se conseguiu (o navegador pode recusar). */
export function guardarCotas(armazenamento, quantidade) {
  if (!Number.isSafeInteger(quantidade) || quantidade <= 0 || quantidade > MAXIMO) return false;
  try {
    armazenamento.setItem(CHAVE, String(quantidade));
    return true;
  } catch {
    return false;
  }
}

export function apagarCotas(armazenamento) {
  try {
    armazenamento?.removeItem(CHAVE);
  } catch { /* nada guardado ou armazenamento indisponível: não há o que apagar */ }
}

const centavos = v => Math.round(v * 100) / 100;

/**
 * Valor da posição pela cota patrimonial e a parte dela, proporcional ao %PL impresso, em cada um dos devedores
 * recebidos e na parcela não detalhada do look-through. É uma proporção do patrimônio, não o que o cotista tem a
 * receber de cada devedor. Os percentuais vêm de documentos de datas diferentes, e cada parcela leva a sua.
 */
export function calcularPosicao({ cotas, cota, devedores = [], naoDetalhado = null }) {
  if (!Number.isSafeInteger(cotas) || cotas <= 0 || !Number.isFinite(cota?.valor) || cota.valor <= 0) return null;
  const valor = centavos(cotas * cota.valor);
  const parte = p => Number.isFinite(p) ? centavos(valor * p / 100) : null;
  return {
    cotas, valor, cota,
    devedores: devedores.filter(d => d && Number.isFinite(d.percentualPl))
      .map(d => ({ chave: d.chave, nome: d.nome, percentualPl: d.percentualPl, valor: parte(d.percentualPl) })),
    naoDetalhado: naoDetalhado && Number.isFinite(naoDetalhado.percentualDoPl)
      ? { ...naoDetalhado, valor: parte(naoDetalhado.percentualDoPl) } : null,
  };
}
