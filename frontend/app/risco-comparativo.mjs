// Recorte editorial de duas cartas, não uma carteira completa ou uma consulta automática por mês.
// Os quadros das pp. 11–12 não identificam todos os títulos por código. A comparação é por nome publicado.
const out = 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1385016';
const nov = 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1407698';

export const mesesComparados = {
  anterior: { mes: '2026-10', data: '2026-10-30', rotulo: 'Out. 2026', fonte: out },
  atual: { mes: '2026-11', data: '2026-11-30', rotulo: 'Nov. 2026', fonte: nov },
};

export const indicadoresMensais = [
  { id: 'credito', nome: 'Parcela do patrimônio em crédito agro', anterior: 83, atual: 82, unidade: '%' },
  { id: 'devedores', nome: 'Devedores reportados', anterior: 57, atual: 56, unidade: '' },
  { id: 'top5', nome: 'Patrimônio nos cinco maiores devedores', anterior: 20, atual: 20, unidade: '%' },
];

// Informes mensais estruturados da administradora, distintos das cartas acima.
const informe = 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=';
export const informesMensais = [
  { mes: '2026-10', fonte: informe + '1379676', pl: 163753292420,
    cra: 83418782760, cri: 950011569, fiagro: 68609124363, liquidez: 10344921602 },
  { mes: '2026-11', fonte: informe + '1413105', pl: 164208190937,
    cra: 82150191724, cri: 949900777, fiagro: 69709645886, liquidez: 10954421205 },
]; // Valores em centavos de real.

export const rubricasDosInformes = [
  { id: 'cra-cri', nome: 'CRA + CRI diretos', campos: ['cra', 'cri'] },
  { id: 'fiagro', nome: 'Cotas de Fiagros investidos', campos: ['fiagro'] },
  { id: 'liquidez', nome: 'Títulos de renda fixa para liquidez', campos: ['liquidez'] },
];

export function saldoNoInforme(dados, campos) {
  const valido = valor => Number.isSafeInteger(valor) && valor >= 0;
  if (!campos.length || !campos.every(campo => valido(dados?.[campo]))) return null;
  const centavos = campos.reduce((soma, campo) => soma + dados[campo], 0);
  if (!valido(centavos)) return null;
  return { centavos, parcelaDoPL: valido(dados.pl) && dados.pl > 0 ? centavos / dados.pl : null };
}

const rotulosMovimentacao = Object.freeze({
  compra: 'Compra ou nova aplicação',
  venda: 'Venda',
  amortizacao: 'Amortização de principal',
  mudanca_de_valor: 'Mudança no valor da posição',
  quitacao: 'Quitação informada pela gestão',
});

const naoInformado = Object.freeze({ tipo: null, rotulo: 'Motivo não informado', detalhe: null, fonte: null });

/**
 * A categoria descreve um evento documentado, não a causa presumida da variação líquida.
 * Uma carta sem página citável, fora do mês, ou sem descrição não sustenta a classificação.
 */
export function classificarMovimentacao(evento, carta = mesesComparados.atual) {
  if (!evento || !Object.hasOwn(rotulosMovimentacao, evento.tipo) ||
      !carta || typeof carta.mes !== 'string' || !/^\d{4}-(0[1-9]|1[0-2])$/.test(carta.mes) ||
      evento.competencia !== carta.mes || !Number.isInteger(evento.pagina) || evento.pagina < 1 ||
      typeof evento.detalhe !== 'string' || !evento.detalhe.trim() ||
      typeof carta.fonte !== 'string' || !carta.fonte.startsWith('https://') ||
      typeof carta.rotulo !== 'string' || !carta.rotulo.trim()) return naoInformado;

  return {
    tipo: evento.tipo,
    rotulo: rotulosMovimentacao[evento.tipo],
    detalhe: evento.detalhe,
    fonte: { href: carta.fonte + '#page=' + evento.pagina, rotulo: 'Carta de ' + carta.rotulo + ', p. ' + evento.pagina },
  };
}

// `null` significa não localizado no quadro daquele mês. Evidência de evento vem separadamente da p. 4.
// Os valores por nome estão em milhões de reais, na precisão publicada.
export const posicoesComparadas = [
  {
    id: 'integrada', nome: 'Cooperativa Integrada', anterior: [24.9], atual: [23.3, 20.1],
    evento: { tipo: 'compra', competencia: '2026-11', pagina: 4,
      detalhe: 'A gestora informou um novo CRA com imóvel em garantia. O quadro mostra R$ 20,1 mi nessa linha e R$ 23,3 mi na outra. Os R$ 20,1 mi são saldo da nova posição, não o valor pago nem a variação líquida de R$ 18,5 mi.' },
  },
  {
    id: 'bortolozzo', nome: 'Fiagro Bortolozzo', anterior: null, atual: [8.4],
    evento: { tipo: 'compra', competencia: '2026-11', pagina: 4,
      detalhe: 'A gestora informou a primeira aplicação na cota sênior. Os R$ 8,4 mi são o saldo no quadro de novembro, não o valor da compra.' },
  },
  {
    id: 'terra-forte', nome: 'Terra Forte (CMAA)', anterior: [15.1], atual: null,
    evento: { tipo: 'venda', competencia: '2026-11', pagina: 4,
      detalhe: 'A gestora informou a venda de um CRA com ganho, sem divulgar a série, o código ou o valor do ganho. O saldo de outubro não é o dinheiro da venda.' },
  },
  {
    id: 'dacalda', nome: 'Dacalda', anterior: [8.3], atual: null,
    evento: { tipo: 'quitacao', competencia: '2026-11', pagina: 4,
      detalhe: 'A gestora confirmou o recebimento integral atualizado e a reversão da provisão. Não detalhou o valor recuperado nem separou principal e juros.' },
  },
  {
    id: 'lot', nome: 'José Domingos Lot', anterior: [40.4], atual: [40.7],
    evento: null,
  },
];

function somaValores(parcelas) {
  return Array.isArray(parcelas) && parcelas.length && parcelas.every(Number.isFinite)
    ? parcelas.reduce((soma, parte) => soma + Math.round(parte * 10), 0)
    : null;
}

export function compararPosicao(posicao) {
  const anterior = somaValores(posicao.anterior);
  const atual = somaValores(posicao.atual);
  return {
    anterior: anterior === null ? null : anterior / 10,
    atual: atual === null ? null : atual / 10,
    variacao: anterior === null || atual === null ? null : (atual - anterior) / 10,
  };
}
