export const PADRAO = Object.freeze({ inicial: 0, aporte: 500, anos: 30, taxa: 8 });
export const CAMPOS = Object.freeze(['inicial', 'aporte', 'anos', 'taxa']);
const dinheiro = n => Number.isFinite(n) && n >= 0 && n <= 1e9;
export function calcular({ inicial, aporte, anos, taxa }) {
  if (!dinheiro(inicial) || !dinheiro(aporte) || !Number.isInteger(anos) || anos < 0 || anos > 50 ||
      !Number.isFinite(taxa) || taxa <= -100 || taxa > 100)
    throw RangeError('Use valores de R$ 0 a R$ 1 bilhão, prazo inteiro de 0 a 50 anos e taxa maior que -100% até 100%.');
  const log = Math.log1p(taxa / 100) / 12;
  const i = Math.expm1(log);
  const ponto = ano => {
    const n = ano * 12;
    const aportes = inicial + aporte * n;
    const saldo = i === 0 ? aportes : inicial * Math.exp(n * log) + aporte * Math.expm1(n * log) / i;
    if (!Number.isFinite(saldo)) throw RangeError('Resultado fora do intervalo numérico.');
    return { ano, aportes, saldo, rendimentos: saldo - aportes };
  };
  const tabela = Array.from({length: anos + 1}, (_, ano) => ponto(ano));
  return { ...tabela.at(-1), tabela };
}
export function lerCampos(obj) {
  return Object.fromEntries(CAMPOS.map(k => {
    const v = obj[k];
    return [k, typeof v === 'string' && /^-?\d+(?:\.\d+)?$/.test(v.trim()) ? Number(v) : typeof v === 'number' ? v : NaN];
  }));
}
export function parametrosCenario(obj) {
  const recebidos = CAMPOS.filter(k => Object.hasOwn(obj, k));
  if (!recebidos.length) return { valores: PADRAO, aviso: null };
  const valores = lerCampos({ ...PADRAO, ...Object.fromEntries(recebidos.map(k => [k, obj[k]])) });
  try { calcular(valores); return { valores, aviso: null }; }
  catch { return { valores: PADRAO, aviso: 'Parâmetros do link inválidos. Valores iniciais restaurados.' }; }
}
export function cenarioQuery(valores) {
  calcular(valores);
  return new URLSearchParams(CAMPOS.map(k => [k, String(valores[k])])).toString();
}
