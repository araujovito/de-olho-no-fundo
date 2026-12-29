// Carta do gestor do RURA11 de novembro/2026, p. 8. Unidade: milésimos de real por cota.
export const serieDividendo = [
  ['2025-12', 96, 110],
  ['2026-01', 115, 120],
  ['2026-02', 104, 120],
  ['2026-03', 127, 120],
  ['2026-04', 73, 113],
  ['2026-05', 104, 110],
  ['2026-06', 152, 110],
  ['2026-07', 74, 110],
  ['2026-08', 166, 105],
  ['2026-09', 43, 90],
  ['2026-10', 63, 100],
  ['2026-11', 136, 100],
].map(([mes, resultado, distribuido]) => ({ mes, resultado, distribuido }));

const carta = 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1407698';
export const fonteDividendo = { demonstracao: carta + '#page=8', comentario: carta + '#page=4' };

// Valores de outubro/novembro em décimos de milhão de reais; não são fluxos de caixa.
export const linhasContabeis = [
  { nome: 'Receita de CRA e CRI', valores: [143, 124], nota: 'Inclui marcação a mercado: ajustes ao preço de referência dos títulos.' },
  { nome: 'Receita das aplicações de caixa', valores: [9, 7], nota: 'É uma linha de receita, não o saldo de caixa do fundo.' },
  { nome: 'Outros resultados', valores: [-35, 93], nota: 'Derivativos, rendimentos de fundos do agronegócio e outros itens, sem valores separados.' },
  { nome: 'Despesas', valores: [-15, -14] },
  { nome: 'Provisão para perdas e ajustes', valores: [-2, 8], nota: 'Valor agregado, não o valor da reversão de Dacalda.' },
  { nome: 'Resultado contábil informado', valores: [101, 218] },
];

export const lucroContabilAcumuladoEmCentimosDeMilhao = 1764;

const dfAnual = 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1329258';

// Exercício de 01/07/2025 a 30/06/2026. Todos os valores em R$ mil, não por cota.
export const dividendoExercicioJunho26 = {
  inicio: '2025-07-01',
  fim: '2026-06-30',
  nota: {
    lucroContabil: 220235,
    ajustesLiquidos: -2999,
    baseDistribuicao: 217236,
    rendimentosDoExercicio: 215013,
    pagosDoExercicio: 197402,
    aPagarDoExercicio: 17611,
    fonte: dfAnual + '#page=52',
  },
  dfc: {
    caixaOperacionalLiquido: 214713,
    rendimentosPagos: 214212,
    pagamentosDoExercicioAnterior: 16810,
    rendimentoCRARecebido: 153164,
    amortizacaoCRAEmInvestimentos: 186364,
    fonte: dfAnual + '#page=10',
  },
  ressalva: dfAnual + '#page=2',
};

function indiceMensal(mes) {
  if (typeof mes !== 'string' || !/^\d{4}-(0[1-9]|1[0-2])$/.test(mes)) return null;
  const [ano, num] = mes.split('-').map(Number);
  return ano * 12 + num - 1;
}

const comValores = linha => Number.isSafeInteger(linha?.resultado) &&
  Number.isSafeInteger(linha?.distribuido) && linha.distribuido >= 0;

// Um mês ausente, duplicado ou incompleto não vira zero.
function recortarPeriodo(linhas, inicio, fim) {
  const de = indiceMensal(inicio);
  const ate = indiceMensal(fim);
  if (de === null || ate === null || ate < de) return null;
  const porMes = new Map();
  for (const linha of linhas) {
    const mes = indiceMensal(linha?.mes);
    if (mes === null || mes < de || mes > ate) continue;
    if (porMes.has(mes) || !comValores(linha)) return null;
    porMes.set(mes, linha);
  }
  if (porMes.size !== ate - de + 1) return null;
  return [...porMes.values()].sort((a, b) => a.mes.localeCompare(b.mes));
}

/** Soma um período inclusivo. Percentual é razão dos totais, não média mensal. */
export function resumirCobertura(linhas, inicio, fim) {
  const periodo = recortarPeriodo(linhas, inicio, fim);
  if (!periodo) return null;

  let resultado = 0;
  let distribuido = 0;
  for (const linha of periodo) {
    resultado += linha.resultado;
    distribuido += linha.distribuido;
  }
  return {
    resultado,
    distribuido,
    diferenca: resultado - distribuido,
    cobertura: distribuido > 0 ? resultado / distribuido : null,
  };
}

/** Diferenças em milésimos de real; comprimento dos dois lados usa a mesma escala. */
export function diferencasMensais(linhas, inicio, fim) {
  const periodo = recortarPeriodo(linhas, inicio, fim);
  if (!periodo) return null;
  const pontos = periodo.map(({ mes, resultado, distribuido }) => ({
    mes, diferenca: resultado - distribuido,
  }));
  let escala = 1; // Zero deve continuar sem barra, inclusive se todos os meses empatarem.
  let acima = 0;
  let abaixo = 0;
  for (const { diferenca } of pontos) {
    escala = Math.max(escala, Math.abs(diferenca));
    if (diferenca > 0) acima++;
    if (diferenca < 0) abaixo++;
  }
  return { pontos, escala, acima, abaixo };
}
