import { linkPagina, ordenar } from './devedores.mjs';
import { DACALDA_CARTA_NOVEMBRO } from './rura-cartas.mjs';

export const relatorios = Object.freeze({
  '2026-09': 1350030,
  '2026-10': 1385016,
  [DACALDA_CARTA_NOVEMBRO.mes]: DACALDA_CARTA_NOVEMBRO.documentoId,
});

export const baseDosCasos = '2026-10';

export const situacoes = Object.freeze({
  execucao: 'Execução informada',
  pagamentos: 'Retomada informada em setembro',
  encerrado: 'Encerrado no fundo, segundo a gestora',
  reestruturacao: 'Reestruturação',
  garantia: 'Recuperação pela garantia',
});

const fato = (mes, texto) => ({ mes, texto, fonte: linkPagina({ documentoId: relatorios[mes], pagina: 4 }) });

// Casos nomeados nas cartas, não uma lista completa de provisionados. Não extrapolar o teor das fontes.
export const casos = [
  {
    id: 'leal', nome: 'Grupo Leal', situacao: 'execucao', uf: 'BA', instrumento: 'CRA',
    garantia: 'Alienação fiduciária de imóvel rural',
    posicoes: [{ valor: 28.2, pl: 1.7 }],
    fatos: [
      fato('2026-09', 'A gestora informou atraso de juros e aplicação de provisão.'),
      fato('2026-10', 'A gestora informou que iniciou medidas de execução após a falta de pagamento de uma parcela de juros.'),
    ],
    acompanhar: 'Confirmar número e tribunal antes de acompanhar autos. Conferir recebimentos, acordo e situação da garantia na próxima divulgação.',
  },
  {
    id: 'dacalda', nome: 'Dacalda', situacao: 'encerrado', uf: 'PR', instrumento: 'CRA',
    garantia: 'Alienação fiduciária de imóvel rural',
    posicoes: [{ valor: 8.3, pl: 0.5 }],
    fatos: [
      fato('2026-09', 'A carta registrou atraso, aplicação de provisão e pagamento dos juros devidos no início de outubro.'),
      fato('2026-10', 'A gestora registrou pagamento de juros e amortização; naquela data, o caso seguia em acompanhamento.'),
      DACALDA_CARTA_NOVEMBRO,
    ],
    acompanhar: DACALDA_CARTA_NOVEMBRO.limite,
  },
  {
    id: 'portal-agro', nome: 'Portal Agro', situacao: 'reestruturacao', uf: 'PA e MA', instrumento: 'Cotas de Fiagro',
    garantia: 'Terras, como descrito no relatório',
    posicoes: [{ valor: 5.9, pl: 0.4 }, { valor: 0.8, pl: 0.0 }],
    notaPosicao: {
      texto: 'A carta de 10/2026 imprime duas linhas com esse nome: R$ 5,9 mi na p. 11 e R$ 0,8 mi na p. 12 (R$ 6,7 mi somadas). A de 09/2026 também imprimia duas (R$ 15,2 mi e R$ 5,8 mi). A carta não explica a mudança dos valores.',
      fonte: linkPagina({ documentoId: relatorios['2026-09'], pagina: 11 }),
    },
    fatos: [
      fato('2026-09', 'A carta apontou uma solução de reestruturação pela troca da dívida por ativos reais.'),
      fato('2026-10', 'O Fiagro Jatobá arrematou as unidades produtivas. A gestão disse que aguardava as cartas de arrematação para consolidar os imóveis.'),
    ],
    acompanhar: 'Confirmar expedição das cartas, transferência dos imóveis e dinheiro recuperado. Arrematação não é recebimento.',
  },
  {
    id: 'consentini', nome: 'Operação Consentini', situacao: 'garantia', uf: 'GO e TO', instrumento: 'Cotas de Fiagro',
    garantia: 'Terras, como descrito no relatório',
    posicoes: [{ valor: 50.2, pl: 3.1 }, { valor: 11.8, pl: 0.7 }],
    fatos: [
      fato('2026-09', 'A gestora informou recebimento de metade da fazenda em dação e posse do imóvel inteiro.'),
      fato('2026-10', 'A gestora informou que os leilões terminaram sem compradores e que segue com a adjudicação da outra metade em nome do Fiagro TPUO.'),
    ],
    acompanhar: 'Conferir conclusão da adjudicação, alienação e caixa recebido. As cotas de Fiagro não são a antiga posição em CRA.',
  },
  {
    id: 'lot', nome: 'José Domingos Lot', situacao: 'pagamentos', uf: 'SP e MS', instrumento: 'CRA',
    garantia: 'Alienação fiduciária de terras, como descrito no relatório',
    posicoes: [{ valor: 40.4, pl: 2.5 }],
    fatos: [fato('2026-09', 'A carta informou que o fluxo de pagamentos havia sido retomado.')],
    acompanhar: 'A carta de outubro não individualiza o caso. A ata posterior sobre o atraso de novembro está no Radar de crédito.',
  },
];

export const fonteDaPosicao = linkPagina({ documentoId: relatorios[baseDosCasos], pagina: 11 });

/** Ordenação por impacto declarado, nunca por probabilidade. Mantém lacunas visíveis. */
export function linhasDoPainel(exposicao) {
  if (!Array.isArray(exposicao?.devedores)) return [];
  return ordenar(exposicao.devedores).map(d => ({
    ...d,
    // O vínculo do trimestre anterior permanece na ficha detalhada, não vira emissor atual.
    ativosDoMes: exposicao.ligacao?.mesmoMes === true ? (d.ativosNaCda ?? []) : [],
    // Uma entrada por página distinta, com o número da página para o rótulo do link.
    fontes: [...new Map((d.linhas ?? []).map(l => [linkPagina(l.origem), l.origem?.pagina]).filter(([url]) => url))]
      .map(([url, pagina]) => ({ url, pagina: Number.isSafeInteger(pagina) ? pagina : null })),
  }));
}
