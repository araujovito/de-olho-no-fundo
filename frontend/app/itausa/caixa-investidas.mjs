// Retrato documental da controladora, não uma série histórica nem dado estimado.
// As páginas são as do PDF publicado no RI (98 páginas), não da versão exportada pela CVM.
const PDF_RI = 'https://filemanager-cdn.mziq.com/published/afd9200b-9b01-4d1c-bdd9-9b2c1e9b3b4d/ef6eda31-91e8-4bc5-829e-a33b244f4ead';
const sha256 = '165de1a4f074fcd20f8d73d9581e14bfe5026ae4822f01f2ebfaefe8aad1e0d5';
const origem = (pagina, rotulo) => ({
  arquivo: 'dci-itausa-3t26-ri.pdf', documento: '162174', versao: 1, entregaEm: '2026-11-09',
  pagina, rotulo, url: PDF_RI, sha256,
});
export const FONTES_CAIXA_INVESTIDAS = Object.freeze({
  caixa: origem(61, 'Itaúsa, nota 8 · controladora'),
  resultado: origem(67, 'Itaúsa, nota 12.2 · controladora'),
  dfc: origem(15, 'Itaúsa, fluxo de caixa individual · conta 6.02.07'),
  gerencial: origem(36, 'gerencial, RI'),
  naoRecorrentes: origem(35, 'gerencial, RI'),
  aegea: origem(31, 'gerencial, RI'),
});

// Caixa: recebimentos da nota 8, apresentados como entrada, embora sejam baixas do saldo a receber na nota.
// Resultado: "Resultado de participação societária", nota 12.2; não é o lucro total da investida.
// IUPAR e Itaú direto são linhas não sobrepostas na DFC individual. Não trazer a cifra combinada como uma terceira linha.
const linha = (id, nome, setor, caixa, resultado, detalhe) => ({ id, nome, setor, caixa, resultado, detalhe });
export const CAIXA_INVESTIDAS_9M26 = Object.freeze({
  inicio: '2026-01-01',
  fim: '2026-09-30',
  periodo: '9M26',
  escopo: 'Controladora',
  linhas: [
    linha('itau-unibanco', 'Itaú Unibanco (direto)', 'financeiro', 2260, 7163),
    linha('iupar', 'IUPAR', 'financeiro', 1809, 6131, 'Participação indireta no Itaú Unibanco.'),
    linha('itautec', 'Itautec', 'naoFinanceiro', 911, 871, 'Linha separada da carteira operacional.'),
    linha('nts', 'NTS', 'naoFinanceiro', 280, null, 'É um ativo financeiro. Não entra no resultado da participação.'),
    linha('motiva', 'Motiva', 'naoFinanceiro', 138, 271),
    linha('copa-energia', 'Copa Energia', 'naoFinanceiro', 78, 316),
    linha('alpargatas', 'Alpargatas', 'naoFinanceiro', 26, 143),
    linha('aegea', 'Aegea', 'naoFinanceiro', 1, 190),
    linha('dexco', 'Dexco', 'naoFinanceiro', null, -46, 'A nota de recebimentos não traz valor numérico.'),
  ],
  dfc: 5503,
  resultadoNota: 15039,
  gerencial: { total: 5564, financeiro: 4069, naoFinanceiro: 1495 },
  efeitosNoResultado: [
    { id: 'itautec-extra', nome: 'Itautec', valor: 851, classificacao: 'Não recorrente no RI',
      detalhe: 'Resultado de processos judiciais e administrativos.', fonte: 'naoRecorrentes' },
    { id: 'motiva-ganhos', nome: 'Motiva', valor: 356, classificacao: 'Não recorrente no RI',
      detalhe: 'Ganho na concessão Fernão Dias e na venda de aeroportos.', fonte: 'naoRecorrentes' },
    { id: 'motiva-baixa', nome: 'Motiva', valor: -224, classificacao: 'Não recorrente no RI',
      detalhe: 'Baixa contábil ligada à venda de aeroportos.', fonte: 'naoRecorrentes' },
    { id: 'aegea-capital', nome: 'Aegea', valor: 275, classificacao: 'Incluído no recorrente do RI',
      detalhe: 'Efeito da capitalização no resultado de equivalência, não um recebimento de proventos.', fonte: 'aegea' },
  ],
});

const valorValido = v => v === null || Number.isSafeInteger(v);
const soma = (linhas, chave) => linhas.reduce((total, l) => total + (l[chave] ?? 0), 0);

export function conferirCaixaInvestidas(d = CAIXA_INVESTIDAS_9M26) {
  if (d.escopo !== 'Controladora' || d.inicio !== '2026-01-01' || d.fim !== '2026-09-30' ||
      !d.linhas.length || new Set(d.linhas.map(l => l.id)).size !== d.linhas.length ||
      d.linhas.some(l => !['financeiro', 'naoFinanceiro'].includes(l.setor) ||
        !valorValido(l.caixa) || l.caixa < 0 || !valorValido(l.resultado))) return null;
  const financeiro = soma(d.linhas.filter(l => l.setor === 'financeiro'), 'caixa');
  const naoFinanceiro = soma(d.linhas.filter(l => l.setor === 'naoFinanceiro'), 'caixa');
  const total = financeiro + naoFinanceiro;
  const resultado = soma(d.linhas, 'resultado');
  if (total !== d.dfc || resultado !== d.resultadoNota ||
      d.gerencial.financeiro + d.gerencial.naoFinanceiro !== d.gerencial.total) return null;
  return {
    financeiro, naoFinanceiro, total, resultado,
    diferencaFinanceira: d.gerencial.financeiro - financeiro,
    diferencaNaoFinanceira: d.gerencial.naoFinanceiro - naoFinanceiro,
    diferencaTotal: d.gerencial.total - total,
  };
}
