import { CAIXA_INVESTIDAS_9M26, FONTES_CAIXA_INVESTIDAS } from './caixa-investidas.mjs';

const fichaCvm = id => 'https://www.rad.cvm.gov.br/ENETWEB/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=' + id;
const arquivoCvm = id => 'https://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=' + id;
const cvm = (documento, versao, entregaEm, sha256) => ({ documento, versao, entregaEm, sha256, url: fichaCvm(documento), download: arquivoCvm(documento) });
const nota1 = cvm('157117', 1, '2026-05-11', '8757ed381e9ec23c76a5f78c3b0e8668975dd1e2170e919ad4174e7c03080dde');
const nota2 = cvm('160385', 2, '2026-08-11', '38e5b4859cc00e72e30f2a45e0b7ad9d16ffbfff3e3d70b5fde0541d3a842f46');
const fonteCvm = (o, rotulo, pagina, arquivo) => ({ ...o, rotulo: `${rotulo}, p. ${pagina} do PDF interno`, arquivo });
const notaCaixa = o => fonteCvm(o, 'Itaúsa, nota 8 · controladora', 13, 'Notas explicativas_ENET.pdf');
const notaResultado = (o, n) => fonteCvm(o, `Itaúsa, nota ${n} · controladora`, 19, 'Notas explicativas_ENET.pdf');
const efeitosCvm = o => fonteCvm({ ...o, sha256: undefined }, 'Relatório da Administração · não recorrentes do trimestre', 6, 'Relatório da Administração.pdf');

export const PERIODOS_POR_INVESTIDA = Object.freeze(['9M26', '1T26', '2T26', '3T26']);
const trimestres = ['1T26', '2T26', '3T26'];
const datas = [
  ['2026-01-01', '2026-03-31'], ['2026-04-01', '2026-06-30'], ['2026-07-01', '2026-09-30'],
];

// null = traço da célula publicada, ou não se aplica para a equivalência da NTS.
// Ordem: 1T, acumulado no 2T. O 9M usa a transcrição do piloto (mesmas contas).
const nota12 = {
  'itau-unibanco': [[770, 2325], [869, 4719]],
  iupar: [[616, 1971], [699, 4001]],
  itautec: [[null, -2], [null, 867]],
  nts: [[112, null], [112, null]],
  motiva: [[null, 41], [13, 164]],
  'copa-energia': [[null, 72], [78, 223]],
  alpargatas: [[null, 45], [26, 93]],
  aegea: [[1, 74], [1, 47]],
  dexco: [[null, 20], [null, 15]],
};
// Nos três documentos, as posições Águas do Rio (caixa e Investimentos, conforme a nota) e ITH Zux Cayman
// (equivalência) não têm valores numéricos nessas rubricas. Não são atribuídas a Aegea nem a Itautec.
const acumulado = (i, dfc, resultado, caixaFonte, resultadoFonte) => ({
  escopo: 'Controladora', inicio: '2026-01-01', fim: datas[i][1], dfc, resultado, caixaFonte, resultadoFonte,
  linhas: CAIXA_INVESTIDAS_9M26.linhas.map(l => {
    const [caixa, resultado] = i === 2 ? [l.caixa, l.resultado] : nota12[l.id][i];
    return { id: l.id, nome: l.nome, setor: l.setor, caixa, resultado };
  }),
});
export const ACUMULADOS_INVESTIDAS = Object.freeze([
  acumulado(0, 1499, 4546, notaCaixa(nota1), notaResultado(nota1, '11.2')),
  acumulado(1, 1798, 10129, notaCaixa(nota2), notaResultado(nota2, '12.2')),
  acumulado(2, 5503, 15039, FONTES_CAIXA_INVESTIDAS.caixa, FONTES_CAIXA_INVESTIDAS.resultado),
]);

const fatoItautec = {
  rotulo: 'Itaúsa · fato relevante de 01/07/2026',
  url: 'https://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&Tela=99&descTipo=IPE&numProtocolo=1540729&numSequencia=1065435&numVersao=1',
  pagina: 1,
};
const efeitos = {
  '1T26': { fonte: efeitosCvm(nota1), itens: [
    ['Itaú Unibanco', -87, 'Efeitos não recorrentes no resultado gerencial.'],
    ['Alpargatas', -3, 'Efeitos não recorrentes no resultado gerencial.'],
  ] },
  '2T26': { fonte: efeitosCvm(nota2), itens: [
    ['Itautec', 851, 'Efeito no resultado do trimestre. A transferência de caixa à Itaúsa ocorreu em julho.'],
    ['Motiva', 78, 'Ganho de compra vantajosa na concessão Fernão Dias.'],
    ['Copa Energia', 50, 'Efeito não recorrente no resultado gerencial.'],
    ['Itaú Unibanco', -44, 'Efeito não recorrente no resultado gerencial.'],
  ] },
  '3T26': { fonte: FONTES_CAIXA_INVESTIDAS.naoRecorrentes, itens: [
    ['Motiva', 278, 'Ganho na venda dos aeroportos.'],
    ['Motiva', -224, 'Baixa contábil ligada à venda dos aeroportos.'],
    ['Itaú Unibanco', -120, 'Provisões extraordinárias: valores registrados por perdas esperadas.'],
    ['Dexco', -52, 'Efeitos do fechamento de plantas.'],
  ], eventoCaixa: { nome: 'Itautec', valor: 911, fonte: fatoItautec } },
};
const ids = CAIXA_INVESTIDAS_9M26.linhas.map(l => l.id);
const valor = n => n ?? 0;
const soma = (linhas, chave) => linhas.reduce((a, l) => a + valor(l[chave]), 0);
const inteiroOuTraco = n => n === null || Number.isSafeInteger(n);

export function resolverPeriodoInvestidas(p) {
  return PERIODOS_POR_INVESTIDA.includes(p) ? p : '9M26';
}

function validarAcumulado(d, i) {
  return d?.escopo === 'Controladora' && d.inicio === '2026-01-01' && d.fim === datas[i][1] &&
    d.caixaFonte?.documento === d.resultadoFonte?.documento && d.caixaFonte?.versao === (i === 1 ? 2 : 1) &&
    d.caixaFonte?.versao === d.resultadoFonte?.versao &&
    Array.isArray(d.linhas) && d.linhas.length === ids.length &&
    new Set(d.linhas.map(l => l.id)).size === ids.length &&
    d.linhas.every(l => ids.includes(l.id) && inteiroOuTraco(l.caixa) && (l.caixa ?? 0) >= 0 &&
      inteiroOuTraco(l.resultado) && (l.id !== 'nts' || l.resultado === null)) &&
    soma(d.linhas, 'caixa') === d.dfc && soma(d.linhas, 'resultado') === d.resultado;
}

// Não substitui a ausência de um documento/célula por zero. Um traço da tabela documental verificada é
// neutro no delta, mas continua distinto de um número na interface. Equivalência pode ser negativa.
export function obterTrimestreInvestidas(p, serie = ACUMULADOS_INVESTIDAS) {
  const i = trimestres.indexOf(p);
  if (i < 0 || !validarAcumulado(serie[i], i) || (i > 0 && !validarAcumulado(serie[i - 1], i - 1))) return null;
  const d = serie[i], anterior = i > 0 ? serie[i - 1] : null;
  const linhas = d.linhas.map(a => {
    const b = anterior?.linhas.find(l => l.id === a.id);
    return {
      ...a,
      caixa: i === 0 ? a.caixa : a.caixa === null && b.caixa === null ? null : valor(a.caixa) - valor(b.caixa),
      resultado: i === 0 ? a.resultado : a.resultado === null && b.resultado === null ? null : valor(a.resultado) - valor(b.resultado),
    };
  });
  const caixa = d.dfc - (anterior?.dfc ?? 0), resultado = d.resultado - (anterior?.resultado ?? 0);
  if (linhas.some(l => l.caixa < 0) || soma(linhas, 'caixa') !== caixa || soma(linhas, 'resultado') !== resultado) return null;
  return { periodo: p, inicio: datas[i][0], fim: datas[i][1], dados: d, anterior, caixa, resultado, linhas, efeitos: efeitos[p] };
}
