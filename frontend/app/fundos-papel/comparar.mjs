// Comparador de FIIs de papel: o que a tela mostra a partir das métricas padronizadas (app/papel-metricas.mjs).
// Tudo puro, para node:test. Regras:
// - nenhum fundo é citado aqui: as colunas são os fundos que a API serve e a URL escolhe;
// - cada célula tem um estado dito por palavra: valor, "não divulgado" (a fonte não trouxe o campo), "não se aplica"
//   (a conta não existe para esta carteira, como "10 maiores" numa carteira de 6 linhas), "sem informe" (o documento
//   não foi importado) e "indisponível agora" (a ficha não pôde ser confirmada nesta consulta);
// - informe mensal e informe trimestral têm datas independentes; quando os fundos não estão na mesma data, o grupo
//   avisa por escrito e marca quem está fora da data de referência. Não há diferença, variação nem ordem entre fundos.
import { lacunasEmFrase } from '../componentes/papel/fontes.mjs';
import { competencia, dataCurta, numeroFixo } from '../componentes/formato.mjs';
import { pct, reais, reaisEmMilhoes } from '../graficos/base.mjs';
import { competenciasDoGrupo, fonteContestada } from '../papel-metricas.mjs';

const finito = v => typeof v === 'number' && Number.isFinite(v);
const percentual = casas => v => pct(100 * v, casas);

/** Os dois grupos de métricas, cada um com a data da sua fonte. */
export const GRUPOS = Object.freeze({
  mensal: Object.freeze({
    chave: 'mensal', titulo: 'Informe mensal', documento: 'informe mensal', campoData: 'competencia', data: competencia,
    unidadeData: 'mês',
    linhas: Object.freeze([
      { chave: 'patrimonioLiquido', rotulo: 'Patrimônio líquido', formato: v => reaisEmMilhoes(v) },
      { chave: 'valorAtivo', rotulo: 'Ativo total', formato: v => reaisEmMilhoes(v) },
      { chave: 'numeroCotistas', rotulo: 'Cotistas', formato: v => numeroFixo(v, 0) },
      { chave: 'valorPatrimonialCota', rotulo: 'Cota patrimonial', nota: 'não é preço de bolsa', formato: v => reais(v) },
      { chave: 'patrimonioPorCotista', rotulo: 'PL por cotista', calculo: true, formato: v => reais(v) },
      { chave: 'ativoSobrePatrimonio', rotulo: 'Ativo total sobre PL', calculo: true, formato: percentual(1) },
    ]),
  }),
  trimestral: Object.freeze({
    chave: 'trimestral', titulo: 'Carteira declarada (informe trimestral)', documento: 'informe trimestral',
    campoData: 'dataReferencia', data: dataCurta, unidadeData: 'dia',
    linhas: Object.freeze([
      { chave: 'posicoes', rotulo: 'Posições declaradas', formato: v => numeroFixo(v, 0) },
      { chave: 'valorTotal', rotulo: 'Soma das posições', formato: v => reaisEmMilhoes(v) },
      { chave: 'posicoesCredito', rotulo: 'Posições de CRI/CRA', calculo: true, formato: v => numeroFixo(v, 0), carteira: true },
      { chave: 'fracaoCredito', rotulo: '% da soma em CRI/CRA', calculo: true, formato: percentual(1), carteira: true },
      { chave: 'fracaoCreditoSemCodigo', rotulo: '% do valor de CRI/CRA sem código reconhecido', calculo: true,
        formato: percentual(1), carteira: true, credito: true },
      { chave: 'maiorPosicao', rotulo: 'Maior posição', nota: '% da soma das posições', calculo: true,
        formato: percentual(1), carteira: true, faixa: 1 },
      { chave: 'cincoMaiores', rotulo: '5 maiores posições', nota: '% da soma das posições', calculo: true,
        formato: percentual(1), carteira: true, faixa: 5 },
      { chave: 'dezMaiores', rotulo: '10 maiores posições', nota: '% da soma das posições', calculo: true,
        formato: percentual(1), carteira: true, faixa: 10 },
    ]),
  }),
});

/** Textos dos estados sem número. O estado é o contrato; o texto é o que a tela escreve. */
export const TEXTO_ESTADO = Object.freeze({
  'nao-divulgado': 'não divulgado', 'nao-se-aplica': 'não se aplica', indisponivel: 'indisponível agora',
});

/**
 * Lacunas do contrato da ficha (docs/api-fiis-papel.md; enum Lacuna de CatalogoFiiPapel.java), em frase, e o grupo de
 * métricas a que cada uma se refere.
 */
export const SEM_POSICOES = 'INFORME_TRIMESTRAL_SEM_POSICOES';
export const LACUNAS_DO_INFORME = Object.freeze({
  SEM_INFORME_MENSAL_IMPORTADO: { grupo: 'mensal', frase: 'nenhum informe mensal importado' },
  SEM_INFORME_TRIMESTRAL_IMPORTADO: { grupo: 'trimestral', frase: 'nenhum informe trimestral importado' },
  FONTE_TRIMESTRAL_CONTESTADA: { grupo: 'trimestral', frase: 'fonte trimestral contestada: comparação suspensa até revisão documental' },
  FONTE_MENSAL_CONTESTADA: { grupo: 'mensal', frase: 'fonte mensal contestada: comparação suspensa até revisão documental' },
  [SEM_POSICOES]: { grupo: 'trimestral', frase: 'informe importado sem linhas de posição: isso não prova carteira vazia' },
});

/**
 * O campo `lacunas` da ficha, lido: [{ codigo, grupo, frase, reconhecida }], ou null quando a resposta não trouxe a
 * lista (a tela diz isso; não supõe "nenhuma lacuna"). Código fora do contrato fica como não reconhecido, com
 * grupo null: a tela não sabe a que informe ele se refere e o mostra nos dois. Item que não é código é descartado.
 */
export function lacunasDoFundo(lista) {
  if (!Array.isArray(lista)) return null;
  // nenhum item some: o que a tela não conhece, ou nem tem formato de código, é dito como não reconhecido
  const frases = Object.fromEntries(Object.entries(LACUNAS_DO_INFORME).map(([codigo, l]) => [codigo, l.frase]));
  return lacunasEmFrase([...new Set(lista)], frases, c => 'lacuna não reconhecida pela tela' + (c ? ' (' + c + ')' : ''))
    // itens sem formato de código dão todos a mesma frase: um só basta para a tela dizer que há lacuna não reconhecida
    .filter((l, i, todas) => todas.findIndex(o => o.frase === l.frase) === i)
    .map(l => ({ ...l, grupo: LACUNAS_DO_INFORME[l.codigo]?.grupo ?? null }));
}

/**
 * O informe trimestral do fundo veio sem posições? A API diz isso em `lacunas`; a contagem zero é a mesma informação
 * e vale quando o campo não vem (ou vem sem o código), como no catálogo.
 */
export const informeSemPosicoes = fundo => fundo?.metricas?.trimestral?.posicoes === 0
  || (fundo?.lacunas ?? []).some(l => l.codigo === SEM_POSICOES);

/**
 * A linha "O que a fonte dos dados aponta" de um grupo, uma célula por fundo: [{ ticker, estado, frases }].
 * estado: 'lacunas' (frases: as do grupo e as não reconhecidas), 'nenhuma' (a lista veio e nada toca este grupo),
 * 'sem-campo' (a resposta não trouxe a lista) ou 'indisponivel' (a ficha não pôde ser confirmada).
 */
export function apontamentosDoGrupo(grupo, fundos) {
  return fundos.map(f => {
    if (!f.disponivel) return { ticker: f.ticker, estado: 'indisponivel', frases: [TEXTO_ESTADO.indisponivel] };
    if (!f.lacunas) return { ticker: f.ticker, estado: 'sem-campo', frases: ['a resposta não trouxe a lista de lacunas'] };
    const frases = f.lacunas.filter(l => l.grupo === grupo.chave || !l.reconhecida).map(l => l.frase);
    return frases.length ? { ticker: f.ticker, estado: 'lacunas', frases }
      : { ticker: f.ticker, estado: 'nenhuma', frases: ['nenhuma lacuna apontada'] };
  });
}

/**
 * Uma célula da tabela: { estado, texto, motivo }. estado: 'valor' | 'nao-divulgado' | 'nao-se-aplica' |
 * 'sem-informe' | 'indisponivel'. `fundo` é { ticker, disponivel, metricas, lacunas } (metricas de metricasDoFundo,
 * lacunas de lacunasDoFundo).
 * "Não se aplica" tem motivo escrito, para não se confundir com campo que a fonte deixou em branco.
 */
export function celula(grupo, linha, fundo) {
  if (!fundo?.disponivel || !fundo.metricas) return { estado: 'indisponivel', texto: TEXTO_ESTADO.indisponivel, motivo: null };
  const g = fundo.metricas[grupo.chave];
  if (!g) return { estado: 'sem-informe', texto: 'sem ' + grupo.documento, motivo: null };
  if (fonteContestada(fundo.ficha, grupo.chave)
    || (fundo.lacunas ?? []).some(l => l.codigo === 'FONTE_' + grupo.chave.toUpperCase() + '_CONTESTADA'))
    return { estado: 'indisponivel', texto: 'fonte contestada', motivo: 'comparação suspensa até revisão documental' };
  const v = g[linha.chave];
  const na = motivo => ({ estado: 'nao-se-aplica', texto: TEXTO_ESTADO['nao-se-aplica'], motivo });
  // Informe trimestral sem posições não prova carteira vazia (docs/api-fiis-papel.md): as contas do site sobre a
  // carteira não se aplicam, e os dois campos do informe saem com a ressalva escrita ao lado.
  const vazio = grupo.chave === 'trimestral' && informeSemPosicoes(fundo);
  if (linha.carteira && vazio) return na('informe sem posições');
  if (finito(v)) return { estado: 'valor', texto: linha.formato(v), motivo: vazio ? 'informe sem posições: não prova carteira vazia' : null };
  if (linha.faixa && finito(g.posicoes) && g.posicoes < linha.faixa)
    return na('a carteira tem ' + numeroFixo(g.posicoes, 0) + (g.posicoes === 1 ? ' posição' : ' posições'));
  if (linha.credito && g.posicoesCredito === 0) return na('sem posição de CRI/CRA');
  // conta do site sem resultado: falta um campo ou o divisor não é positivo; o informe não deixou de divulgar nada aqui
  if (linha.calculo) return { estado: 'nao-se-aplica', texto: 'não calculado', motivo: 'falta um campo da conta ou o divisor não é positivo' };
  return { estado: 'nao-divulgado', texto: TEXTO_ESTADO['nao-divulgado'], motivo: null };
}

/** Linhas de um grupo, uma célula por fundo, na ordem pedida: [{ chave, rotulo, nota, calculo, celulas }]. */
export function linhasDoGrupo(grupo, fundos) {
  return grupo.linhas.map(l => ({ chave: l.chave, rotulo: l.rotulo, nota: l.nota ?? null, calculo: !!l.calculo,
    celulas: fundos.map(f => ({ ticker: f.ticker, ...celula(grupo, l, f) })) }));
}

/** Data de referência de um grupo: a mais comum entre os fundos; no empate, a mais recente. Sem data: null. */
export function referenciaDoGrupo(datas) {
  const conta = new Map();
  for (const d of datas) if (d) conta.set(d, (conta.get(d) ?? 0) + 1);
  return [...conta.entries()].sort((a, b) => b[1] - a[1] || b[0].localeCompare(a[0]))[0]?.[0] ?? null;
}

const lista = itens => (itens.length <= 1 ? itens.join('')
  : itens.slice(0, -1).join(', ') + ' e ' + itens.at(-1));

/**
 * O aviso de datas de um grupo. { iguais, referencia, texto, fora, ausentes, indisponiveis, datas }:
 * - iguais: todos os fundos têm o informe e na mesma data (de competenciasDoGrupo);
 * - referencia: a data mais comum (empate: a mais recente); fora: tickers com outra data, que a tela marca por
 *   palavra e textura; ausentes: tickers sem o informe; indisponiveis: tickers cuja ficha não pôde ser confirmada;
 * - datas: { ticker: texto da data } de quem tem o informe.
 */
export function avisoDeCompetencias(grupo, fundos) {
  const dataDe = f => (f.disponivel ? f.metricas?.[grupo.chave]?.[grupo.campoData] ?? null : null);
  const comps = competenciasDoGrupo(fundos.map(f => (f.disponivel ? f.metricas : null)))[grupo.chave];
  const referencia = referenciaDoGrupo(fundos.map(dataDe));
  const indisponiveis = fundos.filter(f => !f.disponivel).map(f => f.ticker);
  const ausentes = fundos.filter(f => f.disponivel && !dataDe(f)).map(f => f.ticker);
  const com = fundos.filter(f => dataDe(f));
  const fora = com.filter(f => dataDe(f) !== referencia).map(f => f.ticker);
  const datas = Object.fromEntries(com.map(f => [f.ticker, grupo.data(dataDe(f))]));
  const frases = [];
  if (comps.datas.length > 1) {
    frases.push('Competências diferentes: ' + com.map(f => f.ticker + ' ' + datas[f.ticker]).join(', ') + '.',
      'Os valores não são do mesmo ' + grupo.unidadeData + '.');
  } else if (comps.iguais) {
    frases.push('Mesma competência: ' + grupo.data(referencia) + '.');
  }
  if (ausentes.length) frases.push(lista(ausentes) + ' sem ' + grupo.documento + ' importado.');
  if (indisponiveis.length) frases.push(lista(indisponiveis) + ' com dados indisponíveis agora.');
  if (comps.datas.length === 1 && !comps.iguais) {
    frases.push(com.length > 1 ? 'Os demais são da mesma competência: ' + grupo.data(referencia) + '.'
      : 'Só ' + com[0].ticker + ' tem o ' + grupo.documento + ', de ' + grupo.data(referencia) + '.');
  }
  if (comps.datas.length === 0 && !ausentes.length && !indisponiveis.length) frases.push('Nenhum fundo escolhido.');
  return { iguais: comps.iguais, referencia, texto: frases.join(' '), fora, ausentes, indisponiveis, datas };
}

/**
 * Barras de uma métrica, uma por fundo, para o gráfico na mesma escala: [{ ticker, valor, texto, estado, data, outra }].
 * valor só existe no estado 'valor'; outra: o fundo está fora da data de referência do grupo (hachura + data no rótulo).
 */
export function barrasDaMetrica(grupo, chave, fundos, aviso) {
  const linha = grupo.linhas.find(l => l.chave === chave);
  return fundos.map(f => {
    const c = celula(grupo, linha, f);
    return { ticker: f.ticker, estado: c.estado, texto: c.texto, motivo: c.motivo,
      valor: c.estado === 'valor' ? f.metricas[grupo.chave][chave] : null,
      data: aviso.datas[f.ticker] ?? null, outra: aviso.fora.includes(f.ticker) };
  });
}

/** Faixas de concentração por fundo, para o gráfico: [{ ticker, estado, texto, data, outra, faixas: [barra] }]. */
export function concentracaoDosFundos(fundos, aviso) {
  const grupo = GRUPOS.trimestral;
  const faixas = grupo.linhas.filter(l => l.faixa);
  return fundos.map(f => {
    const base = celula(grupo, faixas[0], f);
    const semGrupo = base.estado === 'sem-informe' || base.estado === 'indisponivel';
    return { ticker: f.ticker, estado: semGrupo ? base.estado : 'valor', texto: semGrupo ? base.texto : null,
      data: aviso.datas[f.ticker] ?? null, outra: aviso.fora.includes(f.ticker),
      faixas: semGrupo ? [] : faixas.map(l => {
        const c = celula(grupo, l, f);
        return { n: l.faixa, rotulo: l.rotulo, estado: c.estado, texto: c.texto, motivo: c.motivo,
          valor: c.estado === 'valor' ? f.metricas.trimestral[l.chave] : null };
      }) };
  });
}

/** Quantos tipos de ativo ganham textura própria na barra de composição; os demais se somam em "Demais tipos". */
export const TIPOS_COM_TEXTURA = 5;
export const DEMAIS_TIPOS = 'Demais tipos';

/**
 * Composição por tipo, alinhada entre fundos: mesmos tipos, na mesma ordem, em todos.
 * `carteiras`: [{ ticker, estado, texto, composicao }] com composicao de composicaoPorTipo (ou null sem carteira).
 * As categorias saem dos dados (nenhuma lista fixa): a ordem é a da soma das frações entre os fundos, da maior para a
 * menor (empate: nome). Devolve { tipos, comTextura, demais, fundos: [{ ticker, estado, texto, partes, barra }] }:
 * - partes: uma por tipo, todas, com fracao (0 quando a carteira declarada não tem o tipo), valor e posicoes;
 * - barra: os segmentos do desenho: os `limite` primeiros tipos e, se houver mais, a soma dos demais.
 */
export function composicaoEntreFundos(carteiras, limite = TIPOS_COM_TEXTURA) {
  const peso = new Map();
  for (const c of carteiras) for (const p of c.composicao ?? []) {
    peso.set(p.tipo, (peso.get(p.tipo) ?? 0) + (finito(p.fracao) ? p.fracao : 0));
  }
  const tipos = [...peso.entries()].sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0], 'pt-BR')).map(([t]) => t);
  const comTextura = tipos.slice(0, limite), demais = tipos.slice(limite);
  const fundos = carteiras.map(c => {
    const desenhavel = Array.isArray(c.composicao) && c.composicao.length > 0 && c.composicao.every(p => finito(p.fracao));
    if (!desenhavel) return { ticker: c.ticker, estado: c.estado === 'valor' ? 'nao-se-aplica' : c.estado,
      texto: c.estado === 'valor' ? 'informe sem posições' : c.texto, data: c.data ?? null, outra: !!c.outra, partes: [], barra: [] };
    const de = tipo => c.composicao.find(p => p.tipo === tipo);
    const partes = tipos.map(tipo => ({ tipo, fracao: de(tipo)?.fracao ?? 0, valor: de(tipo)?.valor ?? 0,
      posicoes: de(tipo)?.posicoes ?? 0 }));
    const barra = partes.slice(0, limite).map((p, i) => ({ ...p, indice: i }));
    if (demais.length) {
      const resto = partes.slice(limite);
      barra.push({ tipo: DEMAIS_TIPOS, indice: limite, fracao: resto.reduce((s, p) => s + p.fracao, 0),
        valor: resto.reduce((s, p) => s + p.valor, 0), posicoes: resto.reduce((s, p) => s + p.posicoes, 0) });
    }
    return { ticker: c.ticker, estado: 'valor', texto: null, data: c.data ?? null, outra: !!c.outra, partes, barra };
  });
  return { tipos, comTextura, demais, fundos };
}

/** Endereço da comparação sem um dos fundos (os demais, na mesma ordem). */
export const semOFundo = (tickers, ticker) => tickers.filter(t => t !== ticker);

/**
 * A carteira de cada fundo para a barra de composição: [{ ticker, estado, texto, data, outra, composicao }].
 * `fundos` trazem a ficha validada (ou null); `porTipo` é composicaoPorTipo, passado por quem chama. Fundo sem informe
 * trimestral ou com a ficha indisponível fica com a palavra do estado e composicao null: nada é desenhado para ele.
 */
export function carteirasDosFundos(fundos, aviso, porTipo) {
  const grupo = GRUPOS.trimestral;
  return fundos.map(f => {
    const base = celula(grupo, grupo.linhas[0], f);
    const semGrupo = base.estado === 'sem-informe' || base.estado === 'indisponivel';
    const ativos = !semGrupo && Array.isArray(f.ficha?.ativos) ? f.ficha.ativos : [];
    return { ticker: f.ticker, estado: semGrupo ? base.estado : 'valor', texto: semGrupo ? base.texto : null,
      data: aviso.datas[f.ticker] ?? null, outra: aviso.fora.includes(f.ticker),
      composicao: ativos.length && !informeSemPosicoes(f) ? porTipo(ativos) : null };
  });
}
