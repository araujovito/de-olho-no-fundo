// Leitura das respostas da API da holding (docs/ROTEIRO-itausa.md, seção 3) para as páginas de /itausa. Só apresenta e
// confere: nenhum número é estimado aqui. Ausente continua ausente ("Não localizado", com o motivo), nunca zero. O que
// a página calcula (peso no valor líquido, por exemplo) sai com estado "calculado" e a fórmula escrita.
import { dataBR, dataValida } from './datas.mjs';
export { dataValida } from './datas.mjs';

export const CNPJ_ITAUSA = '61532644000115';
export const ROTAS_HOLDING = Object.freeze({
  inicio: '/itausa', cadeia: '/itausa/cadeia', conciliacoes: '/itausa/conciliacoes',
  somaDasPartes: '/itausa/soma-das-partes', proventos: '/itausa/proventos', governanca: '/itausa/governanca',
  riscoSetorial: '/itausa/risco-setorial',
});
export const RI_GERENCIAL = 'gerencial, RI';

/** Caminhos da API (a página consulta pelo servidor Next, como as outras). */
export const API = Object.freeze({
  participacoes: (cnpj = CNPJ_ITAUSA) => `/api/companhias/${cnpj}/participacoes`,
  cadeia: (cnpj = CNPJ_ITAUSA) => `/api/companhias/${cnpj}/cadeia`,
  conciliacoes: (periodo, cnpj = CNPJ_ITAUSA) => `/api/holdings/${cnpj}/conciliacoes`
    + (periodo ? '?periodo=' + encodeURIComponent(periodo) : ''),
  somaDasPartes: (data, cnpj = CNPJ_ITAUSA) => `/api/holdings/${cnpj}/soma-das-partes`
    + (data ? '?data=' + encodeURIComponent(data) : ''),
});

export const data = v => dataValida(v) ? dataBR(v) : 'data não informada';

const formatos = new Map();
const formato = (min, max) => {
  const k = min + ':' + max;
  if (!formatos.has(k)) formatos.set(k, new Intl.NumberFormat('pt-BR', { minimumFractionDigits: min, maximumFractionDigits: max }));
  return formatos.get(k);
};
const sinal = (v, texto) => (v < 0 ? '−' + texto : texto);

/** Número no padrão pt-BR, com o sinal tipográfico e até `max` casas: (-16000.1) → "−16.000,1". */
export function numero(v, max = 2, min = 0) {
  if (!Number.isFinite(v)) return null;
  return sinal(v, formato(min, max).format(Math.abs(v)));
}

const AUSENTE = { 'nao-localizado': 'Não localizado', 'nao-se-aplica': 'Não se aplica' };

/**
 * Texto de um número da API ({ valor, unidade, estado, motivo }). Ausente: "Não localizado" ou "Não se aplica", com o
 * motivo à parte; nunca zero. casas: máximo de casas decimais mostradas.
 */
export function valorEmTexto(n, { casas = 3, comUnidade = true } = {}) {
  if (!n || typeof n !== 'object' || !Number.isFinite(n.valor)) {
    return { texto: AUSENTE[n?.estado] ?? 'Não informado', ausente: true, motivo: n?.motivo ?? null };
  }
  const corpo = numero(n.valor, casas);
  const u = n.unidade;
  // dinheiro leva o sinal antes do símbolo (−R$ 3.330 mi), como no resto do site; o corpo já vem com o sinal
  const emReais = (sufixo) => (n.valor < 0 ? '−R$ ' + corpo.slice(1) : 'R$ ' + corpo) + sufixo;
  const texto = !comUnidade || !u ? corpo
    : u === '%' ? corpo + '%'
      : u === 'p.p.' ? corpo + ' p.p.'
        : u === 'R$ milhões' ? emReais(' mi')
          : u === 'BRL' ? emReais('')
            : corpo + ' ' + u;
  return { texto, ausente: false, motivo: n.motivo ?? null, calculado: n.estado === 'calculado' };
}

/** Rótulo do estado de um número: informado (pelo documento), calculado (pelo site ou pela API), ausente. */
export function rotuloDoEstado(estado) {
  return { informado: 'informado', calculado: 'cálculo', 'nao-localizado': 'não localizado', 'nao-se-aplica': 'não se aplica' }[estado]
    ?? 'estado não informado';
}

export const ehGerencialRi = origem => origem?.rotulo === RI_GERENCIAL;

/**
 * Origem de um número em partes legíveis: quem publicou (rótulo), documento e versão, entrega, página ou linha do
 * arquivo, SHA-256 abreviado e o link. Sem origem → null (número sem fonte não ganha linha que pareça fonte).
 */
export function descreverOrigem(o, comum = null) {
  if (!o || typeof o !== 'object') return null;
  if (mesmaFonte(o, comum)) {
    const onde = Number.isFinite(o.linha) ? 'linha ' + o.linha : Number.isFinite(o.pagina) ? 'página ' + o.pagina : null;
    if (onde) return { texto: onde, href: linkComPagina(o), gerencial: ehGerencialRi(o), curta: true };
  }
  const doc = o.documento == null ? null : /^\d+$/.test(String(o.documento)) ? 'documento ' + o.documento : String(o.documento);
  const partes = [
    o.rotulo ?? rotuloPeloArquivo(o.arquivo),
    doc && (o.versao != null ? `${doc}, versão ${o.versao}` : doc),
    o.entregaEm ? 'entregue em ' + data(o.entregaEm) : null,
    Number.isFinite(o.pagina) ? 'página ' + o.pagina : null,
    Number.isFinite(o.linha) && o.arquivo ? `linha ${o.linha} de ${nomeDoArquivo(o.arquivo)}` : null,
    o.coluna ? 'coluna ' + o.coluna : null,
    o.sha256 ? 'SHA-256 ' + String(o.sha256).slice(0, 8) + '…' : null,
  ].filter(Boolean);
  if (!partes.length) return null;
  return { texto: partes.join(' · '), href: linkComPagina(o), gerencial: ehGerencialRi(o) };
}

/** Mesmo documento e mesmo arquivo: a célula mostra só a linha, e a origem completa vai uma vez sob a tabela. */
export function mesmaFonte(o, comum) {
  return !!o && !!comum && String(o.documento) === String(comum.documento) && !!o.arquivo && !!comum.arquivo
    && nomeDoArquivo(o.arquivo) === nomeDoArquivo(comum.arquivo) && (o.sha256 ?? null) === (comum.sha256 ?? null);
}

/** Quem publicou, pelo nome do arquivo de dados abertos, quando a origem não traz rótulo (as respostas da fase I1). */
export function rotuloPeloArquivo(a) {
  const n = nomeDoArquivo(a ?? '');
  return /^fre_/.test(n) ? 'CVM, FRE' : /^itr_/.test(n) ? 'CVM, ITR' : /^dfp_/.test(n) ? 'CVM, DFP' : null;
}

/** Só o nome do arquivo, sem o ZIP de onde saiu: "itr_cia_aberta_2026.zip/x.csv" → "x.csv". */
export const nomeDoArquivo = a => String(a).split('/').at(-1);

/** Link do documento; com página, o fragmento #page= (o leitor de PDF do navegador abre na página). */
export function linkComPagina(o) {
  if (typeof o?.url !== 'string' || !/^https?:\/\//.test(o.url)) return null;
  return Number.isFinite(o.pagina) ? o.url.replace(/#.*$/, '') + '#page=' + o.pagina : o.url;
}

const CNPJ = /^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/;
export const cnpjFormatado = c => (CNPJ.test(c ?? '') ? c.replace(CNPJ, '$1.$2.$3/$4-$5') : null);

// Nomes curtos para o diagrama, pelo CNPJ (a tabela mostra o nome como o FRE declara). Os do roteiro, seção 0.
const NOMES_CURTOS = Object.freeze({
  '60872504000123': 'Itaú Unibanco Holding', '04676564000108': 'IUPAR', '08827501000158': 'Aegea',
  '02846056000197': 'Motiva', '61079117000105': 'Alpargatas', '97837181000147': 'Dexco', '04992714000184': 'NTS',
  '03237583000167': 'Copa Energia', '50875903000194': 'Águas do Rio Investimentos', '54526082000131': 'Itautec',
  '61532644000115': 'Itaúsa',
});
/** Nome curto conhecido ou o nome declarado, como veio. */
export function nomeCurto(sociedade) {
  if (!sociedade) return 'Sociedade sem nome';
  if (sociedade.cnpj && NOMES_CURTOS[sociedade.cnpj]) return NOMES_CURTOS[sociedade.cnpj];
  if (/^ITH ZUX CAYMAN/i.test(sociedade.nome ?? '')) return 'ITH Zux Cayman';
  return sociedade.nome ?? 'Sociedade sem nome';
}
const mesma = (a, b) => (a?.cnpj && b?.cnpj ? a.cnpj === b.cnpj : (a?.nome ?? '') === (b?.nome ?? ''));

// ——— Cadeia societária (I1) ———

/** A resposta de /cadeia tem o que a página precisa? */
export function cadeiaValida(d) {
  return !!d && typeof d === 'object' && Array.isArray(d.participacoes) && Array.isArray(d.porSociedade)
    && !!d.vigente && typeof d.vigente.documento !== 'undefined';
}

/** Todas as sociedades abaixo de um nó, com os nomes e os números de cada elo. */
export function achatar(lista, caminho = [], elos = []) {
  const saida = [];
  for (const p of lista ?? []) {
    const aqui = [...caminho, nomeCurto(p.sociedade)];
    const elosAqui = [...elos, { sociedade: p.sociedade, numero: p.percentual }];
    saida.push({ ...p, caminho: aqui, elos: elosAqui });
    saida.push(...achatar(p.participacoes, aqui, elosAqui));
  }
  return saida;
}

/** O dia de entrega identifica a fonte. Não é a data-base acionária, mesmo quando coincide entre documentos. */
function fontesDoCaminho(elos = []) {
  const origens = elos.map(e => e.numero?.origem ?? null);
  const entregas = [...new Set(origens.map(o => dataValida(o?.entregaEm)).filter(Boolean))].sort();
  return { entregas, entregasDistintas: entregas.length > 1 };
}

const chaveDoCaminho = caminho => JSON.stringify(caminho.map(s => s?.cnpj ? ['cnpj', s.cnpj] : ['nome', s?.nome]));

/**
 * Uma linha por sociedade de nível 1. O cálculo por caminho conserva a fonte de cada elo, sem inferir uma data-base
 * comum nem somar o percentual indireto ao declarado. A ordem é a do percentual declarado, do maior para o menor.
 */
export function linhasDaCadeia(cadeia) {
  if (!cadeiaValida(cadeia)) return [];
  const porCaminho = new Map(cadeia.porSociedade.flatMap(s => (s.indiretas ?? []).map(i =>
    [chaveDoCaminho((i.caminho ?? []).slice(1)), i])));
  const abaixoPorCaminho = new Map();
  const linhas = cadeia.participacoes.filter(p => p.nivel === 1).map(p => {
    const s = cadeia.porSociedade.find(x => mesma(x.sociedade, p.sociedade)) ?? null;
    const primeiro = { sociedade: p.sociedade, numero: p.percentual };
    const abaixo = achatar(p.participacoes, [], [primeiro]).map(n => {
      const caminho = chaveDoCaminho(n.elos.map(e => e.sociedade));
      const indireta = porCaminho.get(caminho);
      const elos = indireta?.primeiroElo === 'posicao-direta-na-investida'
        ? [{ ...primeiro, numero: s?.diretaNaPosicaoDaInvestida }, ...n.elos.slice(1)]
        : n.elos;
      const leitura = { ...n, elos, primeiroElo: indireta?.primeiroElo, ...fontesDoCaminho(elos) };
      abaixoPorCaminho.set(caminho, leitura);
      return leitura;
    });
    return {
      sociedade: p.sociedade, nome: nomeCurto(p.sociedade), relacao: p.relacao, fonte: p.fonte,
      direta: p.percentual, naInvestida: s?.diretaNaPosicaoDaInvestida ?? null,
      indiretas: s?.indiretas ?? [],
      conferencia: s?.conferencia ?? null, observacao: s?.observacao ?? null,
      abaixo, temMais: !!p.temMais,
    };
  });
  for (const l of linhas) l.indiretas = l.indiretas.map(i => {
    const caminho = (i.caminho ?? []).slice(1);
    const no = abaixoPorCaminho.get(chaveDoCaminho(caminho));
    const elos = no?.elos ?? [];
    return { ...i, via: caminho.slice(0, -1).map(nomeCurto), elos, ...fontesDoCaminho(elos) };
  });
  return linhas.sort((a, b) => (Number.isFinite(b.direta?.valor) ? b.direta.valor : -1) - (Number.isFinite(a.direta?.valor) ? a.direta.valor : -1));
}

/**
 * O diagrama mostra o declarado e os caminhos indiretos de dois elos também presentes na tabela, com a indicação de
 * entregas distintas quando identificadas. Não trata o declarado como uma parcela a somar.
 */
export function linhasDoDiagrama(cadeia) {
  const linhas = linhasDaCadeia(cadeia);
  const saida = [];
  for (const l of linhas) {
    saida.push({ tipo: 'direta', nome: l.nome, percentual: l.direta, sociedade: l.sociedade });
    for (const alvo of linhas) for (const ind of alvo.indiretas) {
      const caminho = ind.caminho ?? [];
      if (caminho.length !== 3 || !mesma(caminho[1], l.sociedade)) continue;
      saida.push({ tipo: 'indireta', nome: alvo.nome, via: l.nome, percentual: ind.elos.at(-1)?.numero ?? null,
        efetiva: ind.efetiva, entregasDistintas: ind.entregasDistintas, sociedade: alvo.sociedade });
    }
  }
  return saida;
}

/** Participação efetiva calculada (produto dos percentuais do caminho) dentro de 0 a 100%? Ausente não confere. */
export const efetivaNoIntervalo = e => Number.isFinite(e?.valor) && e.valor >= 0 && e.valor <= 100;

/** Pontos do histórico de uma sociedade cujo percentual mudou entre as versões do FRE. */
export function historicoQueMudou(participacoes) {
  return (participacoes?.historico ?? []).filter(h => h.mudou && Array.isArray(h.pontos) && h.pontos.length > 1);
}

// ——— Conciliações (I3) ———

export const ESTADOS_CONCILIACAO = Object.freeze([
  ['conciliado', 'Conciliado', 'As fontes batem dentro da tolerância declarada.'],
  ['divergente-com-causa-declarada', 'Diferença com causa declarada', 'Um documento traz a causa, citada com a página.'],
  ['divergente-sem-causa', 'Diferença sem causa declarada', 'Nenhum documento lido explica a diferença.'],
  ['sem-fonte-para-comparar', 'Sem fonte para comparar', 'Um dos lados não tem número publicado.'],
  ['nao-se-aplica', 'Não se aplica', 'A medida não existe para esta investida.'],
]);
const ESTADO = Object.fromEntries(ESTADOS_CONCILIACAO.map(([k, t, d]) => [k, { texto: t, descricao: d }]));
export const textoDoEstado = e => ESTADO[e]?.texto ?? 'Estado não informado';

export function conciliacoesValidas(d) {
  return !!d && typeof d === 'object' && Array.isArray(d.conciliacoes) && !!d.resumo && !!dataValida(d.periodo);
}

/** Resumo na ordem fixa dos estados, com a contagem da API e a conferida nas próprias conciliações. */
export function resumoDosEstados(d) {
  return ESTADOS_CONCILIACAO.map(([estado, texto, descricao]) => ({
    estado, texto, descricao, n: Number.isFinite(d?.resumo?.[estado]) ? d.resumo[estado] : null,
    contadas: (d?.conciliacoes ?? []).filter(c => c.estado === estado).length,
  }));
}

const NOME_FONTE = { fre: 'FRE', nota: 'nota explicativa', ri: 'relatório do RI', cvm: 'CVM' };
/** "nota-x-ri-2026-10-30" → "Nota explicativa × relatório do RI de 30/10/2026". */
export function rotuloDaComparacao(c) {
  const m = /^([a-z]+)-x-([a-z]+)(?:-(\d{4}-\d{2}-\d{2}))?$/.exec(c ?? '');
  if (!m) return c ?? 'Comparação não informada';
  const lados = [m[1], m[2]].map(x => NOME_FONTE[x] ?? x);
  const texto = lados[0][0].toUpperCase() + lados[0].slice(1) + ' × ' + lados[1];
  return m[3] ? texto + ' de ' + data(m[3]) : texto;
}

const TIPOS = [
  ['participacao', 'Participação no capital', 'Quanto do capital de cada investida a Itaúsa detém, em cada fonte e data.'],
  ['equivalencia', 'Resultado de equivalência', 'O resultado de cada investida que a Itaúsa reconhece, comparado ao lucro da investida vezes a participação.'],
  ['proventos', 'Proventos em caixa', 'Dividendos e juros sobre capital próprio que entraram e saíram do caixa da holding.'],
];
/** Conciliações agrupadas por tipo, na ordem da página. "proventos-recebidos" e "proventos-pagos" vão juntos. */
export function gruposDeConciliacao(d) {
  const lista = d?.conciliacoes ?? [];
  return TIPOS.map(([tipo, titulo, descricao]) => ({
    tipo, titulo, descricao,
    itens: lista.filter(c => (tipo === 'proventos' ? /^proventos-/.test(c.tipo ?? '') : c.tipo === tipo)),
  }));
}

/** Âncora estável de uma conciliação: "participacao-aegea-fre-x-nota". */
export function ancoraDe(c) {
  return [c?.tipo, c?.investida?.chave ?? 'holding', c?.comparacao].filter(Boolean).join('-').replace(/[^a-z0-9-]/gi, '-');
}

/** Título de uma conciliação: a investida (ou a holding) e a comparação. */
export function tituloDe(c) {
  const quem = c?.tipo === 'proventos-recebidos' ? 'Recebidos das investidas'
    : c?.tipo === 'proventos-pagos' ? 'Pagos aos acionistas da Itaúsa' : c?.investida?.nome ?? 'Holding';
  return quem + ': ' + rotuloDaComparacao(c?.comparacao);
}

// ——— Soma das partes (I4) ———

export function somaValida(d) {
  return !!d && typeof d === 'object' && Array.isArray(d.entradas) && !!dataValida(d.data) && !!d.valorLiquido;
}

function recorteDaApi(resposta, valida, campo, pedida) {
  if (resposta.modo !== 'api') return resposta;
  if (!valida(resposta.dados)) return { modo: 'erro' };
  return pedida && resposta.dados[campo] !== pedida ? { modo: 'ausente' } : resposta;
}

export const quadroNaData = (r, pedida) => recorteDaApi(r, somaValida, 'data', pedida);
export const conciliacaoNoPeriodo = (r, pedido) => recorteDaApi(r, conciliacoesValidas, 'periodo', pedido);

/** Linhas que compõem o valor líquido (investidas e o ajuste), na ordem do quadro. */
export const partesDaSoma = s => (s?.entradas ?? []).filter(e => e.tipo === 'investida' || e.tipo === 'ajuste')
  .sort((a, b) => (a.ordem ?? 0) - (b.ordem ?? 0));

/**
 * Peso de cada linha no valor líquido calculado (cálculo da página: valor da linha ÷ valor líquido × 100). Sem valor
 * de um dos lados, o peso fica ausente.
 */
export function pesoNoValorLiquido(entrada, soma) {
  const v = entrada?.valor?.valor, t = soma?.valorLiquido?.valor;
  if (!Number.isFinite(v) || !Number.isFinite(t) || t === 0) {
    return { valor: null, unidade: '%', estado: 'nao-localizado', motivo: 'sem valor da linha ou do total' };
  }
  return { valor: (v / t) * 100, unidade: '%', estado: 'calculado', motivo: 'valor da linha ÷ valor líquido calculado × 100' };
}

/** A soma das linhas, refeita aqui, é o valor líquido que a API calculou? (meio milhão de tolerância de impressão) */
export function somaConfere(s) {
  const partes = partesDaSoma(s).map(e => e.valor?.valor);
  if (!partes.length || !partes.every(Number.isFinite) || !Number.isFinite(s?.valorLiquido?.valor)) return null;
  return Math.abs(partes.reduce((a, b) => a + b, 0) - s.valorLiquido.valor) <= 0.5;
}

/** Datas-base distintas das linhas do quadro (o quadro de 30/10 mistura linhas de 30/09 e 30/10). */
export const datasBaseDasLinhas = s => [...new Set(partesDaSoma(s).map(e => e.dataBase).filter(Boolean))].sort();

// ——— Proventos (I3, caixa) ———

/** Os dois lados de caixa da conciliação: recebidos (DFC 6.02.07 × RI) e pagos (DFC 6.03.03 × RI). */
export function proventosEmCaixa(d) {
  const c = d?.conciliacoes ?? [];
  return { recebidos: c.find(x => x.tipo === 'proventos-recebidos') ?? null, pagos: c.find(x => x.tipo === 'proventos-pagos') ?? null };
}

/** Uma etapa pela ordem (1, 2…), ou null. */
export const etapa = (c, ordem) => (c?.etapas ?? []).find(e => e.ordem === ordem) ?? null;
