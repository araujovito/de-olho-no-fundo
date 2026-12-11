// Recorte conferido em 11/12/2026, não há consulta remota nesta página.
// Valores monetários de DFC em R$ mil (sinal original da CVM); release Aegea em R$ milhões.
import { ROTAS_HOLDING } from '../holding-dados.mjs';
const itr = (id) => `https://www.rad.cvm.gov.br/ENETWEB/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=${id}`;

export const ROTA_RISCO_SETORIAL = ROTAS_HOLDING.riscoSetorial;
export const FONTES_RISCO_SETORIAL = Object.freeze({
  itau: {
    nome: 'Itaú Unibanco · Análise Gerencial da Operação 3T26',
    local: 'p. 5 (sumário), p. 14 (qualidade do crédito) e p. 31 (glossário)',
    url: 'https://filemanager-cdn.mziq.com/published/42787847-4cf6-4461-94a5-40ed237dca33/204f63e4-ab81-4618-9707-de0a1be27314#page=14',
    publicadoEm: '2026-11-03',
  },
  itauFormacao: {
    nome: 'Itaú Unibanco · Formação de novos atrasos no 3T26',
    local: 'p. 15 (formação) e p. 31 (glossário)',
    url: 'https://filemanager-cdn.mziq.com/published/42787847-4cf6-4461-94a5-40ed237dca33/204f63e4-ab81-4618-9707-de0a1be27314#page=15',
    publicadoEm: '2026-11-03',
  },
  motiva: {
    nome: 'Motiva · ITR 30/09/2026 v1',
    local: 'DFC consolidada · 6.01, 6.02.02, 6.02.03, 6.03.06 e 6.02.06',
    url: itr(161880),
    publicadoEm: '2026-10-28',
  },
  motivaCapex: {
    nome: 'Motiva · Apresentação de resultados 3T26',
    local: 'slide 11 · investimentos e manutenção',
    url: 'https://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&Tela=99&descTipo=IPE&numProtocolo=1581267&numSequencia=1105973&numVersao=1#page=11',
  },
  aegeaDfc: {
    nome: 'Aegea · ITR 30/09/2026 v1',
    local: 'DFC consolidada · 6.01, 6.02, 6.02.14, 6.02.15 e 6.02.16',
    url: itr(161978),
    publicadoEm: '2026-11-04',
  },
  aegeaRI: {
    nome: 'Aegea · Release de Resultados 3T26',
    local: 'p. 11 do PDF (p. 10 impressa) · endividamento societário',
    url: 'https://filemanager-cdn.mziq.com/published/9aa4d8c5-604a-4097-acc9-2d8be8f71593/d8020ff4-b4b4-45d4-ad15-0a57ec57cb4d#page=11',
    publicadoEm: '2026-11-04',
  },
  aegeaCovenants: {
    nome: 'Aegea · Cláusulas financeiras no ITR 3T26',
    local: 'nota 15, p. 86 do PDF da Aegea (p. 49 impressa)',
    url: 'https://filemanager-cdn.mziq.com/published/9aa4d8c5-604a-4097-acc9-2d8be8f71593/d8020ff4-b4b4-45d4-ad15-0a57ec57cb4d#page=86',
    publicadoEm: '2026-11-04',
  },
  itausaRI: {
    nome: 'Itaúsa · Relatório da Administração 3T26',
    local: 'p. 16 · Dívida Líquida/EBITDA da Aegea para covenant',
    url: 'https://filemanager-cdn.mziq.com/published/afd9200b-9b01-4d1c-bdd9-9b2c1e9b3b4d/e6a7af1d-641a-4c75-9b72-d7f68c55d4ad#page=16',
    publicadoEm: '2026-11-09',
  },
  aberto: {
    nome: 'CVM · Dados abertos de ITR',
    local: 'itr_cia_aberta_DFC_MI_con_2026.csv · escala MIL',
    url: 'https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/ITR/DADOS/itr_cia_aberta_2026.zip',
  },
});

export const RISCO_BANCO = Object.freeze({
  dataBase: '2026-09-30',
  // Décimos de ponto percentual; evita diferenças binárias na subtração.
  inadimplencia90: Object.freeze([
    { data: '2025-09-30', decimos: 19 },
    { data: '2025-12-31', decimos: 19 },
    { data: '2026-03-31', decimos: 19 },
    { data: '2026-06-30', decimos: 19 },
    { data: '2026-09-30', decimos: 20 },
  ]),
});
// Todos os indicadores são do RI; não misturar estoque, formação e segmentos
// ou aplicar a esses números arredondados os ajustes de cessões do relatório.
const ITAU_COMPARATIVO_CREDITO = Object.freeze({
  anterior: Object.freeze({ data: '2026-06-30', atraso15a90: 18, formacaoAcima90: 8, empresasBrasilAcima90: 20 }),
  atual: Object.freeze({ data: '2026-09-30', atraso15a90: 17, formacaoAcima90: 8, empresasBrasilAcima90: 21 }),
});

export function comparativoCreditoItau(dataAnterior, dataAtual) {
  const { anterior, atual } = ITAU_COMPARATIVO_CREDITO;
  return dataAnterior === anterior.data && dataAtual === atual.data ? ITAU_COMPARATIVO_CREDITO : null;
}

export const RISCO_MOTIVA = Object.freeze([
  { inicio: '2025-01-01', fim: '2025-09-30', periodo: '9M25', operacional: 5884000, imobilizado: -441000, intangivel: -7030000, juros: -2121000, vendaAeroportos: 0 },
  { inicio: '2026-01-01', fim: '2026-09-30', periodo: '9M26', operacional: 5189000, imobilizado: -481000, intangivel: -4829000, juros: -2524000, vendaAeroportos: 5187000 },
]);
// Comparação gerencial em R$ milhões, não é uma conta da DFC. Não entra na ponte.
export const MOTIVA_CAPEX_GERENCIAL = Object.freeze({ anterior: 5036, atual: 5579, variacaoPct: 10.8 });
export const RISCO_AEGEA_DFC = Object.freeze([
  { inicio: '2025-01-01', fim: '2025-09-30', periodo: '9M25', operacional: 1116433, concessao: -3806795, intangivel: -911930, imobilizado: -105738, investimentoLiquido: -4109297 },
  { inicio: '2026-01-01', fim: '2026-09-30', periodo: '9M26', operacional: 1233548, concessao: -4458567, intangivel: -407800, imobilizado: -446684, investimentoLiquido: -3771595 },
]);
export const RISCO_AEGEA_DIVIDA = Object.freeze([
  { data: '2025-09-30', periodo: '3T25 reapresentado', bruta: 29725, caixa: 5283, liquida: 24442, ebitdaUdm: 7289, alavancagemCentesimos: 335 },
  { data: '2026-09-30', periodo: '3T26', bruta: 42908, caixa: 9450, liquida: 33458, ebitdaUdm: 8742, alavancagemCentesimos: 383 },
]);
export const AEGEA_COMPARATIVO_ITAUSA = Object.freeze({ data: '2025-09-30', alavancagemCentesimos: 355 });

// Transcrição datada do ITR. Não calcula cumprimento a partir do release
// nem presume que o limite vale para todas as emissões ou para outro trimestre.
const AEGEA_CLAUSULAS_DIVIDA = Object.freeze({
  dataBase: '2026-09-30',
  limiteCentesimos: 400,
  cumprimentoReportado: true,
  fonte: 'aegeaCovenants',
});

export function clausulasDividaAegea(dataBase) {
  return dataBase === AEGEA_CLAUSULAS_DIVIDA.dataBase ? AEGEA_CLAUSULAS_DIVIDA : null;
}

function validaLinhasDFC(linha, campos) {
  return linha?.inicio === `${linha?.fim?.slice(0, 4)}-01-01` &&
    ['2025-09-30', '2026-09-30'].includes(linha?.fim) &&
    campos.every(k => Number.isSafeInteger(linha[k]) && linha[k] <= 0) &&
    Number.isSafeInteger(linha.operacional);
}

export function ponteMotiva(linha) {
  if (!validaLinhasDFC(linha, ['imobilizado', 'intangivel', 'juros'])) return null;
  const desembolsos = linha.imobilizado + linha.intangivel;
  const aposDesembolsos = linha.operacional + desembolsos;
  return { desembolsos, aposDesembolsos, aposDesembolsosEJuros: aposDesembolsos + linha.juros };
}

export function ponteAegea(linha) {
  if (!validaLinhasDFC(linha, ['concessao', 'intangivel', 'imobilizado', 'investimentoLiquido'])) return null;
  const investimentoDireto = linha.concessao + linha.intangivel + linha.imobilizado;
  return { investimentoDireto, depoisInvestimentoDireto: linha.operacional + investimentoDireto, depoisInvestimentoLiquido: linha.operacional + linha.investimentoLiquido };
}
