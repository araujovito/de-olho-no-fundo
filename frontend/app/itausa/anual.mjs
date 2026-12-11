import dfp from './dfp-aegea.json' with { type: 'json' };
import { primeiraDfpAegea } from './aegea-primeira-dfp.mjs';

export const notaAegea = {
  nome: 'Aegea · fato relevante de 11/04/2026',
  local: 'anexo, DRE consolidada · página 7 do PDF',
  href: 'https://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&Tela=99&descTipo=IPE&numProtocolo=1504138&numSequencia=1028844&numVersao=1#page=7',
};

export const notaAegeaSetembro = {
  nome: 'Aegea · nota 5 da DFP 2024 v3',
  local: 'justificativa da reapresentação · página 88 do PDF',
  href: 'https://api.mziq.com/mzfilemanager/v2/d/9aa4d8c5-604a-4097-acc9-2d8be8f71593/ae76a70f-ac35-4474-5906-c6f785db928e?origin=1#page=88',
};

const contas = [
  ['lucroConsolidado', 'Lucro líquido consolidado'],
  ['atribuidoControladores', 'Lucro atribuível aos acionistas da Aegea'],
];
const papeis = [
  ['original24', '2024 na primeira entrega'],
  ['entregaAnterior24', '2024 revisto em setembro'],
  ['comparativo24', '2024 reapresentado no balanço de 2025'],
  ['fechamento25', '2025 no mesmo balanço'],
];

function mesmasContaEEscopo(base, atual) {
  return Boolean(base && atual &&
    Number.isFinite(base.valor) && Number.isFinite(atual.valor) &&
    base.conta === atual.conta && base.escopo === atual.escopo);
}

function anoCompleto(p) {
  return typeof p.fim === 'string' && /^\d{4}-12-31$/.test(p.fim) &&
    p.inicio === p.fim.slice(0, 4) + '-01-01';
}

export function variacaoAnual(base, atual) {
  if (!mesmasContaEEscopo(base, atual) || base.valor <= 0 || atual.valor < 0 ||
      base.documento !== atual.documento || base.versao !== atual.versao ||
      base.dataBaseDocumento !== atual.dataBaseDocumento || atual.fim !== atual.dataBaseDocumento ||
      !anoCompleto(base) || !anoCompleto(atual) ||
      Number(atual.fim.slice(0, 4)) - Number(base.fim.slice(0, 4)) !== 1 ||
      base.ordemExercicio !== 'PENÚLTIMO' || atual.ordemExercicio !== 'ÚLTIMO') return null;
  return 100 * ((atual.valor / base.valor) - 1);
}

export function ajusteContabil(antes, depois) {
  if (!mesmasContaEEscopo(antes, depois) || !anoCompleto(antes) || !anoCompleto(depois) ||
      antes.inicio !== depois.inicio || antes.fim !== depois.fim ||
      antes.documento === depois.documento || !(antes.recebidoEm < depois.recebidoEm)) return null;
  // Os documentos registram valores em milhares de reais. O cálculo não herda
  // resíduos de arredondamento da conversão para milhões de reais.
  return (Math.round(depois.valor * 1000) - Math.round(antes.valor * 1000)) / 1000;
}

function ponto(p, rotulo) {
  const [ano, mes, dia] = p.recebidoEm.split('-');
  return { rotulo, valor: p.valor, recebidoEm: `${dia}/${mes}/${ano}`, fonte: {
    href: p.href, nome: `DFP ${p.dataBaseDocumento.slice(0, 4)} v${p.versao}`,
    local: `DRE · conta ${p.conta}${p.pagina ? ` · p. ${p.pagina} da DFP` : ''}`,
  } };
}

export function anualDaEmpresa(id) {
  if (id !== 'aegea') return [];
  const series = { ...dfp.series, original24: primeiraDfpAegea };
  return contas.map(([conta, rotulo]) => {
    const original = series.original24[conta];
    const setembro = series.entregaAnterior24[conta];
    const comparavel = series.comparativo24[conta];
    const atual = series.fechamento25[conta];
    const variacao = variacaoAnual(comparavel, atual);
    return {
      rotulo, variacao,
      variacaoEmReais: variacao === null ? null :
        (Math.round(atual.valor * 1000) - Math.round(comparavel.valor * 1000)) / 1000,
      ajusteSetembro: ajusteContabil(original, setembro),
      ajusteComparativo: ajusteContabil(setembro, comparavel),
      pontos: papeis.map(([papel, nome]) => ponto(series[papel][conta], nome)),
    };
  });
}
