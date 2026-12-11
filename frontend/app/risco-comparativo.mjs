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

// `null` significa não localizado no quadro daquele mês. Evidência de evento vem separadamente da p. 4.
// Os valores por nome estão em milhões de reais, na precisão publicada.
export const posicoesComparadas = [
  {
    id: 'integrada', nome: 'Cooperativa Integrada', anterior: [24.9], atual: [23.3, 20.1],
    evento: { rotulo: 'Nova posição informada', pagina: 4,
      detalhe: 'Entrou um novo CRA com imóvel em garantia. O total de novembro soma R$ 23,3 mi e R$ 20,1 mi.' },
  },
  {
    id: 'bortolozzo', nome: 'Fiagro Bortolozzo', anterior: null, atual: [8.4],
    evento: { rotulo: 'Primeira parcela informada', pagina: 4,
      detalhe: 'A gestão informou a primeira aplicação na cota sênior. O valor na tabela é a posição em novembro.' },
  },
  {
    id: 'terra-forte', nome: 'Terra Forte (CMAA)', anterior: [15.1], atual: null,
    evento: { rotulo: 'Venda comunicada', pagina: 4,
      detalhe: 'A gestão informou venda de um CRA com ganho. Não divulgou nessa carta a série, o código ou o valor do ganho.' },
  },
  {
    id: 'dacalda', nome: 'Dacalda', anterior: [8.3], atual: null,
    evento: { rotulo: 'Quitação confirmada pela gestão', pagina: 4,
      detalhe: 'A gestão confirmou o recebimento integral atualizado. Reverteu a provisão, a estimativa do que o fundo pode não receber. Não detalhou o valor recuperado.' },
  },
  {
    id: 'lot', nome: 'José Domingos Lot', anterior: [40.4], atual: [40.7],
    evento: { rotulo: 'Variação de posição',
      detalhe: 'A diferença não mede parcela em atraso, caixa recebido ou perda.' },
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
