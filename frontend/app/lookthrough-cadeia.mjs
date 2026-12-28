// Estudos de 30/09/2026 separados dos totais da API; não reclassificam o patrimônio.
export const competenciaCadeia = '2026-09';
export const tituloCadeia = 'Do fundo investido ao crédito';

export const agroSepac = Object.freeze({
  fundo: 'Agrosepac Fiagro',
  cotaReais: 38899066.51,
  classe: 'Valores a receber',
  rubricaReais: 2395745.16,
  codigo: 'CRA02300F4I',
  isin: 'BRCASCCRI0R2',
  emissor: 'Canal Companhia de Securitização',
  devedor: 'Agrosepac Serrados',
  situacao: 'rubrica-confirmada',
  documentoRaiz: 1348746,
  documentoInvestido: 1371584,
  notaDevedora: 'https://www.canalsecuritizadora.com.br/uploads/emissoes_documentos/3067/R-913-24_PS%20Canal%20Agrosepac%202024%20%5Bcompleto%5D.pdf#page=13',
  agenteFiduciario: 'https://www.oliveiratrust.com.br/investidor/ativo?id=66131&tipo=cra&typo=cra',
});

// Posições e deliberação em datas diferentes, sem conciliação financeira.
export const dacaoAgrosepac = Object.freeze({
  codigo: agroSepac.codigo,
  lastro: 'CPR-F 01/2023',
  emissao: 53,
  fiagroCnpj: '64.289.974/0001-10',
  craEmJunho: Object.freeze({
    data: '2026-06-30',
    valorReais: 34241000,
    fonte: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=22',
  }),
  aprovacao: Object.freeze({
    data: '2026-08-07',
    fonte: 'https://www.canalsecuritizadora.com.br/uploads/emissoes_documentos/16935/CRA%20Agrosepac%20%2853%29%20-%20AGT%20Libera%C3%A7%C3%A3o%20de%20AF%20%2B%20Da%C3%A7%C3%A3o_v.sec.pdf#page=2',
  }),
  cotasEmAgosto: Object.freeze({
    data: '2026-08-31',
    valorReais: 38500000,
    fonte: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1316908#page=11',
  }),
  cotasEmNovembro: Object.freeze({
    data: '2026-11-30',
    valorReais: 40200000,
    percentualPl: 2.5,
    fonte: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1407698#page=11',
  }),
  outroCra: Object.freeze({
    codigo: 'CRA02300VY2',
    emissao: 74,
    lastro: 'CPR-F 02/2023',
    data: '2026-11-10',
    fonte: 'https://www.canalsecuritizadora.com.br/uploads/emissoes_documentos/17534/CRA%20Agrosepac%20II%20%2874%29%20-%20AGT%202026.11.10_v.%20sec.pdf#page=2',
  }),
});

export function dacaoDocumentadaAgrosepac(codigo) {
  // O nome do devedor/emissor não identifica a emissão.
  return codigo === dacaoAgrosepac.codigo ? dacaoAgrosepac : null;
}

export const itauBa = Object.freeze({
  fundo: 'Itaúba Fiagro',
  cotaReais: 254008918.75,
  // Cotas do RURA11 no Itaúba, não os certificados do CRA abaixo.
  posicaoRuraSetembro: Object.freeze({
    data: '2026-09-30',
    cotas: 250000,
    percentualPl: 15.44,
    serie: null,
    isin: null,
    prazoMeses: null,
  }),
  posicaoReais: 41896023.52,
  quantidade: 70000,
  vencimento: '2028-07-24',
  saldoInformeReais: 39999990.66,
  seriesVerificadas: 21,
  seriesMesmoVencimento: 1,
  codigoNaCda: null,
  codigoCandidato: 'CRA02300GIH',
  isinCandidato: 'BRCESCCRA132',
  emissor: 'Ceres Securitizadora',
  devedorDoCandidato: 'Nooa Ciência e Tecnologia Agrícola',
  situacao: 'candidato',
  documentoRaiz: 1348746,
  documentoInvestido: 1348748,
  informe: 'https://dados.cvm.gov.br/dataset/securit-doc-inf_mensal_cra/resource/81591e13-aa53-43d4-a83a-1480a5f06666',
  termo: 'https://www.guide.com.br/wp-content/uploads/2023/11/CRA20Nooa20-20Termo20de20SecuritizaC3A7C3A3o202824.07292028v.20assinaturas29.pdf#page=105',
});

const regulamentoItauba = 'https://ww69.itau.com.br/fileserver/Prospectos/Fiagro-Itauba-Regulamento.pdf';

// Uma carta posterior contextualiza o rótulo, sem atualizar os números da carteira de setembro.
export const contextoCotaItauba = Object.freeze({
  data: '2026-11-30',
  rotuloNaCarta: 'Caixa Fiagro Itaúba',
  instrumento: 'cota de Fiagro fechado',
  valorMilhoesNaCarta: 251.8,
  percentualPlRuraNaCarta: 15.3,
  percentualCdiNaCarta: 91,
  serieRura11: null,
  fonte: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1407698#page=12',
  regrasCotas: regulamentoItauba + '#page=21',
  exemplosDeSeries: Object.freeze([
    Object.freeze({ numero: 3, percentualCdi: 91, prazoMeses: 48, fonte: regulamentoItauba + '#page=51' }),
    Object.freeze({ numero: 4, percentualCdi: 91, prazoMeses: 60, fonte: regulamentoItauba + '#page=56' }),
  ]),
});

// Dois títulos da mesma emissão e do mesmo devedor não são a mesma posição.
export const santaColomba = Object.freeze({
  devedor: 'Santa Colomba',
  emissao: 177,
  vencimento: '2032-03-31',
  direta: Object.freeze({
    codigo: 'CRA025001JM', isin: 'BRRBRACRA6V4', serie: 2, spreadCdi: 3.25, qtdEmissao: 40000,
    data: '2026-06-30', reais: 15474000,
    fonte: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=23',
  }),
  carta: Object.freeze({
    data: '2026-11-30', milhoes: 15.2, codigo: null,
    fonte: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1407698#page=11',
  }),
  viaItauba: Object.freeze({
    codigoCandidato: 'CRA025001JL', isinCandidato: 'BRRBRACRA6U6', serieCandidata: 1,
    spreadCdiCandidato: 1.9, qtdEmissaoCandidata: 120000,
    documentoCda: 1348748, data: '2026-09-30', qtd: 120000, reais: 119999997.82,
    codigoNaCda: null, situacao: 'candidato',
  }),
  fonteSeries: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1179098#page=173',
});

export function mostrarCadeia(competencia) {
  return competencia === competenciaCadeia;
}
