// Proventos por competência da Itaúsa (9M26): transcrição do quadro "Fluxo de Proventos - Visão Competência" do
// Relatório da Administração anexado ao ITR de 30/09/2026 (CVM, documento 162174, versão 1, entregue em 09/11/2026),
// página 30 do PDF gerado pela CVM (rodapé "PÁGINA: 29 de 90"). A API ainda não serve este lado (o motor da fase I3
// concilia só o caixa): por isso fica aqui, como número isolado com página, rótulo "gerencial, RI" e autoverificação no
// teste (itausa-holding.test.mjs: as parcelas somam os totais impressos). Valores em R$ milhões, líquidos, como
// impressos. O traço do documento continua traço (valor null, nunca zero).
//
// Caixa e competência são medidas diferentes: a página mostra os dois lados em blocos separados e nunca os soma.

const PDF = '162174_007617_10122026190303.pdf';
const URL_DOC = 'http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=162174';
export const ORIGEM_COMPETENCIA = Object.freeze({
  arquivo: 'itr-2026-09-30-doc162174-v1.zip/' + PDF, linha: null, pagina: 30, versao: 1, documento: '162174',
  entregaEm: '2026-11-09', sha256: 'e3e44d50561d6e7d88f1429bd3fe99c26dbe65ad066313f16e4f42fff7acae1f', url: URL_DOC,
  rotulo: 'gerencial, RI',
});

const v = (valor, motivo = null) => valor === null
  ? { valor: null, unidade: 'R$ milhões', estado: 'nao-localizado', motivo: motivo ?? 'o documento imprime traço', origem: ORIGEM_COMPETENCIA }
  : { valor, unidade: 'R$ milhões', estado: 'informado', motivo: null, origem: ORIGEM_COMPETENCIA };

export const COMPETENCIA = Object.freeze({
  periodo: '9M26', periodoAnterior: '9M25', dataBase: '2026-09-30',
  quadro: 'Fluxo de Proventos - Visão Competência',
  recebidos: {
    rotulo: 'Proventos líquidos recebidos e a receber das investidas',
    total: [v(4345), v(3340)],
    linhas: [
      { rotulo: 'Itaú Unibanco', nivel: 1, valores: [v(3130), v(3015)] },
      { rotulo: 'Setor não financeiro', nivel: 1, valores: [v(1215), v(325)], parcelas: [
        { rotulo: 'Dexco', valores: [v(null), v(null)] },
        { rotulo: 'Alpargatas', valores: [v(null), v(null)] },
        { rotulo: 'Motiva', valores: [v(125), v(38)] },
        { rotulo: 'Aegea Saneamento', valores: [v(null), v(42)] },
        { rotulo: 'Copa Energia', valores: [v(78), v(52)] },
        { rotulo: 'NTS', valores: [v(168), v(193)] },
        { rotulo: 'Itautec', valores: [v(844), v(null)] },
      ] },
    ],
  },
  pagos: { rotulo: 'Proventos líquidos pagos e a pagar pela Itaúsa', total: [v(3469), v(2945)] },
  notas: [
    'Proventos do setor não financeiro conforme nota explicativa nº 8.',
    'Proventos da Itaúsa conforme nota explicativa nº 17.5.1.',
  ],
});

const soma = valores => valores.reduce((a, x) => a + (Number.isFinite(x?.valor) ? x.valor : 0), 0);

/**
 * Autoverificação da transcrição, coluna a coluna (0 = 9M26, 1 = 9M25): Itaú + não financeiro = total recebido, e as
 * parcelas do não financeiro somam o subtotal. O traço não entra na soma (não é zero: só não há número a somar).
 */
export function conferirCompetencia(c = COMPETENCIA) {
  const r = c.recebidos;
  const naoFin = r.linhas.find(l => l.parcelas);
  return [0, 1].map(i => ({
    coluna: i === 0 ? c.periodo : c.periodoAnterior,
    total: soma(r.linhas.map(l => l.valores[i])) === r.total[i].valor,
    naoFinanceiro: soma(naoFin.parcelas.map(p => p.valores[i])) === naoFin.valores[i].valor,
  }));
}
