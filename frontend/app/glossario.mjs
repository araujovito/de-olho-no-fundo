// Siglas e termos do site e a regra "toda sigla e todo termo técnico explicados na primeira vez" (docs/ROTEIRO-leitura.md,
// princípio 3, Etapas 2 e 8). Fonte única: o glossário de /sobre#glossario é gerado daqui, e o teste (node --test) e o
// script de leitura do CI (scripts/leitura.mjs, sobre o texto de cada rota no navegador) usam a mesma função.
// A explicação conta se aparece antes da primeira ocorrência na ordem de leitura, ou logo depois dela (até 80
// caracteres: "CRAs (certificados de recebíveis do agronegócio)").
import { createElement as h, Fragment } from 'react';

/**
 * tipo: 'sigla' ou 'termo'. extenso: o nome por extenso da sigla (vai no title do <abbr>). curta: a explicação de
 * poucas palavras que o texto põe ao lado do termo na primeira vez (contém uma das formas de explica). definicao: a
 * linha do glossário, para o leigo. explica: as formas aceitas como explicação no texto (sem diferenciar caixa nem
 * acento). variantes: outras grafias (plural). semCaixa: casa sem diferenciar maiúsculas (termos comuns, que abrem
 * frase com maiúscula). ignorar: usos que não são o termo, como "DF" de Distrito Federal numa lista de estados.
 */
export const GLOSSARIO = Object.freeze({
  Fiagro: { tipo: 'sigla', extenso: 'Fundo de Investimento nas Cadeias Produtivas Agroindustriais',
    curta: 'fundo do agronegócio',
    definicao: 'Fundo de investimento nas cadeias produtivas agroindustriais. Aplica em ativos do agronegócio, como CRAs e cotas de outros Fiagros. As cotas do RURA11 são negociadas em bolsa.',
    explica: ['cadeias produtivas agroindustriais', 'fundo do agronegócio', 'fundos do agronegócio'], variantes: ['Fiagros'] },
  PL: { tipo: 'sigla', extenso: 'patrimônio líquido', curta: 'patrimônio líquido',
    definicao: 'Patrimônio líquido: o valor total do fundo, o que ele tem menos o que deve.',
    explica: ['patrimônio líquido'] },
  CVM: { tipo: 'sigla', extenso: 'Comissão de Valores Mobiliários', curta: 'Comissão de Valores Mobiliários',
    definicao: 'Comissão de Valores Mobiliários: o órgão que regula os fundos e recebe os documentos oficiais.',
    explica: ['Comissão de Valores Mobiliários'] },
  CDA: { tipo: 'sigla', extenso: 'Composição e Diversificação das Aplicações', curta: 'carteira declarada pelo fundo a cada trimestre',
    definicao: 'Composição e Diversificação das Aplicações: a carteira que o fundo declara à CVM, título por título, a cada três meses.',
    explica: ['Composição e Diversificação das Aplicações', 'carteira declarada'], variantes: ['CDAs'] },
  DF: { tipo: 'sigla', extenso: 'demonstrações financeiras', curta: 'demonstrações financeiras',
    definicao: 'Demonstrações financeiras: o balanço semestral ou anual do fundo, conferido por um auditor independente.',
    explica: ['demonstrações financeiras', 'demonstração financeira'],
    // "DF - GO - TO": Distrito Federal numa lista de estados, não a sigla do documento
    ignorar: [/(?<![\p{L}\d])DF(?=\s*-\s*\p{Lu}{2}(?![\p{L}\d]))/gu, /(?<=(?<![\p{L}\d])\p{Lu}{2}\s*-\s*)DF(?![\p{L}\d])/gu] },
  CRA: { tipo: 'sigla', extenso: 'certificado de recebíveis do agronegócio', curta: 'certificado de recebíveis do agronegócio',
    definicao: 'Certificado de recebíveis do agronegócio: título de dívida ligado a um devedor do agro.',
    explica: ['certificado de recebíveis do agronegócio', 'certificados de recebíveis do agronegócio'], variantes: ['CRAs'] },
  CRI: { tipo: 'sigla', extenso: 'certificado de recebíveis imobiliários', curta: 'certificado de recebíveis imobiliários',
    definicao: 'Certificado de recebíveis imobiliários: título de dívida ligado a um devedor do setor imobiliário.',
    explica: ['certificado de recebíveis imobiliários', 'certificados de recebíveis imobiliários'], variantes: ['CRIs'] },
  CPR: { tipo: 'sigla', extenso: 'cédula de produto rural', curta: 'cédula de produto rural',
    definicao: 'Cédula de produto rural: título em que o produtor promete entregar a produção, ou pagar o valor dela, numa data.',
    explica: ['cédula de produto rural', 'cédulas de produto rural'], variantes: ['CPRs'] },
  CDCA: { tipo: 'sigla', extenso: 'certificado de direitos creditórios do agronegócio',
    curta: 'certificado de direitos creditórios do agronegócio',
    definicao: 'Certificado de direitos creditórios do agronegócio: título de dívida emitido por uma empresa do agro, com recebíveis dela como garantia.',
    explica: ['certificado de direitos creditórios do agronegócio'] },
  CDI: { tipo: 'sigla', extenso: 'Certificado de Depósito Interbancário', curta: 'taxa de juros de referência entre bancos',
    definicao: 'Taxa de juros de referência entre bancos. "CDI + 5%" quer dizer essa taxa mais 5 pontos ao ano.',
    explica: ['taxa de juros de referência entre bancos'] },
  FII: { tipo: 'sigla', extenso: 'fundo de investimento imobiliário', curta: 'fundo de investimento imobiliário',
    definicao: 'Fundo de investimento imobiliário. Até 05/2025, o RURA11 entregava o Informe Mensal nesse formato.',
    explica: ['fundo de investimento imobiliário', 'fundos de investimento imobiliário'],
    // "Fiagro FII Capsicum", "FIAGRO-FII": parte do nome próprio de um fundo, não a sigla usada no texto
    ignorar: [/(?<=Fiagro |FIAGRO[- ])FII(?![\p{L}\d])/gu] },
  FIDC: { tipo: 'sigla', extenso: 'fundo de investimento em direitos creditórios',
    curta: 'fundo de investimento em direitos creditórios',
    definicao: 'Fundo de investimento em direitos creditórios: fundo que compra recebíveis, como duplicatas e contratos.',
    explica: ['fundo de investimento em direitos creditórios', 'fundos de investimento em direitos creditórios'] },
  CNPJ: { tipo: 'sigla', extenso: 'Cadastro Nacional da Pessoa Jurídica', curta: 'número de registro na Receita Federal',
    definicao: 'Cadastro Nacional da Pessoa Jurídica: o número de registro de uma empresa ou de um fundo na Receita Federal.',
    explica: ['Cadastro Nacional da Pessoa Jurídica', 'registro na Receita Federal'] },
  DFP: { tipo: 'sigla', extenso: 'Demonstrações Financeiras Padronizadas', curta: 'Demonstrações Financeiras Padronizadas',
    definicao: 'Demonstrações Financeiras Padronizadas: o balanço anual que a companhia aberta entrega à CVM, num formulário padrão.',
    explica: ['Demonstrações Financeiras Padronizadas'] },
  'look-through': { tipo: 'termo', extenso: 'abrir a carteira de cada fundo investido',
    curta: 'abrir a carteira de cada fundo investido',
    definicao: 'Abrir a carteira de cada fundo investido para ver quem é o devedor no fim da cadeia.',
    explica: ['abre a carteira de cada fundo investido', 'abrir a carteira de cada fundo investido'], semCaixa: true },
  'Relatório Gerencial': { tipo: 'termo', curta: 'relatório mensal da gestora',
    definicao: 'Relatório mensal da gestora, em PDF. É o único documento que nomeia cada devedor.',
    explica: ['relatório mensal da gestora', 'relatórios mensais da gestora'], variantes: ['Relatórios Gerenciais'],
    semCaixa: true },
  'Informe Mensal': { tipo: 'termo', curta: 'formulário que o fundo entrega todo mês',
    definicao: 'Formulário que o fundo entrega todo mês à CVM, com o patrimônio, o valor da cota e o número de cotistas.',
    explica: ['entrega todo mês', 'entregue todo mês', 'entregues todo mês'], variantes: ['Informes Mensais'],
    semCaixa: true },
  'Fundos.NET': { tipo: 'termo', curta: 'sistema em que os fundos publicam os documentos',
    definicao: 'Sistema da B3 em que os fundos publicam os documentos oficiais que o site lê.',
    explica: ['sistema em que os fundos publicam', 'sistema da B3'] },
  competência: { tipo: 'termo', curta: 'mês a que os números se referem',
    definicao: 'O mês a que os números se referem. Não é a data em que o documento saiu.',
    explica: ['mês a que', 'meses a que'], variantes: ['competências'], semCaixa: true },
  'data-base': { tipo: 'termo', curta: 'dia a que os números se referem',
    definicao: 'O dia a que os números se referem, como 30/06/2026. Não é a data em que o documento saiu.',
    explica: ['dia a que', 'data a que'], variantes: ['datas-base'], semCaixa: true },
  'cota patrimonial': { tipo: 'termo', curta: 'patrimônio dividido pelo número de cotas',
    definicao: 'O patrimônio líquido dividido pelo número de cotas. Não é o preço da cota na bolsa.',
    explica: ['dividido pelo número de cotas'], variantes: ['cotas patrimoniais'], semCaixa: true },
  exposição: { tipo: 'termo', curta: 'quanto o fundo tem aplicado',
    definicao: 'Quanto o fundo tem aplicado num devedor, como a gestora informa. Não é estimativa do que o fundo vai receber.',
    explica: ['quanto o fundo tem aplicado', 'quanto o RURA11 tem aplicado', 'quanto cada fundo tem aplicado'],
    variantes: ['exposições'], semCaixa: true },
  conciliação: { tipo: 'termo', curta: 'ligação de cada linha do relatório a uma posição da CDA',
    definicao: 'Ligação de cada linha do Relatório Gerencial a uma posição da CDA, com a evidência de cada ligação.',
    explica: ['ligação de cada linha', 'liga cada linha', 'ligar cada linha'], semCaixa: true },
  securitizadora: { tipo: 'termo', curta: 'empresa que emite o título; não é a devedora',
    definicao: 'Empresa que transforma a dívida de um devedor em títulos, como o CRA, e os vende a investidores. Não é a devedora.',
    explica: ['empresa que emite', 'empresas que emitem', 'transforma a dívida'], variantes: ['securitizadoras'],
    semCaixa: true },
  'emissor declarado': { tipo: 'termo', curta: 'quem a CDA aponta como emissor',
    definicao: 'Quem a CDA aponta como emissor do título. Pode ser a securitizadora, e não o devedor final.',
    explica: ['quem a CDA aponta', 'quem a CDA põe como emissor'], variantes: ['emissores declarados'], semCaixa: true },
  ressalva: { tipo: 'termo', curta: 'o que o auditor não conseguiu conferir',
    definicao: 'Parte da opinião do auditor em que ele diz o que não conseguiu conferir ou de que discorda.',
    explica: ['não conseguiu conferir', 'faltou evidência'], variantes: ['ressalvas'], semCaixa: true },
  provisão: { tipo: 'termo', curta: 'valor que o fundo separa porque pode não receber tudo',
    // numa ficha de companhia (banco, indústria) não há fundo: a explicação é a da contabilidade da empresa
    porContexto: { companhia: 'valor que a empresa reserva no balanço para perdas esperadas, como crédito que pode não ser pago' },
    definicao: 'Valor que se separa na contabilidade para uma perda que pode acontecer: no fundo, o que ele pode não receber; numa companhia, perdas esperadas com crédito e outros riscos. É estimativa contábil.',
    explica: ['pode não receber', 'separa na contabilidade', 'perdas esperadas'], variantes: ['provisões'], semCaixa: true },
  // Siglas e termos das páginas da Itaúsa e das investidas (escopo 'companhias'): o CI só os cobra nas rotas /itausa,
  // porque nas páginas do fundo eles não aparecem ou têm o próprio tratamento ("p.p." nos gráficos do RURA11).
  RI: { tipo: 'sigla', escopo: 'companhias', extenso: 'relações com investidores',
    curta: 'relações com investidores, a área da empresa que publica informações aos acionistas',
    definicao: 'Relações com investidores: a área da companhia que publica relatórios, apresentações e números gerenciais aos acionistas. O que ela publica não é auditado como as demonstrações.',
    explica: ['relações com investidores'] },
  ITR: { tipo: 'sigla', escopo: 'companhias', extenso: 'Informações Trimestrais', curta: 'Informações Trimestrais, o formulário de cada trimestre',
    definicao: 'Informações Trimestrais: o formulário que a companhia aberta entrega à CVM a cada trimestre, com as demonstrações revisadas pelo auditor.',
    explica: ['Informações Trimestrais'] },
  DFC: { tipo: 'sigla', escopo: 'companhias', extenso: 'demonstração dos fluxos de caixa', curta: 'demonstração dos fluxos de caixa',
    definicao: 'Demonstração dos fluxos de caixa: quanto dinheiro entrou e saiu no período, separado em operação, investimento e financiamento.',
    explica: ['demonstração dos fluxos de caixa', 'demonstrações dos fluxos de caixa'] },
  'p.p.': { tipo: 'sigla', escopo: 'companhias', extenso: 'pontos percentuais', curta: 'pontos percentuais',
    definicao: 'Pontos percentuais: a diferença entre dois percentuais. De 13,27% para 14,0% são 0,73 p.p.',
    explica: ['pontos percentuais', 'ponto percentual'] },
  EBITDA: { tipo: 'sigla', escopo: 'companhias', extenso: 'lucro antes de juros, impostos, depreciação e amortização',
    curta: 'lucro antes de juros, impostos, depreciação e amortização',
    definicao: 'Lucro antes de juros, impostos, depreciação e amortização. É medida gerencial: cada empresa define o que exclui, e ela não é caixa.',
    explica: ['antes de juros, impostos'] },
  JCP: { tipo: 'sigla', escopo: 'companhias', extenso: 'juros sobre capital próprio', curta: 'juros sobre capital próprio, um tipo de provento',
    definicao: 'Juros sobre capital próprio: provento que a companhia paga ao acionista e deduz como despesa no imposto de renda.',
    explica: ['juros sobre capital próprio', 'juros sobre o capital próprio'] },
  capex: { tipo: 'termo', escopo: 'companhias', curta: 'investimento em ativos fixos, como obras e equipamentos',
    definicao: 'Investimento em ativos fixos, como obras, redes e equipamentos. O número divulgado é gerencial.',
    explica: ['investimento em ativos fixos', 'investimentos em ativos fixos'], semCaixa: true },
  BRGAAP: { tipo: 'sigla', escopo: 'companhias', extenso: 'práticas contábeis adotadas no Brasil',
    curta: 'práticas contábeis adotadas no Brasil (no banco, as do Banco Central)',
    definicao: 'Práticas contábeis adotadas no Brasil. No Itaú Unibanco, são as regras do Banco Central, diferentes do IFRS.',
    explica: ['práticas contábeis adotadas no Brasil'] },
  IFRS: { tipo: 'sigla', escopo: 'companhias', extenso: 'International Financial Reporting Standards', curta: 'padrão contábil internacional',
    definicao: 'Padrão contábil internacional, usado nas demonstrações consolidadas das companhias abertas.',
    explica: ['padrão contábil internacional'] },
  ROE: { tipo: 'sigla', escopo: 'companhias', extenso: 'retorno sobre o patrimônio líquido', curta: 'retorno sobre o patrimônio líquido',
    definicao: 'Retorno sobre o patrimônio líquido: o lucro do período dividido pelo patrimônio dos acionistas.',
    explica: ['retorno sobre o patrimônio'] },
  equivalência: { tipo: 'termo', escopo: 'companhias', curta: 'parte do lucro da investida que entra no resultado da holding',
    definicao: 'Equivalência patrimonial: a parte do lucro ou prejuízo da investida que entra no resultado da holding, pelo percentual que ela tem. Não é caixa.',
    explica: ['parte do lucro da investida', 'parte do lucro ou prejuízo da investida', 'parte do lucro das investidas'],
    semCaixa: true },
  '3T26': { tipo: 'sigla', escopo: 'companhias', extenso: 'terceiro trimestre de 2026', curta: 'terceiro trimestre de 2026',
    definicao: 'Terceiro trimestre de 2026 (julho a setembro). 3T25 é o mesmo trimestre de 2025.',
    explica: ['terceiro trimestre'], variantes: ['3T25'] },
  '9M26': { tipo: 'sigla', escopo: 'companhias', extenso: 'nove primeiros meses de 2026', curta: 'nove primeiros meses de 2026',
    definicao: 'Nove primeiros meses de 2026 (janeiro a setembro). 9M25 é o mesmo período de 2025.',
    explica: ['nove primeiros meses', 'nove meses'], variantes: ['9M25'] },
  'valor justo': { tipo: 'termo', escopo: 'companhias', curta: 'valor de mercado estimado na data do balanço',
    definicao: 'Valor de mercado estimado de um ativo na data do balanço. A variação entra no resultado sem passar pelo caixa.',
    explica: ['valor de mercado estimado'], semCaixa: true },
  covenant: { tipo: 'termo', escopo: 'companhias', curta: 'limite de endividamento previsto no contrato de dívida',
    definicao: 'Limite previsto no contrato de dívida, como dívida líquida até certo múltiplo do EBITDA. A definição é a do contrato.',
    explica: ['limite de endividamento', 'previsto no contrato'], variantes: ['covenants'], semCaixa: true },
});

/** Só as siglas (compatibilidade com a Etapa 1; look-through entra por ter extenso). */
export const SIGLAS = Object.freeze(Object.fromEntries(Object.entries(GLOSSARIO)
  .filter(([, v]) => v.tipo === 'sigla' || v.extenso)));

/** Siglas que a home explica desde a Etapa 1. */
export const SIGLAS_DA_HOME = Object.freeze(['Fiagro', 'PL', 'CVM', 'CDA', 'DF', 'CRA', 'CDI', 'look-through']);

/** O que o CI confere em todas as rotas (Etapas 2 e 8): o glossário sem os termos de escopo restrito. */
export const CONFERIDOS = Object.freeze(Object.keys(GLOSSARIO).filter(t => !GLOSSARIO[t].escopo));

/** Nas rotas da Itaúsa e das investidas, o CI confere também os termos de escopo 'companhias'. */
export const CONFERIDOS_COMPANHIAS = Object.freeze(Object.keys(GLOSSARIO));

/** Os termos conferidos numa rota (caminho com ou sem consulta). */
export const conferidosDaRota = rota => (/^\/itausa(\/|\?|$)/.test(rota) ? CONFERIDOS_COMPANHIAS : CONFERIDOS);

/** Âncora do termo no glossário de /sobre: "glossario-cota-patrimonial". */
export function ancora(termo) {
  return 'glossario-' + termo.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase().replace(/[^a-z0-9]+/g, '-')
    .replace(/^-|-$/g, '');
}

const JANELA = 80;
const escapar = s => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
// tira acento sem mudar o comprimento de um texto em NFC: as posições continuam valendo no texto original
const simples = s => s.normalize('NFC').normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();

/** Posição da primeira ocorrência como palavra inteira (código como "CRA024002S4" não conta), ou -1. */
export function primeiraOcorrencia(texto, termo) {
  const s = GLOSSARIO[termo];
  if (!s) throw new Error('fora do glossário: ' + termo);
  // os usos a ignorar viram traços do mesmo tamanho: as posições do resto continuam valendo
  let alvo = texto;
  for (const re of s.ignorar ?? []) alvo = alvo.replace(re, m => '-'.repeat(m.length));
  const formas = [...(s.variantes ?? []), termo].map(escapar).join('|');
  const m = new RegExp(`(^|[^\\p{L}\\d])(${formas})(?![\\p{L}\\d])`, s.semCaixa ? 'iu' : 'u').exec(alvo);
  return m ? m.index + m[1].length : -1;
}

/**
 * Siglas e termos que aparecem no texto sem explicação antes da primeira ocorrência ou logo depois dela. texto: o que
 * o leitor vê, na ordem de leitura (innerText da página, ou o texto renderizado). Devolve [{ sigla, trecho }].
 */
export function siglasSemExplicacao(texto, siglas = SIGLAS_DA_HOME) {
  const plano = String(texto ?? '').normalize('NFC').replace(/\s+/g, ' ');
  const busca = simples(plano);
  const faltando = [];
  for (const sigla of siglas) {
    const i = primeiraOcorrencia(plano, sigla);
    if (i < 0) continue;
    const limite = i + sigla.length + JANELA;
    const explicada = GLOSSARIO[sigla].explica.some(e => {
      const j = busca.indexOf(simples(e));
      return j >= 0 && j < limite;
    });
    if (!explicada) faltando.push({ sigla, trecho: plano.slice(Math.max(0, i - 40), i + 40) });
  }
  return faltando;
}

/** <abbr> com o nome por extenso no title (dica no computador); o texto à volta continua trazendo a explicação. */
export function Sigla({ s, children }) {
  return h('abbr', { title: SIGLAS[s].extenso }, children ?? s);
}

/**
 * Primeira vez de uma sigla ou termo na página, com a explicação curta ao lado, do glossário: "CDA (carteira
 * declarada à CVM)", "exposição (quanto o fundo tem aplicado)". forma: a grafia no texto (plural, maiúscula).
 */
export function Explica({ t, forma, contexto }) {
  const g = GLOSSARIO[t];
  const nome = g.tipo === 'sigla' && g.extenso && t !== 'look-through' ? h(Sigla, { s: t }, forma ?? t) : (forma ?? t);
  return h(Fragment, null, nome, ' (', curtaNoContexto(t, contexto), ')');
}

/**
 * A explicação curta do termo no contexto da página: 'companhia' nas fichas da Itaúsa e das investidas, onde não há
 * fundo. Sem explicação própria para o contexto, vale a geral.
 */
export function curtaNoContexto(t, contexto) {
  const g = GLOSSARIO[t];
  return (contexto && g.porContexto?.[contexto]) ?? g.curta;
}

/** Lista curta de siglas e termos com a explicação de cada um, para uma legenda: "CRA: …; CRI: …". */
export function ExplicaLista({ termos, contexto, emFrases = false }) {
  const nome = t => (GLOSSARIO[t].tipo === 'sigla' && t !== 'look-through' ? h(Sigla, { s: t }) : t);
  // em frases: "RI: relações com investidores. ITR: …." — uma frase por termo, para a lista longa não virar uma frase só
  // A frase começa com maiúscula: "Equivalência: …"; sigla em minúscula (p.p.) vai depois do nome por extenso.
  const maiuscula = x => x.charAt(0).toUpperCase() + x.slice(1);
  if (emFrases) return h(Fragment, null, termos.map((t, i) => h(Fragment, { key: t }, i > 0 ? ' ' : null,
    /^\p{Ll}/u.test(t) && GLOSSARIO[t].tipo === 'sigla'
      ? h(Fragment, null, maiuscula(curtaNoContexto(t, contexto)), ' (', nome(t), ').')
      : h(Fragment, null, GLOSSARIO[t].tipo === 'termo' ? maiuscula(t) : nome(t), ': ', curtaNoContexto(t, contexto), '.'))));
  return h(Fragment, null, termos.map((t, i) => h(Fragment, { key: t }, i > 0 ? '; ' : null,
    nome(t), ', ', curtaNoContexto(t, contexto))));
}

/** O glossário de /sobre#glossario, gerado daqui: um termo por linha, com âncora própria. */
export function Glossario() {
  const termos = Object.keys(GLOSSARIO).sort((a, b) => a.localeCompare(b, 'pt-BR', { sensitivity: 'base' }));
  return h('dl', { className: 'ficha ficha-1' }, termos.map(t => h('div', { key: t, id: ancora(t) },
    h('dt', null, GLOSSARIO[t].tipo === 'sigla' ? h(Sigla, { s: t }) : t),
    h('dd', null, GLOSSARIO[t].definicao))));
}
