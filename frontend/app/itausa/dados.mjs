// Recorte documental conferido, não série ao vivo. Valores monetários em R$ milhões.
// Mantemos a data e a base por observação; as métricas das investidas nunca são tratadas como caixa da holding.
const PDF = 'https://filemanager-cdn.mziq.com/published/afd9200b-9b01-4d1c-bdd9-9b2c1e9b3b4d/e6a7af1d-641a-4c75-9b72-d7f68c55d4ad';
const CVM = 'https://dados.cvm.gov.br/dataset/cia_aberta-doc-itr';
const COPA = 'https://www.copaenergia.com.br/wcm/connect/34de563d-fca5-422c-b604-821a7dac0517/BALANCO%2B2025_COPA%2BENERGIA_JORNAL%2BVALOR%2BECONOMICO_13%2BMAR%C3%87O%2B2026_COMPLETA.pdf?CACHEID=ROOTWORKSPACE-34de563d-fca5-422c-b604-821a7dac0517-pRAbc3t&CONVERT_TO=url&MOD=AJPERES#page=3';
export const COLETA = '10/12/2026';
export const fonteItausa = pagina => ({ nome: 'Itaúsa · Relatório da Administração 3T26', local: 'p. ' + pagina, href: PDF + '#page=' + pagina });
const fonteCvm = (arquivo, linha, doc) => ({ nome: 'CVM · ITR 2026', local: `${arquivo}, linha ${linha} · doc. ${doc} v1`, href: CVM });
export const fonteNav = {
  nome: 'Itaúsa · Valor do portfólio e desconto', local: 'quadro de 30/10/2026, notas A–G',
  href: 'https://ri.itausa.com.br/informacoes-financeiras/valor-do-portfolio-e-desconto/',
};
const fonteItub = { nome: 'Itaú Unibanco · Análise Gerencial 3T26', local: 'p. 5', href: 'https://filemanager-cdn.mziq.com/published/42787847-4cf6-4461-94a5-40ed237dca33/204f63e4-ab81-4618-9707-de0a1be27314#page=5' };
const fonteAlpa = pagina => ({ nome: 'Alpargatas · Release 3T26', local: 'p. ' + pagina, href: 'https://filemanager-cdn.mziq.com/published/a8ec6c13-3ef3-4e4a-9879-c684188aa2cb/8a8ab1f5-4c5e-4407-aa02-da6c119f7373#page=' + pagina });
const fonteMotiva = { nome: 'Motiva · Resultados 3T26', local: 'p. 9, destinação da venda', href: 'https://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&Tela=99&descTipo=IPE&numProtocolo=1581267&numSequencia=1105973&numVersao=1#page=9' };
const fonteCopa = { nome: 'Copa Energia · Demonstrações de 2025', local: 'p. 3, DFC consolidada', href: COPA };
const dre = (linha, doc, individual = false) => fonteCvm('itr_cia_aberta_DRE_' + (individual ? 'ind' : 'con') + '_2026.csv', linha, doc);
const dfc = (linha, doc, individual = false) => fonteCvm('itr_cia_aberta_DFC_MI_' + (individual ? 'ind' : 'con') + '_2026.csv', linha, doc);
const m = (rotulo, valor, unidade, periodo, base, fonte) => ({ rotulo, valor, unidade, periodo, base, fonte });
const r = (rotulo, valor, base, fonte, periodo = '3T26') => m(rotulo, valor, 'brl-mi', periodo, base, fonte);
const pct = (rotulo, valor, base, fonte) => m(rotulo, valor, '%', '3T26', base, fonte);
const vezes = (rotulo, valor, base, fonte) => m(rotulo, valor, '×', '3T26', base, fonte);
const ausente = (rotulo, periodo, motivo) => ({ rotulo, periodo, valor: null, motivo, base: 'Não localizado' });

export const ITAUSA = {
  nome: 'Itaúsa', codigo: 'ITSA3 / ITSA4',
  publicado: '09/11/2026',
  resultado: { recorrente: 5062, contabil: 4955, fonte: fonteItausa(7) },
  naoRecorrente: [
    ['Resultado próprio', 12], ['Itaú Unibanco', -120], ['Dexco', -52],
    ['Alpargatas', -1], ['Motiva', 278], ['Motiva · baixa de mais-valia', -224],
  ],
  ajustesDentro: [
    { nome: 'Aegea · efeito da capitalização na equivalência', valor: 182, classe: 'Evento pontual', fonte: fonteItausa(19) },
    { nome: 'NTS · variação de valor justo da participação', valor: 45, classe: 'Marcação sem caixa', fonte: fonteItausa(3) },
  ],
  caixa: { periodo: '9M26', recebido: 5564, pago: 3330, fonte: fonteItausa(8) },
  proventos: { periodo: '9M26', declaradoPelasInvestidas: 4345, declaradoPelaHolding: 3469, itautec: 844, fonte: fonteItausa(9) },
  financeiro: [
    r('Caixa da holding', 2178, 'Balanço individual', fonteItausa(8), '30/09/2026'),
    r('Dívida financeira líquida', 901, 'Holding · sem dívida das investidas', fonteItausa(7), '30/09/2026'),
    r('Lucro contábil reportado no ITR', 4955, 'Consolidado · atribuível aos controladores', dre(122161, 162174)),
  ],
  valores: [
    { data: '30/09/2026', mercado: 163627, patrimonio: 199225, fonte: fonteItausa(1) },
    { data: '30/10/2026', mercado: 139532, patrimonio: 174734, fonte: fonteNav },
  ],
  demais: -2104,
};

export const EMPRESAS = [
  {
    id: 'itau-unibanco', nome: 'Itaú Unibanco', setor: 'Banco', codigo: 'ITUB3 / ITUB4',
    participacao: 37.5, valor: 160001, metodo: 'Cotação ITUB4 conforme RI', rep: 4693,
    tese: 'O desempenho do banco domina o valor da Itaúsa. No trimestre, o lucro gerencial cresceu, mas o atraso acima de 90 dias subiu de 1,9% para 2,0%.',
    numeros: [
      r('Resultado recorrente gerencial', 12617, 'Gerencial, divulgado pelo Itaú Unibanco · BRGAAP', fonteItub),
      pct('ROE recorrente anualizado', 23.6, 'Gerencial, divulgado pelo Itaú Unibanco · BRGAAP', fonteItub),
      pct('Crédito em atraso acima de 90 dias', 2, 'Carteira de crédito · consolidado', fonteItub),
      pct('Capital principal (CET1)', 12.7, 'Capital prudencial', fonteItub),
      r('Lucro recorrente IFRS', 12546, 'Gerencial, divulgado pela Itaúsa · IFRS', fonteItausa(12)),
    ],
    acompanhar: ['Custo de crédito e provisões por carteira', 'Margem com clientes e com mercado', 'Capital, liquidez e proventos efetivamente distribuídos'],
    separacao: 'Os R$ 12.617 mi (BRGAAP) e os R$ 12.546 mi (IFRS) são métricas de bases contábeis diferentes, e não revisão uma da outra.',
  },
  {
    id: 'aegea', nome: 'Aegea', setor: 'Saneamento', codigo: 'Capital fechado',
    participacao: 14, valor: 6233, metodo: 'Ordinárias estimadas pelo aumento de capital + preferenciais pelo valor contábil de setembro', rep: 158,
    tese: 'A operação exige capital: nos nove primeiros meses, a saída líquida de investimento superou o caixa operacional.',
    numeros: [
      r('Prejuízo atribuível ao controlador', -246.441, 'ITR consolidado', dre(43951, 161978)),
      r('Caixa operacional', 1233.548, 'ITR consolidado', dfc(42243, 161978), '9M26'),
      r('Investimentos líquidos', -3771.595, 'ITR consolidado · inclui mais que capex', dfc(42335, 161978), '9M26'),
      r('Financiamentos líquidos', 2602.231, 'ITR consolidado', dfc(42371, 161978), '9M26'),
      vezes('Dívida líquida / EBITDA para covenant', 3.83, 'Gerencial, divulgado pela Itaúsa · definição contratual', fonteItausa(16)),
    ],
    acompanhar: ['Geração de caixa, capex e outorgas por concessão', 'Tarifas e garantias', 'Dívida por sociedade e cronograma de refinanciamento'],
    separacao: 'Na Itaúsa, R$ 182 mi positivos refletem a capitalização na equivalência. Progresso operacional, aporte e contabilidade têm leituras separadas.',
  },
  {
    id: 'motiva', nome: 'Motiva', setor: 'Concessões de mobilidade', codigo: 'MOTV3',
    participacao: 10.4, valor: 2921, metodo: 'Cotação MOTV3 conforme RI', rep: 78,
    tese: 'A venda dos aeroportos alterou lucro e dívida. O resultado dessa venda não é da operação de concessões que ficou.',
    numeros: [
      r('Lucro contábil atribuível', 3424, 'ITR consolidado', dre(17231, 161880)),
      r('Lucro recorrente da investida', 750, 'Gerencial, divulgado pela Itaúsa', fonteItausa(15)),
      r('Caixa operacional', 5189, 'ITR consolidado', dfc(15141, 161880), '9M26'),
      r('Valor recebido pela venda dos aeroportos', 5200, 'Apresentação da Motiva · valor aproximado', fonteMotiva),
    ],
    acompanhar: ['Tráfego, tarifas e capex por concessão', 'Venda de aeroportos fora da operação recorrente', 'JCP, destinação dos recursos e amortização de dívida'],
    separacao: 'O resultado não recorrente de R$ 278 mi e a baixa de mais-valia de −R$ 224 mi pertencem à ponte da holding. O valor recebido pela Motiva tem outra base.',
  },
  {
    id: 'alpargatas', nome: 'Alpargatas', setor: 'Calçados', codigo: 'ALPA3 / ALPA4',
    participacao: 30.6, valor: 2574, metodo: 'Cotação ALPA4 conforme RI', rep: 55,
    tese: 'A operação internacional virou a margem EBITDA (lucro antes de juros, impostos, depreciação e amortização) de −2,5% para +7,1%. A contrapartida a acompanhar é o prazo dos recebíveis.',
    numeros: [
      r('Lucro contábil atribuível', 175.511, 'ITR consolidado', dre(117923, 162098)),
      pct('Margem EBITDA internacional', 7.1, 'Gerencial, divulgado pela Alpargatas (release)', fonteAlpa(12)),
      r('Caixa operacional', 676.514, 'ITR consolidado', dfc(109035, 162098), '9M26'),
      m('Prazo dos recebíveis', 97, 'dias', '3T26', 'Gerencial, divulgado pela Alpargatas (release) · capital de giro', fonteAlpa(14)),
    ],
    acompanhar: ['Volume, preço e mix no Brasil e no exterior', 'Estoques e conversão de recebíveis em caixa', 'Efeito de câmbio e de maior prazo comercial'],
    separacao: 'A melhora de margem veio junto com um prazo de recebíveis maior. O prazo maior não é perda confirmada.',
  },
  {
    id: 'dexco', nome: 'Dexco', setor: 'Madeira e construção', codigo: 'DXCO3',
    participacao: 37.7, valor: 1566, metodo: 'Cotação DXCO3 conforme RI', rep: -10,
    tese: 'O avanço do EBITDA (lucro antes de juros, impostos, depreciação e amortização) não evitou prejuízo. Custo financeiro, despesas de fechamento industrial e caixa operacional têm pesos diferentes nesse resultado.',
    numeros: [
      r('Prejuízo contábil atribuível', -161.939, 'ITR consolidado', dre(146051, 161991)),
      r('Prejuízo recorrente da investida', -25, 'Gerencial, divulgado pela Itaúsa', fonteItausa(13)),
      r('Caixa operacional', 1566.5, 'ITR consolidado', dfc(132491, 161991), '9M26'),
      vezes('Dívida líquida / EBITDA ajustado recorrente', 2.36, 'Gerencial, divulgado pela Itaúsa · exclui LD Celulose', fonteItausa(13)),
    ],
    acompanhar: ['Margens por divisão e efeito do ativo biológico', 'Contribuição de LD Celulose em separado', 'Dívida, capital de giro e monetização de ativos'],
    separacao: 'A alavancagem de 2,36× exclui LD Celulose e não cobre o grupo inteiro.',
  },
  {
    id: 'copa-energia', nome: 'Copa Energia', setor: 'Distribuição de GLP', codigo: 'Capital fechado',
    participacao: 48.9, valor: 1993, metodo: 'Valor contábil do investimento em setembro', rep: 96,
    tese: 'O trimestre reportado pela Itaúsa traz crescimento no EBITDA (lucro antes de juros, impostos, depreciação e amortização) e aumento do gasto com vasilhames. O dado próprio da Copa é o balanço de 2025; o do trimestre vem da Itaúsa.',
    numeros: [
      r('EBITDA recorrente', 356, 'Gerencial, divulgado pela Itaúsa', fonteItausa(16)),
      r('Capex', 202, 'Gerencial, divulgado pela Itaúsa', fonteItausa(16)),
      r('Caixa operacional', 1512.514, 'Demonstração própria consolidada', fonteCopa, '2025'),
      ausente('Caixa operacional trimestral próprio', '3T26', 'Demonstração trimestral própria não localizada. O valor anual não é substituto.'),
    ],
    acompanhar: ['Volume e margem por canal e região', 'Repasse do custo do GLP', 'Reposição de vasilhames e alavancagem'],
    separacao: 'O número trimestral da Itaúsa é identificado como fonte indireta. O balanço anual próprio fica com a data original.',
  },
  {
    id: 'nts', nome: 'NTS', setor: 'Transporte de gás natural', codigo: 'Capital fechado',
    participacao: 8.5, valor: 1550, metodo: 'Valor justo contabilizado em setembro', rep: 213,
    tese: 'A receita e o lucro próprios caíram no trimestre. A contribuição contábil na Itaúsa subiu, e incluiu marcação a valor justo (valor de mercado estimado na data do balanço).',
    numeros: [
      r('Receita', 1804.406, 'ITR individual', dre(42159, 162383, true)),
      r('Lucro da companhia', 745.279, 'ITR individual', dre(42255, 162383, true)),
      r('Caixa operacional', 3872.012, 'ITR individual', dfc(35743, 162383, true), '9M26'),
      r('Dividendos e JCP na tabela da holding', 168, 'Gerencial, divulgado pela Itaúsa · medida diferente da DFC', fonteItausa(3)),
      r('Variação de valor justo', 45, 'Marcação sem caixa na Itaúsa', fonteItausa(3)),
    ],
    acompanhar: ['Contratos, indexadores e sensibilidade ao CDI', 'Expansão da rede e renovação de contratos', 'Proventos e valor justo da participação, em separado'],
    separacao: 'No 3T25, a contribuição de R$ 84 mi somava R$ 193 mi de dividendos/JCP e −R$ 109 mi de valor justo. No 3T26, a ponte é R$ 168 mi + R$ 45 mi.',
  },
];
