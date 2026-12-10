import dfp from './dfp-aegea.json' with { type: 'json' };

export const notaAegea = {
  nome: 'Aegea · fato relevante de 11/04/2026',
  local: 'anexo de reapresentação',
  href: 'https://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&Tela=99&descTipo=IPE&numProtocolo=1504138&numSequencia=1028844&numVersao=1',
};

const contas = [
  ['lucroConsolidado', 'Lucro líquido consolidado'],
  ['atribuidoControladores', 'Lucro atribuível aos acionistas da Aegea'],
];
const papeis = [
  ['comparativo24', '2024 reapresentado'],
  ['fechamento25', '2025'],
  ['entregaAnterior24', '2024 na entrega anterior'],
];

export function variacaoAnual(base, atual) {
  if (!base || !atual || !Number.isFinite(base.valor) || !Number.isFinite(atual.valor) ||
      base.valor <= 0 || atual.valor < 0 || base.documento !== atual.documento ||
      base.conta !== atual.conta || base.escopo !== atual.escopo || base.ordemExercicio !== 'PENÚLTIMO' ||
      atual.ordemExercicio !== 'ÚLTIMO') return null;
  return 100 * ((atual.valor / base.valor) - 1);
}

function ponto(p, rotulo) {
  const [ano, mes, dia] = p.recebidoEm.split('-');
  return { rotulo, valor: p.valor, recebidoEm: `${dia}/${mes}/${ano}`, fonte: {
    href: p.href, nome: `DFP ${p.dataBaseDocumento.slice(0, 4)} v${p.versao}`, local: `DRE · conta ${p.conta}`,
  } };
}

export function anualDaEmpresa(id) {
  if (id !== 'aegea') return [];
  return contas.map(([conta, rotulo]) => {
    const { comparativo24, fechamento25 } = dfp.series;
    return {
      rotulo, variacao: variacaoAnual(comparativo24[conta], fechamento25[conta]),
      pontos: papeis.map(([papel, nome]) => ponto(dfp.series[papel][conta], nome)),
    };
  });
}
