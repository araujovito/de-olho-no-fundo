// Abertura da ficha do RURA11: o parágrafo de análise que vem antes do gráfico e a nota que liga as posições do
// relatório mais recente à ressalva do auditor e às provisões da DF de 30/06/2026. Escrito com createElement (sem JSX), como os
// gráficos, para os testes renderizarem com node --test.
//
// Regras desta parte (ROTEIRO, seção 7, e docs/auditoria-df-2026-06.md):
// - cada número leva ao documento de onde saiu, com o id do Fundos.NET e a data-base no nome acessível e na linha de
//   fonte; número ausente aparece como "não informado", nunca como zero;
// - as duas fontes da nota (relatório e DF) aparecem separadas, cada uma com a sua data-base, e o texto diz que são
//   datas diferentes; a DF não é estendida ao mês do relatório;
// - exposição é o valor aplicado que a gestora informa, não uma estimativa do que o fundo vai receber;
// - vínculo que a DF não fecha pelo nome (devedor "pessoa física") aparece como provável, nunca como confirmado.
import { createElement as h, Fragment } from 'react';
import { competencia, dataCurta, montarLinhaDeFonte } from './componentes/formato.mjs';
import { linkDocumento, linkPagina, ordenar } from './devedores.mjs';
import { Sigla } from './glossario.mjs';

const FNET = 'https://fnet.bmfbovespa.com.br/fnet/publico/';
const umaCasa = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 2 });
const reaisMi = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });
const ptMil = new Intl.NumberFormat('pt-BR');
const pct2 = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

/**
 * Demonstrações Financeiras de 30/06/2026 com o relatório do auditor independente (PwC, assinado em 25/09/2026),
 * conferidas no PDF em 07/12/2026: opinião com ressalva nas pp. 2–3, nota 21 ("Informações adicionais") nas pp. 61–62.
 */
export const DF_JUNHO = Object.freeze({
  documento: 'Demonstrações Financeiras com relatório do auditor independente',
  documentoId: 1329258,
  dataBase: '2026-06-30',
  url: FNET + 'downloadDocumento?id=1329258',
  paginaParecer: 2,
  paginaNota21: 61,
});

/**
 * A ressalva, como o relatório do auditor a escreve (pp. 2–3): limitação de escopo sobre dois grupos de fundos
 * investidos, sem evidência suficiente da posição deles em 30/06/2026; "não foi praticável determinar a necessidade
 * de eventuais ajustes". Não há parágrafo de ênfase nem outro principal assunto de auditoria. A ressalva não trata dos
 * CRAs nem das provisões da nota 21.
 *
 * `chaves`: o nome que o Relatório Gerencial dá à cota de cada fundo citado, pelos pares de
 * docs/auditoria-df-2026-06.md (C → confirmado; N, a DF não decide pelo nome → provável). Insumos Milenio Terramagna
 * é a linha "TerraMagna"; Jatobá é "Portal Agro"; Mav e Mav II são "FIAGRO DC Mav"; Opea Biofinance é "Fiagro
 * Biotrop" (N); Fiagro Field Máquinas I é "Fiagro Maqcampo" (N).
 */
export const RESSALVA = Object.freeze({
  citacao: 'não foi praticável determinar a necessidade de eventuais ajustes',
  grupos: [
    { nome: 'Fundos Investidos I', fundos: 10, valorMil: 230797, percentualPl: 13.98, motivo: null,
      chaves: { fiagroquatrogeracoes: 'confirmado', fiagrofiicapsicum: 'confirmado', terramagna: 'confirmado',
        portalagro: 'confirmado', fiagrobiotrop: 'provavel', fiagropontorural: 'confirmado', fiagrodcmav: 'confirmado',
        fiagronagro: 'confirmado', fiagrolavoro: 'confirmado' } },
    { nome: 'Fundos Investidos II', fundos: 3, valorMil: 85484, percentualPl: 5.18,
      motivo: 'fundos que ainda não tinham completado o primeiro exercício social',
      chaves: { fiagroseteaguasnhagro: 'confirmado', fiagromaqcampo: 'provavel', fiagrobbm: 'confirmado' } },
  ],
});

/**
 * As cinco posições com provisão na nota 21 da DF de junho, na ordem da nota, com o nome que o Relatório Gerencial
 * dá a cada uma. `vinculo`: 'confirmado' quando a DF nomeia o devedor ou registra a substituição; 'provavel' quando a
 * DF diz só "pessoa física" e a ligação ao nome do relatório vem de taxa, valor e histórico (veredito I da auditoria
 * ou achado 2).
 */
export const NOTA_21 = Object.freeze([
  { item: '21(a)', chave: 'portalagro', nome: 'Portal Agro', vinculo: 'confirmado',
    comoLiga: 'A DF registra a provisão na cota do Fiagro Jatobá e diz que essa cota substituiu o CRA Portal Agro.' },
  { item: '21(b.1)', chave: 'josedomingoslot', nome: 'José Domingos Lot', vinculo: 'provavel',
    comoLiga: 'A DF identifica o devedor do CRA como pessoa física; a ligação ao nome do relatório vem do valor e da taxa (CDI + 5,00%).' },
  { item: '21(b.2)', chave: 'consentini', nome: 'Consentini', vinculo: 'provavel',
    comoLiga: 'A DF identifica o devedor do CRA024002S4 como pessoa física. A ligação vem da taxa (CDI + 4,80%) e do histórico; o valor da DF difere do relatório de 06/2026.' },
  { item: '21(b.3)', chave: 'lermen', nome: 'Lermen', vinculo: 'provavel',
    comoLiga: 'A DF identifica o devedor do CRA como pessoa física; a ligação ao nome do relatório vem do valor e da taxa (CDI + 4,85%).' },
  { item: '21(b.4)', chave: 'copagri', nome: 'Copagri', vinculo: 'confirmado',
    comoLiga: 'A DF nomeia a Copagri como devedora do CRA.' },
]);

export const VINCULO = Object.freeze({ confirmado: 'Confirmado na DF', provavel: 'Vínculo provável' });

const normalizar = t => String(t ?? '').normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase().trim();
const pctPl = v => umaCasa.format(v) + '%';
const mi = v => 'R$ ' + reaisMi.format(v) + ' mi';

/** Número com a fonte: texto, link e o nome acessível com documento, id e data-base. Sem valor, ausente. */
function numero(valor, formatar, fonte) {
  if (!Number.isFinite(valor)) return { texto: 'não informado', href: null, rotulo: null };
  const href = fonte?.href ?? null;
  return { texto: formatar(valor), href,
    rotulo: href ? `${formatar(valor)}: abrir ${fonte.descricao}` : null };
}

const descricaoRelatorio = (exposicao, pagina) => `o Relatório Gerencial ${competencia(exposicao.competencia)}`
  + ` (Fundos.NET, documento ${exposicao.relatorio?.documentoId})${pagina ? ', na página ' + pagina : ''}`;

/**
 * Números do parágrafo de análise, cada um com o link para o documento. exposicao: GET /exposicao/{AAAA-MM}
 * normalizada; informe: o Informe Mensal mais recente ({ competencia, patrimonioLiquido, fonteUrl }) ou null.
 */
export function numerosDaAnalise(exposicao, informe) {
  if (!exposicao || !Array.isArray(exposicao.devedores)) return null;
  const lista = ordenar(exposicao.devedores);
  const doc = exposicao.relatorio?.url ?? linkDocumento(exposicao.relatorio?.documentoId);
  const fonteDoc = { href: doc, descricao: descricaoRelatorio(exposicao) };
  const maior = lista[0] ?? null;
  const origemMaior = maior?.linhas?.[0]?.origem;
  const caixa = [...(exposicao.linhasSemDevedor ?? [])].filter(l => Number.isFinite(l?.percentualPl))
    .sort((a, b) => b.percentualPl - a.percentualPl)[0] ?? null;
  const top10 = exposicao.top10 && exposicao.top10.maiores === 10 ? exposicao.top10 : null;
  const paginaTop = origemMaior?.pagina;
  const informeId = informe?.fonteUrl && informe.fonteUrl.startsWith(FNET)
    ? Number(new URL(informe.fonteUrl).searchParams.get('id')) : null;
  return {
    competencia: exposicao.competencia,
    devedores: numero(lista.length || null, n => String(n), fonteDoc),
    top10: numero(top10?.percentualPl, pctPl, { href: linkPagina({ documentoId: exposicao.relatorio?.documentoId,
      pagina: paginaTop }) ?? doc, descricao: descricaoRelatorio(exposicao, paginaTop) }),
    maior: maior && { nome: maior.nome, chave: maior.chave,
      pl: numero(maior.percentualPl, pctPl, { href: linkPagina(origemMaior) ?? doc,
        descricao: descricaoRelatorio(exposicao, origemMaior?.pagina) }) },
    caixa: caixa && { nome: caixa.setor ?? 'Linha sem devedor',
      pl: numero(caixa.percentualPl, pctPl, { href: linkPagina(caixa.origem) ?? doc,
        descricao: descricaoRelatorio(exposicao, caixa.origem?.pagina) }) },
    pl: informe ? numero(Number.isFinite(informe.patrimonioLiquido) ? informe.patrimonioLiquido / 1e6 : null, mi,
      { href: informe.fonteUrl, descricao: `o Informe Mensal ${competencia(informe.competencia)}`
        + (informeId ? ` (Fundos.NET, documento ${informeId})` : ' (CVM)') })
      : numero(null),
    competenciaInforme: informe?.competencia ?? null,
    competenciaCda: exposicao.ligacao?.competenciaCda ?? null,
    mesmoMesCda: exposicao.ligacao?.mesmoMes === true,
  };
}

/** Um número do texto: link para a fonte, ou "não informado" (nunca zero, nunca link vazio). */
function Numero({ n }) {
  if (!n.href) return h('span', { className: 'num-ausente', 'data-numero': 'ausente' }, n.texto);
  return h('a', { className: 'num-fonte', href: n.href, target: '_blank', rel: 'noreferrer', 'aria-label': n.rotulo,
    title: n.rotulo, 'data-numero': 'fonte' }, h('strong', null, n.texto));
}

/** Parágrafo de análise do topo: curto, factual, cada número com a fonte. */
export function Analise({ exposicao, informe }) {
  const n = numerosDaAnalise(exposicao, informe);
  if (!n) return null;
  const comp = competencia(n.competencia);
  return h('p', { className: 'resposta abertura-analise' },
    `Em ${comp}, o Relatório Gerencial, relatório mensal da gestora, lista `, h(Numero, { n: n.devedores }), ' nomes, entre devedores e fundos investidos, no quadro de exposição (quanto o fundo tem aplicado). ',
    'Os 10 maiores somam ', h(Numero, { n: n.top10 }), ' do patrimônio líquido (', h(Sigla, { s: 'PL' }), ')',
    n.maior ? h(Fragment, null, '; o maior, ', h('a', { href: '/devedor/' + n.maior.chave }, n.maior.nome), ', tem ',
      h(Numero, { n: n.maior.pl }), '. ') : '. ',
    n.caixa ? h(Fragment, null, 'A maior linha sem devedor é ', n.caixa.nome, ', com ', h(Numero, { n: n.caixa.pl }),
      ' do PL. ') : null,
    'O patrimônio líquido informado à Comissão de Valores Mobiliários (', h(Sigla, { s: 'CVM' }), ')',
    ` em ${n.competenciaInforme ? competencia(n.competenciaInforme) : 'competência não informada'} é de `,
    h(Numero, { n: n.pl }), '. ',
    n.competenciaCda
      ? (n.mesmoMesCda ? `A carteira declarada (CDA) é do mesmo mês.`
        : `A carteira declarada à CVM (CDA) mais recente é de ${competencia(n.competenciaCda)}; ${comp} não tem CDA.`)
      : 'Não há carteira declarada (CDA) ligada a este relatório.');
}

/**
 * Versão compacta das linhas de fonte (celular): um link por documento, com o nome e a competência à vista e, no nome
 * acessível, a origem, o id no Fundos.NET e a data de coleta. A data de coleta comum aos documentos fica à vista no
 * fim. Partes vindas de montarLinhaDeFonte; exportada para o teste.
 */
export function fontesCompactas(linhas) {
  return linhas.map(partes => {
    const fonte = partes.find(p => p.chave === 'fonte');
    const coleta = partes.find(p => p.chave === 'coleta')?.texto ?? null;
    const detalhe = [fonte.detalhe && (fonte.detalhe + (fonte.id ? ' ' + fonte.id : '')), coleta && 'coletado em ' + coleta]
      .filter(Boolean).join('; ');
    return { texto: fonte.texto, href: fonte.href, detalhe: detalhe ? ' (' + detalhe + ')' : '', coleta };
  });
}

/**
 * Linhas de fonte do parágrafo, no formato do LinhaDeFonte (mesma marcação e as mesmas partes). No celular, as linhas
 * completas dão lugar a uma linha só (fontesCompactas): as duas completas somavam ~125 px e empurravam o gráfico
 * principal para fora da primeira tela (docs/ROTEIRO-leitura.md, Etapa 1). A troca é só de CSS (site.css,
 * .fontes-analise); a versão escondida sai também da árvore de acessibilidade (display: none).
 */
export function FontesDaAnalise({ exposicao, informe, modoInforme }) {
  const linhas = [
    exposicao && montarLinhaDeFonte({ documento: 'Relatório Gerencial', url: exposicao.relatorio?.url,
      id: exposicao.relatorio?.documentoId, competencia: exposicao.competencia, coletadoEm: exposicao.relatorio?.coletadoEm }),
    informe && montarLinhaDeFonte({ documento: modoInforme === 'amostra' ? 'Informe Mensal FIAGRO (amostra)' : 'Informe Mensal FIAGRO',
      url: informe.fonteUrl, origem: 'CVM', competencia: informe.competencia, coletadoEm: informe.coletadoEm }),
  ].filter(p => p?.length);
  if (!linhas.length) return null;
  const compactas = fontesCompactas(linhas);
  const coletas = [...new Set(compactas.map(c => c.coleta))];
  const coletaComum = coletas.length === 1 && coletas[0] ? coletas[0] : null;
  return h('div', { className: 'fontes-analise' },
    linhas.map((partes, i) => h('p', { key: i, className: 'linha-fonte fonte-completa' }, partes.map(p =>
      h('span', { key: p.chave }, p.rotulo + ': ',
        p.href ? h('a', { href: p.href, target: '_blank', rel: 'noreferrer' }, p.texto) : h('strong', null, p.texto),
        p.chave === 'fonte' && p.detalhe ? h(Fragment, null, ' (', p.detalhe, p.id ? h(Fragment, null, ' ', h('code', null, String(p.id))) : null, ')') : null)))),
    h('p', { className: 'linha-fonte fonte-compacta' }, compactas.length > 1 ? 'Fontes: ' : 'Fonte: ',
      compactas.map((c, i) => h(Fragment, { key: i }, i > 0 ? ' · ' : null,
        c.href ? h('a', { href: c.href, target: '_blank', rel: 'noreferrer' }, c.texto,
          h('span', { className: 'so-leitor' }, c.detalhe))
          : h('strong', null, c.texto, h('span', { className: 'so-leitor' }, c.detalhe)))),
      coletaComum ? h(Fragment, null, ' · coleta ', h('strong', null, coletaComum)) : null));
}

/** O nome do relatório que contém o da nota como palavra inteira ("Consentini" → "Fiagro Consentini"). */
function outroNome(devedores, nome) {
  const alvo = normalizar(nome);
  const re = new RegExp('(^| )' + alvo.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '( |$)');
  return devedores.find(d => normalizar(d.nome) !== alvo && re.test(normalizar(d.nome))) ?? null;
}

/** Uma linha do relatório na nota: %PL e R$ com o link para a página da linha; sem a linha, null (ausente). */
function noRelatorio(exposicao, chave, urlDoc) {
  const d = exposicao.devedores.find(x => x.chave === chave);
  if (!d) return null;
  const origem = d.linhas?.[0]?.origem;
  // Devedor com linhas em mais de uma página (Portal Agro e Copagri em 10/2026: p. 11 e p. 12): o valor é a soma das
  // linhas, e o nome acessível diz isso; o link abre a primeira página.
  const paginas = [...new Set((d.linhas ?? []).map(l => l.origem?.pagina).filter(Number.isSafeInteger))];
  const onde = paginas.length > 1 ? `, soma das linhas nas páginas ${paginas.join(' e ')}` : '';
  const fonte = { href: linkPagina(origem) ?? urlDoc, descricao: descricaoRelatorio(exposicao, origem?.pagina) + onde };
  return { nome: d.nome, pl: numero(d.percentualPl, pctPl, fonte), valor: numero(d.valorMilhoes, mi, fonte) };
}

/**
 * O que a nota diz, como dados: as duas fontes (cada uma com documento, id, link e data-base), se as datas são
 * iguais, as cotas dos fundos da ressalva que o relatório mostrado traz e, para cada posição da nota 21, o que o
 * relatório traz com o mesmo nome.
 */
export function notaDaAuditoria(exposicao) {
  if (!exposicao || !Array.isArray(exposicao.devedores) || !exposicao.relatorio) return null;
  const relId = exposicao.relatorio.documentoId;
  const fontes = [
    { papel: 'posicoes', rotulo: 'Posições', documento: 'Relatório Gerencial', documentoId: relId,
      url: exposicao.relatorio.url ?? linkDocumento(relId), dataBase: exposicao.competencia,
      dataBaseTexto: competencia(exposicao.competencia) },
    { papel: 'auditoria', rotulo: 'Auditoria', documento: DF_JUNHO.documento, documentoId: DF_JUNHO.documentoId,
      url: DF_JUNHO.url, dataBase: DF_JUNHO.dataBase, dataBaseTexto: dataCurta(DF_JUNHO.dataBase) },
  ];
  const urlDoc = fontes[0].url;
  const mesmoMes = exposicao.competencia === DF_JUNHO.dataBase.slice(0, 7);
  const ressalva = RESSALVA.grupos.map(g => ({ ...g,
    cotas: Object.entries(g.chaves).map(([chave, vinculo]) => {
      const r = noRelatorio(exposicao, chave, urlDoc);
      return r && { chave, vinculo, ...r };
    }).filter(Boolean) }));
  const casos = NOTA_21.map(c => {
    const r = noRelatorio(exposicao, c.chave, urlDoc);
    const outro = r ? null : outroNome(exposicao.devedores, c.nome);
    return { ...c, noRelatorio: r, outro: outro && { nome: outro.nome, instrumentos: outro.instrumentos ?? [] } };
  });
  return { fontes, mesmoMes, ressalva, casos, competencia: exposicao.competencia,
    linkParecer: linkPagina({ documentoId: DF_JUNHO.documentoId, pagina: DF_JUNHO.paginaParecer }),
    linkNota21: linkPagina({ documentoId: DF_JUNHO.documentoId, pagina: DF_JUNHO.paginaNota21 }) };
}

/** Os parágrafos de texto corrido da nota (sem os números da lista), para a página e para os testes. */
export function textosDaNota(nota) {
  const comp = competencia(nota.competencia);
  const df = nota.fontes[1].dataBaseTexto;
  const [g1, g2] = RESSALVA.grupos;
  const grupo = g => `${g.fundos} fundos, R$ ${ptMil.format(g.valorMil)} mil, ${pct2.format(g.percentualPl)}% do PL`;
  return {
    titulo: nota.mesmoMes ? `Posições de ${comp} e auditoria de ${df}: documentos diferentes`
      : `Posições de ${comp} e auditoria de ${df}: datas diferentes`,
    abertura: nota.mesmoMes
      ? `O gráfico e a auditoria têm a mesma data-base, o dia a que os números se referem, mas são documentos diferentes, publicados separadamente.`
      : `O gráfico e a auditoria têm datas diferentes: as posições são de ${comp}; as demonstrações auditadas, de ${df}.`
        + ' Abaixo, cada fonte traz a sua data-base, a data a que os números se referem. O número do documento é o do'
        + ' Fundos.NET, sistema em que os fundos publicam os documentos.',
    // Resumo sempre à vista (o resto da nota fica recolhido): as duas datas, a ressalva sobre cotas de fundos
    // investidos, as provisões e o limite do que o site afirma, sem mudar o sentido do texto completo. Três frases
    // curtas (Etapa 4): a segunda frase antiga tinha 32 palavras, e a provisão ganhou a explicação de leigo (Etapa 8).
    resumo: nota.mesmoMes
      ? [`As posições do gráfico e as demonstrações financeiras (DF) auditadas têm a mesma data-base, ${comp}, mas são documentos diferentes.`,
        'Nelas, o auditor ressalvou que faltou evidência para conferir o valor de cotas de fundos investidos.',
        'A nota 21 registra provisões para o que o fundo pode não receber; o valor do relatório não as desconta.']
      : [`As posições do gráfico são de ${comp}; as demonstrações financeiras (DF) auditadas mais recentes são de ${df}: datas e documentos diferentes.`,
        'Nelas, o auditor ressalvou que faltou evidência para conferir o valor de cotas de fundos investidos.',
        `A nota 21 registra provisões para o que o fundo pode não receber; o site não presume que a ressalva e as provisões continuavam valendo em ${comp}.`],
    tituloDetalhe: 'Ler a nota completa: ressalva do auditor, provisões da nota 21 e as duas fontes',
    tituloRessalva: 'O relatório do auditor: opinião com ressalva',
    ressalva: `O auditor independente emitiu opinião com ressalva sobre as demonstrações de ${df}. A base é uma limitação`
      + ' de escopo: ele não obteve evidência de auditoria suficiente sobre a posição de dois grupos de fundos investidos'
      + ` naquela data. O primeiro grupo tem ${grupo(g1)}. O segundo tem ${grupo(g2)}: ${g2.motivo}.`
      + ` Por isso, o auditor escreve que "${RESSALVA.citacao}"`
      + ' nesses investimentos. O relatório do auditor não tem parágrafo de ênfase nem outro principal assunto de auditoria.'
      + ' A ressalva trata do valor dessas cotas; não trata dos CRAs (certificados de recebíveis do agronegócio) nem das'
      + ' provisões da nota 21.',
    cotasRessalva: `Cotas desses fundos no relatório de ${comp}, pelo nome que a gestora usa:`,
    limiteRessalva: nota.mesmoMes
      ? 'A ressalva diz que faltou evidência para conferir o valor dessas cotas; não diz que o valor estava errado.'
      : `A ressalva diz que faltou evidência para conferir o valor dessas cotas em ${df}; não diz que o valor estava errado. Este site não presume que a ressalva continuava valendo em ${comp}.`,
    tituloNota21: 'Provisões da nota 21',
    nota21: `A nota 21 das demonstrações de ${df} registra provisões em cinco posições, identificadas pelo código do título.`,
    nota21Lista: `Abaixo, cada uma como aparece no relatório de ${comp}, pelo nome que a gestora usa. O selo diz como a DF liga o código a esse nome.`,
    // Primeira vez que o CDI aparece na home (nas taxas dos casos abaixo).
    cdi: 'Nas taxas, CDI é a taxa de juros de referência entre bancos; "CDI + 5,00%" é essa taxa mais 5 pontos percentuais ao ano.',
    limites: [
      nota.mesmoMes
        ? `A provisão está nas demonstrações, não no relatório; o valor do relatório não a desconta.`
        : `As demonstrações descrevem ${df} e não informam a situação dessas posições em ${comp}. Este site não presume que as provisões de junho continuavam valendo em ${comp}, nem em que valor.`,
      'O valor de cada linha é a exposição que a gestora informa, isto é, quanto o fundo tem aplicado; não é uma estimativa do que o fundo vai receber.',
    ],
  };
}

function Fonte({ f }) {
  return h('li', { 'data-fonte': f.papel },
    h('strong', null, f.rotulo + ': '),
    h('a', { href: f.url, target: '_blank', rel: 'noreferrer' }, f.documento),
    ' · data-base ', h('strong', null, f.dataBaseTexto),
    ' · Fundos.NET, documento ', h('code', null, String(f.documentoId)));
}

const Selo = ({ vinculo }) => h('span', { className: 'selo' + (vinculo === 'provavel' ? ' selo-ausente' : '') }, VINCULO[vinculo]);

function Caso({ c, comp }) {
  const selo = h(Selo, { vinculo: c.vinculo });
  const noRel = c.noRelatorio
    ? h(Fragment, null, h(Numero, { n: c.noRelatorio.pl }), ' do PL (', h(Numero, { n: c.noRelatorio.valor }), `) em ${comp}`)
    : h(Fragment, null, h('span', { className: 'num-ausente', 'data-numero': 'ausente' }, 'não aparece com esse nome'),
      ` em ${comp}`, c.outro ? `; o relatório lista "${c.outro.nome}"`
        + (c.outro.instrumentos.length ? ` (${c.outro.instrumentos.join(', ')})` : '') + '; é outro instrumento, e esta nota não o liga à provisão de junho' : '');
  return h('li', { 'data-caso': c.chave },
    h('strong', null, c.nome), ': ', noRel, '. Nota ', c.item, ' da DF. ', selo, ' ', c.comoLiga);
}

/** Um grupo da ressalva: as cotas com o mesmo nome no relatório mostrado, cada %PL com a página da fonte. */
function GrupoDaRessalva({ g, comp }) {
  const fora = Object.keys(g.chaves).length - g.cotas.length;
  const cab = h(Fragment, null, h('strong', null, g.nome), ` (${pct2.format(g.percentualPl)}% do PL em 30/06/2026)`);
  if (g.cotas.length === 0) return h('li', { 'data-grupo': g.nome }, cab, ': ',
    h('span', { className: 'num-ausente', 'data-numero': 'ausente' }, `nenhum com o mesmo nome em ${comp}`), '.');
  // Os nomes viram lista (Etapa 4 do roteiro): em linha, eram uma "frase" de 38 palavras separadas por ponto e vírgula.
  return h('li', { 'data-grupo': g.nome }, cab,
    fora > 0 ? `. ${fora === 1 ? 'Um nome de junho não aparece' : fora + ' nomes de junho não aparecem'} no relatório de ${comp}.` : ':',
    h('ul', null, g.cotas.map(c => h('li', { key: c.chave }, c.nome, ' ', h(Numero, { n: c.pl }),
      c.vinculo === 'provavel' ? h(Fragment, null, ' ', h(Selo, { vinculo: c.vinculo })) : null))));
}

/**
 * Nota abaixo do gráfico: as posições do relatório ao lado da ressalva do auditor e das provisões da nota 21 da DF
 * de junho, com as duas fontes separadas e as duas datas escritas.
 */
export function NotaAuditoria({ exposicao }) {
  const nota = notaDaAuditoria(exposicao);
  if (!nota) return null;
  const t = textosDaNota(nota);
  const comp = competencia(nota.competencia);
  const link = (href, texto) => h('a', { href, target: '_blank', rel: 'noreferrer' }, texto);
  // Recolhível (docs/ROTEIRO-leitura.md, Etapa 1): no celular a nota aberta media 2.437 px, 22% da home, e empurrava as
  // perguntas para baixo. À vista ficam o título, o resumo de três frases curtas e o limite da exposição; o texto completo,
  // sem mudança, fica no <details>, que funciona sem JavaScript e é alcançável pelo teclado.
  return h('aside', { className: 'nota-auditoria', id: 'auditoria', 'aria-labelledby': 'titulo-auditoria' },
    h('h2', { id: 'titulo-auditoria' }, t.titulo),
    h('p', { className: 'nota-resumo', 'data-parte': 'resumo' }, t.resumo.join(' ')),
    h('p', { className: 'legenda', 'data-parte': 'exposicao' }, t.limites[1]),
    h('details', { className: 'nota-detalhe' },
    h('summary', null, t.tituloDetalhe),
    h('p', null, t.abertura),
    h('ul', { className: 'nota-fontes' }, nota.fontes.map(f => h(Fonte, { key: f.papel, f }))),
    h('div', { 'data-parte': 'ressalva' },
      h('h3', null, t.tituloRessalva),
      h('p', null, t.ressalva, ' ', link(nota.linkParecer, `Relatório do auditor, pp. 2–3 (documento ${DF_JUNHO.documentoId})`), '.'),
      h('p', null, t.cotasRessalva),
      h('ul', null, nota.ressalva.map(g => h(GrupoDaRessalva, { key: g.nome, g, comp }))),
      h('p', { className: 'nota-limite' }, t.limiteRessalva)),
    h('div', { 'data-parte': 'nota21' },
      h('h3', null, t.tituloNota21),
      h('p', null, t.nota21, ' ', link(nota.linkNota21, `Nota 21, pp. 61–62 (documento ${DF_JUNHO.documentoId})`), '. ',
        t.nota21Lista),
      h('p', { className: 'legenda' }, t.cdi),
      h('ul', { className: 'nota-casos' }, nota.casos.map(c => h(Caso, { key: c.chave, c, comp }))),
      h('p', { className: 'nota-limite' }, t.limites[0]))));
}
